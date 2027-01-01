package com.ao2dc.recomp.mobile.core;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Verifies user-supplied Army of Two: The Devil's Cartel Xbox 360 disc files, Title Update 1,
 * HD Texture Pack (mounted in-place), and optional DLC STFS packages using exact SHA-256 hashes.
 */
public final class GameDataVerifier {

    public static final String SHA256_DEFAULT_XEX =
            "76de620af99c6a1f4c15972b726074e9c6219950842a50aecd45971dcf98bf38";
    public static final String SHA256_AO4_MAIN_XEX =
            "bedc9c918716454fdf6573af154073052272597c8b43329ed24c62b62cc2c137";
    public static final String SHA256_BUILDINFO_XEX =
            "575af0d4d5ceb1e51c1a0fc5c918d35467d02b06fc11dc6fa765c7c5b5cb0e52";
    public static final String SHA256_TITLE_UPDATE_1 =
            "12a417208649711a53687ea33be0049409b965cae7cd82d9406ed2bd536f5675";

    public enum FileStatus {
        MISSING,
        HASH_MISMATCH,
        VERIFIED
    }

    public static final class VerificationReport {
        public final FileStatus defaultXex;
        public final FileStatus ao4MainXex;
        public final FileStatus buildInfoXex;
        public final FileStatus titleUpdate1;
        public final boolean hdPackPresent;
        public final long hdPackBytes;
        public final int dlcCount;
        public final String titleUpdateFileName;

        public VerificationReport(
                FileStatus defaultXex,
                FileStatus ao4MainXex,
                FileStatus buildInfoXex,
                FileStatus titleUpdate1,
                boolean hdPackPresent,
                long hdPackBytes,
                int dlcCount,
                String titleUpdateFileName) {
            this.defaultXex = defaultXex;
            this.ao4MainXex = ao4MainXex;
            this.buildInfoXex = buildInfoXex;
            this.titleUpdate1 = titleUpdate1;
            this.hdPackPresent = hdPackPresent;
            this.hdPackBytes = hdPackBytes;
            this.dlcCount = dlcCount;
            this.titleUpdateFileName = titleUpdateFileName;
        }

        public boolean isReadyToLaunch() {
            return defaultXex == FileStatus.VERIFIED
                    && ao4MainXex == FileStatus.VERIFIED
                    && buildInfoXex == FileStatus.VERIFIED
                    && titleUpdate1 == FileStatus.VERIFIED;
        }
    }

    private GameDataVerifier() {}

    /** Fast presence check used on launcher UI thread without blocking on SHA-256 hashing. */
    public static boolean hasRequiredFilesPresent(AppStorage storage) {
        File gameDir = storage.getGameDir();
        if (!new File(gameDir, "default.xex").isFile()) return false;
        if (!new File(gameDir, "AO4.Main.xex").isFile()) return false;
        if (!new File(gameDir, "Engine.BuildInfo.xex").isFile()) return false;
        return findTitleUpdateFile(storage.getTitleUpdateDir()) != null;
    }

    /** Full cryptographic SHA-256 verification (call on background thread). */
    public static VerificationReport verifyFull(AppStorage storage) {
        File gameDir = storage.getGameDir();
        FileStatus defStatus = checkFileHash(new File(gameDir, "default.xex"), SHA256_DEFAULT_XEX);
        FileStatus mainStatus = checkFileHash(new File(gameDir, "AO4.Main.xex"), SHA256_AO4_MAIN_XEX);
        FileStatus infoStatus = checkFileHash(new File(gameDir, "Engine.BuildInfo.xex"), SHA256_BUILDINFO_XEX);

        File tuFile = findTitleUpdateFile(storage.getTitleUpdateDir());
        FileStatus tuStatus = tuFile == null
                ? FileStatus.MISSING
                : checkFileHash(tuFile, SHA256_TITLE_UPDATE_1);

        File hdPack = storage.getHdPackFile();
        boolean hdPresent = hdPack.isFile() && hdPack.length() > 100L * 1024L * 1024L;
        long hdBytes = hdPack.isFile() ? hdPack.length() : 0L;

        int dlcCount = 0;
        File[] dlcFiles = storage.getDlcDir().listFiles();
        if (dlcFiles != null) {
            for (File f : dlcFiles) {
                if (f.isFile() && !f.getName().endsWith(".md") && !f.getName().endsWith(".txt")) {
                    dlcCount++;
                }
            }
        }

        return new VerificationReport(
                defStatus, mainStatus, infoStatus, tuStatus,
                hdPresent, hdBytes, dlcCount,
                tuFile != null ? tuFile.getName() : "");
    }

    public static File findTitleUpdateFile(File tuDir) {
        File[] files = tuDir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (!f.isFile()) continue;
            String n = f.getName().toLowerCase(Locale.US);
            if (n.endsWith(".md") || n.endsWith(".txt")) continue;
            return f;
        }
        return null;
    }

    public static FileStatus checkFileHash(File file, String expectedSha256) {
        if (file == null || !file.isFile()) return FileStatus.MISSING;
        try {
            String actual = computeSha256(file);
            return expectedSha256.equalsIgnoreCase(actual)
                    ? FileStatus.VERIFIED
                    : FileStatus.HASH_MISMATCH;
        } catch (IOException e) {
            return FileStatus.HASH_MISMATCH;
        }
    }

    public static String computeSha256(File file) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), 65536)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IOException("SHA-256 computation failed for " + file, e);
        }
    }
}
