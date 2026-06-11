package org.nyusziful.pictureorganizer.Service.Hash;

import org.junit.Test;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileVersion;

import static org.junit.Assert.*;

/**
 * Pins the {@link HashSlots} contract (D-01 distributed three-hash identity)
 * and the {@link MediaFileVersion#equals} hardening that depends on it.
 */
public class HashSlotsTest {

    private static final String REAL_HASH = "0123456789abcdef0123456789abcdef";

    @Test
    public void sentinelsAreNotContentHashes() {
        assertFalse("EMPTYHASH is a sentinel, not a digest",
                HashSlots.isContentHash(MediaFileHash.EMPTYHASH));
        assertFalse("UNKNOWN is a sentinel, not a digest",
                HashSlots.isContentHash(MediaFileHash.UNKNOWN));
        assertFalse("null is not a digest", HashSlots.isContentHash(null));
        assertTrue("a real MD5 hex digest is a content hash",
                HashSlots.isContentHash(REAL_HASH));
    }

    @Test
    public void brokenFilesAreNeverContentEqual() {
        // Two distinct broken files share the EMPTYHASH sentinel and may share a
        // size — they must NOT collapse into one version.
        MediaFileVersion broken1 = new MediaFileVersion(
                MediaFileHash.EMPTYHASH, null, 1234L, null, null, Boolean.TRUE);
        MediaFileVersion broken2 = new MediaFileVersion(
                MediaFileHash.EMPTYHASH, null, 1234L, null, null, Boolean.TRUE);
        assertNotEquals("broken files must not be content-equal", broken1, broken2);
    }

    @Test
    public void realHashesAreContentEqualByValueIncludingLargeSizes() {
        // size is a boxed Long — equality must be by value, not reference
        // (sizes beyond the Long cache, i.e. any real file, used to compare by
        // identity and silently fail).
        long size = 3_500_000L;
        MediaFileVersion a = new MediaFileVersion(REAL_HASH, null, size, null, null, Boolean.FALSE);
        MediaFileVersion b = new MediaFileVersion(REAL_HASH, null, size, null, null, Boolean.FALSE);
        assertEquals("same digest + same size must be content-equal", a, b);

        MediaFileVersion c = new MediaFileVersion(REAL_HASH, null, size + 1, null, null, Boolean.FALSE);
        assertNotEquals("same digest + different size must not be equal", a, c);
    }
}
