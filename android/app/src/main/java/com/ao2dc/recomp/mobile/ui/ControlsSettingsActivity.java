package com.ao2dc.recomp.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.controls.TouchLayoutStore;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.game.Ao2dcGameActivity;

import java.util.Locale;

/**
 * Controls, Tactical Touch HUD, Gyroscope Aim, and Gamepad Configuration Screen.
 */
public final class ControlsSettingsActivity extends AppCompatActivity {

    private static final String[] PRESET_IDS = {
            AppPrefs.TOUCH_PRESET_2F,
            AppPrefs.TOUCH_PRESET_3F,
            AppPrefs.TOUCH_PRESET_4F,
            AppPrefs.TOUCH_PRESET_CLASSIC
    };
    private static final String[] PRESET_LABELS = {
            "2-Finger Tactical (Default)",
            "3-Finger Claw (Top-Left Fire)",
            "4-Finger Pro (Dual Top Triggers)",
            "Classic Xbox 360 Overlay"
    };

    private static final String[] GYRO_IDS = {
            AppPrefs.GYRO_OFF,
            AppPrefs.GYRO_ADS_ONLY,
            AppPrefs.GYRO_ALWAYS
    };
    private static final String[] GYRO_LABELS = {
            "Off",
            "ADS Only (While Aiming LT)",
            "Always On"
    };

    private AppPrefs prefs;
    private AppPrefs.SettingsSnapshot settings;
    private TouchLayoutStore layoutStore;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new AppPrefs(this);
        settings = prefs.load();
        layoutStore = new TouchLayoutStore(this);

        LinearLayout content = TacticalUiHelper.buildScreenScaffold(
                this, getString(R.string.title_controls));

        LinearLayout hudCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, hudCard, "Army of Two Tactical Touch HUD");

        Spinner spPreset = TacticalUiHelper.addSpinnerRow(this, hudCard,
                getString(R.string.opt_touch_preset), PRESET_LABELS,
                indexOf(PRESET_IDS, settings.touchPreset, 0));

        TacticalUiHelper.addSliderRow(this, hudCard, getString(R.string.opt_touch_opacity),
                75, Math.max(0, settings.hudOpacity - 25),
                settings.hudOpacity + "%",
                (p, lbl) -> {
                    settings.hudOpacity = p + 25;
                    lbl.setText(settings.hudOpacity + "%");
                });

        TacticalUiHelper.addSliderRow(this, hudCard, getString(R.string.opt_hip_sens),
                200, Math.round(settings.hipSensitivity * 100f) - 20,
                String.format(Locale.US, "%.2fx", settings.hipSensitivity),
                (p, lbl) -> {
                    settings.hipSensitivity = (p + 20) / 100f;
                    lbl.setText(String.format(Locale.US, "%.2fx", settings.hipSensitivity));
                });

        TacticalUiHelper.addSliderRow(this, hudCard, getString(R.string.opt_ads_sens),
                180, Math.round(settings.adsSensitivity * 100f) - 20,
                String.format(Locale.US, "%.2fx", settings.adsSensitivity),
                (p, lbl) -> {
                    settings.adsSensitivity = (p + 20) / 100f;
                    lbl.setText(String.format(Locale.US, "%.2fx", settings.adsSensitivity));
                });

        TacticalUiHelper.addToggleRow(this, hudCard, getString(R.string.opt_ads_toggle),
                settings.adsToggleMode, c -> settings.adsToggleMode = c);
        TacticalUiHelper.addToggleRow(this, hudCard, getString(R.string.opt_auto_sprint),
                settings.autoSprint, c -> settings.autoSprint = c);
        TacticalUiHelper.addToggleRow(this, hudCard, getString(R.string.opt_invert_y),
                settings.invertY, c -> settings.invertY = c);

        LinearLayout gyroCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, gyroCard, "Gyroscope & Haptics / Gamepad");

        Spinner spGyro = TacticalUiHelper.addSpinnerRow(this, gyroCard,
                getString(R.string.opt_gyro_mode), GYRO_LABELS,
                indexOf(GYRO_IDS, settings.gyroMode, 1));

        TacticalUiHelper.addSliderRow(this, gyroCard, getString(R.string.opt_gyro_sens),
                250, Math.round(settings.gyroSensitivity * 100f) - 20,
                String.format(Locale.US, "%.2fx", settings.gyroSensitivity),
                (p, lbl) -> {
                    settings.gyroSensitivity = (p + 20) / 100f;
                    lbl.setText(String.format(Locale.US, "%.2fx", settings.gyroSensitivity));
                });

        TacticalUiHelper.addToggleRow(this, gyroCard, getString(R.string.opt_haptics),
                settings.hapticsEnabled, c -> settings.hapticsEnabled = c);
        TacticalUiHelper.addToggleRow(this, gyroCard, getString(R.string.opt_auto_hide_hud),
                settings.autoHideHudOnGamepad, c -> settings.autoHideHudOnGamepad = c);

        TacticalUiHelper.addPrimaryButton(this, content, getString(R.string.btn_open_layout_editor), v -> {
            settings.touchPreset = PRESET_IDS[spPreset.getSelectedItemPosition()];
            settings.gyroMode = GYRO_IDS[spGyro.getSelectedItemPosition()];
            prefs.save(settings);
            Intent i = new Intent(this, LayoutEditorActivity.class);
            i.putExtra(LayoutEditorActivity.EXTRA_START_IN_EDIT_MODE, true);
            startActivity(i);
        });

        TacticalUiHelper.addSecondaryButton(this, content, getString(R.string.btn_reset_layout), v -> {
            String preset = PRESET_IDS[spPreset.getSelectedItemPosition()];
            settings.touchPreset = preset;
            settings.gyroMode = GYRO_IDS[spGyro.getSelectedItemPosition()];
            prefs.save(settings);
            layoutStore.resetPreset(preset);
            Toast.makeText(this, "Layout reset to " + PRESET_LABELS[spPreset.getSelectedItemPosition()],
                    Toast.LENGTH_SHORT).show();
        });

        TacticalUiHelper.addSecondaryButton(this, content, getString(R.string.btn_save_settings), v -> {
            settings.touchPreset = PRESET_IDS[spPreset.getSelectedItemPosition()];
            settings.gyroMode = GYRO_IDS[spGyro.getSelectedItemPosition()];
            prefs.save(settings);
            Toast.makeText(this, R.string.msg_settings_saved, Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private static int indexOf(String[] arr, String val, int def) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(val)) return i;
        return def;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return TacticalUiHelper.handleGamepadBack(this, keyCode, event) || super.onKeyDown(keyCode, event);
    }
}
