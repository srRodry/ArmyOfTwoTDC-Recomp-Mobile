package com.ao2dc.recomp.mobile.core;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Android save backup manager operating on the same <files>/user and <files>/backups tree as
 * src/save_store.cpp, creating timestamped snapshots with pre-restore safety backups.
 */
public final class SaveBackupStore {

    public static final class BackupItem {
        public final String id;
        public final String timestamp;
        public final String label;
        public final int fileCount;
        public final long totalBytes;

        public BackupItem(String id, String timestamp, String label, int fileCount, long totalBytes) {
            this.id = id;
            this.timestamp = timestamp;
            this.label = label;
            this.fileCount = fileCount;
            this.totalBytes = totalBytes;
        }
    }

    private final File userRoot;
    private final File backupsRoot;

    public SaveBackupStore(AppStorage storage) {
        this(storage.getUserDir(), storage.getBackupsDir());
    }

    public SaveBackupStore(File userRoot, File backupsRoot) {
        this.userRoot = userRoot;
        this.backupsRoot = backupsRoot;
        //noinspection ResultOfMethodCallIgnored
        userRoot.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        backupsRoot.mkdirs();
    }

    public List<BackupItem> listBackups() {
        List<BackupItem> out = new ArrayList<>();
        File[] children = backupsRoot.listFiles();
        if (children == null) return out;
        for (File dir : children) {
            if (!dir.isDirectory()) continue;
            File meta = new File(dir, "metadata.json");
            String ts = dir.getName();
            String label = "Snapshot";
            int count = 0;
            long bytes = 0;
            if (meta.isFile()) {
                try {
                    JSONObject obj = new JSONObject(readText(meta));
                    ts = obj.optString("timestamp", ts);
                    label = obj.optString("label", label);
                    count = obj.optInt("file_count", 0);
                    bytes = obj.optLong("total_bytes", 0);
                } catch (Exception ignored) {
                }
            }
            if (count == 0) {
                File payload = new File(dir, "user");
                long[] stats = measureDir(payload.isDirectory() ? payload : dir);
                count = (int) stats[0];
                bytes = stats[1];
            }
            out.add(new BackupItem(dir.getName(), ts, label, count, bytes));
        }
        Collections.sort(out, (a, b) -> b.id.compareTo(a.id));
        return out;
    }

    public BackupItem createSnapshot(String label) throws IOException {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        String id = "snap_" + fmt.format(new Date());
        File snapDir = new File(backupsRoot, id);
        File payloadDir = new File(snapDir, "user");
        if (!payloadDir.mkdirs()) {
            throw new IOException("Could not create backup snapshot directory: " + snapDir);
        }

        long[] stats = copyDirectory(userRoot, payloadDir);
        String isoNow = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(new Date());
        try {
            JSONObject meta = new JSONObject();
            meta.put("id", id);
            meta.put("timestamp", isoNow);
            meta.put("label", label != null ? label : "Manual Snapshot");
            meta.put("file_count", stats[0]);
            meta.put("total_bytes", stats[1]);
            try (FileOutputStream fos = new FileOutputStream(new File(snapDir, "metadata.json"))) {
                fos.write(meta.toString(2).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            throw new IOException("Failed writing backup metadata", e);
        }

        return new BackupItem(id, isoNow, label != null ? label : "Manual Snapshot", (int) stats[0], stats[1]);
    }

    public void restoreSnapshot(String id) throws IOException {
        if (id == null || id.isEmpty() || id.contains("/") || id.contains("..")) {
            throw new IOException("Invalid backup id");
        }
        File snapDir = new File(backupsRoot, id);
        File payloadDir = new File(snapDir, "user");
        if (!payloadDir.isDirectory()) {
            throw new IOException("Backup payload missing for " + id);
        }
        // Always capture a pre-restore safety snapshot if user saves exist
        long[] existing = measureDir(userRoot);
        if (existing[0] > 0) {
            createSnapshot("Pre-Restore Safety");
        }
        clearDirectory(userRoot);
        copyDirectory(payloadDir, userRoot);
    }

    public boolean deleteSnapshot(String id) {
        if (id == null || id.isEmpty() || id.contains("/") || id.contains("..")) return false;
        return deleteRecursive(new File(backupsRoot, id));
    }

    private static long[] copyDirectory(File src, File dst) throws IOException {
        long files = 0;
        long bytes = 0;
        File[] list = src.listFiles();
        if (list == null) return new long[] {0, 0};
        byte[] buf = new byte[32768];
        for (File item : list) {
            File target = new File(dst, item.getName());
            if (item.isDirectory()) {
                //noinspection ResultOfMethodCallIgnored
                target.mkdirs();
                long[] sub = copyDirectory(item, target);
                files += sub[0];
                bytes += sub[1];
            } else if (item.isFile()) {
                try (InputStream in = new FileInputStream(item);
                     FileOutputStream out = new FileOutputStream(target)) {
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        bytes += n;
                    }
                }
                files++;
            }
        }
        return new long[] {files, bytes};
    }

    private static long[] measureDir(File dir) {
        long files = 0;
        long bytes = 0;
        File[] list = dir.listFiles();
        if (list == null) return new long[] {0, 0};
        for (File f : list) {
            if (f.isDirectory()) {
                long[] sub = measureDir(f);
                files += sub[0];
                bytes += sub[1];
            } else if (f.isFile()) {
                files++;
                bytes += f.length();
            }
        }
        return new long[] {files, bytes};
    }

    private static void clearDirectory(File dir) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) deleteRecursive(f);
    }

    private static boolean deleteRecursive(File f) {
        if (f == null || !f.exists()) return false;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        return f.delete();
    }

    private static String readText(File f) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) baos.write(buf, 0, n);
        }
        return baos.toString(StandardCharsets.UTF_8.name());
    }
}
