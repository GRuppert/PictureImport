/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.nyusziful.pictureorganizer.Service.Hash;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * Hashes HEIC/HEIF stills, which use MP4's ISO Base Media File Format container
 * (a flat list of size-prefixed boxes) but store their content as <em>items</em>
 * rather than tracks. Two digests are produced over the byte ranges that matter:
 *
 * <ul>
 *   <li><strong>media-containing section</strong> → {@code imageDTO.mediaHash}:
 *       the concatenated extents of every coded-image item ({@code hvc1},
 *       {@code av01}, …) — the actual pixels. Tiles of a {@code grid} and an
 *       embedded thumbnail are image data, so they are included; the small
 *       {@code grid}/{@code iovl} derivation records are not.</li>
 *   <li><strong>metadata</strong> → {@code imageDTO.exifHash}: the concatenated
 *       extents of the {@code Exif} item and any {@code mime} (XMP) item — the
 *       descriptive metadata payload (ratings, GPS, XMP packet, …).</li>
 * </ul>
 *
 * <p>This is an <em>item-aware</em> split, not a box-level one, and that
 * distinction matters: in HEIF the Exif TIFF block and the XMP packet are items
 * whose bytes physically live <strong>inside {@code mdat}</strong> (reached via
 * the {@code iloc} in {@code meta}). Hashing the whole {@code mdat} as "media"
 * would therefore fold the Exif rating and XMP into {@code mediaHash}, so a
 * pure metadata edit would move the identity key — violating the D-01/D-02
 * contract that {@code mediaHash} ({@code Image.odid}) is stable across metadata
 * edits, the way it is for JPG (scan-only) and TIFF (pixel-only). Resolving the
 * item extents instead keeps {@code mediaHash} pixel-only and stable, and lands
 * ratings / XMP in {@code exifHash} — matching the other formats' semantics.
 *
 * <p><strong>I/O cost:</strong> the caller must have loaded the full file into
 * {@code fileContent}. HEIC stills are typically a few MB, so the extra digest
 * pass is cheap; still, prefer the cached {@link MediaFileHash#getHash(File)}
 * over forcing recomputation.
 */
public class HEICHash implements Hasher {
    private static final Logger LOG = LoggerFactory.getLogger(HEICHash.class);

    /** Item types whose extents are coded picture data (-> {@code mediaHash}). */
    private static final Set<String> CODED_IMAGE_TYPES = Set.of(
            "hvc1", "hev1", "av01", "avc1", "vvc1", "vvi1", "j2k1", "jpeg", "mjpg");

    public static void readDigest(byte[] fileContent, ImageDTO imageDTO) throws IOException {
        final MessageDigest mediaDigest;
        final MessageDigest metaDigest;
        final byte[] emptyDigest;
        try {
            mediaDigest = MessageDigest.getInstance("MD5");
            metaDigest = MessageDigest.getInstance("MD5");
            // MD5 of zero bytes — lets us tell "item never seen" apart from a real
            // digest so an absent hash stays the EMPTYHASH sentinel.
            emptyDigest = MessageDigest.getInstance("MD5").digest();
        } catch (NoSuchAlgorithmException ex) {
            return;
        }

        try {
            Box meta = findBox(fileContent, 0, fileContent.length, "meta");
            if (meta == null) return;   // not parseable as HEIF -> leaves EMPTYHASH (DAMAGED)

            // meta is a FullBox: skip its 1-byte version + 3-byte flags, then walk children.
            List<Box> children = boxes(fileContent, meta.contentStart + 4, meta.contentEnd);
            TreeMap<Long, String> itemTypes = new TreeMap<>();   // itemID -> 4cc type
            TreeMap<Long, Loc> itemLocs = new TreeMap<>();        // itemID -> location
            int idatStart = -1, idatEnd = -1;
            for (Box child : children) {
                switch (child.type) {
                    case "iinf":
                        parseIinf(fileContent, child, itemTypes);
                        break;
                    case "iloc":
                        parseIloc(fileContent, child, itemLocs);
                        break;
                    case "idat":
                        idatStart = child.contentStart;
                        idatEnd = child.contentEnd;
                        break;
                    default:
                        break;
                }
            }

            // Walk items in ascending ID order (deterministic) and route each
            // item's extents to the media or the metadata digest by its type.
            for (java.util.Map.Entry<Long, Loc> entry : itemLocs.entrySet()) {
                String type = itemTypes.get(entry.getKey());
                if (type == null) continue;
                MessageDigest target;
                if (CODED_IMAGE_TYPES.contains(type)) {
                    target = mediaDigest;
                } else if ("Exif".equals(type) || "mime".equals(type)) {
                    target = metaDigest;
                } else {
                    continue;   // hdlr-only, grid/iovl derivation records, etc. — not hashed
                }
                hashItem(fileContent, entry.getValue(), idatStart, idatEnd, target);
            }

            byte[] media = mediaDigest.digest();
            if (!Arrays.equals(media, emptyDigest)) {
                imageDTO.mediaHash = MediaFileHash.processHash(media);
            }
            byte[] metaBytes = metaDigest.digest();
            if (!Arrays.equals(metaBytes, emptyDigest)) {
                imageDTO.exifHash = MediaFileHash.processHash(metaBytes);
            }
        } catch (TruncatedException e) {
            // An item extent pointed past the end of the buffer — the file ran off
            // the end (D-18). Leave both hashes at EMPTYHASH and flag it.
            imageDTO.invalidReason = org.nyusziful.pictureorganizer.DAL.Entity.InvalidReason.TRUNCATED;
        } catch (Exception e) {
            LOG.warn("HEIC digest failed: {}", e.getMessage());
        }
    }

    /** Hashes every extent of one item into {@code md}, resolving its location. */
    private static void hashItem(byte[] b, Loc loc, int idatStart, int idatEnd, MessageDigest md)
            throws TruncatedException {
        if (loc.dataReferenceIndex != 0) return;   // data lives in another file (dref) — unresolvable
        for (Extent extent : loc.extents) {
            long start;
            long limit;
            if (loc.constructionMethod == 0) {            // offset into the whole file
                start = loc.baseOffset + extent.offset;
                limit = b.length;
            } else if (loc.constructionMethod == 1) {     // offset into the idat box
                if (idatStart < 0) return;
                start = idatStart + loc.baseOffset + extent.offset;
                limit = idatEnd;
            } else {
                return;   // method 2 (item offset) — unsupported, rare
            }
            // length 0 means "to the end of the file/idat" per ISO 14496-12.
            long length = extent.length == 0 ? limit - start : extent.length;
            if (start < 0 || length < 0 || start + length > limit) {
                throw new TruncatedException();
            }
            md.update(b, (int) start, (int) length);
        }
    }

    // -------------------------------------------------------------------------
    // meta-box sub-parsers
    // -------------------------------------------------------------------------

    /** {@code iinf} (FullBox): item_count, then one {@code infe} per item. */
    private static void parseIinf(byte[] b, Box iinf, TreeMap<Long, String> out) {
        int version = b[iinf.contentStart] & 0xFF;
        int p = iinf.contentStart + 4;                 // skip version + flags
        p += (version == 0) ? 2 : 4;                   // skip entry_count
        for (Box infe : boxes(b, p, iinf.contentEnd)) {
            if (!"infe".equals(infe.type)) continue;
            int v = b[infe.contentStart] & 0xFF;
            int q = infe.contentStart + 4;             // skip version + flags
            long itemID;
            if (v == 2) { itemID = u16(b, q); q += 2; }
            else if (v == 3) { itemID = u32(b, q); q += 4; }
            else continue;                             // v0/v1 carry no item_type 4cc
            q += 2;                                    // protection_index
            String itemType = fourcc(b, q);
            out.put(itemID, itemType);
        }
    }

    /** {@code iloc} (FullBox): per-item base offset + extent list. */
    private static void parseIloc(byte[] b, Box iloc, TreeMap<Long, Loc> out) {
        int version = b[iloc.contentStart] & 0xFF;
        int p = iloc.contentStart + 4;                 // skip version + flags
        int sizes = u8(b, p++);
        int offsetSize = sizes >> 4, lengthSize = sizes & 0xF;
        int sizes2 = u8(b, p++);
        int baseOffsetSize = sizes2 >> 4, indexSize = sizes2 & 0xF;
        long itemCount;
        if (version < 2) { itemCount = u16(b, p); p += 2; }
        else { itemCount = u32(b, p); p += 4; }

        for (long i = 0; i < itemCount && p < iloc.contentEnd; i++) {
            long itemID;
            if (version < 2) { itemID = u16(b, p); p += 2; }
            else { itemID = u32(b, p); p += 4; }
            int constructionMethod = 0;
            if (version == 1 || version == 2) {
                constructionMethod = u16(b, p) & 0xF;  // 12 bits reserved + 4 bits method
                p += 2;
            }
            int dataReferenceIndex = u16(b, p); p += 2;
            long baseOffset = uint(b, p, baseOffsetSize); p += baseOffsetSize;
            int extentCount = u16(b, p); p += 2;
            List<Extent> extents = new ArrayList<>(extentCount);
            for (int j = 0; j < extentCount && p < iloc.contentEnd; j++) {
                if ((version == 1 || version == 2) && indexSize > 0) {
                    p += indexSize;                    // extent_index — unused
                }
                long off = uint(b, p, offsetSize); p += offsetSize;
                long len = uint(b, p, lengthSize); p += lengthSize;
                extents.add(new Extent(off, len));
            }
            out.put(itemID, new Loc(constructionMethod, dataReferenceIndex, baseOffset, extents));
        }
    }

    // -------------------------------------------------------------------------
    // generic ISO-BMFF box walking + big-endian readers over a byte[]
    // -------------------------------------------------------------------------

    /** A box's type and the [start, end) of its content (after the box header). */
    private static final class Box {
        final String type;
        final int contentStart;
        final int contentEnd;
        Box(String type, int contentStart, int contentEnd) {
            this.type = type;
            this.contentStart = contentStart;
            this.contentEnd = contentEnd;
        }
    }

    private static final class Extent {
        final long offset, length;
        Extent(long offset, long length) { this.offset = offset; this.length = length; }
    }

    private static final class Loc {
        final int constructionMethod, dataReferenceIndex;
        final long baseOffset;
        final List<Extent> extents;
        Loc(int constructionMethod, int dataReferenceIndex, long baseOffset, List<Extent> extents) {
            this.constructionMethod = constructionMethod;
            this.dataReferenceIndex = dataReferenceIndex;
            this.baseOffset = baseOffset;
            this.extents = extents;
        }
    }

    /** Signals an item extent that runs past the end of the buffer (truncated file). */
    private static final class TruncatedException extends Exception {}

    /**
     * Lists the boxes in {@code [start, end)}. Stops at the first box whose
     * declared size is malformed or overruns {@code end}, so a truncated or
     * garbage buffer terminates the walk promptly instead of looping.
     */
    private static List<Box> boxes(byte[] b, int start, int end) {
        List<Box> list = new ArrayList<>();
        int pos = start;
        while (pos + 8 <= end) {
            long size = u32(b, pos);
            String type = fourcc(b, pos + 4);
            int header = 8;
            long boxSize;
            if (size == 1) {                       // 64-bit largesize
                if (pos + 16 > end) break;
                boxSize = u64(b, pos + 8);
                header = 16;
            } else if (size == 0) {                // extends to end of this range
                boxSize = end - pos;
            } else {
                boxSize = size;
            }
            if (boxSize < header || boxSize > end - pos) break;
            list.add(new Box(type, pos + header, (int) (pos + boxSize)));
            pos += boxSize;
        }
        return list;
    }

    /** First box of {@code type} in {@code [start, end)}, or null. */
    private static Box findBox(byte[] b, int start, int end, String type) {
        for (Box box : boxes(b, start, end)) {
            if (box.type.equals(type)) return box;
        }
        return null;
    }

    private static int u8(byte[] b, int p) { return b[p] & 0xFF; }

    private static int u16(byte[] b, int p) {
        return ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
    }

    private static long u32(byte[] b, int p) {
        return ((long) (b[p] & 0xFF) << 24) | ((b[p + 1] & 0xFF) << 16)
                | ((b[p + 2] & 0xFF) << 8) | (b[p + 3] & 0xFF);
    }

    private static long u64(byte[] b, int p) {
        long v = 0;
        for (int i = 0; i < 8; i++) v = (v << 8) | (b[p + i] & 0xFF);
        return v;
    }

    /** Big-endian unsigned integer of {@code n} bytes ({@code n} may be 0). */
    private static long uint(byte[] b, int p, int n) {
        long v = 0;
        for (int i = 0; i < n; i++) v = (v << 8) | (b[p + i] & 0xFF);
        return v;
    }

    private static String fourcc(byte[] b, int p) {
        return new String(b, p, 4, StandardCharsets.ISO_8859_1);
    }
}
