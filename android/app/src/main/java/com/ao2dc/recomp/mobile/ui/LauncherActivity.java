package com.ao2dc.recomp.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.ao2dc.recomp.mobile.BuildConfig;
import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.DriverStore;
import com.ao2dc.recomp.mobile.core.GameDataVerifier;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.core.LocaleHelper;
import com.ao2dc.recomp.mobile.core.TomlConfigWriter;
import com.ao2dc.recomp.mobile.game.Ao2dcGameActivity;

/**
 * Main Army of Two: The Devil's Cartel Mobile Tactical Command Launcher.
 *
 * Detects the device's Vulkan GPU family (Adreno 6xx/7xx/8xx, Mali/Immortalis, Samsung Xclipse),
 * generates ao2dc.toml on launch, exposes quick performance presets, and supports both touch and
 * full physical gamepad navigation.
 */
public final class LauncherActivity extends AppCompatActivity {

    private AppPrefs prefs;
    private AppStorage storage;
    private GpuProfiler.GpuProfile gpuProfile;
    private AppPrefs.SettingsSnapshot settings;

    private TextView txtGpuBadge;
    private TextView txtReadinessTitle;
    private TextView txtReadinessDetails;
    private TextView btnPlay;
    private TextView btnPreviewHud;
    private LinearLayout chipBattery;
    private LinearLayout chipBalanced;
    private LinearLayout chipPerf40;
    private LinearLayout chipMax60;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        LocaleHelper.applySavedLocale(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_launcher);

        prefs = new AppPrefs(this);
        storage = new AppStorage(this);
        gpuProfile = GpuProfiler.detectLive();
        settings = prefs.load();

        // First launch: apply GPU-recommended performance preset automatically
        if (!prefs.isFirstRunInitialized()) {
            AppPrefs.applyPreset(settings, gpuProfile.recommendedPreset, gpuProfile);
            prefs.save(settings);
            prefs.markFirstRunInitialized();
        }

        bindViews();
        syncUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        settings = prefs.load();
        syncUi();
    }

    private void bindViews() {
        txtGpuBadge = findViewById(R.id.txtGpuBadge);
        txtReadinessTitle = findViewById(R.id.txtReadinessTitle);
        txtReadinessDetails = findViewById(R.id.txtReadinessDetails);
        btnPlay = findViewById(R.id.btnPlay);
        btnPreviewHud = findViewById(R.id.btnPreviewHud);
        chipBattery = findViewById(R.id.chipBattery);
        chipBalanced = findViewById(R.id.chipBalanced);
        chipPerf40 = findViewById(R.id.chipPerf40);
        chipMax60 = findViewById(R.id.chipMax60);

        findViewById(R.id.btnLangToggle).setOnClickListener(v -> {
            LocaleHelper.toggleLanguage(this);
            recreate();
        });

        chipBattery.setOnClickListener(v -> selectPreset(AppPrefs.PRESET_BATTERY_30));
        chipBalanced.setOnClickListener(v -> selectPreset(AppPrefs.PRESET_BALANCED_540));
        chipPerf40.setOnClickListener(v -> selectPreset(AppPrefs.PRESET_PERF_40));
        chipMax60.setOnClickListener(v -> selectPreset(AppPrefs.PRESET_MAX_60));

        btnPlay.setOnClickListener(v -> onPlayPressed());
        btnPreviewHud.setOnClickListener(v -> {
            Intent i = new Intent(this, LayoutEditorActivity.class);
            i.putExtra(LayoutEditorActivity.EXTRA_START_IN_EDIT_MODE, false);
            startActivity(i);
        });

        findViewById(R.id.cardGameData).setOnClickListener(v ->
                startActivity(new Intent(this, GameSetupActivity.class)));
        findViewById(R.id.cardGraphics).setOnClickListener(v ->
                startActivity(new Intent(this, GraphicsSettingsActivity.class)));
        findViewById(R.id.cardDrivers).setOnClickListener(v ->
                startActivity(new Intent(this, DriverManagerActivity.class)));
        findViewById(R.id.cardControls).setOnClickListener(v ->
                startActivity(new Intent(this, ControlsSettingsActivity.class)));
        findViewById(R.id.cardSaves).setOnClickListener(v ->
                startActivity(new Intent(this, SaveManagerActivity.class)));
        findViewById(R.id.cardDiagnostics).setOnClickListener(v ->
                startActivity(new Intent(this, DiagnosticsActivity.class)));
    }

    private void selectPreset(String presetId) {
        AppPrefs.applyPreset(settings, presetId, gpuProfile);
        prefs.save(settings);
        writeTomlQuietly();
        syncUi();
    }

    private void syncUi() {
        txtGpuBadge.setText(gpuProfile.badgeText);

        boolean dataPresent = GameDataVerifier.hasRequiredFilesPresent(storage);
        boolean hdPresent = storage.getHdPackFile().isFile();
        boolean tuPresent = GameDataVerifier.findTitleUpdateFile(storage.getTitleUpdateDir()) != null;
        boolean nativeBundled = BuildConfig.HAS_NATIVE_RUNTIME_PACKAGED;

        if (!nativeBundled) {
            txtReadinessTitle.setText(R.string.status_shell_mode);
            txtReadinessTitle.setTextColor(ContextCompat.getColor(this, R.color.ao2_status_info));
            btnPlay.setText(dataPresent ? R.string.btn_play : R.string.btn_setup_required);
        } else if (dataPresent) {
            txtReadinessTitle.setText(R.string.status_ready);
            txtReadinessTitle.setTextColor(ContextCompat.getColor(this, R.color.ao2_status_ok));
            btnPlay.setText(R.string.btn_play);
        } else {
            txtReadinessTitle.setText(R.string.status_missing_data);
            txtReadinessTitle.setTextColor(ContextCompat.getColor(this, R.color.ao2_status_warn));
            btnPlay.setText(R.string.btn_setup_required);
        }

        String details = String.format(
                "%dp • %d FPS • %s • %s\n%s | %s",
                settings.resolutionHeight,
                settings.targetFps,
                settings.postAa.toUpperCase(),
                settings.bigCoreAdpf ? "ADPF+BIG" : "STD",
                getString(tuPresent ? R.string.status_tu1_ok : R.string.status_tu1_missing),
                getString((hdPresent && settings.mountHdPack) ? R.string.status_hd_on : R.string.status_hd_off));
        txtReadinessDetails.setText(details);

        highlightPresetChip(chipBattery, AppPrefs.PRESET_BATTERY_30.equals(settings.preset));
        highlightPresetChip(chipBalanced, AppPrefs.PRESET_BALANCED_540.equals(settings.preset));
        highlightPresetChip(chipPerf40, AppPrefs.PRESET_PERF_40.equals(settings.preset));
        highlightPresetChip(chipMax60, AppPrefs.PRESET_MAX_60.equals(settings.preset));
    }

    private void highlightPresetChip(LinearLayout chip, boolean selected) {
        chip.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_idle);
        View first = chip.getChildAt(0);
        if (first instanceof TextView) {
            ((TextView) first).setTextColor(ContextCompat.getColor(this,
                    selected ? R.color.ao2_amber_bright : R.color.ao2_text_primary));
        }
    }

    private void onPlayPressed() {
        if (!GameDataVerifier.hasRequiredFilesPresent(storage)) {
            startActivity(new Intent(this, GameSetupActivity.class));
            return;
        }
        launchGameActivity(!BuildConfig.HAS_NATIVE_RUNTIME_PACKAGED, false);
    }

    private void launchGameActivity(boolean previewOnly, boolean openLayoutEditor) {
        writeTomlQuietly();
        Intent intent = new Intent(this, Ao2dcGameActivity.class);
        intent.putExtra(Ao2dcGameActivity.EXTRA_PREVIEW_ONLY, previewOnly);
        intent.putExtra(Ao2dcGameActivity.EXTRA_OPEN_LAYOUT_EDITOR, openLayoutEditor);
        startActivity(intent);
    }

    private void writeTomlQuietly() {
        try {
            String toml = TomlConfigWriter.renderToml(
                    settings, gpuProfile, storage.getPipelineCacheFile().getAbsolutePath());
            TomlConfigWriter.writeToFile(storage.getConfigTomlFile(), toml);
        } catch (Exception e) {
            Toast.makeText(this, "Config write error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_START) {
            onPlayPressed();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
