package org.nyusziful.pictureorganizer.Service.Hash;

import org.junit.Test;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Confirms the synthetic-fixture contract ({@link HEICHashTest}) holds for a
 * real iPhone HEIC with its grid-tiled primary image, thumbnail and Exif — the
 * structures a hand-built fixture can't fully mimic.
 *
 * <p>Three committed fixtures, all derived from one iPhone capture:
 * <ul>
 *   <li>{@code IMG_0186.HEIC} — the untouched original.</li>
 *   <li>{@code IMG_0186_meta.HEIC} — EXIF (Artist, UserComment) and XMP (Rating)
 *       edited with {@code exiftool}; pixels untouched.</li>
 *   <li>{@code IMG_0186_resized.HEIC} — rotated 90° and halved (re-encoded with
 *       libheif via pillow-heif); pixels changed.</li>
 * </ul>
 *
 * <p>The fixtures are generated once and checked in, so this test needs no
 * external tools at run time. To regenerate:
 * <pre>
 *   exiftool -overwrite_original -XMP:Rating=4 -EXIF:Artist="Claude Test" \
 *            -EXIF:UserComment="metadata-modified fixture" IMG_0186_meta.HEIC
 *   python -c "import pillow_heif; pillow_heif.register_heif_opener(); from PIL import Image; \
 *              im=Image.open('IMG_0186.HEIC'); \
 *              im.rotate(90, expand=True).resize((im.size[0]//2, im.size[1]//2)).save('IMG_0186_resized.HEIC', quality=80)"
 * </pre>
 */
public class HEICHashRealFileTest {

    private ImageDTO digest(String resource) throws Exception {
        File file = new File(getClass().getClassLoader().getResource(resource).getFile());
        ImageDTO dto = new ImageDTO();
        dto.mediaHash = MediaFileHash.EMPTYHASH;
        HEICHash.readDigest(Files.readAllBytes(file.toPath()), dto);
        return dto;
    }

    /** A pure EXIF/XMP edit must move {@code exifHash} but never {@code mediaHash}. */
    @Test
    public void metadataEditLeavesMediaHashStable() throws Exception {
        ImageDTO original = digest("IMG_0186.HEIC");
        ImageDTO metaEdited = digest("IMG_0186_meta.HEIC");

        assertTrue("real HEIC must yield a media hash", HashSlots.isContentHash(original.mediaHash));
        assertTrue("real HEIC must yield a metadata hash", HashSlots.isContentHash(original.exifHash));

        assertEquals("EXIF/XMP edit must NOT move the identity hash",
                original.mediaHash, metaEdited.mediaHash);
        assertNotEquals("EXIF/XMP edit MUST move the metadata hash",
                original.exifHash, metaEdited.exifHash);
    }

    /** Re-encoding the pixels (rotate + resize) must move {@code mediaHash}. */
    @Test
    public void imageEditMovesMediaHash() throws Exception {
        ImageDTO original = digest("IMG_0186.HEIC");
        ImageDTO resized = digest("IMG_0186_resized.HEIC");

        assertTrue("resized HEIC must still parse to a media hash",
                HashSlots.isContentHash(resized.mediaHash));
        assertNotEquals("a resize/rotate MUST move the identity hash",
                original.mediaHash, resized.mediaHash);
    }
}
