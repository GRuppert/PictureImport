package org.nyusziful.Main;

import org.apache.commons.io.FileUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;
import org.nyusziful.pictureorganizer.Service.DriveService;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.Hash.JPEGMediaFileStruct;
import org.nyusziful.pictureorganizer.Service.Hash.JPEGSegment;
import org.nyusziful.pictureorganizer.Service.Hash.JPGHash;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;
import org.nyusziful.pictureorganizer.Service.Hash.XmpAppSegment;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * End-to-end byte-level contract of {@link ImportService#importFile(File)} on a JPG:
 *
 * <ol>
 *   <li>The only structural changes to the file are the two inserted APP1 segments —
 *       the BACKUPID Exif copy and the XMP packet (porg:ImageHash + porg:XmpIntegrity
 *       + xmpMM:History). Every other byte is preserved verbatim.</li>
 *   <li>The {@code .bak} sidecar is byte-identical to the pre-import original.</li>
 *   <li>The media data is not corrupted (pixel-only hash unchanged).</li>
 *   <li>The full EXIF is still readable after import and carries the same values.</li>
 *   <li>The live Exif segment matches the in-file BACKUPID backup copy.</li>
 * </ol>
 *
 * Pure Java — no ExifTool required.
 */
public class ImportE2ETest {

    private static final String TEST_JPG = "DSC08806.jpg";

    private Path tempDir;

    @Before
    public void setUp() throws Exception {
        // TEST mode must be set before the first getInstance() so the h2-picture
        // persistence unit is used instead of MySQL.
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.TEST);
        tempDir = Files.createTempDirectory("importE2ETest_");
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
    public void importAddsOnlyBackupAndXmp_preservesAllBytesAndExif() throws Exception {
        // ── 0. Pristine fixture into a writable temp dir ─────────────────────
        File src = new File(getClass().getClassLoader().getResource(TEST_JPG).getFile());
        Path dest = tempDir.resolve(TEST_JPG);
        Files.copy(src.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
        File file = dest.toFile();

        byte[] pristineBytes = Files.readAllBytes(dest);
        int pristineSegmentCount = JPGHash.scan(file).getSegments().size();
        String mediaHashBefore = MediaFileHash.getHash(file, /* forceCalc */ true).mediaHash;
        List<String[]> exifBefore = ExifService.readMeta(file);
        assertFalse("fixture must carry readable EXIF", exifBefore.isEmpty());

        // ── 1. Full import ───────────────────────────────────────────────────
        assertTrue("importFile must succeed", new ImportService().importFile(file));

        byte[] importedBytes = Files.readAllBytes(dest);

        // ── 2. Exactly two segments added: BACKUPID copy + XMP APP1 ─────────
        JPEGMediaFileStruct struct = JPGHash.scan(file);
        assertEquals("import must add exactly two segments (Backup + XMP); map after import:\n"
                        + segmentMap(struct),
                pristineSegmentCount + 2, struct.getSegments().size());

        JPEGSegment xmpSeg = XmpAppSegment.findXmpApp1(struct);
        assertNotNull("imported file must contain an XMP APP1 segment", xmpSeg);

        JPEGSegment backupSeg = null;
        for (JPEGSegment seg : struct.getSegments()) {
            if ("Backup".equals(seg.getId())) {
                backupSeg = seg;
                break;
            }
        }
        assertNotNull("imported file must contain a BACKUPID APP1 segment", backupSeg);

        // ── 3. Everything except the two inserted segments is verbatim ──────
        byte[] reconstructed = withoutRanges(importedBytes,
                backupSeg.getStartAddress(), backupSeg.getLength(),
                xmpSeg.getStartAddress(), xmpSeg.getLength());
        assertArrayEquals("removing the two inserted segments must reproduce the pristine file",
                pristineBytes, reconstructed);

        // ── 4. .bak sidecar is the byte-identical pre-import original ────────
        File bak = new File(file.getPath() + ".bak");
        assertTrue(".bak sidecar must exist after import", bak.exists());
        assertArrayEquals(".bak must be byte-identical to the pre-import original",
                pristineBytes, Files.readAllBytes(bak.toPath()));

        // ── 5. Media data untouched ───────────────────────────────────────────
        assertEquals("pixel-only media hash must be unchanged by import",
                mediaHashBefore, MediaFileHash.getHash(file, /* forceCalc */ true).mediaHash);

        // ── 6. Full EXIF still readable with unchanged values ────────────────
        List<String[]> exifAfter = ExifService.readMeta(file);
        Map<String, Integer> after = tagMultiset(exifAfter);
        for (Map.Entry<String, Integer> entry : tagMultiset(exifBefore).entrySet()) {
            Integer count = after.get(entry.getKey());
            assertTrue("EXIF tag lost or changed by import: " + entry.getKey(),
                    count != null && count >= entry.getValue());
        }

        // ── 7. Live Exif matches the in-file BACKUPID copy ────────────────────
        assertTrue("live Exif segment must match the BACKUPID backup copy",
                JPGHash.validateAgainstBackupExif(file));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    /** Copies {@code bytes} minus the two given [start, start+length) ranges. */
    private static byte[] withoutRanges(byte[] bytes,
                                        long start1, long len1,
                                        long start2, long len2) {
        byte[] out = new byte[(int) (bytes.length - len1 - len2)];
        int o = 0;
        for (int i = 0; i < bytes.length; i++) {
            if (i >= start1 && i < start1 + len1) continue;
            if (i >= start2 && i < start2 + len2) continue;
            out[o++] = bytes[i];
        }
        assertEquals("inserted segment ranges must not overlap", out.length, o);
        return out;
    }

    private static String segmentMap(JPEGMediaFileStruct struct) {
        StringBuilder sb = new StringBuilder();
        for (JPEGSegment seg : struct.getSegments()) {
            sb.append(String.format("  marker=0x%02X id=%-8s start=%d length=%d%n",
                    seg.getMarker(), String.valueOf(seg.getId()).trim(),
                    seg.getStartAddress(), seg.getLength()));
        }
        return sb.toString();
    }

    /** Multiset of "tagName=value" so repeated tags across directories compare correctly. */
    private static Map<String, Integer> tagMultiset(List<String[]> tags) {
        Map<String, Integer> set = new HashMap<>();
        for (String[] tag : tags) {
            String key = tag[0] + "=" + (tag.length > 1 ? tag[1] : "");
            set.merge(key, 1, Integer::sum);
        }
        return set;
    }
}
