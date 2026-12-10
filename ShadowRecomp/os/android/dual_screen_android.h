#pragma once

#include <cstdint>

// Game state for the bottom-screen UI. The game thread publishes a snapshot once per game
// frame; the Java bottom-screen view reads the latest one every display frame
// (io.github.shadowrecompds.GameState.nativeRead).
namespace os::android::dual_screen
{
    enum StateFlags : uint32_t
    {
        STATE_PLAYER_VALID = 1 << 0,
        STATE_IN_MAIN_MENU = 1 << 1,
        STATE_LOADING = 1 << 2,
        STATE_CAMERA_VALID = 1 << 3,
    };

    enum EnemyKind : uint32_t
    {
        ENEMY_OTHER = 0,
        ENEMY_BLACK_ARMS = 1,
        ENEMY_GUN = 2,
        ENEMY_EGGMAN = 3,
        ENEMY_ARTIFICIAL_CHAOS = 4,
    };

    struct Enemy
    {
        float x, y, z;
        EnemyKind kind;
    };

    static constexpr uint32_t MAX_ROUTE = 16;
    static constexpr uint32_t MAX_ENEMIES = 64;
    static constexpr int32_t ROUTE_NONE = -1;
    static constexpr int32_t ROUTE_ENDING = 0;

    struct State
    {
        uint32_t frame;
        int32_t gameMode;
        uint32_t flags;
        float playerX, playerY, playerZ;
        float deltaTime;
        double time;

        // The game camera's forward and screen-right directions, flattened onto the ground
        // (world X/Z) and normalised.
        float cameraForwardX, cameraForwardZ;
        float cameraRightX, cameraRightZ;

        // Stage IDs (100 Westopolis ... 604, 700; bosses are x10+) of the current story
        // playthrough, oldest first, as the pause menu's story route shows it.
        uint32_t routeCount;
        int32_t route[MAX_ROUTE];

        // Where the newest on-chart stage's dark, neutral and hero missions lead (past any
        // boss): a stage ID, ROUTE_ENDING for an ending, or ROUTE_NONE where the stage has no
        // such mission.
        int32_t routeNext[3];

        // Live enemies, nearest to the player first.
        uint32_t enemyCount;
        Enemy enemies[MAX_ENEMIES];
    };

    // Called from the game's main loop.
    void Publish(const State& state);

    // The game display's current refresh rate (Hz) as Android reports it, or 0 before the
    // activity has said. SDL only learns the rate when the surface changes, which misses a
    // switch to 120 Hz that happens after the surface exists.
    float GetDisplayRefreshRate();
}
