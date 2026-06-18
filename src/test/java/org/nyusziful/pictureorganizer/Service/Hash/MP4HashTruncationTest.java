package org.nyusziful.pictureorganizer.Service.Hash;

import org.junit.Test;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;

import static org.junit.Assert.assertEquals;

/**
 * A 0-byte or sub-header-length MP4 once sent {@link MP4Hash#readDigest} into an
 * infinite loop (readEndianValue past EOF -> negative box size that never tripped
 * the EOF checks), hanging the whole scan. These cases must return promptly and
 * leave mediaHash as the EMPTYHASH sentinel (-> flagged DAMAGED downstream).
 */
public class MP4HashTruncationTest {

    private ImageDTO digest(byte[] bytes) throws Exception {
        ImageDTO dto = new ImageDTO();
        dto.mediaHash = MediaFileHash.EMPTYHASH;   // mirrors what getDigest sets before calling
        MP4Hash.readDigest(bytes, dto);
        return dto;
    }

    @Test(timeout = 5000)
    public void emptyFileDoesNotHang() throws Exception {
        assertEquals(MediaFileHash.EMPTYHASH, digest(new byte[0]).mediaHash);
    }

    @Test(timeout = 5000)
    public void subHeaderLengthDoesNotHang() throws Exception {
        assertEquals(MediaFileHash.EMPTYHASH, digest(new byte[]{0, 0, 0}).mediaHash);
    }

    @Test(timeout = 5000)
    public void garbageBytesDoNotHang() throws Exception {
        assertEquals(MediaFileHash.EMPTYHASH, digest(new byte[]{-1, -1, -1, -1, -1, -1, -1, -1, 0, 1}).mediaHash);
    }
}
