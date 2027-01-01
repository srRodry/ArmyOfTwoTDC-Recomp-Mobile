package com.ao2dc.recomp.mobile.ui;

import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.core.TomlConfigWriter;

/**
 * Full Graphics, Frame-Pacing, Vulkan Performance, and ADPF tuning screen.
 */
public final class GraphicsSettingsActivity extends AppCompatActivity {

    private static final int[] RES_VALUES = {360, 480, 540, 720, 900, 1080};
    private static final String[] RES_LABELS = {"360p (Ultra Fast)", "480p (Cool)", "540p (Mobile Sweet Spot)",
            "720p (Native X360)", "900p (Sharp)", "1080p (2x Scale)"};

    private static final int[] FPS_VALUES = {30, 40, 60};
    private static final String[] FPS_LABELS = {"30 FPS (Console)", "40 FPS (120Hz Smooth)", "60 FPS (Max FPS)"};

    private static final String[] AA_VALUES = {"none", "fxaa", "fxaa_extreme"};
    private static final String[] AA_LABELS = {"None (Fastest)", "FXAA", "FXAA Extreme"};

    private static final int[] ANISO_VALUES = {1, 2, 4, 8, 16};
    private static final String[] ANISO_LABELS = {"1x", "2x", "4x", "8x", "16x"};

    private AppPrefs prefs;
    private AppStorage storage;
    private GpuProfiler.GpuProfile gpu;
    private AppPrefs.SettingsSnapshot settings;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new AppPrefs(this);
        storage = new AppStorage(this);
        gpu = GpuProfiler.detectLive();
        settings = prefs.load();

        LinearLayout content = TacticalUiHelper.buildScreenScaffold(
                this, getString(R.string.title_graphics));

        LinearLayout renderCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, renderCard, "Display & Frame Rate");

        Spinner spRes = TacticalUiHelper.addSpinnerRow(this, renderCard,
                getString(R.string.opt_resolution), RES_LABELS, indexOfInt(RES_VALUES, settings.resolutionHeight, 2));
        Spinner spFps = TacticalUiHelper.addSpinnerRow(this, renderCard,
                getString(R.string.opt_fps_target), FPS_LABELS, indexOfInt(FPS_VALUES, settings.targetFps, 0));
        Spinner spAa = TacticalUiHelper.addSpinnerRow(this, renderCard,
                getString(R.string.opt_post_aa), AA_LABELS, indexOfStr(AA_VALUES, settings.postAa, 1));
        Spinner spAniso = TacticalUiHelper.addSpinnerRow(this, renderCard,
                getString(R.string.opt_anisotropy), ANISO_LABELS, indexOfInt(ANISO_VALUES, settings.anisotropy, 2));

        TacticalUiHelper.addSliderRow(this, renderCard, getString(R.string.opt_catchup_steps),
                5, Math.max(0, settings.catchUpSteps - 1),
                String.valueOf(settings.catchUpSteps),
                (progress, lbl) -> {
                    settings.catchUpSteps = progress + 1;
                    lbl.setText(String.valueOf(settings.catchUpSteps));
                });

        TacticalUiHelper.addToggleRow(this, renderCard, getString(R.string.opt_fill_screen),
                settings.fillScreen, c -> settings.fillScreen = c);

        LinearLayout perfCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, perfCard, "Frostbite 2 / Xenos Vulkan Optimizations");

        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_ssao_fix),
                settings.disableSsao, c -> settings.disableSsao = c);
        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_async_occlusion),
                settings.asyncOcclusion, c -> settings.asyncOcclusion = c);
        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_async_shaders),
                settings.asyncShaders, c -> settings.asyncShaders = c);
        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_ps_fp16),
                settings.psFp16, c -> settings.psFp16 = c);
        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_7e3_r11g11b10),
                settings.rt7e3R11G11B10, c -> settings.rt7e3R11G11B10 = c);
        if (gpu != null && gpu.supportsAdrenoTools) {
            TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_adreno_turbo),
                    settings.adrenoTurbo, c -> settings.adrenoTurbo = c);
        }
        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_big_core_adpf),
                settings.bigCoreAdpf, c -> settings.bigCoreAdpf = c);
        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_perf_hud),
                settings.showPerfHud, c -> settings.showPerfHud = c);
        TacticalUiHelper.addToggleRow(this, perfCard, getString(R.string.opt_audio_latency),
                settings.lowLatencyAudio, c -> settings.lowLatencyAudio = c);

        TacticalUiHelper.addPrimaryButton(this, content, getString(R.string.btn_save_settings), v -> {
            settings.resolutionHeight = RES_VALUES[spRes.getSelectedItemPosition()];
            settings.targetFps = FPS_VALUES[spFps.getSelectedItemPosition()];
            settings.postAa = AA_VALUES[spAa.getSelectedItemPosition()];
            settings.anisotropy = ANISO_VALUES[spAniso.getSelectedItemPosition()];
            prefs.save(settings);
            try {
                String toml = TomlConfigWriter.renderToml(
                        settings, gpu, storage.getPipelineCacheFile().getAbsolutePath());
                TomlConfigWriter.writeToFile(storage.getConfigTomlFile(), toml);
                Toast.makeText(this, R.string.msg_settings_saved, Toast.LENGTH_SHORT).show();
                finish();
            } catch (Exception e) {
                Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private static int indexOfInt(int[] arr, int val, int def) {
        for (int i = 0; i < arr.length; i++) if (arr[i] == val) return i;
        return def;
    }

    private static int indexOfStr(String[] arr, String val, int def) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(val)) return i;
        return def;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return TacticalUiHelper.handleGamepadBack(this, keyCode, event) || super.onKeyDown(keyCode, event);
    }
}
