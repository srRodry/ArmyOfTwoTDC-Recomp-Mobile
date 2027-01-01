package com.ao2dc.recomp.mobile.core;

import android.os.Build;

import com.ao2dc.recomp.mobile.BuildConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Collects device, SoC, GPU, driver, config, and native crash diagnostics (<files>/logs/last_crash.txt).
 */
public final class CrashLogManager {
    private CrashLogManager() {}

    public static String readLastCrash(AppStorage storage) {
        File crashFile = storage.getLastCrashFile();
        if (!crashFile.isFile()) return "";
        try {
            return readSmallText(crashFile, 32768);
        } catch (IOException e) {
            return "Error reading crash log: " + e.getMessage();
        }
    }

    public static boolean clearLastCrash(AppStorage storage) {
        File crashFile = storage.getLastCrashFile();
        return crashFile.isFile() && crashFile.delete();
    }

    public static String buildDiagnosticReport(
            AppStorage storage,
            AppPrefs.SettingsSnapshot settings,
            GpuProfiler.GpuProfile gpu,
            DriverStore.InstalledDriver activeDriver) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("=== AO2: The Devil's Cartel Mobile Diagnostics ===\n");
        sb.append("App Version: ").append(BuildConfig.VERSION_NAME)
                .append(" (ReXGlue SDK ").append(BuildConfig.REXGLUE_SDK_VERSION).append(")\n");
        sb.append("Native Runtime Packaged: ").append(BuildConfig.HAS_NATIVE_RUNTIME_PACKAGED).append('\n');
        sb.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (Android ").append(Build.VERSION.RELEASE)
                .append(", API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("SoC / Hardware: ").append(gpu.socModel).append(" / ").append(Build.HARDWARE).append('\n');
        sb.append("GPU Renderer: ").append(gpu.renderer).append(" [").append(gpu.vendor).append("]\n");
        sb.append("GPU Family / Tier: ").append(gpu.family).append(" / ").append(gpu.tier).append('\n');
        sb.append("Vulkan Driver Mode: ").append(settings.driverMode);
        if (activeDriver != null) {
            sb.append(" (").append(activeDriver.name).append(" • ").append(activeDriver.libraryName).append(")");
        }
        sb.append('\n');
        sb.append("Profile: ").append(settings.preset)
                .append(" | ").append(settings.resolutionHeight).append("p")
                .append(" @ ").append(settings.targetFps).append(" FPS")
                .append(" | AA=").append(settings.postAa)
                .append(" | SSAO Fix=").append(settings.disableSsao)
                .append(" | AsyncOccl=").append(settings.asyncOcclusion)
                .append(" | ADPF=").append(settings.bigCoreAdpf)
                .append(" | FG=").append(settings.frameGenMode)
                .append(' ').append(settings.frameGenFactor).append("x\n");
        sb.append("Storage Root: ").append(storage.getRoot().getAbsolutePath()).append('\n');
        sb.append("Game Data Present: ").append(GameDataVerifier.hasRequiredFilesPresent(storage)).append('\n');

        String crash = readLastCrash(storage);
        sb.append("\n--- Last Native Crash ---\n");
        sb.append(crash.isEmpty() ? "(none recorded)\n" : crash).append('\n');

        File cfg = storage.getConfigTomlFile();
        if (cfg.isFile()) {
            sb.append("\n--- Active ao2dc.toml ---\n");
            try {
                sb.append(readSmallText(cfg, 16384));
            } catch (IOException ignored) {
            }
        }

        File latestLog = findLatestNativeLog(storage);
        if (latestLog != null && latestLog.isFile() && latestLog.length() > 0) {
            sb.append("\n--- Native Log (").append(latestLog.getName()).append(", ")
                    .append(latestLog.length()).append(" bytes) ---\n");
            try {
                if (latestLog.length() <= 24576L) {
                    sb.append(readSmallText(latestLog, 24576));
                } else {
                    sb.append("[Startup / Driver Init]\n");
                    sb.append(readSmallText(latestLog, 8192));
                    sb.append("\n[...middle truncated...]\n[Recent Activity]\n");
                    sb.append(readTailText(latestLog, 16384));
                }
            } catch (IOException e) {
                sb.append("Error reading native log: ").append(e.getMessage()).append('\n');
            }
        }
        return sb.toString();
    }

    private static File findLatestNativeLog(AppStorage storage) {
        File logsDir = storage.getLogsDir();
        if (!logsDir.isDirectory()) return null;
        File[] files = logsDir.listFiles();
        if (files == null) return null;
        File newest = null;
        for (File f : files) {
            if (!f.isFile()) continue;
            String name = f.getName();
            if (!name.endsWith(".log")) continue;
            if (newest == null || f.lastModified() > newest.lastModified()) {
                newest = f;
            }
        }
        return newest;
    }

    private static String readSmallText(File file, int maxBytes) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = in.read(buf)) > 0 && total < maxBytes) {
                int take = Math.min(n, maxBytes - total);
                baos.write(buf, 0, take);
                total += take;
            }
        }
        return baos.toString(StandardCharsets.UTF_8.name());
    }

    private static String readTailText(File file, int maxBytes) throws IOException {
        long len = file.length();
        long skip = Math.max(0L, len - maxBytes);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            long skipped = 0L;
            while (skipped < skip) {
                long s = in.skip(skip - skipped);
                if (s <= 0L) break;
                skipped += s;
            }
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                baos.write(buf, 0, n);
            }
        }
        String text = baos.toString(StandardCharsets.UTF_8.name());
        if (skip > 0L) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline >= 0 && firstNewline + 1 < text.length()) {
                text = "[...truncated...]\n" + text.substring(firstNewline + 1);
            }
        }
        return text;
    }
}
