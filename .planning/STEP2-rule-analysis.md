# Step 2 — Rule-Set Analysis (empirical, against `pictureorganizer_parallel`)

**Run:** 2026-06-20, read-only, on the 391,265-version scan. Per rule/signal: **how often it
applies**, **whether it overlaps another signal**, **what unique insight it adds.**
Baseline: 391,265 versions · 12,234 invalid · 379,031 valid · 308,301 images.

## ⚠️ First finding — several designed signals are UNPOPULATED in this scan

The rule set assumed columns the Step-1 scan never filled. These rules **cannot run** on this
data as-is:

| signal / rule | column | state |
|---|---|---|
| XMP edit history (`A-xmp`) | `media_file_version.xmp_history_count` | **100% NULL** — dead |
| capture-vs-write coherence | `image.date_taken` | **100% NULL/empty** — dead |
| store the DST offset | `image.date_corrected` | **100% empty** — it's an empty *target*, fine |
| orientation via image | `image.orientation` | **100% NULL** (use `media_image.orientation`, 91.6% filled) |
| thumbnail-vs-main tell | `media_image` THMB rows | **0 THMB rows** — only MAIN exists; dead |

Net: the **capture timestamp (`DateTimeOriginal`) is absent**, so DST/timezone detection in the
strict sense is **not possible here** — we only have `exif_digitized_date` and `exif_modify_date`
(both on the version). XMP-history and thumbnail signals are unavailable.

## Signal-by-signal verdict

### 1. EDITOR software list — frequency MEDIUM, overlaps PARTIALLY, insight MEDIUM
- **Applies:** 16,778 valid versions (4.4%).
- **Overlap:** of those, only 9,548 also show a temporal-edit signal; 7,230 have **no** temporal
  signal (editor wrote but `modify=digitized` or a date missing — confirms *"some editors
  preserve the original date"*).
- **Unique insight:** catches date-preserving editors that the temporal rule misses (those 7,230).
  But it is **not** sufficient alone — see #2.

### 2. Temporal edit (`exif_modify_date <> exif_digitized_date`) — frequency HIGH, overlaps LITTLE, insight HIGH ★
- **Applies:** 33,399 valid versions (8.8%) — *twice* the editor list. (89.9% of files with both
  dates are clean `modify=digitized`.)
- **Overlap:** only 9,548 intersect the editor list. **23,841 are flagged by temporal alone** —
  software is firmware/NULL yet the file was modified after capture.
- **Unique insight:** the single biggest coverage win. Combining editor ∪ temporal raises
  descendant-candidates from 16,778 → **40,619** (×2.4). This is the strongest developed rule.
- **Caveat:** with `date_taken` absent this is "modified after digitized" (generic edit), not
  DST. Magnitude (seconds vs days) not yet bucketed — a refinement.

### 3. DST whole-hour sub-rule (`TIMESHIFT_DST`) — frequency ~ZERO here, insight LOW
- **Applies:** among the 33,399 differing, **13** are whole-hour, **0** at exactly ±1h; 99.8%
  (33,335) are `modify` *after* `digitized` by **non-round** amounts.
- **Verdict:** the DST signature barely exists in this data, and true DST needs the missing
  `date_taken`. Demote `TIMESHIFT_DST` to a curiosity; treat the temporal signal as generic edit.

### 4. shotnumber disambiguation within an odid (the WB-bracket case) — frequency RARE, insight NICHE-but-real ★
- **Applies:** of 190,996 odids carrying shotnumber, **68** map to >1 shotnumber (67×3, 1×2);
  190,928 are 1:1.
- **Verdict:** exactly the over-merge you described (same imagehash, different shot) — but it
  affects only **68 clusters**. odid↔shotnumber is ~1:1 at scale, so shotnumber adds little
  globally, yet is **essential for those 68** to avoid fusing distinct shots as siblings/versions.
  Keep it as a correctness guard in sibling grouping, not a primary classifier.

### 5. Version multiplicity per odid (lineage working set) — frequency defines the problem
- **Single-version odids:** 251,977 (no lineage to infer). **Multi-version:** 56,319
  (2→46,767 · 3→7,339 · 4→2,201 · ≥5→12). The descendant lineage rules (R2/parent_id) only have
  ~56k clusters to work on; everything else is decided by per-version signals alone.

### 6. exif_hash rotation-bridge (same EXIF across different odids) — frequency RARE, insight NICHE
- **Applies:** 78 exif-hash groups span >1 odid (most span 1). A few span many (19,12,11…) — likely
  **degenerate/empty-EXIF**, not true rotation siblings; needs a guard.
- **Verdict:** the "exif_hash re-stitches rotation-split clusters" idea is real but tiny here.
  Also exif_hash is only **58% populated** (225,213/391,265), capping the whole identity-matrix.

### 7. Orientation-flip within an odid — frequency NEGLIGIBLE
- **Applies:** 45 odids have >1 distinct `media_image.orientation`. The within-cluster flip case
  is essentially absent (re-encode rotations change the odid, so they don't show here).

## File-type × assumed-tier breakdown (final, after corrections)

Assumed tier per version using **live** signals only: INVALID (`invalid=1`) → DESCENDENT
(EDITOR software ∪ `modify≠digitized`) → video rule (R1-video) → real-mediaHash + camera
make/model → ORIGINAL, else UNKNOWN. Two corrections found during this analysis are baked in:
**(1) Nokia RAW-to-DNG converter is ORIGINAL-producing, not an editor** (owner 2026-06-20);
**(2) video is format-aware, not gated on `camera_make`** (R1-video).

| Type | Total | ORIGINAL | DESCENDENT | UNKNOWN | INVALID |
|---|---:|---:|---:|---:|---:|
| JPG | 237,012 | 187,264 | 36,612 | 1,267 | 11,869 |
| ARW | 129,849 | 129,849 | 0 | 0 | 0 |
| MOV | 8,133 | 8,131 | 0 | 0 | 2 |
| MP4 | 5,389 | 5,219 | 0 | 0 | 170 |
| PNG | 4,442 | 0 | 0 | 4,442 | 0 |
| DNG | 3,957 | 3,955 | 2 | 0 | 0 |
| GIF | 1,376 | 0 | 0 | 1,376 | 0 |
| TIF | 206 | 0 | 20 | 22 | 164 |
| NEF | 194 | 193 | 1 | 0 | 0 |
| MTS | 166 | 166 | 0 | 0 | 0 |
| AVI | 144 | 139 | 0 | 0 | 5 |
| 3GP | 111 | 111 | 0 | 0 | 0 |
| JPEG | 83 | 14 | 39 | 6 | 24 |
| GPX/PDF/XLSX/DOC… | ~154 | — | — | non-media (ignore) | few |

Reads:
- **RAW (ARW+NEF+Nokia DNG) ≈ 134,000 → ~100% ORIGINAL** — the trustworthy backbone.
- **Video ≈ 13,766 → ORIGINAL** via R1-video; only damaged stay INVALID.
- **JPG**: 79% ORIGINAL / 15% DESCENDENT / 5% INVALID — the working set.
- **PNG+GIF (5,818) → UNKNOWN** (screenshots/graphics; no real mediaHash, no camera).
- **Non-media (GPX/PDF/office) → ignore** (owner 2026-06-20) — exclude from the photo classification.

### Two rule-gaps this surfaced
1. **ORIGINAL gate ≠ `camera_make`.** `camera_make` is spuriously populated even for PDFs/spreadsheets;
   the photo gate must be **real mediaHash present**, and video must bypass the make/model requirement.
2. **MOV-family sentinel hash** — MOV/MTS/AVI/MPG (~8,300) get no real mediaHash from the scan's hasher
   (MP4/3GP do). Recorded as a scan follow-up in `STEP2-auto-classification.md`.

## Takeaways for the rule set

1. **Re-run/extend the scan** if we want the strong signals the design assumed (`date_taken`,
   `xmp_history_count`) — without `date_taken` there is no true original-time anchor.
2. **The temporal `modify<>digitized` rule is the workhorse** (#2): cheap, ×2.4 coverage,
   mostly disjoint from the editor list. Promote it; bucket its magnitude next.
3. **EDITOR list stays valuable** only for the 7,230 date-preserving editors — keep it, but it is
   a complement to #2, not the headline rule it was framed as.
4. **shotnumber / exif_hash / orientation** are **edge-case correctness guards** (68 / 78 / 45
   clusters), not population-scale classifiers. Worth coding for accuracy, not coverage.
5. **exif_hash 58% + only MAIN rows** limit the identity-layer matrix; the metadata-edit row of
   the matrix is only observable on ~58% of versions.
