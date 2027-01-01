package com.ao2dc.recomp.mobile.ui;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.documentfile.provider.DocumentFile;

import com.ao2dc.recomp.mobile.R;
import com.ao2dc.recomp.mobile.core.AppPrefs;
import com.ao2dc.recomp.mobile.core.AppStorage;
import com.ao2dc.recomp.mobile.core.GameDataVerifier;
import com.ao2dc.recomp.mobile.core.XdvdfsIsoExtractor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Guided setup screen for user-supplied Xbox 360 game dumps:
 *   - Pure-Java XDVDFS/GDFX .iso extractor
 *   - Extracted folder importer (SAF DocumentTree)
 *   - Title Update 1 & DLC STFS importer
 *   - Cryptographic SHA-256 verification status board
 *   - In-place 1.4 GB HD Texture Pack toggle
 */
public final class GameSetupActivity extends AppCompatActivity {

    private AppStorage storage;
    private AppPrefs prefs;
    private AppPrefs.SettingsSnapshot settings;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    private TextView txtVerification;
    private TextView txtProgressLabel;
    private ProgressBar progressBar;
    private TextView btnCancelOp;

    private final ActivityResultLauncher<String[]> isoPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onIsoPicked);

    private final ActivityResultLauncher<Uri> folderPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), this::onFolderPicked);

    private final ActivityResultLauncher<String[]> tuPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onTuPicked);

    private final ActivityResultLauncher<String[]> dlcPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onDlcPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        storage = new AppStorage(this);
        prefs = new AppPrefs(this);
        settings = prefs.load();

        LinearLayout content = TacticalUiHelper.buildScreenScaffold(
                this, getString(R.string.title_game_setup));

        LinearLayout legalCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addBodyText(this, legalCard,
                getString(R.string.msg_legal_notice), R.color.ao2_text_secondary);
        TacticalUiHelper.addBodyText(this, legalCard,
                "Path: " + storage.getRoot().getAbsolutePath(), R.color.ao2_text_muted);

        LinearLayout statusCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, statusCard, "SHA-256 Verification");
        txtVerification = TacticalUiHelper.addBodyText(this, statusCard,
                getString(R.string.msg_verifying), R.color.ao2_text_primary);
        txtVerification.setTypeface(android.graphics.Typeface.MONOSPACE);

        txtProgressLabel = TacticalUiHelper.addBodyText(this, statusCard, "", R.color.ao2_amber_bright);
        txtProgressLabel.setVisibility(View.GONE);
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        statusCard.addView(progressBar);

        btnCancelOp = TacticalUiHelper.addSecondaryButton(this, statusCard,
                getString(R.string.msg_cancel), v -> cancelled.set(true));
        btnCancelOp.setVisibility(View.GONE);

        LinearLayout actionsCard = TacticalUiHelper.addCard(this, content);
        TacticalUiHelper.addSectionLabel(this, actionsCard, "Import Sources");
        TacticalUiHelper.addPrimaryButton(this, actionsCard, getString(R.string.btn_import_iso),
                v -> isoPicker.launch(new String[] {"*/*"}));
        TacticalUiHelper.addSecondaryButton(this, actionsCard, getString(R.string.btn_pick_folder),
                v -> folderPicker.launch(null));
        TacticalUiHelper.addSecondaryButton(this, actionsCard, getString(R.string.btn_import_tu1),
                v -> tuPicker.launch(new String[] {"*/*"}));
        TacticalUiHelper.addSecondaryButton(this, actionsCard, getString(R.string.btn_import_dlc),
                v -> dlcPicker.launch(new String[] {"*/*"}));

        TacticalUiHelper.addToggleRow(this, actionsCard, getString(R.string.toggle_hd_pack),
                settings.mountHdPack, checked -> {
                    settings.mountHdPack = checked;
                    prefs.save(settings);
                });

        TacticalUiHelper.addSecondaryButton(this, actionsCard, getString(R.string.btn_reverify),
                v -> runVerification());

        runVerification();
    }

    private void setBusy(boolean busy, String label) {
        runOnUiThread(() -> {
            txtProgressLabel.setVisibility(busy ? View.VISIBLE : View.GONE);
            progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
            btnCancelOp.setVisibility(busy ? View.VISIBLE : View.GONE);
            if (label != null) txtProgressLabel.setText(label);
            if (!busy) progressBar.setProgress(0);
        });
    }

    private void runVerification() {
        txtVerification.setText(R.string.msg_verifying);
        executor.execute(() -> {
            GameDataVerifier.VerificationReport r = GameDataVerifier.verifyFull(storage);
            StringBuilder sb = new StringBuilder();
            sb.append(formatStatus("default.xex        ", r.defaultXex)).append('\n');
            sb.append(formatStatus("AO4.Main.xex       ", r.ao4MainXex)).append('\n');
            sb.append(formatStatus("Engine.BuildInfo   ", r.buildInfoXex)).append('\n');
            sb.append(formatStatus("Title Update 1     ", r.titleUpdate1));
            if (!r.titleUpdateFileName.isEmpty()) {
                sb.append(" (").append(r.titleUpdateFileName).append(')');
            }
            sb.append('\n');
            sb.append("HD Texture Pack    : ")
                    .append(r.hdPackPresent
                            ? String.format("FOUND (%.2f GB, in-place)", r.hdPackBytes / (1024.0 * 1024.0 * 1024.0))
                            : "Not found (optional)")
                    .append('\n');
            sb.append("DLC Packages       : ").append(r.dlcCount).append(" installed");

            runOnUiThread(() -> {
                txtVerification.setText(sb.toString());
                txtVerification.setTextColor(ContextCompat.getColor(this,
                        r.isReadyToLaunch() ? R.color.ao2_status_ok : R.color.ao2_text_primary));
            });
        });
    }

    private static String formatStatus(String name, GameDataVerifier.FileStatus st) {
        String tag;
        switch (st) {
            case VERIFIED: tag = "[OK] VERIFIED SHA-256"; break;
            case HASH_MISMATCH: tag = "[!!] HASH MISMATCH"; break;
            default: tag = "[--] MISSING"; break;
        }
        return name + ": " + tag;
    }

    private void onIsoPicked(Uri uri) {
        if (uri == null) return;
        cancelled.set(false);
        setBusy(true, getString(R.string.msg_extracting_iso));
        executor.execute(() -> {
            File tmpIso = new File(getCacheDir(), "import_temp.iso");
            try {
                runOnUiThread(() -> txtProgressLabel.setText("Staging ISO for XDVDFS reader…"));
                copyUriToFile(uri, tmpIso);
                XdvdfsIsoExtractor.ExtractionResult res = XdvdfsIsoExtractor.extract(
                        tmpIso, storage.getGameDir(),
                        (path, done, total, bytesDone, totalBytes) -> {
                            int pct = totalBytes > 0 ? (int) ((bytesDone * 100L) / totalBytes) : 0;
                            runOnUiThread(() -> {
                                progressBar.setProgress(pct);
                                txtProgressLabel.setText(String.format(
                                        "%d%% (%d/%d) %s", pct, done, total, path));
                            });
                        },
                        cancelled);
                runOnUiThread(() -> Toast.makeText(this,
                        "Extracted " + res.filesExtracted + " files!", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "ISO extraction failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmpIso.delete();
                setBusy(false, null);
                runVerification();
            }
        });
    }

    private void onFolderPicked(Uri treeUri) {
        if (treeUri == null) return;
        cancelled.set(false);
        setBusy(true, "Importing game directory…");
        executor.execute(() -> {
            try {
                DocumentFile root = DocumentFile.fromTreeUri(this, treeUri);
                if (root == null) throw new IOException("Unreadable directory");
                int copied = copyDocTree(root, storage.getGameDir());
                runOnUiThread(() -> Toast.makeText(this,
                        "Imported " + copied + " files.", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Folder import error: " + e.getMessage(), Toast.LENGTH_LONG).show());
            } finally {
                setBusy(false, null);
                runVerification();
            }
        });
    }

    private void onTuPicked(Uri uri) {
        if (uri == null) return;
        setBusy(true, "Importing Title Update 1…");
        executor.execute(() -> {
            try {
                // Replace any previous TU file in title_update/
                File[] existing = storage.getTitleUpdateDir().listFiles();
                if (existing != null) {
                    for (File f : existing) {
                        if (f.isFile()) {
                            //noinspection ResultOfMethodCallIgnored
                            f.delete();
                        }
                    }
                }
                String name = resolveDisplayName(uri, "TU_12K22DB_000001C000000.000000000008B");
                copyUriToFile(uri, new File(storage.getTitleUpdateDir(), name));
                runOnUiThread(() -> Toast.makeText(this, "Imported " + name, Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "TU1 import failed: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            } finally {
                setBusy(false, null);
                runVerification();
            }
        });
    }

    private void onDlcPicked(Uri uri) {
        if (uri == null) return;
        setBusy(true, "Importing DLC package…");
        executor.execute(() -> {
            try {
                String name = resolveDisplayName(uri, "dlc_" + System.currentTimeMillis());
                copyUriToFile(uri, new File(storage.getDlcDir(), name));
                runOnUiThread(() -> Toast.makeText(this, "Added DLC: " + name, Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "DLC import failed: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            } finally {
                setBusy(false, null);
                runVerification();
            }
        });
    }

    private int copyDocTree(DocumentFile srcDir, File dstDir) throws IOException {
        if (!dstDir.exists() && !dstDir.mkdirs()) {
            throw new IOException("Cannot create " + dstDir);
        }
        int count = 0;
        for (DocumentFile child : srcDir.listFiles()) {
            if (cancelled.get()) throw new IOException("Cancelled");
            String name = child.getName();
            if (name == null || name.isEmpty() || name.contains("..")) continue;
            File out = new File(dstDir, name);
            if (child.isDirectory()) {
                count += copyDocTree(child, out);
            } else if (child.isFile()) {
                runOnUiThread(() -> txtProgressLabel.setText("Copying " + name));
                copyUriToFile(child.getUri(), out);
                count++;
            }
        }
        return count;
    }

    private void copyUriToFile(Uri uri, File dst) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(dst)) {
            if (in == null) throw new IOException("Cannot open input stream");
            byte[] buf = new byte[128 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancelled.get()) throw new IOException("Cancelled");
                out.write(buf, 0, n);
            }
        }
    }

    private String resolveDisplayName(Uri uri, String fallback) {
        try (Cursor c = getContentResolver().query(uri,
                new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                String n = c.getString(0);
                if (n != null && !n.trim().isEmpty()) return n.trim();
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelled.set(true);
        executor.shutdownNow();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return TacticalUiHelper.handleGamepadBack(this, keyCode, event) || super.onKeyDown(keyCode, event);
    }
}
