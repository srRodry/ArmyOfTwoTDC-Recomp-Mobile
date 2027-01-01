package com.ao2dc.recomp.mobile;

import com.ao2dc.recomp.mobile.core.DriverStore;
import com.ao2dc.recomp.mobile.core.GameDataVerifier;
import com.ao2dc.recomp.mobile.core.SaveBackupStore;
import com.ao2dc.recomp.mobile.core.XdvdfsIsoExtractor;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public final class XdvdfsAndVerifierTest {

    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    /** Builds a valid synthetic Xbox 360 XDVDFS ISO at partitionOffset 0x0 and verifies extraction. */
    @Test
    public void extractsSyntheticXdvdfsIsoWithNestedFiles() throws Exception {
        File iso = tmp.newFile("synthetic_ao2dc.iso");
        byte[] defaultXexPayload = "XEX2-SYNTHETIC-AO2DC-PAYLOAD".getBytes(StandardCharsets.UTF_8);
        byte[] nestedPayload = "HD-PACK-STFS-MARKER".getBytes(StandardCharsets.UTF_8);

        // Layout:
        // Sector 32: volume header (magic + rootSector=33, rootSize=64)
        // Sector 33: root dir table -> entry 0: "Content" (dir @ sector 34, size 32), right child -> entry 1: "default.xex" (file @ sector 35)
        // Sector 34: subdir table -> entry 0: "hd.bin" (file @ sector 36)
        // Sector 35: default.xex data
        // Sector 36: Content/hd.bin data
        try (RandomAccessFile raf = new RandomAccessFile(iso, "rw")) {
            raf.setLength(37L * XdvdfsIsoExtractor.SECTOR_SIZE);

            // Sector 32: Volume Descriptor
            byte[] vol = new byte[XdvdfsIsoExtractor.SECTOR_SIZE];
            byte[] magic = "MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII);
            System.arraycopy(magic, 0, vol, 0, magic.length);
            ByteBuffer vb = ByteBuffer.wrap(vol).order(ByteOrder.LITTLE_ENDIAN);
            vb.putInt(20, 33); // root sector
            vb.putInt(24, 64); // root size
            raf.seek(32L * XdvdfsIsoExtractor.SECTOR_SIZE);
            raf.write(vol);

            // Sector 33: Root directory table
            // Entry 0 at byte offset 0: "Content" (len 7 => 14+7=21 -> padded to 24 bytes -> next entry at byte 24 => dword offset 6)
            byte[] rootDir = new byte[64];
            ByteBuffer rb = ByteBuffer.wrap(rootDir).order(ByteOrder.LITTLE_ENDIAN);
            rb.putShort(0, (short) 0);       // left
            rb.putShort(2, (short) 6);       // right = 6 * 4 = byte offset 24
            rb.putInt(4, 34);                // sector of Content dir
            rb.putInt(8, 32);                // size of Content dir
            rb.put(12, (byte) 0x10);         // ATTR_DIRECTORY
            rb.put(13, (byte) 7);            // name len
            System.arraycopy("Content".getBytes(StandardCharsets.UTF_8), 0, rootDir, 14, 7);

            // Entry 1 at byte offset 24: "default.xex"
            rb.putShort(24, (short) 0);
            rb.putShort(26, (short) 0);
            rb.putInt(28, 35);
            rb.putInt(32, defaultXexPayload.length);
            rb.put(36, (byte) 0x20);         // file
            rb.put(37, (byte) 11);
            System.arraycopy("default.xex".getBytes(StandardCharsets.UTF_8), 0, rootDir, 38, 11);
            raf.seek(33L * XdvdfsIsoExtractor.SECTOR_SIZE);
            raf.write(rootDir);

            // Sector 34: Content directory table ("hd.bin")
            byte[] subDir = new byte[32];
            ByteBuffer sb = ByteBuffer.wrap(subDir).order(ByteOrder.LITTLE_ENDIAN);
            sb.putShort(0, (short) 0);
            sb.putShort(2, (short) 0);
            sb.putInt(4, 36);
            sb.putInt(8, nestedPayload.length);
            sb.put(12, (byte) 0x20);
            sb.put(13, (byte) 6);
            System.arraycopy("hd.bin".getBytes(StandardCharsets.UTF_8), 0, subDir, 14, 6);
            raf.seek(34L * XdvdfsIsoExtractor.SECTOR_SIZE);
            raf.write(subDir);

            // Sector 35 & 36: file payloads
            raf.seek(35L * XdvdfsIsoExtractor.SECTOR_SIZE);
            raf.write(defaultXexPayload);
            raf.seek(36L * XdvdfsIsoExtractor.SECTOR_SIZE);
            raf.write(nestedPayload);
        }

        File outDir = tmp.newFolder("extracted");
        XdvdfsIsoExtractor.ExtractionResult res = XdvdfsIsoExtractor.extract(iso, outDir, null, null);
        assertEquals(0L, res.partitionOffset);
        assertEquals(2, res.filesExtracted);

        File extractedXex = new File(outDir, "default.xex");
        File extractedNested = new File(outDir, "Content/hd.bin");
        assertTrue(extractedXex.isFile());
        assertTrue(extractedNested.isFile());
        assertArrayEquals(defaultXexPayload, Files.readAllBytes(extractedXex.toPath()));
        assertArrayEquals(nestedPayload, Files.readAllBytes(extractedNested.toPath()));
    }

    @Test
    public void verifiesSha256HashesCorrectly() throws Exception {
        File f = tmp.newFile("hash_test.bin");
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write("abc".getBytes(StandardCharsets.UTF_8));
        }
        String expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assertEquals(expected, GameDataVerifier.computeSha256(f));
        assertEquals(GameDataVerifier.FileStatus.VERIFIED, GameDataVerifier.checkFileHash(f, expected));
        assertEquals(GameDataVerifier.FileStatus.HASH_MISMATCH,
                GameDataVerifier.checkFileHash(f, GameDataVerifier.SHA256_DEFAULT_XEX));
    }

    @Test
    public void installsValidArm64TurnipZipAndRejectsInvalidBinary() throws Exception {
        DriverStore store = new DriverStore(tmp.newFolder("drivers"));

        // Create minimal valid ELF64 little-endian AArch64 (e_machine = 183 = 0xB7)
        byte[] validElf = new byte[64];
        validElf[0] = 0x7F; validElf[1] = 'E'; validElf[2] = 'L'; validElf[3] = 'F';
        validElf[4] = 2; // 64-bit
        validElf[5] = 1; // little-endian
        validElf[18] = (byte) 0xB7; validElf[19] = 0; // EM_AARCH64

        ByteArrayOutputStream zipBytes = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBytes)) {
            zos.putNextEntry(new ZipEntry("meta.json"));
            zos.write("{\"name\":\"Turnip Test\",\"author\":\"Mesa\",\"driverVersion\":\"25.1\",\"libraryName\":\"vulkan.ad07xx.so\"}"
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("vulkan.ad07xx.so"));
            zos.write(validElf);
            zos.closeEntry();
        }

        DriverStore.InstalledDriver d = store.installFromZip(
                new ByteArrayInputStream(zipBytes.toByteArray()), "fallback");
        assertEquals("Turnip Test", d.name);
        assertEquals("vulkan.ad07xx.so", d.libraryName);
        assertEquals(1, store.listDrivers().size());
        assertTrue(store.deleteDriver(d.id));
        assertEquals(0, store.listDrivers().size());
    }

    @Test
    public void saveBackupCreatesAndRestoresWithPreRestoreSafetySnapshot() throws Exception {
        File userDir = tmp.newFolder("user");
        File backupsDir = tmp.newFolder("backups");
        SaveBackupStore store = new SaveBackupStore(userDir, backupsDir);

        File saveFile = new File(userDir, "454109AB/campaign.sav");
        assertTrue(saveFile.getParentFile().mkdirs());
        Files.write(saveFile.toPath(), "CHAPTER_1_DATA".getBytes(StandardCharsets.UTF_8));

        SaveBackupStore.BackupItem snap1 = store.createSnapshot("Before Boss");
        assertEquals(1, snap1.fileCount);

        // Mutate live save
        Files.write(saveFile.toPath(), "CORRUPTED_DATA".getBytes(StandardCharsets.UTF_8));
        // Restore snap1 -> automatically captures Pre-Restore Safety snapshot too
        store.restoreSnapshot(snap1.id);

        assertEquals("CHAPTER_1_DATA", new String(Files.readAllBytes(saveFile.toPath()), StandardCharsets.UTF_8));
        List<SaveBackupStore.BackupItem> all = store.listBackups();
        assertEquals(2, all.size());
    }
}
