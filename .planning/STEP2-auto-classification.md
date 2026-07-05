# Step 2 — Auto-Classification (DRAFT)

**Drafted:** 2026-06-19
**Anchored to:** `IMPLEMENTATION-CHECKLIST.md` Step 2 · `DATA-STATE-AUDIT.md` · `M1-gap-report/REPORT.md` (`### classification`, `### lineage`)
**Scope:** A DB-only pass over the Step-1 columns that fills the 4-bin classification and the lineage edges, leaving genuinely ambiguous cases as a *persistent* UNKNOWN for Step-3 human review. **No file I/O** — every signal already lives in the DB.

> Run against `pictureorganizer_parallel` first (validate), then against the production baseline once it's promoted. All figures below are from the parallel data-state audit.

## Objective & invariants

- **DB-only.** Never re-read the ~1.1M files; operate purely on Step-1 columns.
- **Non-destructive.** Set classification / parent columns only; never move or delete. (Dedup is v2, gated on two-phase verification.)
- **UNKNOWN is a recorded, sticky state** (CLS-04) — distinguish "decided Unknown" from "not yet processed", and never collapse Unknown into Original/Descendent under pressure.
- **Human-in-the-loop.** Auto-classify only the unambiguous; everything else is queued for Step 3. The human reviews the *rules/seed lists*, not every file.
- **pHash is a proposer only**, never a classifier (pitfalls research).
- **Idempotent & decision-preserving.** Re-runnable; only promotes `UNKNOWN → decided`; never overwrites a row a human decided (guard on `parent_evidence = MANUAL` / a manual marker).

## Schema additions (Liquibase V6 + V7)

The 4 bins need an explicit home so UNKNOWN is persistent (CLS-04). Invalid already lives in `invalid`/`invalid_reason`; Original/Descendent/Unknown otherwise have no column.

- **V6** — `classification` varchar(16) NOT NULL DEFAULT `UNKNOWN` on `media_file_version` (`@Enumerated(STRING)` Classification). *Applied.*
- **V7** — the **confidence axis** (trust over coverage; see `STEP2-trust-tiers.md`):
  - `classification_confidence` varchar(16) NULL — `HIGH`/`MEDIUM`/`LOW`; NULL = not yet assessed. Only HIGH originals are backup anchors.
  - `classification_evidence` varchar(255) NULL — CSV of evidence codes (`FIRMWARE,CAMERA,DATES_CONSISTENT,RAW` | `EDITOR,TIMESHIFT_DST,TIMESHIFT_SYNC,MODIFY_NE_ORIGINAL,XMP_HISTORY,ORIENTATION` | `HAS_PARENT,ORPHAN`) — the audit trail for each UPDATE.
- (`parent_id`, `parent_evidence` already exist for the lineage edge.)
- Both ship in the single-source Liquibase changelog — `mvn liquibase:update` applies V6+V7 to parallel and prod alike; entity gets the `@Enumerated(STRING)` fields so `validate` matches.

> **ORIGINAL = byte-identical to the device file (D-09).** Any post-capture edit — including a pure timestamp change — is a DESCENDENT. The known-modification clues (`STEP2-known-modifications.md`) are the content/metadata lens on this; the EDITOR list is the software-string lens. Confidence is *how sure we are*, never a loosening of this rule.

## Inputs (all populated by Step 1)

| signal | column |
|---|---|
| full-byte identity | `media_file_version.filehash` |
| visual identity (mediaHash) | `image.odid` (via `media_image`, `media_type='MAIN'`) |
| per-image EXIF hash | `media_image.exif_hash` |
| device | `image.camera_make` / `camera_model` / `camera_serial` |
| writer | `media_file_version.software`, `exif_modify_date`, `exif_digitized_date` |
| fault | `media_file_version.invalid` / `invalid_reason` |
| location / time | `media_file_instance` → `folder.drive_id`, `date_mod`; `date_stored*` |

## Lineage model (grounded in the data)

A **lineage cluster** = all versions sharing one image identity (`image.id` = odid+type), joined `media_file_version → media_image(MAIN) → image`. Same mediaHash, possibly different `filehash` = same picture, different bytes = original-vs-descendant candidates.

Observed distribution (parallel):
- 251,977 single-version images (no lineage to infer).
- **~56,300 multi-version images** (2→46,767 · 3→7,339 · 4→2,201 · 5–9→tiny) = the descendant working set.
- **Sentinel-odid buckets — never form lineage (confirmed 2026-06-19).** The mega-"images" are placeholder mediaHashes, not real clusters:
  - `XXXXX…X` (+ type) = unhashable/invalid bucket: the 170 mp4 / 164 Sirona `.tif` / 51 Sony-Ericsson versions are **all already `invalid=1`** → R0 carries them to INVALID.
  - `ZZZZZ…Z` (type `n/a`, 14,457 versions, **`invalid=0`**) = files with **no computed mediaHash** that passed as valid. No visual identity ⇒ not lineage-classifiable ⇒ **UNKNOWN**, plus a data-quality flag for Step-3 / a Step-1 follow-up (why no mediaHash? likely HEIC/unsupported on iPhone 5).
  - **Rule:** cluster on *real* mediaHash only; exclude any sentinel odid (`X…`, `Z…`, EMPTYHASH-style) and any cluster above a sanity cap from auto-lineage.

**Two distinct link types — do not conflate:**
- **Sibling link** — `media_file.main_id` (self-ref to the "main") + shared `shotnumber`: the *same capture in different representations* — RAW+JPG, Live-Photo (still+video), in-camera-HDR brackets. Different mediaHash; **all siblings are ORIGINAL**.
- **Version link** — `media_file_version.parent_id`: *same mediaHash, different bytes* (edit / re-save). Original → DESCENDENT.
- Data note: the scan populated `shotnumber` (191,720) and `standalone` (181,733) but **left `main_id` NULL (0 rows)** — the sibling pointer is not wired yet, so Step 2 populates it. Sibling group = same **capture date + `shotnumber` + base filename**; **main = RAW > HDR > highest resolution** (`pixel_width × pixel_height`); others point at the main via `main_id` (`standalone=0`), lone files keep `standalone=1`.
- **Sibling-key locked 2026-07-05:** `(LOWER(basename), shotnumber, MIN(exif_digitized_date) across the media_file's versions)`. `original_version_id` is 0 rows populated (surprise — the column exists but the scan never wrote it), so the temporal anchor comes from MIN(exif_digitized_date) across each media_file's versions (they all describe the same photo so this converges). Empirical shape on parallel: 13,311 groups, all size 2, 96% ARW+JPG. No HDR-bracket-sized groups (bracketed shots have different shotnumbers).
- **Same-extension pairs EXCLUDED from sibling grouping (owner 2026-07-05).** Investigation of 264 ARW+ARW / 312 JPG+JPG / 1 ARW+JPEG groups showed both members share the *same* odid (mediaHash) — i.e. they are the SAME photo, split into two `media_file` rows by a **Step-1 concurrency bug** in `MediaFileInstanceService.readMediaFileInstance` (two threads' `getMediafileByImage` both returned null before either had committed → both created a fresh media_file instead of one media_file with two versions linked by `parent_id`). Not siblings; a data-integrity artifact. Sibling grouping restricts to **heterogeneous-extension groups only**. The 1,152 affected media_files stay `standalone=TRUE` until the Step-1 fix collapses them. Tracked in `.claude/STEP2-HANDOFF.md` item 3b as the next goal — do not build the classifier on top until it's resolved (double-counts originals for those 576 photos).

## Trust tiers (seeded from DATA-02)

Two owner-reviewed seed lists (config/table, not silently hardcoded):

1. **`software` → {FIRMWARE, EDITOR, UNKNOWN}.** From the real distribution:
   - FIRMWARE (Original signal): `ILCE-* v*` (Sony Alpha), `Digital Camera FinePix * Ver*` (Fuji), `DSC Firmware *`, phone build-IDs (`I8190N*`, `I9195I*`, `I9192*`), `Windows Phone`, bare iOS versions (`12.2`, `12.1.4`).
   - EDITOR / non-camera (Descendent signal): `Image Data Converter *` (Sony RAW converter), `Picasa *`, `ACD Systems *`, `Microsoft Windows Photo Viewer *`. **A viewer is not a camera, so any version it wrote is a derived version** (owner decision 2026-06-19). **Exception — `Nokia RAW-to-DNG converter` is NOT an editor**: it is the Lumia's original RAW deliverable ⇒ ORIGINAL-producing (owner decision 2026-06-20). So don't blanket-match `*converter`.
2. **`make`/`model` → device trust tier.** Serial-writing brands (Sony, Fuji) rank higher than phones (no serial). 16,637 images have no make/model → lowest tier.

## Classification rules (ordered — each builds on the prior)

Each rule also sets `classification_confidence` + appends `classification_evidence` codes (V7).

- **R0 — carry Invalid.** `invalid=1` → `classification=INVALID` (reason already set in Step 1). 12,234 rows.
- **R1 — Originals & siblings.** A FIRMWARE-written version (software ∉ EDITOR) with make/model present, not invalid, **and no touch-evidence** → `classification = ORIGINAL`. Confidence = **HIGH** when EXIF dates are present & consistent (`DATES_CONSISTENT`), else **MEDIUM** (date missing); evidence `FIRMWARE,CAMERA[,DATES_CONSISTENT][,RAW]`. Multiple firmware originals of one capture (RAW+JPG, Live Photo, in-camera HDR) stay ORIGINAL and are **sibling-linked via `main_id`** (group by capture date + `shotnumber` + base filename; main = RAW > HDR > highest resolution), never `parent_id`.
- **R1-video — video originals (format-aware).** *(Approved 2026-07-05.)* Video is rarely edited and its provenance signals are split by container: MP4/3GP get a **real odid** but no make/model/software/dates; MOV/AVI/MPG/MTS get **no odid (sentinel)** but usually carry make/model. So **do not gate video on `camera_make`** — a valid video with **real odid OR make/model** ⇒ `classification = ORIGINAL` (evidence `VIDEO_REALHASH` / `VIDEO_CAMERA`). Only damaged ones (R0) stay INVALID; any with an edit signal go DESCENDENT. Recovers ~13,766 versions that the image-gate wrongly left UNKNOWN. **Extension set (locked):** `MP4, MOV, MTS, AVI, 3GP, MPG, M4V, WMV, MKV, FLV, M2TS, VOB` — the extras beyond the five observed in parallel (MOV/MP4/MTS/AVI/3GP) are zero-row today but future-proof the rule. **Confidence: flat `MEDIUM`** regardless of hash quality — video always lacks the image-side corroboration (`DATES_CONSISTENT`, `ORIENTATION`, `XMP_HISTORY`), so it never earns HIGH; sentinel-hash MOV can't be visually deduped anyway. Videos never anchor a backup (only HIGH originals do).
- **R1b — Time-shift / touch demotion (D-09).** A version that would otherwise be R1-ORIGINAL but shows a touch signal — `exif_modify_date`≠`date_taken` (whole-hour → `TIMESHIFT_DST`, minute → `TIMESHIFT_SYNC`), `xmp_history_count>0` (`XMP_HISTORY`), or an orientation-flip (`ORIENTATION`) — is a **DESCENDENT**, not a low-confidence original. Persist the offset in `image.date_corrected`.
- **R2 — Descendants.** An EDITOR-written (non-camera) version, or an R1b-demoted version, inside a real cluster that contains ≥1 firmware ORIGINAL → `parent_id` = a firmware original (tie-broken by earliest `exif_digitized_date` then `date_stored`), `parent_evidence = HASH`, `classification = DESCENDENT`, `confidence = HIGH`, evidence `…,HAS_PARENT`. A cluster with **no** firmware original (all editor/unknown) → DESCENDENT with `ORPHAN` when the touch-evidence is positive, else UNKNOWN for Step 3. *(Owner 2026-07-05: orphan-DESCENDENT is **not an automatic backup anchor** — `confidence = LOW`, and Step-3 human review gates any backup treatment. Same rule applies to lone DNGs written by an editor when the source RAW is not in the library — no DNG-specific carve-out; **orphan-DNG inherits orphan-DESCENDENT.** Nokia RAW-to-DNG output is unaffected — its software is NOT in the EDITOR set (owner 2026-06-20), so it's R1-ORIGINAL, not R2.)*
- **R3 — Invalid propagation.** Descendants of an INVALID/STRIPPED root are surfaced as needing a healthy alternative via a *derived query* (no stored flag — see remaining Q1).
- **R4 — Unknown (sticky).** Everything R0–R3 didn't decide stays UNKNOWN: no-provenance singletons (no make/model, EDITOR-only, or STRIPPED), degenerate buckets, ambiguous clusters. Recorded explicitly, queued for Step 3.

## Cross-drive healthy-alternative (backup readiness)

Read-only query per logical `media_file`: which byte-healthy (`invalid=0`) instances exist and on which drives. Surfaces files with ≥2 independent healthy copies (backup-safe) vs single-copy-at-risk. Context: 85% of contents already exist on both D: and E:. Feeds Step-3 UI and v2 dedup (never auto-deletes here).

## Outputs

- `media_file_version.classification` populated for all rows.
- `parent_id` / `parent_evidence` set for unambiguous descendant edges.
- Owner-reviewed trust-tier seed lists (software + device).
- Step-3 review queues: ambiguous clusters, degenerate buckets, no-provenance singletons, invalid-with-no-healthy-alternative.

## Ordering / dependencies

1. V6 `classification` column applied (Liquibase) + entity field; `validate` green.
2. Owner reviews/locks the two seed lists (the only human gate before the bulk UPDATE).
3. Build lineage clusters → R0…R4 as a sequence of JPQL/SQL UPDATEs (idempotent, decision-preserving).
4. Validate counts on parallel; eyeball a sample of each bin; then run on the promoted production baseline.

## Decisions (resolved 2026-06-19)

- **Q1 Sentinel buckets** — confirmed: `X…` odids are the already-`invalid` bucket; `Z…` (14,457, `invalid=0`) are files with no mediaHash. Cluster on real mediaHash only; sentinels never form lineage (see Lineage model).
- **Q2 Stored classification** — YES, add the `classification` ENUM column (default UNKNOWN).
- **Q5 Viewer software** — Windows Photo Viewer is not a camera ⇒ EDITOR ⇒ its versions are DESCENDENT.
- **Q6 Where to run** — `pictureorganizer_parallel` (no prod promotion yet).
- **Q3 Device-class multi-originals** (in-camera HDR, Live Photo, iCloud Optimize, messenger re-encode) — **all ORIGINAL**, and **sibling-linked via `main_id`/`shotnumber` (the RAW+JPG mechanism), NOT via `parent_id`** (owner decision 2026-06-19). Reserve `parent_id` for genuine edit/re-save lineage.
- **Q7 HEIC / no-mediaHash (`Z…`) files** — **left out for now**; HEIC is unsupported, so these stay UNKNOWN and are not investigated this step.
- **Q4 "Rehoming candidate"** — **derived query, no column** (join over `invalid` + cross-drive availability). Computed at Step-3 time; nothing to keep in sync.
- **Q8 Sibling link** — **Step 2 populates `main_id`** (currently 0 rows). Sibling group = same **capture date + `shotnumber` + base filename**. The **main = best version: RAW if present, else HDR, else highest resolution** (`pixel_width × pixel_height`); the rest point at it via `main_id`, `standalone=0`. Lone files keep `standalone=1`.

## Open questions / risks (remaining)

- **MOV-family sentinel hash (scan follow-up).** MOV (8,133), MTS, AVI, MPG all get a **sentinel
  odid** — the scan's hasher produced no real mediaHash for these containers, while MP4/3GP hash
  fine. Not blocking (R1-video classifies them via make/model), but it means no visual dedup/lineage
  for ~8,300 video versions. Investigate whether the hasher can support the QuickTime/MPEG-TS
  containers, or accept as a permanent limitation.
- **HDR detection signal (implementation detail, non-blocking).** The main-selection rule ranks HDR above plain JPG, but the scan has no explicit "is HDR" flag. Need to pick the signal (EXIF scene-type / `software` marker / filename pattern) when implementing R1; until then the rule degrades to RAW → highest-resolution.

*(All prior owner questions resolved 2026-06-19.)*
