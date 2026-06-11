package org.nyusziful.pictureorganizer.Service.Hash;

import com.adobe.internal.xmp.XMPException;
import com.adobe.internal.xmp.XMPMeta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;

/**
 * {@link XmpStore} implementation for JPEGs: the XMP packet lives in a standalone
 * APP1 segment (binary framing handled by {@link XmpAppSegment}).
 *
 * <p>Logic moved out of {@code JPGHash} in refactor Phase 2; {@code JPGHash}'s
 * static XMP methods delegate here for backward compatibility. Since Phase 3,
 * {@link #update} recomputes {@code porg:XmpIntegrity} as a post-condition of
 * every mutation. Error convention: swallow, log, return {@code false}/{@code null}.
 */
public final class JpegXmpStore implements XmpStore {

    private static final Logger LOG = LoggerFactory.getLogger(JpegXmpStore.class);

    // porg: namespace field names (stored inside the XMP APP1 segment).
    public static final String PORG_IMAGE_HASH = "ImageHash";
    public static final String PORG_XMP_INTEGRITY = "XmpIntegrity";

    /** Placeholder used by the zero-before-hash protocol: 11 base64-nopad chars decoding to 8 zero bytes. */
    static final String XMP_INTEGRITY_ZERO_PLACEHOLDER = "AAAAAAAAAAA";

    private static final JpegXmpStore INSTANCE = new JpegXmpStore();

    private JpegXmpStore() {
    }

    public static JpegXmpStore getInstance() {
        return INSTANCE;
    }

    @Override
    public boolean update(File file, XmpMutation mutation) {
        // Writer freeze (D-15): the one choke-point for all XMP mutations.
        org.nyusziful.pictureorganizer.Service.ClassificationLock.assertWritesAllowed("XmpStore.update", file);
        try {
            JPEGMediaFileStruct struct = JPGHash.scan(file);
            JPEGSegment xmpSeg = XmpAppSegment.findXmpApp1(struct);
            String packet = xmpSeg == null ? null : XmpAppSegment.readPacket(file, xmpSeg);
            XMPMeta meta = XmpAppSegment.parseOrCreate(packet);
            mutation.apply(meta);
            // Post-condition (refactor Phase 3): every update ends by recomputing
            // porg:XmpIntegrity, so no mutation can leave a stale integrity value.
            meta.setProperty(XmpAppSegment.PORG_NS, PORG_XMP_INTEGRITY, computeIntegrity(meta));
            String newPacket = XmpAppSegment.serialize(meta);
            byte[] newSeg = XmpAppSegment.buildApp1Segment(newPacket);
            return XmpAppSegment.rewriteWithXmpSegment(file, struct, xmpSeg, newSeg);
        } catch (Exception e) {
            LOG.error("XMP update failed for {}", file, e);
            return false;
        }
    }

    @Override
    public String readImageHash(File file) {
        try {
            String b64 = readPorgString(file, PORG_IMAGE_HASH);
            return b64 == null ? null : base64NoPadToHex(b64);
        } catch (Exception e) {
            LOG.warn("readImageHash failed for {}: {}", file, e.getMessage());
            return null;
        }
    }

    @Override
    public boolean hasImageHash(File file) {
        return readImageHash(file) != null;
    }

    @Override
    public boolean writeImageHash(File file, String hexHash) {
        return update(file, meta ->
                meta.setProperty(XmpAppSegment.PORG_NS, PORG_IMAGE_HASH, hexToBase64NoPad(hexHash)));
    }

    @Override
    public String readXmpIntegrity(File file) {
        try {
            String b64 = readPorgString(file, PORG_XMP_INTEGRITY);
            return b64 == null ? null : base64NoPadToHex(b64);
        } catch (Exception e) {
            LOG.warn("readXmpIntegrity failed for {}: {}", file, e.getMessage());
            return null;
        }
    }

    @Override
    public boolean verifyXmpIntegrity(File file) {
        try {
            JPEGMediaFileStruct struct = JPGHash.scan(file);
            JPEGSegment xmpSeg = XmpAppSegment.findXmpApp1(struct);
            if (xmpSeg == null) return false;
            String packet = XmpAppSegment.readPacket(file, xmpSeg);
            XMPMeta meta = XmpAppSegment.parseOrCreate(packet);
            String stored = meta.getPropertyString(XmpAppSegment.PORG_NS, PORG_XMP_INTEGRITY);
            if (stored == null) return false;
            return computeIntegrity(meta).equals(stored);
        } catch (Exception e) {
            LOG.warn("verifyXmpIntegrity failed for {}: {}", file, e.getMessage());
            return false;
        }
    }

    // ── Internals ──────────────────────────────────────────────────────────────

    /**
     * Zeroes {@code porg:XmpIntegrity} on {@code meta}, serialises, and returns the
     * first 8 bytes of the MD5 as base64-nopad. Leaves the placeholder installed —
     * callers overwrite it with the returned value (or compare against the stored one).
     */
    private static String computeIntegrity(XMPMeta meta) throws XMPException {
        meta.setProperty(XmpAppSegment.PORG_NS, PORG_XMP_INTEGRITY, XMP_INTEGRITY_ZERO_PLACEHOLDER);
        // Canonicalise through a parse cycle before hashing: XMPCore serialises
        // freshly-built struct fields in insertion order but parsed ones sorted,
        // so hashing the raw serialisation would not survive a read-back. A
        // parse->serialise round-trip is stable, giving write and verify the
        // same byte stream.
        String zeroed = XmpAppSegment.serialize(
                XmpAppSegment.parseOrCreate(XmpAppSegment.serialize(meta)));
        byte[] md5;
        try {
            md5 = MessageDigest.getInstance("MD5").digest(zeroed.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
        return Base64.getEncoder().withoutPadding().encodeToString(Arrays.copyOf(md5, 8));
    }

    private static String readPorgString(File file, String field) throws IOException, XMPException {
        JPEGMediaFileStruct struct = JPGHash.scan(file);
        JPEGSegment xmpSeg = XmpAppSegment.findXmpApp1(struct);
        if (xmpSeg == null) return null;
        String packet = XmpAppSegment.readPacket(file, xmpSeg);
        if (packet == null) return null;
        XMPMeta meta = XmpAppSegment.parseOrCreate(packet);
        return meta.getPropertyString(XmpAppSegment.PORG_NS, field);
    }

    private static String hexToBase64NoPad(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return Base64.getEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String base64NoPadToHex(String b64) {
        byte[] bytes = Base64.getDecoder().decode(b64);
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xFF));
        }
        return sb.toString();
    }
}
