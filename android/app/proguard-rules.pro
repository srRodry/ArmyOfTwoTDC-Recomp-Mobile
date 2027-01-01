# Keep JNI entrypoints and SDL / ReXGlue callbacks
-keep class com.ao2dc.recomp.mobile.game.NativeBridge { *; }
-keep class com.ao2dc.recomp.mobile.game.Ao2dcGameActivity {
    public void onNativeRumble(int, int);
    public void onNativeFatalError(java.lang.String);
}
-keep class dev.rexglue.app.ReXActivity { *; }
-keep class org.libsdl.app.** { *; }
