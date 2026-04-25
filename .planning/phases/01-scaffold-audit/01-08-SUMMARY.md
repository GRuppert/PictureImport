---
phase: 01-scaffold-audit
plan: 08
subsystem: documentation
tags: [audit, AUD-06, scale-blockers, REPORT.md]
requires:
  - 01-01-SUMMARY.md (REPORT.md scaffold + AUD-06 sentinel)
provides:
  - "AUD-06 body populated under `### AUD-06: Scale Blockers` (Phase 1 Success Criterion 5 satisfied)."
affects:
  - .planning/M1-gap-report/REPORT.md
tech-stack:
  added: []
  patterns: [sentinel-based-append-only-edit, citation-first-evidence]
key-files:
  created: []
  modified:
    - .planning/M1-gap-report/REPORT.md
decisions:
  - "AUD-06 names all 5 CONCERNS.md canonical strings verbatim (Phase 1 Success Criterion 5): `EAGER fetch on MediaFileVersion relations`, `Per-entity transaction commit / close on every DAO call` (CRUDDAOImpHib commit-per-call), `c3p0.unreturnedConnectionTimeout=2 (seconds)`, `Hibernate SQL logging left at DEBUG/TRACE`, `MediaGeneralDAOImplHib.loadDirectoryVersions is O(n²) over folders and versions`."
  - "DB-only provenance baseline-durability risk surfaced per D-24/D-25, alongside scale items, NOT remediated in M1 — closure tagged GOV-*, deferred per STR-05."
  - "Pitfalls 5 and 10 NOT cited by number (D-11 advisory-only routing); Pitfall 5 replaced by D-24/D-25 citations; Pitfall 10 replaced by CONCERNS.md entry names."
  - "Must-land-before-library-scan subset stratified into 4 tiers: Blocking (#2/#3/#8), Serious-but-survivable (#1/#5), Log-noise (#4), Architectural (#6/#7/#9)."
metrics:
  duration_minutes: 6
  completed: 2026-04-25
---

# Phase 1 Plan 8: AUD-06 Scale Blockers Summary

Populated `### AUD-06: Scale Blockers` in `.planning/M1-gap-report/REPORT.md` with 9 numbered scale items, the DB-only durability acknowledgement per D-24/D-25, and a 4-tier must-land-before-library-scan subset enumeration — replacing the `<!-- AUD-06-BODY -->` sentinel via a single `Edit` call per D-29 append-only discipline.

## What Was Built

- **5 mandated CONCERNS.md canonical strings (Phase 1 Success Criterion 5)** appear verbatim in items #1–#5 with `path:line` anchors:
  - #1 `EAGER fetch on MediaFileVersion relations` — anchored at `MediaFileVersion.java:29-31` / `:33-35` / `:55-56`, plus amplifier anchors on `MediaFileInstance.java:26-44` and `MediaFile.java:19-21`.
  - #2 `Per-entity transaction commit / close on every DAO call` — `CRUDDAOImpHib.java:30-52, 61-81, 120-138, 146-167, 190-209`. Quantified: 100k transactions ≈ 17 minutes pure overhead.
  - #3 `c3p0.unreturnedConnectionTimeout=2 (seconds)` — `c3p0.properties:3` (verified value `=2`), `:2` for stack-trace-dump pairing.
  - #4 `Hibernate SQL logging left at DEBUG/TRACE` — `log4j2.xml:22-40` (verified: SQL/debug, jdbc.bind/trace, stat/trace, SQL_SLOW/trace, cache/trace, com.mchange/DEBUG).
  - #5 `MediaGeneralDAOImplHib.loadDirectoryVersions is O(n²) over folders and versions` — `:72-116` (pairwise folder compare via `FolderSummaryDTO.compareWith`), `:119-232` (three-pass nested loops over `versionToParent`).
- **4 additional CONCERNS Scaling Limits items (#6–#9)** flagged: in-memory directory scan (`reOrganizeFilesInSubFolders` commented body at `:242-244` using `Files.find(path, Integer.MAX_VALUE, …)`); single global `EntityManager` (`JPAConnection.java:66-74`); `TIFFHash#getPointers` single-piece branch allocating `Integer.MAX_VALUE`-sized buffer at `:95-107`; `ProgressLeakingTask` single-threaded with no resume checkpoint.
- **DB-only durability risk (D-24 / D-25)** named alongside scale items: credentials hardcoded at `persistence.xml:32-33`, no backup layer, `hbm2ddl.auto=validate` insufficient for content protection. Closure routed to GOV-* family, deferred per STR-05. Phase 2 Executive Summary feed flagged.
- **Must-land-before-library-wide-scan subset** stratified into 4 tiers with item-number references back to #1–#9:
  - Blocking (must land first): #2, #3, #8 — fail the scan outright.
  - Serious but survivable: #1, #5 — degrade throughput 10–100×.
  - Log noise / forensics cost: #4.
  - Architectural, longer horizon: #6, #7, #9 — closure separate phase.
- **Missing items:** no pre-baseline dry-run benchmark (1%-sample / 1k-file trial extrapolation tooling); no resumable checkpointing in import / hash / scan tasks. Both routed to Phase 2 Strategy.
- **Broken section** explicitly notes no separate findings beyond CONCERNS.md cross-references — the scale items ARE the broken state.

## How It Works (Editing Discipline)

Single `Edit` call replaced `### AUD-06: Scale Blockers\n\n<!-- AUD-06-BODY -->` with the populated body in one atomic substitution. No other sentinels, headings, or sections in REPORT.md were touched. Phase-2 markers (`<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->`, `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->`) and sibling AUD/Open-Questions sentinels (`<!-- AUD-07-BODY -->`, `<!-- AUD-08-BODY -->`, `<!-- OPEN-QUESTIONS-BODY -->`) verified intact post-edit at lines 3, 279, 283, 287, 289.

Source-anchor verification before editing:
- `c3p0.properties:3` → `unreturnedConnectionTimeout=2`, `:2` → `debugUnreturnedConnectionStackTraces=true` ✓
- `log4j2.xml:22-40` → all 6 Hibernate / com.mchange logger levels ✓
- `MediaFileVersion.java:29-31, 33-35, 55-56` → 3 EAGER associations ✓
- `MediaFileInstance.java:26-44` → 3 EAGER associations (folder, mediaFile, mediaFileVersion) ✓
- `MediaFile.java:19-21` → `mainMediaFile` EAGER ✓
- `CRUDDAOImpHib.java:30-52, 61-81, 120-138, 146-167, 190-209` → commit-per-call pattern with `if (!batch) transaction.commit();` and `if(entityManager!=null && !batch) entityManager.close();` confirmed at all 5 spans ✓
- `MediaGeneralDAOImplHib.java:72-116, 119-232` → O(n²) folder pairwise + three-pass `versionToParent` loops ✓
- `TIFFHash.java:95-107` → `int bufferSize = Integer.MAX_VALUE; byte chunk[] = new byte[bufferSize];` confirmed ✓
- `JPAConnection.java:66-74` → singleton `getEntityManager()` ✓
- `MediaFileInstanceService.java:242-244` → `Files.find(path, Integer.MAX_VALUE, …)` in commented body ✓
- `persistence.xml:32-33` → `picture` / `picture` plaintext credentials ✓

## Deviations from Plan

None — plan executed exactly as written.

## Acceptance Criteria

- [x] `<!-- AUD-06-BODY -->` sentinel removed (grep returns 0).
- [x] H3 `### AUD-06: Scale Blockers` exists.
- [x] All 5 Phase 1 Success Criterion 5 canonical strings present: `EAGER fetch`, `CRUDDAOImpHib`, `c3p0.unreturnedConnectionTimeout`, `Hibernate DEBUG`, `loadDirectoryVersions`.
- [x] Additional tokens present: `MediaFileVersion`, `commit-per-call`, `O(n²)`, `TIFFHash`, `Integer.MAX_VALUE`, `D-24`, `D-25`, `GOV-*`, `STR-05`.
- [x] At least 8 `path:line` / config-file anchors inside the block (counted: 15+).
- [x] CONCERNS.md entry names present verbatim: `EAGER fetch on MediaFileVersion relations`, `Per-entity transaction commit / close on every DAO call`, `c3p0.unreturnedConnectionTimeout=2 (seconds)`, `Hibernate SQL logging left at DEBUG/TRACE`, `MediaGeneralDAOImplHib.loadDirectoryVersions is O(n²) over folders and versions`, `In-memory directory scan`, `Single global EntityManager per singleton`.
- [x] Must-land-before-scan subset explicitly enumerated (`Must-land-before-any-library-wide-scan subset`, `Blocking (must land first)`).
- [x] No `Pitfall 5` / `Pitfall 10` / `per Pitfall` anywhere in REPORT.md.
- [x] Phase-2 markers and sibling AUD-07 / AUD-08 / Open-Questions sentinels intact.

## Open Questions for Phase 2

- Pre-baseline dry-run benchmark (1%-sample / 1k-file trial extrapolation): tooling design and target rate threshold (closure = scale-prep phase).
- Resumable checkpointing scheme for import / hash / scan tasks (per-file-cursor table? per-folder marker? closure = scale-prep phase).
- Whether scan should remain single-threaded for first run (architectural items #6 / #7 / #9 stay deferred) or whether one of them must move into the must-land set (depends on dry-run result).

## Files Modified

| File | Change |
|------|--------|
| `.planning/M1-gap-report/REPORT.md` | `### AUD-06: Scale Blockers` body populated; sentinel `<!-- AUD-06-BODY -->` replaced. 34 line additions, 1 deletion. |

## Commits

| Hash | Message |
|------|---------|
| `2528377` | `docs(01-08): populate AUD-06 Scale Blockers with 5 CONCERNS canonical items` |

## Self-Check: PASSED

- File `.planning/M1-gap-report/REPORT.md` exists ✓
- Commit `2528377` exists in git log ✓
- All canonical CONCERNS.md strings present ✓
- All Phase 1 Success Criterion 5 tokens present ✓
- Sibling sentinels intact ✓
- No Pitfall 5/10/per-Pitfall references ✓
