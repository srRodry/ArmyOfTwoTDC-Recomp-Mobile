package org.libsdl.app;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Compile-and-preview fallback for org.libsdl.app.SDLActivity used ONLY when the real SDL3.jar
 * from a native ReXGlue Android build is not staged in android/app/libs/SDL3.jar.
 *
 * When tools/android/build_android.sh packages the full native game, SDL3.jar is placed in
 * android/app/libs/ and Gradle automatically excludes this stub source directory.
 */
public class SDLActivity extends Activity {
    private static volatile Context sContext;
    protected ViewGroup mLayout;

    public static Context getContext() {
        return sContext;
    }

    public static boolean isSdlStub() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sContext = this;
        FrameLayout root = new FrameLayout(this);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        mLayout = root;
        setContentView(root);
    }

    protected String[] getLibraries() {
        return new String[] {"ao2dc", "SDL3", "rexbase"};
    }

    protected String getMainSharedObject() {
        return getApplicationInfo().nativeLibraryDir + "/libao2dc.so";
    }

    protected String[] getArguments() {
        return new String[0];
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (sContext == this) {
            sContext = null;
        }
    }
}
