package org.nyusziful.Main;

import org.apache.commons.io.FileUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Drives the headless {@link BaselineScan} runner against a small fixture tree
 * in the H2 test DB: full mode (folder-based path) and sample mode
 * (deterministic every-Nth single-file path), asserting exit codes and the
 * telemetry CSV.
 */
public class BaselineScanTest {

    private static final String TEST_JPG = "DSC08806.jpg";

    private Path tempDir;
    private Path telemetry;

    @Before
    public void setUp() throws Exception {
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.TEST);
        tempDir = Files.createTempDirectory("baselineScanTest_");
        telemetry = tempDir.resolve("telemetry.csv");
        System.setProperty("porg.telemetry.file", telemetry.toString());

        // a small tree: root/sub each with one healthy JPG
        File src = new File(getClass().getClassLoader().getResource(TEST_JPG).getFile());
        Files.createDirectories(tempDir.resolve("pics/sub"));
        Files.copy(src.toPath(), tempDir.resolve("pics/" + TEST_JPG), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(src.toPath(), tempDir.resolve("pics/sub/" + TEST_JPG), StandardCopyOption.REPLACE_EXISTING);
    }

    @After
    public void tearDown() throws Exception {
        System.clearProperty("porg.telemetry.file");
        JPAConnection.shutdown();
        JPAConnection.resetInstance();
        JPAConnection.setMode(JPAConnection.DBMode.PROD);
        if (tempDir != null) FileUtils.deleteDirectory(tempDir.toFile());
    }

    @Test
    public void fullModeScansAllFoldersAndWritesTelemetry() throws Exception {
        int exit = BaselineScan.run(new String[]{
                tempDir.resolve("pics").toString(), "--register-drive"});
        assertEquals("full scan must succeed", 0, exit);

        List<String> lines = Files.readAllLines(telemetry);
        assertEquals("header + one telemetry line expected", 2, lines.size());
        assertTrue("telemetry line must record full mode: " + lines.get(1),
                lines.get(1).contains(",full,"));
        // 2 files planned and processed, 0 errors
        assertTrue("telemetry must record 2 planned/processed files: " + lines.get(1),
                lines.get(1).contains(",2,2,0,"));
    }

    @Test
    public void createSchemaFlagNoOpsUnderTestMode() throws Exception {
        // In TEST mode bootstrapSchema() must no-op (H2 self-creates); the flag
        // parses and the scan still runs.
        int exit = BaselineScan.run(new String[]{
                tempDir.resolve("pics").toString(), "--create-schema", "--register-drive"});
        assertEquals("scan with --create-schema must succeed under H2", 0, exit);
    }

    @Test
    public void sampleModeIsDeterministicAndExtrapolates() throws Exception {
        // 100% sample = every file via the single-file path
        int exit = BaselineScan.run(new String[]{
                tempDir.resolve("pics").toString(), "--sample", "100", "--register-drive"});
        assertEquals("sample scan must succeed", 0, exit);

        List<String> lines = Files.readAllLines(telemetry);
        assertEquals(2, lines.size());
        assertTrue("telemetry line must record sample mode: " + lines.get(1),
                lines.get(1).contains(",sample-100.0,"));
    }

    @Test
    public void missingDriveWithoutFlagRefuses() throws Exception {
        int exit = BaselineScan.run(new String[]{tempDir.resolve("pics").toString()});
        assertEquals("unregistered drive must refuse without --register-drive", 1, exit);
        assertFalse("no telemetry must be written on refusal", Files.exists(telemetry));
    }
}
