# Milestone 1 — Baseline-Backup Gap Report

## Executive Summary

This report's question, in four parts answered in order:

### (a) What the baseline end-state is

A **trustworthy baseline backup** of the library is a state in which the system can prove, for every file, that no `Original` is silently lost. Concretely that means: every file is classified at minimum into one of the four locked bins — `Original` / `Descendent` / `Invalid-or-ignore` / `Unknown` — per `PROJECT.md` Core Value and `CLS-01..CLS-04`; every `Original` is identifiable byte-for-byte against what the capturing device wrote (per **D-03**, **D-06**, with the per-source-device trust tier captured per **CLS-02**); every classification carries a recorded human-decision audit trail via `TrackingEntity.upddate` / `updater` on the `MediaFileVersion` row (per **D-19**); the `Invalid` flag propagates through descendants so byte-healthy alternative drives can be located for rehoming (per **D-17**, **D-20**); and `Unknown` is a persistent state — never auto-collapsed into `Original` / `Descendent` under pressure (per **D-07**, **CLS-04**). The deliverable that *executes* this end-state lives outside Milestone 1 (the baseline execution is v2 `EXEC-*` per `REQUIREMENTS.md`); Milestone 1's own deliverable is **this report** — the gap analysis that names the closure path.

### (b) What the existing code already provides toward it

The codebase already carries most of the primitives the end-state needs. The three-hash identity is distributed by design across the schema (per **D-01**, **D-02**) — `fullHash` persisted at `MediaFileVersion.filehash` (verified at `MediaFileInstanceService.java:428`), `mediaHash` persisted at `Image.odid`. The four-bin classification capacity is intact in the schema: the `MediaFileVersion.invalid` boolean plus the existing version columns are sufficient to express `Original` / `Descendent` / `Invalid-or-ignore` / `Unknown` without structural rework (AUD-03 Present). EXIF read paths are live (`ExifReadWriteIMR`, `ExifReadWriteET#readExif`); the EXIF write path is live (`ExifReadWriteET#updateExif` with `-overwrite_original`) and is named in the AUD-05 writer-freeze-set (per **D-15**). The folder-level Set-as-Parent UI is fully wired in the Summary tree (AUD-07 Present). A JPEG integrity check exists (`JPGHash#checkIntegrity`). The Comparison / Collision tree (`ComparePanelController`) surfaces same-name candidate directories at folder pair granularity. A re-runnable idempotent scan is **already implemented** via the `(drive, path) + size + mtime` guard at `MediaFileInstanceService.java:369-394` (this is **D-31** rule 5 — preserve, do not replace). A `batch=true` escape hatch exists on every `CRUDDAOImpHib` CRUD method (`:30-209`), enabling the **D-31** rule 3 transactional-boundary discipline. Latent `GOV-02` affordances exist but are unreachable from `pictureorganizer.**`: `JPGHash#writeImageHash` / `writeXmpIntegrity` / `addBackupExif` (per **D-25** — out of M1 scope, named only).

### (c) What is missing or broken

Several columns and structural mechanisms are missing on the persistence side. The `exifHash` value is computed by the existing pipeline but has **no persistence column** on `MediaFileVersion` — AUD-01 Missing; closure is one column + migration. The `invalid_reason` ENUM and the `invalid_note` TEXT column are likewise absent — AUD-03 Missing per **D-18**; without them the `MediaFileVersion.invalid` boolean cannot record the detection-source distinction (`stripped` / `damaged` / `truncated` / `manual` / `other`) the classification scheme requires. `MediaFileVersion.equals` only compares `filehash` + `size`, so two genuinely different files with the same MD5 + size collapse together — AUD-01 Broken. There is no `ClassificationLock` / `BaselineLock` / `WriterFreeze` mechanism anywhere in `pictureorganizer.**` — AUD-05 Missing; without it every freeze-set member listed in AUD-05 can mutate a file mid-classification. `FileSummaryDTO`'s context-menu handlers are stubbed at `SummaryController.java:226-233` — the per-file classification UX gap, locked as the M1-scope UX gap per **D-16** (AUD-07 Missing). The integrity check (`JPGHash#checkIntegrity`) exists but is **not wired** to flip the `invalid` flag with an `invalid_reason` — AUD-08 Missing. The TIFF parser carries a known false-`Invalid` defect on legitimate camera output: `TIFFHash.java:224-225` recurses MakerNote tag 37500 with standard TIFF SubIFD semantics, which blows up on vendor-specific MakerNote layouts — AUD-08 Broken; tooling that exiftool / dcraw vendor-aware parsers handle correctly. There is an **entity-vs-DB unique-key drift** on `Image`: the entity says `@UniqueConstraint(columnNames = {"odid", "type"})` (`Image.java:14-17`) but the DB enforces `UNIQUE KEY ODID_UNIQUE (odid, type, valid)` (`EmplyTables20231217.sql:86`) — AUD-03 Broken / Open Question #2; `hbm2ddl.auto=validate` does not catch it. The `JPGHash.addBackupExif:150-152` two-step `Files.move` is non-atomic — AUD-05 Broken. Finally, the entire classification state — `invalid` flags, lineage parent links, `TrackingEntity` audit fields — has **DB-only durability** (AUD-06 #2 / Pitfall 5); closure is `GOV-*` deferred per **D-24** / **D-25** and not gated on M1.

### (d) The shortest ordered path to close the gap

The Strategy section below presents the closure as an ordered phase-category sequence: scale-prep, then hashing, then integrity, then classification, then lineage, then UI; with dedup `[v2]`. Each category is a one-sentence consequence of the gap-list above. **scale-prep** unblocks any library-wide scan (Pitfall 10 reframed per **D-31** — preserve the existing `(drive, path) + size + mtime` idempotent scan at `MediaFileInstanceService.java:369-394`, apply the rule 3 transactional-boundary discipline, and never bracket a hash computation inside a `batch=true` window). **hashing** persists the `exifHash` column and fixes the `MediaFileVersion.equals` collision risk so identity is reliable before any classification decision is recorded. **integrity** wires `JPGHash#checkIntegrity` to populate `invalid_reason`, and fixes the MakerNote false-`Invalid` at `TIFFHash.java:224-225`. **classification** ships the `invalid_reason` / `invalid_note` migration, resolves the `(odid, type)` vs `(odid, type, valid)` drift on `Image`, and stands up the `WriterFreeze` / `ClassificationLock` contract over the AUD-05 freeze-set. **lineage** wires Set-as-Parent to record evidence and propagates `Invalid` through descendants per **D-17**, **D-20**. **UI** closes the `FileSummaryDTO` context-menu gap at `SummaryController.java:226-233` so per-file classification has handlers (the M1 UX gap per **D-16**). **dedup** is v2 (`EXEC-06`) and depends on classification + lineage closure plus the `GOV-*` deferred provenance work. The Reassessment subsection that opens the Strategy section makes explicit which AUD-06 items survived as the locked Pitfall-10 rules per **D-31**, and which were demoted or rejected — the scale-prep recommendations downstream cite Pitfall 10 (as reframed) as the only walked-pitfall guard.

<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->
<!-- Phase 2 writes the Executive Summary section here.            -->
<!-- Phase 1 MUST NOT write above this marker.                     -->

## Scope

Milestone 1 covers **baseline-backup only**. The deliverable is this written gap analysis; no data was scanned to produce it. Two capability families are explicitly **deferred** and called out only as "future, out of scope for this milestone":

- the **folder-watcher** service that would capture filesystem changes after the baseline is taken (`GOV-01`, partial code exists in a sibling package);
- **file-level self-governance** — writing `porg:ImageHash` back into the JPEG XMP segment and appending a full-content MD5 after the JPEG EOI marker (`GOV-02`, `GOV-03`).

Because **no data was scanned**, the findings below are anchored entirely to source code under `src/main/java/org/nyusziful/pictureorganizer/**` and to the canonical current schema `src/main/resources/SQL/EmplyTables20231217.sql`. A future **data-state audit** on the real ~100k-file / few-TB library would additionally measure:

- `DATA-01` — how many files already have a hash recorded, how many have parseable EXIF, how many fall into each candidate classification bin;
- `DATA-02` — the source-camera / source-device inventory (from EXIF across the library) that grounds the per-device trust-tier work;
- `DATA-03` — the drive / backup-location inventory with per-drive counts and overlap estimates.

Those `DATA-*` items are explicitly out of M1 scope; they appear here only so a reader of this audit understands what this code-and-strategy review **does not** tell them.

## Classification Scheme

Milestone 1 fixes four classification bins, exactly as named in `PROJECT.md`:

- `Original`
- `Descendent`
- `Invalid-or-ignore`
- `Unknown`

### Original

**`Original` = native device output, byte-identical to what the capturing device wrote.** "Device" includes **scanners**. *(D-03, D-06)*

Device-class exceptions surfaced by research: **in-camera HDR**, **iPhone Live Photos**, **iCloud "Optimize Storage"** downloads, and **messenger re-encodes**. These are listed so the audit calls for a **per-source-device trust tier** when classification is executed — a per-device determination of what "the camera wrote" actually looks like on disk.

- **Multi-media-in-one-file containers** (iPhone Live Photo HEIC+MOV paired container; Lumia / Sony burst sequences where several Media live in one container file): one physical file = one `Original`; every `Media` row inside inherits `Original`. *(D-04)*
- **Independent physical files from one capture event:** both native device output = both `Original` (separate video + photo from a paired capture, both camera-written); HDR stacked from SDR captures = HDR is `Descendent`, the SDR captures are `Original`; sensor-native HDR + compatibility SDR = HDR is `Original`, SDR is `Descendent` (compatibility / downconversion layer). General rule: **derived / compatibility / synthesized layer = `Descendent`**, even when the camera wrote both in the same session. *(D-05)*
- **Scans:** each physical scan is its own `Original` capture event (device = the scanner). Two scans of the same print produce different pixel data (alignment, scanner noise) and are **two separate `Original`s**, not duplicates and not siblings of one `MediaFile`. `DateTimeOriginal` may be blank or manual-entry for scans; `DateTimeDigitized` = the scan instant. *(D-06)*

### Descendent

**`Descendent` = any version produced by transformation of an `Original` or another `Descendent`**, by the strict byte-identity rule. Legitimate post-capture edits (DST correction, multi-camera clock sync, GPS-time calibration, intentional metadata touch-up) still produce `Descendent` versions — the wrong-time `Original` is preserved, the user picks whichever leaf to work from. No special handling in the schema or classification logic. *(D-09)*

### Invalid-or-ignore

**`Invalid-or-ignore` is a persisted fault finding, NOT a lineage-pruning terminator and NOT a taxonomy split.** *(D-17)* The flag lives on `MediaFileVersion.invalid` (existing boolean) and serves three purposes:

1. saves the cost of re-hashing / re-parsing — >90% of the library is intact; narrow the manual-decision queue by keeping findings on the row;
2. makes faults visible so human attention goes where it belongs;
3. **propagates through lineage** so the user can trace corruption through already-built edit chains and find byte-healthy instances on other drives for rehoming.

**Descendents of `Invalid` versions are expected and allowed.** The common scenario is discovering the fault *after* edits were made on the corrupted file (bit-rot or a metadata strip that wasn't visually striking). The flag enables **rehoming**, not tree pruning.

**Persistence shape** *(D-18)*:

- `MediaFileVersion.invalid` — existing boolean, persisted as `tinyint unsigned` in the current schema.
- `invalid_reason` — enum: `stripped / damaged / truncated / manual / other`. Detection source captured, **not** a separate classification bin. **Missing today** — AUD-03 Missing finding; closure = add column + `schema.sql` migration.
- `invalid_note` — TEXT, optional free-text for specifics. **Missing today** — AUD-03 Missing finding.

**Audit trail** *(D-19)*: `TrackingEntity`'s `upddate` / `updater` on the row is sufficient. No append-only `classification_decision` table. A later correction overwrites the prior finding on the row.

**Baseline inclusion** *(D-20)*: if a byte-healthy non-`Invalid` alternative exists anywhere in the `MediaFile` lineage across any drive, the `Invalid` version is **excluded** from the baseline. If no healthy alternative exists, the `Invalid` version **is** in the baseline, flag intact — principle: **avoid data loss ("no deprecation")**. The healthy-alternative search is a baseline precondition.

### Unknown

**`Unknown` is a persistent state**, never auto-collapsed into `Original` / `Descendent` under pressure. *(D-07)* The honest classification "I do not have enough evidence" must remain available at baseline time; the guarantee "no `Original` is ever lost" does not require every file be classified `Original`, it requires that no file with `Unknown` status is ever deleted and no file classified `Descendent-safe-to-dedup` is actually an `Original`.

**Partial lineage is acceptable:** `Original` required per `MediaFile`, **Leaf(s) ideally known** (plural — multiple Leaves per `MediaFile` are allowed and normal per *(D-07)*), middle ancestry may remain undecided. No DAG, no merge-from-both-branches operation — merging two diverged leaves = edit one leaf, produce a new child leaf. Standard strict parent-child. *(D-08)*

## Code Capability Audit

Each AUD-XX subsection uses a consistent template *(D-27)*: short prose "what this capability does in the current codebase, plainly" then `**Present:**` bullets (with `path:line` citations), then `**Missing:**` bullets (with closure hint + `D-NN` or CONCERNS.md entry name), then `**Broken:**` bullets (with `path:line` + failure mode). Evidence is citation-first *(D-28)*: `path:line` + one-line summary by default; 2–5 line code excerpts only where the behaviour cannot be summarised in one line. The `UI/Contoller/` package typo is preserved in every path citation.

### AUD-01: Hashing

Content-hashing in the current codebase produces three distinct MD5 values per media file — whole-file (`fullHash`), pixel/payload-only (`mediaHash`), and EXIF-segment-only (`exifHash`) — dispatched by format through `MediaFileHash.getHash(File)` and format-specific `readDigest` implementations (`JPGHash`, `TIFFHash`, `MP4Hash`). Two of the three values have persistence slots in the schema; one is computed but dropped on the floor. The identity is **distributed by design** across the existing schema, not collapsed into a single column. *(D-01, D-02)*

**Present:**
- Three-hash carrier `ImageDTO` exposes `mediaHash`, `exifHash`, `fullHash` as separate fields — `src/main/java/org/nyusziful/pictureorganizer/DTO/ImageDTO.java:11-13`.
- Whole-file MD5 (`fullHash`) computed via `DigestInputStream` on file content — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:144` (`MediaFileHash#compute`, `imageDTO.fullHash = processHash(md5Digest.digest());`).
- Pixel/payload MD5 (`mediaHash`) via per-type dispatch (`TIFF` / `JPG` / `MP4` → `readDigest`) — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:163-185` (`MediaFileHash#getDigest`).
- JPEG EXIF-segment MD5 (`exifHash`) computed inside `JPGHash.readDigest` — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:519` (`imageDTO.exifHash = MediaFileHash.processHash(digest);`, method head at `:481`).
- TIFF/RAW pixel-matrix MD5 via IFD `StripOffsets` / `TileOffsets` pointer walk — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:355` (`TIFFHash#readDigest` wrapper); pointer extraction at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:29-155` (`TIFFHash#getPointers`).
- MP4 `mdat` atom MD5 via box-walk over the byte buffer — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java:39-100` (`MP4Hash#readDigest`).
- `fullHash` persistence slot — `MediaFileVersion.filehash` column, annotated at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:23-24`.
- `mediaHash` persistence slot — `Image.odid` column with `@UniqueConstraint(columnNames = {"odid", "type"})` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:14-25` (column declaration at `:24`).
- Raw EXIF bytes persisted as a `byte[]` blob — `Image.orig_exif` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:60-61` — so `exifHash` could be derived from `orig_exif` without re-parsing.
- Import path wires `fullHash` + `mediaHash` correctly — `MediaFileInstanceService.readMediaFileInstance` computes the hashes via `MediaFileHash.getHash(filePath.toFile())` at `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:398`, constructs `Image(imageDTO.mediaHash, …)` at `:405`, and passes `imageDTO.fullHash` to `MediaFileVersion` via `MediaFileVersionService.createMediaFileVersion` at `:428`.
- CLI `HashToFile` writes both `mediaHash` and `exifHash` per file to a text file — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/HashToFile.java:19` — a parallel out-of-band provenance record (ties into the DB-durability risk surfaced in AUD-06).
- Hash-cache keyed on `(canonicalPath, lastModified, size)` so repeat reads do not re-hash unchanged files — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:75-120` (`MediaFileHash#keyFor` / `getHash` / `compute`).
- `EMPTYHASH` sentinel constant for files that fail to hash — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:26`.

**Missing:**
- `exifHash` is computed but never persisted. `exifHash` appears in only four call sites under `src/main/java`: `DTO/ImageDTO.java:12` (DTO field), `Service/Hash/JPGHash.java:519` (assignment), `Service/Hash/HashToFile.java:19` (CLI text-file dump), and `Service/Hash/VerifyHash.java:36` (CLI compare). None of these write to a DB column, and no entity carries an `exif_hash` column (verified against the canonical current schema `src/main/resources/SQL/EmplyTables20231217.sql`). Closure per **D-12**: add a persistence column on `Image` (or equivalent) populated from `ImageDTO.exifHash` at the same point where `odid` is written — the computed value already flows through `ImageDTO`, so the gap is a single write-path assignment + schema column + `persistence.xml` class registration if a new entity is introduced.
- No persisted `metaHash`. Per CONTEXT.md **D-01**, `metaHash` is listed alongside `exifHash` as "not currently persisted — real gap". Grep of `src/main/java` for `metaHash` returns zero matches. `DAL/Entity/MetaData.java` is commented-out dead code (the `@Entity` / `@Table` annotations are wrapped in `/* … */` at lines 6–9) — not a gap closure.
- Descendent-signal case not implemented per **D-12**: behaviour when `metaHash` changes but `Image.odid` (mediaHash) stays constant — the EXIF-rewrite-only signal for Descendent detection — is not branched on anywhere in `MediaFileInstanceService.readMediaFileInstance` (`src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:398-433`). Flag as Missing; closure is Phase 2 Strategy.
- `MediaFileVersion.equals` compares only `filehash + size` in the unsaved-version fallback branch — `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:101-106`. It does NOT respect the distributed identity (no traversal to `Image.odid` or to a future `exifHash` column). Two unsaved versions of different `MediaFile`s with coincident `filehash + size` return `equals == true`. Flagged by the author via `//TODO for broken files this might be not ok` at line 105 — see **Broken** below for the excerpt. Closure per **D-01** / **D-12**: equality must traverse to `Image.odid` and (once persisted) `exifHash`.

**Broken:**
- **CONCERNS.md § Known Bugs → `MediaFileVersion.equals may collide for broken files`** — `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:101-106`. For unsaved versions with `id == -1`, equality falls back to `filehash + size` only; two different `EMPTYHASH`-valued broken files of the same length return `equal`:

  ```java
  return getId() == other.getId()
      || ((getId() == -1 || other.getId() == -1)
          && (filehash != null && filehash.equals(other.filehash))
          && size == other.size);//TODO for broken files this might be not ok
  ```

  Cross-lists to AUD-03 (the distributed-identity equals contract becomes a schema concern once an `exifHash` column is added).

### AUD-02: EXIF

EXIF read/write in the current codebase goes through two code paths: `ExifReadWriteIMR` (in-process `metadata-extractor` — read-only) and `ExifReadWriteET` (ExifTool shell-out — read and write). Both are fronted by the `ExifService` facade. Reads populate a normalized `Meta` DTO; writes modify the source image file or create an XMP sidecar. For Descendent / Invalid detection, the value of this pipeline is that some EXIF fields are **trusted** (camera-written, rarely rewritten by downstream tools) and some are **likely-rewritten** (edited by viewers and OSes). Byte-identity — not timestamp-field agreement — remains the classification test. *(D-10)*

**Present:**
- Two read paths: in-process `metadata-extractor` via `ExifReadWriteIMR.readMeta` at `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:253-316`, and ExifTool shell via `ExifReadWriteET.exifTool` at `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:167-206`.
- Facade surface — `ExifService.readFileMeta / readMeta / getExif / createXmp / updateExif / addXmpHistoryEvent` at `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java:32-78`.
- Format dispatch in `ExifReadWriteIMR#readDrew` (`src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:351-384`) — JPG / TIFF / ARW / DNG / NEF / PNG / BMP / GIF / AVI / MOV / MP4 / HEIF; throws `ImageProcessingException("File format could not be determined")` on unknown extension at `:380`.
- Read fields extracted by `ExifReadWriteIMR#readFileMeta` (switch at `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:103-213`) include: `Model` / `tiff:Model` / `Device Model Name`, `xmpMM:InstanceID` / `xmpMM:DocumentID` / `xmpMM:OriginalDocumentID`, `Offset Time Original`, `Date/Time Original`, `Creation Time`, `exif:DateTimeOriginal`, `Image Quality`, `Duration in Seconds` / `Duration`, `Orientation`, `Image Description`, `Windows XP Title` / `Keywords` / `Windows XP Keywords`, `Make`, `Rating` / `xmp:Rating`, `Sequence Number` (Sony MakerNote `TAG_SEQUENCE_NUMBER`).
- Write fields (the freeze-set cross-reference for AUD-05, per **D-15**):
    - `ExifReadWriteET#updateExif` writes whatever ExifTool tag=value pairs a caller passes, with `-overwrite_original` — `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:154-158`. This is a **raw file-mutation write**.
    - `ExifReadWriteET#createXmp` shells `exiftool <file> -o <file>.xmp` — creates a sidecar; does NOT mutate the source image — at `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:140-145`. Not a freeze-set member.
    - `ExifService#addXmpHistoryEvent` routes to `XmpHistoryWriter.addEvent` — writes `xmpMM:History` into the file or the XMP sidecar — at `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java:71-78`. **File-mutation write on images without sidecars.**
    - The commented-out `RenameService#updateExif` body shows the designed capture-timestamp-writing flow — writes tags like `-DateTimeOriginal=…`, `-xmp:DateTimeOriginal=…`, `-Model=…`, `-Make=…` — at `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java:466-484` (with `addExif(ZonedDateTime)` building the values at `:457-462`). The orchestration is commented out; the **API surface at `ExifService.updateExif` is live** — any new caller could write capture-timestamp fields today.
- **Trusted read fields** (camera-written, rarely touched by downstream editors) per **D-13**: `Make`, `Model`, `Device Model Name` (`tiff:Model`), `Sequence Number` (MakerNote), `Image Quality`.
- **Likely-rewritten read fields** (reset / normalised by common editors, viewers, OSes): `Date/Time Original`, `exif:DateTimeOriginal`, `Creation Time`, `Offset Time Original`, `Rating`, `xmp:Rating`, `Keywords`, `Windows XP Keywords`, `Windows XP Title`, `Orientation` (commonly rewritten by viewers on rotate), filesystem `mtime`.
- Latent affordance for future `GOV-02` (unreachable inside `pictureorganizer.**` — per **D-25**):
    - `JPGHash.writeImageHash(File, String)` — writes a `porg:ImageHash` XMP property — at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:586-600`.
    - `JPGHash.readImageHash` / `hasImageHash` at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:569-577` and `:560-562`.
    - `JPGHash.writeXmpIntegrity` computes an 8-byte MD5 of the serialised XMP packet with the `XmpIntegrity` value zeroed, writes it back — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:620-646`.
    - `JPGHash.addBackupExif(File, boolean)` — carries `//TODO use it` on `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:112` — at `:113-162`. Cross-lists to CONCERNS.md § Missing Critical Features → `JPG backup-exif "use it" path`.

**Missing:**
- No caller inside `pictureorganizer.**` reaches `JPGHash.writeImageHash` / `writeXmpIntegrity` / `hasImageHash` / `readImageHash` / `addBackupExif`. Grep inside scope returns only self-references in `JPGHash.java` plus a commented-out invocation in `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/JPGMediaFileInstance.java:29-46` (wrapped in `/* … */`). **This is a Missing-in-code affordance for `GOV-02` per D-25 — it is NOT an M1 action item; M1 names the risk and defers remediation.**
- No capture-timestamp writeback inside the active `pictureorganizer.**` import pipeline — the `RenameService#compareDate` / `addExif(ZonedDateTime)` body at `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java:366-391` and `:457-462` sits inside the commented-out `fileToTableViewMediaFile` block at `:188-245`. The **capability** is live on `ExifService#updateExif`; the **orchestration** is dormant. Cross-reference to AUD-05 freeze set per D-15.
- No cross-validation consensus across timestamp fields. This is **by design** per **D-10** — do not recommend a consensus-recovery mechanism across GPS-timestamp / `SubSecTimeOriginal` / MakerNote timestamps. Note here for clarity; not a gap.

**Broken:**
- CONCERNS.md § Fragile Areas → `Exif write path ExifReadWriteIMR / ExifReadWriteET` — `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:27-28` carries chunk-size-100 TODO (`//TODO handle it!` at `:27`) plus the "single files have a different output format" comment at `:28`. `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:170` has `//TODO thmbnail meta should be separated` — cross-lists to CONCERNS.md § Missing Critical Features → `Hash thumbnail separation` (thumbnails inflate hashes).
- CONCERNS.md § Test Coverage Gaps → `Exif tests are prototypes` — `src/test/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadTest.java:101,117`; `src/test/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteTest.java:110,120,126,134,140,149`; `src/test/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifWriteTest.java:29`. Every test ends with `fail("The test case is a prototype.")` or `@Ignore`. Cross-lists to the zero-regression-coverage reality that lets the `ExifReadWriteET` chunk-size bug persist.

### AUD-03: Schema

The version-tree schema uses Hibernate single-table inheritance per media family (`MediaFile` / `MediaFileVersion` / `MediaFileInstance` / `Image` / `Media`, with subclass rows for JPG / RAW / Video discriminated on `file_type`). The current schema of record is `src/main/resources/SQL/EmplyTables20231217.sql` (MySQL 8.0.19 dump, 2023-12-17); runtime policy is `hibernate.hbm2ddl.auto=validate` (see `src/main/resources/META-INF/persistence.xml:44`), so every schema change must ship via a SQL migration script under `src/main/resources/SQL/`. The schema has enough structural capacity to carry the 4-bin classification, distributed three-hash identity (per D-01), and audit trail (per D-19), but is missing two columns required by D-18 and exhibits one entity-vs-DB unique-constraint drift that requires resolution.

**Present:**
- 4-bin classification capacity — `Original`: `MediaFile.originalVersion` FK at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFile.java:29-31` plus the convention that `MediaFileVersion.parent == null` marks originals via `isOriginal()` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:117-119`. `Descendent`: `MediaFileVersion.parent` self-referencing `@ManyToOne` `parent_id` at `:29-31`. `Invalid-or-ignore`: `MediaFileVersion.invalid` boolean column at `:52-53`, **persisted** as `tinyint unsigned` in `src/main/resources/SQL/EmplyTables20231217.sql:201`. `Unknown`: absence of `parent_id` + absence of a classification mark is de-facto `Unknown` — no dedicated column, consistent with **D-07** ("Unknown is a persistent state by virtue of not having claimed a classification").
- Audit trail via `TrackingEntity` `@MappedSuperclass` — `credate`, `creator`, `upddate`, `updater` populated by `@PrePersist` / `@PreUpdate` (see `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/TrackingEntity.java` and `EmplyTables20231217.sql:203-206`). Sufficient per **D-19** — no append-only `classification_decision` table.
- Three-hash identity persistence slots (per **D-01**) — `fullHash` → `MediaFileVersion.filehash` VARCHAR(32) at `EmplyTables20231217.sql:190` (entity `MediaFileVersion.java:23`); `mediaHash` → `Image.odid` VARCHAR(32) NOT NULL at `EmplyTables20231217.sql:59` (entity `Image.java:24-25`); `exifHash` → **see AUD-01 Missing** (column does not exist).
- Lineage mutation API — `MediaFileVersionService#setAsOriginal` / `setAsInvalid` / `setParent` at `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileVersionService.java:81-91`, delegating to `MediaFileVersionDAOImplHib.java:114-160`.
- Cycle-detection guard in `setParent` via `MediaFileVersion#isAncestor` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:217-224` (loop-body fix committed in `5c29453`).
- Schema migration policy: `hibernate.hbm2ddl.auto=validate` at `src/main/resources/META-INF/persistence.xml:44` — changes must ship via SQL scripts under `src/main/resources/SQL/`.
- `setParent` does **not** refuse to traverse `Invalid` nodes — by design per **D-17** / **D-21**. Descendents of `Invalid` versions are expected and allowed to enable rehoming.

**Missing:**
- **`invalid_reason` ENUM column does not exist** on `media_file_version` — per **D-18**, the column must be added with values `stripped / damaged / truncated / manual / other`. Verification: grep of `invalid_reason` across `src/main/` returns zero matches (no entity field, no SQL DDL, no persistence.xml reference). Closure per **D-18** / **D-21**: ship a new `src/main/resources/SQL/<date>-invalid-reason.sql` migration adding `invalid_reason` ENUM + an `@Enumerated(EnumType.STRING)` field on `MediaFileVersion`.
- **`invalid_note` TEXT column does not exist** on `media_file_version` — per **D-18**, optional free-text column for fault specifics ("MakerNote crash at offset 0x1F2A4", "bit-rot visible on render"). Same grep verification (zero matches in `src/main/`). Closure: same migration file, add `invalid_note TEXT` NULL column.
- **Image unique-constraint drift.** Entity annotation says `@UniqueConstraint(columnNames = {"odid", "type"})` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:14-17`. DB dump says `UNIQUE KEY ODID_UNIQUE (odid, type, valid)` at `src/main/resources/SQL/EmplyTables20231217.sql:86` — with `valid` as a third key column. Hibernate 6's `hbm2ddl.auto=validate` historically validates column presence and types only, not unique-key column composition, so the app starts without error despite the divergence. Consequence: **D-01**'s framing of the mediaHash identity key as `(odid, type)` is weaker than what the DB actually enforces. Cross-lists to the Open Questions section for authoritative resolution (Phase 2 Strategy direction: which form is correct — drop `valid` from the DB unique key, or add it to the entity annotation?).
- **Schema does not persist `exifHash`** (cross-ref AUD-01 Missing). Closure is tied to the exifHash persistence decision: add a column to `image` or introduce a new entity. Same migration file as `invalid_reason` / `invalid_note` would be natural.
- **No file-level provenance writeback path wired** per **D-25**. `JPGHash#writeImageHash` / `writeXmpIntegrity` / `hasImageHash` exist in `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` but no caller inside `pictureorganizer.**` reaches them. **Missing-in-code affordance for `GOV-02`, NOT an M1 action item** — the report names the gap and defers remediation to `GOV-*`. Detection sources for `invalid_reason` (e.g., `MakerNote` parsing crashes — see **AUD-08**) need a place to land, which is exactly what the missing enum column provides.

**Broken:**
- CONCERNS.md § Tech Debt → `Version tree — unfinished pieces`:
    - `FileSummaryDTO` context-menu stub — `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:226-233` — cross-lists to AUD-07 (the primary human-in-the-loop UX gap per **D-16**).
    - `specificVersions` populated only on root nodes — `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java#loadDirectoryVersions` (specifically the root-building vs child-building pass gap around `:119-177`).
    - Second parent-reconciliation pass lacks a `break` — `MediaGeneralDAOImplHib.java:214-228` (last-match-wins instead of first-match-wins; inconsistent with labelled `continue nodeLoop` pattern).
    - `@DiscriminatorValue("DEF")` on the base `MediaFileVersion` means rows with unrecognised `file_type` silently deserialise as plain `MediaFileVersion` — `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:12-17`. Loss of type-specific behaviour (EXIF backup, hash strategy) when data is malformed.
- CONCERNS.md § Known Bugs → `Foreign-key failure on media persist (logged in TODO)` — surface is `MediaFileInstanceService` persist flow + `MediaFileInstanceDAOImplHib`; probable cause is `Media` being persisted before its parent `MediaFileVersion` has an assigned id. Service-layer / schema-interaction broken.
- CONCERNS.md § Fragile Areas → `JPAConnection singleton + DBMode static switch` — `src/main/java/org/nyusziful/pictureorganizer/DAL/JPAConnection.java:14-73`. Static mode only affects the URL at lazy constructor time; post-instantiation `setMode` has no effect. Relevant to schema audits because it determines which DB the `validate` runs against (DEV vs PROD) — an inadvertent PROD connect at test time would surface the `(odid, type, valid)` drift differently than expected.

### AUD-04: Comparison

Comparison and duplicate-listing are surfaced across three wiring points in the current codebase. The 4-tab `comparePanel.fxml` (Pairs / Duplicates / Modified pic / Singles) is driven by `ComparePanelController`, which pairs files by `iID` / `dID` / `odID` embedded in V5 / V6 filenames (parsed by `FileNameFactory.getV`). The Duplicates tab's EXIF-level diff engine is `Duplicate#compareMeta`. Separately, `FolderSummaryDTO#compareWith` returns `MATCH (0)` / `DISTINCT (-1)` / `MIX (1)` based on set-overlap of `mediaFileVersionIds`, driving the per-directory Collision tree populated by `MediaGeneralDAOImplHib#loadDirectoryVersionStatus`. Lineage mutation at the folder level is fully wired via `SummaryController`'s `Set as Parent` context menu — **satisfying D-14's "UI lets human pick a leaf to edit and set parents manually"** at folder granularity. No merge-metadata surface exists, **which is correct per D-08** and should not be framed as a gap.

**Present:**
- 4-tab duplicate surface — `src/main/resources/fxml/comparePanel.fxml` (Pairs / Duplicates / Modified pic / Singles, declared as `Tab` children of a `TabPane` at lines 6, 9, 12, 15); populated by `ComparePanelController#initialize` at `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java:49-110`. Walks `fromFiles × toFiles` (the nested-stream block at `:61-81`), pairs by `iID` / `dID` / `odID` equality (parsed from filename via `FileNameFactory.getV` at `:45`), and routes leftovers into the `singles` bucket (`:57-58`, `:68-77` removals).
- Compare-input directories sourced from the global `CommonProperties` singleton — `commonProperties.getFromDir()` and `getToDir()` at `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java:51-53`. Directory pairs are local-filesystem-only (not drive-agnostic).
- EXIF-level duplicate diff — `Duplicate#compareMeta` at `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/Duplicate.java:97-142`. Reads both files via `ExifService.readMeta` at `:104-105`, filters an "unimportant" tag list at `:35-62` (covers Date/Time, Thumbnail Offset, File Size, File Name, xmpMM:InstanceID, Padding, Caption Digest, MicrosoftPhoto:Rating, etc.), builds a `footprint` list of differing tags, and special-cases `Sequence Number` divergence as `"Bracketing"` at `:117-121`.
- Per-row Metadata-conflict button on the Duplicates / Modified-pic table — `CompareTableViewController#initialize` builds a `buttonCol` whose cell-factory pops a 3-column TableView dialog (`Field` / `Left Value` / `Right Value`) on click, at `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/CompareTableViewController.java:44-117`. Dialog scaffolding (StackPane / Stage / 3 columns) is fully wired at `:61-103, 105-107`.
- Per-directory Collision tree — `SummaryController#initialize` populates a `TreeView<SummaryDTO>` where each `DirectorySummaryDTO` with `getIds("Collision")` non-empty is lazily expandable, at `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:73-94`. Children populated on first expand by calling `MediaFileGeneralService#loadDirectoryVersionStatus(Collection<Integer>)` (`:83`).
- Folder-vs-folder version compare — `FolderSummaryDTO#compareWith(FolderSummaryDTO)` returns `MATCH (0)` / `DISTINCT (-1)` / `MIX (1)` based on `mediaFileVersionIds` set-overlap, at `src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java:17-19, 61-69`. Constants `MATCH`/`DISTINCT`/`MIX` declared at `:17-19`; algorithm at `:65-69` calls `containsAll` both directions for MATCH, then `retainAll` to test for `DISTINCT` vs `MIX`. Used to populate the per-directory Collision query in `MediaGeneralDAOImplHib#loadDirectoryVersionStatus` at `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:46-70` (native SQL grouping `media_file_version` rows where `parent_id IS NULL` by `media_file_id` / `media_directory_id`, partitioning into `Collision` vs `NoCollision` buckets at `:61-65`).
- Leaf-edit lineage mutation at folder level — context-menu `Set as Parent` on `FolderSummaryDTO` at `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:193-227`. Walks sibling tree items, calls `mediaFileVersionService.setParent(child, parent, true)` at `:222` after an ambiguity check at `:198-201` (pops `JOptionPane` when more than one version of a file is in the folder). **Satisfies D-14** at folder granularity.
- Compare entry point — `MainController#handleCompareButtonAction` → `compare()` loads `/fxml/comparePanel.fxml` into the main `BorderPane.center`, at `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java:246-300` (handler at `:246-249`, FXML loader at `:290-300`).

**Missing:**
- **No `Invalid`-flag filtering in comparison views** per **D-22**. `FolderSummaryDTO#compareWith` (`src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java:61-69`) and `MediaGeneralDAOImplHib#loadDirectoryVersionStatus` (`src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:46-70`) treat `Invalid` and non-`Invalid` versions identically — the SQL at `:51` does not filter on `mfv.invalid`, and neither do the set operations on `mediaFileVersionIds`. To support the rehoming workflow (per **D-20** "healthy-alternative search as baseline precondition"), the comparison view needs to surface Invalid-lineage propagation and filter by the `invalid` flag. Closure = Phase 2 Strategy.
- **No cross-drive byte-healthy alternative view** per **D-22** / **D-23**. The UI must let the human find byte-equivalent-or-byte-healthy instances across drives to rehome to. Current surface: `ComparePanelController` works on a single directory pair on the local filesystem only — `commonProperties.getFromDir()` + `getToDir()` at `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java:51-53`, both `Path` objects on the running machine. No drive-agnostic "find this version on every drive" query exists in `MediaGeneralDAOImplHib`. Closure = Phase 2 Strategy.
- **`specificVersions` populated only on root nodes** (cross-lists from AUD-03 Broken). Child `VersionDTO` nodes' tooltip "New Files:" section is always empty — `VersionTreeCell#updateItem` at `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:255-258` calls `item.getSpecificVersions()` unconditionally on child nodes where it returns an empty set. Human-in-the-loop review of child version contents is therefore impoverished.
- **`ComparePanelController` hardcoded filename-first pair semantics** — matches at `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java:64-77` are built from filename-embedded `iID` / `dID` / `odID` parsed by `FileNameFactory.getV` at `:45`. Files not already renamed to V5 / V6 return `null` for these IDs and drop into the `singles` bucket by default (the null-guards at `:64`, `:70`, `:74` short-circuit before any hash- or `Image.odid`-based comparison). This is a filename-first approach, not a hash-first approach, and limits useful comparison to already-processed library subsets. Closure = Phase 2 Strategy (architectural limitation, not a one-line bug fix).
- **No merge-metadata surface** — **correctly absent per D-08 / D-14. This is a decision, not a gap.** Listed here for clarity only; any future temptation to add "merge metadata from both branches" must be resolved by editing one leaf to produce a new child leaf with fields copied from the other branch (standard strict parent-child).

**Broken:**
- CONCERNS.md § Tech Debt → `Version tree — unfinished pieces` → `Second parent-reconciliation pass lacks a break` — `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:214-228`. When multiple candidate parents match `childNode`, the inner loop never breaks after `childNode.setParent(parentNode)` at `:226`, so the **last** matching parent in `nodes` order wins instead of the first match — inconsistent with the labelled `continue nodeLoop` discipline used elsewhere in the same method (`:221`, `:223`). Cross-lists to AUD-03 / AUD-06.
- CONCERNS.md § Fragile Areas → `Version tree code paths in SummaryController and MediaGeneralDAOImplHib` — zero test coverage; the comparison algorithm relies on `HashSet.retainAll` on `Folder.equals` (folder-set intersection) at `src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java:65-69`; heavy reliance on filename-parsed IDs in the compare path (`ComparePanelController.java:45, :64-77`); single-threaded UI operation throughout.
- `CompareTableViewController#initialize` has commented-out `table.getItems().addAll(input.get(index).getConflicts().toArray())` at `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/CompareTableViewController.java:104`. Effect: the per-row "show conflicts" dialog opens an empty `TableView` — the columns and dialog window appear, but no conflict rows are ever inserted. Half-wired decision-support feature. Cross-lists to AUD-07 (human-in-the-loop decision surface incomplete).

### AUD-05: Rename & Writers

The rename / file-writing pipeline spans `Service/Rename/` (`RenameService`, `FileNameFactory`), `Service/ExifUtils/` (`ExifReadWriteET` for ExifTool shell writes, `ExifService` facade including XMP history writer), `Service/Hash/JPGHash` (JPEG-body rewrites including `writeImageHash` / `writeXmpIntegrity` / `addBackupExif` — all unreachable inside `pictureorganizer.**` per **D-25**), and `Service/MediaFileInstanceService` (the import-pipeline orchestrator that wraps `RenameService.write` and conditionally creates XMP sidecars). Per **D-15**, any code path that writes **any** EXIF or filesystem timestamp field is part of the classification-time writer-freeze set — including the external ExifTool process, not just in-process writers. Per **D-09**, the policy is not "avoid rewrites forever" but "no writer is live during classification"; legitimate post-capture edits produce `Descendent` versions.

**Present — writer-freeze-set members (every code path that mutates a file in the library):**

| # | Code path | File-mutation kind | Path:line anchor |
|---|-----------|--------------------|------------------|
| 1 | `RenameService#write(path, newPath, MOVE, overwrite)` | `Files.move` of main file + `.xmp` + `.bak` sidecars | `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java:61-90` (MOVE branch `:77-82`) |
| 2 | `RenameService#write(path, newPath, COPY, overwrite)` | `Files.copy` — new file at `newPath` (source preserved) | `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java:69-75` |
| 3 | `RenameService#validPath` | Creates directories | `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java:92-97` |
| 4 | `MediaFileInstanceService#renameMediaFileInstance` | Wraps `RenameService.write`; conditionally creates `.xmp` sidecar via `ExifService.createXmp` | `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:495-517` (specifically `:510`) |
| 5 | `ExifReadWriteET#updateExif(valuePairs, directory)` | Shells `exiftool -overwrite_original …` — **mutates image bytes** | `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:154-158` |
| 6 | `ExifReadWriteET#createXmp(file)` | Shells `exiftool <file> -o <file>.xmp` — **creates sidecar, does NOT mutate source** | `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:140-145` |
| 7 | `ExifService#addXmpHistoryEvent(file, ver, changes, previousImageHash)` | Routes to `XmpHistoryWriter.addEvent`; can mutate image file (XMP packet append) | `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java:71-78` |
| 8 | `JPGHash#addBackupExif(File, boolean)` | Rewrites JPEG as `.new`, `Files.move` original → `.bak`, `Files.move` `.new` → original. **File-mutation; two-step `Files.move` is NOT atomic.** | `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:113-162` (specifically `:150-152`; TODO at `:112`) |
| 9 | `JPGHash#writeImageHash(File, String hexHash)` | Rewrites JPEG XMP APP1 segment via `XmpAppSegment.rewriteWithXmpSegment` | `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:586-600` |
| 10 | `JPGHash#writeXmpIntegrity(File)` | Same rewrite path as #9 | `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:620-646` |
| 11 | `FileNameFactory#getFileName` | Name generator only — NOT a file-mutator. Listed for completeness as the input producer to #1 / #2. | `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/FileNameFactory.java:268-279` |
| 12 | `MainController.SyncTask` → `MediaFileInstanceService#syncFolder` | Body commented-out (`:156-223`); currently not a writer. | `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:155-224` |
| 13 | `MainController.ReorganizatorTask` → `reOrganizeFilesInSubFolders` | Body commented-out (`:235-296`); currently not a writer. | `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:233-298` |

**Capture-timestamp writers (freeze-set members by rule per D-15):**

`ExifReadWriteET#updateExif` (row 5 above) is the only live capture-timestamp writer inside `pictureorganizer.**`. It is callable via `ExifService#updateExif`; designed callers in the commented-out `RenameService#compareDate` at `:366-391` would pass tags like `-DateTimeOriginal=…` / `-xmp:DateTimeOriginal=…` / `-SubSecTimeOriginal=…` / `-CreateDate=…` generated by `addExif(ZonedDateTime)` at `:457-460`. Although the orchestration is commented out, **the API surface is live — any new caller could write capture-timestamp fields today**.

**Present — non-freeze affordances worth noting:**

- `JPGHash#writeImageHash` / `writeXmpIntegrity` / `hasImageHash` / `addBackupExif` exist but are unreachable inside `pictureorganizer.**` per **D-25**. Latent affordance for `GOV-02`; **NOT an M1 action item**.

**Missing:**
- **No classification-lock mechanism** that blocks writer-freeze-set members (rows #1–#10 above) during classification. Grep of `Lock` across `src/main/java` returns only JavaFX / Image-related matches — no `ClassificationLock` / `BaselineLock` / `WriterFreeze` service exists. Closure per **D-15**: Phase 2 Strategy must name a freeze mechanism that covers the external ExifTool shell process (not just in-process writers).
- **No atomic-write discipline** in `JPGHash#addBackupExif`. The sequence at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:150-152` is `Files.move` (original → `.bak`), then `Files.move` (`.new` → original). A crash between the two calls leaves the original-named file missing; only a `.bak` and a `.new` remain. No `FileChannel.force(true)` before the rename, no cross-volume atomicity check. Surface via CONCERNS.md Fragile Areas; do not attach a pitfall-number framing.
- **No provenance update discipline for tool-driven rewrites.** An ExifTool `-overwrite_original` invocation (row #5) produces a new whole-file MD5, but DB hashes are not updated in the same transaction — the DB's `MediaFileVersion.filehash` would be wrong after the rewrite and would only be corrected on the next scan. Closure = Phase 2 Strategy.
- **DB-only provenance baseline-durability risk** per **D-24** / **D-25** — listed here for cross-reference to AUD-06; M1 names the risk and does not remediate. The broader surface includes classification state, `invalid_reason` / `invalid_note` (once added per AUD-03), lineage parent links, and `TrackingEntity` audit fields.

**Broken:**
- CONCERNS.md § Fragile Areas → `Exif write path ExifReadWriteIMR / ExifReadWriteET` — mixed in-process + shell-out; chunk-size 100 caveat at `ExifReadWriteET.java:27-28`; test-prototype-only coverage.
- CONCERNS.md § Missing Critical Features → `JPG backup-exif "use it" path` — `JPGHash#addBackupExif` has `//TODO use it` on `:112`; the function exists, non-atomic `Files.move` included, but is unreached inside scope.
- CONCERNS.md § Missing Critical Features → `New-version creation on exif backup` — `JPGMediaFileInstance#addExifbackup` body commented out with `//TODO this should be a new Version` at `:29-37`.
- CONCERNS.md § Missing Critical Features → `Re-organise existing files in subfolders` — `MediaFileInstanceService#reOrganizeFilesInSubFolders` body commented at `:235-296` with `//TODO this is missing`.

### AUD-06: Scale Blockers

Known scale blockers against the eventual ~100k-file / few-TB scan. This subsection cross-references specific items from `.planning/codebase/CONCERNS.md` by name (per Phase 1 Success Criterion 5), and flags the subset that must land before any library-wide scan is attempted. DB-only provenance is listed alongside the scale items as a pre-baseline-trust durability risk per **D-24** / **D-25** — acknowledged, NOT remediated in M1.

**Present — scale blockers in the current codebase (CONCERNS.md cross-references):**

1. **`EAGER fetch` on `MediaFileVersion` relations** — CONCERNS.md § Performance Bottlenecks → `EAGER fetch on MediaFileVersion relations`. Three `FetchType.EAGER` associations on `MediaFileVersion`: `parent` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:29-31`, `mediaFile` at `:33-35`, `media` (`@OneToMany`) at `:55-56`. Plus `MediaFileInstance` has `folder` / `mediaFile` / `mediaFileVersion` all EAGER at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileInstance.java:26-44`, and `MediaFile#mainMediaFile` EAGER at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFile.java:19-21`. Combined N+1 amplifier on tree walks.
2. **`CRUDDAOImpHib` commit-per-call** — CONCERNS.md § Performance Bottlenecks → `Per-entity transaction commit / close on every DAO call`. Every `getById` / `persist` / `merge` / `delete` commits + closes the `EntityManager` unless `batch=true` is passed. Anchors: `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/CRUDDAOImpHib.java:30-52` (getAll), `:61-81` (getById), `:120-138` (persist), `:146-167` (merge), `:190-209` (delete). A 100k-file scan with per-file DAO calls = 100k transactions; at ~10 ms each that is 17 minutes of pure transaction overhead before any useful work.
3. **`c3p0.unreturnedConnectionTimeout=2`** (seconds) — CONCERNS.md § Performance Bottlenecks → `c3p0.unreturnedConnectionTimeout=2 (seconds)`. Any operation holding a connection longer than 2 s loses it with a stack-trace dump. Anchor: `src/main/resources/c3p0.properties:3`, paired with `debugUnreturnedConnectionStackTraces=true` at `:2`. Hashing a 4K RAW file takes longer than 2 s routinely; ExifTool chunked writes take much longer.
4. **Hibernate DEBUG/TRACE logging** — CONCERNS.md § Performance Bottlenecks → `Hibernate SQL logging left at DEBUG/TRACE`. Anchor: `src/main/resources/log4j2.xml:22-40`. Specifically: `org.hibernate.SQL` at `debug`, `org.hibernate.orm.jdbc.bind` at `trace`, `org.hibernate.stat` at `trace`, `org.hibernate.SQL_SLOW` at `trace`, `org.hibernate.cache` at `trace`, `com.mchange` at `DEBUG`. Every parameter bind is written to stdout and to the rolling `logAllfile.log`. Disk-space and serialization cost at 100k-file scale.
5. **O(n²) `loadDirectoryVersions`** — CONCERNS.md § Performance Bottlenecks → `MediaGeneralDAOImplHib.loadDirectoryVersions is O(n²) over folders and versions`. Anchors: `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:72-116` (`loadDirectoryVersionStatus` pairwise `folders[i] × folders[j]` compare via `FolderSummaryDTO.compareWith`); `:119-232` (`loadDirectoryVersions` three-pass nested loops over `versionToParent`).

**Additional scale items (CONCERNS.md Scaling Limits + research — cite via CONCERNS.md only, not by pitfall number):**

6. **In-memory directory scan** — CONCERNS.md § Scaling Limits → `In-memory directory scan`. `MediaFileInstanceService#reOrganizeFilesInSubFolders` uses `Files.find(path, Integer.MAX_VALUE, …)` into a `HashSet<Path>` (designed approach in the commented body at `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:242-244`). At multi-TB NAS scale, blows heap.
7. **Single global `EntityManager` per singleton** — CONCERNS.md § Scaling Limits → `Single global EntityManager per singleton`. `src/main/java/org/nyusziful/pictureorganizer/DAL/JPAConnection.java:66-74` reuses a single EM across tasks; multi-threaded access races.
8. **`TIFFHash#getPointers` single-piece branch** — `int bufferSize = Integer.MAX_VALUE; byte chunk[] = new byte[bufferSize];` at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:95-107`. Allocates ~2 GB just to digest a typical ~30 MB RAW. The multi-piece branch at `:108-151` uses a 4 KB chunk correctly.
9. **`ProgressLeakingTask` single-threaded** — CONCERNS.md § Scaling Limits. No resume checkpoint, no parallel-drive option. Anchor: `src/main/java/org/nyusziful/pictureorganizer/UI/ProgressLeakingTask.java`.

**Baseline durability (DB-only provenance) per D-24 / D-25:**

- Listed alongside the scale items as a pre-baseline-trust risk; **acknowledged, NOT remediated in M1**. If the MySQL DB is lost, the baseline loses not just hash values but classification state, `Invalid` flags (and their `invalid_reason` / `invalid_note` once added per AUD-03), lineage parent links, and `TrackingEntity` audit fields. Anchors: credentials hardcoded at `src/main/resources/META-INF/persistence.xml:32-33` (`picture` / `picture`), no backup layer in code, `hbm2ddl.auto=validate` does not protect content. Closure is tagged `GOV-*`, deferred per STR-05. Phase 2 Executive Summary names DB durability as part of the baseline-trust surface.

**Missing:**
- **No pre-baseline dry-run benchmark.** No 1%-sample / 1k-file trial-run tooling exists to extrapolate scan rate. Surface as Open Question under Phase 2 Strategy, not as a direct guard.
- **No resumable checkpointing** in import / hash / scan tasks. A multi-day hash pass has no resume point; a mid-pass crash or disconnect loses position. Closure = Phase 2 Strategy scale-prep phase.

**Broken:**
- No Broken findings beyond the CONCERNS.md cross-references above. The scale items ARE the broken state; no separate in-code bug to add under this subsection.

**Must-land-before-any-library-wide-scan subset (per ROADMAP.md Phase 1 Success Criterion 5):**

- **Blocking (must land first):** #2 `CRUDDAOImpHib` commit-per-call, #3 `c3p0.unreturnedConnectionTimeout=2`, #8 `TIFFHash` 2 GB allocation (silent OOM on a subset of RAWs). These fail the scan outright.
- **Serious but survivable:** #1 `EAGER fetch` on `MediaFileVersion`, #5 O(n²) `loadDirectoryVersions`. Degrade throughput 10–100× but the scan completes.
- **Log noise / forensics cost:** #4 `Hibernate DEBUG`/TRACE — survivable at the cost of disk space.
- **Architectural, longer horizon:** #6 in-memory directory scan, #7 single `EntityManager`, #9 single-threaded `ProgressLeakingTask` — closure in a separate phase; not blocking the first scan if scan is kept single-threaded.

### AUD-07: UI & Workflow

Human-in-the-loop workflow in the current codebase centres on `SummaryController`, which renders a Collision tree (directories where one `MediaFile` has more than one non-merged version) and a Version tree (parent-child edges from `MediaFileVersion.parent_id`) via JavaFX `TreeView`. Decision actions are attached as context menus on the `DirectorySummaryDTO` / `FolderSummaryDTO` / `FileSummaryDTO` tree cells. As of commit `5c29453`, the folder-level actions (`Set as original` / `Set as invalid` / `Set as Parent`) are fully wired and cycle-guarded. The file-level actions are stubs — the explicit M1-scope UX gap per **D-16**. Audit trail for every decision lives on `TrackingEntity` (`upddate` / `updater` on the row), which is sufficient per **D-19** — no append-only decision table is needed.

Per Landmine 1 / CONVENTIONS.md, the `UI/Contoller/` package typo is preserved in every citation below.

**Present:**
- Collision tree surfaces directories where one `MediaFile` has more than one non-merged version — `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:73-94`; populated by `MediaGeneralDAOImplHib#loadDirectoryVersionStatus` at `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:46-70`.
- Version tree renders parent/child edges computed from `MediaFileVersion.parent_id` — `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:119-133` (`updateVTree` + `addVTreeLevel`).
- Folder-level decision actions fully wired (post commit `5c29453`):
    - `Copy path to clipboard` — `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:164-173`.
    - `Set as original` — `:178-184` → `MediaFileVersionService#setAsOriginal(version, true)`.
    - `Set as invalid` — `:186-192` → `setAsInvalid(version, true)`.
    - `Set as Parent` — `:193-227` with ambiguity `JOptionPane.showMessageDialog` at `:199-200` when more than one version of a file exists in the folder.
- Cycle-detection guard in `setParent` — `MediaFileVersion#isAncestor` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:217-224` (loop-body fix in `5c29453` — the previous infinite loop is resolved).
- Recorded audit trail for every row — `TrackingEntity` `upddate` / `updater` per **D-19**. Sufficient; no append-only `classification_decision` table needed.
- Progress indicator — `MainController#initialize` binds `progressIndicator.progressProperty()` bidirectionally to `Progress.getInstance().getProgressProperty()` at `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java:106-107`.

**Missing:**
- **`FileSummaryDTO` context-menu handlers missing — the locked M1-scope UX gap per D-16.** At `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:226-233`, the `FileSummaryDTO` branch adds three `MenuItem`s (`"Set as original"`, `"Set as invalid"`, `"Set parent"`) WITHOUT any `setOnAction` handlers; a fallback `contextMenu.setOnAction` pops a debug `JOptionPane.showMessageDialog("Works on " + ids)` at `:232-234`. Clicking a file-level action does nothing useful. Closure per **D-23(a)**: wire real handlers mirroring the folder-level handlers at `:178-192`; add file-level version-set handling.
- **No "trace lineage from this Invalid node" view** per **D-23(b)**. The Version tree renders the forest but has no `Invalid`-filtering affordance — a user cannot walk from an `Invalid` node through its descendents to find byte-healthy ancestors / siblings. Closure = Phase 2 Strategy.
- **No "find byte-healthy alternatives across drives" cross-reference view** per **D-23(c)**. Cross-drive search is not implemented anywhere — grep `drive` under `Service/` shows no cross-drive lineage query (`DriveService` resolves a single local drive only). Closure = Phase 2 Strategy (may depend on AUD-04 comparison-view extension).
- **No decision-fatigue management for the `Unknown` queue.** Per **D-07**, `Unknown` is an acceptable persistent state; nevertheless, a clustering UI (group by camera + date; surface genuinely ambiguous ones as single items) would reduce grind at library scale. Surface via CONCERNS.md / Phase 2 Strategy; do NOT frame as a guard against an advisory-only pitfall.
- **No recorded reason for `setAsOriginal` / `setAsInvalid` / `setParent` decisions beyond `upddate` / `updater`.** Per **D-19** this is **by decision, not a gap** — note here for clarity; do NOT frame as Missing.

**Broken:**
- CONCERNS.md § Tech Debt → `Version tree — unfinished pieces`:
    - `FileSummaryDTO` stub (same anchor as Missing item above — `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:226-233`).
    - `specificVersions` populated only on root nodes — `VersionTreeCell#updateItem` at `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:255-258` calls `item.getSpecificVersions()` on child nodes where it returns empty, so tooltip "New Files:" section is always empty on non-root nodes. Degrades review quality; cross-lists to AUD-03 / AUD-04.
    - Second parent-reconciliation pass lacks a `break` — `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:214-228`. Affects which parent is selected when multiple candidates exist — user sees last-match-wins behaviour that is inconsistent with the first-match-wins pattern used elsewhere.
    - Debug scaffolding — `MediaGeneralDAOImplHib#main` at `:241-244` runs `loadDirectoryVersions(12)` against DEV DB; `WHATSNOW` scratchpad committed at repo root with captured Hibernate DEBUG/TRACE output. Both artefacts should go away once the feature is trusted.

Note on commit messages: per project memory, terse commit messages on the version-tree feature (`b6bc686 "no clue"`, `93caa14 "…setting parent for Versions is missing"`) reflect the author's memory gap while integrating stale local changes — not a quality judgment on the diffs themselves. `b6bc686` in particular is the commit that took the version tree from roots-only to end-to-end navigable and fixed a real `getOrDefault` bug. Do not read these messages as "effectively unreviewed"; read CONCERNS.md § `Version tree — unfinished pieces` for the actual open items.

### AUD-08: Integrity & Parsing

Integrity-check and file-parsing code in the current codebase live alongside the hashing pipeline (`Service/Hash/`). `JPGHash#checkIntegrity` walks JPEG segments and validates contiguity (each segment's `startAddress` matches the previous segment's end, total length matches file length). `TIFFHash#readIFDirectory` walks TIFF/RAW IFD structures with a whitelist of recognised SubIFD tag IDs. `MP4Hash#readDigest` walks MP4 atoms to find and digest the `mdat` payload. Unknown formats fail at `ExifReadWriteIMR#readDrew` with `ImageProcessingException("File format could not be determined")`. Per **D-17**, the three failure modes — stripped metadata, damaged metadata, truncation — are **detection sources for one `MediaFileVersion.invalid` flag**, with the source captured via the `invalid_reason` enum per **D-18** (missing today — see AUD-03). They are NOT three separate classification bins.

**Present:**
- JPEG integrity check — `JPGHash#checkIntegrity` walks segments and validates `addressFromPrevious == segment.getStartAddress()` plus total length matches file length — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:88-105`.
- JPEG segment scanner — `JPGHash#scan(BufferedInputStream, JPEGMediaFileStruct)` tolerates padding 0x00 bytes at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:420-423`; detects bad bytestuffing at `:380-382`; emits warnings on strange markers.
- TIFF/RAW IFD walker — `TIFFHash#readIFDirectory` recursive, with a whitelist of known SubIFD tag IDs at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:216-234`: 330 SubIFD, 34665 Exif IFD, 34853 GPS, **37500 MakerNote** (see Broken), 37724 Photoshop DocumentData, 40965 InteropOffset, 50740 MakerNote (variant), 50828 DNG OriginalRaw, 50933 ProfileIFD.
- TIFF pixel-matrix hash — `TIFFHash#getPointers` hashes stripe + tile image data via `StripOffsets` / `TileOffsets` at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:29-155`.
- MP4 `mdat` walker — `MP4Hash#readDigest` handles `largesize` + until-EOF conventions at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java:58-66`.
- Format dispatcher — `ExifReadWriteIMR#readDrew` throws `ImageProcessingException("File format could not be determined")` on unknown extension at `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:380`. Surfaces unparseable files as errors; a caller can map this to `invalid_reason = other` or `manual` once **D-18**'s enum column exists.

**Missing:**
- **No integrity-check wired to `MediaFileVersion.invalid`.** Grep of `checkIntegrity` inside `pictureorganizer.**` returns only self-references in `JPGHash.java` (`:74` commented-out call site, `:88-93` definitions, `:150` `addBackupExif` post-write check). No caller in `MediaFileInstanceService#readMediaFileInstance` (`src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:368-375`) gates the `invalid` flag on `checkIntegrity`'s return value. Closure = Phase 2 Strategy (hook into the import pipeline, or into a verify pass).
- **No `invalid_reason` auto-population** even where detection sources exist (stripped metadata = EXIF parse empty; damaged metadata = `JPGHash#checkIntegrity` returns `false`; truncated = reader hits EOF early — e.g. `MP4Hash#readDigest` "File ended unexpectedly" at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java:72,78`). Blocked on AUD-03 — the column does not exist yet. Once the column lands per **D-18**, the detection sources listed above become natural feeders for `stripped / damaged / truncated / other`.
- **No equivalent integrity check for TIFF/RAW/MP4.** `JPGHash#checkIntegrity` is JPEG-specific; no `TIFFHash#checkIntegrity` / `MP4Hash#checkIntegrity` exists (grep confirmed). TIFF/RAW integrity would require IFD-link validation + stripe/tile-offset bounds-check; MP4 integrity would require atom-tree validation + `mdat` size bounds. Closure = Phase 2 Strategy.

**Broken:**
- **CONCERNS.md § Fragile Areas → `TIFFHash with "kills it" TODO on MakerNote`** — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:224-225`:

  ```
  //TODO kills it
  if (ifdTag.tagId == 37500 ) recognizedSubDirs.add(ifdTag); //MakerNote
  ```

  When MakerNote (tag 37500) is added to `recognizedSubDirs`, the subsequent `readSubDirectories(recognizedSubDirs, …)` recursion dispatches into the MakerNote structure, which has non-standard offset semantics (vendor-specific, often positional-offset-encoded relative to the MakerNote start rather than the TIFF header). The recursion blows up — a `NoSuchElementException` or analogous parse error — producing **false-`Invalid` classification on legitimate camera output** (ARW / NEF / CR2 from makers whose MakerNote format does not match standard TIFF SubIFD semantics). Per **D-17**, this is retained as the primary AUD-08 code defect (citation form: `path:line` + TODO, never "per Pitfall N"). Closure direction for Phase 2 Strategy: detect MakerNote specially; skip the recursion or implement a vendor-aware parser; at minimum, do NOT flip the row's `invalid` flag on MakerNote parse failure — that would feed `invalid_reason` per **D-18** with a false `damaged` source.
- `TIFFHash` also carries debug scaffolding — `System.out.println("!!!!!!!!!!" + ifdTag.count + " " + ifdTag.offset);` at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:236` for tag 50972 (RawImageDigest). Log noise, not a correctness bug.
- CONCERNS.md § Test Coverage Gaps → `Hash tests do not cover the TIFF MakerNote edge case` — `src/test/java/org/nyusziful/pictureorganizer/Service/Hash/HashTest.java` / `JPGHashTest.java`. No regression coverage; explains why the MakerNote crash has survived.

## Open Questions

Items this phase could not resolve from sources alone, or items the owner locked as future work. Phase 2 Strategy addresses the still-live ones under **STR-05**.

1. *"Which hash does `MediaFileVersion.filehash` currently hold — `fullHash`, `mediaHash`, or `exifHash`?"* → **Resolved by Phase 1 research:** `fullHash`. Verified by reading `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java` at `readMediaFileInstance` — `imageDTO.fullHash` is the value passed to `MediaFileVersionService.createMediaFileVersion` (around `:428`), populating the `filehash` column on `MediaFileVersion`. Phase 2 may close this question immediately; it is listed here per the REQUIREMENTS.md STR-05 wording.

2. *"Is the mediaHash identity key authoritative as `(odid, type)` or as `(odid, type, valid)`?"* → **Open.** Entity annotation at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:14-17` says `@UniqueConstraint(columnNames = {"odid", "type"})`. DB dump at `src/main/resources/SQL/EmplyTables20231217.sql:86` says `UNIQUE KEY ODID_UNIQUE (odid, type, valid)` — with `valid` as a third key column. Hibernate 6's `hbm2ddl.auto=validate` does not catch this drift (validates column presence and types only). **D-01** framed mediaHash identity as `(odid, type)`, but the DB currently enforces `(odid, type, valid)`. Cross-ref AUD-03 Missing. Resolution direction is a Phase 2 Strategy item — drop `valid` from the DB unique key, or add it to the entity annotation and adjust the D-01 framing.

3. *"Is the sibling package `org.nyusziful.Main.*` (containing `ImportService`, `FolderWatchService`, `HashChecker`) intentionally outside the baseline-backup scope — a `GOV-*` prototype kept separate — or is it an accidental scope escape?"* → **Open.** Research confirmed that `org.nyusziful.Main.ImportService.java:127-130` wires `JPGHash.addBackupExif` + `JPGHash.writeImageHash` + `JPGHash.writeXmpIntegrity`, and `FolderWatchService.java:145` calls `JPGHash.hasImageHash`. These are the only live callers of the JPG writeback APIs that AUD-02 / AUD-05 flagged as unreachable inside `pictureorganizer.**`. Phase Boundary declared `pictureorganizer.**` as M1 scope, which keeps `org.nyusziful.Main.*` out — but if that scope is wrong, AUD-05's writer-freeze set is currently incomplete (D-15 surface extends into the sibling package). Owner confirmation required.

4. *"Does any pre-Milestone-1 backup exist that could serve as an independent provenance reference in the event of DB loss during or after baseline?"* → **Open per D-25 / STR-05.** The DB is the sole source of classification state, `invalid` flags, lineage parent links, and `TrackingEntity` audit fields (per AUD-06 DB-durability cross-reference). If the DB is lost without an independent reference, the baseline loses its provenance. Any cold / offline / un-synced backup predating the tool's first run has epistemic value as an independent-substrate witness; any working-copy backup touched by this tool is the same substrate as the DB it mirrors.

5. *"When should the Pitfalls 8–14 walkthrough resume?"* → **Deferred per D-11 / CONTEXT.md Open Threads.** Pitfalls 8 (in-place rewriting), 9 (perceptual hashing as lineage evidence), 10 (scale failures at 100k), 11 ("verified backup" without re-hashing), 12 ("Unknown" as permanent), 13 (no audit of human decisions), 14 (trust-the-substrate) remain in `.planning/research/PITFALLS.md` § Pending Owner Review as researcher hypotheses — advisory-only, NOT locked guards. Phase 2 Strategy can proceed with advisory-only routing (CONCERNS.md citations or Open Question flags where concrete concerns overlap); the owner may schedule the walkthrough when convenient. Not an M1 blocker.

6. *"Is the `RenameService#getName` `Optional::get` at `:149` an NPE risk in scope for M1 reporting?"* → **Open (minor).** `mediaFileVersion.getMedia().stream().findFirst().get()` at `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java:149` will NPE if a version has no `Media` row. Not a baseline-backup-path defect (rename operates post-classification, and a version without media would not reach rename), but worth flagging. Phase 2 Strategy can absorb or defer.

7. *"Are Garmin FIT-tagged media present in the library?"* → **Open per STR-05.** `fit.jar` is bundled at `src/main/resources/fit.jar` (Garmin FIT SDK 2.0.20.16, system-scope per `pom.xml`) but grep of `src/main/java` returns no `import com.garmin` — the SDK is available but unused in production code. Future data-state audit item.

8. *"What is the source-camera / source-device inventory of the real library?"* → **Open per v2 DATA-02.** Feeds per-device trust tiers (CLS-02 device-class exceptions). Not M1 scope.

Additional items may be appended above by AUD plans 03–10 if their execution surfaces new unresolved questions; none are expected per research's "Missing" catalogs, but the subsection is the single canonical home for them.

### Future-Milestone Categories (out of scope for Milestone 1)

Per ROADMAP success criterion #5 and PROJECT.md / REQUIREMENTS.md v2 catalogs, the Milestone 1 report names the v2 future-milestone categories so the roadmap reflects the full vision without committing to it. None of the categories below are M1 deliverables; they are listed here so a fresh reader sees the closure path beyond M1.

- **`DATA-*` — One-shot data-state audit of the real ~100k-file library (out of M1 scope).** Measures what the code-and-strategy review of M1 cannot: how many files already have a hash recorded, how many have parseable EXIF, how many fall into each candidate classification bin (`DATA-01`); the source-camera / source-device inventory from EXIF across the library, grounding the per-device trust-tier work (`DATA-02`); the drive / backup-location inventory with per-drive counts and overlap estimates (`DATA-03`).

- **`EXEC-*` — Baseline execution (out of M1 scope).** The actual run of the baseline-backup workflow: hashing + three-way integrity pipeline implemented end-to-end (`EXEC-01`); classification engine populating the 4 bins with an audit trail (`EXEC-02`); human-review UI for surfacing ambiguous lineage decisions with recorded reasoning (`EXEC-03`); in-band `porg:ImageHash` writeback wiring the existing `JPGHash#writeImageHash` into the classification path (`EXEC-04`); two-phase independent-drive verification before any dedup is eligible (`EXEC-05`); dedup based on verified instances (`EXEC-06`). Phase 2's Strategy section covers the prep work; the actual baseline-execution implementation is v2.

- **`GOV-*` — Self-governance and watching (explicitly deferred per PROJECT.md / REQUIREMENTS.md).** Folder-watcher service wired to capture filesystem changes after baseline (`GOV-01`, partial implementation exists in sibling package `org.nyusziful.Main.*` per Open Question #3); EXIF written back into the JPG body so provenance survives DB loss (`GOV-02`, latent affordance via `JPGHash#writeImageHash` / `writeXmpIntegrity` / `addBackupExif`); full content MD5 appended after the JPEG EOI marker (`GOV-03`, post-EOI MD5 trailer scheme deferred per recent commit notes per PROJECT.md). The `GOV-*` family closes the DB-only-durability risk noted in AUD-06 and Pitfall 5 — but the closure itself is post-baseline.

These three categories are referenced by the Strategy section above only via `[v2]` tags on individual recommendations; no M1 work is committed to any of them. The owner may renumber or split these into proposed M2.x phases when reviewing this report — this subsection is the bridge.

<!-- PHASE-2-STRATEGY-INSERTION-POINT -->
<!-- Phase 2 writes the Strategy section here, below Open Questions.    -->
<!-- Phase 1 MUST NOT write below this marker.                          -->

## Strategy

### Pitfall 10 / AUD-06 Reassessment

Phase 1's `AUD-06: Scale Blockers` subsection (lines 240-276 of the Phase-1-locked content above) populated the canonical `CONCERNS.md` items uncritically against the researcher's original Pitfall 10 framing. Verifying each item against the actual code (per **D-31**) produced a different verdict for several. This subsection records the upgrade / demote / reject for each, with the source-code anchor that drove the decision. AUD-06 itself stays as the Phase-1 historical finding (**D-26** append-only); this subsection is the reconciled view that downstream `scale-prep` recommendations cite as their sequencing anchor (per **D-32**, Pitfall 10 as reframed here is the **only** walked pitfall available as a strategy guard — Pitfalls 8, 9, 12, 13, 14 remain advisory-only per **D-11**; **Pitfall 11 was rejected per D-30**).

| Item | Original AUD-06 framing | After verification | Verdict | Verifying anchor |
|------|-------------------------|--------------------|---------|------------------|
| EAGER fetch on `MediaFileVersion` / `MediaFileInstance` / `MediaFile` | Blocker — N+1 on version-tree walks | Confirmed real; switch to LAZY + JOIN FETCH on hot import/scan paths before any library-wide scan | **Upgrade (locked rule 1)** | Entity `@OneToMany` / `@ManyToOne` annotations in `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java`, `MediaFile.java`, `MediaFileInstance.java` (per AUD-06 #2) |
| Hibernate DEBUG/TRACE logging during scans | Logging-noise blocker | Confirmed real; turn DEBUG/TRACE down for scan runs | **Upgrade (locked rule 2)** | `src/main/resources/log4j2.xml:22-40` |
| Per-call commit on every `CRUDDAOImpHib` method | Blocker — 100k transactions | Escape hatch already exists: `batch=true` parameter on every CRUD method (`:30-209`); root-cause closure is "import path uses `batch=true`" | **Demote** (rule reformulated as transactional-boundary discipline, locked rule 3) | `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/CRUDDAOImpHib.java:30-209` |
| `c3p0.unreturnedConnectionTimeout=2 s` | Blocker — drops connections during long ops | Symptom-fix; root cause is holding a connection during filesystem I/O | **Subsume into rule 3** (transactional-boundary discipline: EM released before file I/O; `batch=true` for clusters of DB calls only; never bracket a hash computation inside a `batch=true` window) | Same anchor (`CRUDDAOImpHib.java:30-209` + service-layer transaction usage) |
| `loadDirectoryVersions` O(n²) over folder pairs | Blocker — quadratic at full directory count | Per-MediaDirectory scope (`WHERE mf.media_directory_id = (:id)` — bounded by versions in ONE MediaDirectory, not library-wide); 3-pass nested loops at `:180-228` are bounded by realistic copy counts per directory | **Reject** | `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:120` |
| `reOrganizeFilesInSubFolders` heap exhaustion | Blocker — heap exhaustion on full library | Body commented out at `:235-296`; method is scoped to user-selected subtree, not library-wide | **Demote to footnote** | `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:235-296` |
| `TIFFHash` 2 GB single-piece branch allocation | Blocker — OOM on RAW > 2 GB | No real-world RAW reaches 2 GB pixel matrix; ~50–100 MP cameras allocate ~88–175 MB max for the single-piece branch | **Demote to memory-waste footnote** | `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:90-107` (`bufferSize = Integer.MAX_VALUE`) |
| Lack of resumable-scan checkpoint | Blocker — multi-day scan with no resume | Re-runnable idempotent scan already implemented: `(drive, path) + size + mtime` guard short-circuits the hash recompute on already-imported untouched files; re-walking all folders every run catches new/changed via mtime/size delta. **Future scan/import code MUST NOT replace this with a literal checkpoint-file or a "skip already-scanned folder" shortcut.** | **Upgrade (locked rule 5 — preservation rule)** | `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:369-394` |
| Pre-scan dry-run sample | (Not in original AUD-06) | Pre-scan 1% sample dry-run at ~1k files measures rate before committing to a multi-day scan | **Upgrade (locked rule 4)** | New rule (operational discipline; no existing code anchor) |

**Citation policy reminder for downstream Strategy subsections (per D-32):**

- Pitfall 10 (as reframed in the table above — the **5 locked rules**: EAGER → LAZY + JOIN FETCH, log-level discipline, transactional-boundary discipline, pre-scan 1 % sample, idempotent re-runnable scan preservation) is the only walked-pitfall citation Strategy recommendations may use as a guard.
- Pitfalls 8, 9, 12, 13, 14 remain advisory-only per Phase-1 **D-11** — must NOT be cited as locked guards in any Strategy recommendation.
- **Pitfall 11 was rejected (D-30)** — the multi-drive "two-phase independent-drive verification before dedup" framing does not apply to this project's locally-aggregated single-substrate model. Bit-rot detection over time lives inside v2 `EXEC-*` internal sequencing if/when implemented, not as a Phase-2 Strategy ordering anchor. Recommendations MUST NOT cite Pitfall 11 as an ordering anchor or guard.
- Where a recommendation has no walked-pitfall guard, it cites a `CONCERNS.md` entry name + a Phase-1 **D-NN** decision as the guard reference instead (**D-32** fallback).
- Pitfall 5 (DB-only single-point-of-failure) is locked but its closure is `GOV-*` deferred per **D-24** / **D-25** — Strategy may name it once but does not gate any M1 work on it.

**Note on AUD-06 in the report:** Phase 1's AUD-06 section above is the historical Phase-1 finding and is preserved unchanged per **D-26**. This Reassessment is the reconciled view; readers see both, with this subsection naming what survived as a locked rule and what was demoted or rejected, and why.

**Phase-category sequence (STR-02 ordering anchor):**

```
scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]
```

Each category subsection below opens with a `**Depends on:**` / `**Unblocks:**` prose line; intra-category recommendation order respects the dependency arrows annotated within. `dedup` is `[v2]` and depends on classification + lineage closure plus the deferred `GOV-*` provenance work — it is listed in its natural position by Plan 02-03 but tagged out-of-M1.

### scale-prep

**Depends on:** (none — entry point) | **Unblocks:** hashing, every downstream category that involves a library-wide scan

These recommendations are the must-land-before-library-wide-scan subset (per D-31 reframing of Pitfall 10). Without them, a 100k-file scan either does not complete or completes with silent corruption of the import path's transactional state.

#### Switch `MediaFileVersion` / `MediaFileInstance` / `MediaFile` EAGER fetches to LAZY + JOIN FETCH on hot scan paths

**Closes:** AUD-06 #1 → EAGER fetch on `MediaFileVersion` triggers N+1 queries for parent + mediaFile + media collection on every version-tree walk

**Closure direction:** Change `@OneToMany` and `@ManyToOne` annotations on `MediaFileVersion`, `MediaFileInstance`, `MediaFile` from `EAGER` to `LAZY`, then explicitly `JOIN FETCH` the relations the import/scan code paths need. Hot paths (the import service's per-file walk and the comparison view's directory load) are the targets; UI paths that already touch the version tree retain `JOIN FETCH` to preserve current behaviour.

**Implementation hints:**
- Audit `DAL/Entity/MediaFileVersion.java`, `MediaFile.java`, `MediaFileInstance.java` for current `fetch = FetchType.EAGER` usage — flip to `LAZY` and add `JOIN FETCH` clauses in HQL queries that need the relation eagerly
- Hot-path callers to update first: `MediaFileInstanceService#readMediaFileInstance` (the `:368-394` re-runnable scan guard), `MediaGeneralDAOImplHib#loadDirectoryVersions` (per-MediaDirectory scope; bounded set, but still benefits from explicit fetch)
- Test coverage: existing comparison-view tests (if any) catch regressions; add a smoke query that walks 100 versions to confirm no N+1 in logs

**Category:** scale-prep
**Guard:** Pitfall 10 (rule 1 from Reassessment)
**Effort:** M
**Risk:** Switching to LAZY without auditing every consumer can throw `LazyInitializationException` outside the EM session — the JOIN FETCH placements in callers must land in the same change set, and any uncovered consumer surfaces immediately as a runtime error rather than silent N+1.

#### Lower Hibernate DEBUG/TRACE logging during scan runs

**Closes:** AUD-06 #4 → Hibernate DEBUG/TRACE logging produces 100k+ log lines per scan, burning disk + CPU

**Closure direction:** Update `src/main/resources/log4j2.xml:22-40` to set Hibernate categories to `INFO` (or `WARN`) for scan-task lifecycle scope; restore `DEBUG` only when explicitly requested via a scan-debug profile.

**Implementation hints:**
- Edit `log4j2.xml` under `<Loggers>`: targeted categories are `org.hibernate.SQL`, `org.hibernate.type`, `org.hibernate.orm.jdbc.bind`, `org.hibernate.cache`
- Provide a dev-only override file (e.g., `log4j2-debug.xml`) so the developer can flip back to DEBUG without editing the production resource
- Verify by running a small import (50 files) and confirming the Hibernate log lines drop from per-statement to per-transaction granularity

**Category:** scale-prep
**Guard:** Pitfall 10 (rule 2 from Reassessment)
**Effort:** S
**Risk:** Lowering Hibernate logging too aggressively (e.g., to `ERROR`) hides legitimate constraint-violation diagnostics; the change set should keep `WARN` for `org.hibernate.engine.jdbc.spi.SqlExceptionHelper` so genuine SQL errors still surface during scan.

#### Default `batch=true` on import/scan paths and enforce transactional-boundary discipline

**Closes:** AUD-06 #2 → `CRUDDAOImpHib` per-call commit creates one transaction per file at 100k scale; AUD-06 #6 → `c3p0.unreturnedConnectionTimeout=2 s` drops connections during long ops (subsumed)

**Closure direction:** The `batch=true` parameter already exists on every `CRUDDAOImpHib` CRUD method. The closure is to (1) ensure import/scan callers always pass `batch=true` for the cluster of DB calls inside their unit-of-work, and (2) enforce the discipline that no DB connection is held while filesystem I/O (hashing, EXIF read, file move) runs. The `c3p0.unreturnedConnectionTimeout=2 s` setting then becomes irrelevant — connections are released before any operation that takes longer than 2 s.

**Implementation hints:**
- Audit `Service/MediaFileInstanceService` and `Service/Hash/MediaFileHash` callers — the pattern is "open EM, do DB work, close EM, then run hash; reopen EM, do DB updates, close EM". Never bracket the hash itself inside `batch=true`.
- Codify in a service-layer pattern (e.g., a `BatchedScanUnit` helper) so the discipline is enforced by structure, not by individual-caller carefulness
- Existing `batch=true` parameter sites (`CRUDDAOImpHib.java:30-209`) need no API change — only callers update

**Category:** scale-prep
**Guard:** Pitfall 10 (rule 3 from Reassessment)
**Effort:** M
**Risk:** Migrating callers to `batch=true` without auditing inner control flow can trap the EM session lifecycle; if a hash failure mid-batch leaves the EM open, the next file's DB call inherits a stale or aborted transaction. The audit must verify every batch boundary has `try/finally` EM cleanup.

#### Pre-scan 1% sample dry-run as operational discipline

**Closes:** New operational rule (no Phase-1 Missing bullet — emerges from D-31 rule 4)

**Closure direction:** Before committing to a multi-day library-wide scan, run an explicit dry-run pass on a ~1k-file sample (1% of ~100k) and measure the realized rate (files/sec, transactions/sec, peak heap, peak connection use). Extrapolate honestly to the full library. If the extrapolation predicts > 24 h or > 80% heap pressure, the scan does not proceed until the upstream rules (1–3) are validated against the bottleneck the dry-run surfaced.

**Implementation hints:**
- Make the dry-run a first-class scan mode (e.g., `--sample 1%` flag on the import task) rather than a manual ad-hoc script
- Persist dry-run timing into a small `scan_telemetry` table (or a log file with a structured format) so successive dry-runs are comparable
- Use a deterministic 1% sampling strategy (e.g., every 100th `MediaFile` ordered by ID) so reruns hit the same files

**Category:** scale-prep
**Guard:** Pitfall 10 (rule 4 from Reassessment)
**Effort:** S
**Risk:** A 1% sample biased toward small files (e.g., the first 1k files in import order are mobile JPEGs, not RAWs) under-predicts the time the heavy-RAW tail of the library will take. The sampling strategy must include at least one explicit RAW-heavy directory in the sample set.

#### Preserve the `(drive, path) + size + mtime` idempotent-scan guard

**Closes:** AUD-06 #5 → reframed in Reassessment from "no resumable checkpoint" to "preservation rule for the existing idempotent re-runnable scan"

**Closure direction:** Codify as an architectural decision record (ADR) — and as a code-comment at `MediaFileInstanceService.java:369-394` — that future scan/import code MUST NOT replace the `(drive, path) + size + mtime` short-circuit with a literal checkpoint-file or "I scanned this folder already, skip it" shortcut. The existing guard is the resumability mechanism; new/changed files surface via mtime+size delta on every walk; already-imported untouched files are a fast skip.

**Implementation hints:**
- Add a code-comment block immediately above the guard at `MediaFileInstanceService.java:369` referencing "Preservation rule per Phase-2 Strategy / D-31 rule 5; do not replace with literal checkpoint"
- Add a one-paragraph ADR under `.planning/decisions/` (or wherever the project keeps ADRs) capturing the rationale
- No code change to the guard itself

**Category:** scale-prep
**Guard:** Pitfall 10 (rule 5 from Reassessment)
**Effort:** S
**Risk:** Without the explicit preservation rule and code comment, a future refactor optimising "scan only changed folders" can silently drop the new-file detection path — the very symptom Pitfall 10 rule 5 was reframed to prevent. The ADR + comment is the documentation guard against well-intentioned regression.

### hashing

**Depends on:** scale-prep | **Unblocks:** integrity, classification

These recommendations close the AUD-01 hashing-pipeline gaps so the three-hash distributed identity (`fullHash` → `MediaFileVersion.filehash`, `mediaHash` → `Image.odid`, `exifHash` → new column) is correctly persisted before classification logic relies on it. They run after `scale-prep` because the migration + populate-from-blob job is itself a library-wide pass that benefits from the EAGER→LAZY + transactional-discipline rules being in place.

#### Add `exifHash` persistence column on `MediaFileVersion`

**Closes:** AUD-01 Missing → no persisted `exifHash` despite `Image.orig_exif` blob being present (D-12)

**Closure direction:** Add `exifHash` (e.g., `BINARY(16)` or `CHAR(32)` depending on schema convention) to `MediaFileVersion` via a new `src/main/resources/SQL/<date>-add-exifhash.sql` migration. Update the `MediaFileVersion` entity. Populate values from existing `Image.orig_exif` blobs in a one-shot backfill job that runs after the column exists.

**Implementation hints:**
- Migration file naming: follow the `EmplyTables20231217.sql` date pattern; choose the next dated filename
- Compute `exifHash = md5(orig_exif_bytes)` from the existing blob; document the algorithm choice (MD5 to match `fullHash`/`mediaHash` per D-01) inline in the migration commentary
- Backfill job: a one-shot service-layer task that walks `MediaFileVersion` rows where `exifHash IS NULL` and `Image.orig_exif IS NOT NULL` — wrap in `batch=true` per scale-prep rule 3

**Category:** hashing
**Guard:** D-12 + CONCERNS.md § Schema (no walked-pitfall guard applies — D-32 fallback)
**Effort:** M
**Risk:** Schema migration + backfill on the production library has a transactional window where rows have NULL `exifHash` mid-backfill. Classification logic that consumes `exifHash` must defensively handle NULL (treat as "not yet computed", not as "no EXIF") until the backfill completes; readiness signal = `count(*) WHERE exifHash IS NULL AND Image.orig_exif IS NOT NULL = 0`.

#### Fix `MediaFileVersion.equals` to respect distributed three-hash identity

**Closes:** AUD-01 Broken → `MediaFileVersion.equals` only compares `filehash + size`, collision-risk on two genuinely different files with same MD5+size

**Closure direction:** Update `MediaFileVersion.equals` (and its companion `hashCode`) so equality respects the distributed three-hash identity per D-01: at minimum include `Image.odid` (mediaHash) once the version is wired through, and include `exifHash` after that column lands. The current `filehash + size`-only contract is logically wrong (D-01 says identity is distributed across three slots) and exposes the dedup path to silent collision merges.

**Implementation hints:**
- Code anchor: `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java` — current `equals` body identified in 01-03-SUMMARY.md
- Sequencing: depends on `exifHash` column existing (the prior recommendation); until then, equals can include only `filehash + size + Image.odid`. Add a TODO comment referencing the three-hash extension.
- Update any HashSet/Map usages of `MediaFileVersion` keys — the hashCode change invalidates pre-existing key buckets (in-memory caches need rebuild on rollout)

**Category:** hashing
**Guard:** D-01 + CONCERNS.md § entity-equality (D-32 fallback — no walked pitfall applies)
**Effort:** M
**Risk:** Changing equals/hashCode on a JPA entity touches every collection that ever held `MediaFileVersion` instances; existing in-memory caches keyed by the old contract become stale. The change set must clear or rebuild any process-lifetime caches and verify by running the comparison-view smoke test before declaring the fix done.

#### Persist `exifHash` on import path

**Closes:** AUD-01 Missing extension → `exifHash` is computable but not persisted on the import path; recomputing from blob each scan is wasteful

**Closure direction:** Update `MediaFileInstanceService#readMediaFileInstance` (around `:428` per 01-03-SUMMARY.md, the same site that already populates `filehash` from `imageDTO.fullHash`) so the import path also computes and persists `exifHash` directly into the new column instead of leaving it NULL for the backfill job to fill later.

**Implementation hints:**
- Compute `exifHash = md5(orig_exif_bytes)` at the same step that populates `Image.orig_exif`; the blob is already in memory at that point
- Wire into the existing `MediaFileVersionService#createMediaFileVersion` call site
- After this lands, the one-shot backfill from the prior recommendation only needs to handle the historical rows imported before this code change

**Category:** hashing
**Guard:** D-12 + CONCERNS.md § Performance Bottlenecks (D-32 fallback)
**Effort:** S
**Risk:** Computing `exifHash` mid-import adds milliseconds per file; if MD5 of the EXIF blob is computed on the wrong byte slice (e.g., before normalization), historical and new rows hash differently for the same logical EXIF content. The backfill and import paths must use byte-identical computation — best route is to share the same helper method.

#### Codify the three-hash slot mapping in import/rehash code

**Closes:** AUD-01 cross-cutting → no single comment/contract documents which slot each hash lives on, so future writers can regress

**Closure direction:** Add a single canonical comment block (or a small docstring on a `HashSlots` interface/utility class) that documents the three-hash slot mapping per D-01/D-02:
- `fullHash` → `MediaFileVersion.filehash` (whole-file MD5)
- `mediaHash` → `Image.odid` (pixel/payload MD5; reached via `MediaFileVersion → Media → Image`)
- `exifHash` → `MediaFileVersion.exifHash` (raw EXIF blob MD5)

Reference this from every hash-write site so future code reviews catch slot misuse.

**Implementation hints:**
- Best location: a small `org.nyusziful.pictureorganizer.Service.Hash.HashSlots` interface (or static utility) with javadoc spelling out the contract
- Cross-reference from `MediaFileInstanceService#readMediaFileInstance`, `MediaFileVersionService#createMediaFileVersion`, and `MediaFileHash` entry points
- No behavioural change — purely documentary, but documentary anchored in code so PR review surfaces violations

**Category:** hashing
**Guard:** D-01/D-02 + CONCERNS.md § Hashing (D-32 fallback)
**Effort:** S
**Risk:** A documentation-only artifact decays if not enforced — without at least a unit-test or a build-step assertion that the canonical slots are wired, the docstring becomes stale-truth. Pair the docstring with at least one assertion test covering all three slots round-trip.

### integrity

**Depends on:** hashing | **Unblocks:** classification

These recommendations wire the existing integrity-detection code paths (`JPGHash#checkIntegrity` and TIFF parsing) to the `MediaFileVersion.invalid` flag and its forthcoming `invalid_reason` enum, so a fault detected during scan becomes a persisted finding that classification can route to rehoming. Runs after `hashing` because `invalid_reason` ENUM (whose migration lands in `classification`) is closer in dependency, but the integrity wiring itself can be staged: detect first, then plug into the new column.

#### Wire `JPGHash#checkIntegrity` failures to set `invalid` + `invalid_reason ∈ {damaged, truncated}`

**Closes:** AUD-08 Missing → integrity-check exists but is not wired to flip the `invalid` flag with a detection-source reason

**Closure direction:** When `JPGHash#checkIntegrity` returns failure, the import/scan code path sets `MediaFileVersion.invalid = true` and populates `invalid_reason` with the detected source: `damaged` for a checksum/structure failure, `truncated` for premature EOF. The wiring lives in the import service layer, not inside `JPGHash` (which stays a pure detector).

**Implementation hints:**
- Anchor: the integrity-check call site in `Service/MediaFileInstanceService` (current behaviour discards or logs the failure; new behaviour persists it)
- Distinguish damaged-vs-truncated via the failure mode `JPGHash#checkIntegrity` reports — extend its return type if needed (e.g., enum result instead of boolean)
- Depends on the `invalid_reason` ENUM column existing — sequencing flag in `Depends on:` field below

**Category:** integrity
**Guard:** D-17 + CONCERNS.md § Integrity (D-32 fallback; D-17 is the Invalid-as-fault-finding decision)
**Effort:** M
**Risk:** A misclassified detection-source (e.g., truncated file flagged `damaged` because the checksum failure and EOF look similar at the call site) makes the rehoming workflow look at the wrong row set when filtering for re-acquisition candidates. The damaged-vs-truncated distinction must come from a structural marker, not a heuristic.
**Depends on:** classification § Add `invalid_reason` ENUM column

#### Fix `TIFFHash` MakerNote false-Invalid at `:224-225`

**Closes:** AUD-08 Broken → TIFFHash MakerNote parse failure currently flips `invalid = true` on legitimate camera output (D-18; the MakerNote contains vendor-specific positional offsets that the generic TIFF walker cannot follow)

**Closure direction:** Detect MakerNote tags specifically in the TIFF traversal at `TIFFHash.java:224-225` and either skip recursion into the MakerNote subdirectory or use a vendor-aware parser if present. Crucially, do NOT flip `invalid = true` on MakerNote parse failure — that is a known-vendor-quirk, not a damaged-file signal. Reserve `invalid` for actual structural damage (truncation, malformed IFD chains).

**Implementation hints:**
- Anchor: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:224-225` (the existing `//TODO kills it` MakerNote branch per 01-10-SUMMARY.md)
- Implementation choice: simplest is to detect the MakerNote tag (0x927C in EXIF, vendor-specific layouts) and skip its inner offset chain; a more thorough route is to plug in `metadata-extractor` or a similar vendor-aware library, but that's an additional dependency
- Add a regression test fixture: a known-good RAW with a MakerNote that currently false-Invalids (camera body inventory at AUD-02 Open Question feeds this — Sony ARW or Canon CR2 are typical reproducers)

**Category:** integrity
**Guard:** D-18 + CONCERNS.md § TIFFHash (D-32 fallback)
**Effort:** M
**Risk:** Skipping the MakerNote subdirectory entirely loses any vendor-specific provenance signal that lives there (e.g., camera serial number on some Canon bodies); the closure path should preserve the read of the top-level MakerNote tag length (so its presence is detectable) even when its inner chain is not traversed.

#### Stripped-EXIF detection path → `invalid_reason = stripped` auto-population

**Closes:** AUD-08 Missing → no auto-population of `invalid_reason` when EXIF is absent or stripped (D-17/D-18 require detection-source capture)

**Closure direction:** When `ExifReadWriteIMR` / `ExifReadWriteET` returns "no EXIF" or "EXIF was clearly stripped" (e.g., the file has APP1 segments but no `Exif\0\0` payload, or only minimal `ImageWidth`/`ImageHeight` with no capture-timestamp signature), set `invalid_reason = stripped`. This preserves the detection source so a later rehoming pass can find byte-healthy alternatives whose EXIF is intact.

**Implementation hints:**
- Anchor: the EXIF read call site in the import service path
- Heuristic for "stripped": EXIF blob is missing, or present but does not contain `DateTimeOriginal` / `Make` / `Model` / camera-serial signature — depend on the EXIF read result rather than file-content scanning
- Sequencing: depends on the `invalid_reason` ENUM column landing (Plan 02-03 / classification category)

**Category:** integrity
**Guard:** D-17/D-18 + CONCERNS.md § EXIF (D-32 fallback)
**Effort:** S
**Risk:** A heuristic for "stripped" that is too aggressive (flags legitimate scans as stripped because scanners often write minimal EXIF) creates false-Invalids on the scan-source population. The detection rule must explicitly exclude scanner output — see CLS-02 device-class exception list and D-06 scanner classification.
**Depends on:** classification § Add `invalid_reason` ENUM column

### lineage

**Depends on:** classification | **Unblocks:** UI

These recommendations wire the lineage-traversal contracts that classification depends on for rehoming and audit trail. They run after `classification` because the `invalid_reason` enum (used by Invalid propagation) and the `(odid, type, valid)` resolution (used by lineage queries) land there; lineage's own additions are the cross-drive view, the Invalid-propagation walk, and the Set-as-Parent evidence stamp.

#### Wire Set-as-Parent UI evidence into `TrackingEntity` audit stamp

**Closes:** AUD-07 Missing (lineage subset) → Set-as-Parent action records who/when via `TrackingEntity.upddate`/`updater`, but does NOT record the evidence basis (visual match, hash match, pHash candidate)

**Closure direction:** Extend the Set-as-Parent UI action so the user's selection from a known evidence-source list (visual, hash, pHash, manual override, other) is persisted into a small `evidence` field on the audit stamp — either as a free-text `invalid_note`-style column or as part of `TrackingEntity.updater` (encode as `<user>:<evidence-code>` if no schema change is acceptable). Per D-19, no append-only audit table; the on-row stamp is sufficient.

**Implementation hints:**
- UI anchor: the Set-as-Parent context-menu handler in `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java` (typo preserved per 01-09-SUMMARY.md)
- Schema choice: prefer a new lightweight `parent_evidence` ENUM column on `MediaFileVersion` over overloading `updater` — clearer for queries and forward-compatible
- Pre-fill the evidence dropdown from UI context so the default choice (e.g., "hash" when the user clicked Set-as-Parent on a hash-collision pair) requires no clicks

**Category:** lineage
**Guard:** D-19 + CONCERNS.md § UI/Contoller (D-32 fallback)
**Effort:** M
**Risk:** Adding a `parent_evidence` ENUM creates a third Phase-2-derived schema migration (alongside `invalid_reason` and `exifHash`); if the migrations are not ordered consistently in the SQL directory, a fresh-DB bootstrap may apply them out of dependency order. Migration filenames must be date-ordered to match application order.
**Depends on:** classification § Add `invalid_reason` ENUM column

#### Propagate `Invalid` flag through descendants per D-17

**Closes:** AUD-04 Missing → no Invalid-filter view, no lineage-trace view; D-17 requires Invalid to propagate so rehoming can find byte-healthy alternatives

**Closure direction:** Codify in the lineage-traversal service that when a `MediaFileVersion` has `invalid = true`, the rehoming search walks downstream descendants and surfaces them as candidates for review (the user may rehome the descendant from a byte-healthy ancestor on another drive). This is a service-layer rule, not a schema rule — `Invalid` already propagates by lineage parent links.

**Implementation hints:**
- Anchor: the lineage-walk service used by Comparison and Summary views (`MediaFile` parent-link traversal)
- Add a new query / view "show all `Invalid` versions and their descendants" — feeds the Comparison UI's Invalid-filter view (closes AUD-04 Missing)
- Cross-drive view (next recommendation) consumes this query's output

**Category:** lineage
**Guard:** D-17 + CONCERNS.md § Comparison (D-32 fallback)
**Effort:** M
**Risk:** Walking downstream descendants of every `Invalid` version on a 100k-file library can be expensive if the lineage trees are deep; the query must be bounded (e.g., depth-limited, or one-shot per user-selected `Invalid` row rather than batch over all `Invalid` rows). Without bounding, the rehoming view becomes a scan trigger.

#### Cross-drive byte-healthy alternative view

**Closes:** AUD-04 Missing → no view shows whether ANY drive holds a byte-healthy non-Invalid copy of an `Invalid` version's `MediaFile` (D-20 baseline-inclusion precondition)

**Closure direction:** Add a Comparison-view query that, for any selected `Invalid` `MediaFileVersion`, lists every `MediaFileInstance` on every drive whose `MediaFileVersion` is in the same `MediaFile`'s lineage AND has `invalid = false`. The result feeds the rehoming workflow: if such an instance exists, the `Invalid` version is excluded from baseline; if none, the `Invalid` version is included flag-intact.

**Implementation hints:**
- Anchor: extend `DriveService` (currently local-drive-only per 01-09-SUMMARY.md) to query across all known drives in the DB, not just the currently-mounted one
- UI placement: a "Find healthy alternative" button on the Invalid-filter view (lineage recommendation #2 above)
- Query shape: join `MediaFileInstance × MediaFileVersion × MediaFile` filtered by `invalid = false` and same `MediaFile.id` as the selected `Invalid` row

**Category:** lineage
**Guard:** D-20 + CONCERNS.md § DriveService (D-32 fallback)
**Effort:** M
**Risk:** Cross-drive queries return rows whose physical drives are not currently mounted; the UI must distinguish "alternative exists in DB but drive not mounted" from "alternative does not exist". The query must include `Drive.mountState` (or equivalent) so the rehoming workflow knows whether to wait for mount or declare no alternative.

#### `RenameService` `Optional::get` defensive guard at `:149`

**Closes:** Open Question #6 → `RenameService#getName` `Optional::get` at `:149` will NPE if a version has no `Media` row

**Closure direction:** Replace `Optional::get` with `orElseThrow(() -> new IllegalStateException("..."))` (or skip the rename for media-less versions, depending on the rename semantics) at `RenameService.java:149`. Minor defensive guard; not a baseline-backup-path defect (rename runs post-classification, and a media-less version would not reach rename), but worth landing as a small cleanup.

**Implementation hints:**
- Anchor: `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java:149`
- Replacement form: `mediaFileVersion.getMedia().stream().findFirst().orElseThrow(() -> new IllegalStateException("RenameService cannot rename a version with no Media row: id=" + mediaFileVersion.getId()))`
- No test required beyond compile-checks; the path is defensive

**Category:** lineage
**Guard:** D-23 + CONCERNS.md § RenameService (D-32 fallback)
**Effort:** S
**Risk:** Throwing on the empty case may surface a previously-silent failure mode (a media-less version reaches rename for the first time and now crashes the rename task). The error message must include the version ID so the user can manually clean up the offending row rather than the rename task aborting opaquely.

### classification

**Depends on:** integrity | **Unblocks:** lineage, UI

These recommendations close the schema-layer gaps that classification needs to operate (Invalid-fault detection-source columns, unique-key drift resolution, the WriterFreeze contract). Runs after `integrity` because the integrity subsection's recommendations reference the `invalid_reason` ENUM that this category creates — but the actual sequencing in implementation is "classification's migrations land first, then integrity's wiring code consumes them". The dependency arrow points classification→integrity in code-application order, but in dependency-of-recommendation order, integrity recommendations declare `Depends on: classification § Add invalid_reason ENUM column`. The arrow line at the top of the Strategy section preserves the human-readable order; per-recommendation `Depends on:` fields capture the actual code-landing sequence.

#### Add `invalid_reason` ENUM column on `MediaFileVersion`

**Closes:** AUD-03 Missing → no detection-source column for the existing `invalid` boolean (D-18: enum values `stripped / damaged / truncated / manual / other`)

**Closure direction:** New SQL migration adds `invalid_reason` ENUM column to `MediaFileVersion` table. Backfill rule: existing rows with `invalid = true` get `invalid_reason = 'manual'` (the safe default — preserves the prior fault-source as user-set rather than auto-detected); existing rows with `invalid = false` get `invalid_reason = NULL`. Update the `MediaFileVersion` JPA entity to map the new column.

**Implementation hints:**
- Migration file naming: follow the `EmplyTables20231217.sql` date pattern; new dated file under `src/main/resources/SQL/`
- ENUM values exactly: `'stripped', 'damaged', 'truncated', 'manual', 'other'` (D-18 — verbatim)
- JPA mapping: `@Enumerated(EnumType.STRING)` to keep the column human-readable in the DB (avoid ordinal-coupling; if the enum order changes later, ordinal mapping silently corrupts data)
- Update `persistence.xml` if it lists entity columns explicitly

**Category:** classification
**Guard:** D-18 + CONCERNS.md § Schema (D-32 fallback)
**Effort:** M
**Risk:** Existing `invalid = true` rows backfill to `invalid_reason = 'manual'` if not migrated explicitly, losing prior fault-source distinctions. The migration must include the explicit backfill clause; without it, the new column comes up NULL on rows that should have a value, and the integrity-detection recommendations (Plan 02-02's wiring) will need to retroactively populate them based on heuristics rather than from preserved evidence.

#### Add `invalid_note` TEXT column on `MediaFileVersion`

**Closes:** AUD-03 Missing → no free-text column for fault-source specifics (D-18: `invalid_note` for "MakerNote crash at offset 0x1F2A4", "bit-rot visible on render", etc.)

**Closure direction:** New SQL migration adds `invalid_note` TEXT (or VARCHAR(1024) — choose based on schema-convention preference) column. Default NULL. Populated by the integrity-detection wiring (Plan 02-02 integrity § Wire `JPGHash#checkIntegrity`...) and by manual UI input.

**Implementation hints:**
- Bundle this migration with the `invalid_reason` migration into a single SQL file — they are companion columns added at the same time per D-18
- No backfill needed; NULL is the correct value for legacy rows
- JPA mapping: simple `@Column` with `length = 1024`

**Category:** classification
**Guard:** D-18 + CONCERNS.md § Schema (D-32 fallback)
**Effort:** S
**Risk:** Free-text columns invite inconsistent population (every detection site writes a different format); the integrity-detection wiring should write structured strings (e.g., always `<detector>:<error_code>:<context>`) rather than ad-hoc prose, so the column remains queryable for telemetry without being rigidly typed.
**Depends on:** classification § Add `invalid_reason` ENUM column

#### Resolve `(odid, type)` vs `(odid, type, valid)` unique-key drift on `Image`

**Closes:** AUD-03 Broken / Open Question #2 → entity `@UniqueConstraint(columnNames = {"odid", "type"})` at `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:14-17` disagrees with DB `UNIQUE KEY ODID_UNIQUE (odid, type, valid)` at `src/main/resources/SQL/EmplyTables20231217.sql:86`

**Closure direction:** Decide which side is authoritative per D-01 (the framing is "mediaHash identity = `(odid, type)`", which suggests the DB should drop `valid` from the unique key — but that decision belongs to the owner). Strategy recommendation lists both options and recommends the owner pick:
- **Option A (drop `valid` from DB):** new SQL migration drops the `ODID_UNIQUE` index and re-creates it as `UNIQUE KEY ODID_UNIQUE (odid, type)`. Aligns DB to entity and to D-01.
- **Option B (add `valid` to entity):** update `Image.java:14-17` to `@UniqueConstraint(columnNames = {"odid", "type", "valid"})`. Aligns entity to DB; reframes D-01 as "mediaHash identity is `(odid, type, valid)`".

Hibernate 6's `hbm2ddl.auto=validate` does not catch this drift (validates column presence and types only), so the discrepancy was silently in production.

**Implementation hints:**
- This recommendation is itself a `checkpoint:decision` candidate for the owner — until the choice is made, the recommendation captures the gap and its two options
- Default suggestion (per Phase-1 D-01 framing): Option A (DB aligns to entity = `(odid, type)`)
- Either option is a one-file SQL migration or a one-file entity-annotation edit — Effort S; the owner decision is the gate

**Category:** classification
**Guard:** D-01 + CONCERNS.md § Schema (D-32 fallback)
**Effort:** S
**Risk:** Option A (drop `valid` from DB) breaks any code that relied on the `valid` discriminator at the DB-uniqueness level — e.g., a row with `(odid=X, type=Y, valid=false)` and a row with `(odid=X, type=Y, valid=true)` currently coexist; after Option A, they collapse to a single uniqueness slot and one of them rejects on insert. The migration must verify zero such row-pairs exist before applying, OR the owner picks Option B explicitly to preserve the existing pattern.

#### Stand up `ClassificationLock` / `BaselineLock` / `WriterFreeze` mechanism

**Closes:** AUD-05 Missing → no `ClassificationLock` / `BaselineLock` / `WriterFreeze` mechanism in `pictureorganizer.**` per D-15 (all file-writers freeze during classification)

**Closure direction:** Introduce a small `WriterFreeze` service-layer guard that file-writer entry points (the AUD-05 13-row freeze-set: `ExifReadWriteET#updateExif`, `JPGHash.addBackupExif`, `JPGHash.writeImageHash`, `JPGHash.writeXmpIntegrity`, `ExifService#addXmpHistoryEvent`, etc.) consult before mutating any file. When the lock is held (set by the classification task at start, released at end), every file-writer entry point throws an `IllegalStateException` (or returns a no-op with a warning log) instead of writing.

**Implementation hints:**
- Anchor: introduce `org.nyusziful.pictureorganizer.Service.ClassificationLock` (singleton or thread-local; design choice depends on whether classification ever runs concurrently with itself — Phase-1 audits suggest no)
- Wire each freeze-set member from AUD-05 to consult the lock; the wiring is mechanical (one `if (ClassificationLock.isHeld()) throw …` at the entry point of each writer)
- Out-of-scope sibling-package writers (`org.nyusziful.Main.ImportService` per Open Question #3) are NOT wired — that's the sibling-package's concern, and the M1 freeze-set is `pictureorganizer.**` only
- Latent GOV-02 affordance writers (`JPGHash#writeImageHash` / `writeXmpIntegrity` / `addBackupExif`) are unreachable inside `pictureorganizer.**` per D-25, but the lock still wires them as defense-in-depth — if a future refactor reaches them from the M1 scope, the lock catches the violation

**Category:** classification
**Guard:** D-15 + CONCERNS.md § Rename (D-32 fallback — D-15 named the freeze-set during Phase 1; the in-place-rewriting concern is advisory-only per D-32 and is intentionally NOT cited here)
**Effort:** M
**Risk:** A file-writer that the freeze-set inventory missed (a future-added writer, or an existing one not surfaced by AUD-05) bypasses the lock and corrupts files mid-classification. The closure must include a code-review checklist item ("any new file-writer must consult `ClassificationLock`") AND an integration test that asserts the freeze-set membership is complete (e.g., a test that scans `pictureorganizer.**` for `Files.move` / `RandomAccessFile` write usages and asserts each is gated).

### UI

**Depends on:** classification, lineage | **Unblocks:** (terminal — no downstream M1 category in the arrow line; precedes `dedup [v2]` only by category-list position)

These recommendations close the UI/workflow gaps surfaced by AUD-07 and the UI-surface portions of AUD-04 lineage views. The locked M1-scope UX gap per D-16 is the FileSummaryDTO context-menu stub at `SummaryController.java:226-233` — fixing that is the headline UI recommendation.

#### Wire `FileSummaryDTO` context-menu handlers at `SummaryController.java:226-233`

**Closes:** AUD-07 Missing → file-level context-menu handlers stubbed; the locked M1-scope UX gap per D-16

**Closure direction:** Implement the per-file context-menu actions in `SummaryController.java:226-233` so right-clicking a file row in the Summary tree opens a populated menu (Set Original / Set Descendent / Mark Invalid / Set Parent / Show in Comparison / etc., depending on AUD-07's stub catalog). Each action wires to its existing service-layer counterpart (Set-as-Parent already wired at the folder level — re-uses that handler with file-level scope).

**Implementation hints:**
- Anchor: `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:226-233` (the stubbed FXML-onAction handlers; preserve the `UI/Contoller/` typo per CONVENTIONS.md)
- Handler set: enumerate the actions from the AUD-07 Missing catalog — at minimum Set Original, Set Descendent, Mark Invalid (with `invalid_reason` picker), Set Parent (file-level), Open in Comparison view
- Sequencing: the Mark-Invalid handler depends on the `invalid_reason` ENUM column landing (classification § Add `invalid_reason` ENUM column) — until then, the handler can fall back to setting `invalid = true` only

**Category:** UI
**Guard:** D-16 + CONCERNS.md § UI/Contoller (D-32 fallback)
**Effort:** M
**Risk:** Wiring all stubbed handlers in one change set increases the surface area of the UI smoke test; the closure must include manual UI verification (right-click a file, confirm each action) before merge — automated UI testing in JavaFX is not in this project's test infrastructure (per Phase-1 testing audit). A partial wiring (some handlers live, others still stubbed) leaves the user with greyed-out menu items that ship to production.
**Depends on:** classification § Add `invalid_reason` ENUM column

#### File-level fault-flag handlers in the Summary tree

**Closes:** AUD-07 Missing → no UI surface for `invalid` state and `invalid_reason` (D-23 first Missing: file-level fault-flag handlers)

**Closure direction:** Extend the FileSummaryDTO row rendering in the Summary tree so the `invalid` flag is visible (color, icon, or badge) and the row's tooltip shows `invalid_reason` + `invalid_note`. The context-menu Mark-Invalid action (prior recommendation) writes these; this recommendation surfaces them for visual scan.

**Implementation hints:**
- Anchor: the FXML cell factory or row renderer in the Summary tree (the FXML files referenced in AUD-07)
- Visual choice: a small icon (red triangle, etc.) is less intrusive than row-color tinting at scale; use a tooltip for the reason text
- Sequencing: depends on `invalid_reason` ENUM column landing AND on the prior recommendation's context-menu wiring

**Category:** UI
**Guard:** D-23 + CONCERNS.md § UI/Contoller (D-32 fallback)
**Effort:** S
**Risk:** A subtle icon (e.g., 8px badge) is missed at scan-time on a 100k-row tree; the visual must be salient enough to catch the eye when scrolling but not so loud that legitimate `invalid` rows turn the screen red. Tooltip-on-hover for the reason text balances visibility with screen-noise.
**Depends on:** classification § Add `invalid_reason` ENUM column

#### Trace-lineage-from-Invalid view (UI surface)

**Closes:** AUD-04 Missing → no view to trace lineage starting from an `Invalid` version per D-23 second Missing

**Closure direction:** Add a UI surface (a context-menu action on an `Invalid` row, opening a dedicated view or panel) that renders the `MediaFile`'s lineage tree with the `Invalid` version highlighted, descendants marked, and a "find healthy alternative" button per the cross-drive lineage view (Plan 02-02 lineage § Cross-drive byte-healthy alternative view).

**Implementation hints:**
- Anchor: extend the existing Comparison view (`comparePanel.fxml` per AUD-04) or add a new lineage-trace panel
- The query is supplied by Plan 02-02 lineage § Propagate `Invalid` flag through descendants; the UI just renders its output
- Treat as a focused single-purpose view rather than overloading the existing Comparison view — easier to ship incrementally

**Category:** UI
**Guard:** D-17 + CONCERNS.md § Comparison (D-32 fallback)
**Effort:** M
**Risk:** Without bounding the lineage walk in the UI (e.g., depth limit, or pagination beyond ~100 rows), an `Invalid` version with a dense descendant tree blocks the UI thread on render. The render must use the same depth-limiting that the underlying lineage query enforces (Plan 02-02 lineage recommendation).
**Depends on:** lineage § Propagate `Invalid` flag through descendants

#### Cross-drive byte-healthy alternative UI surface

**Closes:** AUD-04 Missing → no view to show whether ANY drive holds a byte-healthy non-Invalid copy of an `Invalid` version's `MediaFile` per D-23 third Missing

**Closure direction:** UI half of Plan 02-02 lineage § Cross-drive byte-healthy alternative view. A button on the lineage-trace view (prior recommendation) that lists every `MediaFileInstance` on every drive whose `MediaFileVersion` is in the same `MediaFile`'s lineage AND has `invalid = false` — distinguishing currently-mounted drives from cold/un-mounted ones.

**Implementation hints:**
- Anchor: extend the trace-lineage-from-Invalid view with a "Find healthy alternative across drives" action
- Display columns: drive label, mount state (mounted / cold), file path on that drive, version `id`, `lastVerified` timestamp (if present)
- Sort by mount-state-mounted-first then lastVerified-newest-first

**Category:** UI
**Guard:** D-20 + CONCERNS.md § DriveService (D-32 fallback)
**Effort:** S
**Risk:** Listing alternatives on cold/un-mounted drives without a clear visual distinction (mounted vs cold) leads the user to treat both as equally available; the cold-drive rows must be visually muted (greyed-out, italic) and not selectable for action until the drive is mounted.
**Depends on:** lineage § Cross-drive byte-healthy alternative view

### dedup [v2]

**Depends on:** classification, lineage, GOV-* deferred provenance work | **Unblocks:** (terminal — final downstream category)

**Out of M1 scope.** Dedup is `EXEC-06` per ROADMAP / REQUIREMENTS.md v2 catalog and depends on classification + lineage closure plus the deferred `GOV-*` self-governance family (in-band provenance writeback per `GOV-02`, post-EOI MD5 trailer per `GOV-03`). The recommendations below are listed inside this category to satisfy STR-03 (the category exists in the report so the closure path is visible) but every one is tagged `[v2]` — no M1 work is committed to dedup. Per D-30, the multi-drive "two-phase independent-drive verification before dedup" framing (Pitfall 11) was rejected for this project's locally-aggregated single-substrate model; the dedup recommendations below are motivated by D-25 baseline-durability and the EXEC-* family, NOT by Pitfall 11.

#### `[v2]` Recent-re-verification gate before dedup eligibility

**Closes:** Forward-references EXEC-05 / EXEC-06 — `MediaFileInstance.lastVerified` recency window and independent-drive requirement before any version is eligible for dedup

**Closure direction:** When EXEC-06 is implemented, a `MediaFileInstance` is dedup-eligible only if its `MediaFileVersion` has at least two `MediaFileInstance` rows whose `lastVerified` falls within a configurable recency window (e.g., 90 days) AND those instances live on independently-mounted physical drives. The verify pass re-computes all three hashes (`fullHash`, `mediaHash`, `exifHash`) and stores them separately so a partial rewrite (e.g., EXIF rewritten by another tool) does not trigger a false-positive integrity failure on the pixels. Until EXEC-05 is implemented, no version is dedup-eligible.

**Implementation hints:**
- Anchor: extends `MediaFileInstance` schema with a `lastVerified` timestamp column (separate v2 migration)
- The recency-window value is a configuration constant — choose based on the user's library churn rate
- "Independent" means different physical drives with different filesystem signatures — DriveService's drive-identity tracking feeds this

**Category:** dedup [v2]
**Guard:** D-25 + CONCERNS.md § Integrity (D-32 fallback; per D-30 the rejected multi-drive verification framing is intentionally NOT cited)
**Effort:** L [v2]
**Risk:** A configurable recency window that's too long (e.g., 1 year) lets bit-rot slip past the gate; too short (e.g., 7 days) makes the gate a constant re-verify treadmill. The default value must be informed by a real measurement of the user's library bit-rot incidence — feeds DATA-* future-milestone scope.

#### `[v2]` Two-phase dedup operation: mark, verify, delete

**Closes:** Forward-references EXEC-06 — dedup is a two-phase operation: (1) mark `MediaFileInstance` as "dedup candidate" and wait, (2) run verification on the kept instance(s), (3) only then delete

**Closure direction:** When EXEC-06 is implemented, dedup never deletes in a single phase. The mark-candidate phase persists a "to-be-deleted" intent without removing data; the verify phase re-hashes the surviving instances; the delete phase runs only after verify confirms the kept instances match their stored hashes. Failure at any phase aborts the cycle and leaves the candidates untouched.

**Implementation hints:**
- Anchor: introduce a `dedup_intent` table (or a `MediaFileInstance.dedup_state` column) keyed by instance ID, with values `marked / verified / deleted / aborted`
- The verify phase consumes the recent-re-verification gate from the prior recommendation
- A failed verify must NOT silently abort — it must surface to the user with the specific instance and hash mismatch

**Category:** dedup [v2]
**Guard:** D-25 + CONCERNS.md § DriveService (D-32 fallback)
**Effort:** L [v2]
**Risk:** A two-phase operation whose phase transitions are not transactionally bracketed can leave the system in a half-deleted state if interrupted (e.g., crash between verify-success and actual delete). The phase-state column must be the source of truth, and recovery on startup must replay un-completed phases — never mark a deletion as "presumed complete" without confirming.

#### `[v2]` Verified-instance count threshold (≥2 byte-verified independent instances)

**Closes:** Forward-references EXEC-06 + D-20 healthy-alternative principle — a version is dedup-eligible only when ≥2 byte-verified independent instances exist on different physical drives

**Closure direction:** The eligibility check enforces a hard floor: a `MediaFileVersion` is never dedup-eligible if it has only one verified instance. The single-instance case is the "single-instance, unverifiable" classification per D-20 baseline-inclusion rule and per the gap-report's Open Question #4 (pre-M1 backup existence). Dedup acts only on the "multiple verified instances" surplus.

**Implementation hints:**
- Anchor: the eligibility check in EXEC-06's dedup-candidate query
- The threshold is `≥2` by default; the configuration could allow `≥3` for higher-trust profiles, but never `<2`
- This recommendation interlocks with the recent-re-verification gate above — both must pass

**Category:** dedup [v2]
**Guard:** D-20 + CONCERNS.md § Comparison (D-32 fallback)
**Effort:** M [v2]
**Risk:** A `≥2` threshold sounds safe but masks a subtle case: two instances on two drives that were both copies of the same original through a single bad cable (per the same-substrate-touched concern noted in Phase-1 advisory pitfalls). The closure should add a "different-cable-history" or "different-drive-acquisition-time" bias to the independence check — not just "different physical drive" — but that's a v2 refinement, captured here as a future risk-mitigation TODO inside EXEC-06's design.
