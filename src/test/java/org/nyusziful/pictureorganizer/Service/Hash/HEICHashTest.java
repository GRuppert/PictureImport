package org.nyusziful.pictureorganizer.Service.Hash;

import org.junit.Test;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Proves the item-aware HEIC split: the Exif payload physically lives inside the
 * {@code mdat} box (located via {@code iloc}), yet editing it must move only
 * {@code exifHash}, never {@code mediaHash} — so {@code mediaHash} stays the
 * metadata-stable identity key (D-01/D-02), as it is for JPG and TIFF.
 *
 * <p>The fixtures are minimal synthetic HEIFs assembled here: an {@code mdat}
 * holding [image bytes | exif bytes], and a {@code meta} box whose {@code iinf}
 * declares an {@code hvc1} (image) and an {@code Exif} item and whose {@code iloc}
 * points each at its extent inside {@code mdat}.
 */
public class HEICHashTest {

    // ---- minimal ISO-BMFF builders ----------------------------------------

    private static byte[] be16(int v) {
        return new byte[]{(byte) (v >>> 8), (byte) v};
    }

    private static byte[] be32(long v) {
        return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v};
    }

    private static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.writeBytes(p);
        return out.toByteArray();
    }

    private static byte[] box(String type, byte[] content) {
        return cat(be32(8L + content.length), type.getBytes(StandardCharsets.ISO_8859_1), content);
    }

    private static byte[] infe(int itemID, String itemType) {
        return box("infe", cat(
                new byte[]{2, 0, 0, 0},            // version 2 + flags
                be16(itemID),
                be16(0),                            // protection_index
                itemType.getBytes(StandardCharsets.ISO_8859_1),
                new byte[]{0}));                    // item_name ""
    }

    /** One iloc item (version 1): construction_method 0, single extent. */
    private static byte[] ilocItem(int itemID, long offset, long length) {
        return cat(
                be16(itemID),
                be16(0),        // 12 bits reserved + construction_method 0
                be16(0),        // data_reference_index
                be16(1),        // extent_count
                be32(offset),
                be32(length));
    }

    /**
     * Assembles a HEIF of layout [ftyp | mdat | meta]. The image and exif bytes
     * sit back-to-back inside mdat; iloc references both by absolute file offset.
     */
    private static byte[] buildHeic(byte[] image, byte[] exif) {
        byte[] ftyp = box("ftyp", cat("heic".getBytes(StandardCharsets.ISO_8859_1), be32(0)));
        byte[] mdat = box("mdat", cat(image, exif));

        long imageOffset = ftyp.length + 8;            // +8 = mdat box header
        long exifOffset = imageOffset + image.length;

        byte[] iinf = box("iinf", cat(
                new byte[]{0, 0, 0, 0},                // version 0 + flags
                be16(2),                               // entry_count
                infe(1, "hvc1"),
                infe(2, "Exif")));

        byte[] iloc = box("iloc", cat(
                new byte[]{1, 0, 0, 0},                // version 1 + flags
                new byte[]{0x44},                      // offset_size=4, length_size=4
                new byte[]{0x00},                      // base_offset_size=0, index_size=0
                be16(2),                               // item_count
                ilocItem(1, imageOffset, image.length),
                ilocItem(2, exifOffset, exif.length)));

        byte[] meta = box("meta", cat(new byte[]{0, 0, 0, 0}, iinf, iloc));   // FullBox header + children
        return cat(ftyp, mdat, meta);
    }

    private static String md5Hash(byte[] data) throws Exception {
        return MediaFileHash.processHash(MessageDigest.getInstance("MD5").digest(data));
    }

    private static ImageDTO digest(byte[] file) throws Exception {
        ImageDTO dto = new ImageDTO();
        dto.mediaHash = MediaFileHash.EMPTYHASH;
        HEICHash.readDigest(file, dto);
        return dto;
    }

    // ---- tests ------------------------------------------------------------

    @Test
    public void mediaHashCoversOnlyTheImageItem() throws Exception {
        byte[] image = {1, 2, 3, 4, 5, 6, 7, 8};
        byte[] exif = {(byte) 0xEE, 3, 0, 0};            // a "rating" byte
        ImageDTO dto = digest(buildHeic(image, exif));

        assertTrue("mediaHash must be computed", HashSlots.isContentHash(dto.mediaHash));
        assertTrue("exifHash must be computed", HashSlots.isContentHash(dto.exifHash));
        assertNotEquals("media and metadata hashes must differ", dto.mediaHash, dto.exifHash);
        // mediaHash must be exactly the image bytes — proves Exif (in the same mdat) is excluded.
        assertEquals(md5Hash(image), dto.mediaHash);
        assertEquals(md5Hash(exif), dto.exifHash);
    }

    @Test
    public void editingExifRatingMovesOnlyExifHash() throws Exception {
        byte[] image = {1, 2, 3, 4, 5, 6, 7, 8};
        ImageDTO before = digest(buildHeic(image, new byte[]{(byte) 0xEE, 3, 0, 0}));
        ImageDTO after = digest(buildHeic(image, new byte[]{(byte) 0xEE, 5, 0, 0}));  // 3★ -> 5★

        assertEquals("rating edit must NOT move the identity hash", before.mediaHash, after.mediaHash);
        assertNotEquals("rating edit MUST move the metadata hash", before.exifHash, after.exifHash);
    }

    @Test
    public void editingImageMovesOnlyMediaHash() throws Exception {
        byte[] exif = {(byte) 0xEE, 3, 0, 0};
        ImageDTO before = digest(buildHeic(new byte[]{1, 2, 3, 4, 5, 6, 7, 8}, exif));
        ImageDTO after = digest(buildHeic(new byte[]{9, 9, 9, 9, 9, 9, 9, 9}, exif));

        assertNotEquals("pixel change MUST move the identity hash", before.mediaHash, after.mediaHash);
        assertEquals("pixel change must NOT move the metadata hash", before.exifHash, after.exifHash);
    }
}
