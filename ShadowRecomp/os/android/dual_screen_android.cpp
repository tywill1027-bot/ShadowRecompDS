#include "dual_screen_android.h"

#include <jni.h>
#include <mutex>

namespace
{
    std::mutex g_stateMutex;
    os::android::dual_screen::State g_state{};

    // Layout of the float[] filled for Java; keep in sync with GameState.java.
    enum FloatSlot
    {
        SLOT_GAME_MODE,
        SLOT_FLAGS,
        SLOT_PLAYER_X,
        SLOT_PLAYER_Y,
        SLOT_PLAYER_Z,
        SLOT_DELTA_TIME,
        SLOT_TIME,
        SLOT_COUNT,
    };
}

namespace os::android::dual_screen
{
    void Publish(const State& state)
    {
        std::lock_guard lock(g_stateMutex);
        g_state = state;
    }
}

// Fills dst with the latest snapshot and returns its game frame number (0 before the
// game's first frame). dst must hold at least GameState.SLOT_COUNT floats.
extern "C" JNIEXPORT jint JNICALL
Java_io_github_shadowrecompds_GameState_nativeRead(JNIEnv* env, jclass, jfloatArray dst)
{
    os::android::dual_screen::State state;
    {
        std::lock_guard lock(g_stateMutex);
        state = g_state;
    }

    if (dst == nullptr || env->GetArrayLength(dst) < SLOT_COUNT)
        return -1;

    jfloat values[SLOT_COUNT];
    values[SLOT_GAME_MODE] = float(state.gameMode);
    values[SLOT_FLAGS] = float(state.flags);
    values[SLOT_PLAYER_X] = state.playerX;
    values[SLOT_PLAYER_Y] = state.playerY;
    values[SLOT_PLAYER_Z] = state.playerZ;
    values[SLOT_DELTA_TIME] = state.deltaTime;
    values[SLOT_TIME] = float(state.time);
    env->SetFloatArrayRegion(dst, 0, SLOT_COUNT, values);

    return jint(state.frame);
}
