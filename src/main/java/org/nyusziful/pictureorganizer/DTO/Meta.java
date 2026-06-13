package org.nyusziful.pictureorganizer.DTO;


import java.time.ZonedDateTime;

/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */

/**
 *
 * @author gabor
 */
public class Meta {
    public int nameVersion;
    public String originalFilename;
    public ZonedDateTime date;
    public String model;
    public String odID;
    public String dID;
    public String iID;
    public String note = "";
    public String orig;
    public Boolean dateFormat;
    public String quality;
    public Integer duration;
    public Integer orientation;
    public Integer rating;
    public String title;
    public String keyword;
    public String make;
    public Integer shotnumber;

    // Parsed-EXIF columns (PARSED-COLUMNS-PROPOSAL.md) — null = not present in EXIF.
    public String cameraSerial;       // -> Image.camera_serial
    public Integer pixelWidth;        // -> Image.pixel_width
    public Integer pixelHeight;       // -> Image.pixel_height
    public String software;           // -> MediaFileVersion.software (the edit signal)
    public String modifyDate;         // -> MediaFileVersion.exif_modify_date (raw EXIF string)
    public String digitizedDate;      // -> MediaFileVersion.exif_digitized_date (raw EXIF string)

    public String latitude;
    public String longitude;
    public String altitude;

    public Meta() {
    }

    public Meta(int nameVersion, String originalFilename, ZonedDateTime date, Boolean dateFormat, String model, String iID, String dID, String odID, String note, String orig, String quality, Integer orientation, String make, Integer rating, Integer duration, Integer shotnumber) {
        this.nameVersion = nameVersion;
        this.originalFilename = originalFilename;
        this.date = date;
        this.dateFormat = dateFormat;
        this.model = model;
        this.odID = odID;
        this.dID = dID;
        this.iID = iID;
        this.orig = orig;
        this.quality = quality;
        this.duration = duration;
        this.orientation = orientation;
        this.make = make;
        this.rating = rating;
        this.shotnumber = shotnumber;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(originalFilename)
            .append(" ")
            .append(date)
            .append(" ")
            .append(dateFormat)
            .append(" ")
            .append(model)
            .append(" ")
            .append(iID)
            .append(" ")
            .append(dID)
            .append(" ")
            .append(odID)
            .append(" ")
            .append(note)
            .append(" ")
            .append(orig)
            .append(" ")
            .append(quality)
            .append(" ")
            .append(duration)
            .append(" ")
            .append(orientation)
            .append(" ")
            .append(rating)
            .append(" ")
            .append(title)
            .append(" ")
            .append(keyword)
            .append(" ")
            .append(make)
            .append(" ")
            .append(shotnumber)
            ;
        return sb.toString();
    }

}