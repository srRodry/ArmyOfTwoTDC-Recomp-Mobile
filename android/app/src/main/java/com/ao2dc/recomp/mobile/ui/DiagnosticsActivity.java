package com.ao2dc.recomp.mobile.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.CrashLogManager;
import com.ao2dc.recomp.mobile.core.DriverStore;
import com.ao2dc.recomp.mobile.core.GpuProfiler;

/**
 * Hardware telemetry, GPU compatibility profile, active ao2dc.toml, and native crash log viewer.
 */
public final class DiagnosticsActivity extends AppCompatActivity {

    private AppStorage storage;
    private TextView txtReport;
    private String latestReport = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        storage = new AppStorage(this);

        LinearLayout content = TacticalUiHelper.buildScreenScaffold(
                this, getString(R.string.title_diagnostics));

        LinearLayout actions = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addPrimaryButton(this, actions, getString(R.string.btn_copy_report), v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("AO2DC Mobile Diagnostics", latestReport));
                Toast.makeText(this, R.string.msg_copied, Toast.LENGTH_SHORT).show();
            }
        });
        TacticalUiHelper.addSecondaryButton(this, actions, getString(R.string.btn_clear_crash), v -> {
            CrashLogManager.clearLastCrash(storage);
            refreshReport();
        });

        LinearLayout reportCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, reportCard, "System & Crash Report");
        txtReport = TacticalUiHelper.addBodyText(this, reportCard, "", R.color.ao2_text_primary);
        txtReport.setTypeface(Typeface.MONOSPACE);
        txtReport.setTextSize(11);
        txtReport.setTextIsSelectable(true);

        refreshReport();
    }

    private void refreshReport() {
        AppPrefs.SettingsSnapshot s = new AppPrefs(this).load();
        GpuProfiler.GpuProfile gpu = GpuProfiler.detectLive();
        DriverStore.InstalledDriver drv = new DriverStore(storage).findById(s.customDriverId);
        latestReport = CrashLogManager.buildDiagnosticReport(storage, s, gpu, drv);
        txtReport.setText(latestReport);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return TacticalUiHelper.handleGamepadBack(this, keyCode, event) || super.onKeyDown(keyCode, event);
    }
}
