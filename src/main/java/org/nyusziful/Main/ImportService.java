package org.nyusziful.Main;

import com.adobe.internal.xmp.XMPException;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.ExifUtils.MetadataChange;
import org.nyusziful.pictureorganizer.Service.ExifUtils.XmpHistoryWriter;
import org.nyusziful.pictureorganizer.Service.Hash.JPGHash;
import org.nyusziful.pictureorganizer.Service.Hash.JpegXmpStore;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;
import org.nyusziful.pictureorganizer.Service.Hash.XmpStore;
import org.nyusziful.pictureorganizer.Service.MediaFileInstanceService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.List;

/**
 * Idempotent import orchestrator. {@link #importFile} inspects the current
 * on-disk + DB state and performs only the missing steps:
 * <ol>
 *   <li>Persist the {@code Image}/{@code MediaFile}/{@code MediaFileVersion}/
 *       {@code MediaFileInstance} graph via
 *       {@link MediaFileInstanceService#readMediaFileInstance(File)} (itself
 *       idempotent by {@code (drive, path)} lookup).</li>
 *   <li>Create an EXIF backup (BACKUPID APP1 segment + {@code .bak} sidecar).</li>
 *   <li>Embed the image hash into the JPEG XMP APP1 segment.</li>
 *   <li>Append an IMPORT history event to xmpMM:History, recording the
 *       pre-import filesystem create/modify dates.</li>
 * </ol>
 * Every XMP write goes through {@link XmpStore#update}, which recomputes
 * {@code porg:XmpIntegrity} as a post-condition.
 *
 * <p>A fully-imported file is a no-op returning {@code true}; a half-imported
 * file resumes exactly the missing steps. Every step is mandatory — a failure
 * in any of them fails the import (re-running resumes where it stopped).
 *
 * <p>When any step rewrote the file, the original filesystem create/modify
 * dates are restored afterwards (best-effort: a restore failure is logged but
 * does not fail an otherwise complete import). The pre-import dates are also
 * persisted in the IMPORT history event, surviving even a DB loss.
 */
public class ImportService {

    private static final Logger LOG = LoggerFactory.getLogger(ImportService.class);

    private static final String SOFTWARE_VERSION = "2.0";

    /** All XMP reads/writes go through the store; JPG-only until a sidecar store exists. */
    private final XmpStore xmpStore = JpegXmpStore.getInstance();

    /** Thrown when {@link #importFile} is handed a type the pipeline does not support yet. */
    public static class UnsupportedImportTypeException extends RuntimeException {
        public UnsupportedImportTypeException(String message) {
            super(message);
        }
    }

    /**
     * Thrown when the {@code porg:ImageHash} already embedded in the file contradicts
     * the freshly computed one. The user must decide (duplicate / new version /
     * corruption) — the orchestrator never silently creates a second entity graph.
     */
    public static class DivergentImportException extends RuntimeException {
        public DivergentImportException(String message) {
            super(message);
        }
    }

    /**
     * Imports {@code file}, resuming any missing steps (see class javadoc).
     *
     * @return {@code true} when the file is fully imported afterwards
     * @throws UnsupportedImportTypeException for non-JPG files
     * @throws DivergentImportException       when the embedded hash contradicts the computed one
     */
    public boolean importFile(File file) {
        ImageDTO dto = MediaFileHash.getHash(file);
        String type = (dto == null) ? null : dto.type;
        if (!MediaFileHash.Type.JPG.getDBName().equals(type)) {
            throw new UnsupportedImportTypeException(
                    "importFile supports JPG only; " + file + " has type " + type);
        }

        String imageHash = (dto.mediaHash != null) ? dto.mediaHash : MediaFileHash.EMPTYHASH;
        if (MediaFileHash.EMPTYHASH.equals(imageHash)) {
            LOG.warn("importFile: could not compute image hash for {}", file);
            return false;
        }

        String embeddedHash = xmpStore.readImageHash(file);
        if (embeddedHash != null && !embeddedHash.equals(imageHash)) {
            throw new DivergentImportException("embedded porg:ImageHash " + embeddedHash
                    + " contradicts computed image hash " + imageHash + " for " + file);
        }

        // Capture the pre-import filesystem dates before any mutation: they are
        // recorded in the IMPORT history event and restored onto the file afterwards.
        FileTime originalCreated;
        FileTime originalModified;
        try {
            BasicFileAttributes attrs = Files.readAttributes(file.toPath(), BasicFileAttributes.class);
            originalCreated = attrs.creationTime();
            originalModified = attrs.lastModifiedTime();
        } catch (IOException e) {
            LOG.error("importFile: cannot read file attributes of {}: {}", file, e.getMessage());
            return false;
        }

        // 1. Persistence — idempotent by (drive, path) lookup; sees the pristine file.
        MediaFileInstance instance = MediaFileInstanceService.getInstance().readMediaFileInstance(file);
        if (instance == null) {
            LOG.error("importFile: persisting the entity graph failed for {}", file);
            return false;
        }

        boolean mutated = false;

        // 2. EXIF backup (BACKUPID segment + .bak sidecar of the pristine file).
        if (!JPGHash.checkBackupExif(file)) {
            if (!JPGHash.addBackupExif(file, true)) {
                LOG.error("importFile: EXIF backup failed for {}", file);
                return false;
            }
            mutated = true;
        }

        // 3. Embed porg:ImageHash (integrity recomputed by the store).
        if (embeddedHash == null) {
            if (!xmpStore.writeImageHash(file, imageHash)) {
                LOG.error("importFile: embedding porg:ImageHash failed for {}", file);
                return false;
            }
            mutated = true;
        }

        // 4. IMPORT history event — the provenance trail, carrying the pre-import
        //    filesystem dates.
        try {
            if (XmpHistoryWriter.countHistoryEvents(file) == 0) {
                List<MetadataChange> changes = List.of(
                        new MetadataChange("_contentHash", null, imageHash),
                        new MetadataChange("_fsCreated", null, originalCreated.toInstant().toString()),
                        new MetadataChange("_fsModified", null, originalModified.toInstant().toString()));
                ExifService.addXmpHistoryEvent(file, SOFTWARE_VERSION, changes, null);
                mutated = true;
            }
        } catch (IOException | XMPException e) {
            LOG.error("importFile: XMP history write failed for {}: {}", file, e.getMessage());
            return false;
        }

        if (mutated) {
            restoreFileTimes(file, originalCreated, originalModified);
        }
        return true;
    }

    private static void restoreFileTimes(File file, FileTime created, FileTime modified) {
        try {
            Path path = file.toPath();
            Files.setAttribute(path, "basic:creationTime", created);
            Files.setLastModifiedTime(path, modified);
        } catch (IOException e) {
            LOG.warn("importFile: could not restore original file times for {}: {}",
                    file, e.getMessage());
        }
    }
}
