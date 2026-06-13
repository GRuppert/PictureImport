package org.nyusziful.pictureorganizer.Service;

import org.apache.commons.io.FileUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.Entity.Image;
import org.nyusziful.pictureorganizer.DAL.Entity.Media;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.DTO.Meta;
import org.nyusziful.pictureorganizer.Main.CommonProperties;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.Hash.HashSlots;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.Assert.*;

/**
 * Verifies the Step 1 parsed-column population: scanning a JPG persists the
 * EXIF-derived columns (software, modify/digitized dates, camera serial, pixel
 * dimensions) and the Media.exif_hash slot, matching what a fresh
 * readMeta/getHash produces — i.e. the wiring carries the values through,
 * independent of the fixture's specific EXIF content.
 */
public class ParsedColumnsScanTest {

    private static final String TEST_JPG = "DSC08806.jpg";

    private Path tempDir;

    @Before
    public void setUp() throws Exception {
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.TEST);
        tempDir = Files.createTempDirectory("parsedColumnsTest_");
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
    public void scanPersistsParsedColumns() throws Exception {
        File src = new File(getClass().getClassLoader().getResource(TEST_JPG).getFile());
        Path dest = tempDir.resolve(TEST_JPG);
        Files.copy(src.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
        File file = dest.toFile();

        // Expected values from a fresh read of the same file.
        ImageDTO dto = MediaFileHash.getHash(file, /* forceCalc */ true);
        Meta meta = ExifService.readMeta(file, CommonProperties.getInstance().getZone());
        String expectedExifHash = HashSlots.isContentHash(dto.exifHash) ? dto.exifHash : null;

        // The fixture must actually carry EXIF for this test to mean anything.
        assertTrue("fixture must have a real EXIF hash", HashSlots.isContentHash(dto.exifHash));
        assertNotNull("fixture must report pixel width", meta.pixelWidth);

        MediaFileInstance instance = MediaFileInstanceService.getInstance().readMediaFileInstance(file);
        assertNotNull("scan must persist an instance", instance);

        // MediaFileVersion whole-file writer facts
        assertEquals("software must round-trip", meta.software,
                instance.getMediaFileVersion().getSoftware());
        assertEquals("modify date must round-trip", meta.modifyDate,
                instance.getMediaFileVersion().getExifModifyDate());
        assertEquals("digitized date must round-trip", meta.digitizedDate,
                instance.getMediaFileVersion().getExifDigitizedDate());

        // Media.exif_hash slot (MAIN)
        Media main = instance.getMediaFileVersion().getMainMedia();
        assertNotNull("MAIN media must exist", main);
        assertEquals("exif_hash slot must hold the EXIF digest", expectedExifHash, main.getExifHash());

        // Image identity-stable parsed columns
        Image image = main.getImage();
        assertEquals("camera serial must round-trip", meta.cameraSerial, image.getCameraSerial());
        assertEquals("pixel width must round-trip", meta.pixelWidth, image.getPixelWidth());
        assertEquals("pixel height must round-trip", meta.pixelHeight, image.getPixelHeight());
    }
}
