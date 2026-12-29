package com.ao2dc.recomp.mobile.game;

import android.app.Activity;

/**
 * JNI bridge matching src/android/ao2dc_jni.cpp byte-for-byte.
 *
 * All public wrapper methods check {@link #isNativeLoaded()} so the interactive HUD preview /
 * layout editor works cleanly even in APK shell builds without libao2dc.so staged.
 */
public final class NativeBridge {

    private static volatile boolean sNativeLoaded = false;

    private NativeBridge() {}

    public static void markNativeLoaded(boolean loaded) {
        sNativeLoaded = loaded;
    }

    public static boolean isNativeLoaded() {
        return sNativeLoaded;
    }

    public static void registerCallbacks(Activity activity) {
        if (!sNativeLoaded) return;
        try {
            nativeRegisterCallbacks(activity);
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
        }
    }

    public static void setTouchState(int buttons, int lt, int rt, int lx, int ly, int rx, int ry) {
        if (!sNativeLoaded) return;
        try {
            nativeSetTouchState(buttons, lt, rt, lx, ly, rx, ry);
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
        }
    }

    public static void setGyroDelta(int gx, int gy) {
        if (!sNativeLoaded) return;
        try {
            nativeSetGyroDelta(gx, gy);
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
        }
    }

    public static void setAudioPaused(boolean paused) {
        if (!sNativeLoaded) return;
        try {
            nativeSetAudioPaused(paused);
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
        }
    }

    public static void requestShutdown() {
        if (!sNativeLoaded) return;
        try {
            nativeRequestShutdown();
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
        }
    }

    public static boolean setRuntimeOption(String key, String value) {
        if (!sNativeLoaded) return false;
        try {
            return nativeSetRuntimeOption(key, value);
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
            return false;
        }
    }

    /**
     * Populates a 6-float telemetry array:
     * [0]=fps, [1]=frameTimeMs, [2]=low1PctFps, [3]=socTempC, [4]=totalFrames, [5]=titleLoaded (0/1).
     */
    public static boolean getPerfTelemetry(float[] out6) {
        if (!sNativeLoaded || out6 == null || out6.length < 6) return false;
        try {
            nativeGetPerfTelemetry(out6);
            return true;
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
            return false;
        }
    }

    public static boolean queueSaveBackup() {
        if (!sNativeLoaded) return false;
        try {
            return nativeQueueSaveBackup();
        } catch (UnsatisfiedLinkError ignored) {
            sNativeLoaded = false;
            return false;
        }
    }

    // Native declarations matching src/android/ao2dc_jni.cpp
    public static native void nativeRegisterCallbacks(Activity activity);
    public static native void nativeSetTouchState(int buttons, int lt, int rt, int lx, int ly, int rx, int ry);
    public static native void nativeSetGyroDelta(int gx, int gy);
    public static native void nativeSetAudioPaused(boolean paused);
    public static native void nativeRequestShutdown();
    public static native boolean nativeSetRuntimeOption(String key, String value);
    public static native void nativeGetPerfTelemetry(float[] outArr);
    public static native boolean nativeQueueSaveBackup();
}
