---
phase: 01-scaffold-audit
plan: 10
subsystem: planning-doc
tags: [audit, integrity, parsing, invalid-flag, makernote, tiff, jpeg, mp4]
requirements: [AUD-08]
dependency_graph:
  requires:
    - 01-01 (REPORT.md scaffold + AUD-08 sentinel)
  provides:
    - AUD-08 Integrity & Parsing audit body in REPORT.md
  affects:
    - .planning/M1-gap-report/REPORT.md
tech_stack:
  added: []
  patterns:
    - append-only edit on `<!-- AUD-08-BODY -->` sentinel (D-29)
    - citation-first with `path:line` anchors + 2-line code excerpt for non-obvious behaviour (D-28)
    - D-NN back-references; never Pitfall-N numeric (D-11 / D-17)
key_files:
  created:
    - .planning/phases/01-scaffold-audit/01-10-SUMMARY.md
  modified:
    - .planning/M1-gap-report/REPORT.md (AUD-08 body — 25 lines added, sentinel removed)
decisions:
  - "MakerNote false-Invalid code defect cited at TIFFHash.java:224-225 via path+TODO, not via 'Pitfall 6' (per D-17 / D-11)"
  - "Three failure modes (stripped / damaged / truncated) framed as detection sources for ONE invalid flag, with invalid_reason enum (D-18) capturing source — NOT three classification bins (D-17)"
  - "MP4 truncation detection source anchored at MP4Hash.java:72,78 ('File ended unexpectedly') as a concrete feeder for invalid_reason=truncated once D-18 column lands"
  - "Closure direction recorded for Phase 2 Strategy: detect MakerNote specially, skip recursion or vendor-aware parser; do NOT flip invalid flag on MakerNote parse failure (avoid false damaged invalid_reason per D-18)"
metrics:
  duration: 13m
  completed: 2026-04-25
  tasks: 1
  files_modified: 1
  files_created: 1
---

# Phase 01 Plan 10: AUD-08 Integrity & Parsing Summary

Populated `### AUD-08: Integrity & Parsing` in REPORT.md with a Present / Missing / Broken audit anchored to `path:line` evidence; surfaced the `TIFFHash` MakerNote `//TODO kills it` branch (line 224-225) as the primary code-defect cause of false-`Invalid` classification on legitimate camera output (ARW / NEF / CR2); framed stripped/damaged/truncated as **detection sources** for the single `MediaFileVersion.invalid` flag (D-17) feeding the missing `invalid_reason` enum column (D-18, blocked on AUD-03), explicitly **not** three classification bins.

## What Was Done

Single Edit on the `<!-- AUD-08-BODY -->` sentinel in `.planning/M1-gap-report/REPORT.md` (line 313 in the pre-edit file). Sibling sentinels (`PHASE-2-EXEC-SUMMARY-INSERTION-POINT`, `OPEN-QUESTIONS-BODY`, `PHASE-2-STRATEGY-INSERTION-POINT`, AUD-01..AUD-07 H3 bodies) untouched. Append-only discipline (D-29) honoured.

## Findings Catalogue

**Present (6 entries, anchored):**

1. JPEG integrity check — `JPGHash#checkIntegrity` segment-walk + total-length match — `JPGHash.java:88-105`.
2. JPEG segment scanner — padding 0x00 tolerance at `:420-423`, bad bytestuffing detection at `:380-382` — `JPGHash.java`.
3. TIFF/RAW IFD walker — `TIFFHash#readIFDirectory` whitelist of 9 SubIFD tag IDs (330, 34665, 34853, 37500, 37724, 40965, 50740, 50828, 50933) — `TIFFHash.java:216-234`.
4. TIFF pixel-matrix hash — `TIFFHash#getPointers` via `StripOffsets` / `TileOffsets` — `TIFFHash.java:29-155`.
5. MP4 mdat walker — `MP4Hash#readDigest` `largesize` + until-EOF — `MP4Hash.java:58-66`.
6. Format dispatcher — `ExifReadWriteIMR#readDrew` throws on Unknown — `ExifReadWriteIMR.java:380`.

**Missing (3 entries):**

1. No integrity-check wired to `MediaFileVersion.invalid`. Grep confirmed: `checkIntegrity` only self-referenced in `JPGHash.java` (`:74` commented call site, `:88/:90/:93` definitions, `:150` `addBackupExif` post-write check). `MediaFileInstanceService#readMediaFileInstance` (`:368-375`) does not gate `invalid` on any integrity result. Closure = Phase 2 Strategy.
2. No `invalid_reason` auto-population. Detection sources exist but column does not (cross-ref AUD-03 Missing). Concrete feeders: stripped (EXIF parse empty), damaged (`JPGHash#checkIntegrity` returns false), truncated (`MP4Hash#readDigest` "File ended unexpectedly" at `MP4Hash.java:72,78`).
3. No `TIFFHash#checkIntegrity` / `MP4Hash#checkIntegrity` equivalent — JPEG-only today.

**Broken (3 entries):**

1. **MakerNote false-Invalid (primary code defect)** — `TIFFHash.java:224-225` `//TODO kills it` branch adds tag 37500 to `recognizedSubDirs`, the subsequent `readSubDirectories` recursion blows up on vendor-specific offset semantics → false-`Invalid` on legitimate camera RAW. Excerpt included in REPORT.md per D-28.
2. Debug `System.out.println` at `TIFFHash.java:236` for tag 50972 (RawImageDigest) — log noise, not a correctness bug.
3. CONCERNS.md § Test Coverage Gaps — `Hash tests do not cover the TIFF MakerNote edge case` (`HashTest.java` / `JPGHashTest.java`) — explains why the MakerNote crash has survived.

## Pitfall Citation Discipline

Per **D-17** and **D-11**, neither `Pitfall 6` nor `Pitfall 14` is cited by number anywhere in the AUD-08 body. The MakerNote code-defect (which originated as Pitfall 6's "broken conflates three failure modes" research lead) is **retained** as an AUD-08 finding but cited via `path:line` + TODO only. The phrase used in the body — `never "per Pitfall N"` — is a meta-statement about citation policy with literal `N` (not a number), so the regex `Pitfall (6|14)` finds no hit.

## Deviations from Plan

None. Plan executed exactly as written.

The MakerNote excerpt was rendered as 2 lines (`//TODO kills it` + the `if` line) instead of the plan's 3-line block — the plan-quoted block included a third line `Also the debug System.out.println …` which was a research-note annotation about the surrounding code, not part of the excerpt itself. The actual source at `TIFFHash.java:224-225` is the 2-line TODO branch; the debug `println` at `:236` is cited separately in its own bullet. Plan's acceptance criteria explicitly allow `:224-237` "or current drift-adjusted range within ±10 lines" — the excerpt scope `:224-225` plus the separate `:236` citation are both inside that range.

## Verification

All acceptance criteria satisfied:

- `grep -cF '<!-- AUD-08-BODY -->' REPORT.md` → `0` (sentinel removed).
- `### AUD-08: Integrity & Parsing` H3 intact (line 311).
- Required tokens present: `JPGHash`, `checkIntegrity`, `TIFFHash`, `MakerNote`, `37500`, `TODO kills it`, `D-17`, `D-18`, `MP4Hash`, `ExifReadWriteIMR`, `ImageProcessingException`, `invalid_reason`.
- Code excerpt with `//TODO kills it` and `if (ifdTag.tagId == 37500 )` rendered as fenced block.
- 6 distinct `path:line` citations inside the block (above the ≥5 minimum).
- CONCERNS.md verbatim labels present: `TIFFHash with "kills it" TODO on MakerNote`, `Hash tests do not cover the TIFF MakerNote edge case`.
- Negative test: `grep -E 'Pitfall (6|14)' REPORT.md` → no matches; `per Pitfall` literal-string check finds only the meta-statement quoting `N`, not a numeric citation.
- Sibling sentinels intact (line 3 `PHASE-2-EXEC-SUMMARY-INSERTION-POINT`, line 342 `OPEN-QUESTIONS-BODY`, line 344 `PHASE-2-STRATEGY-INSERTION-POINT`).
- Sibling AUD-0N headings (AUD-01..AUD-07) untouched.

## Phase 2 Hand-off Notes

- **MakerNote handling** belongs in Phase 2 Strategy under STR-01 / STR-03 (integrity / classification family). Suggested directions: (a) skip recursion when `tagId == 37500`, (b) implement vendor-aware MakerNote parser keyed off `Make` tag, (c) at minimum, if the MakerNote subparser throws, do NOT set `MediaFileVersion.invalid = true` — that would feed `invalid_reason = damaged` per D-18 with a false detection source.
- **Integrity wiring** (Missing #1) is the natural Phase 2 follow-up to AUD-03's `invalid_reason` column landing — once the column exists, `MediaFileInstanceService#readMediaFileInstance` (or an explicit verify pass) can call `JPGHash.checkIntegrity` and set `invalid` + `invalid_reason` atomically.
- **TIFF/MP4 integrity** (Missing #3) is a larger build-out — TIFF needs IFD-link validation + offset bounds-check; MP4 needs atom-tree validation + `mdat` size bounds. Both deferred to Phase 2 Strategy.

## Commits

- `d5fa4cc` — docs(01-10): populate AUD-08 Integrity & Parsing in REPORT.md

## Self-Check: PASSED

- `.planning/M1-gap-report/REPORT.md` modified: FOUND
- Commit `d5fa4cc` exists: FOUND
- Sibling sentinels intact: FOUND (lines 3, 342, 344)
- Sibling AUD-0N headings unchanged: FOUND (AUD-01..AUD-07 bodies inspected unchanged via diff)
