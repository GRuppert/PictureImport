package org.nyusziful.pictureorganizer.DTO;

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
}
