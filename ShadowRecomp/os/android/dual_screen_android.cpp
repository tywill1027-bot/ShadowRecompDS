#include "dual_screen_android.h"

#include <atomic>
#include <jni.h>
#include <mutex>

namespace
{
    std::mutex g_stateMutex;
    os::android::dual_screen::State g_state{};
    std::atomic<float> g_refreshRate{ 0.0f };

    using os::android::dual_screen::MAX_ENEMIES;
    using os::android::dual_screen::MAX_ROUTE;

    // Layout of the float[] filled for Java; keep in sync with GameState.java.
    // Integers are stored as floats (exact below 2^24).
    enum FloatSlot : uint32_t
    {
        SLOT_GAME_MODE,
        SLOT_FLAGS,
        SLOT_PLAYER_X,
        SLOT_PLAYER_Y,
        SLOT_PLAYER_Z,
        SLOT_DELTA_TIME,
        SLOT_TIME,
        SLOT_CAMERA_FORWARD_X,
        SLOT_CAMERA_FORWARD_Z,
        SLOT_CAMERA_RIGHT_X,
        SLOT_CAMERA_RIGHT_Z,
        SLOT_ROUTE_COUNT,
        SLOT_ROUTE,                                  // MAX_ROUTE stage IDs
        SLOT_ROUTE_NEXT = SLOT_ROUTE + MAX_ROUTE,     // dark, neutral, hero
        SLOT_ENEMY_COUNT = SLOT_ROUTE_NEXT + 3,
        SLOT_ENEMIES,                                // MAX_ENEMIES x (x, y, z, kind)
        SLOT_COUNT = SLOT_ENEMIES + MAX_ENEMIES * 4,
    };
}

namespace os::android::dual_screen
{
    void Publish(const State& state)
    {
        std::lock_guard lock(g_stateMutex);
        g_state = state;
    }

    float GetDisplayRefreshRate()
    {
        return g_refreshRate.load(std::memory_order_relaxed);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_shadowrecompds_ShadowActivity_nativeSetRefreshRate(JNIEnv*, jclass, jfloat rate)
{
    g_refreshRate.store(rate, std::memory_order_relaxed);
}

// Fills dst with the latest snapshot and returns its game frame number (0 before the
// game's first frame), or -1 when dst is too small. dst must hold GameState.SLOT_COUNT floats.
extern "C" JNIEXPORT jint JNICALL
Java_io_github_shadowrecompds_GameState_nativeRead(JNIEnv* env, jclass, jfloatArray dst)
{
    static os::android::dual_screen::State state;
    static jfloat values[SLOT_COUNT];
    static std::mutex readMutex; // the statics above are shared by all callers

    std::lock_guard readLock(readMutex);
    {
        std::lock_guard lock(g_stateMutex);
        state = g_state;
    }

    if (dst == nullptr || env->GetArrayLength(dst) < jsize(SLOT_COUNT))
        return -1;

    values[SLOT_GAME_MODE] = float(state.gameMode);
    values[SLOT_FLAGS] = float(state.flags);
    values[SLOT_PLAYER_X] = state.playerX;
    values[SLOT_PLAYER_Y] = state.playerY;
    values[SLOT_PLAYER_Z] = state.playerZ;
    values[SLOT_DELTA_TIME] = state.deltaTime;
    values[SLOT_TIME] = float(state.time);
    values[SLOT_CAMERA_FORWARD_X] = state.cameraForwardX;
    values[SLOT_CAMERA_FORWARD_Z] = state.cameraForwardZ;
    values[SLOT_CAMERA_RIGHT_X] = state.cameraRightX;
    values[SLOT_CAMERA_RIGHT_Z] = state.cameraRightZ;

    uint32_t routeCount = state.routeCount < MAX_ROUTE ? state.routeCount : MAX_ROUTE;
    values[SLOT_ROUTE_COUNT] = float(routeCount);
    for (uint32_t i = 0; i < MAX_ROUTE; i++)
        values[SLOT_ROUTE + i] = i < routeCount ? float(state.route[i]) : 0.0f;

    for (uint32_t i = 0; i < 3; i++)
        values[SLOT_ROUTE_NEXT + i] = float(state.routeNext[i]);

    uint32_t enemyCount = state.enemyCount < MAX_ENEMIES ? state.enemyCount : MAX_ENEMIES;
    values[SLOT_ENEMY_COUNT] = float(enemyCount);
    for (uint32_t i = 0; i < enemyCount; i++)
    {
        const auto& enemy = state.enemies[i];
        jfloat* slot = values + SLOT_ENEMIES + i * 4;
        slot[0] = enemy.x;
        slot[1] = enemy.y;
        slot[2] = enemy.z;
        slot[3] = float(enemy.kind);
    }

    // Only copy what's in use; the rest of dst is left as it was.
    env->SetFloatArrayRegion(dst, 0, jsize(SLOT_ENEMIES + enemyCount * 4), values);
    return jint(state.frame);
}
