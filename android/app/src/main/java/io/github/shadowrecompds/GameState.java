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
    private static final int SLOT_CAMERA_FORWARD_X = 7;
    private static final int SLOT_CAMERA_FORWARD_Z = 8;
    private static final int SLOT_CAMERA_RIGHT_X = 9;
    private static final int SLOT_CAMERA_RIGHT_Z = 10;
    private static final int SLOT_ROUTE_COUNT = 11;
    private static final int SLOT_ROUTE = 12;
    public static final int MAX_ROUTE = 16;
    private static final int SLOT_ROUTE_NEXT = SLOT_ROUTE + MAX_ROUTE;
    private static final int SLOT_ENEMY_COUNT = SLOT_ROUTE_NEXT + 3;
    private static final int SLOT_ENEMIES = SLOT_ENEMY_COUNT + 1;
    public static final int MAX_ENEMIES = 64;
    private static final int SLOT_COUNT = SLOT_ENEMIES + MAX_ENEMIES * 4;

    private static final int FLAG_PLAYER_VALID = 1;
    private static final int FLAG_IN_MAIN_MENU = 1 << 1;
    private static final int FLAG_LOADING = 1 << 2;
    private static final int FLAG_CAMERA_VALID = 1 << 3;

    public static final int MISSION_DARK = 0;
    public static final int MISSION_NEUTRAL = 1;
    public static final int MISSION_HERO = 2;
    /** routeNext values that aren't stage IDs. */
    public static final int ROUTE_NONE = -1;
    public static final int ROUTE_ENDING = 0;

    public static final int ENEMY_OTHER = 0;
    public static final int ENEMY_BLACK_ARMS = 1;
    public static final int ENEMY_GUN = 2;
    public static final int ENEMY_EGGMAN = 3;
    public static final int ENEMY_ARTIFICIAL_CHAOS = 4;
    public static final int ENEMY_KIND_COUNT = 5;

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

    public boolean cameraValid;
    /** Camera forward and screen-right directions on the ground plane (world X/Z), normalised. */
    public float cameraForwardX, cameraForwardZ, cameraRightX, cameraRightZ;

    /** Stage IDs of the current story playthrough, oldest first. */
    public final int[] route = new int[MAX_ROUTE];
    public int routeCount;
    /**
     * Where the newest stage's dark, neutral and hero missions lead (past any boss): a stage
     * ID, {@link #ROUTE_ENDING}, or {@link #ROUTE_NONE} where it has no such mission.
     */
    public final int[] routeNext = new int[3];

    /** Enemies nearest the player first: x, y, z, kind for each. */
    public final float[] enemies = new float[MAX_ENEMIES * 4];
    public int enemyCount;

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
        cameraValid = (flags & FLAG_CAMERA_VALID) != 0;
        playerX = values[SLOT_PLAYER_X];
        playerY = values[SLOT_PLAYER_Y];
        playerZ = values[SLOT_PLAYER_Z];
        deltaTime = values[SLOT_DELTA_TIME];
        time = values[SLOT_TIME];
        cameraForwardX = values[SLOT_CAMERA_FORWARD_X];
        cameraForwardZ = values[SLOT_CAMERA_FORWARD_Z];
        cameraRightX = values[SLOT_CAMERA_RIGHT_X];
        cameraRightZ = values[SLOT_CAMERA_RIGHT_Z];

        routeCount = Math.min((int) values[SLOT_ROUTE_COUNT], MAX_ROUTE);
        for (int i = 0; i < routeCount; i++) {
            route[i] = (int) values[SLOT_ROUTE + i];
        }

        for (int i = 0; i < 3; i++) {
            routeNext[i] = (int) values[SLOT_ROUTE_NEXT + i];
        }

        enemyCount = Math.min((int) values[SLOT_ENEMY_COUNT], MAX_ENEMIES);
        System.arraycopy(values, SLOT_ENEMIES, enemies, 0, enemyCount * 4);
        return true;
    }
}
