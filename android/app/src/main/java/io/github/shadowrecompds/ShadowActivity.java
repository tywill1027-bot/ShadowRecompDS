package io.github.shadowrecompds;

import android.os.Bundle;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;
import android.view.WindowManager;

import org.libsdl.app.SDLActivity;

/**
 * Hosts the recompiled game on the main (top) display.
 * The bottom-screen companion UI is added in a later milestone.
 */
public class ShadowActivity extends SDLActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // The native side stores config, saves and the installed game in the app's
        // external files dir; make sure Android has created it before the library loads.
        getExternalFilesDir(null);
        // The native side loads the bundled Turnip Vulkan driver from here via libadrenotools.
        try {
            Os.setenv("SHADOW_NATIVE_LIB_DIR", getApplicationInfo().nativeLibraryDir, true);
        } catch (ErrnoException e) {
            Log.w("ShadowRecomp", "Could not set SHADOW_NATIVE_LIB_DIR", e);
        }
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected String[] getLibraries() {
        // SDL is linked statically into libmain.so.
        return new String[] { "c++_shared", "dxcompiler", "main" };
    }

    @Override
    protected String getMainFunction() {
        // The game defines a plain main() (SDL_MAIN_HANDLED).
        return "main";
    }
}
