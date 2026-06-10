package org.nyusziful.pictureorganizer.Service.Hash;

import java.io.File;

/**
 * Single choke-point for reading and mutating a media file's XMP packet
 * ({@code porg:} namespace properties live here).
 *
 * <p>{@link #update} is the one mutation path: load &rarr; parse &rarr; apply the
 * {@link XmpMutation} &rarr; serialise &rarr; rewrite atomically. Once the
 * integrity post-condition lands (refactor Phase 3), every {@code update} ends by
 * recomputing {@code porg:XmpIntegrity}, so callers cannot leave a stale
 * integrity hash behind; {@link #writeXmpIntegrity} then disappears from this
 * interface.
 *
 * <p>Implementations: {@link JpegXmpStore} (APP1 segment inside the JPEG).
 * A sidecar-based store for RAW files is planned but not built yet.
 */
public interface XmpStore {

    /**
     * Applies {@code mutation} to the file's XMP packet and atomically rewrites it.
     * Creates the packet if the file has none.
     *
     * @return {@code true} on success; failures are logged and return {@code false}
     */
    boolean update(File file, XmpMutation mutation);

    /** @return the embedded {@code porg:ImageHash} as 32-char hex, or {@code null} */
    String readImageHash(File file);

    /** @return {@code true} if a {@code porg:ImageHash} property is present */
    boolean hasImageHash(File file);

    /**
     * Embeds {@code porg:ImageHash} (hex input, base64-nopad on disk).
     *
     * @return {@code true} on success
     */
    boolean writeImageHash(File file, String hexHash);

    /** @return the stored {@code porg:XmpIntegrity} as 16-char hex, or {@code null} */
    String readXmpIntegrity(File file);

    /**
     * Computes and writes {@code porg:XmpIntegrity} — first 8 bytes of MD5 over the
     * serialised packet with the integrity value zeroed.
     *
     * <p>Transitional (refactor Phase 2): callers must invoke this explicitly after
     * the last XMP write. Phase 3 folds it into {@link #update} as a post-condition.
     *
     * @return {@code true} on success
     */
    boolean writeXmpIntegrity(File file);

    /**
     * @return {@code true} if the stored {@code porg:XmpIntegrity} matches the value
     *         recomputed from the current packet; {@code false} when absent/unparseable
     */
    boolean verifyXmpIntegrity(File file);
}
