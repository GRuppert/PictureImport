package org.nyusziful.pictureorganizer.Service;

import org.apache.commons.io.FileUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.DTO.Meta;
import org.nyusziful.pictureorganizer.Main.CommonProperties;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

import static org.junit.Assert.*;

/**
 * Regression test for the Step-1 duplicate-media_file bug: two byte-variants of
 * the same photo (same mediaHash, different fullHash) must share ONE media_file
 * with two versions. The historical failure was the by-image lookup using
 * {@code mf.shotnumber = :shotnumber} — never true for the NULL shotnumber of a
 * non-bracket photo — so every variant created a fresh media_file (30,558
 * duplicates in the 2026-07 parallel scan).
 */
public class DuplicateMediaFileScanTest {

    private Path tempDir;

    @Before
    public void setUp() throws Exception {
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.TEST);
        tempDir = Files.createTempDirectory("dupMediaFileTest_");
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
    public void byteVariantsShareOneMediaFile() throws Exception {
        // ImageIO writes a JPEG without EXIF -> meta.shotnumber is NULL, which is
        // the non-bracket path the historical bug lived on (the DSC08806 fixture
        // carries a Sony sequence tag and would exercise the non-NULL path).
        BufferedImage img = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.fillRect(0, 0, 64, 48);
        g.dispose();
        Path pathA = tempDir.resolve("variantA.jpg");
        Path pathB = tempDir.resolve("variantB.jpg");
        assertTrue("ImageIO must write the JPEG", ImageIO.write(img, "jpg", pathA.toFile()));
        Files.copy(pathA, pathB, StandardCopyOption.REPLACE_EXISTING);
        // JPG mediaHash digests SOS..EOI only, so trailing bytes after EOI make a
        // byte-variant: fullHash differs, mediaHash (image identity) is unchanged.
        Files.write(pathB, new byte[] {0x00, 0x00, 0x00, 0x00}, StandardOpenOption.APPEND);

        ImageDTO dtoA = MediaFileHash.getHash(pathA.toFile(), /* forceCalc */ true);
        ImageDTO dtoB = MediaFileHash.getHash(pathB.toFile(), /* forceCalc */ true);
        assertEquals("variants must share the image identity (mediaHash)", dtoA.mediaHash, dtoB.mediaHash);
        assertNotEquals("variants must differ as files (fullHash)", dtoA.fullHash, dtoB.fullHash);

        // The regression is specific to the NULL-shotnumber (non-bracket) path.
        Meta meta = ExifService.readMeta(pathA.toFile(), CommonProperties.getInstance().getZone());
        assertNull("fixture must be a non-bracket photo (shotnumber NULL)", meta.shotnumber);

        MediaFileInstance instanceA = MediaFileInstanceService.getInstance().readMediaFileInstance(pathA.toFile());
        MediaFileInstance instanceB = MediaFileInstanceService.getInstance().readMediaFileInstance(pathB.toFile());
        assertNotNull(instanceA);
        assertNotNull(instanceB);

        assertNotEquals("each variant must get its own version",
                instanceA.getMediaFileVersion().getId(), instanceB.getMediaFileVersion().getId());
        assertEquals("both variants must resolve to the same media_file",
                instanceA.getMediaFileVersion().getMediaFile().getId(),
                instanceB.getMediaFileVersion().getMediaFile().getId());
    }
}
