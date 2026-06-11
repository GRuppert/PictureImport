package org.nyusziful.pictureorganizer.Service;

import org.junit.After;
import org.junit.Test;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifReadWriteET;
import org.nyusziful.pictureorganizer.Service.Hash.JPGHash;
import org.nyusziful.pictureorganizer.Service.Hash.JpegXmpStore;
import org.nyusziful.pictureorganizer.Service.Rename.RenameService;
import org.nyusziful.pictureorganizer.UI.Model.TableViewMediaFileInstance;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Pins the writer-freeze contract (D-15): while {@link ClassificationLock} is
 * held, every gated writer-freeze-set entry point refuses with
 * {@link IllegalStateException} and the target file stays byte-untouched;
 * after release the writers work again.
 */
public class ClassificationLockTest {

    private static final String TEST_JPG = "DSC08806.jpg";

    @After
    public void releaseLock() {
        ClassificationLock.release();
    }

    @Test
    public void doubleAcquireRefused() {
        ClassificationLock.acquire("first");
        try {
            ClassificationLock.acquire("second");
            fail("second acquire must be refused");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("first"));
        }
        ClassificationLock.release();
        ClassificationLock.acquire("third"); // re-acquire after release works
    }

    @Test
    public void gatedWritersRefuseWhileHeldAndWorkAfterRelease() throws Exception {
        File src = new File(getClass().getClassLoader().getResource(TEST_JPG).getFile());
        Path tempDir = Files.createTempDirectory("classificationLockTest_");
        try {
            File file = tempDir.resolve(TEST_JPG).toFile();
            Files.copy(src.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            byte[] pristine = Files.readAllBytes(file.toPath());

            ClassificationLock.acquire("ClassificationLockTest");

            assertThrows("XmpStore.update must be frozen", IllegalStateException.class,
                    () -> JpegXmpStore.getInstance().update(file, meta -> { }));
            assertThrows("addBackupExif must be frozen", IllegalStateException.class,
                    () -> JPGHash.addBackupExif(file, true));
            assertThrows("ExifTool updateExif must be frozen (before forking the shell)",
                    IllegalStateException.class,
                    () -> ExifReadWriteET.updateExif(
                            new ArrayList<>(List.of("-Rating=5", file.getName())), file.getParentFile()));
            assertThrows("RenameService.write must be frozen", IllegalStateException.class,
                    () -> RenameService.write(file.toPath(), tempDir.resolve("renamed.jpg"),
                            TableViewMediaFileInstance.WriteMethod.MOVE, false));

            assertArrayEquals("frozen writers must not have touched a byte",
                    pristine, Files.readAllBytes(file.toPath()));

            ClassificationLock.release();
            assertTrue("writer must work again after release",
                    JpegXmpStore.getInstance().update(file, meta -> { }));
        } finally {
            ClassificationLock.release();
            org.apache.commons.io.FileUtils.deleteDirectory(tempDir.toFile());
        }
    }
}
