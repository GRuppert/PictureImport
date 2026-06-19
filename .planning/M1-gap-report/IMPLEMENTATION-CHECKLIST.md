# PictureOrganizer — Implementation Checklist (Steps 1 → 3)

**Drafted:** 2026-04-26 (post-M1 deliverable, owner-driven re-organisation of REPORT.md Strategy)
**Anchored to:** `.planning/M1-gap-report/REPORT.md` (925 lines, 27 D-35 recommendations across 7 categories)
**Mental model:** one big I/O pass (Step 1) populates the DB; Steps 2 and 3 are DB-only thereafter.

> **Why this exists.** REPORT.md groups recommendations by closure category (scale-prep / hashing / integrity / classification / lineage / UI / dedup [v2]). That ordering is correct for **what unblocks what** but not for **execution effort**. The owner's framing is execution-shaped: *"the digest is the big effort — every column it could ever need must exist before we click Run, and steps 2 and 3 must be I/O-free so we never re-read 100k files."* This document re-projects REPORT.md's 27 recommendations onto that timeline.

---

## ▶ Execution status (2026-06-19)

- **Step 0 — Foundation: COMPLETE.** All schema migrations shipped (V4/V5, now Liquibase single-source — `mvn liquibase:update` / `bootstrapSchema()` run the changelog, H2 path removed). `ClassificationLock` + `HashSlots` exist; `MediaFileVersion.equals` reworked to non-traversing identity (filehash+size); hot-path fetches mostly LAZY. Scale-prep validated by Step 1 completing at scale (perf in `.claude/SCAN-HANDOFF.md`). Open Question #2 resolved = Option A `(odid,type)`.
- **Step 1 — One-pass digest: BUILT & EXECUTED.** `BaselineScan` ran both drives into `pictureorganizer_parallel` — 1,128,568 instances / 391,265 contents, 0 errors. Doubles as the DATA-* data-state audit → **`.planning/DATA-STATE-AUDIT.md`**. `xmp_history_count` left NULL (deferred); `parent_evidence`/`parent_id` empty by design (Step 2/3).
- **Step 2 — Auto-classification: NOT STARTED** (DB-only; draft → `.planning/STEP2-auto-classification.md`).
- **Step 3 — Review UI: NOT STARTED.**
- **Caveat:** ran into the throwaway `pictureorganizer_parallel`, not prod. Promoting parallel → production baseline is a separate step.

The per-item checkboxes below predate execution and are not all individually re-ticked; the banner above is the authoritative status.

---

## Step 0 — Foundation (must land before the digest)

The schema and locks Step 1 depends on. Splitting this out so Step 1 doesn't have to be re-run if a column is missing.

### Scale-prep — REPORT.md `### scale-prep` (5 recs)

- [ ] EAGER → LAZY + JOIN FETCH on `MediaFileVersion` / `MediaFileInstance` / `MediaFile` hot paths *(M)*
- [ ] Hibernate DEBUG/TRACE logging discipline (`log4j2.xml:22-40`) *(S)*
- [ ] `batch=true` discipline on import callers; never hold a DB connection across file I/O *(M)*
- [ ] Preserve `(drive, path) + size + mtime` idempotent-scan guard at `MediaFileInstanceService.java:369-394` (ADR + code comment) *(S)*
- [ ] Pre-scan 1% sample dry-run mode (`--sample 1%` + `scan_telemetry`) *(S)*

### Schema migrations — must all apply before Step 1

- [ ] `exif_hash BINARY(16)` on `Media` — one per (version, image) link, hashing that image's IFD subtree; placement decided in PARSED-COLUMNS-PROPOSAL.md *(M — REPORT.md `### hashing` rec 1, refined)*
- [ ] `invalid_reason` ENUM (`stripped` / `damaged` / `truncated` / `manual` / `other`) on `MediaFileVersion` + backfill *(M — REPORT.md `### classification` rec 1)*
- [ ] `invalid_note` TEXT on `MediaFileVersion` *(S, bundled — REPORT.md `### classification` rec 2)*
- [ ] `parent_evidence` ENUM (`visual` / `hash` / `pHash` / `manual` / `other`) on `MediaFileVersion` *(part of REPORT.md `### lineage` rec 1)*
- [ ] **DECISION — Resolve Open Question #2.** `(odid, type)` vs `(odid, type, valid)` drift on `Image`. Default = Option A (drop `valid` from the DB unique key to align with `Image.java:14-17`). *(S — owner decision required, REPORT.md `### classification` rec 3)*
- [x] **DECIDED (2026-06-11) — parsed EXIF columns.** Column set locked in
  **`PARSED-COLUMNS-PROPOSAL.md`** (this directory): `Image` gains
  `camera_serial` + `pixel_width`/`pixel_height`; `Media` gains `exif_hash`
  (per embedded image — main + thumbnail each get their own, owner decision);
  `MediaFileVersion` gains `software`, `exif_modify_date`,
  `exif_digitized_date`, `xmp_history_count` (whole-file writer facts) plus the
  already-locked `invalid_reason`/`invalid_note`/`parent_evidence`. Everything
  else stays in the `orig_exif` blob. *(M — one liquibase changeset + entity
  fields + Meta/IMR extraction extension.)*

### Equality + slot contract — REPORT.md `### hashing` (recs 2, 4)

- [ ] Fix `MediaFileVersion.equals` / `hashCode` to use distributed three-hash identity (D-01) *(M)*
- [ ] Codify `HashSlots` interface (canonical `fullHash` / `mediaHash` / `exifHash` mapping + assertion test) *(S)*

### WriterFreeze — REPORT.md `### classification` (rec 4)

So Step 1 is non-mutating by construction.

- [ ] Stand up `ClassificationLock` / `BaselineLock` / `WriterFreeze` service *(M)*
- [ ] Wire all 13 AUD-05 freeze-set members to consult the lock (`ExifReadWriteET#updateExif`, `JPGHash.addBackupExif` / `writeImageHash` / `writeXmpIntegrity`, `ExifService#addXmpHistoryEvent`, …) *(part of M)*
- [ ] Integration test: any `Files.move` / `RandomAccessFile` write under `pictureorganizer.**` is lock-gated *(part of M)*

---

## Step 1 — One-pass digest (every file opened once)

When this finishes, the DB holds every signal Steps 2 and 3 will ever need. **No file is opened twice.**

### Hashing — REPORT.md `### hashing` (rec 3)

- [x] `fullHash` → `MediaFileVersion.filehash` *(already wired)*
- [x] `mediaHash` → `Image.odid` *(already wired)*
- [x] `exif_hash` → `Media.exif_hash` from the already-computed `ImageDTO.exifHash` (hex string, NULL when no EXIF). *(commit 30a4b40)*

### EXIF extraction

- [x] `readFileMeta` extracts camera serial, software, ModifyDate, DateTimeDigitized, pixel dims (SubIFD preferred); scan persists them to Image / MediaFileVersion. *(commit 30a4b40, ParsedColumnsScanTest)*
- [ ] `xmp_history_count` — **deferred**: needs a second structural pass per file and is ~always 0 on a never-imported library; populate later when it carries signal (post-import). Column left NULL = not extracted.

### Integrity detection — REPORT.md `### integrity` (3 recs)

- [x] Unhashable files (`mediaHash == EMPTYHASH` → already `invalid`) now labelled `invalid_reason`: TRUNCATED (JPG via EOI-marker test, MP4 via mdat EOF) else DAMAGED. *(commit bcb7a47, InvalidReasonScanTest)*
- [x] `TIFFHash` MakerNote false-Invalid — **N/A for the scan**: MakerNote recursion is `MAPPING`-mode only; the scan hashes in `HASHING` mode where it is never recursed (HashTest: RAW fixtures hash clean). Belongs to Step 3 (comparison-UI EXIF map) if pursued. *(owner decision 2026-06-13)*
- [x] Stripped-EXIF → `invalid_reason = STRIPPED` — owner decision (2026-06-13): lost provenance = broken. An EXIF-bearing image type (JPG/RAW) with intact media but no EXIF is invalid/STRIPPED; video/unknown excluded; gated on intact media so it never collides with damaged/truncated. `invalidReasonFor()` is the single source of truth. *(commit 94dd3c3, StrippedExifScanTest)*

### Filesystem + audit trail

- [x] `(drive, path)` + `size` + `mtime` recorded *(already wired)*
- [x] `DriveService` per-drive identity captured *(already wired)*
- [x] `TrackingEntity.upddate` / `updater` stamped on insert (D-19) — already done via `@PrePersist`.

### Pre-flight gates before pressing Run

- [ ] All Step 0 migrations applied; `hbm2ddl.auto=validate` passes
- [ ] `ClassificationLock` taken at scan start, released at end
- [ ] 1% dry-run completed; extrapolated rate fits target window
- [ ] Hibernate logs at INFO/WARN
- [ ] No code path holds a DB connection across file I/O

---

## Step 2 — Auto-classification (DB-only, no file I/O)

Pure JPQL/SQL over Step 1's persisted columns.

- [ ] Per-device trust tier table seeded from Step 1's `Make` / `Model` / `Software` distribution *(DATA-02 falls out for free)*
- [ ] **Original** detection: byte-identical to camera AND `Make` / `Model` populated AND `Software` is camera firmware, with CLS-02 device-class exception list (in-camera HDR / Live Photo / iCloud / messenger)
- [ ] **Descendent** detection: same `mediaHash`, different `fileHash`, later `mtime` OR `Software` is post-capture editor; auto-set parent edge when chain is unambiguous
- [ ] **Invalid** propagation walk: `invalid = true` rows mark descendants as rehoming candidates *(M — REPORT.md `### lineage` rec 2)*
- [ ] **Unknown** preservation: below auto-confidence threshold stays Unknown — never collapsed (CLS-04 / D-07)
- [ ] Cross-drive byte-healthy alternative query: `MediaFileInstance × MediaFileVersion × MediaFile WHERE invalid = false AND same MediaFile.id` *(M — REPORT.md `### lineage` rec 3)*

---

## Step 3 — Manual review UI (DB-only, no file I/O)

Reads from Step 0 / Step 1 columns; never re-touches files.

### Context-menu and fault visibility — REPORT.md `### UI` (4 recs)

- [ ] Wire `FileSummaryDTO` context-menu at `SummaryController.java:226-233` (Set Original / Descendent / Invalid + reason picker / Set Parent / Open in Comparison) — the M1 UX gap locked per D-16 *(M)*
- [ ] File-level fault badge in Summary tree (icon + tooltip with `invalid_reason` + `invalid_note`) *(S)*
- [ ] Trace-lineage-from-Invalid view (right-click an Invalid row → lineage tree, descendants, "find healthy alternative" button) *(M)*
- [ ] Cross-drive byte-healthy alternative UI (mounted vs cold-drive distinction, sort by mount-then-recency) *(S)*

### Set-as-Parent evidence — REPORT.md `### lineage` (rec 1)

- [ ] Set-as-Parent UI records `parent_evidence` ENUM into `TrackingEntity` stamp *(M)*

### Comparison panel enhancement — implicit from owner framing

- [ ] Comparison panel reads parsed EXIF columns side-by-side — trust tier, capture timestamps, device id, edit signal — no `orig_exif` re-parse

### Defensive cleanup — REPORT.md `### lineage` (rec 4)

- [ ] `RenameService.java:149` `Optional::get` → `orElseThrow` with version-id error message *(S)*

---

## Out of M1 scope (carry forward to v2)

### Verification / bit-rot — force-rehash sweep

- [ ] Periodic **force-rehash-and-compare** job: re-read every file, recompute
  `fullHash`, compare against stored `MediaFileVersion.filehash`; on mismatch,
  create a new (invalid, reason=DAMAGED) child version with `parent =` the
  last-known-good and `parent_evidence = other` (path-continuity). This is the
  ONLY way to catch silent bit-rot — corruption that preserves size+mtime is
  invisible to the normal (drive,path)+size+mtime rescan (ADR-001 "Known
  limitation"). Distinct from the one-pass baseline (re-reads files, runs on a
  slow cadence) and shares machinery with `EXEC-05` re-verification below
  (both re-hash and stamp a verified/compared timestamp).

### `### dedup [v2]` — 3 recs

- `EXEC-05` Recent-re-verification gate before dedup eligibility (`L [v2]`) — adds `MediaFileInstance.lastVerified`
- `EXEC-06` Two-phase dedup (mark → verify → delete) (`L [v2]`)
- `EXEC-06` ≥2 byte-verified independent instances threshold (`M [v2]`)

### `### Future-Milestone Categories` (per REPORT.md Open Questions section)

- **`DATA-*`** — most falls out of post-Step-1 DB queries if Step 0/1 is designed well
- **`EXEC-04`** — wire latent `JPGHash#writeImageHash` / `writeXmpIntegrity` / `addBackupExif` (currently unreachable inside `pictureorganizer.**`)
- **`GOV-01`** — folder-watcher (partial in `org.nyusziful.Main.*` per Open Question #3)
- **`GOV-02`** — in-band `porg:ImageHash` writeback
- **`GOV-03`** — post-EOI MD5 trailer

---

## Critical design question — RESOLVED (2026-06-11)

**Which parsed EXIF fields get materialised as queryable columns vs left inside the `Image.orig_exif` blob?**

Resolved via disposition **(c)**: the owner signed off the column set in
**`PARSED-COLUMNS-PROPOSAL.md`** (this directory). Key owner refinement over the
original sketch: `exif_hash` lives on **`Media`**, not `MediaFileVersion` — a
file version can contain multiple images (main + thumbnail), and `Media` is the
per-(version, image) entity, so each embedded image gets its own metadata hash.
Whole-file writer facts (`software`, EXIF modify/digitized dates,
`xmp_history_count`) live on `MediaFileVersion`; identity-stable facts
(`camera_serial`, pixel dimensions) on `Image`. Step 0's schema-migration list
above reflects the decision.

---

## Coverage map (this checklist ↔ REPORT.md recommendations)

| REPORT.md category | Recs in REPORT.md | Step 0 | Step 1 | Step 2 | Step 3 |
|---|---|---|---|---|---|
| `### scale-prep` | 5 | 5 | — | — | — |
| `### hashing` | 4 | 2 (equals + HashSlots) | 1 (persist exifHash) | — | — |
| `### integrity` | 3 | — | 3 | — | — |
| `### classification` | 4 | 4 | — | — | — |
| `### lineage` | 4 | 1 (parent_evidence column) | — | 2 (Invalid walk + cross-drive query) | 1 (Set-as-Parent UI) + 1 (RenameService NPE guard) |
| `### UI` | 4 | — | — | — | 4 |
| `### dedup [v2]` | 3 | — | — | — | — *(out of M1)* |
| **Total** | **27** | **12** | **4** | **2** | **6** |

3 recs (`### dedup [v2]`) are out of M1 scope; they appear in the Out-of-M1 section above. Step 0 has 12 recs because the foundation work — schema, equality, lock, scale-prep — is the bulk of REPORT.md and the prerequisite for everything downstream.

---

## Effort summary

| Tier | Step 0 | Step 1 | Step 2 | Step 3 | M1 total |
|---|---|---|---|---|---|
| S | 5 | 2 | — | 2 | 9 |
| M | 7 | 5 | 2 | 4 | 18 |
| **Subtotal** | **12** | **7** | **2** | **6** | **27** |

Plus the parsed-EXIF-columns decision (Step 0, M-tier, REPORT.md gap).

L-tier work is `[v2]`-tagged inside `### dedup [v2]` only — none in M1 scope.

---

*Anchor doc: `.planning/M1-gap-report/REPORT.md`*
*Strategy section: lines 398–925 of REPORT.md*
*Reorganisation rationale: owner's execution-shaped framing — one I/O pass + DB-only thereafter*
