# Data-State Audit (DATA-*) — Baseline Scan Results

**Produced:** 2026-06-19, from the executed Step-1 baseline scan.
**Source schema:** `pictureorganizer_parallel` (throwaway; both production drives D: + E: scanned, 0 errors).
**Status of this audit in the roadmap:** REQUIREMENTS.md deferred DATA-01/02/03 to a "future data-state audit." Step 1 ran the scan, so those answers now exist; this file records them. All figures are read-only COUNT/GROUP BY over the parallel schema.

> Caveat: this is the *parallel* (validation) schema, not prod. Prod `pictureorganizer` has not received the baseline scan.

## DATA-01 — Inventory & bin populations

| metric | value |
|---|---|
| physical files (media_file_instance) | 1,128,568 |
| unique contents (media_file_version) | 391,265 |
| redundant copies | 737,303 (65%) |
| images | 308,301 |
| folders | 5,606 |

**By file type (unique contents):** JPG 237,095 · RAW 134,206 · VID 13,992 · DEF 5,972.
*(`RAW` here includes TIFF — `.tif` scans are classified RAW. `DEF` = other/unrecognized extension.)*

**Invalid (12,234 contents ≈ 3.1%), via `invalid_reason`:**

| reason | contents | notes |
|---|---|---|
| STRIPPED | 11,842 | JPGs with EXIF removed (downloads/edits/exports). Not corruption — lost provenance. |
| DAMAGED | 348 | 177 video, 164 "RAW" (actually `.tif` scans), 7 JPG. |
| TRUNCATED | 44 | JPGs cut off before EOI. |

Coverage of the Step-1 columns (confirms by-design behaviour, not gaps):
- `exif_hash` populated for 225,213 / 391,265 (58%) — valid JPGs only (RAW read-only, STRIPPED/DEF have none).
- `invalid_note` = NULL for all invalid rows — note is for manual/Step-3 detail; the auto signal is `invalid_reason`.
- `parent_id` / `parent_evidence` = 0 across all versions — lineage is Step 2/3, not the digest.
- `xmp_history_count` = NULL — deferred per IMPLEMENTATION-CHECKLIST.

## DATA-02 — Source-device inventory (seeds Step-2 trust tiers)

Top devices by image count (with body-serial coverage):

| make | model | images | with serial |
|---|---|---|---|
| SONY | ILCE-5100 | 87,516 | 87,184 |
| SONY | ILCE-6500 | 61,410 | 60,433 |
| SONY | ILCE-6000 | 32,205 | 32,057 |
| Nokia | Lumia 1020 | 18,480 | 0 |
| *(none)* | *(none)* | 16,637 | 0 |
| FUJIFILM | FinePix S5800 S800 | 16,175 | 16,021 |
| Apple | iPhone SE | 11,010 | 0 |
| SONY | ILCE-7C | 10,362 | 10,189 |
| Apple | iPhone SE (1st generation) | 9,991 | 0 |
| SAMSUNG | GT-I9195I | 5,561 | 0 |

- **Sony Alpha–dominated**: ILCE-5100/6500/6000/7C ≈ 191k images.
- **Body serial is captured only where the camera writes it** — Sony + Fujifilm yes; phones (Nokia/Apple/Samsung/Sony Ericsson) write none. → serial is a per-brand trust signal, not universal.
- **16,637 images have no make/model** — screenshots / downloads / heavily-stripped exports; likely overlap with STRIPPED.

## DATA-03 — Drive / backup-location overlap

- 2 drives scanned (D:, E:).
- **E: is essentially a mirror of D:** — 333,952 of 391,265 unique contents (85%) exist on **both** drives. The copies-per-content mode is exactly 2 (one per drive).
- Copies-per-content distribution (long tail to 15): 1 copy → 33,117 contents; 2 → 226,526; 3 → 35,636; 4 → 41,167; 5–10 → ~54k; 11+ → ~900.
- **DAMAGE asymmetry:** 164 damaged `.tif` scans on D: vs only 2 on E: (those scans weren't mirrored); video damage (~171/172) and STRIPPED JPGs appear on both drives.

## Open questions surfaced (for Step 2 / verification)

1. Are the 348 DAMAGED files genuine corruption or parser/TIFF-guard false positives? `.tif` and video especially — worth re-opening a sample against the real bytes (note: `invalid_note` is empty, so the DB alone won't say why).
2. The 16,637 no-make/model images — confirm they're screenshots/downloads vs stripped originals (cross-check against STRIPPED set).
3. Whether to treat E: as a redundant mirror (collapse after verification) — feeds the v2 dedup work, gated on two-phase verification.
