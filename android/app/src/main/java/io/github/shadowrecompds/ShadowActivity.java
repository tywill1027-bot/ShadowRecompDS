package io.github.shadowrecompds;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;
import android.view.WindowManager;

import org.libsdl.app.SDLActivity;

/**
 * Hosts the recompiled game on the main (top) display and the companion UI on the
 * second display ({@link BottomScreen}).
 */
public class ShadowActivity extends SDLActivity {

    private BottomScreen bottomScreen;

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
        bottomScreen = new BottomScreen(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (bottomScreen != null) {
            bottomScreen.onStart();
        }
    }

    @Override
    protected void onStop() {
        if (bottomScreen != null) {
            bottomScreen.onStop();
        }
        super.onStop();
    }

    /** Called from native code: can the installer read shared storage by path? */
    public static boolean hasAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return mSingleton != null && mSingleton.checkSelfPermission(
            android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** Called from native code: send the user to grant "All files access". */
    public static void requestAllFilesAccess() {
        final SDLActivity activity = (SDLActivity) mSingleton;
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(() -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()));
                try {
                    activity.startActivity(intent);
                } catch (android.content.ActivityNotFoundException e) {
                    activity.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                }
            } else {
                activity.requestPermissions(new String[] {
                    android.Manifest.permission.READ_EXTERNAL_STORAGE }, 1);
            }
        });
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
