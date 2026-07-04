package org.nyusziful.pictureorganizer.DAL.Entity;

import jakarta.persistence.*;
import org.nyusziful.pictureorganizer.Service.Hash.HashSlots;

import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@Entity
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@Table(name = "media_file_version",
       indexes = @Index(name = "idx_mfv_filehash", columnList = "filehash"))
@DiscriminatorColumn(name = "file_type")
@DiscriminatorValue("DEF")
public class MediaFileVersion extends TrackingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", updatable = false, nullable = false)
    protected int id = -1;

    @Column(name = "filehash")
    private String filehash;

    @Column(name = "commit")
    private String commit;

    // LAZY (scale-prep rule 1): EAGER loaded the whole ancestor chain on every
    // version load. isOriginal() stays detach-safe (null FK -> null field;
    // non-null FK -> uninitialised proxy), but traversing parent beyond getId()
    // needs an open session or a JOIN FETCH.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name="parent_id", referencedColumnName="id", nullable=true)
    private MediaFileVersion parent;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name="media_file_id", referencedColumnName="id", nullable=true)
    private MediaFile mediaFile;

    @Column(name = "size")
    private Long size;

    @Column(name = "date_stored")
    private String dateStoredString;

    @Column(name = "date_stored_local")
    private Timestamp dateStoredLocal;

    @Column(name = "date_stored_utc")
    private Timestamp dateStoredUTC;

    @Column(name = "date_stored_tz")
    private String dateStoredTZString;

    @Column(name = "invalid")
    private Boolean invalid;

    // Classification + lineage columns (Step 0, PARSED-COLUMNS-PROPOSAL.md).
    @Enumerated(EnumType.STRING)
    @Column(name = "invalid_reason", length = 16)
    private InvalidReason invalidReason;

    @Column(name = "invalid_note", length = 2048)
    private String invalidNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "parent_evidence", length = 16)
    private ParentEvidence parentEvidence;

    /** Four-bin baseline classification (Step 2). Default UNKNOWN = not yet decided (CLS-04). */
    @Enumerated(EnumType.STRING)
    @Column(name = "classification", length = 16, nullable = false)
    private Classification classification = Classification.UNKNOWN;

    /** Trust tier for {@link #classification} (Step 2, V7). NULL = not yet assessed. */
    @Enumerated(EnumType.STRING)
    @Column(name = "classification_confidence", length = 16)
    private ClassificationConfidence classificationConfidence;

    /** CSV of evidence codes explaining the classification + confidence (Step 2, V7). NULL = none recorded. */
    @Column(name = "classification_evidence", length = 255)
    private String classificationEvidence;

    // Whole-file writer facts of this byte-version (IFD0) — NULL = not extracted.
    @Column(name = "software", length = 128)
    private String software;

    @Column(name = "exif_modify_date", length = 40)
    private String exifModifyDate;

    @Column(name = "exif_digitized_date", length = 40)
    private String exifDigitizedDate;

    @Column(name = "xmp_history_count")
    private Integer xmpHistoryCount;

    // LAZY (scale-prep rule 1): EAGER cost one extra select per version load —
    // the dominant N+1 of a library-wide scan. Feeder queries (getByPath,
    // getByFile, getByIds, getMediafileVersionByFileHash) JOIN FETCH this
    // collection for consumers that read it after the session closed.
    @OneToMany(fetch = FetchType.LAZY, mappedBy = "mediaFileVersion")
    private Set<Media> media;

    @Transient
    private ZonedDateTime dateStored;

    private void stringToDate() {
//        if (dateStoredString != null)
//            dateStored = ZonedDateTime.parse(dateStoredString, XmpDateFormatTZ);
        String prefix = "";
        if (dateStoredTZString != null && (dateStoredTZString.startsWith("+") || dateStoredTZString.startsWith("-")))
            prefix = "UTC";
        if (dateStoredLocal != null && dateStoredTZString != null)
            dateStored = dateStoredLocal.toLocalDateTime().atZone(ZoneId.of(prefix + dateStoredTZString));
    }

    public MediaFileVersion() {
        // this form used by Hibernate
    }

    public MediaFileVersion(String filehash, MediaFileVersion parent, Long size, MediaFile mediaFile, ZonedDateTime dateStored, Boolean invalid) {
        this.filehash = filehash;
        this.parent = parent;
        this.size = size;
        this.mediaFile = mediaFile;
        this.media = new HashSet<>();
        this.setInvalid(invalid);
        setDateStored(dateStored);
    }

    public String getFilehash() {
        return filehash;
    }

    public void setFilehash(String filehash) {
        this.filehash = filehash;
    }

    public long getSize() {
        return size;
    }

    public void setSize(long size) {
        this.size = size;
    }

    @Override
    public boolean equals(Object o){
        if (this == o) return true;
        if (!(o instanceof MediaFileVersion other)) return false;
        // Two persisted entities compare by id alone. Note: the previous
        // "getId() == other.getId() || ..." form returned true for ANY two
        // unsaved entities (-1 == -1) regardless of content.
        if (getId() != -1 && other.getId() != -1) return getId() == other.getId();
        // Content equality requires a real digest (HashSlots.isContentHash):
        // broken files carry the EMPTYHASH sentinel, and two distinct broken
        // files of the same size must not collapse into one version (D-01).
        // Image.odid / Media.exif_hash are deliberately not consulted here —
        // equals must not traverse (potentially lazy) relations.
        // size is a boxed Long: compare by value, not reference.
        return HashSlots.isContentHash(filehash)
                && filehash.equals(other.filehash)
                && Objects.equals(size, other.size);
    }

    @Override
    public int hashCode() {
        return Objects.hash(filehash);
    }

    public int getId() {
        return id;
    }

    public Boolean isOriginal() {
        return parent == null;
    }

    public InvalidReason getInvalidReason() {
        return invalidReason;
    }

    public void setInvalidReason(InvalidReason invalidReason) {
        this.invalidReason = invalidReason;
    }

    public String getInvalidNote() {
        return invalidNote;
    }

    public void setInvalidNote(String invalidNote) {
        this.invalidNote = invalidNote;
    }

    public ParentEvidence getParentEvidence() {
        return parentEvidence;
    }

    public void setParentEvidence(ParentEvidence parentEvidence) {
        this.parentEvidence = parentEvidence;
    }

    public Classification getClassification() {
        return classification;
    }

    public void setClassification(Classification classification) {
        this.classification = classification;
    }

    public ClassificationConfidence getClassificationConfidence() {
        return classificationConfidence;
    }

    public void setClassificationConfidence(ClassificationConfidence classificationConfidence) {
        this.classificationConfidence = classificationConfidence;
    }

    public String getClassificationEvidence() {
        return classificationEvidence;
    }

    public void setClassificationEvidence(String classificationEvidence) {
        this.classificationEvidence = classificationEvidence;
    }

    public String getSoftware() {
        return software;
    }

    public void setSoftware(String software) {
        this.software = software;
    }

    public String getExifModifyDate() {
        return exifModifyDate;
    }

    public void setExifModifyDate(String exifModifyDate) {
        this.exifModifyDate = exifModifyDate;
    }

    public String getExifDigitizedDate() {
        return exifDigitizedDate;
    }

    public void setExifDigitizedDate(String exifDigitizedDate) {
        this.exifDigitizedDate = exifDigitizedDate;
    }

    public Integer getXmpHistoryCount() {
        return xmpHistoryCount;
    }

    public void setXmpHistoryCount(Integer xmpHistoryCount) {
        this.xmpHistoryCount = xmpHistoryCount;
    }

    public ZonedDateTime getDateStored() {
        if (dateStored == null) stringToDate();
        return dateStored;
    }

    public void setDateStored(ZonedDateTime dateCorrected) {
        this.dateStored = dateCorrected;
        if (dateStored != null) {
            dateStoredLocal = Timestamp.valueOf(dateStored.toLocalDateTime());
            dateStoredUTC = Timestamp.valueOf(dateStored.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime());
            dateStoredTZString = dateStored.getZone().getId();
        } else {
            dateStoredLocal = null;
            dateStoredUTC = null;
            dateStoredTZString = null;
        }
    }

    public String getCommit() {
        return commit;
    }

    public void setCommit(String commit) {
        this.commit = commit;
    }

    public Boolean isInvalid() {
        return getInvalid();
    }

    public void setParent(MediaFileVersion parent) {
        this.parent = parent;
    }

    public MediaFileVersion getParent() {
        return parent;
    }

    public String getDateStoredString() {
        return dateStoredString;
    }

    public Timestamp getDateStoredLocal() {
        return dateStoredLocal;
    }

    public Timestamp getDateStoredUTC() {
        return dateStoredUTC;
    }

    public String getDateStoredTZString() {
        return dateStoredTZString;
    }

    public Set<Media> getMedia() {
        return media;
    }

    public Media getMainMedia() {
        if (media != null && !media.isEmpty())
            for (Media media1 : media) {
                if (media1.getMediaType().equals(Media.MediaType.MAIN)) return media1;
            }
        return null;
    }

    public int getVersionNumber() {
        if (getParent() == null) return 0;
        else return getParent().getVersionNumber() + 1;
    }

    public MediaFile getMediaFile() {
        return mediaFile;
    }

    public void setMediaFile(MediaFile mediaFile) {
        this.mediaFile = mediaFile;
    }

    @Override
    public String toString() {
        return "MediaFileVersion{" +
                "id=" + id +
                ", parent=" + parent +
                ", invalid=" + getInvalid() +
                '}';
    }

    public Boolean getInvalid() {
        return invalid;
    }

    public void setInvalid(Boolean invalid) {
        this.invalid = invalid;
    }

    public boolean isAncestor(MediaFileVersion mediaFileVersion) {
        MediaFileVersion parent = getParent();
        while (parent != null) {
            if (parent.equals(mediaFileVersion)) return true;
            parent = parent.getParent();
        }
        return false;
    }
}
