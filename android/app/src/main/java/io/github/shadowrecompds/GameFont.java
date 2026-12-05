package io.github.shadowrecompds;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The game's own text font (the one its subtitles and hints use), gathered from the font
 * pages in the user's game files. Each stage ships only the characters its text needs
 * (fonts/stgXXXX/stgXXXX_EN.txd + its .met metrics), so the pages are merged.
 * Glyphs are drawn white-on-colour with a dark outline, like the game's menus.
 */
final class GameFont {

    /** Glyph cell height in the font pages, in texels. */
    private static final float CELL_HEIGHT = 24f;
    private static final float SPACE_ADVANCE = 7f;
    private static final float LETTER_SPACING = 1.5f;

    enum Align { LEFT, CENTER, RIGHT }

    private static final class Glyph {
        final Bitmap mask; // ALPHA_8, trimmed to the inked columns
        final float advance;

        Glyph(Bitmap mask) {
            this.mask = mask;
            this.advance = mask.getWidth() + LETTER_SPACING;
        }
    }

    private final Map<Character, Glyph> glyphs = new HashMap<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final RectF dst = new RectF();

    /** Loads every *_EN.txd font page under fontsDir; returns null if none could be read. */
    static GameFont load(File fontsDir) {
        GameFont font = new GameFont();
        File[] folders = fontsDir.listFiles(File::isDirectory);
        if (folders == null) return null;
        for (File folder : folders) {
            File[] metrics = folder.listFiles((dir, name) -> name.matches(".*_EN\\d\\d\\.met"));
            if (metrics == null || metrics.length == 0) continue;
            File txdFile = new File(folder, folder.getName() + "_EN.txd");
            Map<String, Bitmap> pages = null;
            for (File met : metrics) {
                if (font.hasAllOf(met)) continue; // nothing new on this page
                if (pages == null) pages = Txd.load(txdFile);
                font.addPage(met, pages);
            }
        }
        return font.glyphs.isEmpty() ? null : font;
    }

    private boolean hasAllOf(File met) {
        for (int[] entry : readMetrics(met)) {
            if (entry[0] > 32 && !glyphs.containsKey((char) entry[0])) return false;
        }
        return true;
    }

    private void addPage(File met, Map<String, Bitmap> pages) {
        String pageName = met.getName().substring(0, met.getName().length() - 4);
        Bitmap page = pages.get(pageName);
        if (page == null) return;
        for (int[] entry : readMetrics(met)) {
            char c = (char) entry[0];
            if (c <= 32 || glyphs.containsKey(c)) continue;
            // The metrics' bounds are inclusive.
            Bitmap mask = extract(page, entry[1], entry[2], entry[3] + 1, entry[4] + 1);
            if (mask != null) glyphs.put(c, new Glyph(mask));
        }
    }

    /** Lines of "code x0 y0 x1 y1 #" after a three-line header. */
    private static java.util.List<int[]> readMetrics(File met) {
        java.util.List<int[]> entries = new java.util.ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(met), StandardCharsets.ISO_8859_1))) {
            String line;
            while ((line = in.readLine()) != null) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length < 5) continue;
                try {
                    entries.add(new int[] { Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]), Integer.parseInt(parts[4]) });
                } catch (NumberFormatException ignored) {
                    // header lines
                }
            }
        } catch (IOException ignored) {
            // treated as an empty page
        }
        return entries;
    }

    /** Coverage mask of the glyph cell, trimmed horizontally to its ink. */
    private static Bitmap extract(Bitmap page, int x0, int y0, int x1, int y1) {
        x1 = Math.min(x1, page.getWidth());
        y1 = Math.min(y1, page.getHeight());
        int w = x1 - x0, h = y1 - y0;
        if (w <= 0 || h <= 0) return null;
        int[] pixels = new int[w * h];
        page.getPixels(pixels, 0, w, x0, y0, w, h);
        int left = w, right = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((pixels[y * w + x] & 0xFF) > 40) { // blue channel ~ grey level
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                }
            }
        }
        if (right < left) return null;
        int tw = right - left + 1;
        Bitmap mask = Bitmap.createBitmap(tw, h, Bitmap.Config.ALPHA_8);
        int[] out = new int[tw * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < tw; x++) {
                int p = pixels[y * w + left + x];
                int grey = Math.max((p >> 16) & 0xFF, Math.max((p >> 8) & 0xFF, p & 0xFF));
                int alpha = grey * ((p >>> 24) & 0xFF) / 255;
                out[y * tw + x] = alpha << 24;
            }
        }
        mask.setPixels(out, 0, tw, 0, 0, tw, h);
        return mask;
    }

    float measure(String text, float height) {
        float scale = height / CELL_HEIGHT;
        float width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += advance(text.charAt(i)) * scale;
        }
        return width;
    }

    private float advance(char c) {
        Glyph glyph = glyphs.get(c);
        if (glyph == null) glyph = glyphs.get(Character.toUpperCase(c));
        return glyph != null ? glyph.advance : SPACE_ADVANCE;
    }

    /**
     * Draws text whose cell spans [top, top + height]. A transparent outline colour draws
     * without the outline. Returns the drawn width.
     */
    float draw(Canvas canvas, String text, float x, float top, float height, Align align, int color, int outline) {
        float width = measure(text, height);
        if (align == Align.CENTER) x -= width / 2;
        else if (align == Align.RIGHT) x -= width;
        float scale = height / CELL_HEIGHT;
        if ((outline >>> 24) != 0) {
            float o = Math.max(1.5f, height * 0.075f);
            paint.setColor(outline);
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx != 0 || dy != 0) drawRun(canvas, text, x + dx * o, top + dy * o, scale);
                }
            }
        }
        paint.setColor(color);
        drawRun(canvas, text, x, top, scale);
        return width;
    }

    private void drawRun(Canvas canvas, String text, float x, float top, float scale) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Glyph glyph = glyphs.get(c);
            if (glyph == null) glyph = glyphs.get(Character.toUpperCase(c));
            if (glyph != null) {
                dst.set(x, top, x + glyph.mask.getWidth() * scale, top + glyph.mask.getHeight() * scale);
                canvas.drawBitmap(glyph.mask, null, dst, paint);
            }
            x += advance(c) * scale;
        }
    }
}
