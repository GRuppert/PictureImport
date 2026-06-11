package org.nyusziful.pictureorganizer.DAL.Entity;

/**
 * Why a {@link MediaFileVersion} carries {@code invalid = true} (D-18): the
 * detection source feeding the single Invalid-or-ignore classification bin.
 * Stored as string via {@code @Enumerated(STRING)} in {@code invalid_reason}.
 */
public enum InvalidReason {
    /** EXIF/metadata removed by some tool — content parses, provenance is gone. */
    STRIPPED,
    /** Metadata structurally broken (e.g. corrupt segment length, unparseable IFD). */
    DAMAGED,
    /** File ends prematurely — media data incomplete. */
    TRUNCATED,
    /** Flagged by the user (e.g. a failed edit to quarantine). */
    MANUAL,
    OTHER
}
