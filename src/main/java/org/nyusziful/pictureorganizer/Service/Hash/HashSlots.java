package org.nyusziful.pictureorganizer.Service.Hash;

/**
 * Canonical contract for the distributed three-hash identity (D-01/D-02).
 * Every hash-write site must respect this slot mapping — reference this
 * interface from any code that persists or compares hashes:
 *
 * <ul>
 *   <li>{@code fullHash}  → {@code MediaFileVersion.filehash} — whole-file MD5;
 *       the integrity check for one byte-state. Changes on ANY byte change
 *       (metadata edits included).</li>
 *   <li>{@code mediaHash} → {@code Image.odid} — media-data-only MD5 (scan
 *       payload for JPG, pixel matrix for TIFF, mdat for MP4); the identity
 *       key of the picture. Stable across metadata edits; reached via
 *       {@code MediaFileVersion → Media → Image}.</li>
 *   <li>{@code exifHash}  → {@code Media.exif_hash} — MD5 of one embedded
 *       image's IFD subtree (IFD0+ExifIFD for MAIN, IFD1 for THMB). Lives on
 *       {@code Media} (not {@code MediaFileVersion}) because a file version can
 *       contain multiple images, each with its own metadata
 *       (PARSED-COLUMNS-PROPOSAL.md, 2026-06-11).</li>
 * </ul>
 *
 * Producer: {@link MediaFileHash#getHash} fills {@code ImageDTO.fullHash} /
 * {@code mediaHash}. Consumer write-sites:
 * {@code MediaFileVersionService#createMediaFileVersion} (filehash),
 * {@code MediaFileInstanceService#readMediaFileInstance} (Image by mediaHash).
 *
 * <p>Sentinel values are NOT content hashes: {@link MediaFileHash#EMPTYHASH}
 * marks a file whose media data could not be parsed (broken metadata) and
 * {@link MediaFileHash#UNKNOWN} an undetermined state. Two broken files MUST
 * NOT compare equal just because they share a sentinel — use
 * {@link #isContentHash} before any equality/dedup decision.
 */
public interface HashSlots {

    /**
     * @return {@code true} when {@code hash} is a real computed digest —
     *         non-null and not one of the {@link MediaFileHash} sentinels.
     */
    static boolean isContentHash(String hash) {
        return hash != null
                && !MediaFileHash.EMPTYHASH.equals(hash)
                && !MediaFileHash.UNKNOWN.equals(hash);
    }
}
