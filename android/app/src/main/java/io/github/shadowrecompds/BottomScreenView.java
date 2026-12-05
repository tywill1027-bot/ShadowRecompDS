package io.github.shadowrecompds;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

/**
 * The bottom-screen UI: a tab bar over one content page, redrawn every display frame from
 * the latest {@link GameState}. Milestone 3 draws the frame and a live status page; the
 * radar and story-route pages are filled in by milestone 4.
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

    private void drawRadar(Canvas canvas, float top) {
        float centerX = getWidth() / 2f;
        float centerY = top + (getHeight() - top) / 2f;
        float radius = Math.min(getWidth(), getHeight() - top) / 2f - 32 * dp;

        stroke.setStrokeWidth(2 * dp);
        stroke.setColor(0x55C8102E);
        for (int ring = 1; ring <= 3; ring++) {
            canvas.drawCircle(centerX, centerY, radius * ring / 3f, stroke);
        }
        canvas.drawLine(centerX - radius, centerY, centerX + radius, centerY, stroke);
        canvas.drawLine(centerX, centerY - radius, centerX, centerY + radius, stroke);

        fill.setColor(state.playerValid ? COLOR_TEXT : COLOR_TEXT_DIM);
        canvas.drawCircle(centerX, centerY, 8 * dp, fill);

        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(14 * dp);
        text.setColor(COLOR_TEXT_DIM);
        canvas.drawText(state.playerValid ? "Enemy tracking arrives in milestone 4" : "No player in this scene",
            centerX, getHeight() - 20 * dp, text);
    }

    private void drawRoute(Canvas canvas, float top) {
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(18 * dp);
        text.setColor(COLOR_TEXT_DIM);
        canvas.drawText("Story route arrives in milestone 4", getWidth() / 2f, top + (getHeight() - top) / 2f, text);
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
    }

    private void drawRow(Canvas canvas, float x, float y, String label, String value) {
        text.setColor(COLOR_TEXT_DIM);
        canvas.drawText(label, x, y, text);
        text.setColor(COLOR_TEXT);
        canvas.drawText(value, x + 180 * dp, y, text);
    }
}
