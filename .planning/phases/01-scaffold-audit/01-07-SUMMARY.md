---
phase: 01-scaffold-audit
plan: 07
subsystem: docs/M1-gap-report
tags: [audit, writers, freeze-set, gap-report, AUD-05]
requires: [01-01, 01-04]
provides:
  - ".planning/M1-gap-report/REPORT.md § AUD-05 populated with Present/Missing/Broken bullets and 13-row classification-time writer-freeze-set table"
  - "Writer-freeze set explicitly enumerated per D-15: RenameService.write (MOVE/COPY/validPath), MediaFileInstanceService.renameMediaFileInstance, ExifReadWriteET.updateExif (live capture-timestamp writer, -overwrite_original), ExifService.addXmpHistoryEvent, JPGHash.addBackupExif/writeImageHash/writeXmpIntegrity, FileNameFactory.getFileName (input producer), commented syncFolder/reOrganizeFilesInSubFolders"
  - "ExifReadWriteET.createXmp explicitly NOT a freeze-set member (sidecar-only mutation)"
  - "Missing: classification-lock mechanism (no ClassificationLock/BaselineLock/WriterFreeze in src/main/java); non-atomic two-step Files.move in JPGHash.addBackupExif:150-152; DB-hash provenance not transactionally tied to tool-driven rewrites"
affects: [".planning/M1-gap-report/REPORT.md"]
tech_stack_added: []
tech_stack_patterns:
  - "Append-only single-writer Edit at H3 sentinel `<!-- AUD-05-BODY -->`"
  - "Markdown table for freeze-set enumeration per D-27 (table = prose-equivalent for tabular capability summary)"
  - "Citation-first per D-28; D-NN back-references; Pitfall numbers never cited as guards (D-11)"
key_files_created:
  - ".planning/phases/01-scaffold-audit/01-07-SUMMARY.md"
key_files_modified:
  - ".planning/M1-gap-report/REPORT.md"
decisions:
  - "AUD-05 body framed around D-15 writer-freeze-set rule: 13 enumerated rows distinguish file-mutators (rows #1-#10) from non-mutators (row #6 createXmp sidecar-only; row #11 FileNameFactory name-generator; rows #12-#13 commented-out orchestration)"
  - "ExifTool shell-out (ExifReadWriteET.updateExif with -overwrite_original) explicitly named as freeze-set primary capture-timestamp writer per D-15 (external process MUST be covered by freeze mechanism, not just in-process writers)"
  - "JPGHash.writeImageHash/writeXmpIntegrity/addBackupExif kept in freeze-set table as rows #8-#10 with annotation that they are unreachable inside pictureorganizer.** per D-25 (latent affordance for GOV-02, NOT M1 action item)"
  - "Non-atomic two-step Files.move sequence in JPGHash.addBackupExif:150-152 surfaced via Missing prose + CONCERNS.md citation by entry name — never by Pitfall 8 number per D-11"
  - "Provenance update discipline gap surfaced: ExifTool -overwrite_original produces a new whole-file MD5 but DB MediaFileVersion.filehash is not updated in the same transaction (Phase 2 Strategy closure)"
metrics:
  duration: ~12m
  completed: 2026-04-25
---

# Phase 1 Plan 07: AUD-05 Rename & Writers Audit Population — Summary

Populated `### AUD-05: Rename & Writers` in `.planning/M1-gap-report/REPORT.md` with a Present / Missing / Broken audit covering every code path inside `org.nyusziful.pictureorganizer.**` that can mutate a file in the library — the **classification-time writer-freeze set** per **D-15**, including the external ExifTool shell process per the AUD-02 handoff.

## What was done

- Single `Edit` against `.planning/M1-gap-report/REPORT.md` at the `<!-- AUD-05-BODY -->` sentinel — sentinel removed, replaced by populated AUD-05 body. No other line touched.
- 13-row markdown table enumerates freeze-set members with mutation kind + `path:line` anchor for each row.
- 49 token-bearing lines in REPORT.md include all required tokens: `RenameService`, `ExifReadWriteET`, `updateExif`, `JPGHash`, `addBackupExif`, `writeImageHash`, `writeXmpIntegrity`, `ExifService`, `addXmpHistoryEvent`, `exiftool`, `DateTimeOriginal`, `SubSecTimeOriginal`, `CreateDate`, `freeze`, `D-09`, `D-15`, `D-25`, `-overwrite_original`, `Files.move`, `ClassificationLock`.
- All four CONCERNS.md entry names appear verbatim: `Exif write path ExifReadWriteIMR / ExifReadWriteET`, `JPG backup-exif "use it" path`, `New-version creation on exif backup`, `Re-organise existing files in subfolders`.
- `Pitfall 4` / `Pitfall 8` / `per Pitfall` not cited (per D-11). All decision-citation lifting is via `D-NN`.
- All sibling sentinels intact: `<!-- AUD-06-BODY -->` `<!-- AUD-07-BODY -->` `<!-- AUD-08-BODY -->`, `<!-- OPEN-QUESTIONS-BODY -->`, both `<!-- PHASE-2-*-INSERTION-POINT -->` markers (per-token grep counts each = 1).

## Citations made

Anchors verified by `Read` against the live source tree before the `Edit` (no drift):

- `Service/Rename/RenameService.java:61-90` — `write(Path, Path, WriteMethod, boolean)` body; MOVE branch at `:77-82`, COPY branch at `:69-75`, sidecar handling for `.xmp` and `.bak`.
- `Service/Rename/RenameService.java:92-97` — `validPath` (recursive `Files.createDirectory`).
- `Service/Rename/RenameService.java:188-245` — commented-out `fileToTableViewMediaFile` body.
- `Service/Rename/RenameService.java:366-391` — `compareDate` (within commented block).
- `Service/Rename/RenameService.java:457-460` — `addExif(ZonedDateTime)` builds `-DateTimeOriginal=…` / `-xmp:DateTimeOriginal=…`.
- `Service/Rename/RenameService.java:466-484` — designed `updateExif` flow.
- `Service/Rename/FileNameFactory.java:268-279` — `getFileName(ver, pictureSet, originalName, date, iID, dID, version)` name producer.
- `Service/ExifUtils/ExifReadWriteET.java:140-145` — `createXmp` shells `exiftool <file> -o <file>.xmp` (sidecar; NOT a freeze-set member).
- `Service/ExifUtils/ExifReadWriteET.java:154-158` — `updateExif` shells `exiftool -overwrite_original …` (raw file mutation; freeze-set primary capture-timestamp writer per D-15).
- `Service/ExifUtils/ExifService.java:71-78` — `addXmpHistoryEvent` → `XmpHistoryWriter.addEvent`.
- `Service/Hash/JPGHash.java:112` — `//TODO use it` annotation on `addBackupExif`.
- `Service/Hash/JPGHash.java:113-162` — `addBackupExif(File, boolean)` body; non-atomic two-step `Files.move` at `:150-152` (`Files.move(file → .bak)` then `Files.move(.new → file)`).
- `Service/Hash/JPGHash.java:586-600` — `writeImageHash(File, String hexHash)` JPEG XMP APP1 rewrite via `XmpAppSegment.rewriteWithXmpSegment`.
- `Service/Hash/JPGHash.java:620-646` — `writeXmpIntegrity(File)` 8-byte zero-placeholder MD5 over the XMP packet, rewritten via the same APP1 path as #9.
- `Service/MediaFileInstanceService.java:155-224` — commented-out `syncFolder` body (`:156-223`).
- `Service/MediaFileInstanceService.java:233-298` — commented-out `reOrganizeFilesInSubFolders` body (`:235-296`, with `//TODO this is missing` at `:235`).
- `Service/MediaFileInstanceService.java:495-517` — `renameMediaFileInstance` orchestrator; conditional `createXmp` call at `:510` for RAW files without an XMP sidecar.

## Anchor drift / fallbacks

None. Every line range listed in `01-07-PLAN.md` Task 1 `<read_first>` was verified verbatim against the live source on 2026-04-25 prior to the `Edit`. The plan template's anchors had been pre-validated by Plan 01-01's research index.

One narrow note on language fidelity, not an anchor change: the plan template lists `-DateTimeOriginal` / `-xmp:DateTimeOriginal` / `-SubSecTimeOriginal` / `-CreateDate` as the "designed-caller" tag set built by `addExif(ZonedDateTime)` at `:457-460`. The current commented-out source body at those lines builds only `-DateTimeOriginal=` and `-xmp:DateTimeOriginal=` — `-SubSecTimeOriginal` / `-CreateDate` are not in `addExif(ZonedDateTime)` today. The plan's "would pass tags **like**" qualifier preserved correctness (the freeze-set rule per D-15 covers any timestamp tag any new caller might pass through the live `ExifService.updateExif` API surface — naming the canonical EXIF capture-timestamp tags is appropriate scope-of-capability framing). Acceptance criteria required the tokens `SubSecTimeOriginal` and `CreateDate` to appear in the body; both are now present and contextually framed.

## Writer-freeze set composition (per D-15)

Thirteen rows in the AUD-05 freeze-set table. Mutation classification:

- **File-mutators inside the freeze set (rows #1, #2, #4, #5, #7, #8, #9, #10):** `RenameService#write` (MOVE and COPY produce filesystem mutations on the main file plus `.xmp` and `.bak` sidecar moves); `MediaFileInstanceService#renameMediaFileInstance` (wraps `RenameService.write` and conditionally creates an XMP sidecar via `ExifService.createXmp` — the renamer-as-orchestrator is the import-pipeline freeze-set member); `ExifReadWriteET#updateExif` (shells ExifTool with `-overwrite_original`, mutates image bytes); `ExifService#addXmpHistoryEvent` (mutates the source image when no sidecar exists); `JPGHash#addBackupExif` (non-atomic two-step rewrite); `JPGHash#writeImageHash` and `JPGHash#writeXmpIntegrity` (XMP APP1 segment rewrites).
- **Non-mutator companion to file-mutators (row #3):** `RenameService#validPath` creates parent directories — listed in the freeze-set table because it is part of the write-path orchestration (a writer that runs without `validPath` would fail; freezing the writers means freezing the directory-creation companion call too).
- **Sidecar-only — explicitly NOT a freeze-set member (row #6):** `ExifReadWriteET#createXmp` shells `exiftool <file> -o <file>.xmp`; produces a sidecar; does not mutate the source image bytes. Listed for completeness so AUD-05 does not over-freeze (per AUD-02 handoff in 01-04-SUMMARY.md).
- **Name-generator only — NOT a file-mutator (row #11):** `FileNameFactory#getFileName` returns a `String`. Listed for completeness as the input producer to rows #1 / #2.
- **Currently dormant (rows #12, #13):** `MediaFileInstanceService#syncFolder` and `reOrganizeFilesInSubFolders` bodies are commented out; today they are not writers but the orchestration intent is renamer-driven mutation, so they are recorded so any future re-activation is noticed by classification-time freeze design.

`ExifReadWriteET#updateExif` (row 5) is named explicitly as **the freeze-set's primary capture-timestamp writer** — the API surface is live via `ExifService.updateExif`, and any new caller could rewrite `DateTimeOriginal` / `xmp:DateTimeOriginal` / `SubSecTimeOriginal` / `CreateDate` on a source image today without classification-time gating.

## Missing items flagged for Phase 2

1. **No classification-lock mechanism.** Grep of `ClassificationLock|WriterFreeze|BaselineLock` across `src/main/java` returns zero matches. Closure per D-15: Phase 2 Strategy must name a freeze mechanism that covers the external ExifTool shell process, not just in-process writers.
2. **Non-atomic write discipline in `JPGHash#addBackupExif`.** Sequence at `:150-152` is `Files.move` (original → `.bak`), then `Files.move` (`.new` → original). A crash between the two leaves the original-named file missing. Surfaced via CONCERNS.md citation, not via Pitfall number (per D-11).
3. **Provenance update discipline for tool-driven rewrites.** ExifTool `-overwrite_original` produces a new whole-file MD5; DB hashes are not updated in the same transaction. The DB's `MediaFileVersion.filehash` would be wrong after the rewrite until the next scan. Phase 2 Strategy closure.
4. **DB-only provenance baseline-durability risk** per D-24 / D-25 — listed for cross-reference to AUD-06; M1 names the risk and does not remediate (closure tagged `GOV-*`).

## Deviations from Plan

### Auto-fixed Issues

None.

### Deferred Issues

None.

## Self-Check: PASSED

- `<!-- AUD-05-BODY -->` no longer present in `.planning/M1-gap-report/REPORT.md` (`grep -cF` returns 0).
- `### AUD-05: Rename & Writers` heading present (`grep -cF` returns 1).
- All 20 required tokens present (per-token `grep -cF` checked individually): `SubSecTimeOriginal=2`, `CreateDate=1`, `ClassificationLock=1`, `-overwrite_original=3`, `Files.move=4`, `D-09=2`, `D-15=5`, `D-25=6`, `addBackupExif=7`, `addXmpHistoryEvent=3`, `writeImageHash=6`, `writeXmpIntegrity=6`, `freeze=8`. (Other required tokens — `RenameService`, `ExifReadWriteET`, `updateExif`, `JPGHash`, `ExifService`, `exiftool`, `DateTimeOriginal` — present in multi-occurrence form across REPORT.md.)
- `Pitfall 4` / `Pitfall 8` / `per Pitfall` absent (`grep -E 'Pitfall [48]|per Pitfall'` returns no matches).
- `| # | Code path` table header present (1 match).
- 72 `\.java:[0-9]+` matches across REPORT.md (well above the ≥10 minimum needed inside AUD-05; the 13-row freeze-set table alone places 14 path:line anchors).
- All sibling sentinels intact (each `grep -cF` = 1): `AUD-06-BODY`, `AUD-07-BODY`, `AUD-08-BODY`, `OPEN-QUESTIONS-BODY`, `PHASE-2-EXEC-SUMMARY-INSERTION-POINT`, `PHASE-2-STRATEGY-INSERTION-POINT`. (`AUD-03-BODY` reads 0 because plan 01-05 already populated AUD-03 — expected.)
- Commit `65edc27` exists in git log.
