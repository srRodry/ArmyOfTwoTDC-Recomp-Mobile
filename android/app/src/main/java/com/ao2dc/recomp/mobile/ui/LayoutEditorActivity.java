package com.ao2dc.recomp.mobile.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.controls.GyroAimController;
import com.ao2dc.recomp.mobile.controls.TouchControlModel;
import com.ao2dc.recomp.mobile.controls.TouchControlsView;
import com.ao2dc.recomp.mobile.controls.TouchLayoutStore;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.hud.PerfHudView;
import com.ao2dc.recomp.mobile.hud.TacticalDrawerView;

import java.util.Map;

/**
 * Safe standalone Interactive HUD Preview & On-Screen Layout Editor Activity.
 *
 * Works identically in both full-native APKs (without booting SDL_main / Vulkan game loop) and
 * APK shell builds, allowing players to test drag-to-look, auto-sprint, gyro aim, presets, and
 * drag/resize every tactical AO2DC button live.
 */
public final class LayoutEditorActivity extends AppCompatActivity {

    public static final String EXTRA_START_IN_EDIT_MODE = "start_in_edit_mode";

    private AppPrefs prefs;
    private TouchLayoutStore layoutStore;
    private AppPrefs.SettingsSnapshot settings;
    private TouchControlsView touchControlsView;
    private TacticalDrawerView drawerView;
    private PerfHudView perfHudView;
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

        TextView banner = new TextView(this);
        banner.setText(R.string.hud_demo_banner);
        banner.setTextSize(10.5f);
        banner.setTextColor(0xFFFFC457);
        banner.setBackgroundColor(0xBB10141B);
        banner.setPadding(22, 8, 22, 8);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        blp.topMargin = 10;
        root.addView(banner, blp);

        perfHudView = new PerfHudView(this);
        perfHudView.configure(settings.targetFps, gpu.badgeText);
        perfHudView.updateTelemetry(settings.targetFps, 1000f / Math.max(30, settings.targetFps),
                settings.targetFps * 0.97f, 34.0f);
        perfHudView.setVisibility(settings.showPerfHud ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.gravity = Gravity.TOP | Gravity.END;
        plp.setMargins(0, 10, 10, 0);
        root.addView(perfHudView, plp);

        drawerView = new TacticalDrawerView(this);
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
                Toast.makeText(LayoutEditorActivity.this, "Layout saved!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onLayoutEditExited() {
                drawerView.setVisibility(View.VISIBLE);
                banner.setVisibility(View.VISIBLE);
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
                banner.setVisibility(View.GONE);
                touchControlsView.setEditMode(true);
            }

            @Override
            public void onCycleTouchPreset() {
                if (AppPrefs.TOUCH_PRESET_2F.equals(settings.touchPreset)) {
                    settings.touchPreset = AppPrefs.TOUCH_PRESET_3F;
                } else if (AppPrefs.TOUCH_PRESET_3F.equals(settings.touchPreset)) {
                    settings.touchPreset = AppPrefs.TOUCH_PRESET_4F;
                } else if (AppPrefs.TOUCH_PRESET_4F.equals(settings.touchPreset)) {
                    settings.touchPreset = AppPrefs.TOUCH_PRESET_CLASSIC;
                } else {
                    settings.touchPreset = AppPrefs.TOUCH_PRESET_2F;
                }
                prefs.save(settings);
                touchControlsView.setLayoutMap(layoutStore.loadLayout(settings.touchPreset));
                syncDrawer();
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
                syncDrawer();
            }

            @Override
            public void onTogglePerfHud() {
                settings.showPerfHud = !settings.showPerfHud;
                prefs.save(settings);
                perfHudView.setVisibility(settings.showPerfHud ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onQuickSaveBackup() {
                Toast.makeText(LayoutEditorActivity.this,
                        "Quick Save works during live gameplay.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onToggleMuteAudio() {}

            @Override
            public void onExitToLauncher() {
                finish();
            }
        });

        syncDrawer();
        if (startEditing) {
            drawerView.setVisibility(View.GONE);
            banner.setVisibility(View.GONE);
            touchControlsView.setEditMode(true);
        }
    }

    private void syncDrawer() {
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
        drawerView.syncLabels(touchControlsView.isMenuMode(), pLbl, gLbl, false);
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
