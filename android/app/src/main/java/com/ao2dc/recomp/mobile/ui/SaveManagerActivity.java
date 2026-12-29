package com.ao2dc.recomp.mobile.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.SaveBackupStore;

import java.util.List;
import java.util.Locale;

/**
 * Tactical Save Snapshot Manager compatible with src/save_store.cpp storage paths.
 */
public final class SaveManagerActivity extends AppCompatActivity {

    private SaveBackupStore saveStore;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        saveStore = new SaveBackupStore(new AppStorage(this));

        LinearLayout content = TacticalUiHelper.buildScreenScaffold(
                this, getString(R.string.title_saves));

        LinearLayout topCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addPrimaryButton(this, topCard, getString(R.string.btn_create_backup), v -> {
            try {
                SaveBackupStore.BackupItem item = saveStore.createSnapshot("Manual Tactical Backup");
                Toast.makeText(this, "Snapshot saved (" + item.fileCount + " files)", Toast.LENGTH_SHORT).show();
                refreshList();
            } catch (Exception e) {
                Toast.makeText(this, "Backup failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });

        LinearLayout listCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, listCard, "Snapshots");
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listCard.addView(listContainer);

        refreshList();
    }

    private void refreshList() {
        listContainer.removeAllViews();
        List<SaveBackupStore.BackupItem> items = saveStore.listBackups();
        if (items.isEmpty()) {
            TacticalUiHelper.addBodyText(this, listContainer,
                    getString(R.string.msg_no_backups), R.color.ao2_text_muted);
            return;
        }
        int p = TacticalUiHelper.dp(this, 10);
        for (SaveBackupStore.BackupItem b : items) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_chip_idle);
            row.setPadding(p, p, p, p);

            TextView info = new TextView(this);
            info.setText(String.format(Locale.US, "%s\n%s • %d files • %.1f KB",
                    b.label, b.timestamp, b.fileCount, b.totalBytes / 1024.0));
            info.setTextSize(12);
            info.setTextColor(ContextCompat.getColor(this, R.color.ao2_text_primary));
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView restoreBtn = new TextView(this);
            restoreBtn.setText(getString(R.string.btn_restore).toUpperCase());
            restoreBtn.setTextSize(11);
            restoreBtn.setTextColor(ContextCompat.getColor(this, R.color.ao2_amber_primary));
            restoreBtn.setPadding(p, p / 2, p, p / 2);
            restoreBtn.setOnClickListener(v -> {
                try {
                    saveStore.restoreSnapshot(b.id);
                    Toast.makeText(this, "Restored " + b.id, Toast.LENGTH_SHORT).show();
                    refreshList();
                } catch (Exception e) {
                    Toast.makeText(this, "Restore error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
            row.addView(restoreBtn);

            TextView delBtn = new TextView(this);
            delBtn.setText(getString(R.string.btn_delete).toUpperCase());
            delBtn.setTextSize(11);
            delBtn.setTextColor(ContextCompat.getColor(this, R.color.ao2_overkill_glow));
            delBtn.setPadding(p, p / 2, p, p / 2);
            delBtn.setOnClickListener(v -> {
                saveStore.deleteSnapshot(b.id);
                refreshList();
            });
            row.addView(delBtn);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = TacticalUiHelper.dp(this, 6);
            listContainer.addView(row, lp);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return TacticalUiHelper.handleGamepadBack(this, keyCode, event) || super.onKeyDown(keyCode, event);
    }
}
