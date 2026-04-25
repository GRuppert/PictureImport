---
phase: 01-scaffold-audit
plan: 04
subsystem: docs/M1-gap-report
tags: [audit, exif, gap-report, AUD-02]
requires: [01-01]
provides:
  - ".planning/M1-gap-report/REPORT.md § AUD-02 populated with Present/Missing/Broken bullets"
  - "AUD-02 → AUD-05 freeze-set handoff: ExifReadWriteET#updateExif + ExifReadWriteET#createXmp + ExifService#addXmpHistoryEvent + (commented) RenameService#updateExif"
affects: [".planning/M1-gap-report/REPORT.md"]
tech_stack_added: []
tech_stack_patterns:
  - "Append-only single-writer Edit at H3 sentinel `<!-- AUD-02-BODY -->`"
  - "Citation-first per D-28 (path:line + one-line summary, no inline code excerpts)"
  - "D-NN back-references; Pitfall numbers never cited as guards (D-11)"
key_files_created: []
key_files_modified:
  - ".planning/M1-gap-report/REPORT.md"
decisions:
  - "Trusted read fields enumerated per D-13: Make / Model / Device Model Name / Sequence Number / Image Quality"
  - "Likely-rewritten read fields enumerated per D-13: Date/Time Original, exif:DateTimeOriginal, Creation Time, Offset Time Original, Rating, xmp:Rating, Keywords, Windows XP Keywords, Windows XP Title, Orientation, filesystem mtime"
  - "AUD-05 freeze-set handoff list (per D-15): ExifReadWriteET#updateExif (raw file mutation, -overwrite_original); ExifReadWriteET#createXmp (sidecar only — NOT a freeze-set member); ExifService#addXmpHistoryEvent → XmpHistoryWriter.addEvent (file mutation when no sidecar); commented-out RenameService#updateExif (capability live via ExifService.updateExif even though orchestration dormant)"
  - "JPGHash.writeImageHash / writeXmpIntegrity / hasImageHash / readImageHash / addBackupExif flagged as Missing-in-code affordance for GOV-02 per D-25 (NOT an M1 action item)"
  - "No cross-validation consensus across timestamp fields recommended (D-10) — noted in Missing prose for clarity, not as a gap"
metrics:
  duration: ~6m
  completed: 2026-04-25
---

# Phase 1 Plan 04: AUD-02 EXIF Audit Population — Summary

Populate the AUD-02 subsection of `.planning/M1-gap-report/REPORT.md` with Present / Missing / Broken bullets anchored to source under `src/main/java/org/nyusziful/pictureorganizer/**` — splitting read fields into trusted vs likely-rewritten per D-13, enumerating the ExifTool writeback paths that AUD-05 must freeze per D-15, and flagging the unreachable `JPGHash` provenance APIs as a GOV-02 affordance per D-25.

## What was done

- Single `Edit` against `.planning/M1-gap-report/REPORT.md` at the `<!-- AUD-02-BODY -->` sentinel — sentinel removed, replaced by populated AUD-02 body. No other line touched.
- 33 `path:line` citations placed in the AUD-02 block (well above the plan's ≥7 minimum).
- All 23 required tokens present: `ExifReadWriteIMR`, `ExifReadWriteET`, `metadata-extractor`, `ExifTool`, `DateTimeOriginal`, `Make`, `Model`, `trusted`, `likely-rewritten`, `D-10`, `D-13`, `D-15`, `D-25`, `writeImageHash`, `writeXmpIntegrity`, `addBackupExif`, `hasImageHash`, `-overwrite_original`, `addXmpHistoryEvent`, `Sequence Number`.
- All four CONCERNS.md entry names appear verbatim: `Exif write path ExifReadWriteIMR / ExifReadWriteET`, `Hash thumbnail separation`, `Exif tests are prototypes`, `JPG backup-exif "use it" path`.
- `Pitfall 4` / `Pitfall 8` / `per Pitfall` not cited (per D-11 / D-10 / D-11). All citation lifting is via `D-NN`.
- All sibling sentinels intact: `<!-- AUD-03-BODY -->` … `<!-- AUD-08-BODY -->`, `<!-- OPEN-QUESTIONS-BODY -->`, both `<!-- PHASE-2-*-INSERTION-POINT -->` markers.

## Citations made

Anchors verified by Read against the live source tree before the Edit (no drift):

- `Service/ExifUtils/ExifService.java:32-78` — facade surface (readFileMeta / readMeta / getExif / createXmp / updateExif / addXmpHistoryEvent).
- `Service/ExifUtils/ExifService.java:71-78` — addXmpHistoryEvent → XmpHistoryWriter.addEvent.
- `Service/ExifUtils/ExifReadWriteIMR.java:103-213` — readFileMeta switch (read-field enumeration).
- `Service/ExifUtils/ExifReadWriteIMR.java:170` — `//TODO thmbnail meta should be separated`.
- `Service/ExifUtils/ExifReadWriteIMR.java:253-316` — readMeta (in-process metadata-extractor).
- `Service/ExifUtils/ExifReadWriteIMR.java:351-384` — readDrew format dispatch (JPG/TIFF/ARW/DNG/NEF/PNG/BMP/GIF/AVI/MOV/MP4/HEIF); `:380` `ImageProcessingException("File format could not be determined")`.
- `Service/ExifUtils/ExifReadWriteET.java:27-28` — chunkSize TODO + "single files have a different output format" comment.
- `Service/ExifUtils/ExifReadWriteET.java:140-145` — createXmp shells `exiftool <file> -o <file>.xmp`.
- `Service/ExifUtils/ExifReadWriteET.java:154-158` — updateExif (raw file-mutation write with `-overwrite_original`).
- `Service/ExifUtils/ExifReadWriteET.java:167-206` — exifTool process invocation.
- `Service/Rename/RenameService.java:188-245` — commented-out `fileToTableViewMediaFile` block (orchestration dormant).
- `Service/Rename/RenameService.java:366-391` — compareDate (within commented block).
- `Service/Rename/RenameService.java:457-462` — addExif(ZonedDateTime) (within commented block; builds `-DateTimeOriginal=…`, `-xmp:DateTimeOriginal=…`).
- `Service/Rename/RenameService.java:466-484` — designed updateExif flow (writes `-Model=`, `-Make=`, captures into ExifService.updateExif).
- `Service/Hash/JPGHash.java:112` — `//TODO use it` annotation on addBackupExif.
- `Service/Hash/JPGHash.java:113-162` — addBackupExif body.
- `Service/Hash/JPGHash.java:560-562` — hasImageHash.
- `Service/Hash/JPGHash.java:569-577` — readImageHash.
- `Service/Hash/JPGHash.java:586-600` — writeImageHash (`porg:ImageHash` XMP property).
- `Service/Hash/JPGHash.java:620-646` — writeXmpIntegrity (8-byte MD5 of serialised XMP packet with XmpIntegrity zeroed).
- `DAL/Entity/JPGMediaFileInstance.java:29-46` — commented-out `addExifbackup` invocation of JPGHash.addBackupExif.
- `Service/ExifUtils/ExifReadTest.java:101,117` — prototype tests with `fail("The test case is a prototype.")` / `@Ignore`.
- `Service/ExifUtils/ExifReadWriteTest.java:110,120,126,134,140,149` — prototype tests.
- `Service/ExifUtils/ExifWriteTest.java:29` — prototype test.

## Anchor drift / fallbacks

None. Every line range listed in the plan template (`01-04-PLAN.md` Task 1 `<read_first>`) verified verbatim in the live source on 2026-04-25 — the plan's anchors were pre-validated by Plan 01-01's research index. No `path#method` fallback needed.

## AUD-05 freeze-set handoff (per D-15)

The AUD-02 body identifies four write paths that AUD-05's writer-freeze set must cover:

1. **`ExifReadWriteET#updateExif`** at `Service/ExifUtils/ExifReadWriteET.java:154-158` — **the live capture-timestamp writer.** Caller passes ExifTool tag-value pairs (e.g., `-DateTimeOriginal=…`, `-Model=…`); method prepends `-overwrite_original`. **This is the freeze-set's primary capture-timestamp member** — any new caller can today rewrite `DateTimeOriginal` on a source image without classification-time gating.
2. **`ExifService#addXmpHistoryEvent`** at `Service/ExifUtils/ExifService.java:71-78` → `XmpHistoryWriter.addEvent` — file-mutation write of `xmpMM:History` when no XMP sidecar exists (when an `.xmp` sidecar exists, mutation is sidecar-only). Freeze-set member by rule (mutates the source file in the no-sidecar branch).
3. **`ExifReadWriteET#createXmp`** at `Service/ExifUtils/ExifReadWriteET.java:140-145` — **NOT a freeze-set member.** Creates an `.xmp` sidecar; does NOT mutate the source image bytes. Listed for completeness so AUD-05 does not over-freeze.
4. **`RenameService#updateExif` orchestration** at `Service/Rename/RenameService.java:466-484` (within commented-out block at `:188-245`) — capability is live via `ExifService.updateExif`; orchestration is dormant. AUD-05 should freeze the **capability** (the public `ExifService.updateExif`), not just the dormant orchestration.

Plus `JPGHash.writeImageHash` / `writeXmpIntegrity` / `addBackupExif` are file-mutation writes that exist as latent code; they are unreachable inside `pictureorganizer.**` (per D-25), so AUD-05 may note them as "freeze-set members by rule, currently unreachable". They are simultaneously AUD-02's **Missing-in-code GOV-02 affordance** and AUD-05's **out-of-scope-for-M1 freeze-set rows**.

## Deviations from Plan

### Auto-fixed Issues

None.

### Deferred Issues

None.

## Self-Check: PASSED

- `<!-- AUD-02-BODY -->` no longer present in `.planning/M1-gap-report/REPORT.md` (grep returns 0).
- `### AUD-02: EXIF` heading present (grep returns 1).
- All 23 required tokens present (single grep — 23 hits).
- `Pitfall 4` / `Pitfall 8` / `per Pitfall` absent.
- 33 `\.java:[0-9]+` matches in AUD-02 block (≥7 required).
- All sibling sentinels intact: AUD-03..AUD-08, OPEN-QUESTIONS, both PHASE-2 markers.
- Commit `337b4da` exists in git log.
