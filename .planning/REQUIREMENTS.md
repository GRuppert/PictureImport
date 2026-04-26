# Requirements: PictureOrganizer

**Defined:** 2026-04-23
**Core Value:** No original file is ever lost — for every file in the library, the system must make it possible to identify the original (byte-identical to how the camera wrote it) so that a trustworthy baseline backup is possible.
**Milestone 1 Scope:** Written gap report — code + strategy, no data scanning, baseline-backup goal only.

## v1 Requirements

Each requirement is a falsifiable claim about the gap report artifact. "Done" means the report satisfies the claim and can be read to verify it.

### Report (core deliverable)

- [x] **RPT-01
**: A single gap-report artifact exists under `.planning/` (location set by roadmap) as the sole deliverable of Milestone 1
- [ ] **RPT-02**: The report is self-contained — a fresh reader gets a full picture without needing to cross-reference unrelated planning docs
- [x] **RPT-03
**: The report cites specific source files by `path:line` (or by method + file) for every claim about what the existing codebase does, does not do, or does incorrectly
- [x] **RPT-04**: The report opens with an executive summary answering in order: what the baseline end-state is, what already exists toward it, what's missing, and the shortest ordered path to close the gap
- [x] **RPT-05
**: The report references the Milestone 1 classification bins (Original / Descendent / Invalid-or-ignore / Unknown) exactly as locked in PROJECT.md — no silent redefinition

### Scope Boundaries Captured

- [x] **SCOPE-01
**: The report explicitly states it covers the baseline-backup milestone only; the folder-watcher service and file-level self-governance are called out as deferred to future milestones
- [x] **SCOPE-02
**: The report states clearly that no data was scanned to produce it (code + strategy only), and notes what a future data-state audit would additionally measure on the real ~100k-file library

### Classification Scheme Documented

- [x] **CLS-01
**: The report records the four classification bins and their roles: Original / Descendent / Invalid-or-ignore (persisted fault finding) / Unknown
- [x] **CLS-02
**: The report captures the Original definition ("byte-identical to camera (device includes scanners, per D-06)") together with documented device-class exceptions surfaced by research (in-camera HDR, iPhone Live Photos, iCloud "Optimize Storage", messenger re-encode) so that the gap report calls for a per-source-device trust tier
- [x] **CLS-03
**: The report captures the Invalid-or-ignore role as a persisted fault finding with two population sources (auto: unparseable / stripped / truncated; manual: failed-edit quarantine), and captures the detection-source via the invalid_reason enum (stripped / damaged / truncated / manual / other — per D-17, D-18) rather than as separate classification bins
- [x] **CLS-04
**: The report captures the partial-lineage tolerance: Original required per file, Leaf(s) ideally known, middle ancestry may remain undecided — and explicitly flags that "Unknown" must be a persistent state, not collapsed into Original/Descendent under pressure

### Code Capability Audit

Each AUD-XX requirement is satisfied when the report contains a section auditing that capability family against the baseline goal, with present / missing / broken findings, each anchored to source.

- [x] **AUD-01**: Audit of the content-hashing pipeline (`Service/Hash/MediaFileHash`, `JPGHash`, `TIFFHash`, `MP4Hash`) — what it currently computes, whether it distinguishes file-level / media-payload / EXIF hashes, and specifically whether the distributed three-hash identity is correctly wired across `MediaFileVersion.filehash` (fullHash), `Image.odid` (mediaHash), and a currently-missing column for exifHash (per D-12)
- [x] **AUD-02**: Audit of EXIF read/write (`ExifService`, `ExifReadWriteIMR`, `ExifReadWriteET`) — which EXIF fields are trustworthy as provenance evidence vs. which are rewritten by common editors; applicability to the Descendent and Invalid detection paths
- [x] **AUD-03
**: Audit of the version-tree schema and services (`MediaFile` / `MediaFileVersion` / `MediaFileInstance`, associated DAOs and services) — whether it can carry the 4-bin classification, a per-decision audit trail (TrackingEntity per D-19), a three-hash identity, and a trust-tier field without structural rework; what SQL/schema changes would be required (minimum: the missing `invalid_reason` enum column and `invalid_note` TEXT column per D-18)
- [x] **AUD-04**: Audit of the comparison / duplicate-listing views (`Service/Comparison`, `comparePanel.fxml`, `compareTableView.fxml`) — whether they are adequate for human-in-the-loop lineage review at scale, or what extensions are needed
- [x] **AUD-05
**: Audit of the rename / file-writing pipeline (`Service/Rename/RenameService`, `FileNameFactory`, `JPGHash.writeImageHash`/`addBackupExif`, `ExifReadWriteET` write paths) against the pitfalls-research rule that all file-writers must freeze during classification — enumerate every code path that could mutate a file in the library
- [x] **AUD-06
**: Audit of known scale blockers against the eventual ~100k-file / few-TB scan: persistence (`CRUDDAOImpHib` commit-per-call, EAGER fetches on `MediaFileVersion`, O(n²) queries, `c3p0.unreturnedConnectionTimeout`, Hibernate DEBUG logging) — flag the subset that must land before any library-wide scan is attempted, cross-referenced to `.planning/codebase/CONCERNS.md`
- [x] **AUD-07
**: Audit of the UI / workflow path for the human-in-the-loop decisions: how candidates are surfaced, how decisions are recorded with an audit trail, how decision fatigue is managed, and what per-file classification UI (hinted at in CONCERNS.md as stub) would be needed
- [x] **AUD-08
**: Audit of integrity-check and file-parsing code (`JPGHash.checkIntegrity` and peers) against the three-way Invalid split — specifically flagging the `TIFFHash` MakerNote TODO branch and any parser paths that would false-positive Invalid on legitimate camera output

### Strategy Recommendations

- [x] **STR-01**: For every gap the report flags, it names a concrete closure strategy — not merely "this is missing"
- [x] **STR-02**: Recommendations are ordered into a proposed phase sequence with explicit dependencies (what unblocks what), and the ordering respects scale-prep-before-library-scan
- [x] **STR-03**: Each recommendation identifies its downstream phase category: hashing / integrity / classification / lineage / UI / dedup / scale-prep
- [x] **STR-04**: Each recommendation cross-references `.planning/research/PITFALLS.md` — for every pitfall likely to hit the baseline path, the strategy names the guard (D-32 narrowed: walked-pitfall guards = Pitfall 10 only; D-NN + CONCERNS.md § <entry> fallback for the rest)
- [x] **STR-05**: The report surfaces open questions that a future data-state scan or user-inventory step would answer — minimally: which hash `MediaFileVersion.filehash` currently holds (verified from import code), the source-camera / phone inventory, Garmin FIT usage, and whether any pre-Milestone-1 backup exists that could serve as an independent verification reference

## v2 Requirements

Deferred — tracked here so the Milestone 1 report can cite them explicitly as "future, out of scope" rather than silently ignoring them.

### Data-state audit

- **DATA-01**: One-shot scan of the real library measuring: how many files already have a hash recorded, how many have parseable EXIF, how many fall into each candidate classification bin
- **DATA-02**: Source-camera/device inventory (from EXIF across the library) to ground the per-device trust-tier work
- **DATA-03**: Drive / backup-location inventory with per-drive counts and overlap estimates

### Baseline execution

- **EXEC-01**: Hashing + three-way integrity pipeline implemented end-to-end (file-level, media-payload, EXIF-structure) with persisted results
- **EXEC-02**: Classification engine populating the 4 bins with an audit trail
- **EXEC-03**: Human-review UI for surfacing ambiguous lineage decisions with recorded reasoning
- **EXEC-04**: In-band `porg:ImageHash` writeback (the existing `JPGHash.writeImageHash` wired into the classification path)
- **EXEC-05**: Two-phase independent-drive verification before any dedup is eligible
- **EXEC-06**: Dedup based on verified instances

### Self-governance and watching (explicitly deferred)

- **GOV-01**: Folder-watcher service wired to capture changes after baseline (partial implementation exists)
- **GOV-02**: EXIF written back into the JPG body so provenance survives DB loss
- **GOV-03**: Full content MD5 appended after the JPEG EOI marker (trailer scheme deferred per recent commit notes)

## Out of Scope

| Feature | Reason |
|---------|--------|
| Scanning the real ~100k-file library in Milestone 1 | The deliverable is a written report; scanning comes later once gaps are planned |
| Backup execution (actual byte copy to cold storage) | Delegated to an external tool once the classification index is trustworthy |
| Folder-watcher service | Deferred — requires a stable baseline first |
| File-level self-governance (in-band EXIF, post-EOI MD5) | Deferred — future milestone after baseline is taken |
| Stack migration (Java version, ORM, DB) | Existing stack is fit for purpose; no evidence to revisit |
| Repackaging / renaming (fixing the `UI.Contoller` typo, PascalCase subpackages, singleton pattern) | Preserved to keep diffs focused on the baseline-backup work |
| Broad test-coverage backfill unrelated to classification/integrity paths | Report may flag gaps, but filling them is not Milestone 1 |
| Automated lineage without human verification | Design explicitly requires human-in-the-loop; pitfalls research confirms automation-only is unsafe at this scale |
| Perceptual-hash-driven classification | pHash is candidate-proposer only per pitfalls research, never a classifier |

## Traceability

Each v1 requirement maps to exactly one phase.

| Requirement | Phase | Status |
|-------------|-------|--------|
| RPT-01 | Phase 1 | Pending |
| RPT-02 | Phase 2 | Pending |
| RPT-03 | Phase 1 | Pending |
| RPT-04 | Phase 2 | Complete |
| RPT-05 | Phase 1 | Complete |
| SCOPE-01 | Phase 1 | Pending |
| SCOPE-02 | Phase 1 | Pending |
| CLS-01 | Phase 1 | Pending |
| CLS-02 | Phase 1 | Complete |
| CLS-03 | Phase 1 | Complete |
| CLS-04 | Phase 1 | Complete |
| AUD-01 | Phase 1 | Complete |
| AUD-02 | Phase 1 | Complete |
| AUD-03 | Phase 1 | Pending |
| AUD-04 | Phase 1 | Complete |
| AUD-05 | Phase 1 | Pending |
| AUD-06 | Phase 1 | Complete |
| AUD-07 | Phase 1 | Pending |
| AUD-08 | Phase 1 | Complete |
| STR-01 | Phase 2 | Pending |
| STR-02 | Phase 2 | Pending |
| STR-03 | Phase 2 | Pending |
| STR-04 | Phase 2 | Pending |
| STR-05 | Phase 2 | Pending |

**Coverage:**
- v1 requirements: 24 total
- Mapped to phases: 24
- Unmapped: 0

---
*Requirements defined: 2026-04-23*
*Last updated: 2026-04-22 — Traceability populated by roadmap step (24/24 mapped: 17 to Phase 1, 7 to Phase 2)*
