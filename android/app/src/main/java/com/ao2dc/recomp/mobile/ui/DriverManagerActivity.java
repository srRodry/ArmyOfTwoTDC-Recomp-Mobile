package com.ao2dc.recomp.mobile.ui;

import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.DriverStore;
import com.ao2dc.recomp.mobile.core.GpuProfiler;
import com.ao2dc.recomp.mobile.core.TomlConfigWriter;

import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Multi-GPU Vulkan Driver Manager:
 *   - Qualcomm Adreno 6xx/7xx/8xx: AdrenoTools Mesa Turnip .zip loader + TU_DEBUG / UBWC tuning
 *   - ARM Mali / Immortalis: System Vulkan + compute memexport + VS primitive expansion
 *   - Samsung Xclipse (AMD RDNA): System Vulkan + dynamic rendering + mailbox
 */
public final class DriverManagerActivity extends AppCompatActivity {

    private AppPrefs prefs;
    private AppStorage storage;
    private DriverStore driverStore;
    private GpuProfiler.GpuProfile gpu;
    private AppPrefs.SettingsSnapshot settings;
    private LinearLayout driverListContainer;
    private TextView txtActiveMode;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String[]> zipPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onDriverZipPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new AppPrefs(this);
        storage = new AppStorage(this);
        driverStore = new DriverStore(storage);
        gpu = GpuProfiler.detectLive();
        settings = prefs.load();

        LinearLayout content = TacticalUiHelper.buildScreenScaffold(
                this, getString(R.string.title_drivers));

        LinearLayout gpuCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, gpuCard, "Detected Hardware Profile");
        TacticalUiHelper.addBodyText(this, gpuCard,
                gpu.renderer + " (" + gpu.vendor + ")\n"
                        + "Family: " + gpu.family + "  •  Tier: " + gpu.tier + "\n"
                        + gpu.summaryNotes,
                R.color.ao2_text_primary);
        txtActiveMode = TacticalUiHelper.addBodyText(this, gpuCard, "", R.color.ao2_amber_bright);

        LinearLayout actionsCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, actionsCard, "Vulkan Driver Selection");
        TacticalUiHelper.addSecondaryButton(this, actionsCard,
                getString(R.string.btn_use_system_vulkan), v -> {
                    settings.driverMode = AppPrefs.DRIVER_SYSTEM;
                    settings.customDriverId = "";
                    saveAndRefresh();
                });

        if (gpu.supportsAdrenoTools) {
            TacticalUiHelper.addPrimaryButton(this, actionsCard,
                    getString(R.string.btn_import_turnip),
                    v -> zipPicker.launch(new String[] {"application/zip", "application/octet-stream", "*/*"}));
        } else {
            TacticalUiHelper.addBodyText(this, actionsCard,
                    "AdrenoTools Turnip injection applies to Qualcomm Adreno GPUs. On " + gpu.family
                            + ", the system Vulkan driver with ReXGlue v0.16.1 multi-GPU fallbacks is automatically optimized.",
                    R.color.ao2_text_secondary);
        }

        LinearLayout quirksCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, quirksCard, "GPU-Specific Vulkan Tuning");
        TacticalUiHelper.addToggleRow(this, quirksCard, getString(R.string.opt_tu_sysmem),
                settings.tuForceSysmem, c -> { settings.tuForceSysmem = c; saveAndRefresh(); });
        TacticalUiHelper.addToggleRow(this, quirksCard, getString(R.string.opt_tu_noconform),
                settings.tuNoconform, c -> { settings.tuNoconform = c; saveAndRefresh(); });
        TacticalUiHelper.addToggleRow(this, quirksCard, getString(R.string.opt_mali_vs_expand),
                settings.maliVsExpand, c -> { settings.maliVsExpand = c; saveAndRefresh(); });
        TacticalUiHelper.addToggleRow(this, quirksCard, getString(R.string.opt_xclipse_dynrender),
                settings.xclipseDynamicRendering, c -> { settings.xclipseDynamicRendering = c; saveAndRefresh(); });

        LinearLayout listCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, listCard, "Installed Custom Turnip Drivers");
        driverListContainer = new LinearLayout(this);
        driverListContainer.setOrientation(LinearLayout.VERTICAL);
        listCard.addView(driverListContainer);

        refreshUi();
    }

    private void onDriverZipPicked(Uri uri) {
        if (uri == null) return;
        executor.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("Unable to open driver zip");
                String name = resolveName(uri);
                DriverStore.InstalledDriver installed = driverStore.installFromZip(in, name);
                settings.driverMode = AppPrefs.DRIVER_CUSTOM;
                settings.customDriverId = installed.id;
                runOnUiThread(() -> {
                    Toast.makeText(this, "Installed " + installed.name, Toast.LENGTH_SHORT).show();
                    saveAndRefresh();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Driver install failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private String resolveName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (Exception ignored) {
        }
        return "Custom Turnip Driver";
    }

    private void saveAndRefresh() {
        prefs.save(settings);
        try {
            String toml = TomlConfigWriter.renderToml(
                    settings, gpu, storage.getPipelineCacheFile().getAbsolutePath());
            TomlConfigWriter.writeToFile(storage.getConfigTomlFile(), toml);
        } catch (Exception ignored) {
        }
        refreshUi();
    }

    private void refreshUi() {
        DriverStore.InstalledDriver active = driverStore.findById(settings.customDriverId);
        if (AppPrefs.DRIVER_CUSTOM.equals(settings.driverMode) && active != null) {
            txtActiveMode.setText("ACTIVE: Custom Turnip → " + active.name + " (" + active.libraryName + ")");
        } else {
            txtActiveMode.setText("ACTIVE: System Vulkan Driver (Multi-GPU Optimized)");
        }

        driverListContainer.removeAllViews();
        List<DriverStore.InstalledDriver> list = driverStore.listDrivers();
        if (list.isEmpty()) {
            TacticalUiHelper.addBodyText(this, driverListContainer,
                    "No custom Turnip .zip drivers installed.", R.color.ao2_text_muted);
            return;
        }

        for (DriverStore.InstalledDriver d : list) {
            boolean selected = AppPrefs.DRIVER_CUSTOM.equals(settings.driverMode)
                    && d.id.equals(settings.customDriverId);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_idle);
            int p = TacticalUiHelper.dp(this, 10);
            row.setPadding(p, p, p, p);

            TextView info = new TextView(this);
            info.setText(d.name + "\n" + d.version + " • " + d.libraryName);
            info.setTextSize(12);
            info.setTextColor(ContextCompat.getColor(this,
                    selected ? R.color.ao2_amber_bright : R.color.ao2_text_primary));
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView useBtn = new TextView(this);
            useBtn.setText(selected ? "ACTIVE" : "USE");
            useBtn.setTextSize(11);
            useBtn.setTextColor(ContextCompat.getColor(this, R.color.ao2_amber_primary));
            useBtn.setPadding(p, p / 2, p, p / 2);
            useBtn.setOnClickListener(v -> {
                settings.driverMode = AppPrefs.DRIVER_CUSTOM;
                settings.customDriverId = d.id;
                saveAndRefresh();
            });
            row.addView(useBtn);

            TextView delBtn = new TextView(this);
            delBtn.setText("✕");
            delBtn.setTextSize(13);
            delBtn.setTextColor(ContextCompat.getColor(this, R.color.ao2_overkill_glow));
            delBtn.setPadding(p, p / 2, p, p / 2);
            delBtn.setOnClickListener(v -> {
                driverStore.deleteDriver(d.id);
                if (d.id.equals(settings.customDriverId)) {
                    settings.driverMode = AppPrefs.DRIVER_SYSTEM;
                    settings.customDriverId = "";
                }
                saveAndRefresh();
            });
            row.addView(delBtn);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = TacticalUiHelper.dp(this, 6);
            driverListContainer.addView(row, lp);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return TacticalUiHelper.handleGamepadBack(this, keyCode, event) || super.onKeyDown(keyCode, event);
    }
}
