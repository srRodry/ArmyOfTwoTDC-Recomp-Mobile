package com.ao2dc.recomp.mobile.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure-Java Xbox 360 GDFX / XDVDFS ISO extractor.
 *
 * Automatically detects the XDVDFS game partition offset across standard dump formats:
 *   - 0x00000000 (extracted / rebuilt XISO)
 *   - 0x0FD90000 (Xbox 360 XGD2 redump ISO)
 *   - 0x02080000 (Xbox 360 XGD3 redump ISO)
 *   - 0x18300000 (Original Xbox / legacy dual-partition ISO)
 *
 * Streams files directly to disk with low memory usage (~256 KB buffer) and strict path
 * traversal protection.
 */
public final class XdvdfsIsoExtractor {

    public static final int SECTOR_SIZE = 2048;
    private static final byte[] XDVDFS_MAGIC = "MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII);
    private static final long[] CANDIDATE_OFFSETS = {
            0x00000000L,
            0x0FD90000L,
            0x02080000L,
            0x18300000L
    };
    private static final int ATTR_DIRECTORY = 0x10;

    public interface ProgressListener {
        void onProgress(String currentPath, int filesExtracted, int totalFiles, long bytesDone, long totalBytes);
    }

    public static final class ExtractionResult {
        public final long partitionOffset;
        public final int filesExtracted;
        public final long bytesExtracted;

        public ExtractionResult(long partitionOffset, int filesExtracted, long bytesExtracted) {
            this.partitionOffset = partitionOffset;
            this.filesExtracted = filesExtracted;
            this.bytesExtracted = bytesExtracted;
        }
    }

    private static final class FileEntry {
        final String relativePath;
        final long sector;
        final long size;
        final boolean isDirectory;

        FileEntry(String relativePath, long sector, long size, boolean isDirectory) {
            this.relativePath = relativePath;
            this.sector = sector;
            this.size = size;
            this.isDirectory = isDirectory;
        }
    }

    private XdvdfsIsoExtractor() {}

    /** Detects the byte offset of the XDVDFS game partition, or returns -1 if not a valid ISO. */
    public static long detectPartitionOffset(RandomAccessFile raf) throws IOException {
        long length = raf.length();
        byte[] probe = new byte[XDVDFS_MAGIC.length];
        for (long base : CANDIDATE_OFFSETS) {
            long headerPos = base + 32L * SECTOR_SIZE;
            if (headerPos + SECTOR_SIZE > length) continue;
            raf.seek(headerPos);
            raf.readFully(probe);
            if (matchesMagic(probe)) {
                return base;
            }
        }
        return -1L;
    }

    /** Extracts all files from an Xbox 360 ISO into {@code outputDir}. */
    public static ExtractionResult extract(
            File isoFile,
            File outputDir,
            ProgressListener listener,
            AtomicBoolean cancelled) throws IOException {
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw new IOException("Could not create output directory: " + outputDir);
        }
        String canonicalRoot = outputDir.getCanonicalPath() + File.separator;

        try (RandomAccessFile raf = new RandomAccessFile(isoFile, "r")) {
            long partitionOffset = detectPartitionOffset(raf);
            if (partitionOffset < 0) {
                throw new IOException("Not a valid Xbox 360 XDVDFS/GDFX ISO image.");
            }

            // Read 2048-byte volume descriptor at sector 32
            byte[] header = new byte[SECTOR_SIZE];
            raf.seek(partitionOffset + 32L * SECTOR_SIZE);
            raf.readFully(header);
            ByteBuffer hb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            long rootSector = hb.getInt(20) & 0xFFFFFFFFL;
            long rootSize = hb.getInt(24) & 0xFFFFFFFFL;

            List<FileEntry> allEntries = new ArrayList<>();
            Deque<FileEntry> pendingDirs = new ArrayDeque<>();
            pendingDirs.add(new FileEntry("", rootSector, rootSize, true));

            while (!pendingDirs.isEmpty()) {
                if (cancelled != null && cancelled.get()) {
                    throw new IOException("Extraction cancelled by user.");
                }
                FileEntry dir = pendingDirs.pop();
                if (dir.size == 0) continue;
                if (dir.size > 32L * 1024L * 1024L) {
                    throw new IOException("Corrupt XDVDFS directory table size: " + dir.size);
                }
                byte[] table = new byte[(int) dir.size];
                raf.seek(partitionOffset + dir.sector * SECTOR_SIZE);
                raf.readFully(table);

                parseDirectoryTable(table, dir.relativePath, allEntries, pendingDirs);
            }

            long totalBytes = 0;
            int totalFiles = 0;
            for (FileEntry e : allEntries) {
                if (!e.isDirectory) {
                    totalFiles++;
                    totalBytes += e.size;
                }
            }

            byte[] ioBuf = new byte[256 * 1024];
            int filesDone = 0;
            long bytesDone = 0;

            for (FileEntry e : allEntries) {
                if (cancelled != null && cancelled.get()) {
                    throw new IOException("Extraction cancelled by user.");
                }
                File outFile = new File(outputDir, e.relativePath);
                String canonicalOut = outFile.getCanonicalPath();
                if (!canonicalOut.startsWith(canonicalRoot)) {
                    throw new IOException("Blocked unsafe path in ISO: " + e.relativePath);
                }

                if (e.isDirectory) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.mkdirs();
                    continue;
                }

                File parent = outFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }

                raf.seek(partitionOffset + e.sector * SECTOR_SIZE);
                long remaining = e.size;
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    while (remaining > 0) {
                        if (cancelled != null && cancelled.get()) {
                            throw new IOException("Extraction cancelled by user.");
                        }
                        int chunk = (int) Math.min(ioBuf.length, remaining);
                        int read = raf.read(ioBuf, 0, chunk);
                        if (read <= 0) {
                            throw new IOException("Unexpected EOF while extracting " + e.relativePath);
                        }
                        fos.write(ioBuf, 0, read);
                        remaining -= read;
                        bytesDone += read;
                    }
                }
                filesDone++;
                if (listener != null) {
                    listener.onProgress(e.relativePath, filesDone, totalFiles, bytesDone, totalBytes);
                }
            }

            return new ExtractionResult(partitionOffset, filesDone, bytesDone);
        }
    }

    private static void parseDirectoryTable(
            byte[] table,
            String basePath,
            List<FileEntry> outEntries,
            Deque<FileEntry> pendingDirs) {
        ByteBuffer bb = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN);
        Deque<Integer> nodeOffsets = new ArrayDeque<>();
        nodeOffsets.push(0);

        boolean[] visited = new boolean[table.length];
        while (!nodeOffsets.isEmpty()) {
            int offset = nodeOffsets.pop();
            if (offset < 0 || offset + 14 > table.length || visited[offset]) {
                continue;
            }
            visited[offset] = true;

            int left = bb.getShort(offset) & 0xFFFF;
            int right = bb.getShort(offset + 2) & 0xFFFF;
            long sector = bb.getInt(offset + 4) & 0xFFFFFFFFL;
            long size = bb.getInt(offset + 8) & 0xFFFFFFFFL;
            int attr = bb.get(offset + 12) & 0xFF;
            int nameLen = bb.get(offset + 13) & 0xFF;

            if (left != 0 && left != 0xFFFF) {
                nodeOffsets.push(left * 4);
            }
            if (right != 0 && right != 0xFFFF) {
                nodeOffsets.push(right * 4);
            }

            if (nameLen == 0 || offset + 14 + nameLen > table.length) {
                continue;
            }
            String name = new String(table, offset + 14, nameLen, StandardCharsets.UTF_8);
            if (".".equals(name) || "..".equals(name) || name.contains("/") || name.contains("\\")) {
                continue;
            }

            String rel = basePath.isEmpty() ? name : (basePath + "/" + name);
            boolean isDir = (attr & ATTR_DIRECTORY) != 0;
            FileEntry entry = new FileEntry(rel, sector, size, isDir);
            outEntries.add(entry);
            if (isDir) {
                pendingDirs.add(entry);
            }
        }
    }

    private static boolean matchesMagic(byte[] probe) {
        if (probe.length < XDVDFS_MAGIC.length) return false;
        for (int i = 0; i < XDVDFS_MAGIC.length; i++) {
            if (probe[i] != XDVDFS_MAGIC[i]) return false;
        }
        return true;
    }
}
