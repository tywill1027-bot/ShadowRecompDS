package io.github.shadowrecompds;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import java.io.File;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The game's own 2D art for the bottom screen, read from the user's installed game files
 * (never shipped with the app): the story route screen's stone tiles and backdrop, the
 * pause menu's "Story Route" title and mission icons, stage name plates and the text font.
 * Everything loads on a background thread; the getters return null until it's there.
 */
final class GameArt {

    private static final String TAG = "ShadowRecomp-Art";
    private static final String LANGUAGE = "EN";

    private static GameArt instance;

    static synchronized GameArt get(Context context) {
        if (instance == null) {
            instance = new GameArt(new File(context.getExternalFilesDir(null), "game"));
        }
        return instance;
    }

    private final File gameDir;
    private final ExecutorService loader = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "GameArt");
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    volatile boolean ready;
    volatile GameFont font;
    volatile Bitmap routeBackground;   // RouteDisplay bg: grunge with "story route" and arrows
    volatile Bitmap radarBackground;   // SelectMode bg: grunge with red arrows
    volatile Bitmap statusBackground;  // Story_Library bg: Shadow's face
    volatile Bitmap[] stoneTiles;      // six stone stage tiles
    volatile Bitmap blueTile;          // the current stage's tile
    volatile Bitmap[] endingStones;    // round stones for the endings
    volatile Bitmap storyRouteTitle;   // red "Story Route" lettering

    private final Map<Integer, Bitmap> stageTitles = new ConcurrentHashMap<>();
    private final Map<Integer, Bitmap[]> missionIcons = new ConcurrentHashMap<>();
    private final Map<String, Boolean> requested = new ConcurrentHashMap<>();

    private GameArt(File gameDir) {
        this.gameDir = gameDir;
        loader.execute(this::loadCommon);
    }

    private File csd(String name) {
        return new File(gameDir, "csdFiles/" + name);
    }

    private void loadCommon() {
        long start = System.nanoTime();
        Map<String, Bitmap> route = Txd.load(csd("RouteDisplay_" + LANGUAGE + ".txd"));
        routeBackground = route.get("bg");
        Bitmap sheet = route.get("routedisplay");
        if (sheet != null) {
            // Texel rectangles of the sprites on the 256x128 sheet.
            stoneTiles = new Bitmap[] {
                crop(sheet, 2, 0, 70, 42), crop(sheet, 71, 0, 138, 42),
                crop(sheet, 2, 44, 70, 85), crop(sheet, 71, 44, 138, 85),
                crop(sheet, 2, 88, 70, 128), crop(sheet, 71, 88, 138, 128),
            };
            blueTile = crop(sheet, 141, 55, 207, 96);
            endingStones = new Bitmap[] {
                crop(sheet, 224, 3, 247, 25), crop(sheet, 224, 24, 247, 47),
                crop(sheet, 224, 46, 247, 69), crop(sheet, 224, 68, 247, 91),
            };
        }
        Bitmap pauseRoute = Txd.load(csd("pause/pause0100_" + LANGUAGE + ".txd")).get("storyroute");
        if (pauseRoute != null) {
            storyRouteTitle = trim(crop(pauseRoute, 140, 0, 224, 57));
        }
        radarBackground = Txd.load(csd("SelectMode_" + LANGUAGE + ".txd")).get("bg");
        statusBackground = Txd.load(csd("Story_Library_" + LANGUAGE + ".txd")).get("bg");
        font = GameFont.load(new File(gameDir, "fonts"));
        ready = true;
        Log.i(TAG, String.format(Locale.US, "Loaded the game's UI art in %.0f ms (font %s)",
            (System.nanoTime() - start) / 1e6, font != null ? "ok" : "missing"));
    }

    /** The stage's name plate from its title card ("WESTOPOLIS"), or null while loading. */
    Bitmap stageTitle(int stageId) {
        Bitmap title = stageTitles.get(stageId);
        if (title == null && requested.putIfAbsent("title" + stageId, true) == null) {
            loader.execute(() -> {
                File file = csd(String.format(Locale.US, "stageTitle/StageTitle%04d_%s.txd", stageId, LANGUAGE));
                Bitmap card = Txd.load(file).get("stagetitle");
                Bitmap plate = card != null ? trim(crop(card, 0, 104, card.getWidth(), card.getHeight())) : null;
                if (plate != null) stageTitles.put(stageId, plate);
            });
        }
        return title;
    }

    /**
     * The stage's mission icons as its pause menu shows them: dark, neutral and hero (the
     * partner whose mission leads down the hero path). An entry is null where the stage has
     * no such mission; the array is null while loading.
     */
    Bitmap[] missionIcons(int stageId) {
        Bitmap[] icons = missionIcons.get(stageId);
        if (icons == null && requested.putIfAbsent("icons" + stageId, true) == null) {
            loader.execute(() -> {
                File file = csd(String.format(Locale.US, "pause/pause%04d_%s.txd", stageId, LANGUAGE));
                Bitmap sheet = Txd.load(file).get("micon");
                Bitmap[] result = new Bitmap[3];
                if (sheet != null) {
                    // One slot per mission across the middle of the 256x256 sheet.
                    for (int i = 0; i < 3; i++) {
                        int left = i * 85, right = i == 2 ? 256 : left + 85;
                        result[i] = trim(crop(sheet, left, 98, right, 177));
                    }
                }
                missionIcons.put(stageId, result);
            });
        }
        return icons;
    }

    private static Bitmap crop(Bitmap source, int left, int top, int right, int bottom) {
        right = Math.min(right, source.getWidth());
        bottom = Math.min(bottom, source.getHeight());
        if (right <= left || bottom <= top) return null;
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top);
    }

    /** Crops away fully transparent borders; null if (almost) nothing is drawn. */
    private static Bitmap trim(Bitmap bitmap) {
        if (bitmap == null) return null;
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        int[] pixels = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        int left = w, right = -1, top = h, bottom = -1, count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((pixels[y * w + x] >>> 24) > 24) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                    count++;
                }
            }
        }
        if (count < 64) return null;
        return Bitmap.createBitmap(bitmap, left, top, right - left + 1, bottom - top + 1);
    }
}
