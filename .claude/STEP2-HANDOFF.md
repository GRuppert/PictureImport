# Handoff — Step 2 auto-classification (branch `claude1`)

*Read this first on resume. Active as of 2026-06-20. **Nothing committed or pushed this session.***
*Authoritative docs: `.planning/STEP2-auto-classification.md` (executable plan),
`STEP2-trust-tiers.md` (seed lists), `STEP2-known-modifications.md` (human input),
`STEP2-rule-analysis.md` (empirical findings), `STEP2-classification-queries.md` (the
deterministic ordered SQL).*

## Where we are

Project = baseline-backup: classify every version ORIGINAL/DESCENDENT/INVALID/UNKNOWN so a
trustworthy backup is possible. Working **DB-only** against the throwaway schema
**`pictureorganizer_parallel`** (the executed Step-1 scan; 391,265 versions / 308,301 images).
Prod `pictureorganizer` is OLD data — don't touch.

This session was **design + empirical validation**, no DB mutation and no commit. The 4-bin
classifier is fully specified and validated against the data; it has **not been applied** yet.

## Uncommitted work this session (all on `claude1`)

**Code (compiles, `mvn -q compile` clean):**
- `v7-classification-confidence.xml` + included in `db.changelog-master.xml` — adds
  `classification_confidence` (varchar16, null) + `classification_evidence` (varchar255, null).
- `ClassificationConfidence.java` (HIGH/MEDIUM/LOW) + two `@Enumerated(STRING)`/String fields
  + getters/setters on `MediaFileVersion`.

**Planning docs (new):** `STEP2-known-modifications.md`, `STEP2-rule-analysis.md`,
`STEP2-classification-queries.md`.
**Planning docs (edited):** `STEP2-trust-tiers.md`, `STEP2-auto-classification.md`.

## Key decisions / corrections made this session

1. **Two-axis output (V7):** classification + confidence (HIGH/MEDIUM/LOW, null=not assessed) +
   evidence (CSV codes). Trust over coverage — only HIGH originals are backup anchors; unproven
   stays UNKNOWN. *Columns added, not yet populated.*
2. **D-09 reaffirmed:** ORIGINAL = byte-identical to the device file. **Any time shift (DST or
   minute-sync) ⇒ DESCENDENT**; the offset is stored in `image.date_corrected`. Confidence is how
   sure we are, never a loosening of this.
3. **Nokia RAW-to-DNG converter = ORIGINAL-producing, NOT an editor** (it's the Lumia's RAW
   deliverable). Removed from EDITOR set. Sony `Image Data Converter` *stays* editor → no blanket
   `*converter` match. (DNG → 3,955 ORIGINAL / 2 DESCENDENT.)
4. **Video rule (R1-video):** do NOT gate video on `camera_make`. Valid video with
   `real_odid OR make/model` ⇒ ORIGINAL. Recovers ~13,766 (MOV 8,131 / MP4 5,219 / MTS / AVI / 3GP).
5. **ORIGINAL gate = real mediaHash, NOT `camera_make`** (which is spuriously filled even on
   PDFs/spreadsheets). **Non-media (GPX/PDF/office) = ignore** (owner).

## ⚠️ Signals that are DEAD/unusable in this scan (rule-analysis.md)

- `xmp_history_count` — 100% NULL (import-populated later, **by design** — not a defect).
- `image.date_taken` — 100% NULL; it is a **DERIVED OUTPUT** (the date we learn once the original
  is found), **not an input** signal. Don't score it as missing input.
- `image.date_corrected` — empty *target* column (fine).
- `image.orientation` — 100% NULL; orientation lives on **`media_image.orientation`** (91.6%).
- **No THMB rows** — only MAIN; thumbnail-vs-main trick dead.
- Usable temporal signal = **`exif_modify_date <> exif_digitized_date`** (both on the version):
  33,399 differ; 23,841 of those are NOT editor-software (the workhorse, mostly disjoint from the
  editor list). DST whole-hour is ~nonexistent here (13 rows).
- **RAW DST blind spot:** uniform DST shifts on ARW are invisible (modify==digitized; no same-odid
  date variance; RAW/JPG never share odid — it's a byte hash). Needs the sibling link or
  `xmp_history_count`.

## Current assumed 4-bin breakdown (live signals, validated)

RAW (ARW+NEF+Nokia DNG ≈ 134k) ~100% ORIGINAL · video ≈ 13.8k ORIGINAL · JPG 237k =
79% ORIG / 15% DESC / 5% INVALID · PNG+GIF (5,818) UNKNOWN · non-media ignored. Full table in
`STEP2-rule-analysis.md`; the exact ordered SQL is `STEP2-classification-queries.md`.

## Next actions (resume here)

1. **Owner sign-offs — ALL RESOLVED 2026-07-05.** Full list:
   - **Video rule** — full 12-ext list, flat MEDIUM confidence
     (see STEP2-auto-classification.md R1-video, STEP2-trust-tiers.md confidence assignment).
   - **Orphan-DESCENDENT / orphan-DNG** — DESCENDENT/LOW, Step-3 gate before backup treatment,
     no DNG-specific carve-out (see R2 in STEP2-auto-classification.md, DESCENDENT/LOW in
     STEP2-trust-tiers.md).
   - **EDITOR remainder** — 13-entry base set locked; 20 patterns promoted from the UNKNOWN
     tail (~112 rows demoted). FinePixViewer intentionally left out. See the "Promoted from
     UNKNOWN tail 2026-07-05" block in STEP2-trust-tiers.md and the extended `editor` predicate
     in STEP2-classification-queries.md. New EDITOR total after promotions: 12,935 rows
     (DB-verified against `pictureorganizer_parallel`).
2. **Apply V7** to parallel: `mvn liquibase:update -Dliquibase.url=...parallel...` (additive, idempotent). **DONE 2026-07-05** — both `classification_confidence` (varchar 16 nullable) and `classification_evidence` (varchar 255 nullable) columns present on `media_file_version`; all 391,265 rows backfilled to NULL; both changesets recorded EXECUTED in `databasechangelog`.
3. **Build sibling/`main_id` grouping** (was 0 rows) — needed for sibling links AND for the
   only viable RAW-DST detector (ARW vs its JPG sibling by shotnumber+capture+basename).
   **DONE 2026-07-05.** Sibling-key: `(LOWER(basename), shotnumber, MIN(exif_digitized_date) across the media_file's versions)`. Ranking within group: RAW extension (ARW/DNG/NEF/TIF) → higher pixel count → lowest `media_file.id` tie-break. **Same-extension pairs excluded** (owner 2026-07-05, see item 3b): 264 ARW+ARW, 312 JPG+JPG (mostly `.jpg` vs `.JPG` case-collision), 1 ARW+JPEG — investigation showed these share the same `odid` (mediaHash) but got split into two `media_file` rows by a Step-1 concurrency bug. Applied result: 12,735 sibling groups (12,734 ARW+JPG main=ARW, 1 ARW+JPEG main=ARW) → 25,470 rows with `standalone=FALSE` + 12,735 `main_id` links; 166,250 lone-with-signals → `standalone=TRUE` (includes the 8,719 formerly-stale FALSEs that had signals + the 576 excluded same-ext members); Bucket C empty (no missing-signal-with-FALSE rows); 164,011 missing-signal rows untouched (preserved as NULL). Post-state on parallel: FALSE 25,470 / TRUE 305,940 / NULL 24,321 / main_id populated 12,735. Invariants all passed (no self-loops, no dangling main_id, every main is `standalone=FALSE`).
3b. **Step-1 media_file duplicate-creation fix.**
   `MediaFileInstanceService.readMediaFileInstance` (lines ~681–691) is subject to a race in the
   multi-threaded scan: two threads processing byte-variants of the same photo can both see
   `getMediafileByImage(mediaHash, type, shotnumber)` return null (the other's insert not yet
   committed / not visible), and both create a fresh `media_file` — instead of one media_file
   with two versions linked by `parent_id`. The code even anticipates the mismatch (line ~685
   logs `notes += " New versions ... MediaFile doesn't match ..."`) but doesn't resolve it, and
   the DB has no unique constraint on `(image_id, file_type, shotnumber)` in `media_file`. Also of
   note: `getMediafileByImage` is called twice with identical args (lines 683 + 686 — a known
   copy-paste bug from the earlier handoff's "readMediaFileInstance cleanups" section).
   **Repair PARTIAL DONE 2026-07-05.** True scope discovered mid-repair: 27,258 dupe groups /
   30,558 loser media_files (much bigger than the initially-estimated 576 — the earlier figure
   came from a filename-based sibling probe, not the odid-based identity). Every group shares
   `(image_id, file_type, shotnumber)` with sentinel odids (X…/Z…) excluded, using NULL-safe
   comparison on `shotnumber` (per owner: NULL = default "not a bracket", was introduced to
   distinguish bracketing). Group sizes 2/3/4/5 (24,274 / 2,672 / 308 / 4). Merge algorithm:
   winner = lowest media_file.id per group; re-pointed 30,558 versions' `media_file_id`,
   30k+ instances' direct `media_file_id` FK, and any `main_id` referencing losers (0 empirically);
   deleted the 30,558 losers. Post-state on parallel: media_file 325,173 (was 355,731); versions
   391,265 unchanged; instances 1,128,568 unchanged; 0 remaining dupes; 0 orphans. Invariants
   verified.
   **Still open:** (a) the DB-level unique constraint that would prevent future dupes — deferred
   pending the multi-image identity model (owner call: today's schema explicitly supports
   multi-image-per-version via `media_image` and `MediaType {MAIN, THMB}` extensible to `SEQ`;
   locking in `UNIQUE(image_id, file_type, shotnumber)` on `media_file` now would downgrade
   that flexibility, so the constraint waits until multi-image identity is designed);
   (b) the application-level serialization in `readMediaFileInstance` (lock on `mediaHash.intern()`
   around find-or-create) to close the ongoing race — not yet implemented, Java code change TBD;
   (c) the duplicate-lookup copy-paste at lines 683/686 (also TBD).
4. **Apply the classifier** — DONE 2026-07-05. Ran the canonical single-pass UPDATE from
   `STEP2-classification-queries.md` against `pictureorganizer_parallel` on the post-merge state
   (325,173 media_files, 391,265 versions). Result:
     - ORIGINAL: 335,039 · DESCENDENT: 36,740 · INVALID: 12,234 · UNKNOWN: 7,098 · non-media
       untouched: 154. Total 391,265 ✓. Numbers reconcile against `STEP2-rule-analysis.md`'s
       projected shape (small ~50-row shifts from the 2026-07-05 EDITOR promotions demoting
       a few more into DESCENDENT).
   Then R2 parent-linkage: for each DESCENDENT, the earliest ORIGINAL sharing the same real
   (non-sentinel) mediaHash was wired via `parent_id` + `parent_evidence='HASH'`, tie-broken by
   `exif_digitized_date` → `date_stored_utc` → `id`. Result: 20,755 DESCENDENTs got a parent;
   15,985 stayed orphan (no ORIGINAL in cluster). Invariants: no self-parents; every parent is
   classified ORIGINAL.
   Then V7 confidence + evidence populated per `STEP2-trust-tiers.md` rules:
     - ORIGINAL/HIGH 294,688 (backup anchors — non-video with DATES_CONSISTENT)
     - ORIGINAL/MEDIUM 40,351 (video, flat MEDIUM per owner; image without corroborating date)
     - DESCENDENT/HIGH 20,755 (has parent — full lineage)
     - DESCENDENT/LOW 15,985 (orphan — Step-3 gate before backup, owner 2026-07-05)
     - INVALID/NULL 12,234 · UNKNOWN/NULL 7,252 (not-assessed)
   Evidence CSV coverage: 371,779 ORIGINAL/DESCENDENT rows have evidence, 0 missing, 0 wrongly
   set on INVALID/UNKNOWN. Top combos: `FIRMWARE,CAMERA,DATES_CONSISTENT` (161,476),
   `FIRMWARE,CAMERA,DATES_CONSISTENT,RAW` (133,212 — RAW trust backbone),
   `MODIFY_NE_ORIGINAL,HAS_PARENT` (20,005), `EDITOR,MODIFY_NE_ORIGINAL,ORPHAN` (8,846),
   `VIDEO_CAMERA` (8,482), `VIDEO_REALHASH` (5,330).
   Result: **294,688 rows are now backup anchors** (ORIGINAL/HIGH) — the trustworthy set for the
   Step-2 baseline-backup goal. See `STEP2-classification-queries.md` for the SQL and
   `STEP2-trust-tiers.md` for the confidence rules.
5. **Multi-parent / panorama** lineage gap — still deferred (single `parent_id` only).
6. **Commit** the session's work (nothing committed yet) once owner is happy.

## Environment / how to run

- JDK 25, local MySQL `picture`/`picture`; client `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe`.
  Bash tool: single-quote the path, no leading `&`, append `2>&1 | grep -v "Warning"`.
- **Don't chain Bash with `&&`/`;`** (one command per call). Single-quote Windows paths.
  **Don't commit without asking.** `Co-Authored-By: Claude Opus 4.8 (1M context) <noreply@anthropic.com>`.
- Working schema = `pictureorganizer_parallel`. `mvn -q compile` / `mvn test` (needs MySQL).
- Key columns: `media_file_version`(filehash, software, exif_modify_date, exif_digitized_date,
  invalid, parent_id, parent_evidence, classification, classification_confidence,
  classification_evidence, media_file_id); `image`(odid=mediaHash [byte hash, format-specific],
  camera_make/model/serial, pixel_w/h; date_taken/date_corrected/orientation are NULL here);
  `media_image`(media_file_version_id, image_id, media_type MAIN[only], exif_hash[58%], orientation);
  `media_file`(main_id[0 rows], shotnumber[54%], standalone, original_filename, original_version_id).
- mediaHash cluster join: `media_file_version → media_image(media_type='MAIN') → image.odid`;
  sentinel odids `XXXXX%`/`ZZZZZ%` never cluster.
