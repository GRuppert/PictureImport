---
phase: 01-scaffold-audit
plan: 05
subsystem: documentation
tags:
  - audit
  - schema
  - report
requirements:
  - AUD-03
provides:
  - "REPORT.md § AUD-03: Schema (populated)"
requires:
  - "REPORT.md scaffold (01-01) — `<!-- AUD-03-BODY -->` sentinel + locked headings"
affects:
  - ".planning/M1-gap-report/REPORT.md"
tech-stack:
  added: []
  patterns:
    - "append-only via Edit on H3 sentinel (D-29)"
    - "citation-first evidence density (D-28) — `path:line` + one-line summaries"
key-files:
  modified:
    - ".planning/M1-gap-report/REPORT.md"
decisions:
  - "Cited `Image.odid` at `:24-25` (annotation block on `:24` extends through `:25` `private String hash;`) per plan spec, matching prior AUD-01 wording for symmetry"
  - "Surfaced (odid, type, valid) drift as Missing bullet AND cross-listed to Open Questions (per Landmine 4 + AUD-03 evidence index) — Phase 2 authority resolution"
  - "Cross-referenced AUD-08 MakerNote defect inline as the primary code-level detection-source the invalid_reason enum must capture"
  - "Did NOT cite createDB.sql as canonical schema (Landmine 3) — used EmplyTables20231217.sql exclusively"
metrics:
  duration: "~6m"
  tasks_completed: 1
  files_modified: 1
  completed: 2026-04-25
---

# Phase 1 Plan 5: AUD-03 Schema — Summary

Populated `### AUD-03: Schema` in `.planning/M1-gap-report/REPORT.md` with a Present / Missing / Broken audit confirming the version-tree schema, DAOs, and services can carry the 4-bin classification, three-hash identity (per D-01), and `TrackingEntity` audit trail (per D-19) without rework — while flagging two missing columns (D-18) and one entity-vs-DB unique-constraint drift (Landmine 4).

## What was built

- **AUD-03 H3 body** at `.planning/M1-gap-report/REPORT.md` § AUD-03, replacing the `<!-- AUD-03-BODY -->` sentinel.
- 7 Present bullets, 5 Missing bullets, 3 Broken bullet groups (CONCERNS.md-sourced).
- 12 distinct `path:line` citations in the AUD-03 block alone (entity files, services, DAOs, persistence.xml, EmplyTables20231217.sql).

## Citations made

Direct anchors in AUD-03:

- `MediaFile.java:29-31` (originalVersion FK)
- `MediaFileVersion.java:117-119` (isOriginal()), `:29-31` (parent FK), `:52-53` (invalid boolean), `:217-224` (isAncestor cycle guard), `:12-17` (@DiscriminatorValue("DEF"))
- `Image.java:14-17` (UniqueConstraint), `:24-25` (odid column)
- `TrackingEntity.java` (no line — class-level reference)
- `MediaFileVersionService.java:81-91` (lineage mutation API)
- `MediaFileVersionDAOImplHib.java:114-160` (setParent + setAsOriginal + setAsInvalid)
- `SummaryController.java:226-233` (FileSummaryDTO context-menu stub, cross-list to AUD-07)
- `MediaGeneralDAOImplHib.java:119-177` (root/child specificVersions gap), `:214-228` (second parent-reconciliation no-break)
- `JPAConnection.java:14-73` (singleton + DBMode static switch fragility)
- `persistence.xml:44` (`hbm2ddl.auto=validate`)
- `EmplyTables20231217.sql:201` (invalid tinyint), `:190` (filehash varchar(32)), `:59` (odid varchar(32) NOT NULL), `:86` (UNIQUE KEY ODID_UNIQUE drift), `:203-206` (TrackingEntity columns)

## Anchor drift / verification notes

- **Image entity** `Image.odid` cited as `:24-25`. Read-verified: `@Column(name = "odid", nullable = false)` is on `:24` and the field declaration `private String hash;` is on `:25`. The two-line range matches CONTEXT.md / AUD-01 wording (`Image.java:24-25`).
- **`Image.java:60-61`** mentioned in `<read_first>` for `orig_exif`: actual lines are `:60-61` (`@Column(name = "orig_exif")` at `:60`, field `private byte[] exif;` at `:61`). Not cited in AUD-03 body — `orig_exif` is an AUD-01 anchor; AUD-03 body does not need it.
- **No `path#method` fallback** required — every cited file is stable enough at this revision; the hot-drift candidates (`SummaryController`, `MediaGeneralDAOImplHib`, `JPGHash`) are cited with both line range and method-name hint where useful (e.g., `MediaGeneralDAOImplHib.java#loadDirectoryVersions`).
- `MediaFileVersionDAOImplHib.java:152-160` (cycle-detection inside `setParent`) is contained within the cited `:114-160` range; explicit citation of the `isAncestor` call site happens via the `MediaFileVersion.java:217-224` reference.

## Open-Questions handoff

Plan 11 (Open Questions placeholder) MUST capture this for authoritative resolution in Phase 2 Strategy:

> **(odid, type, valid) authority resolution.** `Image` JPA annotation declares the unique constraint as `(odid, type)` (`Image.java:14-17`) but the canonical DB dump declares it as `(odid, type, valid)` (`EmplyTables20231217.sql:86`). `hbm2ddl.auto=validate` does not catch unique-key column-composition drift in Hibernate 6, so the application starts cleanly despite the divergence. **Question:** which form is correct for the **D-01** mediaHash identity rule — drop `valid` from the DB unique key (matching the annotation and the published D-01 framing), or add `valid` to the entity annotation (matching the DB and accepting that the same `(odid, type)` can have one valid + one invalid variant)? The decision affects whether marking an `Image` as `valid=false` allows a parallel `(odid, type, valid=true)` row to land — i.e., whether the table is a strict identity store or a versioned-by-validity store.

## Deviations from Plan

**None.** Plan executed exactly as written. The `<acceptance_criteria>` token list is satisfied; `Pitfall 6` / `Pitfall 7` not cited by number (D-17 / D-18 framing used); both missing columns flagged; (odid, type, valid) drift surfaced; `setParent` non-refusal of Invalid noted per D-21; CONCERNS.md entries named verbatim; `MakerNote` cross-link to AUD-08 included.

## Self-Check: PASSED

- `<!-- AUD-03-BODY -->` sentinel: removed (0 grep matches in REPORT.md). FOUND removed.
- `### AUD-03: Schema` H3: 1 match in REPORT.md. FOUND.
- Required token sweep (32 distinct tokens including all enum values, D-NN refs, file names, and `(odid, type, valid)` / `ODID_UNIQUE` / `JPAConnection` / `MakerNote`): all 32 tokens present in REPORT.md.
- `Pitfall 6` / `Pitfall 7` substring: 0 matches. PASSED.
- Sibling sentinels (AUD-04..AUD-08, OPEN-QUESTIONS): all intact. PASSED.
- `path:line` citations in AUD-03 region: well above the 9 required (12 distinct anchors plus repeated references).
- Commit `a749d89` (`docs(01-05): populate AUD-03 schema audit`) present in `git log`. FOUND.
