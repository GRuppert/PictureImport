package org.nyusziful.pictureorganizer.Service.Hash;

import org.apache.commons.io.FileUtils;
import org.junit.Test;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;

/**
 * Side-quest benchmark comparing three schemes for obtaining (or verifying) a
 * file-integrity hash on a JPEG:
 * <ol>
 *   <li>Plain MD5 — streaming digest over the whole file.</li>
 *   <li>Trailer read — seek to {@code length - N}, read N bytes (simulates
 *       reading a fixed-size hash appended to the file).</li>
 *   <li>Structure parse + masked MD5 — scan JPEG segments, stream the file
 *       with one known byte range (the XMP APP1 segment, or the first APP1
 *       found) replaced by zeros during digest update.</li>
 * </ol>
 *
 * <p>Reports ms/op for each and their ratios. Not an assertion-style test —
 * prints numbers so a developer can eyeball the speed difference. No {@code
 * assert*} calls that could be flaky on CI.
 */
public class HashSpeedComparisonTest {

    private static final String TEST_JPG = "DSC08806.jpg";
    private static final int TRAILER_BYTES = 32;
    private static final int ITERATIONS = 100;
    private static final int WARMUP = 5;

    @Test
    public void compareMethods() throws Exception {
        File src = new File(getClass().getClassLoader().getResource(TEST_JPG).getFile());
        Path tempDir = Files.createTempDirectory("hashSpeedTest_");
        try {
            Path dest = tempDir.resolve(TEST_JPG);
            Files.copy(src.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
            File file = dest.toFile();
            long size = file.length();

            for (int i = 0; i < WARMUP; i++) {
                plainMd5(file);
                readTrailer(file, TRAILER_BYTES);
                structureParseMaskedMd5(file);
            }

            long plainNs   = time(ITERATIONS, () -> plainMd5(file));
            long trailerNs = time(ITERATIONS, () -> readTrailer(file, TRAILER_BYTES));
            long maskedNs  = time(ITERATIONS, () -> structureParseMaskedMd5(file));

            double plainMs   = plainNs   / 1_000_000.0 / ITERATIONS;
            double trailerMs = trailerNs / 1_000_000.0 / ITERATIONS;
            double maskedMs  = maskedNs  / 1_000_000.0 / ITERATIONS;

            System.out.println();
            System.out.println("── HashSpeedComparisonTest ─────────────────────────────────");
            System.out.printf ("File:        %s (%,d bytes)%n", TEST_JPG, size);
            System.out.printf ("Iterations:  %d (after %d warmup)%n", ITERATIONS, WARMUP);
            System.out.println();
            System.out.printf ("1) plain MD5 (streaming full file)   : %8.3f ms/op%n", plainMs);
            System.out.printf ("2) trailer read (last %d bytes)       : %8.3f ms/op%n", TRAILER_BYTES, trailerMs);
            System.out.printf ("3) structure parse + masked MD5       : %8.3f ms/op%n", maskedMs);
            System.out.println();
            System.out.printf ("trailer speedup vs plain MD5 : %.1fx%n", plainMs / trailerMs);
            System.out.printf ("trailer speedup vs masked MD5: %.1fx%n", maskedMs  / trailerMs);
            System.out.printf ("masked overhead vs plain MD5 : %+.1f%% (%.3f ms)%n",
                    (maskedMs - plainMs) / plainMs * 100.0, maskedMs - plainMs);
            System.out.println("────────────────────────────────────────────────────────────");
        } finally {
            FileUtils.deleteDirectory(tempDir.toFile());
        }
    }

    @FunctionalInterface
    private interface IORunnable { void run() throws Exception; }

    private static long time(int iterations, IORunnable r) throws Exception {
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) r.run();
        return System.nanoTime() - start;
    }

    private static byte[] plainMd5(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = in.read(buf)) != -1) {
                md.update(buf, 0, read);
            }
        }
        return md.digest();
    }

    private static byte[] readTrailer(File file, int n) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long len = raf.length();
            raf.seek(len - n);
            byte[] buf = new byte[n];
            raf.readFully(buf);
            return buf;
        }
    }

    private static byte[] structureParseMaskedMd5(File file) throws Exception {
        JPEGMediaFileStruct struct = JPGHash.scan(file);

        long maskStart = -1;
        long maskLen = 0;
        for (JPEGSegment seg : struct.getSegments()) {
            if (seg.getMarker() == 0xE1) {
                maskStart = seg.getStartAddress();
                maskLen = seg.getLength();
                if ("http:/".equals(seg.getId())) break;
            }
        }
        if (maskStart < 0) {
            // No APP1 at all — mask a token 32-byte window so the benchmark still
            // exercises the "zero-a-range-while-hashing" work.
            maskStart = Math.min(100L, file.length() - 32);
            maskLen = 32;
        }
        final long maskStartF = maskStart;
        final long maskEndF = maskStart + maskLen;

        MessageDigest md = MessageDigest.getInstance("MD5");
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buf = new byte[4096];
            long pos = 0;
            int read;
            while ((read = in.read(buf)) != -1) {
                if (pos < maskEndF && pos + read > maskStartF) {
                    int from = (int) Math.max(0, maskStartF - pos);
                    int to   = (int) Math.min(read, maskEndF - pos);
                    for (int i = from; i < to; i++) buf[i] = 0;
                }
                md.update(buf, 0, read);
                pos += read;
            }
        }
        return md.digest();
    }
}
