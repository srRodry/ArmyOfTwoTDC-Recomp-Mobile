package com.ao2dc.recomp.mobile.game;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.system.Os;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.ao2dc.recomp.mobile.BuildConfig;
import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.controls.GamepadRemapper;
import com.ao2dc.recomp.mobile.controls.GyroAimController;
import com.ao2dc.recomp.mobile.controls.TouchControlModel;
import com.ao2dc.recomp.mobile.controls.TouchControlsView;
import com.ao2dc.recomp.mobile.controls.TouchLayoutStore;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.DriverStore;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.core.SaveBackupStore;
import com.ao2dc.recomp.mobile.core.TomlConfigWriter;
import com.ao2dc.recomp.mobile.hud.PerfHudView;
import com.ao2dc.recomp.mobile.hud.TacticalDrawerView;

import java.util.Map;

import dev.rexglue.app.ReXActivity;

/**
 * Full-screen isolated (:game process) ReXGlue v0.16.1 gameplay Activity for
 * Army of Two: The Devil's Cartel Mobile.
 *
 * Responsibilities:
 *   1. Injects multi-GPU Vulkan, AdrenoTools Turnip, ADPF, and pipeline-cache env vars BEFORE
 *      SDL3 loads libao2dc.so.
 *   2. Layers the tactical TouchControlsView, GyroAimController, PerfHudView, and
 *      TacticalDrawerView seamlessly over the SDL3 Vulkan surface.
 *   3. Translates Xbox 360 rumble callbacks (onNativeRumble) into Android haptic bursts.
 *   4. Supports interactive HUD preview / layout editing even when libao2dc.so is not yet bundled.
 */
public final class Ao2dcGameActivity extends ReXActivity {
    private static final String TAG = "AO2DC-Game";

    public static final String EXTRA_PREVIEW_ONLY = "ao2dc_preview_only";
    public static final String EXTRA_OPEN_LAYOUT_EDITOR = "ao2dc_open_layout_editor";

    private AppPrefs prefs;
    private AppStorage storage;
    private TouchLayoutStore layoutStore;
    private GpuProfiler.GpuProfile gpuProfile;
    private AppPrefs.SettingsSnapshot settings;

    private TouchControlsView touchControlsView;
    private PerfHudView perfHudView;
    private TacticalDrawerView drawerView;
    private GyroAimController gyroController;
    private GamepadRemapper gamepadRemapper;
    private Vibrator vibrator;

    private boolean previewMode = false;
    private boolean audioMuted = false;
    private long lastRumbleMs = 0L;
    private final float[] telemetryBuf = new float[6];
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private final Runnable perfPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (perfHudView != null && perfHudView.getVisibility() == View.VISIBLE) {
                if (NativeBridge.getPerfTelemetry(telemetryBuf)) {
                    perfHudView.updateTelemetry(
                            telemetryBuf[0], telemetryBuf[1], telemetryBuf[2], telemetryBuf[3]);
                } else if (previewMode) {
                    float target = Math.max(30f, settings.targetFps);
                    perfHudView.updateTelemetry(target, 1000f / target, target * 0.96f, 34.5f);
                }
            }
            uiHandler.postDelayed(this, 350);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = new AppPrefs(this);
        storage = new AppStorage(this);
        layoutStore = new TouchLayoutStore(this);
        gpuProfile = GpuProfiler.detectLive();
        settings = prefs.load();

        previewMode = getIntent().getBooleanExtra(EXTRA_PREVIEW_ONLY, false)
                || !BuildConfig.HAS_NATIVE_RUNTIME_PACKAGED;
        boolean openEditor = getIntent().getBooleanExtra(EXTRA_OPEN_LAYOUT_EDITOR, false);

        configureLaunchEnvironment();

        super.onCreate(savedInstanceState);
        applyImmersiveFullscreen();

        if (!previewMode) {
            NativeBridge.markNativeLoaded(true);
            NativeBridge.registerCallbacks(this);
        } else {
            NativeBridge.markNativeLoaded(false);
        }

        initVibrator();
        attachTacticalOverlays(openEditor);
    }

    private void configureLaunchEnvironment() {
        try {
            String toml = TomlConfigWriter.renderToml(
                    settings, gpuProfile, storage.getPipelineCacheFile().getAbsolutePath());
            TomlConfigWriter.writeToFile(storage.getConfigTomlFile(), toml);

            DriverStore.InstalledDriver drv = new DriverStore(storage).findById(settings.customDriverId);
            if (drv != null && AppPrefs.DRIVER_CUSTOM.equals(settings.driverMode)) {
                try {
                    drv = DriverStore.stageForExecution(drv, storage.getExecutableDriversDir());
                } catch (Throwable stageErr) {
                    Log.w(TAG, "Failed staging custom driver to internal storage: " + stageErr.getMessage());
                }
            }
            Map<String, String> env = TomlConfigWriter.buildLaunchEnv(settings, gpuProfile, storage, drv);
            String nativeDir = getApplicationInfo().nativeLibraryDir;
            if (nativeDir != null && !nativeDir.isEmpty()) {
                env.put("REX_NATIVE_LIB_DIR", nativeDir.endsWith("/") ? nativeDir : (nativeDir + "/"));
            }
            String tmpDir = getCacheDir().getAbsolutePath();
            env.put("TMPDIR", tmpDir.endsWith("/") ? tmpDir : (tmpDir + "/"));
            for (Map.Entry<String, String> entry : env.entrySet()) {
                Os.setenv(entry.getKey(), entry.getValue(), true);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed configuring AO2DC launch environment", t);
        }
    }

    private void attachTacticalOverlays(boolean openEditorImmediately) {
        ViewGroup host = mLayout;
        if (host == null) {
            FrameLayout fallback = new FrameLayout(this);
            setContentView(fallback);
            host = fallback;
        }

        // 1. Tactical Touch HUD Layer
        touchControlsView = new TouchControlsView(this);
        touchControlsView.applySettings(settings);
        touchControlsView.setLayoutMap(layoutStore.loadLayout(settings.touchPreset));
        touchControlsView.setPreviewTelemetry(previewMode);
        host.addView(touchControlsView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 2. Preview banner when running APK shell without libao2dc.so
        if (previewMode) {
            TextView banner = new TextView(this);
            banner.setText(R.string.hud_demo_banner);
            banner.setTextSize(10.5f);
            banner.setTextColor(0xFFFFC457);
            banner.setBackgroundColor(0xBB10141B);
            banner.setPadding(22, 8, 22, 8);
            if (host instanceof android.widget.RelativeLayout) {
                android.widget.RelativeLayout.LayoutParams blp =
                        new android.widget.RelativeLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP);
                blp.addRule(android.widget.RelativeLayout.CENTER_HORIZONTAL);
                blp.topMargin = 10;
                host.addView(banner, blp);
            } else {
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                blp.topMargin = 10;
                host.addView(banner, blp);
            }
        }

        // 3. Performance Telemetry HUD (top-right — use RelativeLayout rules when hosted by SDLActivity)
        perfHudView = new PerfHudView(this);
        perfHudView.configure(settings.targetFps, gpuProfile.badgeText);
        perfHudView.setVisibility(settings.showPerfHud ? View.VISIBLE : View.GONE);
        if (host instanceof android.widget.RelativeLayout) {
            android.widget.RelativeLayout.LayoutParams plp =
                    new android.widget.RelativeLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP);
            plp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_END);
            plp.setMargins(0, 10, 10, 0);
            host.addView(perfHudView, plp);
        } else {
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.gravity = Gravity.TOP | Gravity.END;
            plp.setMargins(0, 10, 10, 0);
            host.addView(perfHudView, plp);
        }

        // 4. Slide-over Tactical Quick Menu (top-left)
        drawerView = new TacticalDrawerView(this);
        host.addView(drawerView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 5. Gyroscope Aim & Physical Gamepad auto-hide
        gyroController = new GyroAimController(this);
        gyroController.configure(settings.gyroMode, settings.gyroSensitivity, settings.invertY);
        gyroController.setListener((gx, gy) -> touchControlsView.updateGyroTelemetry(gx, gy));

        gamepadRemapper = new GamepadRemapper();
        gamepadRemapper.setListener(name -> {
            if (settings.autoHideHudOnGamepad && touchControlsView != null) {
                runOnUiThread(() -> touchControlsView.setHudHiddenForGamepad(true));
            }
        });

        touchControlsView.setCallbacks(new TouchControlsView.HudCallbacks() {
            @Override
            public void onAdsStateChanged(boolean adsActive) {
                gyroController.setAdsActive(adsActive);
            }

            @Override
            public void onLayoutSaved(Map<TouchControlModel.ControlId, TouchControlModel.ControlPlacement> layout) {
                layoutStore.saveLayout(settings.touchPreset, layout);
                Toast.makeText(Ao2dcGameActivity.this, "Touch layout saved.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onLayoutEditExited() {
                drawerView.setVisibility(View.VISIBLE);
            }

            @Override
            public void onUserTouchedScreen() {
                if (touchControlsView != null) {
                    touchControlsView.setHudHiddenForGamepad(false);
                }
            }
        });

        drawerView.setActions(new TacticalDrawerView.DrawerActions() {
            @Override
            public void onToggleCombatMenuMode() {
                touchControlsView.setMenuMode(!touchControlsView.isMenuMode());
                syncDrawerLabels();
            }

            @Override
            public void onOpenLayoutEditor() {
                drawerView.setVisibility(View.GONE);
                touchControlsView.setEditMode(true);
            }

            @Override
            public void onCycleTouchPreset() {
                String next;
                if (AppPrefs.TOUCH_PRESET_2F.equals(settings.touchPreset)) {
                    next = AppPrefs.TOUCH_PRESET_3F;
                } else if (AppPrefs.TOUCH_PRESET_3F.equals(settings.touchPreset)) {
                    next = AppPrefs.TOUCH_PRESET_4F;
                } else if (AppPrefs.TOUCH_PRESET_4F.equals(settings.touchPreset)) {
                    next = AppPrefs.TOUCH_PRESET_CLASSIC;
                } else {
                    next = AppPrefs.TOUCH_PRESET_2F;
                }
                settings.touchPreset = next;
                prefs.save(settings);
                touchControlsView.setLayoutMap(layoutStore.loadLayout(next));
                syncDrawerLabels();
            }

            @Override
            public void onCycleGyroMode() {
                if (AppPrefs.GYRO_OFF.equals(settings.gyroMode)) {
                    settings.gyroMode = AppPrefs.GYRO_ADS_ONLY;
                } else if (AppPrefs.GYRO_ADS_ONLY.equals(settings.gyroMode)) {
                    settings.gyroMode = AppPrefs.GYRO_ALWAYS;
                } else {
                    settings.gyroMode = AppPrefs.GYRO_OFF;
                }
                prefs.save(settings);
                gyroController.configure(settings.gyroMode, settings.gyroSensitivity, settings.invertY);
                syncDrawerLabels();
            }

            @Override
            public void onTogglePerfHud() {
                settings.showPerfHud = !settings.showPerfHud;
                prefs.save(settings);
                perfHudView.setVisibility(settings.showPerfHud ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onQuickSaveBackup() {
                boolean ok = NativeBridge.queueSaveBackup();
                if (!ok) {
                    try {
                        new SaveBackupStore(storage).createSnapshot("In-Game Quick Backup");
                        ok = true;
                    } catch (Exception ignored) {
                    }
                }
                Toast.makeText(Ao2dcGameActivity.this,
                        ok ? "Save snapshot queued!" : "Save backup failed.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onToggleMuteAudio() {
                audioMuted = !audioMuted;
                NativeBridge.setAudioPaused(audioMuted);
                syncDrawerLabels();
            }

            @Override
            public void onExitToLauncher() {
                NativeBridge.requestShutdown();
                finish();
            }
        });

        syncDrawerLabels();
        if (openEditorImmediately) {
            drawerView.setVisibility(View.GONE);
            touchControlsView.setEditMode(true);
        }
    }

    private void syncDrawerLabels() {
        String pLbl;
        switch (settings.touchPreset) {
            case AppPrefs.TOUCH_PRESET_3F: pLbl = "3F Claw"; break;
            case AppPrefs.TOUCH_PRESET_4F: pLbl = "4F Pro"; break;
            case AppPrefs.TOUCH_PRESET_CLASSIC: pLbl = "Classic"; break;
            default: pLbl = "2F Tactical"; break;
        }
        String gLbl;
        switch (settings.gyroMode) {
            case AppPrefs.GYRO_ALWAYS: gLbl = "Always"; break;
            case AppPrefs.GYRO_ADS_ONLY: gLbl = "ADS-Only"; break;
            default: gLbl = "Off"; break;
        }
        drawerView.syncLabels(touchControlsView.isMenuMode(), pLbl, gLbl, audioMuted);
    }

    /** Called via JNI from src/android/ao2dc_jni.cpp when the Xbox 360 game sends rumble. */
    @SuppressWarnings("unused")
    public void onNativeRumble(int leftMotor, int rightMotor) {
        if (!settings.hapticsEnabled || vibrator == null || !vibrator.hasVibrator()) return;
        int intensity = Math.max(leftMotor, rightMotor);
        if (intensity < 2500) return;

        long now = SystemClock.uptimeMillis();
        if (now - lastRumbleMs < 40L) return;
        lastRumbleMs = now;

        int amp = Math.max(25, Math.min(255, intensity / 256));
        int durMs = leftMotor > rightMotor ? 55 : 32;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(durMs, amp));
        }
    }

    /** Called via JNI from src/android/ao2dc_jni.cpp if a fatal native initialization error occurs. */
    @SuppressWarnings("unused")
    public void onNativeFatalError(String message) {
        runOnUiThread(() -> {
            Toast.makeText(this, "AO2DC Native Error: " + message, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    private void initVibrator() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (vm != null) vibrator = vm.getDefaultVibrator();
        } else {
            @SuppressWarnings("deprecation")
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            vibrator = v;
        }
    }

    private void applyImmersiveFullscreen() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        View decor = getWindow().getDecorView();
        @SuppressWarnings("deprecation")
        int flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        //noinspection deprecation
        decor.setSystemUiVisibility(flags);
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersiveFullscreen();
        if (gyroController != null) gyroController.start();
        NativeBridge.setAudioPaused(audioMuted);
        uiHandler.removeCallbacks(perfPollRunnable);
        uiHandler.post(perfPollRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(perfPollRunnable);
        if (gyroController != null) gyroController.stop();
        if (touchControlsView != null) touchControlsView.clearAllInputs();
        NativeBridge.setAudioPaused(true);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (gamepadRemapper != null) gamepadRemapper.inspectKeyEvent(event);
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (gamepadRemapper != null) gamepadRemapper.inspectMotionEvent(event);
        return super.dispatchGenericMotionEvent(event);
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(perfPollRunnable);
        if (gyroController != null) gyroController.stop();
        NativeBridge.registerCallbacks(null);
        NativeBridge.requestShutdown();
        super.onDestroy();
        // Isolated :game process exits cleanly so Vulkan/Xenos state never leaks between runs
        if (!previewMode) {
            Process.killProcess(Process.myPid());
        }
    }
}
