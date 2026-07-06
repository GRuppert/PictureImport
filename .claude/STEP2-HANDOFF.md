# Handoff — Step 2 auto-classification (branch `claude1`)

*Read this first on resume. Active as of 2026-07-06.*
*Authoritative docs: `.planning/STEP2-classification-queries.md` (the runnable playbook — SQL
for all six phases), `.planning/STEP2-auto-classification.md` (design), `STEP2-trust-tiers.md`
(seed lists + confidence rules), `STEP2-known-modifications.md` (human input),
`STEP2-rule-analysis.md` (empirical findings).*

## Where we are

Project = baseline-backup: classify every version ORIGINAL/DESCENDENT/INVALID/UNKNOWN so a
trustworthy backup is possible. All Step-2 SQL work is **applied to
`pictureorganizer_parallel`** — this is the reference state. Prod `pictureorganizer` is OLD
data; not touched.

**Step 2 is essentially done on parallel.** 294,688 rows are backup anchors (ORIGINAL/HIGH).
Remaining work is Java-side (scan-code fixes) and downstream (prod promotion, multi-image
identity design).

## Parallel DB reference state (post-run 2026-07-05)

- `media_file`: **325,173** (started 355,731; 30,558 dupes merged in the Step-1 repair pass)
- `media_file_version`: **391,265** (unchanged — merge re-parented versions, deleted none)
- `media_file_instance`: **1,128,568** (unchanged — same re-parenting)

**Classification × confidence:**
| Classification | Confidence | Count |
|---|---|---:|
| ORIGINAL | HIGH | 294,688 ← **backup anchors** |
| ORIGINAL | MEDIUM | 40,351 (video flat MEDIUM; image without DATES_CONSISTENT) |
| DESCENDENT | HIGH | 20,755 (HAS_PARENT) |
| DESCENDENT | LOW | 15,985 (ORPHAN — Step-3 gate before backup) |
| INVALID | NULL | 12,234 |
| UNKNOWN | NULL | 7,252 |
| **Total** | | **391,265** ✓ |

**Sibling grouping:** 12,735 groups (all size 2, dominated by ARW+JPG); 25,470 rows
`standalone=FALSE` with 12,735 `main_id` links wired. Heterogeneous-ext only (same-ext
pairs excluded as Step-1 dup artifacts).

## What was done this session (2026-07-05, uncommitted at time of writing: 1 Java file — see below)

**Committed (7 commits, branch `claude1` is 11 ahead of `origin/claude1`, not pushed):**
1. `19922b1` — HEIC/HEIF hash (item-aware split — mediaHash covers coded-image items; exifHash covers Exif + XMP items). Includes 3 tests + 3 real-file resources.
2. `27f3a39` — V7 Liquibase changeset (classification_confidence + classification_evidence columns on media_file_version; both varchar nullable).
3. `50785d1` — Step-2 planning docs: V7 rules, empirical validation vs the parallel data, initial resume handoff.
4. `faa780f` — Final owner sign-offs (video rule, orphan-DESC / orphan-DNG, EDITOR remainder including 20 promoted patterns).
5. `e30cd1a` — Sibling `main_id` grouping applied to parallel; Step-1 dup-fix promoted as a goal.
6. `0cd3a22` — Step-1 media_file dup merge (30,558 losers → 27,258 winners; all versions & instances re-parented).
7. `30734e1` — 4-bin classifier + R2 parent linkage + V7 confidence/evidence populated.
8. `c65b9bc` — Consolidated the full six-phase Step-2 playbook (preflight → merge → sibling → classifier → parent → V7 → post-verify) into `STEP2-classification-queries.md`.

**Uncommitted Java changes (reworked 2026-07-06 — root cause found, lock dropped):**
- **Root cause of the Step-1 dupes is NOT a race.** The scan's DB work is single-threaded by
  design (`BaselineScan.java` — only hash+EXIF run on worker threads, the folder loop does all
  DB work), and `JPAConnection` is one shared EntityManager anyway. The real bug:
  `getMediafileByImage` (`MediaFileDAOImplHib.java`) matched with
  `mf.shotnumber = :shotnumber` — in SQL `NULL = NULL` is false, so for every non-bracket photo
  (shotnumber NULL, ~46% of media_files) the lookup could never match, and every new
  byte-variant deterministically created a fresh media_file. Explains the merge evidence
  exactly (27k groups keyed NULL-safe on `(image_id, file_type, shotnumber)`, group size =
  variant count; bracket shots with non-NULL shotnumber looked up fine).
- **Fix:** `mf.shotnumber <=> :shotnumber` (MySQL null-safe equals). The earlier
  `synchronized(mediaHash.intern())` interim lock was reverted — it guarded a race that
  doesn't exist and left the actual bug in place.
- **Kept from the earlier pass** (`MediaFileInstanceService.java`): removed the duplicate
  `getMediafileByImage` call + fixed the latent NPE on the mismatch note. Small behavior
  change: the instance's existing mediaFile now wins over the by-image lookup (the old code
  let the second lookup overwrite it unconditionally).
- **Regression test:** `DuplicateMediaFileScanTest` — scans two byte-variants of one photo
  (same mediaHash via trailing-bytes-after-EOI, different fullHash, NULL shotnumber) and
  asserts one media_file / two versions. Verified it FAILS (2 media_files) against the old
  `=` query, passes with `<=>`.
- Compile clean; all scan tests pass (ParsedColumnsScanTest, StrippedExifScanTest,
  InvalidReasonScanTest + the new one; 5 tests total).
- **Caveat:** `getMediafileByImage` throws "more than one Mediafile" when the lookup matches
  multiple rows — clean on the merged parallel schema, but a scan against prod's old unmerged
  data will now surface its dupes as exceptions (arguably a feature).

## Next actions (resume here)

**Immediate (this branch):**
1. **Commit the Java changes** (NULL-safe `<=>` lookup fix + cleanup + regression test) once
   owner is happy — this closes the ongoing dupe-creation bug at its root.
2. **Multi-image identity design pass.** Once designed, then:
   - Liquibase V8: add the UNIQUE constraint on the identity axis (image_id / signature /
     whatever the design picks) — now a safety net rather than the correctness fix.
   - Reference: `Media.java` line 41–47 confirms schema supports `MediaType {MAIN, THMB}` extensible to `SEQ`. Owner's inclination (2026-07-05): extend to `{MAIN, THMB, SEQ}` with MAIN being the primary/hero frame; MAIN designation must be immutable to avoid dup-leak on re-designation.

**Downstream:**
3. **Prod promotion** — the parallel schema is now the reference. Deciding when to promote to `pictureorganizer` is an owner call. The playbook (`STEP2-classification-queries.md`) is idempotent so it re-runs cleanly.
4. **Multi-parent / panorama lineage** — the schema is single-parent (`@ManyToOne`); composite ORIGINAL is linked to only one of its N sources. Deferred pending a `version_parents` many-to-many table.

## Signals that are DEAD/unusable in this scan (rule-analysis.md)

- `xmp_history_count` — 100% NULL (import-populated later, by design — not a defect).
- `image.date_taken` — 100% NULL; it is a **derived output** (learned once the original is
  found), not an input signal.
- `image.date_corrected` — empty *target* column (fine).
- `image.orientation` — 100% NULL; orientation lives on **`media_image.orientation`** (91.6%).
- **No THMB rows** — only MAIN; thumbnail-vs-main trick dead.
- Usable temporal signal = **`exif_modify_date <> exif_digitized_date`** (both on the version)
  = 33,399 differ; 23,841 outside the editor list. DST whole-hour ~nonexistent (13 rows).
- **RAW DST blind spot:** uniform DST shifts on ARW are invisible (modify==digitized; RAW/JPG
  never share odid — it's a byte hash). Needs the sibling link or `xmp_history_count`.

## Locked decisions from this session (2026-07-05)

1. **R1-video** — video-ext files with real mediaHash OR camera make → ORIGINAL, flat MEDIUM
   confidence (never HIGH — no image-side corroboration). Full 12-ext list: MP4/MOV/MTS/AVI/
   3GP/MPG/M4V/WMV/MKV/FLV/M2TS/VOB.
2. **Orphan-DESCENDENT / orphan-DNG** — no automatic backup anchor; confidence=LOW;
   Step-3 human review gates any backup treatment. No DNG-specific carve-out (Nokia
   RAW-to-DNG is R1-ORIGINAL since it's not in EDITOR set — decision from 2026-06-20).
3. **EDITOR set** — 13-entry base set + 20 promoted patterns from the UNKNOWN tail; total
   12,935 EDITOR rows in parallel. FinePixViewer (80 rows) intentionally left out — Fuji
   viewer, kept camera-native for now.
4. **`shotnumber` = bracket-index** (NULL default = not a bracket). Same-`(image_id, file_type)`
   with NULL shotnumber on both sides = same non-bracket photo = definitional dupe.
5. **Multi-image identity model DEFERRED.** The schema explicitly supports multiple images
   per version (Media.java line 41–47); locking in `UNIQUE(image_id, ...)` now would
   downgrade that flexibility. Merge existing dupes; interim app-level lock; real DB
   constraint waits until identity model is designed.

## Environment / how to run

- JDK 25, local MySQL `picture`/`picture`; client `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe`.
  Bash tool: single-quote the path, no leading `&`, append `2>&1 | grep -v "Warning"`.
- **Don't chain Bash with `&&`/`;`** (one command per call). Single-quote Windows paths.
  **Don't commit without asking.** `Co-Authored-By: Claude Opus 4.8 (1M context) <noreply@anthropic.com>`.
- Working schema = `pictureorganizer_parallel`. `mvn -q compile` / `mvn test` (needs MySQL).
- Liquibase URL override pattern (for parallel):
  `mvn liquibase:update -Dliquibase.url='jdbc:mysql://127.0.0.1:3306/pictureorganizer_parallel?useUnicode=yes&characterEncoding=UTF-8'`
- **MySQL 8 temp-table gotcha:** cannot reference a `TEMPORARY TABLE` more than once in a single
  query. If you need to (self-join, `NOT EXISTS` on itself, UNION referencing same temp),
  snapshot into a second temp table first. Reserved words `keys`, `groups` cannot be used as
  CTE names either. Both patterns bit this session; playbook already worked around them.

## Key columns (post-Step-2)

- `media_file` (325,173 rows): `id`, `file_type` (RAW/JPG/…), `original_filename`, `shotnumber`
  (bracket-index, NULL default), `standalone` (bit), `main_id` (self-ref → sibling main),
  `original_version_id` (0 rows populated — surprise; scan never wrote it), `media_directory_id`.
- `media_file_version` (391,265 rows): `filehash` (full-byte hash), `media_file_id`,
  `parent_id` (20,755 wired), `parent_evidence` ('HASH' for all wired), `invalid`,
  `invalid_reason`, `classification` (ORIGINAL/DESCENDENT/INVALID/UNKNOWN),
  `classification_confidence` (HIGH/MEDIUM/LOW/NULL), `classification_evidence` (CSV),
  `software`, `exif_modify_date`, `exif_digitized_date`, `xmp_history_count` (100% NULL),
  `date_stored_utc`.
- `media_image` (391,265 rows, all `media_type='MAIN'`): `media_file_version_id`, `image_id`,
  `media_type`, `exif_hash` (58% populated), `orientation` (91.6%).
- `image`: `odid` (= mediaHash — byte-content hash; format-specific), `camera_make/model/serial`,
  `pixel_width/height`. Sentinel odids `XXXXX%`/`ZZZZZ%` never cluster.
- `media_file_instance` (1,128,568 rows): has BOTH `media_file_id` AND `media_file_version_id`
  as direct FKs (100% populated on both). Important for Step-1 merge — the direct
  `media_file_id` FK also had to be re-pointed during dupe cleanup.
- `folder`: `drive_id`, path/name.

## MediaHash cluster join (canonical)

`media_file_version → media_image (media_type='MAIN') → image.odid`. Sentinel odids
(`XXXXX%`/`ZZZZZ%`) never form real clusters and must be excluded from any dedup or lineage
step.
