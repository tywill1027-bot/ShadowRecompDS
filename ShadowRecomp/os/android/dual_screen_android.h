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
    };

    struct State
    {
        uint32_t frame;
        int32_t gameMode;
        uint32_t flags;
        float playerX, playerY, playerZ;
        float deltaTime;
        double time;
    };

    // Called from the game's main loop.
    void Publish(const State& state);
}
