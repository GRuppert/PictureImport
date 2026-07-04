package org.nyusziful.pictureorganizer.Service.Hash;

import org.junit.Test;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;

import static org.junit.Assert.assertEquals;

/**
 * HEIC shares MP4's ISO-BMFF box layout, so it inherits the same hang risk: a
 * 0-byte, sub-header-length or garbage file must not send {@link
 * HEICHash#readDigest} past EOF into an endless box walk. These cases must
 * return promptly and leave both hashes at the EMPTYHASH sentinel
 * (-> flagged DAMAGED downstream). Mirror of {@link MP4HashTruncationTest}.
 */
public class HEICHashTruncationTest {

    private ImageDTO digest(byte[] bytes) throws Exception {
        ImageDTO dto = new ImageDTO();
        dto.mediaHash = MediaFileHash.EMPTYHASH;   // mirrors what getDigest sets before calling
        HEICHash.readDigest(bytes, dto);
        return dto;
    }

    @Test(timeout = 5000)
    public void emptyFileDoesNotHang() throws Exception {
        ImageDTO dto = digest(new byte[0]);
        assertEquals(MediaFileHash.EMPTYHASH, dto.mediaHash);
        assertEquals(MediaFileHash.EMPTYHASH, dto.exifHash);
    }

    @Test(timeout = 5000)
    public void subHeaderLengthDoesNotHang() throws Exception {
        assertEquals(MediaFileHash.EMPTYHASH, digest(new byte[]{0, 0, 0}).mediaHash);
    }

    @Test(timeout = 5000)
    public void garbageBytesDoNotHang() throws Exception {
        assertEquals(MediaFileHash.EMPTYHASH,
                digest(new byte[]{-1, -1, -1, -1, -1, -1, -1, -1, 0, 1}).mediaHash);
    }
}
