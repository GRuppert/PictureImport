package org.nyusziful.pictureorganizer.DAL.Entity;

/**
 * The four-bin baseline classification of a {@link MediaFileVersion} (Step 2).
 * Stored as string via {@code @Enumerated(STRING)} in {@code classification},
 * default {@link #UNKNOWN}.
 */
public enum Classification {
    /** Byte-identical to camera/platform output (firmware-signed). */
    ORIGINAL,
    /** Same image content, different bytes — an edit/re-save of an Original. */
    DESCENDENT,
    /** Persisted fault finding — see {@code invalid} / {@code invalid_reason}. */
    INVALID,
    /** Not yet decided — a persistent state (CLS-04), never collapsed under pressure. */
    UNKNOWN
}
