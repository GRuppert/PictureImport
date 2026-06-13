package org.nyusziful.pictureorganizer.DTO;

import org.nyusziful.pictureorganizer.DAL.Entity.InvalidReason;
import org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash;

import java.time.ZonedDateTime;

import static org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash.EMPTYHASH;


public class ImageDTO {
    public String mediaHash = EMPTYHASH;
    public String exifHash = EMPTYHASH;
    public String fullHash = EMPTYHASH;
    public String parentHash = "";
    public ZonedDateTime dateTaken = null;
    public ZonedDateTime dateCorrected = null;
    public String originalFilename = "";
    public String type = MediaFileHash.Type.UNKNOWN.name();
    public String latitude = "";
    public String longitude = "";
    public String altitude = "";
    public byte[] exif = null;
    public Boolean exifBackup = null;
    /**
     * Set by the hash readers when the media digest cannot be computed, to
     * explain why (D-18). Currently only {@link InvalidReason#TRUNCATED} is set
     * explicitly; an unexplained hash failure defaults to {@code DAMAGED} at the
     * persistence site. Null when the file hashed cleanly.
     */
    public InvalidReason invalidReason = null;
}
