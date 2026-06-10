package org.nyusziful.pictureorganizer.Service.Hash;

import java.io.File;

/**
 * Single choke-point for reading and mutating a media file's XMP packet
 * ({@code porg:} namespace properties live here).
 *
 * <p>{@link #update} is the one mutation path: load &rarr; parse &rarr; apply the
 * {@link XmpMutation} &rarr; recompute {@code porg:XmpIntegrity} &rarr; serialise
 * &rarr; rewrite atomically. The integrity recompute is a structural
 * post-condition — callers cannot leave a stale integrity hash behind.
 *
 * <p>Implementations: {@link JpegXmpStore} (APP1 segment inside the JPEG).
 * A sidecar-based store for RAW files is planned but not built yet.
 */
public interface XmpStore {

    /**
     * Applies {@code mutation} to the file's XMP packet, recomputes
     * {@code porg:XmpIntegrity}, and atomically rewrites the packet.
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
     * @return {@code true} if the stored {@code porg:XmpIntegrity} matches the value
     *         recomputed from the current packet; {@code false} when absent/unparseable
     */
    boolean verifyXmpIntegrity(File file);
}
