package org.nyusziful.pictureorganizer.Service;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Writer freeze for classification/baseline runs (D-15): while the lock is
 * held, every file-writer entry point of the AUD-05 freeze-set refuses to
 * mutate library files by throwing {@link IllegalStateException}. The scan
 * task acquires at start and releases at end, making a classification pass
 * non-mutating <em>by construction</em> rather than by convention.
 *
 * <p>Gated entry points (wired): {@code JpegXmpStore.update} (the choke-point
 * for ALL XMP mutations — covers writeImageHash and the JPG history path),
 * {@code JPGHash.addBackupExif}, {@code ExifReadWriteET.updateExif} (the
 * external ExifTool {@code -overwrite_original} shell), {@code
 * RenameService.write} (both variants) and {@code
 * MediaFileInstanceService.renameMediaFileInstance}. Sidecar-only creators
 * ({@code ExifReadWriteET.createXmp}) are deliberately NOT gated — they never
 * mutate a source file (01-07 decision).
 *
 * <p><b>Code-review rule:</b> any new file-writer must call
 * {@link #assertWritesAllowed} first. {@code FreezeSetCompletenessTest}
 * asserts the inventory stays complete.
 *
 * <p>Single-process, single-classification design (Phase-1 audits found no
 * concurrent classification), hence one static slot.
 */
public final class ClassificationLock {

    private static final AtomicReference<String> HOLDER = new AtomicReference<>();

    private ClassificationLock() {
    }

    /** @throws IllegalStateException when another holder already owns the lock */
    public static void acquire(String holder) {
        Objects.requireNonNull(holder, "holder");
        if (!HOLDER.compareAndSet(null, holder)) {
            throw new IllegalStateException("ClassificationLock already held by " + HOLDER.get());
        }
    }

    public static void release() {
        HOLDER.set(null);
    }

    public static boolean isHeld() {
        return HOLDER.get() != null;
    }

    /**
     * Gate for writer-freeze-set members — call first thing in every file-writer
     * entry point.
     *
     * @throws IllegalStateException while the lock is held
     */
    public static void assertWritesAllowed(String operation, Object target) {
        String holder = HOLDER.get();
        if (holder != null) {
            throw new IllegalStateException("Writer freeze (D-15): '" + operation + "' on " + target
                    + " refused — classification lock held by " + holder);
        }
    }
}
