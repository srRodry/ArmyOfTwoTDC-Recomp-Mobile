package com.ao2dc.recomp.mobile.core;

import android.content.Context;

import java.io.File;

/**
 * Canonical Android storage directory layout matching src/ao2dc_app.h and src/save_store.cpp.
 *
 * Root is getExternalFilesDir(null) (scoped storage: no broad storage permission needed,
 * user-accessible via USB/Files app under Android/data/com.ao2dc.recomp.mobile/files/).
 */
public final class AppStorage {
    private final File root;
    private final File internalFilesRoot;
    private final File cacheRoot;

    public AppStorage(Context context) {
        File ext = context.getExternalFilesDir(null);
        this.internalFilesRoot = context.getFilesDir();
        this.root = ext != null ? ext : this.internalFilesRoot;
        this.cacheRoot = context.getCacheDir();
        ensureDirs();
    }

    public AppStorage(File root, File cacheRoot) {
        this.root = root;
        this.internalFilesRoot = cacheRoot;
        this.cacheRoot = cacheRoot;
        ensureDirs();
    }

    public void ensureDirs() {
        mkdirs(root);
        mkdirs(getGameDir());
        mkdirs(getTitleUpdateDir());
        mkdirs(getDlcDir());
        mkdirs(getUserDir());
        mkdirs(getBackupsDir());
        mkdirs(getDriversDir());
        mkdirs(getExecutableDriversDir());
        mkdirs(getLogsDir());
        mkdirs(getConfigDir());
        mkdirs(getVulkanCacheDir());
    }

    private static void mkdirs(File f) {
        if (f != null && !f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.mkdirs();
        }
    }

    public File getRoot() { return root; }
    public File getGameDir() { return new File(root, "assets"); }
    public File getTitleUpdateDir() { return new File(root, "title_update"); }
    public File getDlcDir() { return new File(root, "dlc"); }
    public File getUserDir() { return new File(root, "user"); }
    public File getBackupsDir() { return new File(root, "backups"); }
    public File getDriversDir() { return new File(root, "drivers"); }
    /** App-private internal ext4 directory for AdrenoTools dlopen (external storage is noexec). */
    public File getExecutableDriversDir() { return new File(internalFilesRoot, "adrenotools_drivers"); }
    public File getLogsDir() { return new File(root, "logs"); }
    public File getConfigDir() { return new File(root, "config"); }
    public File getVulkanCacheDir() { return new File(cacheRoot, "vulkan_cache"); }

    public File getConfigTomlFile() {
        return new File(root, "ao2dc.toml");
    }

    public File getPipelineCacheFile() {
        return new File(getVulkanCacheDir(), "ao2dc_pipelines.bin");
    }

    public File getLastCrashFile() {
        return new File(getLogsDir(), "last_crash.txt");
    }

    public File getRuntimeLogFile() {
        return new File(getLogsDir(), "ao2dc_runtime.log");
    }

    public File getHdPackFile() {
        return new File(getGameDir(),
                "Content/0000000000000000/454109AB/00000002/454109AB00000000");
    }
}
