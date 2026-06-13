package org.nyusziful.pictureorganizer.Service;

import org.apache.commons.io.FileUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.Entity.InvalidReason;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;
import org.nyusziful.pictureorganizer.Service.Hash.HashSlots;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

/**
 * Verifies that an EXIF-bearing image type with intact media but no EXIF is
 * flagged invalid with reason STRIPPED (lost provenance → not a trusted
 * original). A JPEG written by ImageIO carries no EXIF, so it is a clean
 * "born without / stripped" fixture.
 */
public class StrippedExifScanTest {

    private Path tempDir;

    @Before
    public void setUp() throws Exception {
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.TEST);
        tempDir = Files.createTempDirectory("strippedExifTest_");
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
    public void jpegWithoutExifIsStripped() throws Exception {
        // A baseline JPEG with valid pixel data but no EXIF (ImageIO writes none).
        BufferedImage img = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.fillRect(0, 0, 64, 48);
        g.dispose();
        File file = tempDir.resolve("noexif.jpg").toFile();
        assertTrue("ImageIO must write the JPEG", ImageIO.write(img, "jpg", file));

        // Sanity: media hashes fine, but there is no EXIF.
        var dto = MediaFileHash.getHash(file, /* forceCalc */ true);
        assertTrue("media must hash (intact pixels)", HashSlots.isContentHash(dto.mediaHash));
        assertFalse("fixture must have no EXIF", HashSlots.isContentHash(dto.exifHash));

        MediaFileInstance instance =
                MediaFileInstanceService.getInstance().readMediaFileInstance(file);
        assertNotNull(instance);
        assertTrue("a stripped image must be invalid", instance.getMediaFileVersion().isInvalid());
        assertEquals("lost provenance is STRIPPED",
                InvalidReason.STRIPPED, instance.getMediaFileVersion().getInvalidReason());
    }
}
