package org.nyusziful.pictureorganizer.Service.ExifUtils;

import org.junit.Test;
import org.nyusziful.pictureorganizer.DTO.Meta;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.time.ZoneId;

import static org.junit.Assert.assertEquals;

/**
 * The scan now parses EXIF from the same buffer the hash pass already read
 * (MediaFileHash.getHashWithBytes), instead of re-opening the file. This locks
 * that the buffer path produces byte-for-byte the same {@link Meta} as reading
 * the File directly — across JPG, ARW (RAW) and DNG, the formats the scan hits.
 */
public class ExifBufferEquivalenceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    @Test public void jpgMatches() throws Exception { assertSameMeta("DSC08806.jpg"); }
    @Test public void arwMatches() throws Exception { assertSameMeta("RAWJPG/NORMAL1.ARW"); }
    @Test public void dngMatches() throws Exception { assertSameMeta("WP_20140703_16_51_45_Raw__highres.dng"); }

    private void assertSameMeta(String resource) throws Exception {
        File file = new File(getClass().getClassLoader().getResource(resource).toURI());
        Meta fromFile = ExifService.readMeta(file, ZONE);

        byte[] bytes = Files.readAllBytes(file.toPath());
        Meta fromBuffer = ExifService.readMeta(new ByteArrayInputStream(bytes), file.getName(), ZONE);

        assertEquals("EXIF parsed from the shared buffer must match the file read for " + resource,
                dump(fromFile), dump(fromBuffer));
    }

    /** Every field readFileMeta can populate — so any divergence fails the test. */
    private static String dump(Meta m) {
        return String.join("|",
                String.valueOf(m.originalFilename), String.valueOf(m.date),
                String.valueOf(m.dateFormat), String.valueOf(m.model),
                String.valueOf(m.iID), String.valueOf(m.dID), String.valueOf(m.odID),
                String.valueOf(m.note), String.valueOf(m.orig), String.valueOf(m.quality),
                String.valueOf(m.duration), String.valueOf(m.orientation),
                String.valueOf(m.rating), String.valueOf(m.title), String.valueOf(m.keyword),
                String.valueOf(m.make), String.valueOf(m.shotnumber),
                String.valueOf(m.cameraSerial), String.valueOf(m.pixelWidth),
                String.valueOf(m.pixelHeight), String.valueOf(m.software),
                String.valueOf(m.modifyDate), String.valueOf(m.digitizedDate),
                String.valueOf(m.latitude), String.valueOf(m.longitude), String.valueOf(m.altitude));
    }
}
