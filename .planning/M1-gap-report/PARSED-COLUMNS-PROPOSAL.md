# Parsed-EXIF Column Set — Proposal (Step 0 design decision)

**Status: DRAFT — awaiting owner sign-off** (disposition (c) of the checklist's
"Critical design question").
**Resolves:** IMPLEMENTATION-CHECKLIST.md → Step 0 → Schema migrations → NEW DECISION.
**Constraint being served:** after the one-pass digest (Step 1), duplicate/version
sorting and classification (Steps 2–3) must run as **DB-only queries — zero file
I/O, zero `orig_exif` blob re-parsing** across ~100k rows.

## Placement principle

The entity model is already three-level; columns go where their value is stable:

| Level | Stability | Existing parsed columns |
|---|---|---|
| `Image` (one row per `mediaHash` identity) | survives metadata edits — same pixels ⇒ same row | `date_taken`, `date_corrected`, `camera_make`, `camera_model`, GPS, `orientation`, `rating`, `title`, `keyword`, `orig_exif` blob, `parent_id`, `valid` |
| `MediaFileVersion` (one row per byte-state) | changes with every re-save | `filehash` (=fullHash), `size`, `invalid`, `exifbackup`, `parent_id`, `date_stored` |
| `Media` (per version↔image link) | per-version metadata snapshot | GPS, `orientation`, `keyword`, `rating`, `title` |

Identity-stable facts → `Image`. Whole-file writer facts that distinguish one
byte-version from another (the **Descendent signals**) → `MediaFileVersion`.
Per-embedded-image facts → `Media`: a file version can contain multiple images
(main + thumbnail), and `Media` is the one-row-per-(version, image) entity that
already snapshots per-image metadata — so the metadata hash lives there.

## Proposed columns

### `Image` — identity-level (2 new)

| Column | Type | Source | Why |
|---|---|---|---|
| `camera_serial` | `VARCHAR(64)` | EXIF BodySerialNumber / InternalSerialNumber | Per-device trust tiers (CLS-02) need device *instances*, not just model strings; also yields the DATA-02 source-camera inventory for free |
| `pixel_width`, `pixel_height` | `INT` | SOF / EXIF dims | Geometry: resized/exported descendants have different `mediaHash` *and* different dims — dims make "same shot, smaller export" candidate queries cheap; also separates thumbnails from mains |

*(make, model, capture timestamp, GPS, orientation already exist — no change.)*

### `Media` — per embedded image within a version (1 new)

| Column | Type | Source | Why |
|---|---|---|---|
| `exif_hash` | `BINARY(16)` | MD5 of *this image's* IFD subtree (IFD0+ExifIFD for MAIN, IFD1 for THMB), computed while the bytes are in memory | The third hash slot (D-01) at the right resolution: a version with main + thumbnail gets one `exif_hash` per `Media` row, so "main image metadata edited" is distinguishable from "thumbnail regenerated". Same `mediaHash` + different MAIN `exif_hash` = metadata-only edit (Descendent); same `exif_hash` + different `filehash` = pixel tamper / bit-rot candidate |

### `MediaFileVersion` — whole-file writer facts (4 new + the 3 already locked in Step 0)

| Column | Type | Source | Why |
|---|---|---|---|
| `software` | `VARCHAR(128)` | EXIF Software / ProcessingSoftware (IFD0 — describes who wrote this byte-version, not any single embedded image) | **The** edit signal: camera-firmware string ⇒ Original candidate; "Adobe Photoshop…" ⇒ Descendent; NULL + stripped EXIF ⇒ Invalid-or-ignore feeder |
| `exif_modify_date` | `VARCHAR(40)` (XmpDateFormatTZ string, same convention as `date_taken`) | EXIF ModifyDate | ModifyDate > DateTimeOriginal ⇒ re-saved after capture — Descendent ordering evidence within a version chain |
| `exif_digitized_date` | `VARCHAR(40)` | EXIF DateTimeDigitized | digitized ≠ original ⇒ scanner/analog source — the CLS-02 scanner exception becomes queryable |
| `xmp_history_count` | `SMALLINT` | count of xmpMM:History entries | 0 = never touched by provenance-aware tooling; ≥1 = carries a trail (incl. our IMPORT events with `_fsCreated`/`_fsModified`); also "already porg-imported" marker without file I/O |
| `invalid_reason` | `ENUM(stripped, damaged, truncated, manual, other)` | scan integrity detection | already locked (Step 0 / D-18) — restated for completeness |
| `invalid_note` | `TEXT` | manual / scan detail | already locked (Step 0) |
| `parent_evidence` | `ENUM(visual, hash, pHash, manual, other)` | Set-as-Parent UI / Step 2 | already locked (Step 0 / lineage rec 1) |

### Deliberately NOT materialised (stay in the `orig_exif` blob)

Lens, exposure, ISO, flash, white balance, full GPS track, MakerNotes, thumbnails.
Classification and dedup queries never filter on them; the comparison UI can
lazy-parse the blob for a single row on demand. Materialising them buys nothing
and bloats the migration.

## Queries this unlocks (Step 2, all DB-only)

- **Original candidates:** `software` matches the device's firmware pattern AND
  `camera_make`/`camera_model`/`camera_serial` populated AND `exif_modify_date`
  is NULL or == capture date AND `xmp_history_count` = 0.
- **Descendent candidates:** versions sharing an `Image` (same `mediaHash`)
  ranked by `exif_modify_date`, with the MAIN `Media.exif_hash` telling
  metadata-edits apart from byte-identical copies; or same shot (`date_taken` +
  `camera_serial`) with differing `pixel_width` (export/resize chains across
  `Image` rows).
- **Trust-tier seeding:** `GROUP BY camera_make, camera_model, camera_serial`
  → the per-device table CLS-02 needs, as a side effect of the scan.
- **Scanner/analog bin:** `exif_digitized_date <> date_taken`.
- **Invalid feeders:** `invalid_reason` populated by the scan, queryable per
  drive/folder for the fault report.

## Migration & population

- One liquibase changeset (`v4-parsed-exif-columns.xml`): all columns nullable —
  NULL means "not extracted", which is itself a signal (stripped EXIF). No
  backfill needed pre-baseline: the library has not been scanned yet; the digest
  populates them on first contact.
- Population path: `Meta` (ExifReadWriteIMR) already carries make/model/
  orientation/GPS/dates — extend it with serial, software, modify/digitized
  dates, and dims; `Media.exif_hash` computed in the hash pass from the
  per-image IFD subtree the TIFF mapper already walks (one value per MAIN/THMB
  link); `xmp_history_count` via `XmpHistoryWriter.countHistoryEvents` parsing
  the same packet the scan already reads.
- `hbm2ddl.auto=validate` stays; entities gain the matching fields.

## Effort

M-tier total: 1 changeset + entity fields (S), `Meta`/IMR extraction extension
(M), digest wiring (S). No UI work in this step.

---
*Drafted 2026-06-11 against IMPLEMENTATION-CHECKLIST.md and the current entity
model (Image / MediaFileVersion / Media as of branch `claude1`).*
