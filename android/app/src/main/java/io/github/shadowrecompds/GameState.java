package io.github.shadowrecompds;

/**
 * Latest game-state snapshot published by the game thread (os/android/dual_screen_android.cpp).
 * Read it once per display frame with {@link #update()}.
 */
public final class GameState {

    // float[] layout written by nativeRead; keep in sync with dual_screen_android.cpp.
    private static final int SLOT_GAME_MODE = 0;
    private static final int SLOT_FLAGS = 1;
    private static final int SLOT_PLAYER_X = 2;
    private static final int SLOT_PLAYER_Y = 3;
    private static final int SLOT_PLAYER_Z = 4;
    private static final int SLOT_DELTA_TIME = 5;
    private static final int SLOT_TIME = 6;
    private static final int SLOT_COUNT = 7;

    private static final int FLAG_PLAYER_VALID = 1;
    private static final int FLAG_IN_MAIN_MENU = 1 << 1;
    private static final int FLAG_LOADING = 1 << 2;

    private static native int nativeRead(float[] dst);

    private final float[] values = new float[SLOT_COUNT];

    /** Game frame of the snapshot; 0 until the game's main loop has run. */
    public int frame;
    public int gameMode;
    public boolean playerValid;
    public boolean inMainMenu;
    public boolean loading;
    public float playerX, playerY, playerZ;
    public float deltaTime;
    public float time;

    /** Refreshes the fields; returns false when the native library isn't ready yet. */
    public boolean update() {
        int result;
        try {
            result = nativeRead(values);
        } catch (UnsatisfiedLinkError e) {
            return false; // libmain.so not loaded yet
        }
        if (result < 0) {
            return false;
        }
        frame = result;
        gameMode = (int) values[SLOT_GAME_MODE];
        int flags = (int) values[SLOT_FLAGS];
        playerValid = (flags & FLAG_PLAYER_VALID) != 0;
        inMainMenu = (flags & FLAG_IN_MAIN_MENU) != 0;
        loading = (flags & FLAG_LOADING) != 0;
        playerX = values[SLOT_PLAYER_X];
        playerY = values[SLOT_PLAYER_Y];
        playerZ = values[SLOT_PLAYER_Z];
        deltaTime = values[SLOT_DELTA_TIME];
        time = values[SLOT_TIME];
        return true;
    }
}
