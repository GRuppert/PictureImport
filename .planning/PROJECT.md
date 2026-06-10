# PictureOrganizer

## What This Is

A JavaFX desktop application for organizing a personal multi-TB / ~100,000-file photo and video library accumulated over many years across multiple partial, divergent backups. It reads and writes EXIF, hashes media content (JPG/TIFF/MP4), renames and re-files by capture date, and tracks file lineage (originals → versions → instances) in a MySQL-backed JPA schema. The current working goal is to reach a state where a **trustworthy baseline backup** of this library is possible.

## Core Value

**No original file is ever lost.** For every file in the library, the system must make it possible to identify the original (byte-identical to how the camera wrote it) — so that a baseline backup, once taken, is known-complete and verifiable.

## Requirements

### Validated

<!-- Inferred from existing codebase map (.planning/codebase/*). These are capabilities already present and relied upon. -->

- ✓ JavaFX desktop UI built from FXML scene graphs with controllers under `UI/Contoller/` (typo preserved) — existing
- ✓ JPA/Hibernate persistence layer (`mysql-picture` unit, MySQL 8, single-table inheritance per media type family) — existing
- ✓ Content-hashing pipeline for JPG, TIFF and MP4 (`Service/Hash/MediaFileHash`, `JPGHash`, `TIFFHash`, `MP4Hash`) — existing
- ✓ EXIF read/write via both metadata-extractor (`ExifReadWriteIMR`) and ExifTool shell (`ExifReadWriteET`) — existing
- ✓ Rename + re-file pipeline (`Service/Rename/RenameService`, `FileNameFactory`, `AnalyzingMediaFile`) — existing
- ✓ Version-tree entity model: `MediaFile` / `MediaFileVersion` / `MediaFileInstance` with DAO + service singletons — existing
- ✓ Comparison / duplicate-listing views (`Service/Comparison`, `comparePanel.fxml`, `compareTableView.fxml`) — existing
- ✓ Directory- and version-summary DTOs with tree-view rendering (`SummaryController`, `*SummaryDTO`) — existing
- ✓ Standalone CLI tools `hash.exe` and `verify.exe` (launch4j-wrapped `HashToFile`, `VerifyHash`) — existing
- ✓ Background-task infrastructure with progress binding (`UI/ProgressLeakingTask`, `UI/Progress`, `UI/CurrentTask`) — existing

- ✓ Written gap report auditing the existing codebase against the baseline-backup end-state — M1 (`.planning/M1-gap-report/REPORT.md`, 2026-04-26)
- ✓ Report identifies present / missing / broken capabilities per goal dimension, with `path:line` citations — M1
- ✓ Report includes ordered strategy recommendations for closing each gap (27 recommendations across 7 categories) — M1
- ✓ Classification scheme captured: **Original / Descendent / Invalid-or-ignore / Unknown**, with "Original" = byte-identical to camera and "Invalid-or-ignore" as persisted fault finding — M1
- ✓ Partial-lineage acceptance captured: Original required, Leaf ideally, middle ancestry may stay undecided — M1
- ✓ Report stays inside baseline scope — watcher service and file-level self-governance deferred as future-milestone categories (DATA-*/EXEC-*/GOV-*) — M1

### Active

<!-- Milestone 1 complete (2026-04-26). Next milestone not yet scoped; candidate scope = REPORT.md Strategy section + IMPLEMENTATION-CHECKLIST.md. -->

- [ ] Import-orchestrator refactor on branch `claude1` (see `.claude/HANDOFF.md`) — Phase 1 of 5 committed; next: `XmpStore` choke-point for XMP writes, integrity post-condition, idempotent `importFile`

### Out of Scope

<!-- Explicit boundaries for this milestone. -->

- Scanning the real ~100k-file library — no data-state scanning in Milestone 1; the report is code + strategy only
- Folder-watcher service (partial implementation already in the tree) — future milestone, builds on a trustworthy baseline
- File-level self-governance (writing EXIF back into the JPG, appending full MD5 after the JPEG EOI marker, etc.) — future milestone
- Backup execution itself (copying bytes to cold storage) — assumed delegated to an external tool once the classification index is trustworthy
- Broad refactors unrelated to the baseline goal — don't clean for cleanliness
- Renaming packages / removing the `UI.Contoller` typo / restructuring the singleton pattern — preserve existing conventions

## Context

**Codebase maturity.** Brownfield project with years of development. `.planning/codebase/` already contains a structural and architectural map (analysis date 2026-04-19). Most primitives needed for the baseline goal exist in some form: content hashing, EXIF read/write, version-tree schema, compare/dedup views, background-task plumbing, CLI hash/verify tools.

**Library characteristics.** Few TB, roughly 100,000 files, accumulated over many years. Multiple partial/divergent historical backups exist on different drives. The same logical photo can exist with different byte content across drives — caused by re-saves, metadata strips, editing passes, and suspected bit-rot. No end-to-end data scan has been run yet; the DB schema exists but the library is not comprehensively classified.

**Human-in-the-loop model.** The system is expected to do the heavy lifting (compute hashes, diff EXIF, surface candidates, visualize clusters) and present evidence to the human, who confirms non-obvious lineage relationships. Pure automation is not the goal — human-verified truth is.

**"Invalid / to-ignore" role.** Richer than "broken": signals a file that must not carry descendents in the version tree. Populated both automatically (unparseable content, stripped metadata) and manually (e.g. a failed edit the user wants to quarantine).

**Future vision (not this milestone).** Folder-watcher service to capture further changes after the baseline is taken; file-level self-governance so that critical provenance (EXIF, full content hash) is also persisted inside the file itself — surviving DB loss.

## Constraints

- **Tech stack**: Java 21, JavaFX 23-ea+22, Hibernate 6.4.4 via Jakarta Persistence, MySQL 8, Maven. Preserve existing conventions (singleton services with `getInstance()`, PascalCase sub-packages, the `UI.Contoller` typo).
- **Persistence discipline**: `hibernate.hbm2ddl.auto=validate`; any schema change ships via explicit SQL under `src/main/resources/SQL/` or a root-level migration script.
- **Scale awareness**: downstream phases will operate on ~100k files / multi-TB. Any capability the report recommends must be designed with that scale in mind (streaming I/O, interruptible tasks, progress reporting).
- **Data-safety discipline**: destructive operations (move, dedup, delete) only after classification is trustworthy. Originals are never deleted without a verified backup instance on another drive.
- **Single-developer personal project**: prioritize incremental, shippable value per phase; no broad refactors for their own sake.

## Key Decisions

| Decision | Rationale | Outcome |
|----------|-----------|---------|
| Original = byte-identical to camera | Strongest provenance guarantee; any re-save, metadata rewrite or recompression breaks it — no ambiguity | ✓ Held — applied throughout M1 REPORT.md |
| Milestone 1 deliverable = written gap report (code + strategy, no data scan) | Align plan before touching the library; avoid premature work on 100k files | ✓ Held — applied throughout M1 REPORT.md |
| Report breadth = baseline only; watcher and self-governance deferred | Keep the milestone tight; future vision carried forward via Out of Scope notes, not roadmap noise | ✓ Held — applied throughout M1 REPORT.md |
| Classification set = Original / Descendent / Invalid-or-ignore / Unknown | "Invalid-or-ignore" is richer than "broken" — persisted fault finding with lineage propagation (per D-17), populated both automatically and manually | ✓ Held — applied throughout M1 REPORT.md |
| North star = identify at least the Original per file, ideally the Leaf, with middle-lineage allowed undecided | Partial lineage is good enough if endpoints are known; dedup becomes possible once a verified instance exists on a drive | ✓ Held — applied throughout M1 REPORT.md |
| Descendent relationships need human verification, supported by automated comparison (image hash + EXIF diff) | System does heavy lifting, human adjudicates; automation-only would be brittle on divergent backups | ✓ Held — applied throughout M1 REPORT.md |

## Evolution

This document evolves at phase transitions and milestone boundaries. (The GSD framework that originally drove these transitions was retired on 2026-06-10; updates are now manual.)

**After each phase transition:**
1. Requirements invalidated? → Move to Out of Scope with reason
2. Requirements validated? → Move to Validated with phase reference
3. New requirements emerged? → Add to Active
4. Decisions to log? → Add to Key Decisions
5. "What This Is" still accurate? → Update if drifted

**After each milestone:**
1. Full review of all sections
2. Core Value check — still the right priority?
3. Audit Out of Scope — reasons still valid?
4. Update Context with current state

---
*Last updated: 2026-06-10 — Milestone 1 complete; GSD framework retired, planning docs maintained manually*
