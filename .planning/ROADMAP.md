# Roadmap: PictureOrganizer — Milestone 1 (Baseline-Backup Gap Report)

## Overview

Milestone 1 produces a single written artifact: `.planning/M1-gap-report/REPORT.md`, a code-and-strategy audit of the existing PictureOrganizer codebase against the baseline-backup end-state. No code changes, no data scanning — the report audits what already exists, what is missing, and what is broken across six capability families (hashing, EXIF, version-tree schema, comparison UI, rename/writer pipeline, scale-prep, UI/workflow, integrity), then prescribes a closure strategy ordered into downstream phases with pitfall guards.

Shape: two phases. Phase 1 scaffolds the report and runs the eight audit dimensions as parallel plans (all grounded in `path:line` citations). Phase 2 synthesises the findings into the executive summary and the strategy section, cross-referencing `.planning/research/PITFALLS.md`. A single-document milestone does not benefit from being sliced further — the phases map 1:1 onto "gather evidence" and "turn evidence into a plan".

## Phases

**Phase Numbering:**
- Integer phases (1, 2): Planned milestone work
- Decimal phases (2.1, 2.2): Urgent insertions (marked with INSERTED)

- [x] **Phase 1: Scaffold & Audit** — Build the report skeleton, lock classification vocabulary, audit all eight code-capability dimensions with source citations
- [x] **Phase 2: Synthesise & Strategise** — Write the executive summary and the ordered closure strategy with pitfall cross-references

## Phase Details

### Phase 1: Scaffold & Audit
**Goal**: The report exists at `.planning/M1-gap-report/REPORT.md` with its scope/classification scaffolding in place and every existing-code capability audited against the baseline end-state, anchored to `path:line` evidence.
**Depends on**: Nothing (first phase)
**Requirements**: RPT-01, RPT-03, RPT-05, SCOPE-01, SCOPE-02, CLS-01, CLS-02, CLS-03, CLS-04, AUD-01, AUD-02, AUD-03, AUD-04, AUD-05, AUD-06, AUD-07, AUD-08
**Success Criteria** (what must be TRUE):
  1. The file `.planning/M1-gap-report/REPORT.md` exists and is the sole Milestone 1 deliverable under `.planning/` (no other competing artifact).
  2. The report's "Scope" section states in plain prose that Milestone 1 covers baseline-backup only, that the folder-watcher service and file-level self-governance are deferred, and that no data was scanned — and names what a future data-state audit would additionally measure on the real ~100k-file library.
  3. The report's "Classification scheme" section names the four bins verbatim — **Original / Descendent / Invalid-or-ignore / Unknown** — with: the Original definition ("byte-identical to camera") plus the device-class exceptions from PITFALLS.md (in-camera HDR, iPhone Live Photos, iCloud "Optimize Storage", messenger re-encode); the three-way Invalid split (stripped metadata / damaged metadata / truncated); the partial-lineage tolerance (Original required, Leaf ideally, middle undecided); and an explicit note that Unknown must be a persistent state.
  4. The report contains eight audit subsections — one per AUD requirement (hashing, EXIF, version-tree schema, comparison views, rename/writer pipeline, scale blockers, UI/workflow, integrity/parsing) — each with "Present / Missing / Broken" findings where every finding cites source as `path:line` (or `path` + method name) from `src/main/java/org/nyusziful/pictureorganizer/**`.
  5. The scale-blocker audit subsection (AUD-06) cross-references the specific items in `.planning/codebase/CONCERNS.md` (EAGER fetch on `MediaFileVersion`, `CRUDDAOImpHib` per-call commits, `c3p0.unreturnedConnectionTimeout=2`, Hibernate DEBUG/TRACE logging, O(n²) `loadDirectoryVersions`) by name, and flags the subset that must land before any library-wide scan is attempted.
**Plans**: 11 plans (1 scaffold + 1 wording-amendments + 8 AUD + 1 Open-Questions), in 2 waves

Plans:
- [x] 01-01-PLAN.md — Scaffold REPORT.md: H1, Phase-2 markers, Scope, Classification Scheme, 8 AUD sentinel stubs, Open Questions stub (Wave 1)
- [x] 01-02-PLAN.md — Surgical wording amendments to PROJECT.md and REQUIREMENTS.md (CLS-01..CLS-04, AUD-01, AUD-03) per D-06/D-07/D-12/D-17/D-18/D-19 (Wave 1)
- [x] 01-03-PLAN.md — AUD-01 Hashing: distributed three-hash identity, exifHash persistence gap, equals-broken-files defect (Wave 2)
- [x] 01-04-PLAN.md — AUD-02 EXIF: trusted vs rewritten read fields, ExifTool writeback freeze-set member, JPGHash.writeImageHash latent affordance (Wave 2)
- [x] 01-05-PLAN.md — AUD-03 Schema: 4-bin capacity, TrackingEntity audit, missing invalid_reason/invalid_note columns, (odid, type, valid) drift (Wave 2)
- [x] 01-06-PLAN.md — AUD-04 Comparison: MATCH/DISTINCT/MIX surface, Invalid-filter gap, cross-drive alternative view gap, merge-metadata is decision-not-gap (Wave 2)
- [x] 01-07-PLAN.md — AUD-05 Rename & Writers: writer-freeze set (13 rows), classification-lock missing, Files.move non-atomicity (Wave 2)
- [x] 01-08-PLAN.md — AUD-06 Scale Blockers: 5 CONCERNS.md canonical items + 4 additional; must-land-before-scan subset; DB-durability risk (Wave 2)
- [x] 01-09-PLAN.md — AUD-07 UI & Workflow: folder-level handlers wired, FileSummaryDTO stub = M1 UX gap per D-16, D-23 three missing views (Wave 2)
- [x] 01-10-PLAN.md — AUD-08 Integrity & Parsing: TIFFHash MakerNote TODO, no integrity wire to invalid flag, no invalid_reason auto-population (Wave 2)
- [x] 01-11-PLAN.md — Open Questions: (odid, type, valid) drift, org.nyusziful.Main.* scope, pre-M1 backup, Pitfalls 8-14 walkthrough (Wave 2)

**UI hint**: yes

### Phase 2: Synthesise & Strategise
**Goal**: The report opens with an executive summary answering the four required questions in order, and closes with an ordered closure strategy in which every audit gap is matched to a concrete recommendation, a downstream phase category, a pitfall cross-reference, and a set of explicit open questions for a future data-state scan.
**Depends on**: Phase 1
**Requirements**: RPT-02, RPT-04, STR-01, STR-02, STR-03, STR-04, STR-05
**Success Criteria** (what must be TRUE):
  1. The report opens with an "Executive Summary" section that answers, in this order: (a) what the baseline end-state is, (b) what the existing code already provides toward it, (c) what is missing or broken, (d) the shortest ordered path to close the gap. A reader can answer each question from the summary alone.
  2. The report is self-contained: a fresh reader gets the full picture from the single file. Every cross-reference to another planning doc (`PROJECT.md`, `CONCERNS.md`, `PITFALLS.md`) is accompanied by enough inline context that the reader does not have to open the other file to follow the argument.
  3. A "Strategy" section contains one recommendation per gap identified in Phase 1's audits; each recommendation (a) names a concrete closure action (not merely "this is missing"), (b) is tagged with a downstream phase category drawn from the set {hashing, integrity, classification, lineage, UI, dedup, scale-prep}, and (c) cites at least one pitfall from `.planning/research/PITFALLS.md` (by number, e.g., "Pitfall 6") naming the guard it implements.
  4. The Strategy section presents recommendations as an ordered phase sequence with explicit dependency arrows (what unblocks what); the ordering places scale-prep (Pitfall 10) work before any library-wide scan and places two-phase verification (Pitfall 11) before any dedup recommendation.
  5. The report closes with an "Open Questions" section that at minimum enumerates: which hash (`file` / `media` / `exif`) `MediaFileVersion.filehash` currently holds (to be verified by reading the import code paths), the source-camera / phone inventory needed for per-device trust tiers, whether Garmin FIT-tagged media are present (`fit.jar` is bundled), and whether any pre-Milestone-1 backup exists that could serve as an independent verification reference. The section also names the v2 requirement categories (DATA-*, EXEC-*, GOV-*) as "future milestones, out of scope for Milestone 1" so the roadmap reflects the full vision without committing to it.
**Plans**: 3 plans (1 leading + 2 parallel category-append) in 2 waves

Plans:
- [x] 02-01-PLAN.md — Executive Summary (above top marker) + Pitfall 10 / AUD-06 Reassessment subsection (first Strategy subsection); Wave 1
- [x] 02-02-PLAN.md — Strategy categories: scale-prep / hashing / integrity / lineage (4 of 7 STR-03 categories) + arrow ordering line; Wave 2
- [x] 02-03-PLAN.md — Strategy categories: classification / UI / dedup [v2] (remaining 3 of 7) + Future-Milestone Categories subsection in Open Questions; Wave 2

## Progress

**Execution Order:**
Phases execute in numeric order: 1 → 2

| Phase | Plans Complete | Status | Completed |
|-------|----------------|--------|-----------|
| 1. Scaffold & Audit | 11/11 | Complete | 2026-04-25 |
| 2. Synthesise & Strategise | 3/3 | Complete | 2026-04-26 |

## Future Milestones (informational — not mapped)

These are captured in `.planning/REQUIREMENTS.md` under **v2 Requirements** as explicitly out of scope for Milestone 1. They are listed here so the roadmap reflects the full vision without committing to it.

- **DATA-*** — One-shot data-state audit of the real ~100k-file library (counts of hashed files, parseable EXIF, candidate bin populations; source-device inventory; drive/backup-location inventory).
- **EXEC-*** — Baseline execution: three-way hashing pipeline, classification engine with audit trail, human-review UI, in-band `porg:ImageHash` writeback, two-phase independent-drive verification, dedup based on verified instances.
- **GOV-*** — Self-governance and watching: folder-watcher service wired post-baseline; EXIF written back into the JPG body; full content MD5 appended after the JPEG EOI marker.

These v2 buckets must be referenced by Phase 2's Strategy section (STR-03 phase-category tags) and Open Questions section (STR-05 deferral notes), not as roadmap phases here.

---
*Roadmap created: 2026-04-22*
*Phase 1 plans created: 2026-04-24 (11 plans, 2 waves)*
*Milestone 1 complete: 2026-04-26 — deliverable at `.planning/M1-gap-report/REPORT.md`*
*GSD planning framework retired 2026-06-10; this file is now a frozen record of M1*
