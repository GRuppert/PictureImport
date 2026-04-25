# Milestone 1 — Baseline-Backup Gap Report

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

<!-- AUD-03-BODY -->

### AUD-04: Comparison

<!-- AUD-04-BODY -->

### AUD-05: Rename & Writers

<!-- AUD-05-BODY -->

### AUD-06: Scale Blockers

<!-- AUD-06-BODY -->

### AUD-07: UI & Workflow

<!-- AUD-07-BODY -->

### AUD-08: Integrity & Parsing

<!-- AUD-08-BODY -->

## Open Questions

<!-- OPEN-QUESTIONS-BODY -->

<!-- PHASE-2-STRATEGY-INSERTION-POINT -->
<!-- Phase 2 writes the Strategy section here, below Open Questions.    -->
<!-- Phase 1 MUST NOT write below this marker.                          -->
