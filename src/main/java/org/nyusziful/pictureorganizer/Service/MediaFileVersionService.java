package org.nyusziful.pictureorganizer.Service;

import org.nyusziful.pictureorganizer.DAL.DAO.MediaFileVersionDAO;
import org.nyusziful.pictureorganizer.DAL.DAO.MediaFileVersionDAOImplHib;
import org.nyusziful.pictureorganizer.DAL.Entity.*;
import org.nyusziful.pictureorganizer.DTO.ImageDTO;
import org.nyusziful.pictureorganizer.DTO.Meta;
import org.nyusziful.pictureorganizer.Service.Hash.HashSlots;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;

import java.util.*;

import static org.nyusziful.pictureorganizer.UI.StaticTools.*;

public class MediaFileVersionService {
    private MediaFileVersionDAO mediaFileVersionDAO;
    private static MediaFileVersionService instance;

    private MediaFileVersionService() {
        mediaFileVersionDAO = new MediaFileVersionDAOImplHib();
    }

    public static MediaFileVersionService getInstance() {
        if (instance == null) {
            instance = new MediaFileVersionService();
        }
        return instance;
    }

    public MediaFileVersion createMediaFileVersion(String name, Meta meta, ImageDTO imageDTO, long fileSize, MediaFile mediaFile, MediaFileVersion parent) {
        InvalidReason reason = invalidReasonFor(name, imageDTO);
        boolean invalid = reason != null;
        MediaFileVersion version;
        if (supportedRAWFileType(name)) {
            version = new RAWMediaFileVersion(imageDTO.fullHash, (RAWMediaFileVersion) parent, fileSize, (RAWMediaFile)mediaFile, meta.date, invalid);
        } else if (supportedJPGFileType(name)) {
            version = new JPGMediaFileVersion(imageDTO.fullHash, (JPGMediaFileVersion) parent, fileSize, (JPGMediaFile)mediaFile, meta.date, invalid, imageDTO.exifBackup);
        } else if (supportedVideoFileType(name)) {
            version = new VideoMediaFileVersion(imageDTO.fullHash, (VideoMediaFileVersion) parent, fileSize, (VideoMediaFile)mediaFile, meta.date, invalid);
        } else {
            version = new MediaFileVersion(imageDTO.fullHash, parent, fileSize, mediaFile, meta.date, invalid);
        }
        // Whole-file writer facts of this byte-version (PARSED-COLUMNS-PROPOSAL.md).
        version.setSoftware(meta.software);
        version.setExifModifyDate(meta.modifyDate);
        version.setExifDigitizedDate(meta.digitizedDate);
        version.setInvalidReason(reason);
        return version;
    }

    /**
     * The single source of truth for invalid + invalid_reason (D-18). The reasons
     * are mutually exclusive by construction:
     * <ul>
     *   <li>media unparseable ({@code mediaHash == EMPTYHASH}) → the reader's
     *       explicit reason ({@code TRUNCATED}) or {@code DAMAGED};</li>
     *   <li>media intact but a JPG carries no EXIF → {@code STRIPPED} (lost
     *       provenance — cannot be a trusted original; can still be a leaf
     *       descendant). The JPG {@code exifHash} also backs EXIF / EXIF-backup
     *       validation, so it is always computed;</li>
     *   <li>otherwise valid → {@code null}. RAW is read-only and never has its
     *       {@code exifHash} computed, so it is never STRIPPED; video / unknown
     *       types likewise — absent EXIF there is normal, not lost.</li>
     * </ul>
     * @return the reason, or {@code null} when the version is valid
     */
    public static InvalidReason invalidReasonFor(String name, ImageDTO imageDTO) {
        if (MediaFileHash.EMPTYHASH.equals(imageDTO.mediaHash)) {
            return imageDTO.invalidReason != null ? imageDTO.invalidReason : InvalidReason.DAMAGED;
        }
        if (supportedJPGFileType(name) && !HashSlots.isContentHash(imageDTO.exifHash)) {
            return InvalidReason.STRIPPED;
        }
        return null;
    }
    public void saveMediaFileVersion(MediaFileVersion mediaFileVersion) {
        saveMediaFileVersion(mediaFileVersion, false);
    }
    public void saveMediaFileVersion(MediaFileVersion mediaFileVersion, boolean batch) {
        saveMediaFileVersions(Collections.singleton(mediaFileVersion), batch);
    }

    public void saveMediaFileVersions(Collection<? extends MediaFileVersion> mediaFileVersions) {
        saveMediaFileVersions(mediaFileVersions, false);
    }
    public void saveMediaFileVersions(Collection<? extends MediaFileVersion> mediaFileVersions, boolean batch) {
        for (MediaFileVersion version : mediaFileVersions) {
            if (version.getId() > -1)
                mediaFileVersionDAO.merge(version, batch);
            else
                mediaFileVersionDAO.persist(version, batch);
        }
    }

    public void flush() {
        mediaFileVersionDAO.flush();
    }

    public void close() {
        mediaFileVersionDAO.close();
    }
    public MediaFileVersion getMediafileVersion(String filehash) {
        return mediaFileVersionDAO.getMediafileVersionByFileHash(filehash);
    }

    public List<MediaFileVersion> getMediafileVersionsByMediaFile(MediaFile mediaFile) {
        return mediaFileVersionDAO.getMediafileVersionsByMediaFile(mediaFile);
    }

    public List<MediaFileVersion> getMediafileVersionsByParent(MediaFileVersion mediaFileVersion) {
        return mediaFileVersionDAO.getMediafileVersionsByParent(mediaFileVersion);
    }

    public Media createMedia(MediaFileVersion mediaFileVersion, Image image, Meta meta, Media.MediaType mediaType) {
        if (mediaFileVersion instanceof JPGMediaFileVersion) return new JPGMedia(mediaFileVersion, image, meta, mediaType); else return new Media(mediaFileVersion, image, meta, mediaType);
    }

    public void setAsOriginal(int id, boolean batch) {
        mediaFileVersionDAO.setAsOriginal(id, batch);
    }

    public void setAsInvalid(int id, boolean batch) {
        mediaFileVersionDAO.setAsInvalid(id, batch);
    }

    public void setParent(int child, int parent, boolean batch) {
        mediaFileVersionDAO.setParent(child, parent, batch);
    }

}