// Collects what the Android bottom screen shows: live enemies (radar), the camera heading and
// the story route. Everything is read on the game thread, once per game frame.
#ifdef __ANDROID__

#include <kernel/function.h>
#include <os/android/dual_screen_android.h>
#include <os/logger.h>
#include <app.h>
#include "global.h"
#include "dual_screen_patches.h"

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstring>
#include <mutex>
#include <unordered_map>
#include <vector>

namespace ds = os::android::dual_screen;

namespace
{
    // Every enemy derives from TEnemyCommonBase. Its ctor (sub_CF970) and dtor (sub_CFA60)
    // bracket the enemy's lifetime. enemy + 0x30 points at its move/model object, which
    // holds the world position (RwV3d) at + 0x04 and the yaw at + 0x14 (see sub_C23B0).
    constexpr uint32_t ENEMY_MODEL = 0x30;
    constexpr uint32_t MODEL_POSITION = 0x04;

    // Story progress (static object at 0x545780, published through the pointer at 0x549640 once
    // the game has built it). + 0x30 is the index of the newest entry (-1 when empty), + 0x34
    // an array of stage-table indices. The stage table (0x462E00, 0x50-byte entries) starts
    // each entry with the stage ID. See StageRouteDisplay's ctor (sub_171F50).
    constexpr uint32_t STORY_PROGRESS_PTR = 0x549640;
    constexpr uint32_t STORY_LAST_INDEX = 0x30;
    constexpr uint32_t STORY_ENTRIES = 0x34;
    constexpr uint32_t STAGE_TABLE = 0x462E00;
    constexpr uint32_t STAGE_TABLE_STRIDE = 0x50;
    constexpr uint32_t STAGE_TABLE_COUNT = 59;

    // The game's screens (static at 0x537750) keep their view matrix at + 0x3C, an RwMatrix
    // (right, up, at, pos rows) mapping world space to camera space (-z forward, +x screen right).
    // + 0x08 / + 0x0C are the begin / end of a vector of shared_ptr<Screen> (8 bytes each); the
    // in-game camera is the screen indexed by 0x541A4C (see the enemy HP bar's projection, sub_2D5D0).
    constexpr uint32_t SCREEN_MANAGER = 0x537750;
    constexpr uint32_t SCREEN_INDEX = 0x541A4C;
    constexpr uint32_t SCREEN_VIEW_MATRIX = 0x3C;

    std::mutex g_enemyMutex; // enemies can be built on loader threads
    std::vector<uint32_t> g_enemies;
    std::unordered_map<uint32_t, ds::EnemyKind> g_kindByVtable;

    std::atomic<uint32_t> g_frame;

    bool IsGuestPointer(uint32_t ptr)
    {
        return ptr >= 0x10000 && ptr < 0xF0000000u;
    }

    // Reads the MSVC RTTI type name of the object's most derived class.
    const char* GetClassName(uint32_t vtable)
    {
        uint8_t* base = g_memory.base; // for the X86_LOAD_* macros
        uint32_t locator = X86_LOAD_U32(vtable - 4);
        if (!IsGuestPointer(locator))
            return nullptr;
        uint32_t typeDescriptor = X86_LOAD_U32(locator + 0xC);
        if (!IsGuestPointer(typeDescriptor))
            return nullptr;
        auto* name = (const char*)g_memory.Translate(typeDescriptor + 8);
        return std::strncmp(name, ".?A", 3) == 0 ? name : nullptr;
    }

    ds::EnemyKind ClassifyEnemy(uint32_t enemy)
    {
        uint8_t* base = g_memory.base; // for the X86_LOAD_* macros
        uint32_t vtable = X86_LOAD_U32(enemy);
        auto it = g_kindByVtable.find(vtable);
        if (it != g_kindByVtable.end())
            return it->second;

        ds::EnemyKind kind = ds::ENEMY_OTHER;
        if (const char* name = GetClassName(vtable))
        {
            // e.g. ".?AV?$EnemyTemplate@VBkSoldierBase@@VBkSoldierAI@@@@"
            if (std::strstr(name, "@VBk") || std::strstr(name, "AVBk"))
                kind = ds::ENEMY_BLACK_ARMS;
            else if (std::strstr(name, "@VGun") || std::strstr(name, "AVGun"))
                kind = ds::ENEMY_GUN;
            else if (std::strstr(name, "@VEgg") || std::strstr(name, "AVEgg"))
                kind = ds::ENEMY_EGGMAN;
            LOGFN("Bottom screen: enemy class {} -> kind {}", name, int(kind));
        }
        g_kindByVtable.emplace(vtable, kind);
        return kind;
    }

    void CollectEnemies(ds::State& state, bool hasPlayer)
    {
        uint8_t* base = g_memory.base; // for the X86_LOAD_* macros
        struct Found { float distanceSq; ds::Enemy enemy; };
        static std::vector<Found> found;
        found.clear();

        {
            std::lock_guard lock(g_enemyMutex);
            for (uint32_t enemy : g_enemies)
            {
                uint32_t model = X86_LOAD_U32(enemy + ENEMY_MODEL);
                if (!IsGuestPointer(model))
                    continue;

                auto* pos = (RwV3d*)g_memory.Translate(model + MODEL_POSITION);
                if (!std::isfinite(pos->x) || !std::isfinite(pos->y) || !std::isfinite(pos->z))
                    continue;

                float dx = pos->x - state.playerX;
                float dy = pos->y - state.playerY;
                float dz = pos->z - state.playerZ;
                found.push_back({ hasPlayer ? dx * dx + dy * dy + dz * dz : 0.0f,
                    { pos->x, pos->y, pos->z, ClassifyEnemy(enemy) } });
            }
        }

        size_t count = std::min<size_t>(found.size(), ds::MAX_ENEMIES);
        std::partial_sort(found.begin(), found.begin() + count, found.end(),
            [](const Found& a, const Found& b) { return a.distanceSq < b.distanceSq; });

        state.enemyCount = uint32_t(count);
        for (size_t i = 0; i < count; i++)
            state.enemies[i] = found[i].enemy;
    }

    void CollectCamera(ds::State& state)
    {
        uint8_t* base = g_memory.base; // for the X86_LOAD_* macros
        uint32_t begin = X86_LOAD_U32(SCREEN_MANAGER + 0x08);
        uint32_t end = X86_LOAD_U32(SCREEN_MANAGER + 0x0C);
        uint32_t index = X86_LOAD_U32(SCREEN_INDEX);
        if (!IsGuestPointer(begin) || end < begin || index >= (end - begin) / 8)
            return;

        uint32_t screen = X86_LOAD_U32(begin + index * 8);
        if (!IsGuestPointer(screen))
            return;

        // World-space directions of the camera's axes are the matrix columns; camera space
        // looks down -z.
        auto* m = (const float*)g_memory.Translate(screen + SCREEN_VIEW_MATRIX);
        float forwardX = -m[2], forwardZ = -m[10];
        float rightX = m[0], rightZ = m[8];
        float forwardLength = std::sqrt(forwardX * forwardX + forwardZ * forwardZ);
        float rightLength = std::sqrt(rightX * rightX + rightZ * rightZ);
        if (!std::isfinite(forwardLength) || !std::isfinite(rightLength) || forwardLength < 1e-3f || rightLength < 1e-3f)
            return; // looking straight up or down, or not set up

        state.cameraForwardX = forwardX / forwardLength;
        state.cameraForwardZ = forwardZ / forwardLength;
        state.cameraRightX = rightX / rightLength;
        state.cameraRightZ = rightZ / rightLength;
        state.flags |= ds::STATE_CAMERA_VALID;
    }

    void CollectRoute(ds::State& state)
    {
        uint8_t* base = g_memory.base; // for the X86_LOAD_* macros
        uint32_t progress = X86_LOAD_U32(STORY_PROGRESS_PTR);
        if (!IsGuestPointer(progress))
            return;

        int32_t lastIndex = int32_t(X86_LOAD_U32(progress + STORY_LAST_INDEX));
        if (lastIndex < 0)
            return;

        // Keep the newest entries if the history is somehow longer than we carry.
        int32_t first = std::max<int32_t>(0, lastIndex + 1 - int32_t(ds::MAX_ROUTE));
        for (int32_t i = first; i <= lastIndex; i++)
        {
            uint32_t stageIndex = X86_LOAD_U32(progress + STORY_ENTRIES + uint32_t(i) * 4);
            if (stageIndex >= STAGE_TABLE_COUNT)
                continue;
            state.route[state.routeCount++] = int32_t(X86_LOAD_U32(STAGE_TABLE + stageIndex * STAGE_TABLE_STRIDE));
        }
    }
}

void DualScreen_PublishFrame()
{
    ds::State state{};
    state.frame = ++g_frame;
    state.gameMode = App::s_gamemode;
    state.deltaTime = float(App::s_deltaTime);
    state.time = App::s_time;
    if (App::isInMainMenu())
        state.flags |= ds::STATE_IN_MAIN_MENU;
    if (App::s_isLoading)
        state.flags |= ds::STATE_LOADING;

    bool hasPlayer = false;
    if (RwV3d* pos = GetPlayerPos(0))
    {
        hasPlayer = true;
        state.flags |= ds::STATE_PLAYER_VALID;
        state.playerX = pos->x;
        state.playerY = pos->y;
        state.playerZ = pos->z;
    }

    CollectEnemies(state, hasPlayer);
    if (hasPlayer)
        CollectCamera(state);
    CollectRoute(state);

    ds::Publish(state);
}

// TEnemyCommonBase ctor
X86_FUNC_IMPL(__imp__sub_CF970);
X86_OVERRIDE_FUNC(sub_CF970)
{
    uint32_t enemy = ctx.ecx.u32;
    __imp__sub_CF970(ctx, base);

    std::lock_guard lock(g_enemyMutex);
    if (std::find(g_enemies.begin(), g_enemies.end(), enemy) == g_enemies.end())
        g_enemies.push_back(enemy);
}

// TEnemyCommonBase dtor
X86_FUNC_IMPL(__imp__sub_CFA60);
X86_OVERRIDE_FUNC(sub_CFA60)
{
    {
        std::lock_guard lock(g_enemyMutex);
        std::erase(g_enemies, ctx.ecx.u32);
    }
    __imp__sub_CFA60(ctx, base);
}

#endif
