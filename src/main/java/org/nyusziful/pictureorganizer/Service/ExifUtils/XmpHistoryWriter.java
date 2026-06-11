package org.nyusziful.pictureorganizer.Service.ExifUtils;

import com.adobe.internal.xmp.XMPException;
import com.adobe.internal.xmp.XMPMeta;
import com.adobe.internal.xmp.XMPMetaFactory;
import com.adobe.internal.xmp.XMPSchemaRegistry;
import com.adobe.internal.xmp.options.PropertyOptions;
import com.adobe.internal.xmp.options.SerializeOptions;
import org.apache.commons.io.FilenameUtils;
import org.nyusziful.pictureorganizer.Service.Hash.JPEGMediaFileStruct;
import org.nyusziful.pictureorganizer.Service.Hash.JPEGSegment;
import org.nyusziful.pictureorganizer.Service.Hash.JPGHash;
import org.nyusziful.pictureorganizer.Service.Hash.JpegXmpStore;
import org.nyusziful.pictureorganizer.Service.Hash.XmpAppSegment;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Appends structured history entries to XMP metadata in image files and XMP sidecars.
 *
 * History entries are written to {@code xmpMM:History} using the {@code stEvt:} event
 * namespace for standard fields and the {@code porg:} namespace for project-specific fields.
 *
 * <p>Write strategy (pure Java since refactor Phase 3 — no ExifTool involved):
 * <ul>
 *   <li>XMP sidecar ({@code .xmp}): modified in-memory with Adobe XMP Core, written directly.</li>
 *   <li>JPG: appended inside the XMP APP1 segment via the
 *       {@link org.nyusziful.pictureorganizer.Service.Hash.XmpStore} choke-point, whose
 *       {@code update} recomputes {@code porg:XmpIntegrity} as a post-condition.</li>
 * </ul>
 *
 * <p>{@code contentHash} is NOT stored as a dedicated per-entry field to save space in the
 * 64 KB APP1 limit. Pass it as a synthetic {@link MetadataChange} instead:
 * <pre>
 *   // IMPORT: establish baseline
 *   new MetadataChange("_contentHash", null, contentHash)
 *   // VIDEO_TRIM: record intentional pixel change
 *   new MetadataChange("_contentHash", previousContentHash, newContentHash)
 * </pre>
 *
 * <p>{@code previousImageHash}: included as a dedicated field because at IMPORT it is
 * the only record of the hash of the completely untouched original file before any tooling ran.
 */
public class XmpHistoryWriter {

    /** PictureOrganizer proprietary XMP namespace. "porg" = PictureOrganizer. */
    public static final String PORG_NS = "https://pictureorganizer.nyusziful.org/xmp/1.0/";
    public static final String PORG_PREFIX = "porg";
    public static final String PORG_FIELD_ACTION = "action";
    public static final String PORG_FIELD_TIME = "when";
    public static final String PORG_FIELD_VERSION = "ver";

    static final String XMPMM_NS = "http://ns.adobe.com/xap/1.0/mm/";
    static final String STEVT_NS = "http://ns.adobe.com/xap/1.0/sType/ResourceEvent#";
    static final String STEVT_PREFIX = "stEvt";

    static final String SOFTWARE_AGENT = "2.0";

    static {
        try {
            XMPSchemaRegistry registry = XMPMetaFactory.getSchemaRegistry();
            registry.registerNamespace(PORG_NS, PORG_PREFIX);
            // stEvt: is a standard Adobe namespace but may not be pre-registered in all versions
            try {
                registry.registerNamespace(STEVT_NS, STEVT_PREFIX);
            } catch (XMPException ignored) {
                // Already registered — safe to ignore
            }
        } catch (XMPException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * Appends a history event to the XMP metadata of {@code file}.
     *
     * @param file                 target file — either a {@code .xmp} sidecar or an image (JPG etc.)
     * @param ver        agent string, e.g. {@code "PictureOrganizer/2.0"}
     * @param changes              field-level deltas; include synthetic {@code _contentHash} entries
     *                             at IMPORT or VIDEO_TRIM (see class javadoc)
     * @throws IOException  if the file cannot be read or written
     * @throws XMPException if XMP parsing or serialisation fails
     */
    public static void addEvent(File file,
                                String ver,
                                List<MetadataChange> changes,
                                String previousImageHash) throws IOException, XMPException {
        String ext = FilenameUtils.getExtension(file.getName()).toLowerCase();
        if ("xmp".equals(ext)) {
            XMPMeta xmpMeta = readOrCreateSidecarMeta(file);
            appendHistoryEntry(xmpMeta, ver, changes, previousImageHash);
            writeXmpSidecar(xmpMeta, file);
        } else {
            // Image path: append inside the JPEG's XMP APP1 segment through the
            // XmpStore choke-point; porg:XmpIntegrity is recomputed by update().
            boolean ok = JpegXmpStore.getInstance().update(file,
                    meta -> appendHistoryEntry(meta, ver, changes, previousImageHash));
            if (!ok) {
                throw new IOException("XMP history append failed for " + file);
            }
        }
    }

    /**
     * Counts the {@code xmpMM:History} entries of {@code file} ({@code .xmp} sidecar
     * or JPG). Returns 0 when the file carries no XMP packet or no History array.
     */
    public static int countHistoryEvents(File file) throws IOException, XMPException {
        String ext = FilenameUtils.getExtension(file.getName()).toLowerCase();
        XMPMeta meta;
        if ("xmp".equals(ext)) {
            meta = readOrCreateSidecarMeta(file);
        } else {
            JPEGMediaFileStruct struct = JPGHash.scan(file);
            JPEGSegment xmpSeg = XmpAppSegment.findXmpApp1(struct);
            String packet = xmpSeg == null ? null : XmpAppSegment.readPacket(file, xmpSeg);
            if (packet == null) return 0;
            meta = XmpAppSegment.parseOrCreate(packet);
        }
        return meta.countArrayItems(XMPMM_NS, "History");
    }

    // ── XMPMeta read ────────────────────────────────────────────────────────────

    private static XMPMeta readOrCreateSidecarMeta(File file) throws IOException, XMPException {
        if (!file.exists()) {
            return XMPMetaFactory.create();
        }
        try (InputStream in = new FileInputStream(file)) {
            return XMPMetaFactory.parse(in);
        }
    }

    // ── History entry construction ───────────────────────────────────────────────

    private static void appendHistoryEntry(XMPMeta xmpMeta,
                                           String ver,
                                           List<MetadataChange> changes,
                                           String previousImageHash) throws XMPException {
        // Append a new ordered-array item (struct) to xmpMM:History
        xmpMeta.appendArrayItem(
                XMPMM_NS,
                "History",
                new PropertyOptions().setArrayOrdered(true),
                null,
                new PropertyOptions().setStruct(true));

        int idx = xmpMeta.countArrayItems(XMPMM_NS, "History");
        String itemPath = "History[" + idx + "]";

        String timestamp = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);

        xmpMeta.setStructField(XMPMM_NS, itemPath, STEVT_NS, PORG_FIELD_TIME, timestamp, null);
        xmpMeta.setStructField(XMPMM_NS, itemPath, STEVT_NS, PORG_FIELD_VERSION,
                ver != null ? ver : SOFTWARE_AGENT, null);

        if (!changes.isEmpty()) {
            xmpMeta.setStructField(XMPMM_NS, itemPath, PORG_NS, "changes", null,
                    new PropertyOptions().setArray(true));
            String changesPath = itemPath + "/porg:changes";
            for (MetadataChange change : changes) {
                xmpMeta.appendArrayItem(XMPMM_NS, changesPath, null, change.toJson(), null);
            }
        }

        if (previousImageHash != null) {
            xmpMeta.setStructField(XMPMM_NS, itemPath, PORG_NS, "previousImageHash",
                    previousImageHash, null);
        }
    }

    // ── Write back ───────────────────────────────────────────────────────────────

    private static void writeXmpSidecar(XMPMeta xmpMeta, File file) throws IOException, XMPException {
        byte[] bytes = XMPMetaFactory.serializeToBuffer(xmpMeta,
                new SerializeOptions().setUseCompactFormat(true));
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        try {
            try (OutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes);
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
    }

}
