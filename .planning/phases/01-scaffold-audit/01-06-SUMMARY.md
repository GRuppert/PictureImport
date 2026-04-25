---
phase: 01-scaffold-audit
plan: 06
subsystem: planning
tags: [audit, comparison, AUD-04, REPORT.md, append-only]
requires:
  - .planning/M1-gap-report/REPORT.md (AUD-04 sentinel from 01-01)
  - src/main/resources/fxml/comparePanel.fxml
  - src/main/resources/fxml/compareTableView.fxml
  - src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java
  - src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/Duplicate.java
  - src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/CompareTableViewController.java
  - src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java
  - src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java
  - src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java
  - src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java
provides:
  - .planning/M1-gap-report/REPORT.md § AUD-04 (Present/Missing/Broken populated)
affects:
  - REQUIREMENTS.md AUD-04 → Complete
tech-stack:
  added: []
  patterns:
    - append-only Edit on H3 sentinel (D-29)
    - citation-first per-finding (D-28)
    - Present/Missing/Broken template (D-27)
key-files:
  created:
    - .planning/phases/01-scaffold-audit/01-06-SUMMARY.md
  modified:
    - .planning/M1-gap-report/REPORT.md
decisions:
  - AUD-04 frames merge-metadata absence as decision-not-gap per D-08; not a Missing item.
  - Invalid-flag filtering and cross-drive byte-healthy-alternative view both flagged as Missing per D-22 / D-23 (closure = Phase 2 Strategy).
  - Filename-first pair semantics in ComparePanelController (filename-embedded iID/dID/odID) flagged as architectural limitation (Missing), not a one-line bug fix.
  - CompareTableViewController#initialize commented-out conflicts dialog at :104 listed under Broken (cross-lists to AUD-07 human-in-the-loop incompleteness).
  - Per CONTEXT.md / plan policy: Pitfall 3 and Pitfall 9 NEVER cited by number; pHash/dHash/aHash absent from codebase (verified — zero `perceptual` matches under src/main/java).
metrics:
  duration: ~10m
  completed_date: 2026-04-25
---

# Phase 1 Plan 06: AUD-04 Comparison Summary

**One-liner:** Populated `### AUD-04: Comparison` with citation-anchored Present/Missing/Broken bullets covering `comparePanel.fxml` / `compareTableView.fxml` / `ComparePanelController` / `Duplicate` / `FolderSummaryDTO.compareWith` (MATCH/DISTINCT/MIX), with merge-metadata absence framed correctly as decision-not-gap per D-08 and Invalid-filter / cross-drive gaps flagged per D-22.

## What Was Done

Replaced the `<!-- AUD-04-BODY -->` sentinel in `.planning/M1-gap-report/REPORT.md` with a fully-populated AUD-04 body. The body opens with a 3-sentence prose summary mapping the three comparison wiring points (4-tab `comparePanel.fxml` driven by `ComparePanelController`, EXIF diff via `Duplicate#compareMeta`, set-overlap folder compare via `FolderSummaryDTO#compareWith`) to D-14 ("UI lets human pick a leaf to edit and set parents manually") and D-08 ("no merge-metadata operation"). Then:

- **Present** (8 bullets): the 4-tab FXML; `commonProperties` directory sourcing; `Duplicate#compareMeta` EXIF diff with the `unimportant` tag-list filter and `Sequence Number` "Bracketing" special case; `CompareTableViewController` per-row Metadata-conflict button + dialog scaffolding; per-directory Collision tree in `SummaryController#initialize`; `FolderSummaryDTO#compareWith` MATCH/DISTINCT/MIX with the constants and the `containsAll` / `retainAll` algorithm; folder-level `Set as Parent` context menu satisfying D-14; Compare entry point on `MainController#handleCompareButtonAction`.
- **Missing** (5 bullets): no `Invalid`-flag filtering in either `FolderSummaryDTO#compareWith` or `MediaGeneralDAOImplHib#loadDirectoryVersionStatus` SQL (D-22); no cross-drive byte-healthy alternative view (D-22 / D-23); `specificVersions` populated only on root nodes (cross-lists to AUD-03 Broken); filename-first pair semantics as architectural limitation; merge-metadata absence is **decision, not gap** per D-08.
- **Broken** (3 bullets): CONCERNS.md second-parent-reconciliation lacks-break at `MediaGeneralDAOImplHib.java:214-228` (last-match-wins); CONCERNS.md fragile-areas (zero test coverage; `HashSet.retainAll` on `Folder.equals`; filename-parsed IDs); commented-out `table.getItems().addAll(input.get(index).getConflicts().toArray())` at `CompareTableViewController.java:104`.

## Citations Made

25 distinct `path:line` or FXML-path citations:

| Source | Anchors |
|---|---|
| `comparePanel.fxml` | lines 6, 9, 12, 15 (4 tabs) |
| `compareTableView.fxml` | (referenced via `CompareTableViewController` controller binding) |
| `ComparePanelController.java` | `:45` (filename parse), `:49-110` (initialize), `:51-53` (commonProperties), `:57-58` (singles seed), `:61-81` (nested-stream pairing), `:64`, `:70`, `:74` (null-guards), `:64-77` (pair branches), `:68-77` (singles removals) |
| `Duplicate.java` | `:35-62` (unimportant list), `:97-142` (compareMeta), `:104-105` (readMeta), `:117-121` (Bracketing) |
| `CompareTableViewController.java` | `:44-117` (initialize / button col), `:61-103, 105-107` (dialog scaffolding), `:104` (commented-out conflicts row) |
| `FolderSummaryDTO.java` | `:17-19` (constants), `:61-69` (compareWith), `:65-69` (algorithm) |
| `MediaGeneralDAOImplHib.java` | `:46-70` (loadDirectoryVersionStatus root), `:51` (no invalid filter in SQL), `:61-65` (Collision/NoCollision split), `:214-228` (parent-reconciliation no-break) |
| `SummaryController.java` | `:73-94` (Collision tree init), `:83` (lazy expand call), `:193-227` (Set as Parent), `:198-201` (ambiguity check), `:222` (setParent call), `:255-258` (VersionTreeCell tooltip / specificVersions) |
| `MainController.java` | `:246-249` (handler), `:290-300` (FXML load), `:246-300` (entry point span) |

## Anchor Drift Notes

All cited line ranges verified against the current source (read in this session). Two refinements vs the plan's pre-baked block:
- `ComparePanelController#initialize` cited as `:49-110` (the actual `@Override` plus body) rather than the plan's `:60-81`, since the body extends well past line 81 (the metadata-change loop and tab-content wiring run to `:110`). The narrower `:61-81` is preserved as a sub-anchor for the nested-stream pairing block specifically.
- `CommonProperties` calls cited at `:51-53` (current source), not `:42-47` as the plan suggested — the `commonProperties.getFromDir().toPath()` / `.getToDir()` calls actually occur inside `initialize`, not in `readsDirectoryToComparableMediaFile`. The `readsDirectoryToComparableMediaFile` method itself is at `:42-47` but does not read CommonProperties.
- `Duplicate#compareMeta` body extends to `:142` (return statement); the plan's `:97-142` matches. `Sequence Number` "Bracketing" special case cited at `:117-121` (verified — the `if (tag[0].equals("Sequence Number"))` block).
- `SummaryController#initialize` Collision-tree population cited at `:73-94` (matches plan's `:73-94`); `Set as Parent` handler at `:193-227` (the `MenuItem setAsParent = new MenuItem("Set as Parent");` block opens at `:193`).
- `MediaGeneralDAOImplHib#loadDirectoryVersionStatus` cited at `:46-70` (matches plan); the parent-reconciliation no-break is at `:214-228` (verified — the inner loop at `:217` never breaks after `setParent` at `:226`).

## Cross-Listings Surfaced

- **AUD-03 (Broken):** `specificVersions` populated only on root nodes — `VersionTreeCell#updateItem` calls `item.getSpecificVersions()` unconditionally and the child-node case returns an empty set. Already noted in AUD-03; AUD-04 cross-references it.
- **AUD-03 / AUD-06:** `MediaGeneralDAOImplHib.java:214-228` second parent-reconciliation pass lacks a break (last-match-wins). AUD-04's Broken bullet explicitly cross-lists.
- **AUD-07:** `CompareTableViewController.java:104` commented-out `table.getItems().addAll(input.get(index).getConflicts().toArray())` — half-wired human-in-the-loop decision support. Cross-lists to AUD-07 (UI & Workflow).
- **Phase 2 Strategy queue:** Invalid-flag filtering (D-22), cross-drive byte-healthy alternative view (D-22 / D-23), and filename-first pair semantics each tagged with explicit `Closure = Phase 2 Strategy` markers in the body.

## Deviations from Plan

None — plan executed exactly as written. The plan's pre-baked Edit block was used as the basis for the AUD-04 body, with citation refinements (above) anchored against verified line numbers from the current source. No Rule 1/2/3 auto-fixes triggered. No checkpoints. No auth gates.

## Acceptance Criteria — Verified

- [x] `<!-- AUD-04-BODY -->` sentinel removed (grep returned 0 occurrences).
- [x] H3 `### AUD-04: Comparison` exists.
- [x] Body contains all required tokens: `comparePanel.fxml`, `compareTableView.fxml`, `ComparePanelController`, `Duplicate.java`, `MATCH`, `DISTINCT`, `MIX`, `FolderSummaryDTO` + `compareWith`, `D-08`, `D-14`, `D-22`, `Set as Parent`, `specificVersions` (19 token matches across body).
- [x] At least 6 `path:line` / FXML-path citations inside the block (25+ present).
- [x] Explicit "this is not a gap" phrasing for merge-metadata absence: `correctly absent per D-08 / D-14. This is a decision, not a gap.`
- [x] No `Pitfall 3` / `Pitfall 9` / `per Pitfall` anywhere in AUD-04 (grep over file confirms).
- [x] No `pHash` / `dHash` / `aHash` introduced as a finding (grep confirms zero `perceptual` matches under `src/main/java`; the broader `Hash` substring matches are pre-existing AUD-01/AUD-03 references to `mediaHash` / `exifHash` / `metaHash` — three-hash identity terms, not perceptual hashes).
- [x] Phase-2 markers and sibling AUD sentinels intact (AUD-05/06/07/08 sentinels still present at lines 200, 204, 208, 212; both Phase-2 insertion-point markers still present).

## Self-Check: PASSED

- [x] FOUND: `.planning/M1-gap-report/REPORT.md` (Edit succeeded; AUD-04-BODY sentinel removed).
- [x] FOUND: `.planning/phases/01-scaffold-audit/01-06-SUMMARY.md` (this file).
- [x] FOUND: commit `7de93ef` — `docs(01-06): populate AUD-04 Comparison body`.
- [x] Grep confirms 0 occurrences of `<!-- AUD-04-BODY -->`.
- [x] Grep confirms sibling sentinels (`AUD-05/06/07/08-BODY`) intact.
- [x] Grep confirms 3 occurrences of Phase-2 markers (`PHASE-2-EXEC-SUMMARY-INSERTION-POINT`, `PHASE-2-STRATEGY-INSERTION-POINT`, `OPEN-QUESTIONS-BODY`).
- [x] Grep confirms zero matches for `Pitfall [39]`, `per Pitfall`.
