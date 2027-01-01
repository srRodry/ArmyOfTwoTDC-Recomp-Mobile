package com.ao2dc.recomp.mobile.core;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Manages AdrenoTools custom Vulkan driver packages (.zip containing meta.json + libvulkan*.so).
 * Validates ELF64 ARM64 magic headers and prevents zip-slip traversal before registering a driver.
 */
public final class DriverStore {

    public static final class InstalledDriver {
        public final String id;
        public final String name;
        public final String author;
        public final String version;
        public final String libraryName;
        public final String dirPath;
        public final String sha256;

        public InstalledDriver(String id, String name, String author, String version,
                               String libraryName, String dirPath, String sha256) {
            this.id = id;
            this.name = name;
            this.author = author;
            this.version = version;
            this.libraryName = libraryName;
            this.dirPath = dirPath;
            this.sha256 = sha256;
        }
    }

    private final File driversRoot;

    public DriverStore(AppStorage storage) {
        this(storage.getDriversDir());
    }

    public DriverStore(File driversRoot) {
        this.driversRoot = driversRoot;
        if (!driversRoot.exists()) {
            //noinspection ResultOfMethodCallIgnored
            driversRoot.mkdirs();
        }
    }

    public List<InstalledDriver> listDrivers() {
        List<InstalledDriver> result = new ArrayList<>();
        File[] dirs = driversRoot.listFiles();
        if (dirs == null) return result;
        for (File dir : dirs) {
            if (!dir.isDirectory()) continue;
            InstalledDriver d = readDriverDir(dir);
            if (d != null) {
                result.add(d);
            }
        }
        Collections.sort(result, Comparator.comparing(a -> a.name.toLowerCase(Locale.US)));
        return result;
    }

    public InstalledDriver findById(String id) {
        if (id == null || id.isEmpty()) return null;
        for (InstalledDriver d : listDrivers()) {
            if (d.id.equals(id)) return d;
        }
        return null;
    }

    public boolean deleteDriver(String id) {
        if (id == null || id.isEmpty() || id.contains("/") || id.contains("..")) return false;
        File dir = new File(driversRoot, id);
        return deleteRecursive(dir);
    }

    /**
     * Installs an AdrenoTools driver package from an InputStream (.zip).
     * Requires at least one valid ELF64 aarch64 shared library (.so).
     */
    public InstalledDriver installFromZip(InputStream zipStream, String fallbackName) throws IOException {
        String id = "drv_" + System.currentTimeMillis();
        File targetDir = new File(driversRoot, id);
        if (!targetDir.mkdirs() && !targetDir.isDirectory()) {
            throw new IOException("Could not create driver folder: " + targetDir);
        }

        String metaJsonRaw = null;
        String foundSoName = null;
        File foundSoFile = null;

        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(zipStream))) {
            ZipEntry entry;
            byte[] buf = new byte[16384];
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String baseName = new File(entry.getName()).getName();
                if (baseName.isEmpty() || baseName.contains("..")) continue;

                if ("meta.json".equalsIgnoreCase(baseName)) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    int n;
                    while ((n = zis.read(buf)) > 0) baos.write(buf, 0, n);
                    metaJsonRaw = baos.toString(StandardCharsets.UTF_8.name());
                } else if (baseName.endsWith(".so")) {
                    File out = new File(targetDir, baseName);
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                    if (foundSoFile == null || baseName.toLowerCase(Locale.US).contains("vulkan")) {
                        foundSoFile = out;
                        foundSoName = baseName;
                    }
                }
            }
        } catch (IOException e) {
            deleteRecursive(targetDir);
            throw e;
        }

        if (foundSoFile == null || !isValidArm64Elf(foundSoFile)) {
            deleteRecursive(targetDir);
            throw new IOException("Invalid AdrenoTools package: no ARM64 Vulkan .so library found.");
        }

        String name = fallbackName != null && !fallbackName.isEmpty() ? fallbackName : foundSoName;
        String author = "Community / Mesa Turnip";
        String version = "Custom";
        String libName = foundSoName;

        if (metaJsonRaw != null) {
            try {
                JSONObject obj = new JSONObject(metaJsonRaw);
                if (obj.has("name") && !obj.optString("name").isEmpty()) {
                    name = obj.optString("name");
                }
                if (obj.has("author") && !obj.optString("author").isEmpty()) {
                    author = obj.optString("author");
                }
                if (obj.has("driverVersion") && !obj.optString("driverVersion").isEmpty()) {
                    version = obj.optString("driverVersion");
                }
                String metaLib = obj.optString("libraryName", "");
                if (!metaLib.isEmpty() && new File(targetDir, metaLib).isFile()) {
                    libName = metaLib;
                    foundSoFile = new File(targetDir, metaLib);
                }
            } catch (Exception ignored) {
            }
        }

        String sha256 = sha256Hex(foundSoFile);
        try {
            JSONObject manifest = new JSONObject();
            manifest.put("id", id);
            manifest.put("name", name);
            manifest.put("author", author);
            manifest.put("version", version);
            manifest.put("libraryName", libName);
            manifest.put("sha256", sha256);
            try (FileOutputStream fos = new FileOutputStream(new File(targetDir, "ao2dc_driver.json"))) {
                fos.write(manifest.toString(2).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            deleteRecursive(targetDir);
            throw new IOException("Failed writing driver metadata", e);
        }

        return new InstalledDriver(id, name, author, version, libName, targetDir.getAbsolutePath(), sha256);
    }

    private InstalledDriver readDriverDir(File dir) {
        File meta = new File(dir, "ao2dc_driver.json");
        if (!meta.isFile()) return null;
        try {
            String raw = readText(meta);
            JSONObject o = new JSONObject(raw);
            String libName = o.optString("libraryName", "");
            if (libName.isEmpty() || !new File(dir, libName).isFile()) return null;
            return new InstalledDriver(
                    o.optString("id", dir.getName()),
                    o.optString("name", dir.getName()),
                    o.optString("author", ""),
                    o.optString("version", ""),
                    libName,
                    dir.getAbsolutePath(),
                    o.optString("sha256", ""));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Stages an installed driver's .so files into app-private internal storage (ext4) so
     * AdrenoTools' android_dlopen_ext can map and execute them (external storage is mounted noexec).
     */
    public static InstalledDriver stageForExecution(InstalledDriver drv, File execDriversRoot)
            throws IOException {
        if (drv == null || execDriversRoot == null) {
            return drv;
        }
        File srcDir = new File(drv.dirPath);
        if (!srcDir.isDirectory()) {
            return drv;
        }
        File dstDir = new File(execDriversRoot, drv.id);
        if (!dstDir.exists() && !dstDir.mkdirs() && !dstDir.isDirectory()) {
            throw new IOException("Could not create executable driver dir: " + dstDir);
        }
        //noinspection ResultOfMethodCallIgnored
        dstDir.setReadable(true, false);
        //noinspection ResultOfMethodCallIgnored
        dstDir.setExecutable(true, false);

        File[] files = srcDir.listFiles();
        if (files != null) {
            byte[] buf = new byte[32768];
            for (File src : files) {
                if (!src.isFile() || !src.getName().endsWith(".so")) continue;
                File dst = new File(dstDir, src.getName());
                if (!dst.isFile() || dst.length() != src.length()
                        || dst.lastModified() < src.lastModified()) {
                    File tmp = new File(dstDir, src.getName() + ".tmp");
                    try (InputStream in = new FileInputStream(src);
                         FileOutputStream out = new FileOutputStream(tmp)) {
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                    }
                    if (dst.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        dst.delete();
                    }
                    if (!tmp.renameTo(dst)) {
                        throw new IOException("Failed staging driver library: " + dst);
                    }
                }
                //noinspection ResultOfMethodCallIgnored
                dst.setReadable(true, false);
                //noinspection ResultOfMethodCallIgnored
                dst.setExecutable(true, false);
            }
        }
        return new InstalledDriver(
                drv.id, drv.name, drv.author, drv.version,
                drv.libraryName, dstDir.getAbsolutePath(), drv.sha256);
    }

    /** Verifies ELF64 little-endian AArch64 (e_machine == 0xB7 == 183). */
    public static boolean isValidArm64Elf(File file) {
        byte[] hdr = new byte[20];
        try (InputStream in = new FileInputStream(file)) {
            int read = in.read(hdr);
            if (read < 20) return false;
        } catch (IOException e) {
            return false;
        }
        boolean magic = hdr[0] == 0x7F && hdr[1] == 'E' && hdr[2] == 'L' && hdr[3] == 'F';
        boolean elf64 = hdr[4] == 2;
        boolean littleEndian = hdr[5] == 1;
        int eMachine = (hdr[18] & 0xFF) | ((hdr[19] & 0xFF) << 8);
        return magic && elf64 && littleEndian && eMachine == 183;
    }

    private static String sha256Hex(File file) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IOException("SHA-256 failed", e);
        }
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
}
