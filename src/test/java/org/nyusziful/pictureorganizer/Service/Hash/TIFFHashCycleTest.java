package org.nyusziful.pictureorganizer.Service.Hash;

import org.junit.Test;

import java.io.ByteArrayOutputStream;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * A malformed TIFF whose IFD graph is self-referential once sent
 * {@link TIFFHash#readIFDirectory}/{@code readSubDirectories} into unbounded
 * recursion until the stack overflew, taking the whole scan down (observed on
 * Sony ARWs with a corrupted MakerNote — the raw image was intact and the media
 * hash was still correct, but the IFD walk looped). The visited-offset guard must
 * abort such a parse cleanly ("Unsuccessful") instead of recursing forever.
 *
 * <p>These are tiny hand-built TIFFs that reproduce the two recursion paths from
 * the original stack trace (a SubIFD pointer and the nextIFD chain) directly,
 * rather than committing a 24&nbsp;MB photo. A {@code StackOverflowError} here
 * fails the test; the {@code timeout} is a backstop. The real files are covered
 * by the completed 500k-file scan (0 errors) and the manual hash verification.
 */
public class TIFFHashCycleTest {

    /** Little-endian TIFF header pointing at an IFD at the given offset. */
    private static void header(ByteArrayOutputStream b, int ifd0Offset) {
        b.write('I'); b.write('I');          // little-endian
        le16(b, 42);                          // TIFF magic
        le32(b, ifd0Offset);                  // offset of IFD0
    }

    private static void le16(ByteArrayOutputStream b, int v) {
        b.write(v & 0xFF); b.write((v >> 8) & 0xFF);
    }

    private static void le32(ByteArrayOutputStream b, int v) {
        b.write(v & 0xFF); b.write((v >> 8) & 0xFF); b.write((v >> 16) & 0xFF); b.write((v >> 24) & 0xFF);
    }

    private static void tag(ByteArrayOutputStream b, int id, int type, int count, int valueOrOffset) {
        le16(b, id); le16(b, type); le32(b, count); le32(b, valueOrOffset);
    }

    /** IFD0 whose SubIFDs tag (330) points back at IFD0 itself → SubIFD cycle. */
    @Test(timeout = 5000)
    public void selfReferentialSubIfdDoesNotStackOverflow() {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        header(b, 8);                          // IFD0 starts at offset 8
        le16(b, 1);                            // one tag
        tag(b, 330, 4, 1, 8);                  // SubIFDs (LONG) → offset 8 (self)
        le32(b, 0);                            // nextIFD = 0
        assertCleanAbort(b.toByteArray());
    }

    /** IFD0 whose nextIFD link points back at itself → IFD-chain cycle. */
    @Test(timeout = 5000)
    public void selfReferentialNextIfdDoesNotStackOverflow() {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        header(b, 8);                          // IFD0 starts at offset 8
        le16(b, 0);                            // zero tags
        le32(b, 8);                            // nextIFD → offset 8 (self)
        assertCleanAbort(b.toByteArray());
    }

    /** Parses without StackOverflowError and reports an unsuccessful (aborted) walk. */
    private static void assertCleanAbort(byte[] tiff) {
        TIFFMediaFileStruct s = TIFFHash.scan(tiff, 0L, TIFFMediaFileStruct.HASHING);
        assertNotNull("scan returned null", s);
        assertTrue("expected an aborted parse, got: " + s.getTerminationMessage(),
                s.getTerminationMessage() != null && s.getTerminationMessage().contains("Unsuccessful"));
    }
}
