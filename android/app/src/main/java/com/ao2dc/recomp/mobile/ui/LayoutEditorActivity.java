package com.ao2dc.recomp.mobile.ui;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.controls.GyroAimController;
import com.ao2dc.recomp.mobile.controls.TouchControlModel;
import com.ao2dc.recomp.mobile.controls.TouchControlsView;
import com.ao2dc.recomp.mobile.controls.TouchLayoutStore;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.hud.TacticalDrawerView;

import java.util.Map;

/**
 * Standalone Interactive Tactical HUD Preview & On-Screen Layout Editor Activity.
 *
 * Allows testing drag-to-look, auto-sprint, gyro aim, the new Army of Two Real-Time Tactical
 * Console, presets, and dragging/scaling every tactical button live without starting the game.
 */
public final class LayoutEditorActivity extends AppCompatActivity {

    public static final String EXTRA_START_IN_EDIT_MODE = "start_in_edit_mode";

    private AppPrefs prefs;
    private TouchLayoutStore layoutStore;
    private AppPrefs.SettingsSnapshot settings;
    private TouchControlsView touchControlsView;
    private TacticalDrawerView drawerView;
    private GyroAimController gyroController;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        prefs = new AppPrefs(this);
        layoutStore = new TouchLayoutStore(this);
        settings = prefs.load();
        GpuProfiler.GpuProfile gpu = GpuProfiler.detectLive();
        boolean startEditing = getIntent().getBooleanExtra(EXTRA_START_IN_EDIT_MODE, false);

        FrameLayout root = new FrameLayout(this);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        touchControlsView = new TouchControlsView(this);
        touchControlsView.applySettings(settings);
        touchControlsView.setLayoutMap(layoutStore.loadLayout(settings.touchPreset));
        touchControlsView.setPreviewTelemetry(true);
        root.addView(touchControlsView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawerView = new TacticalDrawerView(this);
        String shortDriver = AppPrefs.DRIVER_CUSTOM.equals(settings.driverMode) ? "TURNIP" : "VULKAN";
        drawerView.configureHardware(settings.targetFps, gpu.badgeText, shortDriver, settings.bigCoreAdpf);
        drawerView.updateTelemetry(settings.targetFps, 1000f / Math.max(30, settings.targetFps),
                settings.targetFps * 0.97f, 44.0f);
        root.addView(drawerView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        applyImmersive();

        gyroController = new GyroAimController(this);
        gyroController.configure(settings.gyroMode, settings.gyroSensitivity, settings.invertY);
        gyroController.setListener((gx, gy) -> touchControlsView.updateGyroTelemetry(gx, gy));

        touchControlsView.setCallbacks(new TouchControlsView.HudCallbacks() {
            @Override
            public void onAdsStateChanged(boolean adsActive) {
                gyroController.setAdsActive(adsActive);
            }

            @Override
            public void onLayoutSaved(Map<TouchControlModel.ControlId, TouchControlModel.ControlPlacement> layout) {
                layoutStore.saveLayout(settings.touchPreset, layout);
                Toast.makeText(LayoutEditorActivity.this, "Layout salvo!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onLayoutEditExited() {
                drawerView.setVisibility(View.VISIBLE);
            }

            @Override
            public void onUserTouchedScreen() {}
        });

        drawerView.setActions(new TacticalDrawerView.DrawerActions() {
            @Override
            public void onToggleCombatMenuMode() {
                touchControlsView.setMenuMode(!touchControlsView.isMenuMode());
                syncDrawer();
            }

            @Override
            public void onOpenLayoutEditor() {
                drawerView.setVisibility(View.GONE);
                touchControlsView.setEditMode(true);
            }

            @Override
            public void onSelectTouchPreset(String presetId) {
                settings.touchPreset = presetId;
                prefs.save(settings);
                touchControlsView.setLayoutMap(layoutStore.loadLayout(presetId));
                syncDrawer();
            }

            @Override
            public void onSelectGyroMode(String gyroMode) {
                settings.gyroMode = gyroMode;
                prefs.save(settings);
                gyroController.configure(settings.gyroMode, settings.gyroSensitivity, settings.invertY);
                syncDrawer();
            }

            @Override
            public void onGyroSensitivityChanged(float sensitivity) {
                settings.gyroSensitivity = sensitivity;
                prefs.save(settings);
                gyroController.configure(settings.gyroMode, settings.gyroSensitivity, settings.invertY);
            }

            @Override
            public void onHudOpacityChanged(int opacityPercent) {
                settings.hudOpacity = opacityPercent;
                prefs.save(settings);
                touchControlsView.applySettings(settings);
            }

            @Override
            public void onSelectResolutionHeight(int height) {
                settings.resolutionHeight = height;
                prefs.save(settings);
            }

            @Override
            public void onSelectAntiAliasing(String aaMode) {
                settings.postAa = aaMode;
                prefs.save(settings);
            }

            @Override
            public void onTogglePerfHud() {
                settings.showPerfHud = !settings.showPerfHud;
                prefs.save(settings);
                syncDrawer();
            }

            @Override
            public void onCalibrateGyro() {
                gyroController.stop();
                gyroController.configure(settings.gyroMode, settings.gyroSensitivity, settings.invertY);
                gyroController.start();
                Toast.makeText(LayoutEditorActivity.this,
                        R.string.console_gyro_calibrated, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onQuickSaveBackup() {
                Toast.makeText(LayoutEditorActivity.this,
                        "Snapshot de save disponível durante o jogo.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onToggleMuteAudio() {}

            @Override
            public void onToggleHaptics() {
                settings.hapticsEnabled = !settings.hapticsEnabled;
                prefs.save(settings);
                syncDrawer();
            }

            @Override
            public void onExitToLauncher() {
                finish();
            }
        });

        syncDrawer();
        if (startEditing) {
            drawerView.setVisibility(View.GONE);
            touchControlsView.setEditMode(true);
        }
    }

    private void syncDrawer() {
        drawerView.syncState(settings, touchControlsView.isMenuMode(), false);
    }

    private void applyImmersive() {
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
        applyImmersive();
        if (gyroController != null) gyroController.start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (gyroController != null) gyroController.stop();
        if (touchControlsView != null) touchControlsView.clearAllInputs();
    }
}
