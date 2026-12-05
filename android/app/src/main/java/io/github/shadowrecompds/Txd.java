package io.github.shadowrecompds;

import android.graphics.Bitmap;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads the textures of an Xbox RenderWare texture dictionary (.txd) from the user's
 * installed game files. Handles the uncompressed, swizzled raster formats the game's 2D
 * art uses: 8- and 4-bit palettes, 8888, 888, 4444, 1555 and 565, plus DXT1/3/5.
 */
final class Txd {

    private static final String TAG = "ShadowRecomp-Txd";

    private static final int CHUNK_TEXTURE_NATIVE = 0x15;

    private static final int FORMAT_1555 = 0x100;
    private static final int FORMAT_565 = 0x200;
    private static final int FORMAT_4444 = 0x300;
    private static final int FORMAT_8888 = 0x500;
    private static final int FORMAT_888 = 0x600;
    private static final int FORMAT_PAL8 = 0x2000;
    private static final int FORMAT_PAL4 = 0x4000;

    private Txd() {}

    /** Texture name to bitmap; empty when the file is missing or unreadable. */
    static Map<String, Bitmap> load(File file) {
        Map<String, Bitmap> textures = new HashMap<>();
        byte[] bytes;
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            bytes = new byte[(int) in.length()];
            in.readFully(bytes);
        } catch (IOException e) {
            Log.w(TAG, "Can't read " + file + ": " + e);
            return textures;
        }

        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 12 + 12 + 4; // dictionary header, its struct header, texture count + device
        while (pos + 12 <= bytes.length) {
            int id = data.getInt(pos);
            int size = data.getInt(pos + 4);
            if (id != CHUNK_TEXTURE_NATIVE || size <= 0) {
                break;
            }
            try {
                readTexture(data, pos + 24, textures);
            } catch (RuntimeException e) {
                Log.w(TAG, "Bad texture in " + file.getName() + ": " + e);
            }
            pos += 12 + size;
        }
        return textures;
    }

    private static void readTexture(ByteBuffer data, int s, Map<String, Bitmap> out) {
        String name = cString(data, s + 8, 32);
        int format = data.getInt(s + 72);
        int width = data.getShort(s + 80) & 0xFFFF;
        int height = data.getShort(s + 82) & 0xFFFF;
        int dxt = data.get(s + 87) & 0xFF;
        int imageSize = data.getInt(s + 88);
        int p = s + 92;

        int[] argb;
        if (dxt != 0) {
            argb = decodeDxt(data, p, width, height, dxt);
        } else if ((format & (FORMAT_PAL8 | FORMAT_PAL4)) != 0) {
            boolean pal4 = (format & FORMAT_PAL4) != 0;
            int entries = pal4 ? 16 : 256;
            int[] palette = new int[entries];
            for (int i = 0; i < entries; i++) {
                palette[i] = bgra(data, p + i * 4);
            }
            p += pal4 ? 128 : 1024; // a 4-bit palette sits in a 32-entry slot
            int[] index = unswizzle(width, height);
            argb = new int[width * height];
            boolean bytePerPixel = !pal4 || imageSize >= width * height;
            for (int i = 0; i < argb.length; i++) {
                int at = index[i];
                int value = bytePerPixel ? data.get(p + at) & 0xFF
                    : (data.get(p + at / 2) >> ((at & 1) * 4)) & 0xF;
                argb[i] = palette[value & (entries - 1)];
            }
        } else {
            int[] index = unswizzle(width, height);
            argb = new int[width * height];
            switch (format & 0xF00) {
                case FORMAT_8888:
                case FORMAT_888:
                    for (int i = 0; i < argb.length; i++) {
                        argb[i] = bgra(data, p + index[i] * 4);
                        if ((format & 0xF00) == FORMAT_888) argb[i] |= 0xFF000000;
                    }
                    break;
                case FORMAT_4444:
                    for (int i = 0; i < argb.length; i++) {
                        int v = data.getShort(p + index[i] * 2) & 0xFFFF;
                        argb[i] = (((v >> 12) & 15) * 17 << 24) | (((v >> 8) & 15) * 17 << 16)
                            | (((v >> 4) & 15) * 17 << 8) | ((v & 15) * 17);
                    }
                    break;
                case FORMAT_1555:
                    for (int i = 0; i < argb.length; i++) {
                        int v = data.getShort(p + index[i] * 2) & 0xFFFF;
                        argb[i] = ((v >> 15) * 255 << 24) | expand5(v >> 10) << 16
                            | expand5(v >> 5) << 8 | expand5(v);
                    }
                    break;
                case FORMAT_565:
                    for (int i = 0; i < argb.length; i++) {
                        int v = data.getShort(p + index[i] * 2) & 0xFFFF;
                        argb[i] = 0xFF000000 | expand5(v >> 11) << 16 | ((v >> 5) & 63) * 255 / 63 << 8 | expand5(v);
                    }
                    break;
                default:
                    Log.w(TAG, "Unsupported raster format 0x" + Integer.toHexString(format) + " for " + name);
                    return;
            }
        }
        out.put(name, Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888));
    }

    private static int expand5(int v) {
        return (v & 31) * 255 / 31;
    }

    private static int bgra(ByteBuffer data, int at) {
        int b = data.get(at) & 0xFF, g = data.get(at + 1) & 0xFF, r = data.get(at + 2) & 0xFF, a = data.get(at + 3) & 0xFF;
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static String cString(ByteBuffer data, int at, int max) {
        int end = 0;
        while (end < max && data.get(at + end) != 0) end++;
        byte[] chars = new byte[end];
        for (int i = 0; i < end; i++) chars[i] = data.get(at + i);
        return new String(chars, StandardCharsets.ISO_8859_1);
    }

    /** For each pixel (row-major), its position in the Xbox's Morton-ordered (swizzled) buffer. */
    private static int[] unswizzle(int width, int height) {
        int xMask = 0, yMask = 0;
        int bit = 1;
        for (int w = width - 1, h = height - 1; w != 0 || h != 0; ) {
            if (w != 0) { xMask |= bit; bit <<= 1; w >>= 1; }
            if (h != 0) { yMask |= bit; bit <<= 1; h >>= 1; }
        }
        int[] xs = new int[width];
        int[] ys = new int[height];
        for (int x = 0; x < width; x++) xs[x] = deposit(x, xMask);
        for (int y = 0; y < height; y++) ys[y] = deposit(y, yMask);
        int[] index = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                index[y * width + x] = ys[y] | xs[x];
            }
        }
        return index;
    }

    private static int deposit(int value, int mask) {
        int result = 0;
        for (int m = 1, v = 1; m != 0 && m <= mask; m <<= 1) {
            if ((mask & m) != 0) {
                if ((value & v) != 0) result |= m;
                v <<= 1;
            }
        }
        return result;
    }

    private static int[] decodeDxt(ByteBuffer data, int p, int width, int height, int dxt) {
        int kind = dxt == 0xC ? 1 : dxt <= 0xE ? 3 : 5;
        int blockSize = kind == 1 ? 8 : 16;
        int[] argb = new int[width * height];
        int[] colors = new int[4];
        int[] alpha = new int[16];
        for (int by = 0; by < height; by += 4) {
            for (int bx = 0; bx < width; bx += 4, p += blockSize) {
                int c = p;
                if (kind == 3) {
                    long bits = data.getLong(p);
                    for (int i = 0; i < 16; i++) alpha[i] = (int) ((bits >> (4 * i)) & 15) * 17;
                    c += 8;
                } else if (kind == 5) {
                    int a0 = data.get(p) & 0xFF, a1 = data.get(p + 1) & 0xFF;
                    long bits = 0;
                    for (int i = 0; i < 6; i++) bits |= (long) (data.get(p + 2 + i) & 0xFF) << (8 * i);
                    for (int i = 0; i < 16; i++) {
                        int code = (int) ((bits >> (3 * i)) & 7);
                        int a;
                        if (code == 0) a = a0;
                        else if (code == 1) a = a1;
                        else if (a0 > a1) a = ((8 - code) * a0 + (code - 1) * a1) / 7;
                        else if (code < 6) a = ((6 - code) * a0 + (code - 1) * a1) / 5;
                        else a = code == 6 ? 0 : 255;
                        alpha[i] = a;
                    }
                    c += 8;
                }
                int c0 = data.getShort(c) & 0xFFFF, c1 = data.getShort(c + 2) & 0xFFFF;
                int bits = data.getInt(c + 4);
                colors[0] = rgb565(c0);
                colors[1] = rgb565(c1);
                if (c0 > c1 || kind != 1) {
                    colors[2] = mix(colors[0], colors[1], 2, 1, 3);
                    colors[3] = mix(colors[0], colors[1], 1, 2, 3);
                } else {
                    colors[2] = mix(colors[0], colors[1], 1, 1, 2);
                    colors[3] = 0;
                }
                for (int i = 0; i < 16; i++) {
                    int x = bx + (i & 3), y = by + (i >> 2);
                    if (x >= width || y >= height) continue;
                    int color = colors[(bits >> (2 * i)) & 3];
                    if (kind != 1) color = (color & 0x00FFFFFF) | alpha[i] << 24;
                    argb[y * width + x] = color;
                }
            }
        }
        return argb;
    }

    private static int rgb565(int v) {
        return 0xFF000000 | expand5(v >> 11) << 16 | ((v >> 5) & 63) * 255 / 63 << 8 | expand5(v);
    }

    private static int mix(int a, int b, int wa, int wb, int total) {
        int r = (((a >> 16) & 0xFF) * wa + ((b >> 16) & 0xFF) * wb) / total;
        int g = (((a >> 8) & 0xFF) * wa + ((b >> 8) & 0xFF) * wb) / total;
        int bl = ((a & 0xFF) * wa + (b & 0xFF) * wb) / total;
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
