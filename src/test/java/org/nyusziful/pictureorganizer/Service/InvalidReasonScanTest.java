package org.nyusziful.pictureorganizer.Service;

import org.apache.commons.io.FileUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.Entity.InvalidReason;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.Assert.*;

/**
 * Verifies that an unhashable file is persisted invalid with the right
 * {@code invalid_reason} (D-18): the deliberately-broken Samsung fixture
 * (corrupt APP1 length) is DAMAGED; a JPEG cut off before its EOI is TRUNCATED.
 */
public class InvalidReasonScanTest {

    private static final String DAMAGED_JPG = "20160627_173442_GT-I9195I-20160627_173443.jpg";
    private static final String HEALTHY_JPG = "DSC08806.jpg";

    private Path tempDir;

    @Before
    public void setUp() throws Exception {
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.TEST);
        tempDir = Files.createTempDirectory("invalidReasonTest_");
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
    public void corruptMetadataIsDamaged() throws Exception {
        File src = new File(getClass().getClassLoader().getResource(DAMAGED_JPG).getFile());
        Path dest = tempDir.resolve("broken.jpg");
        Files.copy(src.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);

        MediaFileInstance instance =
                MediaFileInstanceService.getInstance().readMediaFileInstance(dest.toFile());
        assertNotNull(instance);
        assertTrue("broken file must be invalid", instance.getMediaFileVersion().isInvalid());
        assertEquals("corrupt metadata is DAMAGED",
                InvalidReason.DAMAGED, instance.getMediaFileVersion().getInvalidReason());
    }

    @Test
    public void truncatedFileIsTruncated() throws Exception {
        // Cut a healthy JPEG short so the media-data read runs off the end before EOI.
        File src = new File(getClass().getClassLoader().getResource(HEALTHY_JPG).getFile());
        byte[] full = Files.readAllBytes(src.toPath());
        byte[] truncated = new byte[full.length / 2];
        System.arraycopy(full, 0, truncated, 0, truncated.length);
        Path dest = tempDir.resolve("truncated.jpg");
        Files.write(dest, truncated);

        MediaFileInstance instance =
                MediaFileInstanceService.getInstance().readMediaFileInstance(dest.toFile());
        assertNotNull(instance);
        assertTrue("truncated file must be invalid", instance.getMediaFileVersion().isInvalid());
        assertEquals("a file that ends before EOI is TRUNCATED",
                InvalidReason.TRUNCATED, instance.getMediaFileVersion().getInvalidReason());
    }
}
