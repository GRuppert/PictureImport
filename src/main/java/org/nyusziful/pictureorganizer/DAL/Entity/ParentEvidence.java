package org.nyusziful.pictureorganizer.DAL.Entity;

/**
 * What kind of evidence backs a {@link MediaFileVersion}'s parent link
 * (lineage rec 1). Stored as string via {@code @Enumerated(STRING)} in
 * {@code parent_evidence}.
 */
public enum ParentEvidence {
    /** A human compared the images visually. */
    VISUAL,
    /** Hash relationship (e.g. same mediaHash, differing fullHash). */
    HASH,
    /** Perceptual-hash similarity. */
    PHASH,
    /** Asserted manually without recorded comparison. */
    MANUAL,
    OTHER
}
