package org.nyusziful.Main;

import com.adobe.internal.xmp.XMPException;
import org.nyusziful.pictureorganizer.DAL.Entity.Image;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFile;
import org.nyusziful.pictureorganizer.DAL.Entity.MediaFileVersion;
import org.nyusziful.pictureorganizer.DAL.JPAConnection;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.Service.ExifUtils.ExifService;
import org.nyusziful.pictureorganizer.Service.ExifUtils.MetadataChange;
import org.nyusziful.pictureorganizer.Service.Hash.JPGHash;
import org.nyusziful.pictureorganizer.Service.Hash.JpegXmpStore;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;
import org.nyusziful.pictureorganizer.Service.Hash.XmpStore;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Orchestrates the manual import of a new picture file:
 * <ol>
 *   <li>Compute the media-data-only {@link ImageDTO#mediaHash image hash}.</li>
 *   <li>Persist {@link Image}/{@link MediaFile}/{@link MediaFileVersion} graph.</li>
 *   <li>Create an EXIF backup (BACKUPID APP1 segment + {@code .bak} sidecar).</li>
 *   <li>Embed the image hash and integrity check into the JPEG XMP APP1 segment.</li>
 *   <li>Append an IMPORT history event to xmpMM:History (best-effort — relies on ExifTool).</li>
 * </ol>
 */
public class ImportService {

    private static final Logger LOG = LoggerFactory.getLogger(ImportService.class);

    private static final String SOFTWARE_VERSION = "2.0";

    /** All XMP reads/writes go through the store; JPG-only until a sidecar store exists. */
    private final XmpStore xmpStore = JpegXmpStore.getInstance();

    /**
     * Persists the {@link Image} → {@link MediaFile} → {@link MediaFileVersion} graph
     * for a freshly-imported file. Does <em>not</em> create a {@link
     * org.nyusziful.pictureorganizer.DAL.Entity.MediaFileInstance}: the watcher does
     * not have a {@code Folder/Drive} context yet — that row must be filled in by a
     * subsequent phase that maps the watched directory to a persistent {@code Drive}.
     */
    public void writeHistory(File file, String imageHash) {
        ImageDTO dto = MediaFileHash.getHash(file);
        String type = (dto != null && dto.type != null) ? dto.type : MediaFileHash.Type.UNKNOWN.name();
        String cameraMake = null;
        String cameraModel = null;

        EntityManager em = JPAConnection.getInstance().getEntityManager();
        EntityTransaction tx = em.getTransaction();
        try {
            Image image = new Image(imageHash, type, cameraMake, cameraModel);
            em.persist(image);

            MediaFileVersion version = new MediaFileVersion(
                    imageHash,
                    /* parent      */ null,
                    /* size        */ file.length(),
                    /* mediaFile   */ null,
                    /* dateStored  */ ZonedDateTime.now(),
                    /* invalid     */ Boolean.FALSE);
            em.persist(version);

            MediaFile mediaFile = new MediaFile(version, file.getName(), /* shotnumber */ null);
            em.persist(mediaFile);

            version.setMediaFile(mediaFile);
            em.merge(version);

            tx.commit();
        } catch (RuntimeException e) {
            try { if (tx.isActive()) tx.rollback(); } catch (RuntimeException ignore) { /* best-effort */ }
            throw e;
        }
    }

    /**
     * Creates an EXIF-backup APP1 segment (BACKUPID) and a {@code .bak} sidecar.
     *
     * @return true if the backup already existed or was created successfully
     */
    public boolean createExifBackup(File file) {
        return JPGHash.addBackupExif(file, true);
    }

    /**
     * Embeds {@code imageHash} into the JPEG XMP APP1 segment as
     * {@code porg:ImageHash}. All other image bytes are preserved verbatim.
     *
     * @return true on success
     */
    public boolean writeImageHashToFile(File file, String imageHash) {
        return xmpStore.writeImageHash(file, imageHash);
    }

    /**
     * Reads back the image hash that was previously embedded via
     * {@link #writeImageHashToFile}.
     *
     * @return the 32-char hex hash, or {@code null} if not present
     */
    public String readImageHashFromFile(File file) {
        return xmpStore.readImageHash(file);
    }

    /**
     * End-to-end import orchestrator. Does the full sequence listed in the class
     * javadoc. Returns {@code false} early when the hash cannot be computed.
     *
     * <p>The XMP-history step shells out to ExifTool via {@link ExifService}. If
     * ExifTool is unavailable on the host, that step is logged as a warning but
     * does not fail the import — the DB record and the in-file image hash are
     * already persisted by then.
     */
    public boolean importFile(File file) {
        ImageDTO dto = MediaFileHash.getHash(file);
        String imageHash = (dto != null && dto.mediaHash != null) ? dto.mediaHash : MediaFileHash.EMPTYHASH;
        if (MediaFileHash.EMPTYHASH.equals(imageHash)) {
            LOG.warn("importFile: could not compute image hash for {}", file);
            return false;
        }

        writeHistory(file, imageHash);
        JPGHash.addBackupExif(file, true);
        xmpStore.writeImageHash(file, imageHash);
        xmpStore.writeXmpIntegrity(file);

        try {
            List<MetadataChange> changes = List.of(new MetadataChange("_contentHash", null, imageHash));
            ExifService.addXmpHistoryEvent(file, SOFTWARE_VERSION, changes, null);
        } catch (IOException | XMPException e) {
            LOG.warn("importFile: XMP history write failed for {} (import otherwise succeeded): {}",
                    file, e.getMessage());
        } catch (RuntimeException e) {
            // ExifTool not on PATH / other runtime failure from the shell call.
            LOG.warn("importFile: XMP history write skipped for {} (ExifTool unavailable?): {}",
                    file, e.getMessage());
        }
        return true;
    }
}
