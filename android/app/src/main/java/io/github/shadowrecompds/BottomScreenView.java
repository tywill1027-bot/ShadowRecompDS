package io.github.shadowrecompds;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

/**
 * The bottom-screen UI: a tab bar over one content page, redrawn every display frame from
 * the latest {@link GameState}: an enemy radar, the story route chart and a status page.
 */
public class BottomScreenView extends View {

    private static final String[] TAB_TITLES = { "RADAR", "STORY ROUTE", "STATUS" };
    private static final int TAB_RADAR = 0;
    private static final int TAB_ROUTE = 1;
    private static final int TAB_STATUS = 2;

    private static final int COLOR_BACKGROUND = 0xFF0B0B0F;
    private static final int COLOR_PANEL = 0xFF16161C;
    private static final int COLOR_ACCENT = 0xFFC8102E;
    private static final int COLOR_TEXT = 0xFFECECEC;
    private static final int COLOR_TEXT_DIM = 0xFF8A8A94;

    private final GameState state = new GameState();
    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private int selectedTab = TAB_RADAR;
    private boolean stateReady;
    private int lastFrame = -1;
    private long lastFrameChangeNanos;

    public BottomScreenView(Context context) {
        super(context);
        dp = context.getResources().getDisplayMetrics().density;
        stroke.setStyle(Paint.Style.STROKE);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    public void selectTab(int tab) {
        selectedTab = Math.floorMod(tab, TAB_TITLES.length);
        invalidate();
    }

    public int getSelectedTab() {
        return selectedTab;
    }

    private float tabBarHeight() {
        return 56 * dp;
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

        canvas.drawColor(COLOR_BACKGROUND);
        drawTabBar(canvas);

        float top = tabBarHeight();
        switch (selectedTab) {
            case TAB_RADAR: drawRadar(canvas, top); break;
            case TAB_ROUTE: drawRoute(canvas, top); break;
            default: drawStatus(canvas, top, now); break;
        }

        // Redraw on the next display frame while visible.
        postInvalidateOnAnimation();
    }

    private void drawTabBar(Canvas canvas) {
        float height = tabBarHeight();
        float tabWidth = getWidth() / (float) TAB_TITLES.length;

        fill.setColor(COLOR_PANEL);
        canvas.drawRect(0, 0, getWidth(), height, fill);

        text.setTextSize(16 * dp);
        text.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < TAB_TITLES.length; i++) {
            boolean selected = i == selectedTab;
            text.setColor(selected ? COLOR_TEXT : COLOR_TEXT_DIM);
            float centerX = tabWidth * (i + 0.5f);
            canvas.drawText(TAB_TITLES[i], centerX, height / 2 + 6 * dp, text);
            if (selected) {
                fill.setColor(COLOR_ACCENT);
                canvas.drawRect(tabWidth * i + 12 * dp, height - 4 * dp, tabWidth * (i + 1) - 12 * dp, height, fill);
            }
        }
    }

    // Radar ranges in game units (around one per centimetre); tapping the radar cycles them.
    private static final float[] RADAR_RANGES = { 1000f, 2000f, 4000f, 8000f };
    private static final float HEIGHT_MARK = 200f;

    private static final int COLOR_BLACK_ARMS = 0xFFE0384F;
    private static final int COLOR_GUN = 0xFF4FA3FF;
    private static final int COLOR_EGGMAN = 0xFFFFC23D;
    private static final int COLOR_OTHER_ENEMY = 0xFFB0B0B8;

    private int radarRange = 1;

    private static int enemyColor(int kind) {
        switch (kind) {
            case GameState.ENEMY_BLACK_ARMS: return COLOR_BLACK_ARMS;
            case GameState.ENEMY_GUN: return COLOR_GUN;
            case GameState.ENEMY_EGGMAN: return COLOR_EGGMAN;
            default: return COLOR_OTHER_ENEMY;
        }
    }

    private void drawRadar(Canvas canvas, float top) {
        float centerX = getWidth() / 2f;
        float centerY = top + (getHeight() - top) / 2f;
        float radius = Math.min(getWidth(), getHeight() - top) / 2f - 28 * dp;
        float range = RADAR_RANGES[radarRange];

        fill.setColor(COLOR_PANEL);
        canvas.drawCircle(centerX, centerY, radius, fill);

        stroke.setStrokeWidth(2 * dp);
        stroke.setColor(0x55C8102E);
        for (int ring = 1; ring <= 3; ring++) {
            canvas.drawCircle(centerX, centerY, radius * ring / 3f, stroke);
        }
        stroke.setColor(0x33C8102E);
        canvas.drawLine(centerX - radius, centerY, centerX + radius, centerY, stroke);
        canvas.drawLine(centerX, centerY - radius, centerX, centerY + radius, stroke);

        // Sweep
        double sweep = (System.nanoTime() / 1e9) * Math.PI;
        stroke.setColor(0x66C8102E);
        stroke.setStrokeWidth(3 * dp);
        canvas.drawLine(centerX, centerY, centerX + (float) Math.sin(sweep) * radius,
            centerY - (float) Math.cos(sweep) * radius, stroke);

        text.setTextSize(12 * dp);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(COLOR_TEXT_DIM);
        for (int ring = 1; ring <= 3; ring++) {
            canvas.drawText(String.valueOf(Math.round(range * ring / 3f)),
                centerX + 4 * dp, centerY - radius * ring / 3f + 14 * dp, text);
        }

        int[] counts = new int[4];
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
                counts[Math.max(0, Math.min(3, kind))]++;

                float forward = dx * fx + dz * fz;
                float right = dx * rx + dz * rz;
                float distance = (float) Math.hypot(forward, right);
                boolean inRange = distance <= range;
                float clamp = inRange ? 1f : range / distance;
                float x = centerX + right * clamp * scale;
                float y = centerY - forward * clamp * scale;

                int color = enemyColor(kind);
                if (inRange) {
                    fill.setColor(color);
                    canvas.drawCircle(x, y, 8 * dp, fill);
                    if (Math.abs(dy) > HEIGHT_MARK) {
                        drawTriangle(canvas, x, y - 14 * dp * Math.signum(dy), 5 * dp, dy > 0, color);
                    }
                } else {
                    fill.setColor((color & 0x00FFFFFF) | 0x80000000);
                    canvas.drawCircle(x, y, 4 * dp, fill);
                }
            }
        }

        // The player at the centre, facing up.
        drawTriangle(canvas, centerX, centerY, 11 * dp, true, state.playerValid ? COLOR_TEXT : COLOR_TEXT_DIM);

        float textY = getHeight() - 16 * dp;
        text.setTextSize(14 * dp);
        text.setTextAlign(Paint.Align.LEFT);
        if (!state.playerValid) {
            text.setColor(COLOR_TEXT_DIM);
            canvas.drawText("No player in this scene", 16 * dp, textY, text);
        } else {
            float x = 16 * dp;
            x = drawLegend(canvas, x, textY, COLOR_BLACK_ARMS, "Black Arms", counts[GameState.ENEMY_BLACK_ARMS]);
            x = drawLegend(canvas, x, textY, COLOR_GUN, "GUN", counts[GameState.ENEMY_GUN]);
            x = drawLegend(canvas, x, textY, COLOR_EGGMAN, "Eggman", counts[GameState.ENEMY_EGGMAN]);
            if (counts[GameState.ENEMY_OTHER] > 0) {
                drawLegend(canvas, x, textY, COLOR_OTHER_ENEMY, "Other", counts[GameState.ENEMY_OTHER]);
            }
        }

        text.setTextAlign(Paint.Align.RIGHT);
        text.setColor(COLOR_TEXT_DIM);
        canvas.drawText("Range " + Math.round(range) + " · tap to change", getWidth() - 16 * dp, textY, text);
    }

    private float drawLegend(Canvas canvas, float x, float y, int color, String label, int count) {
        fill.setColor(color);
        canvas.drawCircle(x + 6 * dp, y - 5 * dp, 6 * dp, fill);
        text.setColor(COLOR_TEXT);
        String value = label + " " + count;
        canvas.drawText(value, x + 16 * dp, y, text);
        return x + 16 * dp + text.measureText(value) + 20 * dp;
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

    private void drawRoute(Canvas canvas, float top) {
        float pad = 16 * dp;
        float headerHeight = 44 * dp;
        float chartTop = top + headerHeight;
        float columnWidth = (getWidth() - pad * 2) / (StoryRoute.LEVELS + 1); // + The Last Way
        float rowHeight = (getHeight() - chartTop - pad) / StoryRoute.COLUMNS;
        float boxWidth = columnWidth * 0.86f;
        float boxHeight = Math.min(rowHeight * 0.66f, 64 * dp);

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

        // Edges, dim first, then the route taken on top.
        stroke.setStrokeWidth(2 * dp);
        stroke.setColor(0x40FFFFFF);
        for (int level = 0; level + 1 < StoryRoute.LEVELS; level++) {
            for (int c = 0; c < StoryRoute.COLUMNS; c++) {
                if (StoryRoute.GRID[level][c] == 0) continue;
                for (int next = c - 1; next <= c + 1; next++) {
                    if (next < 0 || next >= StoryRoute.COLUMNS || StoryRoute.GRID[level + 1][next] == 0) continue;
                    canvas.drawLine(nodeX(level, columnWidth, pad), nodeY(c, rowHeight, chartTop),
                        nodeX(level + 1, columnWidth, pad), nodeY(next, rowHeight, chartTop), stroke);
                }
            }
        }
        stroke.setStrokeWidth(5 * dp);
        stroke.setColor(COLOR_ACCENT);
        for (int i = 1; i < pathCount; i++) {
            int from = stages[i - 1];
            int to = stages[i];
            if (!StoryRoute.onChart(from) || !StoryRoute.onChart(to)) continue;
            canvas.drawLine(nodeX(StoryRoute.level(from), columnWidth, pad), nodeY(StoryRoute.column(from), rowHeight, chartTop),
                nodeX(StoryRoute.level(to), columnWidth, pad), nodeY(StoryRoute.column(to), rowHeight, chartTop), stroke);
        }

        // Stage boxes.
        int last = pathCount > 0 ? stages[pathCount - 1] : 0;
        float pulse = 0.5f + 0.5f * (float) Math.sin(System.nanoTime() / 1e9 * Math.PI * 2);
        for (int level = 0; level < StoryRoute.LEVELS; level++) {
            for (int c = 0; c < StoryRoute.COLUMNS; c++) {
                int id = StoryRoute.GRID[level][c];
                if (id == 0) continue;
                drawStageBox(canvas, id, nodeX(level, columnWidth, pad), nodeY(c, rowHeight, chartTop),
                    boxWidth, boxHeight, contains(stages, pathCount, id), id == last, pulse);
            }
        }
        drawStageBox(canvas, StoryRoute.LAST_STORY, nodeX(StoryRoute.LEVELS, columnWidth, pad),
            nodeY(2, rowHeight, chartTop), boxWidth, boxHeight,
            contains(stages, pathCount, StoryRoute.LAST_STORY), last == StoryRoute.LAST_STORY, pulse);

        // Header
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(18 * dp);
        if (pathCount == 0) {
            text.setColor(COLOR_TEXT_DIM);
            canvas.drawText("No story in progress", pad, top + 30 * dp, text);
        } else {
            text.setColor(COLOR_TEXT_DIM);
            canvas.drawText("Now", pad, top + 30 * dp, text);
            text.setColor(COLOR_TEXT);
            String now = StoryRoute.isBoss(current) ? StoryRoute.name(last) + "  ·  boss" : StoryRoute.name(last);
            canvas.drawText(now, pad + 52 * dp, top + 30 * dp, text);
            text.setTextAlign(Paint.Align.RIGHT);
            text.setColor(COLOR_TEXT_DIM);
            int level = Math.min(StoryRoute.level(last) + 1, StoryRoute.LEVELS);
            canvas.drawText("Stage " + level + " of " + StoryRoute.LEVELS, getWidth() - pad, top + 30 * dp, text);
        }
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

    private void drawStageBox(Canvas canvas, int id, float x, float y, float width, float height,
                              boolean visited, boolean current, float pulse) {
        rect.set(x - width / 2, y - height / 2, x + width / 2, y + height / 2);
        float corner = 8 * dp;
        fill.setColor(visited ? 0xFF5A0F1C : COLOR_PANEL);
        canvas.drawRoundRect(rect, corner, corner, fill);
        stroke.setStrokeWidth(current ? 3 * dp : 1.5f * dp);
        stroke.setColor(current ? blend(COLOR_ACCENT, 0xFFFFFFFF, pulse) : visited ? COLOR_ACCENT : 0x40FFFFFF);
        canvas.drawRoundRect(rect, corner, corner, stroke);

        String name = StoryRoute.name(id);
        int space = name.indexOf(' ');
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(Math.min(12 * dp, width / 7.5f));
        text.setColor(visited || current ? COLOR_TEXT : COLOR_TEXT_DIM);
        if (space > 0) {
            canvas.drawText(name.substring(0, space), x, y - 2 * dp, text);
            canvas.drawText(name.substring(space + 1), x, y + text.getTextSize(), text);
        } else {
            canvas.drawText(name, x, y + text.getTextSize() / 2.5f, text);
        }
    }

    private static int blend(int a, int b, float t) {
        int ra = (a >> 16) & 0xFF, ga = (a >> 8) & 0xFF, ba = a & 0xFF;
        int rb = (b >> 16) & 0xFF, gb = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | ((int) (ra + (rb - ra) * t) << 16) | ((int) (ga + (gb - ga) * t) << 8) | (int) (ba + (bb - ba) * t);
    }

    private void drawStatus(Canvas canvas, float top, long now) {
        float x = 24 * dp;
        float y = top + 48 * dp;
        float line = 34 * dp;

        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(20 * dp);

        if (!stateReady || state.frame == 0) {
            text.setColor(COLOR_TEXT_DIM);
            canvas.drawText("Waiting for the game…", x, y, text);
            return;
        }

        boolean stalled = now - lastFrameChangeNanos > 500_000_000L;
        String scene = state.loading ? "Loading" : state.inMainMenu ? "Menus" : "In game";

        drawRow(canvas, x, y, "Game frame", String.valueOf(state.frame) + (stalled ? "  (paused)" : ""));
        drawRow(canvas, x, y + line, "Game FPS", state.deltaTime > 0
            ? String.format(Locale.US, "%.1f", 1f / state.deltaTime) : "-");
        drawRow(canvas, x, y + line * 2, "Scene", scene + "  (mode " + state.gameMode + ")");
        drawRow(canvas, x, y + line * 3, "Player", state.playerValid
            ? String.format(Locale.US, "%.1f, %.1f, %.1f", state.playerX, state.playerY, state.playerZ)
            : "-");
        drawRow(canvas, x, y + line * 4, "Camera", state.cameraValid
            ? String.format(Locale.US, "%.0f°", Math.toDegrees(Math.atan2(state.cameraForwardX, state.cameraForwardZ))) : "-");
        drawRow(canvas, x, y + line * 5, "Enemies", String.valueOf(state.enemyCount));
        StringBuilder route = new StringBuilder();
        for (int i = 0; i < state.routeCount; i++) {
            route.append(i == 0 ? "" : " > ").append(state.route[i]);
        }
        drawRow(canvas, x, y + line * 6, "Route", state.routeCount > 0 ? route.toString() : "-");
    }

    private void drawRow(Canvas canvas, float x, float y, String label, String value) {
        text.setColor(COLOR_TEXT_DIM);
        canvas.drawText(label, x, y, text);
        text.setColor(COLOR_TEXT);
        canvas.drawText(value, x + 180 * dp, y, text);
    }
}
