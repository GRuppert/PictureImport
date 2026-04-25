---
phase: 01-scaffold-audit
plan: 11
subsystem: planning-doc
tags: [open-questions, str-05, audit-trail, str-handoff, landmines]
requirements: []
dependency_graph:
  requires:
    - 01-01 (REPORT.md scaffold + Open Questions sentinel)
  provides:
    - "## Open Questions" body in REPORT.md with 8 numbered items
    - Single canonical anchor below `## Open Questions` for Phase 2 STR-05 to extend
  affects:
    - .planning/M1-gap-report/REPORT.md
tech_stack:
  added: []
  patterns:
    - append-only edit on `<!-- OPEN-QUESTIONS-BODY -->` sentinel (D-29)
    - "*italicised question* → **status** → one-sentence rationale" bullet shape, applied to unsealed questions
    - pitfall numbers permitted as walkthrough-resumption identifiers (item 5) but never as guards (D-11)
key_files:
  created:
    - .planning/phases/01-scaffold-audit/01-11-SUMMARY.md
  modified:
    - .planning/M1-gap-report/REPORT.md (Open Questions body — 18 lines added, sentinel removed)
decisions:
  - "Item 1 (filehash identity) listed with 'Resolved by Phase 1 research' disposition — kept in the section per REQUIREMENTS.md STR-05 wording so Phase 2 can close it explicitly rather than silently"
  - "Item 5 lists Pitfalls 8-14 by number as the walkthrough-resumption queue — the one place where pitfall numbers are legitimate identifiers per D-11, because the topic IS the walkthrough itself"
  - "(odid, type, valid) drift framed as a Phase 2 Strategy decision (drop `valid` from DB key OR add `valid` to entity annotation), not a unilateral plan-time fix — authority resolution belongs to the owner"
  - "org.nyusziful.Main.* sibling-package scope flagged as the only Open Question that could retroactively expand AUD-05's writer-freeze set — owner confirmation required"
metrics:
  duration: 3m
  completed: 2026-04-25
  tasks: 1
  files_modified: 1
  files_created: 1
---

# Phase 01 Plan 11: Open Questions Summary

Populated `## Open Questions` in REPORT.md with 8 numbered items covering the 5 mandatory topics (filehash identity, `(odid, type, valid)` drift, `org.nyusziful.Main.*` scope, pre-M1 backup existence, Pitfalls 8-14 walkthrough resumption) plus 3 research-recommended additions (`RenameService.getName` NPE risk, Garmin FIT usage, source-camera inventory). Establishes the single canonical anchor for Phase 2 STR-05 to append into; all Phase-1 sentinels in REPORT.md are now consumed.

## What Was Done

Single Edit on the `<!-- OPEN-QUESTIONS-BODY -->` sentinel in `.planning/M1-gap-report/REPORT.md`. The Phase-2 strategy insertion-point marker (`<!-- PHASE-2-STRATEGY-INSERTION-POINT -->`) immediately below it was preserved untouched. No AUD subsection bodies, no Scope text, no Classification Scheme text, and no H1 / Phase-2 markers were modified. Append-only discipline (D-29) honoured.

## Items Catalogue

**Resolved by research (1 entry):**

1. `MediaFileVersion.filehash` holds `fullHash` — verified at `MediaFileInstanceService.java:428` (`imageDTO.fullHash` → `MediaFileVersionService.createMediaFileVersion`). Listed for completeness so Phase 2 records the closure explicitly.

**Open — owner decision required (4 entries):**

2. `(odid, type, valid)` vs `(odid, type)` DB/entity drift — entity annotation at `Image.java:14-17` says `(odid, type)`; DB dump at `EmplyTables20231217.sql:86` says `(odid, type, valid)`. Hibernate `hbm2ddl.auto=validate` does not catch column-set drift. Cross-ref AUD-03 Missing.
3. `org.nyusziful.Main.*` sibling-package scope — `ImportService.java:127-130` wires the JPG writeback APIs (`addBackupExif`, `writeImageHash`, `writeXmpIntegrity`) and `FolderWatchService.java:145` calls `hasImageHash`. If the M1 scope (`pictureorganizer.**`) is wrong, AUD-05's writer-freeze set is currently incomplete.
4. Pre-M1 backup existence per **D-25** / **STR-05** — needed because the DB is the sole source of classification state, `invalid` flags, lineage, and `TrackingEntity` audit; loss without an independent reference loses provenance.
6. `RenameService#getName` `Optional::get` NPE risk at `RenameService.java:149` — minor, post-classification path; flagged for Phase 2 Strategy to absorb or defer.

**Deferred per locked decision (1 entry):**

5. Pitfalls 8-14 walkthrough resumption — pending owner walkthrough per **D-11** / CONTEXT.md Open Threads. Phase 2 may proceed with advisory-only routing; not an M1 blocker.

**Future-milestone (2 entries):**

7. Garmin FIT presence — `fit.jar` bundled at `src/main/resources/fit.jar` but no `import com.garmin` in `src/main/java`. Future data-state audit item per STR-05.
8. Source-camera / source-device inventory — feeds CLS-02 device-class exceptions and per-device trust tiers. Not M1 scope (v2 DATA-02).

## Pitfall Citation Discipline

Per **D-11**, pitfall numbers are forbidden as guards anywhere in the report. Item 5 is the one legitimate exception: it names `Pitfalls 8, 9, 10, 11, 12, 13, 14` as the walkthrough-resumption queue — i.e., as identifiers for unresolved items, not as cited guards. The plan's `<protocol>` block calls this out explicitly: "this subsection is the one place where naming pitfalls by number is legitimate — because the topic is the walkthrough itself, not a guard."

## Deviations from Plan

None. Plan executed exactly as written. The `Edit` `old_string` and `new_string` were used verbatim from the plan's `<action>` block.

## Verification

All plan acceptance criteria satisfied:

- `grep -cF '<!-- OPEN-QUESTIONS-BODY -->' REPORT.md` → `0` (sentinel consumed).
- `## Open Questions` H2 intact.
- 8 numbered bullets present (regex `^[0-9]+\.` under the H2).
- All required grep tokens present: `(odid, type, valid)`, `org.nyusziful.Main`, `STR-05`, `MediaFileVersion.filehash`, `fit.jar`, `DATA-02`, `D-11`, `D-25`, `ImportService`, `FolderWatchService`, `HashChecker`, `Pitfalls 8`, `RenameService.java:149`.
- 3+ `path:line` citations inside the section (`MediaFileInstanceService.java` :428; `Image.java:14-17`; `EmplyTables20231217.sql:86`; `ImportService.java:127-130`; `FolderWatchService.java:145`; `RenameService.java:149`).
- No AUD sentinel consumed by this plan (REPORT.md `grep -c '<!--.*-BODY -->'` → `0` confirms all Wave-2 AUD plans 03-10 had already consumed theirs; this plan added its own zero-sentinel).
- `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->` marker intact below the Open Questions body.

## Phase 2 Hand-off Notes

- **STR-05 expansion lives here.** Phase 2's STR-05 plan should append items above the `PHASE-2-STRATEGY-INSERTION-POINT` marker but inside the `## Open Questions` section, immediately after item 8 — preserving the numbered list and the trailing "Additional items may be appended above by AUD plans 03-10" sentence as a now-historical note.
- **Item 1 closure:** Phase 2 STR-05 may flip item 1 from "Resolved by Phase 1 research" to a closed-question record, citing the same `MediaFileInstanceService.java:428` anchor.
- **Items 2 and 3 are Strategy-level decisions, not analysis tasks.** Phase 2 Strategy must propose a direction (drop `valid` vs. add `valid`; expand scope vs. confirm `org.nyusziful.Main.*` is `GOV-*` prototype) and tag it with the appropriate downstream phase category.
- **Items 4 (pre-M1 backup) and 5 (Pitfalls 8-14)** are owner-input items; Phase 2 should surface them in the Executive Summary's "what is missing or broken" answer (RPT-02) so the owner sees them on first read, not buried in the Open Questions list.

## Commits

- `cd6133f` — docs(01-11): populate Open Questions with 8 numbered items

## Self-Check: PASSED

- `.planning/M1-gap-report/REPORT.md` modified: FOUND
- Commit `cd6133f` exists: FOUND
- All Phase-1 sentinels consumed: FOUND (`grep -c '<!--.*-BODY -->'` → 0)
- Phase-2 markers intact: FOUND (`PHASE-2-EXEC-SUMMARY-INSERTION-POINT`, `PHASE-2-STRATEGY-INSERTION-POINT` both present)
- Sibling sections (Scope, Classification Scheme, AUD-01..AUD-08) untouched: FOUND (diff inspection)
