package org.nyusziful.pictureorganizer.DAL.Entity;

/**
 * How much we trust a {@link MediaFileVersion}'s {@link Classification} (Step 2).
 * Stored as string via {@code @Enumerated(STRING)} in {@code classification_confidence}.
 * NULL (no value) = not yet assessed — distinct from a decided {@link #LOW}.
 *
 * <p>Trust over coverage: only {@link #HIGH} ORIGINALs are treated as trustworthy
 * backup anchors; everything thinner is left for Step-3 human review.
 */
public enum ClassificationConfidence {
    /** Every available signal corroborates the classification (e.g. camera + non-editor
     *  + EXIF dates present-and-equal + no edit markers ⇒ a provable device ORIGINAL). */
    HIGH,
    /** Classification is plausible but not fully provable — a corroborating signal is
     *  missing (e.g. camera + non-editor but an EXIF date is absent). */
    MEDIUM,
    /** Weak / conflicting support; kept only with explicit reservation. */
    LOW
}
