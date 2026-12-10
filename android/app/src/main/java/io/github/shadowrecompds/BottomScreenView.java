package io.github.shadowrecompds;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.Choreographer;
import android.view.Display;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

/**
 * The bottom-screen UI: a tab bar over one content page, redrawn up to 60 times a second from
 * the latest {@link GameState}: an enemy radar, the story route chart and a status page.
 * It's dressed in the game's own art and font ({@link GameArt}), read from the user's game
 * files, and falls back to plain shapes and the system font until (or unless) that loads.
 */
public class BottomScreenView extends View {

    private static final String[] TAB_TITLES = { "RADAR", "STORY ROUTE", "FPS" };
    private static final int TAB_RADAR = 0;
    private static final int TAB_ROUTE = 1;
    private static final int TAB_STATUS = 2;

    private static final int COLOR_BACKGROUND = 0xFF0B0B0F;
    private static final int COLOR_PANEL = 0xFF16161C;
    private static final int COLOR_RED = 0xFFC8102E;      // Shadow's red, as in the menus
    private static final int COLOR_ROUTE_BLUE = 0xFF3C8DDC;
    private static final int COLOR_TEXT = 0xFFF4F4F4;
    private static final int COLOR_TEXT_DIM = 0xFFA4A4AE;
    private static final int COLOR_OUTLINE = 0xE0000000;

    private final GameState state = new GameState();
    private final GameArt art;
    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final ColorFilter dimFilter = new LightingColorFilter(0xFF707078, 0);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    /** Redraws at most this often; more is wasted power on a 120 Hz panel. */
    private static final float MAX_REDRAW_RATE = 60f;
    /** The FPS tab only shows a number: 10 redraws a second. */
    private static final int STATUS_REDRAW_DIVISOR = 6;

    // What doesn't change from frame to frame (backdrop, tab bar, radar dial, route chart) is
    // drawn once into this bitmap and reused while its key stays the same; each frame then only
    // draws the moving parts over it. Redrawing it all at 60 Hz kept the bottom screen's render
    // thread at up to 60% of a core.
    private Bitmap layer;
    private Canvas layerCanvas;
    private String layerKey;

    private int selectedTab = TAB_RADAR;
    private boolean attached;
    private int vsyncCount;

    // Runs on every vsync while attached; invalidates on every n-th one so the view redraws
    // at the panel's rate divided down to at most MAX_REDRAW_RATE (every other vsync at 120 Hz).
    private final Choreographer.FrameCallback redrawTick = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!attached) return;
            Display display = getDisplay();
            float rate = display != null ? display.getRefreshRate() : MAX_REDRAW_RATE;
            int divisor = Math.max(1, Math.round(rate / MAX_REDRAW_RATE));
            if (selectedTab == TAB_STATUS) divisor *= STATUS_REDRAW_DIVISOR;
            if (++vsyncCount >= divisor) {
                vsyncCount = 0;
                invalidate();
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };
    private boolean stateReady;
    private int lastFrame = -1;
    private long lastFrameChangeNanos;

    public BottomScreenView(Context context) {
        super(context);
        art = GameArt.get(context);
        dp = context.getResources().getDisplayMetrics().density;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        Choreographer.getInstance().postFrameCallback(redrawTick);
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        Choreographer.getInstance().removeFrameCallback(redrawTick);
        super.onDetachedFromWindow();
    }

    public void selectTab(int tab) {
        selectedTab = Math.floorMod(tab, TAB_TITLES.length);
        invalidate();
    }

    public int getSelectedTab() {
        return selectedTab;
    }

    private float tabBarHeight() {
        return 60 * dp;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (event.getY() < tabBarHeight()) {
                selectTab((int) (event.getX() / (getWidth() / (float) TAB_TITLES.length)));
                performClick();
            } else if (selectedTab == TAB_RADAR) {
                radarRange = (radarRange + 1) % RADAR_RANGES.length;
                performClick();
            }
            return true;
        }
        return event.getActionMasked() == MotionEvent.ACTION_UP || super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        stateReady = state.update();
        long now = System.nanoTime();
        if (state.frame != lastFrame) {
            lastFrame = state.frame;
            lastFrameChangeNanos = now;
        }

        float top = tabBarHeight();
        int[] counts = selectedTab == TAB_RADAR ? countEnemies() : null;
        String key = layerKey(counts);
        Canvas still = beginLayer(key);
        if (still != null) {
            switch (selectedTab) {
                case TAB_RADAR:
                    drawBackground(still, art.radarBackground, 0x80000000);
                    drawRadarDial(still, top, counts);
                    break;
                case TAB_ROUTE:
                    drawBackground(still, art.routeBackground, 0x40000000);
                    drawRoute(still, top, false);
                    break;
                default:
                    drawBackground(still, art.statusBackground, 0xB0000000);
                    break;
            }
            drawTabBar(still);
        }
        canvas.drawBitmap(layer, 0, 0, null);

        switch (selectedTab) {
            case TAB_RADAR:
                drawRadarMarks(canvas, top);
                break;
            case TAB_ROUTE:
                drawRoute(canvas, top, true);
                break;
            default:
                drawStatus(canvas, top, now);
                break;
        }
    }

    /**
     * Everything the still layer of the current tab depends on. Art arrives in the background,
     * so whether each piece has loaded is part of the key.
     */
    private String layerKey(int[] counts) {
        StringBuilder key = new StringBuilder();
        key.append(selectedTab).append('|').append(getWidth()).append('x').append(getHeight())
            .append('|').append(art.font != null).append(art.stoneTiles != null).append(art.blueTile != null)
            .append(art.radarBackground != null).append(art.routeBackground != null).append(art.statusBackground != null)
            .append(art.storyRouteTitle != null).append(art.endingStones != null);
        if (selectedTab == TAB_RADAR) {
            key.append('|').append(radarRange).append('|').append(state.playerValid);
            for (int count : counts) key.append(',').append(count);
        } else if (selectedTab == TAB_ROUTE) {
            int last = 0;
            key.append('|');
            for (int i = 0; i < state.routeCount; i++) {
                key.append(state.route[i]).append(',');
                if (StoryRoute.onChart(state.route[i]) || state.route[i] == StoryRoute.LAST_STORY) last = state.route[i];
            }
            key.append('|').append(state.routeNext[0]).append(',').append(state.routeNext[1]).append(',').append(state.routeNext[2]);
            key.append('|').append(art.stageTitle(last) != null);
            key.append(StoryRoute.onChart(last) && art.missionIcons(last) != null);
        }
        return key.toString();
    }

    /** A cleared canvas for the still layer when it must be redrawn for this key, else null. */
    private Canvas beginLayer(String key) {
        if (layer == null || layer.getWidth() != getWidth() || layer.getHeight() != getHeight()) {
            layer = Bitmap.createBitmap(Math.max(1, getWidth()), Math.max(1, getHeight()), Bitmap.Config.ARGB_8888);
            layerCanvas = new Canvas(layer);
            layerKey = null;
        }
        if (key.equals(layerKey)) return null;
        layerKey = key;
        layer.eraseColor(0);
        return layerCanvas;
    }

    // ---- Shared drawing ----

    /** Fills the view with the bitmap, cropped to cover it, under a darkening veil. */
    private void drawBackground(Canvas canvas, Bitmap bitmap, int veil) {
        canvas.drawColor(COLOR_BACKGROUND);
        if (bitmap != null) {
            float scale = Math.max(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight());
            float w = bitmap.getWidth() * scale, h = bitmap.getHeight() * scale;
            rect.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
            bitmapPaint.setColorFilter(null);
            canvas.drawBitmap(bitmap, null, rect, bitmapPaint);
            canvas.drawColor(veil);
        }
    }

    private void drawBitmap(Canvas canvas, Bitmap bitmap, float left, float top, float right, float bottom, ColorFilter filter) {
        rect.set(left, top, right, bottom);
        bitmapPaint.setColorFilter(filter);
        canvas.drawBitmap(bitmap, null, rect, bitmapPaint);
        bitmapPaint.setColorFilter(null);
    }

    /** Draws the bitmap scaled to fit (w, h) around its centre; returns its drawn width. */
    private float drawFitted(Canvas canvas, Bitmap bitmap, float centerX, float centerY, float w, float h) {
        float scale = Math.min(w / bitmap.getWidth(), h / bitmap.getHeight());
        float bw = bitmap.getWidth() * scale, bh = bitmap.getHeight() * scale;
        drawBitmap(canvas, bitmap, centerX - bw / 2, centerY - bh / 2, centerX + bw / 2, centerY + bh / 2, null);
        return bw;
    }

    /** Text in the game's font when it's loaded; the cell spans [top, top + height]. */
    private float drawText(Canvas canvas, String value, float x, float top, float height, GameFont.Align align, int color) {
        GameFont font = art.font;
        if (font != null) {
            return font.draw(canvas, value, x, top, height, align, color, COLOR_OUTLINE);
        }
        text.setTextSize(height * 0.8f);
        text.setColor(color);
        text.setTextAlign(align == GameFont.Align.LEFT ? Paint.Align.LEFT
            : align == GameFont.Align.CENTER ? Paint.Align.CENTER : Paint.Align.RIGHT);
        canvas.drawText(value, x, top + height * 0.78f, text);
        return text.measureText(value);
    }

    private float measureText(String value, float height) {
        GameFont font = art.font;
        if (font != null) return font.measure(value, height);
        text.setTextSize(height * 0.8f);
        return text.measureText(value);
    }

    private void drawTabBar(Canvas canvas) {
        float height = tabBarHeight();
        float tabWidth = getWidth() / (float) TAB_TITLES.length;
        Bitmap[] stones = art.stoneTiles;
        Bitmap blue = art.blueTile;

        if (stones == null || blue == null) {
            fill.setColor(COLOR_PANEL);
            canvas.drawRect(0, 0, getWidth(), height, fill);
        }
        float inset = 4 * dp;
        for (int i = 0; i < TAB_TITLES.length; i++) {
            boolean selected = i == selectedTab;
            float left = tabWidth * i + inset, right = tabWidth * (i + 1) - inset;
            if (stones != null && blue != null) {
                drawBitmap(canvas, selected ? blue : stones[i], left, inset, right, height - inset,
                    selected ? null : dimFilter);
            } else if (selected) {
                fill.setColor(COLOR_RED);
                canvas.drawRect(left + 8 * dp, height - 4 * dp, right - 8 * dp, height, fill);
            }
            float textHeight = 26 * dp;
            drawText(canvas, TAB_TITLES[i], tabWidth * (i + 0.5f), (height - textHeight) / 2, textHeight,
                GameFont.Align.CENTER, selected ? COLOR_TEXT : COLOR_TEXT_DIM);
        }
    }

    // ---- Radar ----

    // Radar ranges in game units (around one per centimetre); tapping the radar cycles them.
    private static final float[] RADAR_RANGES = { 1000f, 2000f, 4000f, 8000f };
    private static final float HEIGHT_MARK = 200f;

    private static final int COLOR_BLACK_ARMS = 0xFFE0303F;
    private static final int COLOR_GUN = 0xFF3C8DDC;
    private static final int COLOR_EGGMAN = 0xFFF0B428;
    private static final int COLOR_ARTIFICIAL_CHAOS = 0xFF3CD2A0;
    private static final int COLOR_OTHER_ENEMY = 0xFFB0B0B8;

    private int radarRange = 1;
    private Bitmap ringBitmap;
    private BitmapShader ringShader;

    private static int enemyColor(int kind) {
        switch (kind) {
            case GameState.ENEMY_BLACK_ARMS: return COLOR_BLACK_ARMS;
            case GameState.ENEMY_GUN: return COLOR_GUN;
            case GameState.ENEMY_EGGMAN: return COLOR_EGGMAN;
            case GameState.ENEMY_ARTIFICIAL_CHAOS: return COLOR_ARTIFICIAL_CHAOS;
            default: return COLOR_OTHER_ENEMY;
        }
    }

    private static final float RADAR_FOOTER_DP = 44;

    private float radarCenterY(float top) {
        return top + (getHeight() - top - RADAR_FOOTER_DP * dp) / 2f + 6 * dp;
    }

    private float radarRadius(float top) {
        return Math.min(getWidth(), getHeight() - top - RADAR_FOOTER_DP * dp) / 2f - 18 * dp;
    }

    /** Enemies by kind (GameState.ENEMY_*), for the legend. */
    private int[] countEnemies() {
        int[] counts = new int[GameState.ENEMY_KIND_COUNT];
        if (state.playerValid) {
            for (int i = 0; i < state.enemyCount; i++) {
                int kind = (int) state.enemies[i * 4 + 3];
                counts[kind > 0 && kind < GameState.ENEMY_KIND_COUNT ? kind : GameState.ENEMY_OTHER]++;
            }
        }
        return counts;
    }

    /** The radar's still parts: dial, rim, range labels and the legend. */
    private void drawRadarDial(Canvas canvas, float top, int[] counts) {
        float footer = RADAR_FOOTER_DP * dp;
        float centerX = getWidth() / 2f;
        float centerY = radarCenterY(top);
        float radius = radarRadius(top);
        float range = RADAR_RANGES[radarRange];

        fill.setColor(0xC00C0C10);
        canvas.drawCircle(centerX, centerY, radius, fill);

        stroke.setStrokeWidth(2 * dp);
        stroke.setColor(0x60B4B4BE);
        for (int ring = 1; ring < 3; ring++) {
            canvas.drawCircle(centerX, centerY, radius * ring / 3f, stroke);
        }
        stroke.setColor(0x30B4B4BE);
        canvas.drawLine(centerX - radius, centerY, centerX + radius, centerY, stroke);
        canvas.drawLine(centerX, centerY - radius, centerX, centerY + radius, stroke);

        drawRadarRim(canvas, centerX, centerY, radius);

        float labelHeight = 17 * dp;
        for (int ring = 1; ring <= 3; ring++) {
            drawText(canvas, String.valueOf(Math.round(range * ring / 3f)), centerX + 6 * dp,
                centerY - radius * ring / 3f + 4 * dp, labelHeight, GameFont.Align.LEFT, COLOR_TEXT_DIM);
        }

        float textHeight = 22 * dp;
        float textTop = getHeight() - footer + (footer - textHeight) / 2;
        if (!state.playerValid) {
            drawText(canvas, "No player in this scene", 16 * dp, textTop, textHeight, GameFont.Align.LEFT, COLOR_TEXT_DIM);
        } else {
            drawLegendRow(canvas, textTop, textHeight, counts);
        }
        drawText(canvas, "Range " + Math.round(range), getWidth() - 16 * dp, top + 10 * dp,
            textHeight, GameFont.Align.RIGHT, COLOR_TEXT);
        drawText(canvas, "tap to change", getWidth() - 16 * dp, top + 12 * dp + textHeight,
            17 * dp, GameFont.Align.RIGHT, COLOR_TEXT_DIM);
    }

    /** The radar's moving parts, over the dial: the sweep, the enemies and the player. */
    private void drawRadarMarks(Canvas canvas, float top) {
        float centerX = getWidth() / 2f;
        float centerY = radarCenterY(top);
        float radius = radarRadius(top);
        float range = RADAR_RANGES[radarRange];

        // Sweep, stopping short of the rim it used to pass under.
        double sweep = (System.nanoTime() / 1e9) * Math.PI;
        float sweepLength = radius - 7 * dp;
        stroke.setColor(0x80C8102E);
        stroke.setStrokeWidth(4 * dp);
        canvas.drawLine(centerX, centerY, centerX + (float) Math.sin(sweep) * sweepLength,
            centerY - (float) Math.cos(sweep) * sweepLength, stroke);

        if (state.playerValid) {
            // Heading-up: the camera looks towards the top of the radar. Without a camera,
            // world +Z is up.
            float fx = state.cameraValid ? state.cameraForwardX : 0f;
            float fz = state.cameraValid ? state.cameraForwardZ : 1f;
            float rx = state.cameraValid ? state.cameraRightX : 1f;
            float rz = state.cameraValid ? state.cameraRightZ : 0f;
            float scale = radius / range;

            for (int i = state.enemyCount - 1; i >= 0; i--) { // nearest drawn last, on top
                float dx = state.enemies[i * 4] - state.playerX;
                float dy = state.enemies[i * 4 + 1] - state.playerY;
                float dz = state.enemies[i * 4 + 2] - state.playerZ;
                int kind = (int) state.enemies[i * 4 + 3];

                float forward = dx * fx + dz * fz;
                float right = dx * rx + dz * rz;
                float distance = (float) Math.hypot(forward, right);
                boolean inRange = distance <= range;
                float clamp = inRange ? 1f : range / distance;
                float x = centerX + right * clamp * scale;
                float y = centerY - forward * clamp * scale;

                int color = enemyColor(kind);
                if (inRange) {
                    drawEnemyMark(canvas, x, y, 9 * dp, color);
                    if (Math.abs(dy) > HEIGHT_MARK) {
                        drawTriangle(canvas, x, y - 16 * dp * Math.signum(dy), 5 * dp, dy > 0, color);
                    }
                } else {
                    fill.setColor((color & 0x00FFFFFF) | 0x90000000);
                    canvas.drawCircle(x, y, 4 * dp, fill);
                }
            }
        }

        // The player at the centre, facing up: a black arrow edged in Shadow's red.
        drawPlayerMark(canvas, centerX, centerY, 15 * dp);
    }

    /** The radar's rim: a band of the route screen's stone, edged in black. */
    private void drawRadarRim(Canvas canvas, float centerX, float centerY, float radius) {
        Bitmap[] stones = art.stoneTiles;
        float width = 9 * dp;
        stroke.setColor(0xFF000000);
        stroke.setStrokeWidth(width + 4 * dp);
        canvas.drawCircle(centerX, centerY, radius, stroke);
        if (stones != null) {
            if (ringBitmap != stones[1]) {
                ringBitmap = stones[1];
                // The tile's middle, without its rounded black border.
                Bitmap middle = Bitmap.createBitmap(ringBitmap, 8, 6, ringBitmap.getWidth() - 16, ringBitmap.getHeight() - 12);
                ringShader = new BitmapShader(middle, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
            }
            stroke.setShader(ringShader);
            stroke.setColor(0xFFFFFFFF);
        } else {
            stroke.setColor(0xFF8A8A94);
        }
        stroke.setStrokeWidth(width);
        canvas.drawCircle(centerX, centerY, radius, stroke);
        stroke.setShader(null);
    }

    private void drawEnemyMark(Canvas canvas, float x, float y, float size, int color) {
        fill.setColor(0xFF000000);
        canvas.drawCircle(x, y, size + 2.5f * dp, fill);
        fill.setColor(color);
        canvas.drawCircle(x, y, size, fill);
        fill.setColor(0x60FFFFFF);
        canvas.drawCircle(x - size * 0.3f, y - size * 0.3f, size * 0.35f, fill);
    }

    private void drawPlayerMark(Canvas canvas, float x, float y, float size) {
        path.reset();
        path.moveTo(x, y - size);
        path.lineTo(x + size * 0.75f, y + size * 0.8f);
        path.lineTo(x, y + size * 0.4f);
        path.lineTo(x - size * 0.75f, y + size * 0.8f);
        path.close();
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(0xFF000000);
        stroke.setStrokeWidth(6 * dp);
        canvas.drawPath(path, stroke);
        stroke.setColor(state.playerValid ? COLOR_RED : 0xFF606068);
        stroke.setStrokeWidth(3 * dp);
        canvas.drawPath(path, stroke);
        fill.setColor(0xFF141418);
        canvas.drawPath(path, fill);
    }

    private static final int[] LEGEND_KINDS = {
        GameState.ENEMY_BLACK_ARMS, GameState.ENEMY_GUN, GameState.ENEMY_EGGMAN,
        GameState.ENEMY_ARTIFICIAL_CHAOS, GameState.ENEMY_OTHER,
    };
    private static final String[] LEGEND_LABELS = { "Other", "Black Arms", "GUN", "Eggman", "Artificial Chaos" };

    /**
     * The legend under the radar: every faction always, unknown enemies only while there are
     * some. If that's wider than the screen, it's scaled down to fit.
     */
    private void drawLegendRow(Canvas canvas, float top, float height, int[] counts) {
        boolean[] shown = new boolean[GameState.ENEMY_KIND_COUNT];
        float width = 0;
        for (int kind : LEGEND_KINDS) {
            shown[kind] = kind != GameState.ENEMY_OTHER || counts[kind] > 0;
            if (shown[kind]) width += legendWidth(LEGEND_LABELS[kind], counts[kind], height, 1f);
        }
        width -= LEGEND_GAP_DP * dp; // no gap after the last entry
        float scale = Math.min(1f, (getWidth() - 32 * dp) / Math.max(1f, width));

        float x = 16 * dp;
        float scaledHeight = height * scale;
        float scaledTop = top + (height - scaledHeight) / 2;
        for (int kind : LEGEND_KINDS) {
            if (shown[kind]) {
                x = drawLegend(canvas, x, scaledTop, scaledHeight, scale, enemyColor(kind),
                    LEGEND_LABELS[kind], counts[kind]);
            }
        }
    }

    private static final float LEGEND_MARK_DP = 20;
    private static final float LEGEND_GAP_DP = 22;

    private float legendWidth(String label, int count, float height, float scale) {
        return (LEGEND_MARK_DP + LEGEND_GAP_DP) * dp * scale + measureText(label + " " + count, height * scale);
    }

    private float drawLegend(Canvas canvas, float x, float top, float height, float scale, int color, String label, int count) {
        drawEnemyMark(canvas, x + 7 * dp * scale, top + height / 2, 6 * dp * scale, color);
        float width = drawText(canvas, label + " " + count, x + LEGEND_MARK_DP * dp * scale, top, height, GameFont.Align.LEFT, COLOR_TEXT);
        return x + (LEGEND_MARK_DP + LEGEND_GAP_DP) * dp * scale + width;
    }

    private void drawTriangle(Canvas canvas, float x, float y, float size, boolean up, int color) {
        float tip = up ? -size : size;
        path.reset();
        path.moveTo(x, y + tip);
        path.lineTo(x - size * 0.8f, y - tip * 0.7f);
        path.lineTo(x + size * 0.8f, y - tip * 0.7f);
        path.close();
        fill.setColor(color);
        canvas.drawPath(path, fill);
    }

    // ---- Story route ----

    /**
     * The route chart. The still pass draws it all with the current stage plain blue; the
     * pulse pass draws just the current stage's pulsing tile over that.
     */
    private void drawRoute(Canvas canvas, float top, boolean pulseOnly) {
        float pad = 14 * dp;
        float headerHeight = 66 * dp;
        float chartTop = top + headerHeight;
        int columns = StoryRoute.LEVELS + 1; // + the endings
        float columnWidth = (getWidth() - pad * 2) / columns;
        float rowHeight = (getHeight() - chartTop - pad) / StoryRoute.COLUMNS;
        float boxWidth = columnWidth * 0.84f;
        float boxHeight = Math.min(rowHeight * 0.7f, boxWidth * 0.62f);

        // The stages of this playthrough on the chart (bosses sit between them, off the chart).
        int[] stages = new int[GameState.MAX_ROUTE];
        int pathCount = 0;
        int current = 0;
        for (int i = 0; i < state.routeCount; i++) {
            int id = state.route[i];
            current = id;
            if (StoryRoute.onChart(id) || id == StoryRoute.LAST_STORY) {
                stages[pathCount++] = id;
            }
        }
        int last = pathCount > 0 ? stages[pathCount - 1] : 0;

        if (pulseOnly) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(System.nanoTime() / 1e9 * Math.PI * 2);
            if (last == StoryRoute.LAST_STORY) {
                drawStageTile(canvas, last, 0, nodeX(StoryRoute.LEVELS, columnWidth, pad),
                    nodeY(2, rowHeight, chartTop), boxWidth, boxHeight, true, true, true, pulse, true);
            } else if (StoryRoute.onChart(last)) {
                int level = StoryRoute.level(last), c = StoryRoute.column(last);
                drawStageTile(canvas, last, level * 5 + c, nodeX(level, columnWidth, pad), nodeY(c, rowHeight, chartTop),
                    boxWidth, boxHeight, true, true, true, pulse, true);
            }
            return;
        }

        // Lattice, then the route taken on top.
        for (int level = 0; level + 1 < StoryRoute.LEVELS; level++) {
            for (int c = 0; c < StoryRoute.COLUMNS; c++) {
                if (StoryRoute.GRID[level][c] == 0) continue;
                for (int next = c - 1; next <= c + 1; next++) {
                    if (next < 0 || next >= StoryRoute.COLUMNS || StoryRoute.GRID[level + 1][next] == 0) continue;
                    drawRouteLine(canvas, nodeX(level, columnWidth, pad), nodeY(c, rowHeight, chartTop),
                        nodeX(level + 1, columnWidth, pad), nodeY(next, rowHeight, chartTop), false);
                }
            }
        }
        // Final stages to their endings.
        for (int c = 0; c < StoryRoute.COLUMNS; c++) {
            for (int e = 0; e < 2; e++) {
                drawRouteLine(canvas, nodeX(StoryRoute.LEVELS - 1, columnWidth, pad), nodeY(c, rowHeight, chartTop),
                    nodeX(StoryRoute.LEVELS, columnWidth, pad), endingY(c * 2 + e, rowHeight, chartTop), false);
            }
        }
        for (int i = 1; i < pathCount; i++) {
            int from = stages[i - 1];
            int to = stages[i];
            if (!StoryRoute.onChart(from) || !StoryRoute.onChart(to)) continue;
            drawRouteLine(canvas, nodeX(StoryRoute.level(from), columnWidth, pad), nodeY(StoryRoute.column(from), rowHeight, chartTop),
                nodeX(StoryRoute.level(to), columnWidth, pad), nodeY(StoryRoute.column(to), rowHeight, chartTop), true);
        }

        // Where each of the current stage's missions leads.
        int[] nextStage = new int[3];
        for (int m = 0; m < 3; m++) {
            nextStage[m] = StoryRoute.onChart(last) ? state.routeNext[m] : GameState.ROUTE_NONE;
        }

        Bitmap[] icons = StoryRoute.onChart(last) ? art.missionIcons(last) : null;

        // Stage tiles (the current one pulses in the other pass).
        for (int level = 0; level < StoryRoute.LEVELS; level++) {
            for (int c = 0; c < StoryRoute.COLUMNS; c++) {
                int id = StoryRoute.GRID[level][c];
                if (id == 0) continue;
                boolean option = false, iconed = false;
                for (int m = 0; m < 3; m++) {
                    if (id != nextStage[m]) continue;
                    option = true;
                    iconed |= icons != null && icons[m] != null;
                }
                boolean visited = contains(stages, pathCount, id);
                drawStageTile(canvas, id, level * 5 + c, nodeX(level, columnWidth, pad), nodeY(c, rowHeight, chartTop),
                    boxWidth, boxHeight, visited || option, visited, false, 0f, !iconed);
            }
        }

        // The endings, as round stones; the last story sits over them once it's reached.
        Bitmap[] endings = art.endingStones;
        float stone = Math.min(rowHeight * 0.42f, columnWidth * 0.36f);
        for (int e = 0; e < StoryRoute.COLUMNS * 2; e++) {
            float x = nodeX(StoryRoute.LEVELS, columnWidth, pad), y = endingY(e, rowHeight, chartTop);
            if (endings != null) {
                drawBitmap(canvas, endings[e % endings.length], x - stone / 2, y - stone / 2, x + stone / 2, y + stone / 2, null);
            } else {
                fill.setColor(COLOR_PANEL);
                canvas.drawCircle(x, y, stone / 2, fill);
            }
        }
        if (contains(stages, pathCount, StoryRoute.LAST_STORY)) {
            drawStageTile(canvas, StoryRoute.LAST_STORY, 0, nodeX(StoryRoute.LEVELS, columnWidth, pad),
                nodeY(2, rowHeight, chartTop), boxWidth, boxHeight, true, true, false, 0f, true);
        }

        // Mission icons on the stages they lead to, as the pause menu shows them.
        if (icons != null) {
            float iconSize = Math.min(boxHeight * 1.15f, boxWidth * 0.9f);
            for (int m = 0; m < 3; m++) {
                int target = nextStage[m];
                if (icons[m] == null) continue;
                if (target == GameState.ROUTE_ENDING && StoryRoute.level(last) == StoryRoute.LEVELS - 1) {
                    // A final stage's missions end the story: each final stage has a dark and a
                    // hero mission, shown on its upper and lower ending stone.
                    int ending = StoryRoute.column(last) * 2 + (m == GameState.MISSION_HERO ? 1 : 0);
                    float endingIcon = Math.min(rowHeight * 0.5f, columnWidth * 0.5f); // stones sit half a row apart
                    drawFitted(canvas, icons[m], nodeX(StoryRoute.LEVELS, columnWidth, pad),
                        endingY(ending, rowHeight, chartTop), endingIcon, endingIcon);
                    continue;
                }
                if (!StoryRoute.onChart(target)) continue;
                float x = nodeX(StoryRoute.level(target), columnWidth, pad);
                float y = nodeY(StoryRoute.column(target), rowHeight, chartTop);
                drawFitted(canvas, icons[m], x, y - boxHeight * 0.08f, iconSize, iconSize);
                drawTileName(canvas, target, x, y, boxWidth, boxHeight, true, true);
            }
        }

        drawRouteHeader(canvas, top, headerHeight, pad, pathCount, current, last);
    }

    private void drawRouteHeader(Canvas canvas, float top, float headerHeight, float pad, int pathCount, int current, int last) {
        Bitmap title = art.storyRouteTitle;
        float x = pad;
        if (title != null) {
            x += drawFitted(canvas, title, pad + headerHeight * 0.85f, top + headerHeight / 2 + 2 * dp,
                headerHeight * 1.7f, headerHeight * 0.9f) / 2 + headerHeight * 0.85f + 12 * dp;
        }
        float right = getWidth() - pad;
        float textHeight = 24 * dp;
        if (pathCount == 0) {
            drawText(canvas, "No story in progress", right, top + (headerHeight - textHeight) / 2, textHeight,
                GameFont.Align.RIGHT, COLOR_TEXT_DIM);
            return;
        }

        int level = Math.min(StoryRoute.level(last) + 1, StoryRoute.LEVELS);
        String progress = last == StoryRoute.LAST_STORY ? "Last story" : "Stage " + level + " of " + StoryRoute.LEVELS;
        if (StoryRoute.isBoss(current)) progress = "Boss - " + progress;
        drawText(canvas, progress, right, top + headerHeight / 2 + 4 * dp, 20 * dp, GameFont.Align.RIGHT, COLOR_TEXT_DIM);

        Bitmap plate = art.stageTitle(last);
        float plateTop = top + 6 * dp, plateHeight = headerHeight / 2 - 4 * dp;
        if (plate != null) {
            float h = Math.min(plateHeight * 0.8f, (right - x) * 0.9f * plate.getHeight() / plate.getWidth());
            float w = plate.getWidth() * h / plate.getHeight();
            float plateY = plateTop + (plateHeight - h) / 2;
            drawBitmap(canvas, plate, right - w, plateY, right, plateY + h, null);
        } else {
            drawText(canvas, StoryRoute.name(last).toUpperCase(Locale.US), right, plateTop, plateHeight,
                GameFont.Align.RIGHT, COLOR_TEXT);
        }
    }

    private void drawRouteLine(Canvas canvas, float x0, float y0, float x1, float y1, boolean taken) {
        stroke.setColor(taken ? 0xFF000000 : 0x90000000);
        stroke.setStrokeWidth((taken ? 11 : 6) * dp);
        canvas.drawLine(x0, y0, x1, y1, stroke);
        stroke.setColor(taken ? COLOR_ROUTE_BLUE : 0x80A8A8B4);
        stroke.setStrokeWidth((taken ? 6 : 2.5f) * dp);
        canvas.drawLine(x0, y0, x1, y1, stroke);
    }

    private static boolean contains(int[] values, int count, int value) {
        for (int i = 0; i < count; i++) {
            if (values[i] == value) return true;
        }
        return false;
    }

    private static float nodeX(int level, float columnWidth, float pad) {
        return pad + columnWidth * (level + 0.5f);
    }

    private static float nodeY(int column, float rowHeight, float chartTop) {
        return chartTop + rowHeight * (column + 0.5f);
    }

    private static float endingY(int ending, float rowHeight, float chartTop) {
        return chartTop + rowHeight * StoryRoute.COLUMNS * (ending + 0.5f) / (StoryRoute.COLUMNS * 2);
    }

    private void drawStageTile(Canvas canvas, int id, int variant, float x, float y, float width, float height,
                               boolean lit, boolean visited, boolean current, float pulse, boolean showName) {
        float left = x - width / 2, top = y - height / 2, right = x + width / 2, bottom = y + height / 2;
        Bitmap[] stones = art.stoneTiles;
        Bitmap blue = art.blueTile;
        if (stones != null && blue != null) {
            if (current || visited) {
                // Stages played turn blue, as on the game's own chart; the current one pulses.
                float grow = current ? 2 * dp + 3 * dp * pulse : 0;
                drawBitmap(canvas, blue, left - grow, top - grow, right + grow, bottom + grow, null);
            } else {
                drawBitmap(canvas, stones[variant % stones.length], left, top, right, bottom, lit ? null : dimFilter);
            }
        } else {
            rect.set(left, top, right, bottom);
            fill.setColor(current || visited ? 0xFF1E4F86 : lit ? 0xFF6E6E78 : COLOR_PANEL);
            canvas.drawRoundRect(rect, 8 * dp, 8 * dp, fill);
        }
        if (showName) drawTileName(canvas, id, x, y, width, height, lit || visited || current, false);
    }

    /** The stage's name inside its tile; along the bottom edge when an icon covers the tile. */
    private void drawTileName(Canvas canvas, int id, float x, float y, float width, float height, boolean lit, boolean underIcon) {
        String name = StoryRoute.name(id);
        float textHeight = Math.min(height * 0.3f, 18 * dp);
        int color = lit ? COLOR_TEXT : COLOR_TEXT_DIM;
        int space = name.indexOf(' ');
        boolean twoLines = space > 0 && measureText(name, textHeight) > width * 0.88f;
        if (underIcon) {
            float h = Math.min(textHeight, textHeight * width * 0.95f / Math.max(1f, measureText(name, textHeight)));
            drawText(canvas, name, x, y + height / 2 - h * 0.9f, h, GameFont.Align.CENTER, color);
        } else if (twoLines) {
            drawText(canvas, name.substring(0, space), x, y - textHeight, textHeight, GameFont.Align.CENTER, color);
            drawText(canvas, name.substring(space + 1), x, y, textHeight, GameFont.Align.CENTER, color);
        } else {
            float h = Math.min(textHeight, textHeight * width * 0.9f / Math.max(1f, measureText(name, textHeight)));
            drawText(canvas, name, x, y - h / 2, h, GameFont.Align.CENTER, color);
        }
    }

    // ---- Status ----

    // The FPS tab counts frames the game actually finished over one-second windows, smoothed
    // so redraw timing doesn't make a steady rate flicker by one.
    private static final long FPS_WINDOW_NANOS = 1_000_000_000L;
    private long fpsSampleFrame;
    private long fpsSampleNanos;
    private float measuredFps = -1;

    /** The FPS tab: one big frame-rate number. */
    private void drawStatus(Canvas canvas, float top, long now) {
        float centerX = getWidth() / 2f;
        float centerY = top + (getHeight() - top) / 2f;

        if (!stateReady || state.frame == 0) {
            drawText(canvas, "Waiting for the game...", centerX, centerY - 12 * dp, 24 * dp, GameFont.Align.CENTER, COLOR_TEXT_DIM);
            return;
        }

        long elapsed = now - fpsSampleNanos;
        if (fpsSampleNanos == 0 || elapsed > 3 * FPS_WINDOW_NANOS || state.frame < fpsSampleFrame) {
            // First look, back from another tab, or the game restarted its count: start over.
            fpsSampleFrame = state.frame;
            fpsSampleNanos = now;
            measuredFps = -1;
        } else if (elapsed >= FPS_WINDOW_NANOS) {
            float rate = (state.frame - fpsSampleFrame) * 1e9f / elapsed;
            measuredFps = measuredFps < 0 || Math.abs(rate - measuredFps) > 5 ? rate : measuredFps * 0.6f + rate * 0.4f;
            fpsSampleFrame = state.frame;
            fpsSampleNanos = now;
        }

        boolean stalled = now - lastFrameChangeNanos > FPS_WINDOW_NANOS / 2; // e.g. while loading
        String value = stalled ? "0" : measuredFps < 0 ? "-" : String.valueOf(Math.round(measuredFps));
        // As big as fits: about 55% of the space under the tabs, and three digits within 80% of
        // the width. The game's font has only 24-pixel glyphs, which turn blocky or blobby at this
        // size, so the number uses the system's vector sans-serif, styled like the game's text.
        float numberSize = (getHeight() - top) * 0.56f;
        bigText.setTextSize(numberSize);
        float digitsWidth = bigText.measureText("000");
        if (digitsWidth > getWidth() * 0.8f) numberSize *= getWidth() * 0.8f / digitsWidth;
        float labelSize = numberSize * 0.19f;
        float gap = numberSize * 0.13f;
        float numberCap = numberSize * 0.72f; // digit height for this typeface
        float labelCap = labelSize * 0.72f;
        float baseline = centerY + (numberCap - gap - labelCap) / 2 - 4 * dp;

        drawBigText(canvas, value, centerX, baseline, numberSize, COLOR_TEXT);
        drawBigText(canvas, "FPS", centerX, baseline + gap + labelCap, labelSize, COLOR_TEXT_DIM);
    }

    private final Paint bigText = new Paint(Paint.ANTI_ALIAS_FLAG);
    {
        bigText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bigText.setTextAlign(Paint.Align.CENTER);
        bigText.setStrokeJoin(Paint.Join.ROUND);
    }

    /** Large text, centred on x: a white fill over a dark outline, like the game's own text. */
    private void drawBigText(Canvas canvas, String value, float x, float baseline, float size, int color) {
        bigText.setTextSize(size);
        bigText.setStyle(Paint.Style.STROKE);
        bigText.setStrokeWidth(Math.max(3 * dp, size * 0.07f));
        bigText.setColor(COLOR_OUTLINE);
        canvas.drawText(value, x, baseline, bigText);
        bigText.setStyle(Paint.Style.FILL);
        bigText.setColor(color);
        canvas.drawText(value, x, baseline, bigText);
    }
}
