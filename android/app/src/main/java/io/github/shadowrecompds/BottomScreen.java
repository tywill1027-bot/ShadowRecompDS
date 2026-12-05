package io.github.shadowrecompds;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

/**
 * Shows {@link BottomScreenView} on the device's second screen (the AYN Thor's bottom
 * display) while the game is on screen, and follows that display being added or removed.
 */
final class BottomScreen implements DisplayManager.DisplayListener {

    private static final String TAG = "ShadowRecomp-Bottom";

    private final Activity activity;
    private final DisplayManager displayManager;
    private BottomPresentation presentation;
    private boolean started;

    BottomScreen(Activity activity) {
        this.activity = activity;
        this.displayManager = (DisplayManager) activity.getSystemService(Context.DISPLAY_SERVICE);
    }

    void onStart() {
        started = true;
        displayManager.registerDisplayListener(this, new Handler(Looper.getMainLooper()));
        update();
    }

    void onStop() {
        started = false;
        displayManager.unregisterDisplayListener(this);
        dismiss();
    }

    private Display findBottomDisplay() {
        int ownDisplayId = activity.getWindowManager().getDefaultDisplay().getDisplayId();
        for (Display display : displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (display.getDisplayId() != ownDisplayId && display.isValid()) {
                return display;
            }
        }
        return null;
    }

    private void update() {
        Display display = started ? findBottomDisplay() : null;
        if (presentation != null && (display == null || presentation.getDisplay() != display)) {
            dismiss();
        }
        if (display != null && presentation == null) {
            presentation = new BottomPresentation(activity, display);
            try {
                presentation.show();
                Log.i(TAG, "Showing the bottom screen on display " + display.getDisplayId()
                    + " (" + display.getName() + ")");
            } catch (WindowManager.InvalidDisplayException e) {
                Log.w(TAG, "Bottom display went away", e);
                presentation = null;
            }
        }
    }

    private void dismiss() {
        if (presentation != null) {
            presentation.dismiss();
            presentation = null;
        }
    }

    @Override public void onDisplayAdded(int displayId) { update(); }
    @Override public void onDisplayRemoved(int displayId) { update(); }
    @Override public void onDisplayChanged(int displayId) { update(); }

    private static final class BottomPresentation extends Presentation {

        BottomPresentation(Context outerContext, Display display) {
            super(outerContext, display);
        }

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            // Touches still reach the view, but the game's window on the top screen keeps
            // input focus, so the controller keeps driving the game.
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setContentView(new BottomScreenView(getContext()));
        }
    }
}
