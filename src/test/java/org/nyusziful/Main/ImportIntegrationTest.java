package org.nyusziful.Main;

import com.adobe.internal.xmp.XMPMeta;
import com.drew.imaging.jpeg.JpegMetadataReader;
import com.drew.metadata.xmp.XmpDirectory;
import org.apache.commons.io.FileUtils;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaFileVersionDAOImplHib;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileVersion;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;
import org.nyusziful.pictureorganizer.Service.DriveService;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifReadWriteET;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.ExifUtils.MetadataChange;
import org.nyusziful.pictureorganizer.Service.Hash.JPGHash;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static org.junit.Assert.*;

/**
 * End-to-end happy-path test for {@link ImportService#importFile(File)}:
 *
 * <ol>
 *   <li>Import a fresh JPEG (no hash, no backup) — verify DB row, image
 *       hash in XMP, XmpIntegrity, EXIF backup, and a single xmpMM:History
 *       IMPORT event were all written.</li>
 *   <li>Edit an EXIF field (Rating) via ExifTool — verify the image
 *       (pixel-only) hash is unchanged.</li>
 *   <li>Append a history amendment via {@link ExifService#addXmpHistoryEvent}
 *       — verify history count is now 2 and XmpIntegrity still validates
 *       (integrity covers the entire XMP packet including xmpMM:History).</li>
 * </ol>
 *
 * Skipped automatically when ExifTool is not on {@code PATH}.
 */
public class ImportIntegrationTest {

    private static final String TEST_JPG = "DSC08806.jpg";
    private static final String XMPMM_NS = "http://ns.adobe.com/xap/1.0/mm/";

    private Path tempDir;
    private MediaFileVersionDAOImplHib dao;

    @Before
    public void setUp() throws Exception {
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.TEST);

        dao = new MediaFileVersionDAOImplHib();
        tempDir = Files.createTempDirectory("importIntegrationTest_");
        // Persistence resolves the file's Drive by volume serial number — register
        // the temp dir's drive in the fresh in-memory DB.
        new DriveService().addLocalDrive(tempDir.toString().substring(0, 1));
    }

    @After
    public void tearDown() throws Exception {
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.PROD);
        if (tempDir != null) FileUtils.deleteDirectory(tempDir.toFile());
    }

    @Test
    public void happyPath_importThenEditMetadataThenAmendHistory() throws Exception {
        Assume.assumeTrue("ExifTool must be on PATH", exifToolAvailable());

        // ── 0. Copy the pristine fixture into a writable temp dir ────────────
        File src = new File(getClass().getClassLoader().getResource(TEST_JPG).getFile());
        Path dest = tempDir.resolve(TEST_JPG);
        Files.copy(src.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
        File file = dest.toFile();

        ImportService importService = new ImportService();
        var pristineDto = MediaFileHash.getHash(file, /* forceCalc */ true);
        String computedHashBefore = pristineDto.mediaHash;
        assertNotNull("image hash must compute", computedHashBefore);
        assertEquals("image hash should be 32 hex chars", 32, computedHashBefore.length());

        // ── 1. Full import orchestrator ──────────────────────────────────────
        assertTrue("importFile must succeed", importService.importFile(file));

        // ── 2. DB + in-file image hash agree with the computed value ────────
        // MediaFileVersion.filehash holds the whole-file hash of the pristine file.
        MediaFileVersion row = dao.getMediafileVersionByFileHash(pristineDto.fullHash);
        assertNotNull("DB row must exist after import", row);
        assertEquals("DB row hash must match the pristine fullHash",
                pristineDto.fullHash, row.getFilehash());
        assertEquals("in-file porg:ImageHash must match computed",
                computedHashBefore, JPGHash.readImageHash(file));

        // ── 3. Post-import invariants: integrity, backup, history==1 ─────────
        assertTrue("porg:XmpIntegrity must verify right after import",
                JPGHash.verifyXmpIntegrity(file));
        assertTrue("EXIF backup (BACKUPID segment) must be present",
                JPGHash.checkBackupExif(file));
        assertEquals("exactly one xmpMM:History entry (IMPORT) should exist",
                1, xmpHistoryCount(file));

        // ── 4. EXIF-only metadata edit via ExifTool ──────────────────────────
        // User rule: EXIF for user metadata; XMP is reserved for porg: + history
        // book-keeping. -Rating lives in IFD0, not XMP.
        ExifReadWriteET.updateExif(
                new ArrayList<>(Arrays.asList("-Rating=5", file.getName())),
                file.getParentFile());

        // ── 5. Image (pixel-only) hash must NOT change ───────────────────────
        String computedHashAfterEdit = MediaFileHash.getHash(file, /* forceCalc */ true).mediaHash;
        assertEquals("image hash must be pixel-only and stable across EXIF edits",
                computedHashBefore, computedHashAfterEdit);

        // Sanity: the porg:ImageHash embedded in the file should also still
        // be readable and equal to the original. If ExifTool stripped or
        // corrupted the porg: namespace during the -Rating=5 write, this is
        // where we'll find out.
        assertEquals("embedded porg:ImageHash must survive an EXIF-only ExifTool write",
                computedHashBefore, JPGHash.readImageHash(file));

        // ── 6. Amend xmpMM:History with the Rating change ────────────────────
        ExifService.addXmpHistoryEvent(file, "2.0",
                List.of(new MetadataChange("Rating", "0", "5")),
                null);

        // ── 7. Post-amendment invariants ─────────────────────────────────────
        assertEquals("xmpMM:History should now have 2 entries (IMPORT + EDIT)",
                2, xmpHistoryCount(file));
        assertTrue("porg:XmpIntegrity must still verify after an xmpMM:History amendment",
                JPGHash.verifyXmpIntegrity(file));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private static boolean exifToolAvailable() {
        try {
            Process p = new ProcessBuilder("exiftool", "-ver")
                    .redirectErrorStream(true).start();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static int xmpHistoryCount(File file) throws Exception {
        Collection<XmpDirectory> dirs = JpegMetadataReader.readMetadata(file)
                .getDirectoriesOfType(XmpDirectory.class);
        if (dirs.isEmpty()) return 0;
        XMPMeta meta = dirs.iterator().next().getXMPMeta();
        if (meta == null) return 0;
        return meta.countArrayItems(XMPMM_NS, "History");
    }
}
