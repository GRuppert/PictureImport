package org.nyusziful.pictureorganizer.Service.Hash;

import com.adobe.internal.xmp.XMPException;
import com.adobe.internal.xmp.XMPMeta;
import com.adobe.internal.xmp.XMPMetaFactory;
import com.adobe.internal.xmp.XMPSchemaRegistry;
import com.adobe.internal.xmp.options.SerializeOptions;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure-Java helpers for reading, parsing, building and rewriting the
 * standalone XMP APP1 segment (marker 0xFFE1) inside a JPEG file.
 *
 * <p>All operations avoid ExifTool so that tests stay self-contained.
 * Binary framing of the segment is written directly; the XMP packet itself
 * is handled via Adobe XMPCore.
 */
public final class XmpAppSegment {

    private static final Logger LOG = LoggerFactory.getLogger(XmpAppSegment.class);

    /** 29-byte prefix identifying the standard XMP APP1 segment (incl. trailing NUL). */
    public static final String XMP_NS_PREFIX = "http://ns.adobe.com/xap/1.0/\0";
    public static final byte[] XMP_NS_PREFIX_BYTES = XMP_NS_PREFIX.getBytes(StandardCharsets.ISO_8859_1);

    /** PictureOrganizer-proprietary XMP namespace (must match XmpHistoryWriter.PORG_NS). */
    public static final String PORG_NS = "https://pictureorganizer.nyusziful.org/xmp/1.0/";
    public static final String PORG_PREFIX = "porg";

    /** Max packet size that fits in a single APP1 segment (65533 − 29 prefix). */
    public static final int MAX_PACKET_SIZE = 65533 - XMP_NS_PREFIX_BYTES.length;

    static {
        try {
            XMPSchemaRegistry registry = XMPMetaFactory.getSchemaRegistry();
            registry.registerNamespace(PORG_NS, PORG_PREFIX);
        } catch (XMPException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private XmpAppSegment() {}

    /**
     * Returns the XMP APP1 segment from a parsed JPEG (marker 0xE1 whose first
     * 6 header bytes are {@code "http:/"}), or {@code null} if not present.
     */
    public static JPEGSegment findXmpApp1(JPEGMediaFileStruct struct) {
        if (struct == null) return null;
        for (JPEGSegment seg : struct.getSegments()) {
            if (seg.getMarker() == 0xE1 && "http:/".equals(seg.getId())) {
                return seg;
            }
        }
        return null;
    }

    /**
     * Reads the XMP packet XML string from an existing XMP APP1 segment.
     * Segment layout on disk: FF E1 [2-byte length field, includes itself]
     * [29-byte prefix] [packet bytes].
     */
    public static String readPacket(File file, JPEGSegment xmpSeg) throws IOException {
        if (xmpSeg == null) return null;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long payloadStart = xmpSeg.getStartAddress() + 4; // skip FFE1 + length field
            int payloadLen = (int) (xmpSeg.getLength() - 4);
            if (payloadLen <= XMP_NS_PREFIX_BYTES.length) return null;

            raf.seek(payloadStart);
            byte[] prefix = new byte[XMP_NS_PREFIX_BYTES.length];
            raf.readFully(prefix);
            // Defensive check — segments with id "http:/" should all be XMP, but verify.
            for (int i = 0; i < XMP_NS_PREFIX_BYTES.length; i++) {
                if (prefix[i] != XMP_NS_PREFIX_BYTES[i]) {
                    return null;
                }
            }
            int packetSize = payloadLen - XMP_NS_PREFIX_BYTES.length;
            byte[] packet = new byte[packetSize];
            raf.readFully(packet);
            return new String(packet, StandardCharsets.UTF_8);
        }
    }

    /**
     * Parses a packet XML string into {@link XMPMeta}, or creates an empty
     * meta when {@code packetXml} is null/blank.
     */
    public static XMPMeta parseOrCreate(String packetXml) throws XMPException {
        if (packetXml == null || packetXml.isEmpty()) {
            return XMPMetaFactory.create();
        }
        return XMPMetaFactory.parseFromString(packetXml);
    }

    /** Serialise XMPMeta to a compact UTF-8 packet string without the xpacket wrapper. */
    public static String serialize(XMPMeta meta) throws XMPException {
        SerializeOptions opts = new SerializeOptions()
                .setOmitPacketWrapper(true)
                .setUseCompactFormat(true)
                .setEncodeUTF16BE(false)
                .setEncodeUTF16LE(false);
        byte[] bytes = XMPMetaFactory.serializeToBuffer(meta, opts);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /**
     * Builds a complete APP1 XMP segment byte array: {@code FF E1 [len_hi len_lo]
     * [29-byte prefix] [packet bytes]}. The length field includes itself.
     */
    public static byte[] buildApp1Segment(String packetXml) {
        byte[] packet = packetXml.getBytes(StandardCharsets.UTF_8);
        if (packet.length > MAX_PACKET_SIZE) {
            throw new IllegalArgumentException("XMP packet too large for a single APP1 segment: "
                    + packet.length + " > " + MAX_PACKET_SIZE);
        }
        int lengthField = 2 + XMP_NS_PREFIX_BYTES.length + packet.length;
        byte[] out = new byte[2 + lengthField];
        out[0] = (byte) 0xFF;
        out[1] = (byte) 0xE1;
        out[2] = (byte) ((lengthField >> 8) & 0xFF);
        out[3] = (byte) (lengthField & 0xFF);
        System.arraycopy(XMP_NS_PREFIX_BYTES, 0, out, 4, XMP_NS_PREFIX_BYTES.length);
        System.arraycopy(packet, 0, out, 4 + XMP_NS_PREFIX_BYTES.length, packet.length);
        return out;
    }

    /**
     * Rewrites {@code file}: if {@code existingXmpSeg} is non-null, its bytes are
     * replaced with {@code newSegBytes}; otherwise {@code newSegBytes} is inserted
     * immediately after the SOI segment. All other bytes are preserved verbatim.
     *
     * <p>Written to a {@code .tmp} sibling first and then atomically moved onto
     * the original via {@link Files#move} with {@link StandardCopyOption#REPLACE_EXISTING}.
     */
    public static boolean rewriteWithXmpSegment(File file,
                                                JPEGMediaFileStruct struct,
                                                JPEGSegment existingXmpSeg,
                                                byte[] newSegBytes) {
        File tmpFile = new File(file.getPath() + ".tmp");
        try (FileInputStream fis = new FileInputStream(file);
             BufferedInputStream bis = new BufferedInputStream(fis);
             FileOutputStream fos = new FileOutputStream(tmpFile);
             BufferedOutputStream bos = new BufferedOutputStream(fos)) {

            long currentPos = 0;
            boolean inserted = (existingXmpSeg != null); // if replacing, no insert-after-SOI

            for (JPEGSegment segment : struct.getSegments()) {
                long gap = segment.getStartAddress() - currentPos;
                if (gap > 0) {
                    copyBytes(bis, bos, gap);
                    currentPos += gap;
                }

                if (existingXmpSeg != null && segmentsEqual(segment, existingXmpSeg)) {
                    // Skip the old XMP APP1 bytes from the input, emit the new ones.
                    skipBytes(bis, segment.getLength());
                    currentPos += segment.getLength();
                    bos.write(newSegBytes);
                } else {
                    copyBytes(bis, bos, segment.getLength());
                    currentPos += segment.getLength();
                    if (!inserted && segment.getMarker() == 0xD8) {
                        // Just wrote SOI — insert new XMP APP1 immediately after it.
                        bos.write(newSegBytes);
                        inserted = true;
                    }
                }
            }

            // Copy trailing bytes beyond the last tracked segment (defensive).
            long remaining = file.length() - currentPos;
            if (remaining > 0) {
                copyBytes(bis, bos, remaining);
            }
        } catch (IOException e) {
            LOG.error("rewriteWithXmpSegment failed for {}: {}", file, e.getMessage());
            tmpFile.delete();
            return false;
        }

        try {
            Files.move(tmpFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            LOG.error("rewriteWithXmpSegment: move failed for {}: {}", file, e.getMessage());
            tmpFile.delete();
            return false;
        }
    }

    // ── Internals ──────────────────────────────────────────────────────────────

    private static boolean segmentsEqual(JPEGSegment a, JPEGSegment b) {
        return a.getStartAddress() == b.getStartAddress()
                && a.getLength() == b.getLength()
                && a.getMarker() == b.getMarker();
    }

    private static void copyBytes(BufferedInputStream in, BufferedOutputStream out, long length)
            throws IOException {
        byte[] buf = new byte[4096];
        long remaining = length;
        while (remaining > 0) {
            int toRead = (int) Math.min(buf.length, remaining);
            int read = in.read(buf, 0, toRead);
            if (read == -1) throw new IOException("Unexpected EOF copying segment bytes");
            out.write(buf, 0, read);
            remaining -= read;
        }
    }

    private static void skipBytes(BufferedInputStream in, long length) throws IOException {
        long remaining = length;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                // Fall back to reading when skip returns 0 (buffered stream at boundary).
                int r = in.read();
                if (r == -1) throw new IOException("Unexpected EOF skipping segment bytes");
                skipped = 1;
            }
            remaining -= skipped;
        }
    }
}
