# Phase 1 Research: Scaffold & Audit

**Researched:** 2026-04-24
**Phase:** 01-scaffold-audit
**Domain:** Static-reconnaissance of `src/main/java/org/nyusziful/pictureorganizer/**` against REQUIREMENTS.md AUD-01..AUD-08
**Confidence:** HIGH (all anchors read directly from source this session)
**Deliverable produced by this phase:** `.planning/M1-gap-report/REPORT.md` (markdown only; no code)

<phase_requirements>
## Phase Requirements

| ID | Description (from REQUIREMENTS.md / ROADMAP.md) | Research Support |
|----|-------------------------------------------------|-------------------|
| RPT-01 | Single gap-report artifact exists under `.planning/` as the sole M1 deliverable | Path `.planning/M1-gap-report/REPORT.md` locked by ROADMAP.md phase goal |
| RPT-03 | Report cites specific source files by `path:line` for every claim about existing codebase | Per-AUD Evidence Index below supplies the anchors |
| RPT-05 | Report references the 4 M1 classification bins exactly as locked in PROJECT.md | Bin names: `Original / Descendent / Invalid-or-ignore / Unknown` (PROJECT.md Active req #4) |
| SCOPE-01 | Report states it covers baseline-backup only; watcher service + self-governance deferred | Wording targets below + PROJECT.md Out of Scope |
| SCOPE-02 | Report states no data was scanned; names what future data-state audit would measure | PITFALLS.md Pending Pitfall 10 + v2 `DATA-*` bucket |
| CLS-01 | Report records 4 bins with roles | PROJECT.md Active reqs #4–6 |
| CLS-02 | Report captures Original = byte-identical + device-class exceptions (in-camera HDR, iPhone Live Photo, iCloud Optimize, messenger re-encode) + **scanners** (D-06) | D-03..D-06 in CONTEXT.md |
| CLS-03 | Report captures Invalid role; reason-enum (`stripped / damaged / truncated / manual / other`) per D-18; **not** 3-bin split | D-17, D-18; requires wording amend (target below) |
| CLS-04 | Report captures partial-lineage tolerance; Leaf(s) plural; Unknown persistent | D-07..D-09; requires wording amend (`Leaf ideally known` → `Leaf(s) ideally known`) |
| AUD-01 | Audit hashing pipeline; distributed three-hash identity; flag missing `exifHash` persistence | Per-AUD Evidence Index § AUD-01 |
| AUD-02 | Audit EXIF read/write; trusted vs rewritten fields; Descendent/Invalid signal paths | Per-AUD Evidence Index § AUD-02 |
| AUD-03 | Audit schema; 4-bin capacity; audit trail; three-hash identity; missing `invalid_reason` + `invalid_note` | Per-AUD Evidence Index § AUD-03 |
| AUD-04 | Audit comparison/duplicate views for human-in-the-loop lineage review | Per-AUD Evidence Index § AUD-04 |
| AUD-05 | Audit rename/writer pipeline — writer-freeze set | Per-AUD Evidence Index § AUD-05 |
| AUD-06 | Audit scale blockers against ~100k file / few TB scan; cross-reference CONCERNS.md by name | Per-AUD Evidence Index § AUD-06 |
| AUD-07 | Audit UI workflow for human-in-the-loop decisions | Per-AUD Evidence Index § AUD-07 |
| AUD-08 | Audit integrity / parsing; `TIFFHash` MakerNote TODO; false-positive Invalid paths | Per-AUD Evidence Index § AUD-08 |
</phase_requirements>

<user_constraints>
## User Constraints (from 01-CONTEXT.md)

### Locked Decisions (D-01..D-25)

- **D-01** Identity is three hashes distributed across existing schema (no single-column collapse):
  - `fullHash` → `MediaFileVersion.filehash` (whole-file MD5; new fullHash = new version)
  - `mediaHash` → `Image.odid` (pixel/payload MD5 via `MediaFileVersion → Media → Image`)
  - `exifHash` / `metaHash` → **not currently persisted — real gap** (AUD-01 Missing)
- **D-02** PITFALLS.md Pitfall 1's "schema collapses three-hash identity" framing is **rejected**. Phase 2 Strategy does not cite Pitfall 1 as a guard; it cites only the persist-exifHash gap sitting under it.
- **D-03** Original = native device output, byte-identical to what the capturing device wrote. "Device" includes scanners.
- **D-04** Multi-media-in-one-file containers (iPhone Live Photo HEIC+MOV, Lumia / Sony burst) = one file → one Original; every Media row inside inherits Original.
- **D-05** Independent physical files from one capture event: both native device output = both Original; HDR stacked from SDR = HDR Descendent; sensor-native HDR + compatibility SDR = SDR Descendent. Rule: derived / compatibility / synthesized layer = Descendent.
- **D-06** Scans: each physical scan = its own Original; two scans of the same print = two separate Originals (not duplicates, not siblings). `DateTimeDigitized` = scan instant.
- **D-07** Multiple Leaves per MediaFile are allowed and normal. Report wording: **Leaf(s) ideally known** (plural). Middle ancestry may remain undecided. `Unknown` persistent, never auto-collapsed.
- **D-08** No DAG, no merge-from-both-branches operation. Merging two diverged leaves = edit one leaf, produce a new child leaf.
- **D-09** Legitimate post-capture edits (DST correction, clock sync, GPS-time calibration) produce Descendent versions by the byte-identity rule. No special handling.
- **D-10** `DateTimeOriginal` is a hint for finding the Original, not ground truth. Byte-identity is the test; no cross-validation consensus across GPS / SubSecTime / MakerNote.
- **D-11** PITFALLS.md rewritten to hold the **project's position**, not unreviewed research. Rejected bodies removed. REPORT.md Phase 1 cites Current Project Rules by `D-NN`; Phase 2 cites only adjudicated rules + surviving pending pitfalls under STR-04.
- **D-12** AUD-01 re-scoped: confirm each hash writes to correct slot; confirm `MediaFileVersion.equals` / dedup respect distributed identity; confirm `(odid, type)` is the right mediaHash key; flag exifHash non-persistence as Missing; audit behaviour when `metaHash` changes but `odid` stays constant (Descendent signal).
- **D-13** AUD-02 additions: enumerate fields `ExifReadWriteIMR` / `ExifReadWriteET` **write back** (especially capture-timestamps); split read fields into **trusted** vs **likely-rewritten**; no cross-validation recommendation.
- **D-14** AUD-04 scope: UI lets user pick a leaf to edit and set parents manually. No merge-metadata capability needed.
- **D-15** AUD-05 freeze set: every code path that writes **any** timestamp field is part of the classification-time writer-freeze set.
- **D-16** AUD-07 M1 UX gap: file-level `FileSummaryDTO` Set-as-Parent stub (`SummaryController.java:226-233`, handlers missing). Filewatcher-driven automatic new-version-on-mutation = `GOV-01`, deferred.
- **D-17** `Invalid` is NOT a version-tree dead-end; it is a persisted fault finding. Descendents of Invalid are expected; `setParent` must NOT refuse Invalid traversal.
- **D-18** Persistence: `MediaFileVersion.invalid` (existing boolean) + `invalid_reason` (enum: `stripped / damaged / truncated / manual / other`) + `invalid_note` (TEXT, optional). AUD-03 Missing: the two new columns.
- **D-19** Audit trail: `TrackingEntity.upddate`/`updater` on the row is sufficient. No append-only `classification_decision` table.
- **D-20** Baseline inclusion: Invalid excluded if a byte-healthy alternative exists anywhere in lineage across any drive; otherwise included with flag (no data loss).
- **D-21** AUD-03 additions: confirm `MediaFileVersion.invalid` persisted + queryable; flag missing `invalid_reason`/`invalid_note`; `setParent` does NOT refuse Invalid (by design per D-17).
- **D-22** AUD-04 additions: UI must surface Invalid-lineage propagation; must let user find byte-equivalent/byte-healthy instances across drives for rehoming. Current `FolderSummaryDTO.compareWith` MATCH/DISTINCT/MIX doesn't filter by Invalid or surface cross-drive alternatives.
- **D-23** AUD-07 additions: needs (a) fault-flag UI on files, (b) "trace lineage from this Invalid node" view, (c) "find byte-healthy alternatives across drives" view.
- **D-24** DB-only provenance = known baseline-durability risk. Surface is broader than hash values (classification, Invalid flags, lineage parents, `TrackingEntity` audit). Closure = `GOV-*` family, deferred. M1 **names** the risk, does NOT remediate.
- **D-25** AUD-03 + AUD-06 addition: confirm `invalid_reason`/`invalid_note` missing AND no file-level provenance writeback path wired — `JPGHash.writeImageHash` / `writeXmpIntegrity` / `hasImageHash` exist but "no caller reaches them" (inside `pictureorganizer.**`). Flag as Missing-in-code affordance for `GOV-02`, NOT M1 action item.

### Claude's Discretion (D-26..D-29) — planner decisions with owner review cues

- **D-26** Phase 1 stubs only the sections it populates (Scope, Classification scheme, 8 AUD subsections, Open Questions placeholder). Phase 2 appends Executive Summary (top) + Strategy (bottom) without touching Phase 1's output.
- **D-27** Per-audit finding template: short prose "what is this capability" → `Present` bullets (with `path:line`) → `Missing` bullets (with closure hint + `D-NN` / CONCERNS.md ref) → `Broken` bullets (with `path:line` + failure mode). No structural severity / bin-impact / scale-prep fields — inline in prose.
- **D-28** Citation-first evidence density: `path:line` + one-line summary default; 2–5 line code excerpts only when line behaviour is non-obvious.
- **D-29** Plan decomposition: 1 scaffold wave + 9 append-only Wave-2 plans (AUD-01..AUD-08 + Open-Questions placeholder). Planner confirms append-only discipline in each plan's Protocol.

### Deferred Ideas (OUT OF SCOPE)

- **Folder-watcher service** for automatic new-version-on-mutation → `GOV-01`. Phase 2 Strategy can cite as post-baseline closure, tagged `GOV-*` per STR-03, deferred per STR-05. Partial code exists in sibling package `org.nyusziful.Main.*` (see Landmines).
- **In-band `porg:ImageHash` writeback** wired into classification pipeline → `EXEC-04`. Code exists (`JPGHash.writeImageHash`); not wired inside `pictureorganizer.**`. Mention only; no M1 recommendation.
- **Full-content MD5 after JPEG EOI** → `GOV-03`. Explicitly deferred per PROJECT.md commit history.

### Project Constraints (from .claude/CLAUDE.md)

- Single Bash tool call per command (no `&&` / `;`). Use dedicated tools (Read / Edit / Grep / Glob).
- No `cd`. Use absolute paths; single-quote Windows paths in Bash.
- Planner/executor communication concise (1–2 sentences unless explicitly asked for a plan).

### GSD config (`.planning/config.json`)

- `workflow.nyquist_validation = false` → Validation Architecture section is OPTIONAL per agent rules. **Included anyway** (user added as mandatory section 2 of the output spec), scoped to grep-verifiable acceptance checks against the markdown artifact itself (not test code).
- `workflow.plan_check = true`, `workflow.verifier = true` → REPORT.md subsections will be verified structurally before sign-off.
</user_constraints>

## Objective

This research file exists to answer: **"What does each planner / executor in Phase 1 need on their desk before they write their AUD subsection?"**

It is NOT exploratory. The 8 AUD dimensions and the 4-bin classification are locked upstream (REQUIREMENTS.md + PROJECT.md), the scope is fixed at `src/main/java/org/nyusziful/pictureorganizer/**` (CONTEXT.md Phase Boundary), and the plan decomposition is locked as 10 plans in 2 waves (D-29). The research contribution is:

1. A **per-AUD evidence index** — concrete `path:line` anchors for Present / Missing / Broken findings pre-catalogued so the 9 parallel Wave-2 plans can draw from a shared cheat-sheet instead of each re-walking 81k LOC.
2. **PITFALLS.md adoption map** — what is citeable and in which form (adopted / reframed / advisory-only).
3. **Wording-edit targets** — verbatim current/target strings in PROJECT.md / REQUIREMENTS.md so the planner can write grep-verifiable acceptance criteria for the wording-amendment plan.
4. **Landmines** — typo preservation, stale-line risk, rejected-pitfall guards, out-of-scope sibling package with active writers.
5. **Validation architecture** — grep-verifiable success criteria for each of the 10 plans, against REPORT.md (a markdown artifact; no test framework applies).
6. **Shared scaffolding anchors** — exact headings, section order, placeholder markers so Wave-2 appends work without renumbering.

---

## Scaffolding Anchors

For the Wave-1 scaffold plan. Everything in this section is a **recommendation** grounded in D-26, D-27, D-28, D-29 (Claude's discretion with owner review cues in PLAN.md).

### Report file

- **Path:** `.planning/M1-gap-report/REPORT.md` (locked by ROADMAP.md Phase 1 Goal + RPT-01 + PROJECT.md Active req #1).
- **Directory must be created** by scaffold plan (`.planning/M1-gap-report/` does not exist yet — verified via `ls .planning/`).

### Section order — Phase 1 writes

Phase 1 stubs only sections it populates (D-26). Recommended file layout with Phase-2 reserved slots marked:

```
# Milestone 1 — Baseline-Backup Gap Report

<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->
<!-- Phase 2 writes the "Executive Summary" section here.        -->
<!-- Phase 1 MUST NOT write above this marker.                    -->

## Scope                                    ← Phase 1 (scaffold plan)

## Classification Scheme                    ← Phase 1 (scaffold plan)
### Bins
### Original (CLS-02)
### Descendent (derived from CLS-02 + D-05)
### Invalid-or-ignore (CLS-03 / D-17 / D-18)
### Unknown (CLS-04 / D-07)

## Code Capability Audit                    ← Phase 1 (8 parallel plans)
### AUD-01 — Content-hashing pipeline
### AUD-02 — EXIF read/write
### AUD-03 — Version-tree schema
### AUD-04 — Comparison / duplicate views
### AUD-05 — Rename / file-writing pipeline
### AUD-06 — Scale blockers
### AUD-07 — UI / workflow for human-in-the-loop
### AUD-08 — Integrity-check / file-parsing

## Open Questions                           ← Phase 1 (Wave-2 Open-Questions plan)

<!-- PHASE-2-STRATEGY-INSERTION-POINT -->
<!-- Phase 2 writes the "Strategy" section here, below Open Questions.  -->
<!-- Phase 1 MUST NOT write below this marker.                          -->
```

### Placeholder markers (required for Phase-2 append hygiene — per D-26)

The scaffold plan MUST insert both HTML-comment markers verbatim. Phase 2 greps for them to locate the two insertion points. Recommended exact strings (grep-verifiable):

- `<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->`
- `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->`

**Rationale for exec-summary position (top, not after the title):** RPT-04 (Phase 2) says "the report opens with an executive summary". The marker must sit below the H1 but above every Phase 1 section — otherwise Phase 2 would have to reorder Phase 1's output, violating D-26.

### Per-AUD subsection template (locked per D-27)

Each of the 8 AUD-XX H3 subsections uses this template verbatim. The planner will copy-paste this into each AUD plan's "output shape" field:

```
### AUD-XX — <capability name>

<1–3 sentence prose: what this capability does in the current codebase, plainly.>

**Present:**
- <one-line summary> — `path:line` (or `path` + method name).
  <optional 2–5 line excerpt ONLY if the line's behaviour is non-obvious>

**Missing:**
- <what's missing> — closure hint + D-NN back-reference (or CONCERNS.md entry name).

**Broken:**
- <failure mode> — `path:line` + CONCERNS.md entry name.
```

No structural severity tags. No bin-impact tags. No scale-prep flag as a field. Those appear inline in the prose where relevant. D-28 sets the evidence-density default to **citation-first**: `path:line` + one-liner is the norm; code excerpts only when the behaviour cannot be summarised in one line.

### Scope-section mandatory content (RPT-01 / SCOPE-01 / SCOPE-02)

Success criterion 2 of Phase 1 (ROADMAP.md) requires the Scope section to assert, in plain prose:

1. M1 covers **baseline-backup only**.
2. **Folder-watcher service** (`GOV-01`) and **file-level self-governance** (`GOV-02`, `GOV-03`) are deferred.
3. **No data was scanned** (code + strategy only).
4. Names **what a future data-state audit** would additionally measure on the real ~100k-file library (v2 `DATA-01`, `DATA-02`, `DATA-03` — counts per bin, source-camera inventory, drive/backup inventory).

Grep-verifiable tokens the scaffold plan must embed: `baseline-backup only`, `folder-watcher`, `self-governance`, `no data was scanned`, `DATA-01`, `DATA-02`, `DATA-03`.

### Classification-scheme mandatory content (RPT-05 / CLS-01..CLS-04)

Success criterion 3 of Phase 1 (ROADMAP.md) + D-03..D-09, D-17..D-20 require the Classification-scheme section to contain, in this order:

1. The **4 bin names verbatim**: `Original / Descendent / Invalid-or-ignore / Unknown` (RPT-05).
2. **Original** = byte-identical to camera; device includes scanners (D-03, D-06). Exceptions: in-camera HDR, iPhone Live Photos, iCloud "Optimize Storage", messenger re-encode (all from PITFALLS.md Pending Pitfall 2 body — adopted as device-class exceptions under CLS-02).
3. **Descendent** rules from D-05 (derived / compatibility / synthesized = Descendent; HDR↔SDR example; legitimate post-capture edits per D-09).
4. **Invalid-or-ignore** as **persisted fault finding** (NOT dead-end, NOT taxonomy split — D-17). Reason enum: `stripped / damaged / truncated / manual / other` (D-18). Baseline inclusion rule (D-20).
5. **Unknown** persistent per D-07; Leaf(s) plural; middle ancestry may remain undecided.

Grep-verifiable tokens: `Original`, `Descendent`, `Invalid-or-ignore`, `Unknown`, `byte-identical`, `scanner`, `stripped`, `damaged`, `truncated`, `persisted fault finding`, `Leaf(s)`.

---

## Per-AUD Evidence Index

For every AUD-XX subsection below:
- **Scope files** — path list the executor should `Read` before writing findings. Scoped to `src/main/java/org/nyusziful/pictureorganizer/**` unless otherwise noted.
- **Present** — concrete anchors for "what is there".
- **Missing** — anchors (or negative citations) for "what is not there", with `D-NN` gate.
- **Broken** — concrete defect anchors (CONCERNS.md entries by name only; no new defects invented).
- **Gates** — the D-NN decisions from CONTEXT.md that constrain this audit.
- **PITFALLS.md citation policy** — what is citeable, in what form.

### AUD-01 — Content-hashing pipeline

**Scope files:**
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java` — dispatcher, `Type` enum, `getHash(File)` cache, `compute()`, `getDigest()`, `getFullHash(File)`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — `readDigest(byte[], ImageDTO)`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java` — `readDigest`, `getPointers` (pixel-matrix hash via IFD pointers).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java` — `readDigest` (mdat-atom only).
- `src/main/java/org/nyusziful/pictureorganizer/DTO/ImageDTO.java` — carrier of all three hashes.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java` — `filehash` column (fullHash slot).
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java` — `odid` column (mediaHash slot) + `orig_exif` blob (exifHash source).
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Media.java` — join table `MediaFileVersion ↔ Image`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java` — `readMediaFileInstance` (the import code path that computes hashes and writes them to the three slots).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/HashToFile.java` — CLI; prints `imageHash` + `exifHash` to a text file (parallel writeback path, not DB).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/VerifyHash.java` — CLI; compares stored vs recomputed.

**Present (candidate anchors):**
- Three-hash computation exists and produces distinct values — `ImageDTO` carries `mediaHash`, `exifHash`, `fullHash` (`src/main/java/org/nyusziful/pictureorganizer/DTO/ImageDTO.java:11-13`).
- Full-file MD5 (`fullHash`) computed in `MediaFileHash.compute` via `DigestInputStream` on file content (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:122-161`, specifically line 144: `imageDTO.fullHash = processHash(md5Digest.digest());`).
- Pixel/payload MD5 (`mediaHash`) via per-type dispatch (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:163-185`).
- JPEG EXIF-segment MD5 (`exifHash`) computed during `JPGHash.readDigest` (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:517-520`: `imageDTO.exifHash = MediaFileHash.processHash(digest);`).
- TIFF/RAW pixel-matrix MD5 via IFD `StripOffsets`/`TileOffsets` pointer walk (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:29-155`, `readDigest` wrapper at 355-380).
- MP4 `mdat` atom MD5 (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java:39-100`).
- `fullHash` persistence slot — `MediaFileVersion.filehash` column (`src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:23-24`).
- `mediaHash` persistence slot — `Image.odid` column with `@UniqueConstraint(columnNames = {"odid", "type"})` (`src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:14-25`).
- Raw EXIF bytes persisted as `byte[]` blob — `Image.orig_exif` (`src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:60-61`), so `exifHash` can be derived without a re-parse.
- Import path wires fullHash + mediaHash correctly — `MediaFileInstanceService.readMediaFileInstance` computes hash via `MediaFileHash.getHash(filePath.toFile())` (`src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:398`), creates `Image(imageDTO.mediaHash, …)` (`:405`), and passes `imageDTO.fullHash` to `MediaFileVersion` construction (`:428`, via `MediaFileVersionService.createMediaFileVersion`).
- CLI `HashToFile` writes **both** `mediaHash` and `exifHash` per file to a text file (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/HashToFile.java:19`) — parallel out-of-band provenance record (ties into D-24 durability surface).
- Hash-cache on `(canonicalPath, lastModified, size)` (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:75-120`).

**Missing (candidate anchors — all gated by D-01/D-02/D-12):**
- **`exifHash` is computed but never persisted.** Evidence: grep for `exifHash` in `src/main/java` returns ONLY four call sites (`ImageDTO.java:12`, `HashToFile.java:19`, `JPGHash.java:519`, `VerifyHash.java:36`); none write it to a DB column. No entity carries an `exif_hash` column (verified against `EmplyTables20231217.sql` canonical schema for `image`, `media_file_version`, `media_image`). **Closure per D-12: add persistence column on `Image` — or on a new entity — populated from `ImageDTO.exifHash` at the same point where `odid` is written. The computed value already flows through `ImageDTO`; the gap is a single write-path assignment + schema column + `persistence.xml` class registration if a new entity is introduced.**
- **No persisted `metaHash`.** (`metaHash` in CONTEXT.md D-01 is listed alongside `exifHash` as "not currently persisted — real gap"; verify by grep — no matches in `src/main/java`.) Note: `MetaData.java` is commented-out (`@Entity` and `@Table` annotations wrapped in `/* ... */` per `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MetaData.java:6-9`); the class is dead code, not a gap closure.
- **Descendent-signal case not implemented:** behaviour when `metaHash` changes but `odid` stays constant is the EXIF-rewrite signal for Descendent detection (D-12). No code in `MediaFileInstanceService.readMediaFileInstance` branches on this. Flag as Missing; closure = Phase 2 Strategy.
- **`MediaFileVersion.equals` compares only `filehash + size`** (`src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:101-106`), does not respect distributed identity (`odid` / `exifHash`). Two unsaved versions of different MediaFiles with coincident `filehash + size` return `equals == true`. Known TODO on line 105: `//TODO for broken files this might be not ok`. Cross-lists to CONCERNS.md Known Bugs → "MediaFileVersion.equals may collide for broken files".

**Broken (CONCERNS.md-sourced; do NOT invent):**
- **CONCERNS.md "MediaFileVersion.equals may collide for broken files"** — `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:102-106`. For unsaved versions with `id == -1`, equality falls back to `filehash + size` only; empty-hash (`EMPTYHASH = "XXXX..."`, per `MediaFileHash.java:26`) broken files of same length return equal.

**Cross-listing:**
- AUD-05 writer-freeze set must include any code path in AUD-01 that rewrites the file — `MediaFileHash`'s `compute()` is read-only. The `hash.exe` launch4j wrapper (`HashToFile`) only writes to a separate `.md5`-like text file, not the image file — verified, no file-mutation.

**Gates:** D-01, D-02, D-12. AUD-01's **entire framing** is bounded by D-12 re-scope. The original REQUIREMENTS.md wording ("specifically whether `MediaFileVersion.filehash` as a single column is sufficient to carry a three-hash identity") is wording-amended per target below.

**PITFALLS.md citation policy for AUD-01:**
- Pitfall 1 (MD5-as-identity): **REJECTED framing** (D-02). Do NOT cite Pitfall 1 as a guard. Cite only the surviving `exifHash`-persistence gap; cite it via D-01 / D-12, not via Pitfall 1.

---

### AUD-02 — EXIF read/write

**Scope files:**
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java` — facade.
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java` — metadata-extractor path (read-only).
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java` — ExifTool shell-out path (read + write).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — `writeImageHash` / `writeXmpIntegrity` / `addBackupExif` APIs (present but unreachable inside `pictureorganizer.**`).

**Present (candidate anchors):**
- Two read paths: in-process `metadata-extractor` via `ExifReadWriteIMR.readMeta` (`src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:253-316`), and ExifTool shell via `ExifReadWriteET.exifTool(...)` (`src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:167-206`).
- Facade: `ExifService.readFileMeta` / `readMeta` / `getExif` / `createXmp` / `updateExif` / `addXmpHistoryEvent` (`src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java:32-78`).
- Format dispatch in `ExifReadWriteIMR.readDrew` (`src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:351-384`) — JPG / TIFF / ARW / DNG / NEF / PNG / BMP / GIF / AVI / MOV / MP4 / HEIF.
- **Read fields extracted** (enumerated in `ExifReadWriteIMR.readFileMeta` switch `:103-213`): `Model` / `tiff:Model` / `Device Model Name`, `xmpMM:InstanceID`, `xmpMM:DocumentID`, `xmpMM:OriginalDocumentID`, `Offset Time Original`, `Date/Time Original`, `Creation Time`, `exif:DateTimeOriginal`, `Image Quality`, `Duration in Seconds`, `Duration`, `Orientation`, `Image Description`, `Windows XP Title`, `Make`, `Windows XP Keywords`, `Keywords`, `Rating` / `xmp:Rating`, `Sequence Number` (Sony MakerNote `TAG_SEQUENCE_NUMBER`).
- **Write fields (the freeze-set cross-reference for AUD-05):**
  - `ExifReadWriteET.updateExif` writes whatever ExifTool tag-value pairs are passed through `valuePairs`. Caller adds `-overwrite_original` (`:155-158`). This is a **raw file-mutation write**.
  - `ExifReadWriteET.createXmp` shells `exiftool … -o <file>.xmp` (`:140-145`) — creates sidecar; does NOT mutate the source image. Not a freeze-set member.
  - `ExifService.addXmpHistoryEvent(file, ver, changes, previousImageHash)` (`src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java:71-78`) routes through `XmpHistoryWriter.addEvent` — writes xmpMM:History into the file or xmp sidecar. **File-mutation write on images without sidecars.**
  - The (commented-out) `RenameService.updateExif` body at `:466-484` shows the designed flow: `ExifService.updateExif(exifMissing, getFile().getParentFile())` — which writes tags like `-DateTimeOriginal=…`, `-xmp:DateTimeOriginal=…`, `-Model=…`, `-Make=…` (`:457-462` `addExif(ZonedDateTime)` builds these). **Live code path exists via `ExifService`, even though the `RenameService` orchestration is commented out.**
- **Trusted vs likely-rewritten splits (per D-13, hint for Descendent-detection signal design):**
  - Trusted: `Make`, `Model`, `Device Model Name` (`tiff:Model`), `Sequence Number` (MakerNote), `Image Quality`.
  - Likely-rewritten: `Date/Time Original`, `exif:DateTimeOriginal`, `Creation Time`, `Offset Time Original`, `Rating`, `xmp:Rating`, `Keywords`, `Windows XP Keywords`, `Windows XP Title`, `Orientation` (commonly rewritten by viewers on rotate).
- **Latent affordance (unreachable inside `pictureorganizer.**` — per D-25):**
  - `JPGHash.writeImageHash(File, String)` (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:586-600`) — writes `porg:ImageHash` XMP property.
  - `JPGHash.readImageHash(File)` (`:569-577`), `JPGHash.hasImageHash(File)` (`:560-562`).
  - `JPGHash.writeXmpIntegrity(File)` (`:620-646`) — computes an 8-byte MD5 of the serialised XMP packet with the XmpIntegrity value zeroed, writes it back.
  - `JPGHash.verifyXmpIntegrity(File)` (`:654-674`).
  - `JPGHash.addBackupExif(File, boolean)` (`:113-162`) — carries `//TODO use it` on line 112. Cross-lists to CONCERNS.md "JPG backup-exif 'use it' path".

**Missing (candidate anchors):**
- **No caller inside `pictureorganizer.**` reaches `writeImageHash` / `writeXmpIntegrity` / `hasImageHash` / `readImageHash` / `addBackupExif`.** Grep inside scope: only self-references in `JPGHash.java` and the commented-out invocation in `JPGMediaFileInstance.java:29-46` (verified — block is wrapped in `/* ... */`). **Affordance for `GOV-02`, per D-25 — NOT an M1 action item, flag as Missing-in-code affordance.**
- **No capture-timestamp writeback inside the active `pictureorganizer.**` import pipeline** — the `RenameService` `compareDate` / `addExif(ZonedDateTime)` body at `:366-391` and `:457-462` is inside the commented-out `RenameService.fileToTableViewMediaFile` block (`:188-245`). Confirm the commented-out state; this matters for AUD-05's freeze set.
- **No cross-validation consensus across timestamp fields** (per D-10). That is **by design**, not a gap — note it in prose without framing as Missing.

**Broken (CONCERNS.md-sourced):**
- CONCERNS.md Fragile Areas → "Exif write path `ExifReadWriteIMR` / `ExifReadWriteET`" — `ExifReadWriteET.java:28` carries chunk-size-100 caveat `//TODO handle it!` (`:27`) and "single files have a different output format" comment (`:28`); `ExifReadWriteIMR.java:170` has `//TODO thmbnail meta should be separated` (CONCERNS.md Missing Critical Features → "Hash thumbnail separation").
- CONCERNS.md Test Coverage Gaps → "Exif tests are prototypes" — `ExifReadTest.getTest`, `ExifReadWriteTest.copyXmpTest` / `copyExifTest` end with `fail("The test case is a prototype.")` or `@Ignore`.

**Gates:** D-10, D-13, D-15, D-25. **D-15 binds AUD-05's freeze set to AUD-02's write enumeration** — the ExifTool write path IS the writer-freeze-set member for timestamp fields.

**PITFALLS.md citation policy for AUD-02:**
- Pitfall 4 (trusting `DateTimeOriginal`): **PARTIALLY ACCEPTED, REFRAMED** (D-10). Adopt: enumerate writeback fields; trusted vs rewritten split. Reject: cross-validation consensus recommendation. Cite via D-10 / D-13, not via Pitfall 4 as a guard.

---

### AUD-03 — Version-tree schema + DAOs + services

**Scope files:**
- Entities: `MediaFile.java`, `MediaFileVersion.java`, `MediaFileInstance.java`, `Image.java`, `Media.java`, `MetaData.java` (commented-out), plus subtype classes `JPGMediaFile.java`, `JPGMediaFileVersion.java`, `JPGMediaFileInstance.java`, `RAWMediaFile*.java`, `VideoMediaFile*.java`, `JPGMedia.java`, `RAWMedia.java`, `VideoMedia.java` (all under `DAL/Entity/`).
- `TrackingEntity.java` — audit-trail superclass.
- `src/main/resources/META-INF/persistence.xml` — entity list (explicit; no autoDetect).
- `src/main/resources/SQL/EmplyTables20231217.sql` — canonical current schema (MySQL 8.0.19 dump dated 2023-12-17; the **actual** current schema, NOT `createDB.sql` at repo root which is a pre-refactor snapshot).
- `src/main/resources/SQL/schema.sql` — `CREATE SCHEMA devpictureorganizer` only.
- DAOs: `CRUDDAOImpHib.java` (generic), `MediaFileVersionDAOImplHib.java`, `MediaGeneralDAOImplHib.java`.
- Services: `MediaFileVersionService.java`, `MediaFileInstanceService.java`.

**Present (candidate anchors):**
- 4-bin classification **capacity via existing columns**:
  - Original: `MediaFile.originalVersion` FK (`src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFile.java:29-31`) + `MediaFileVersion.parent == null` convention (`MediaFileVersion.java:117-119`, `isOriginal()`).
  - Descendent: `MediaFileVersion.parent` FK (`MediaFileVersion.java:29-31`, self-referencing ManyToOne `parent_id`).
  - Invalid-or-ignore: `MediaFileVersion.invalid` boolean column (`MediaFileVersion.java:52-53`) — **persisted** as `tinyint unsigned` in the current schema (`EmplyTables20231217.sql:201`).
  - Unknown: absence of `parent_id` + absence of a classification mark = de-facto Unknown. No dedicated column, consistent with D-07 that "Unknown" is a persistent state by virtue of not having claimed a classification.
- Audit trail: `TrackingEntity` `@MappedSuperclass` adds `credate`, `creator`, `upddate`, `updater` with `@PrePersist`/`@PreUpdate` (see ARCHITECTURE.md Tracking entity section; also `EmplyTables20231217.sql:203-206`). Satisfies D-19 (no append-only table).
- Three-hash identity slots:
  - `fullHash` → `MediaFileVersion.filehash` VARCHAR(32) (`EmplyTables20231217.sql:190`, entity `MediaFileVersion.java:23`).
  - `mediaHash` → `Image.odid` VARCHAR(32) NOT NULL (`EmplyTables20231217.sql:59`, entity `Image.java:24-25`).
  - `exifHash` — see AUD-01 Missing.
- Lineage mutation API: `MediaFileVersionService.setAsOriginal / setAsInvalid / setParent` (`src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileVersionService.java:81-91`) → `MediaFileVersionDAOImplHib` (`:114-160`).
- Cycle-detection in `setParent` via `MediaFileVersion.isAncestor` (`MediaFileVersionDAOImplHib.java:152-160`; `MediaFileVersion.java:217-224`).
- Schema migration policy: `hibernate.hbm2ddl.auto=validate` (`src/main/resources/META-INF/persistence.xml:44`) — schema changes must ship via SQL scripts (`src/main/resources/SQL/` or root-level `*.sql`).

**Missing (candidate anchors; all gated by D-18 / D-21 / D-25):**
- **`invalid_reason` column — does not exist.** Verification: grep `invalid_reason` in `G:\Repo\JAVA\PictureImport` returns matches only inside `.planning/` docs — zero matches in `src/main/` (entity code, persistence.xml, or any `*.sql` file). **Closure per D-18: add `invalid_reason` ENUM column on `media_file_version` with values `stripped / damaged / truncated / manual / other`; ship via a new `src/main/resources/SQL/<date>-invalid-reason.sql` migration + an `@Enumerated(EnumType.STRING)` field on `MediaFileVersion`.**
- **`invalid_note` column — does not exist.** Same verification as above (no matches in `src/main/`). **Closure per D-18: add `invalid_note` TEXT column on `media_file_version`, same migration file.**
- **Image unique constraint drift (newly surfaced during research — worth flagging as Open Question or deeper Missing finding).**
  - Entity says: `@UniqueConstraint(columnNames = {"odid", "type"})` (`Image.java:14-17`).
  - DB dump says: `UNIQUE KEY ODID_UNIQUE (odid, type, valid)` (`EmplyTables20231217.sql:86`) — with `valid` as a third key column.
  - With `hibernate.hbm2ddl.auto=validate`, Hibernate 6 historically does NOT validate unique-constraint column composition (it validates column presence and types only). Result: JPA annotation is a weaker constraint than the DB; running with a fresh `create` / `create-drop` hbm2ddl would produce a **different** schema than what the DB currently has. Relevant to D-01's "unique on `(odid, type)` is the right mediaHash key" framing — the DB currently makes it `(odid, type, valid)`. **Note as Open Question: which form is authoritative for the D-01 mediaHash identity rule?**
- **Schema does not persist `exifHash`** (cross-ref AUD-01 Missing; add corresponding column to `image` or a new entity).
- **No file-level provenance writeback path wired (per D-25).** `JPGHash.writeImageHash` exists; no caller inside `pictureorganizer.**` reaches it. **Flag as Missing-in-code affordance for `GOV-02`, NOT an M1 action item.**

**Broken (CONCERNS.md-sourced):**
- CONCERNS.md Tech Debt → "Version tree — unfinished pieces":
  - `FileSummaryDTO context menu is a stub` — `SummaryController.java:226-233` (cross-lists to AUD-07).
  - `specificVersions` populated only on root nodes — `MediaGeneralDAOImplHib.java:119-177` (specifically the root-building vs child-building pass gap).
  - Second parent-reconciliation pass lacks a `break` — `MediaGeneralDAOImplHib.java:214-228` (last-match-wins instead of first-match-wins; inconsistent with labelled `continue nodeLoop` pattern).
  - `@DiscriminatorValue("DEF")` on the base `MediaFileVersion` means rows with unrecognised `file_type` silently deserialise as plain `MediaFileVersion` — `MediaFileVersion.java:12-17`.
- CONCERNS.md Known Bugs → "Foreign-key failure on media persist (logged in TODO)" — surface is in `MediaFileInstanceService` persist flow + `MediaFileInstanceDAOImplHib`; probable cause is `Media` being persisted before its parent `MediaFileVersion` has an assigned id. Mention as schema/service-layer broken interaction.
- CONCERNS.md Fragile Areas → "JPAConnection singleton + DBMode static switch" — `src/main/java/org/nyusziful/pictureorganizer/DAL/JPAConnection.java:14-73`; static mode only affects URL at lazy constructor time, post-instantiation `setMode` has no effect. Relevant to schema audit because it determines which DB the validate runs against.

**Gates:** D-01, D-12, D-17, D-18, D-19, D-21, D-25.

**PITFALLS.md citation policy for AUD-03:**
- Pitfall 6 (Invalid-as-taxonomy-split): **REJECTED as taxonomy** (D-17). Adopt: three failure modes are detection sources for one flag, captured via `invalid_reason` enum. Reject: splitting into three classification bins.
- Pitfall 7 (Invalid-as-dead-end): **REJECTED** (D-17, D-18). Adopt: `setParent` must NOT refuse Invalid traversal; Descendents of Invalid are expected; no append-only `classification_decision` table (D-19). Reject: dead-end framing.
- Do NOT cite Pitfalls 6 or 7 as guards in REPORT.md. Cite via D-17..D-20.

---

### AUD-04 — Comparison / duplicate views

**Scope files:**
- `src/main/resources/fxml/comparePanel.fxml` — TabPane with 4 tabs: Pairs / Duplicates / Modified pic / Singles.
- `src/main/resources/fxml/compareTableView.fxml` — TableView for duplicates.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java` — controller for `comparePanel.fxml`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/CompareTableViewController.java` — controller for `compareTableView.fxml`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/Duplicate.java` — EXIF-diff comparison engine used by the Duplicates tab.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparableMediaFile.java` — file wrapper with id/odid/dId/iID parsed from filename via `FileNameFactory.getV`.
- `src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java` — `compareWith` returns `MATCH` / `DISTINCT` / `MIX`.
- `src/main/java/org/nyusziful/pictureorganizer/DTO/FileSummaryDTO.java` — per-file summary.
- `src/main/java/org/nyusziful/pictureorganizer/DTO/VersionDTO.java` — version-tree node DTO.
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java` — Collision-tree + Version-tree UI (also in AUD-07).
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java` — `loadDirectoryVersionStatus` / `loadDirectoryVersions` SQL aggregates.

**Present (candidate anchors):**
- **4-tab duplicate surface** — `ComparePanelController.initialize` walks `fromFiles × toFiles`, pairs by `iID` / `dID` / `odID` equality (parsed from filename by `FileNameFactory.getV`), populates `pairs`, `duplicates`, `modpic`, `singles` lists (`src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java:60-81`).
- **EXIF-level duplicate diff** — `Duplicate.compareMeta` (`src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/Duplicate.java:97-142`) reads both files' metadata via `ExifService.readMeta`, filters an "unimportant" tag list (`:35-62`), and builds a `footprint` list of differing tags; Sequence-Number divergence flagged as `"Bracketing"` (`:116-121`).
- **Per-directory Collision tree** — `SummaryController.initialize` populates a `TreeView<SummaryDTO>` where each `DirectorySummaryDTO` with `getIds("Collision")` non-empty is lazily expandable (`src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:73-94`).
- **Folder-vs-folder version compare** — `FolderSummaryDTO.compareWith` returns `MATCH (0)` / `DISTINCT (-1)` / `MIX (1)` based on set-overlap of `mediaFileVersionIds` (`src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java:17-19, 61-69`), used by `MediaGeneralDAOImplHib.loadDirectoryVersionStatus` (`:72-116`).
- **Leaf-edit lineage mutation** at folder level — context-menu `Set as Parent` on `FolderSummaryDTO` (`SummaryController.java:193-227`) walks sibling tree items, calls `mediaFileVersionService.setParent(child, parent, true)` after ambiguity check (`:197-202` pops `JOptionPane` when >1 version). Satisfies D-14's "UI lets human pick a leaf and set parents manually" at folder level.
- **Compare entry point from MainController** — `handleCompareButtonAction` → `compare()` loads `/fxml/comparePanel.fxml` (`src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java:247-300`).

**Missing (candidate anchors; gated by D-14 / D-22 / D-23):**
- **No Invalid-flag filtering in comparison views.** `FolderSummaryDTO.compareWith` and `loadDirectoryVersionStatus` treat Invalid and non-Invalid versions identically. Per D-22, the comparison view needs to surface Invalid-lineage propagation to support the rehoming workflow. Closure = Phase 2 Strategy.
- **No cross-drive byte-healthy alternative view.** Per D-22/D-23, UI must let the human find byte-equivalent-or-byte-healthy instances across drives to rehome to. Current surface: `ComparePanelController` works on directory pairs on the local filesystem only (`:42-47` reads `commonProperties.getFromDir()` + `getToDir()`); no drive-agnostic "find this version on every drive" query exists. Closure = Phase 2 Strategy.
- **`specificVersions` only on root nodes** (cross-lists from AUD-03 Broken). Child `VersionDTO` nodes' tooltip "New Files:" section is always empty (`VersionTreeCell.updateItem` at `SummaryController.java:255-258` calls `item.getSpecificVersions()` unconditionally). Human-in-the-loop review of child version contents is therefore impoverished.
- **`ComparePanelController` hardcoded pair-semantics** — matches are built from **filename-embedded** `iID` / `dID` / `odID` (V5/V6 naming convention parsed by `FileNameFactory.getV`); files NOT already renamed to V5/V6 return `null` for these IDs and end up in `singles` by default. This is a filename-first approach, not a hash-first approach, limiting comparison to already-processed library subsets. Closure = note as architectural limitation; Phase 2 Strategy.
- **No merge-metadata surface** — correctly absent per D-08 / D-14. **Do NOT frame this as Missing**; note in prose that merge-metadata is explicitly out of scope by decision, not a gap.

**Broken (CONCERNS.md-sourced):**
- CONCERNS.md Tech Debt → "Version tree" → "Second parent-reconciliation pass lacks a break" (`MediaGeneralDAOImplHib.java:214-228`) — cross-listed from AUD-03.
- CONCERNS.md Fragile Areas → "Version tree code paths in `SummaryController` and `MediaGeneralDAOImplHib`" — zero test coverage; algorithm relies on folder-set intersection via `HashSet.retainAll` on `Folder.equals`.
- `CompareTableViewController.initialize` has a commented-out `table.getItems().addAll(input.get(index).getConflicts().toArray())` on `:104` — the per-row "show conflicts" dialog creates an empty table. Effectively a half-wired feature; cross-lists to AUD-07 decision-support gap. (This is pre-existing code; describe as Broken but cite `path:line`, do not invent new severity labels.)

**Gates:** D-08, D-14, D-22, D-23.

**PITFALLS.md citation policy for AUD-04:**
- Pitfall 3 (merge-from-both-branches): **REJECTED** (D-07, D-08, D-09). Do NOT cite as a guard.
- Pitfall 9 (perceptual hashing as lineage evidence): **Pending Owner Review, advisory-only** (D-11). pHash is not in the current codebase — grep confirms no `pHash` / `dHash` / `aHash` / `perceptualHash` identifiers in `src/main/java`. Do NOT cite as a locked guard in REPORT.md. If a concern about filename-parsed dedup surfaces, route through CONCERNS.md or flag as Open Question per CONTEXT.md Advisory-Only Pitfalls rule.

---

### AUD-05 — Rename / file-writing pipeline (writer-freeze set)

**Scope files:**
- `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java` — `write(Path, Path, WriteMethod, boolean)` is the active live path; `fileToTableViewMediaFile` body is commented-out.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/FileNameFactory.java` — filename builder V1–V6 + `getV(filename)` parser.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — `addBackupExif` / `writeImageHash` / `writeXmpIntegrity` (freeze-set members by rule; unreachable inside `pictureorganizer.**`, see AUD-02).
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java` — `updateExif` / `createXmp` (shell out to ExifTool).
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java` — facade including `addXmpHistoryEvent`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java` — `renameMediaFileInstance`, `readMediaFileInstance` (import path; issues file-mutating calls via `createXmp`).
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java` — `handleRenameButtonAction` / `handleRenameRecursiveButtonAction` / `handleMoveButtonAction` / `handleReorgButtonAction` / `handleSyncButtonAction` (UI entry points that launch tasks).
- `src/main/java/org/nyusziful/pictureorganizer/UI/Model/RenamingTask.java` — background-task base for rename ops.

**Present (writer-freeze-set candidates — every code path that MUTATES a file in the library):**

| # | Code path | File-mutation kind | Path:line anchor |
|---|-----------|--------------------|------------------|
| 1 | `RenameService.write(path, newPath, MOVE, overwrite)` | `Files.move` of main file + `.xmp` + `.bak` sidecars | `Service/Rename/RenameService.java:61-90`, specifically `:77-82` (MOVE branch) |
| 2 | `RenameService.write(path, newPath, COPY, overwrite)` | `Files.copy` — creates new file at `newPath` (source preserved) | `Service/Rename/RenameService.java:69-75` |
| 3 | `RenameService.validPath` | Creates directories | `Service/Rename/RenameService.java:92-97` |
| 4 | `MediaFileInstanceService.renameMediaFileInstance` | Wraps `RenameService.write`; also conditionally creates `.xmp` sidecar via `ExifService.createXmp` | `Service/MediaFileInstanceService.java:495-517`, specifically `:510` |
| 5 | `ExifReadWriteET.updateExif(valuePairs, directory)` | Shells `exiftool -overwrite_original …` — **mutates image bytes** | `Service/ExifUtils/ExifReadWriteET.java:154-158` |
| 6 | `ExifReadWriteET.createXmp(file)` | Shells `exiftool file -o file.xmp` — creates sidecar only, does NOT mutate source | `Service/ExifUtils/ExifReadWriteET.java:140-145` |
| 7 | `ExifService.addXmpHistoryEvent(file, ver, changes, previousImageHash)` | Routes to `XmpHistoryWriter.addEvent`; can mutate image file (xmp packet append) | `Service/ExifUtils/ExifService.java:71-78` |
| 8 | `JPGHash.addBackupExif(File, boolean)` | Rewrites JPEG as `.new`, `Files.move` original to `.bak`, `Files.move` `.new` to original. **File-mutation; TWO-STEP `Files.move` — not atomic** | `Service/Hash/JPGHash.java:118-162`, specifically `:150-152` |
| 9 | `JPGHash.writeImageHash(File, String hexHash)` | Rewrites JPEG XMP APP1 segment via `XmpAppSegment.rewriteWithXmpSegment` | `Service/Hash/JPGHash.java:586-600` |
| 10 | `JPGHash.writeXmpIntegrity(File)` | Same rewrite path as #9 | `Service/Hash/JPGHash.java:620-646` |
| 11 | `FileNameFactory.getFileName(ver, pictureSet, originalName, date, iID, dID, version)` | Name generator only — NOT a file-mutator. Lists here as the input to #1/#2. | `Service/Rename/FileNameFactory.java:268-279` |
| 12 | `MainController.SyncTask` → `MediaFileInstanceService.syncFolder` | Entire body of `syncFolder` is commented-out (`:156-223`); currently not a writer. | `Service/MediaFileInstanceService.java:155-224` |
| 13 | `MainController.ReorganizatorTask` → `reOrganizeFilesInSubFolders` | Body commented-out (`:235-296`); not currently a writer. | `Service/MediaFileInstanceService.java:233-298` |

**Capture-timestamp-writing paths (per D-15, these are freeze-set members by rule):**
- `ExifReadWriteET.updateExif` is the only live capture-timestamp writer inside `pictureorganizer.**`. Callable via `ExifService.updateExif`; designed callers (in commented-out `RenameService.compareDate` at `:366-391`) would pass `-DateTimeOriginal=…` / `-xmp:DateTimeOriginal=…` keys generated by `addExif(ZonedDateTime)` at `:457-460`. Although the **orchestration** is commented out, the API surface is live — any new caller could write timestamp fields today.

**Missing:**
- **No classification-lock mechanism** that blocks #1–#10 during classification. No `ClassificationLock` / `BaselineLock` / `WriterFreeze` service exists — grep `Lock` in `src/main/java` returns only JavaFX / Image-related matches, nothing classification-gated. Closure per D-15: Phase 2 Strategy must name a freeze mechanism that covers the external ExifTool shell process, not just in-process writers.
- **No atomic-write discipline** in `addBackupExif`. Current sequence at `JPGHash.java:150-152` is `Files.move` (original → `.bak`), then `Files.move` (`.new` → original). A crash between the two leaves the original-named file missing; only a `.bak` and a `.new` remain. No `FileChannel.force(true)` / cross-volume atomicity check. **Do NOT cite Pending Pitfall 8 as a guard** (advisory-only per D-11); note the failure mode directly at this `path:line`.
- **No provenance for tool-driven rewrites.** An ExifTool `-overwrite_original` invocation (path #5) produces a new whole-file MD5 but DB hashes are not updated in the same transaction. Closure = Phase 2 Strategy.

**Broken (CONCERNS.md-sourced):**
- CONCERNS.md Fragile Areas → "Exif write path `ExifReadWriteIMR` / `ExifReadWriteET`" (chunk-size caveat; mixed IMR + ET).
- CONCERNS.md Missing Critical Features → "JPG backup-exif 'use it' path" (`JPGHash.addBackupExif` has `//TODO use it` on `:112`; exists but unreached inside scope).
- CONCERNS.md Missing Critical Features → "New-version creation on exif backup" (`JPGMediaFileInstance.addExifbackup` commented out with `//TODO this should be a new Version` at `:29-37`).
- CONCERNS.md Missing Critical Features → "Re-organise existing files in subfolders" — `MediaFileInstanceService.reOrganizeFilesInSubFolders` body commented out at `:235-296` with `//TODO this is missing`.

**Gates:** D-09, D-15, D-24, D-25.

**PITFALLS.md citation policy for AUD-05:**
- Pitfall 8 (in-place rewriting): **Pending Owner Review, advisory-only** (D-11). Do NOT cite as locked guard in REPORT.md. The in-place rewrite risk is real in-code (`JPGHash.addBackupExif` two-step move, ExifTool `-overwrite_original`) — surface via CONCERNS.md citation or as Open Question per Advisory-Only Pitfalls rule.
- Pitfall 4 (timestamp rewrite as Descendent signal): **PARTIALLY ACCEPTED** via D-10/D-13/D-15. Cite the linkage "writeback paths are AUD-05 freeze-set members" via **D-15**, not Pitfall 4.

---

### AUD-06 — Scale blockers

**Scope files:**
- `src/main/resources/c3p0.properties` — connection-pool tuning.
- `src/main/resources/log4j2.xml` — logger config.
- `src/main/resources/META-INF/persistence.xml` — JPA unit, `hbm2ddl.auto=validate`.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/CRUDDAOImpHib.java` — per-call-commit pattern.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java` — `loadDirectoryVersions` / `loadDirectoryVersionStatus` O(n²).
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java` — three `FetchType.EAGER` relations.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileInstance.java` — three more `FetchType.EAGER` relations.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFile.java` — `mainMediaFile` `FetchType.EAGER`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java` — `readMediaFilesFromFolderInternal` import loop; `reOrganizeFilesInSubFolders` (`Files.find(path, Integer.MAX_VALUE, …)`).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java` — `getPointers` single-piece branch allocates `byte[Integer.MAX_VALUE]`.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/JPAConnection.java` — singleton `EntityManager`.

**AUD-06 must name the following CONCERNS.md entries by name (ROADMAP.md Success Criterion 5):**

1. **"`EAGER` fetch on `MediaFileVersion` relations"** — CONCERNS.md Performance Bottlenecks.
   - `parent` EAGER: `MediaFileVersion.java:29-31`.
   - `mediaFile` EAGER: `MediaFileVersion.java:33-35`.
   - `media` (`@OneToMany`) EAGER: `MediaFileVersion.java:55-56`.
   - Plus `MediaFileInstance` has `folder` / `mediaFile` / `mediaFileVersion` all EAGER (`MediaFileInstance.java:26-44`), and `MediaFile.mainMediaFile` EAGER (`MediaFile.java:19-21`) — combined N+1 amplifier for tree walks.
2. **"`CRUDDAOImpHib` commit-per-call"** — CONCERNS.md Performance Bottlenecks → "Per-entity transaction commit / close on every DAO call". Anchor lines: `CRUDDAOImpHib.java:30-52` (getAll), `:61-81` (getById), `:120-138` (persist), `:146-167` (merge), `:190-209` (delete). Commit + close default per call unless `batch=true` is passed — the escape-hatch pattern exists but default is wrong.
3. **"`c3p0.unreturnedConnectionTimeout=2`"** — `src/main/resources/c3p0.properties:3`. Paired with `debugUnreturnedConnectionStackTraces=true` at `:2`. Any hash / ExifTool call longer than 2 s loses its connection.
4. **"Hibernate DEBUG/TRACE logging"** — `src/main/resources/log4j2.xml:22-40`. Specifically: `org.hibernate.SQL` at `debug`, `org.hibernate.orm.jdbc.bind` at `trace`, `org.hibernate.stat` at `trace`, `org.hibernate.SQL_SLOW` at `trace`, `org.hibernate.cache` at `trace`, `com.mchange` at `DEBUG`.
5. **"O(n²) `loadDirectoryVersions`"** — CONCERNS.md Performance Bottlenecks. Anchor lines: `MediaGeneralDAOImplHib.java:72-116` (`loadDirectoryVersionStatus`'s pairwise `folders[i] × folders[j]` compare via `FolderSummaryDTO.compareWith`), and `:119-232` (`loadDirectoryVersions`'s three-pass nested loops over `versionToParent`).

**Additional scale items to surface (from CONCERNS.md Scaling Limits + Pending Pitfall 10 advisory — cite via CONCERNS.md only, not the pitfall):**

6. **In-memory directory scan** — `MediaFileInstanceService.reOrganizeFilesInSubFolders` uses `Files.find(path, Integer.MAX_VALUE, ...)` into a `HashSet<Path>` (`:242-244` — body commented out, but it's the designed approach). At multi-TB NAS tree scale, blows heap.
7. **Single global `EntityManager` per singleton** — CONCERNS.md Scaling Limits. `JPAConnection.java:66-74` reuses a single EM across tasks; multi-threaded access races.
8. **`TIFFHash.getPointers` single-piece branch** — `TIFFHash.java:95-107`. `int bufferSize = Integer.MAX_VALUE;` then `byte chunk[] = new byte[bufferSize]` — allocates ~2 GB just to digest a typical ~30 MB RAW. The multi-piece branch at `:108-151` uses a 4 KB chunk correctly.
9. **`ProgressLeakingTask` single-threaded** — CONCERNS.md Scaling Limits. No resume checkpoint, no parallel-drive option. Anchor: `UI/ProgressLeakingTask.java`.

**DB-only provenance (per D-25):**
- List **alongside** the scale items as a baseline-durability risk; acknowledge, **do not remediate** in M1. Closure tagged `GOV-*`, deferred. Anchors: credentials hardcoded in `persistence.xml:32-33` (`picture` / `picture`), no backup layer, `hbm2ddl.auto=validate` does not protect content. Phase 2 Executive Summary names DB durability as part of the baseline-trust surface (per D-24 decision).

**Missing:**
- **No pre-baseline dry-run benchmark.** Pending Pitfall 10 (advisory-only) suggests running a 1% sample rate; surface as Open Question under Phase 2 Strategy, not as a direct guard.
- **No resumable checkpointing** in import / hash / scan tasks. Closure = Phase 2 Strategy scale-prep phase.

**Broken:**
- No new Broken findings beyond the CONCERNS.md cross-references above. The scale items ARE the broken state; no separate in-code bug to add.

**"Must-land-before-any-library-wide-scan" subset (per ROADMAP.md Success Criterion 5):**

The AUD-06 plan MUST flag which subset of items 1–9 must land before any ~100k-file scan is attempted. Research recommendation (owner may override):

- **Blocking (must land first):** #2 `CRUDDAOImpHib` commit-per-call, #3 `c3p0.unreturnedConnectionTimeout=2`, #8 `TIFFHash` 2 GB allocation (silent OOM on a subset of RAWs). These fail the scan outright.
- **Serious but survivable:** #1 EAGER fetch, #5 O(n²) `loadDirectoryVersions`. Degrade throughput 10–100× but the scan completes.
- **Log noise / forensics:** #4 Hibernate DEBUG/TRACE — survivable at the cost of disk space.
- **Architectural, longer horizon:** #6 in-memory scan, #7 single EM, #9 single-threaded tasks — closure in a separate phase.

**Gates:** D-24, D-25 (DB-only provenance = durability risk listed alongside scale items, M1 action = acknowledge only).

**PITFALLS.md citation policy for AUD-06:**
- Pitfall 5 (DB-only hash storage SPOF): **ACCEPTED, scope-bounded** (D-24, D-25, tacit). Cite via D-24; note closure is `GOV-*`, deferred.
- Pitfall 10 (scale failures at 100k on 1k-tested): **Pending Owner Review, advisory-only** (D-11). Do NOT cite as locked guard. The concrete code-level concerns (EAGER, commit-per-call, c3p0 timeout, O(n²), Hibernate log level, in-memory scan, single EM) are already in CONCERNS.md Performance Bottlenecks + Scaling Limits — route citations **through CONCERNS.md**, not the pitfall. Where AUD-06 surfaces a new scale concern whose closure direction is unclear (e.g., resumable checkpointing), flag as Open Question per Advisory-Only Pitfalls rule.

---

### AUD-07 — UI / workflow for human-in-the-loop decisions

**Scope files:**
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java` — Collision-tree + Version-tree + `FolderSummaryDTO` and `FileSummaryDTO` context menus.
- `src/main/resources/fxml/summary.fxml` — root FXML loading `SummaryController`.
- `src/main/java/org/nyusziful/pictureorganizer/DTO/DirectorySummaryDTO.java`.
- `src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java`.
- `src/main/java/org/nyusziful/pictureorganizer/DTO/FileSummaryDTO.java`.
- `src/main/java/org/nyusziful/pictureorganizer/DTO/VersionDTO.java`.
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java` — task orchestration + Progress binding.
- `src/main/java/org/nyusziful/pictureorganizer/UI/Progress.java`, `src/main/java/org/nyusziful/pictureorganizer/UI/CurrentTask.java`, `src/main/java/org/nyusziful/pictureorganizer/UI/ProgressLeakingTask.java` — progress surface.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/TrackingEntity.java` — audit trail per D-19.

**Present (candidate anchors):**
- **Collision-tree** surfaces directories where one `MediaFile` has >1 non-merged version (`SummaryController.java:73-94`; `MediaGeneralDAOImplHib.loadDirectoryVersionStatus` at `:46-70`).
- **Version-tree** renders parent/child edges computed from `MediaFileVersion.parent_id` (`SummaryController.java:119-133` `updateVTree` + `addVTreeLevel`).
- **Folder-level decision actions** fully wired (post commit `5c29453`):
  - `Set as original` — `SummaryController.java:178-184` → `MediaFileVersionService.setAsOriginal(version, true)`.
  - `Set as invalid` — `:186-192` → `setAsInvalid(version, true)`.
  - `Set as Parent` — `:193-227` with ambiguity `JOptionPane` at `:199-200` when >1 version of a file in the folder.
  - `Copy path to clipboard` — `:164-173`.
- **Cycle-detection guard** in `setParent` — `MediaFileVersion.isAncestor` at `MediaFileVersion.java:217-224`.
- **Recorded audit trail** — `TrackingEntity` `upddate` / `updater` on every row, per D-19.
- **Progress indicator** — `MainController.initialize` binds `progressIndicator.progressProperty()` bidirectionally to `Progress.getInstance().getProgressProperty()` (`MainController.java:106-107`).

**Missing (the explicit M1 UX gap per D-16, D-22, D-23):**
- **`FileSummaryDTO` context-menu handlers missing** — `SummaryController.java:228-235`. The `FileSummaryDTO` branch adds three `MenuItem`s (`"Set as original"`, `"Set as invalid"`, `"Set parent"`) WITHOUT any `setOnAction` handlers, and falls back to a debug-only `contextMenu.setOnAction` that pops `JOptionPane.showMessageDialog("Works on " + ids)` at `:232-234`. **This is the locked M1-scope UX gap per D-16.** Closure hint per D-23(a): wire real handlers mirroring the folder-level handlers at `:178-192`; add file-level version-set handling.
- **No "trace lineage from this Invalid node" view** — per D-23(b). Current Version-tree renders the forest but has no Invalid-filtering affordance. Closure = Phase 2 Strategy.
- **No "find byte-healthy alternatives across drives" cross-reference view** — per D-23(c). Cross-drive search is not implemented anywhere (grep "drive" in `Service/` shows no cross-drive lineage query). Closure = Phase 2 Strategy.
- **No decision-fatigue management** for the Unknown queue per D-07 — no clustering UI, no group-by-camera-and-date surface. (Pending Pitfall 12 "Unknown as permanent" is advisory-only per D-11; note the gap via CONCERNS.md or Open Question, not as a locked pitfall guard.)
- **No recorded reason for `setAsOriginal` / `setAsInvalid` / `setParent` decisions beyond `upddate`/`updater`.** Per D-19 this is **by decision, not a gap** — note in prose; do NOT frame as Missing. (Pending Pitfall 13 is advisory-only and explicitly countered by D-19.)

**Broken (CONCERNS.md-sourced):**
- CONCERNS.md Tech Debt → "Version tree — unfinished pieces":
  - `FileSummaryDTO` stub (see Missing, same anchor).
  - `specificVersions` populated only on roots — child node tooltips at `SummaryController.java:255-258` always show empty "New Files:" list. (Affects review-quality; cross-lists to AUD-03, AUD-04.)
  - Second parent-reconciliation pass lacks a `break` — `MediaGeneralDAOImplHib.java:214-228`.
  - Debug scaffolding — `MediaGeneralDAOImplHib.main` at `:241-244` runs `loadDirectoryVersions(12)` against DEV; `WHATSNOW` scratchpad committed.
- CONCERNS.md Tech Debt → "`PresetUseCases.java` is a god-file" + NPE at `Main/PresetUseCases.java:296-307` — affects UI mental model, not version-tree directly; mention only if the executor decides it's in workflow-path scope.

**Gates:** D-16, D-19, D-22, D-23.

**PITFALLS.md citation policy for AUD-07:**
- Pitfall 12 (Unknown as permanent) + Pitfall 13 (no audit of human decisions): **Pending Owner Review, advisory-only** (D-11). Pitfall 13 is explicitly **countered** by D-19 (TrackingEntity suffices) — do not cite as a guard; if a concern surfaces, route via D-19 or CONCERNS.md. Pitfall 12 — decision-fatigue clustering — is advisory; surface related concerns via CONCERNS.md or Open Question.

---

### AUD-08 — Integrity-check / file-parsing

**Scope files:**
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — `checkIntegrity(File)` + `checkIntegrity(File, JPEGMediaFileStruct)` + `scan(File)` (segment walk).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java` — `readIFDirectory` (recursive; **MakerNote TODO** at `:224-237`).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java` — `readDigest` (mdat atom walk + EOF detection).
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPEGMediaFileStruct.java`, `JPEGSegment.java`, `ExifSegment.java`, `TIFFMediaFileStruct.java`, `ImageFileDirectory.java`, `IfdTag.java`, `BasicFileReader.java` — parsing primitives.
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java` — `readDrew` dispatcher (throws `ImageProcessingException` on "Unknown" type at `:380`).

**Present (candidate anchors):**
- **JPEG integrity check** — `JPGHash.checkIntegrity` walks segments and checks `addressFromPrevious == segment.getStartAddress()` + total length == file length (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:88-105`).
- **JPEG segment scanner** — `JPGHash.scan(BufferedInputStream, JPEGMediaFileStruct)` tolerates padding 0x00 bytes (`:420-423`), detects bad bytestuffing (`:380-382`), emits warnings on strange markers.
- **TIFF/RAW IFD walker** — `TIFFHash.readIFDirectory` recursive, with a whitelist of known SubIFD tag IDs (`:216-234`): 330 SubIFD, 34665 Exif IFD, 34853 GPS, **37500 MakerNote** (see Broken), 37724 Photoshop DocumentData, 40965 InteropOffset, 50740 MakerNote (variant), 50828 DNG OriginalRaw, 50933 ProfileIFD.
- **TIFF pixel-matrix hash** — `TIFFHash.getPointers` hashes stripe + tile image data via `StripOffsets` / `TileOffsets` (`:29-155`).
- **MP4 `mdat` walker** — `MP4Hash.readDigest` handles `largesize` + until-EOF conventions (`MP4Hash.java:58-66`).
- **Format dispatcher** — `ExifReadWriteIMR.readDrew` throws `ImageProcessingException("File format could not be determined")` on unknown extension (`:380`) — surfaces unparseable files as errors (fed by caller to `invalid` flag via D-18 reason=`other` or `manual`).

**Missing:**
- **No integrity-check wired to `MediaFileVersion.invalid` flag** — grep `checkIntegrity` inside `pictureorganizer.**` returns only `JPGHash.java` self-calls. No caller in `MediaFileInstanceService.readMediaFileInstance` gates the `invalid` flag on `checkIntegrity` return. Closure = Phase 2 Strategy (hook into the import pipeline or into a verify pass).
- **No `invalid_reason` auto-population** — even where detection sources exist (stripped metadata = EXIF parse empty; damaged = integrity-check false; truncated = reader hits EOF early), no code sets `invalid_reason` because the column doesn't exist (see AUD-03 Missing).
- **No equivalent integrity check for TIFF/RAW/MP4** — `JPGHash.checkIntegrity` is JPEG-specific; no `TIFFHash.checkIntegrity` / `MP4Hash.checkIntegrity` exists (grep confirmed). Closure = Phase 2 Strategy.

**Broken (CONCERNS.md-sourced — DO NOT invent new defects):**
- **CONCERNS.md Fragile Areas → "`TIFFHash` with 'kills it' TODO on MakerNote"** — `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:224-226`:
  ```java
  //TODO kills it
  if (ifdTag.tagId == 37500 ) recognizedSubDirs.add(ifdTag); //MakerNote
  ```
  When MakerNote is added to `recognizedSubDirs`, the recursion at `readSubDirectories(recognizedSubDirs, …)` dispatches into the MakerNote structure, which has non-standard offset semantics and blows up — producing false-Invalid classification on legitimate camera output. This is the primary AUD-08 finding per CONTEXT.md Per-Pitfall table ("MakerNote crash (`TIFFHash.java:224-237`) stays as AUD-08 code defect").
- **CONCERNS.md Fragile Areas → `TIFFHash` continued** — debug `System.out.println("!!!!!!!!!!" + ifdTag.count + " " + ifdTag.offset);` left on line 236 (`TIFFHash.java:236`) for tag 50972 (RawImageDigest). Log noise, not a correctness bug.
- CONCERNS.md Test Coverage Gaps → "Hash tests do not cover the TIFF MakerNote edge case" — `HashTest.java` / `JPGHashTest.java`. Justifies why the MakerNote crash has survived — no regression coverage.

**Gates:** D-17, D-18, D-21 (integrity detection feeds Invalid flag, never a taxonomy split).

**PITFALLS.md citation policy for AUD-08:**
- Pitfall 6 (Broken conflates three failure modes): **REJECTED as taxonomy** (D-17). The MakerNote false-Invalid crash is **RETAINED as an AUD-08 code defect** (per CONTEXT.md Per-Pitfall Verdict table). Cite the MakerNote TODO directly at `TIFFHash.java:224-237`, surface the three-failure-mode detection sources under D-18's `invalid_reason` enum, **not** under Pitfall 6 as a taxonomy.
- Pitfall 14 (trust-the-substrate): **Pending Owner Review, advisory-only** (D-11). Do NOT cite as a locked guard.

---

## Wording-Edit Targets

For the "Pending upstream wording amendments" plan (may fold into scaffold plan or be separate per CONTEXT.md Pending upstream wording amendments section). **Every target below is a one-line-or-less wording change; zero code changes.** All verbatim current text was read from the files this session — planners MUST re-read the file and `Read` before editing to catch any drift, but the anchors below are correct as of this research date.

### PROJECT.md targets

**Target 1: PROJECT.md Key Decisions row 4 (Classification set row)**
- **Current** (`.planning/PROJECT.md:79`, the "Outcome" column — but the phrasing-of-concern sits in the "Rationale" column):
  > `"Invalid-or-ignore" is richer than "broken" — acts as a version-tree dead-end, populated both automatically and manually`
- **Target:**
  > `"Invalid-or-ignore" is richer than "broken" — persisted fault finding with lineage propagation (per D-17), populated both automatically and manually`
- **Grep-verifiable acceptance:** (a) file contains `persisted fault finding`; (b) file does NOT contain the phrase `acts as a version-tree dead-end` anywhere; (c) `D-17` is referenced.

**Target 2: PROJECT.md Active requirement #6**
- **Current** (`.planning/PROJECT.md:38`):
  > `- [ ] "Invalid-or-ignore" role captured: version-tree dead-end (auto from unparseable/stripped metadata; manual from failed edits)`
- **Target:**
  > `- [ ] "Invalid-or-ignore" role captured: fault finding (auto from unparseable/stripped metadata; manual from failed edits)`
- **Grep-verifiable acceptance:** substring `version-tree dead-end` does NOT appear in line 38 after edit; the word `fault finding` appears.

### REQUIREMENTS.md targets

**Target 3: REQUIREMENTS.md CLS-02**
- **Current** (`.planning/REQUIREMENTS.md:28`):
  > `- [ ] **CLS-02**: The report captures the Original definition ("byte-identical to camera") together with documented device-class exceptions surfaced by research (in-camera HDR, iPhone Live Photos, iCloud "Optimize Storage", messenger re-encode) so that the gap report calls for a per-source-device trust tier`
- **Target:**
  > `- [ ] **CLS-02**: The report captures the Original definition ("byte-identical to camera (device includes scanners, per D-06)") together with documented device-class exceptions surfaced by research (in-camera HDR, iPhone Live Photos, iCloud "Optimize Storage", messenger re-encode) so that the gap report calls for a per-source-device trust tier`
- **Grep-verifiable acceptance:** line contains both `byte-identical to camera` and `device includes scanners` and `D-06`.

**Target 4: REQUIREMENTS.md CLS-03**
- **Current** (`.planning/REQUIREMENTS.md:29`):
  > `- [ ] **CLS-03**: The report captures the Invalid-or-ignore role as a version-tree dead-end with two population sources (auto: unparseable / stripped / truncated; manual: failed-edit quarantine), and splits "broken" into the three distinct failure modes identified in research so detection routes each correctly`
- **Target:**
  > `- [ ] **CLS-03**: The report captures the Invalid-or-ignore role as a persisted fault finding with two population sources (auto: unparseable / stripped / truncated; manual: failed-edit quarantine), and captures the detection-source via the invalid_reason enum (stripped / damaged / truncated / manual / other — per D-17, D-18) rather than as separate classification bins`
- **Grep-verifiable acceptance:** line contains `persisted fault finding`, `invalid_reason enum`, `D-17`, `D-18`; does NOT contain `version-tree dead-end` or `splits "broken" into the three distinct failure modes`.

**Target 5: REQUIREMENTS.md CLS-04**
- **Current** (`.planning/REQUIREMENTS.md:30`):
  > `- [ ] **CLS-04**: The report captures the partial-lineage tolerance: Original required per file, Leaf ideally known, middle ancestry may remain undecided — and explicitly flags that "Unknown" must be a persistent state, not collapsed into Original/Descendent under pressure`
- **Target:**
  > `- [ ] **CLS-04**: The report captures the partial-lineage tolerance: Original required per file, Leaf(s) ideally known, middle ancestry may remain undecided — and explicitly flags that "Unknown" must be a persistent state, not collapsed into Original/Descendent under pressure`
- **Grep-verifiable acceptance:** line contains `Leaf(s) ideally known`; does NOT contain the standalone phrase `Leaf ideally known` (without the `(s)`).

**Target 6: REQUIREMENTS.md AUD-01**
- **Current** (`.planning/REQUIREMENTS.md:35`):
  > `- [ ] **AUD-01**: Audit of the content-hashing pipeline (`Service/Hash/MediaFileHash`, `JPGHash`, `TIFFHash`, `MP4Hash`) — what it currently computes, whether it distinguishes file-level / media-payload / EXIF hashes, and specifically whether `MediaFileVersion.filehash` as a single column is sufficient to carry a three-hash identity`
- **Target:**
  > `- [ ] **AUD-01**: Audit of the content-hashing pipeline (`Service/Hash/MediaFileHash`, `JPGHash`, `TIFFHash`, `MP4Hash`) — what it currently computes, whether it distinguishes file-level / media-payload / EXIF hashes, and specifically whether the distributed three-hash identity is correctly wired across `MediaFileVersion.filehash` (fullHash), `Image.odid` (mediaHash), and a currently-missing column for exifHash (per D-12)`
- **Grep-verifiable acceptance:** line contains `distributed three-hash identity`, `MediaFileVersion.filehash (fullHash)`, `Image.odid (mediaHash)`, `currently-missing column for exifHash`, `D-12`; does NOT contain `single column is sufficient`.

**Target 7: REQUIREMENTS.md AUD-03**
- **Current** (`.planning/REQUIREMENTS.md:37`):
  > `- [ ] **AUD-03**: Audit of the version-tree schema and services (`MediaFile` / `MediaFileVersion` / `MediaFileInstance`, associated DAOs and services) — whether it can carry the 4-bin classification, a per-decision audit trail, a three-hash identity, and a trust-tier field without structural rework; what SQL/schema changes would be required`
- **Target:**
  > `- [ ] **AUD-03**: Audit of the version-tree schema and services (`MediaFile` / `MediaFileVersion` / `MediaFileInstance`, associated DAOs and services) — whether it can carry the 4-bin classification, a per-decision audit trail (TrackingEntity per D-19), a three-hash identity, and a trust-tier field without structural rework; what SQL/schema changes would be required (minimum: the missing `invalid_reason` enum column and `invalid_note` TEXT column per D-18)`
- **Grep-verifiable acceptance:** line contains `invalid_reason enum column`, `invalid_note TEXT column`, `D-18`, `TrackingEntity per D-19`.

**Optional Target 8: REQUIREMENTS.md — NEW CLS requirement for D-20**
- CONTEXT.md says "consider a new CLS requirement for the D-20 baseline-inclusion rule (Invalid excluded unless no healthy alternative), or fold it into STR-* for Phase 2."
- **Research recommendation:** **Fold into STR-* (Phase 2)**, not a new CLS-05. Reason: (1) it is a strategy/execution rule, not a classification definition; (2) it depends on cross-drive verification (`EXEC-05`) which is v2; (3) it would violate the Phase 1 milestone scope. Mark as Claude's Discretion in PLAN.md; owner may override.

**Grep-verifiable whole-file-scope acceptance:**
- After all wording amendments, the following strings must NOT appear in PROJECT.md or REQUIREMENTS.md: `version-tree dead-end`, `Leaf ideally known` (without `(s)`), `single column is sufficient`, `splits "broken" into the three distinct failure modes`.

---

## Landmines for Executors

Specific traps that have already bitten — or are easy to step on — in this codebase.

### Landmine 1: `UI.Contoller` typo is preserved (not a typo-to-fix)

CONVENTIONS.md line 152: "Preserve the `Contoller` typo in `UI.Contoller` — it is spelled that way everywhere including inside `main.fxml`." PROJECT.md Out of Scope row 6: "Renaming packages / removing the `UI.Contoller` typo / restructuring the singleton pattern — preserved to keep diffs focused on the baseline-backup work."

**Rule for AUD executors:**
- **Cite paths using `UI/Contoller/` (without the `r`) verbatim.** Example: `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:226-233`. Never silently "correct" to `Controller/`.
- The grep-verifiable acceptance for REPORT.md can include: each AUD-07 citation of `SummaryController` uses the path segment `UI/Contoller/` (typo preserved).

### Landmine 2: `path:line` anchors drift on heavily-edited files

`SummaryController.java`, `MediaGeneralDAOImplHib.java`, and `JPGHash.java` are under active development. Line numbers in this research are accurate as of 2026-04-24 but will drift.

**Mitigation recommendations (D-27 + D-28 permit flexibility):**
- **Always `Read` the file before writing a finding.** The Read tool returns cat-n line-numbered output.
- **Prefer `path:method_name` over `path:line` when the method is near a hot area likely to shift.** Example: cite `JPGHash.java#writeImageHash` instead of `JPGHash.java:586-600` when the region is actively evolving. Combine both when the specific anchor matters: `JPGHash.java:586-600 (writeImageHash)`.
- **Stable-pair citations:** when citing a range across more than one method, cite both ends — e.g., `MediaGeneralDAOImplHib.java:119-232 (loadDirectoryVersions, root-building → parent-reconciliation)`.

### Landmine 3: `createDB.sql` at repo root is the OLD schema; `EmplyTables20231217.sql` is canonical

The repo root has `createDB.sql` dated 2020-01-26 with a flat `media_file` table carrying `filehash` directly — this is the **pre-refactor** schema before `media_file_version` / `media_file_instance` / `media_image` / `image` were split out. Do NOT cite `createDB.sql` as the current schema in AUD-03.

**The canonical current schema** is `src/main/resources/SQL/EmplyTables20231217.sql` (MySQL 8.0.19 dump dated 2023-12-17). It contains the current `media_file_version` DDL (lines 188-214) with `invalid` as `tinyint unsigned`, `filehash` as `varchar(32)`, etc.

### Landmine 4: Image unique-constraint drift — entity vs DB

The entity says `@UniqueConstraint(columnNames = {"odid", "type"})` (`Image.java:14-17`), but the DB dump says `UNIQUE KEY ODID_UNIQUE (odid, type, valid)` (`EmplyTables20231217.sql:86`). `hbm2ddl.auto=validate` does not catch this drift in Hibernate 6 (it validates column presence and types only, not unique-key column composition).

**Consequence:** AUD-03 and CONTEXT.md D-01 both describe the mediaHash identity as `(odid, type)`. The DB has made it `(odid, type, valid)`. This is a **real open question** about which is authoritative. AUD-03 executor MUST flag this.

### Landmine 5: `MediaFileVersion.equals` is semi-broken by design admission

`MediaFileVersion.java:102-106` contains `//TODO for broken files this might be not ok` — the implementer flagged the equals-returns-true-for-distinct-empty-hashes case. Cite this TODO; do not invent the defect as a new finding.

### Landmine 6: Byte-identity is the classification test per D-10 — do NOT cite Pitfall 1 as a guard

PITFALLS.md Pitfall 1 (MD5-as-"the"-identity) is **REJECTED framing** (D-02). Under STR-04 (Phase 2), REPORT.md must NOT cite Pitfall 1 as a guard for byte-identity. Phase 2 Strategy cites the **persist-exifHash gap** via D-01/D-12. **This is Phase 2's concern**, but surface it to the AUD executors so they don't seed Phase 2 with a Pitfall-1 framing.

### Landmine 7: Advisory-only pitfalls 8–14 must not become locked guards

Per CONTEXT.md "Advisory-Only Pitfalls" section and D-11, Pitfalls 8, 9, 10, 11, 12, 13, 14 are advisory heuristics only. **Do NOT cite them by number in REPORT.md as guards under STR-04.** The PITFALLS.md Adoption Map below lists the safe routing for each.

### Landmine 8: Sibling package `org.nyusziful.Main.*` is OUT of scope but contains active writers

Discovered during research: `src/main/java/org/nyusziful/Main/ImportService.java` (note: `org.nyusziful.Main`, NOT `org.nyusziful.pictureorganizer.Main`) wires `JPGHash.addBackupExif` + `JPGHash.writeImageHash` + `JPGHash.writeXmpIntegrity` at `ImportService.java:127-130`, and `FolderWatchService.java:145` calls `JPGHash.hasImageHash`.

**Implication:**
- CONTEXT.md D-25 says "no caller reaches them" — that statement is correct **if and only if** scope is strictly `org.nyusziful.pictureorganizer.**`. `org.nyusziful.Main.*` sits alongside but outside that subtree.
- **Research recommendation:** Phase Boundary (CONTEXT.md line 9) scopes AUD to `pictureorganizer.**`, so `org.nyusziful.Main.*` is out of scope for REPORT.md findings. But an **Open Question** is warranted: is `org.nyusziful.Main.ImportService` intentionally outside the baseline-backup milestone (perhaps as a `GOV-*` prototype), or is it accidentally outside? If accidental, AUD-05's writer-freeze set is currently incomplete. The Open-Questions plan should list this with action "ask owner whether `org.nyusziful.Main.*` is a sibling `GOV-*` prototype or an accidental scope escape".

### Landmine 9: "Commit messages understate code quality" — context for CONCERNS.md citations

From the project skill memory (`MEMORY.md`): commit messages like `b6bc686 "no clue"` / `93caa14 "... setting parent for Versions is missing"` reflect the author's memory gap, not a quality judgment on the diffs. CONCERNS.md Tech Debt notes `b6bc686` is the commit that took the version tree from roots-only to end-to-end navigable and fixed a real `getOrDefault` bug. **AUD-07 / AUD-03 executors must not treat these commits as "effectively unreviewed" in REPORT.md prose.** Cite CONCERNS.md "Version tree" block directly.

---

## PITFALLS.md Adoption Map

Comprehensive per-pitfall verdict → per-AUD citation policy, so executors can mechanically check whether a pitfall is citeable in their subsection and in what form.

### Current Project Rules section (PITFALLS.md lines 9–110)

Adjudicated pitfalls 1–7 + 5 (accepted). Citeable in REPORT.md **as Current Project Rules** with `D-NN` back-reference. NEVER cite by pitfall number in Phase 1 REPORT.md — the D-NN reference is the authoritative handle.

| Pitfall | Title | Verdict | D-NN | Cite as | Citeable in AUD |
|---------|-------|---------|------|---------|-----------------|
| 1 | MD5-as-"the"-identity | **Rejected framing** | D-01, D-02 | "distributed three-hash identity per D-01" | AUD-01, AUD-03 (schema side) |
| 2 | Non-deterministic encoder as corruption | **Reframed** | D-04, D-05 | "multi-media-in-one-file = one Original per D-04; derived/compatibility = Descendent per D-05" | Classification Scheme section (scaffold plan) |
| 3 | Merge from two forks | **Rejected** | D-07, D-08, D-09 | "multi-leaf allowed per D-07; no DAG, no merge per D-08" | Classification Scheme section; AUD-04 (no merge-metadata capability is correct, not a gap) |
| 4 | Trusting `DateTimeOriginal` | **Partially accepted, reframed** | D-10, D-13 | "byte-identity is the test per D-10; enumerate writeback fields per D-13" | AUD-02 read/write enumeration; AUD-05 freeze set |
| 5 | DB-only hash storage SPOF | **Accepted, scope-bounded** | D-24, D-25 | "DB-only provenance is a baseline-durability risk per D-24; closure `GOV-*`, deferred per STR-05" | AUD-06 (scale/durability); AUD-03 (Missing-in-code affordance) |
| 6 | "Broken" conflates three failure modes | **Rejected as taxonomy** | D-17, D-18 | "three failure modes are detection sources for one flag per D-17; `invalid_reason` enum captures source per D-18" | AUD-03 (schema); AUD-08 (detection paths) |
| 7 | Invalid-as-silent-leak | **Rejected** | D-17, D-18, D-19, D-20 | "Invalid is persisted fault finding per D-17; Descendents of Invalid expected; setParent does NOT refuse Invalid" | AUD-03, AUD-07 |

### Pending Owner Review section (PITFALLS.md lines 113–298)

Advisory-only per D-11. **NEVER cite by pitfall number as a locked guard in REPORT.md under STR-04.** Surface concrete concerns via CONCERNS.md citation OR flag as Open Question. No `D-NN` back-reference available (these are unwalked).

| Pitfall | Title | Citation policy in REPORT.md |
|---------|-------|------------------------------|
| 8 | In-place rewriting | **Advisory-only.** Surface in-code concerns (e.g., `JPGHash.addBackupExif` two-step `Files.move` non-atomicity at `:150-152`; `ExifReadWriteET.updateExif` `-overwrite_original`) via CONCERNS.md Fragile Areas → "Exif write path" or AUD-05 Missing prose. **NEVER write "per Pitfall 8" in REPORT.md.** |
| 9 | Perceptual hashing as lineage | **Advisory-only.** Moot — no pHash / dHash / aHash in current codebase (grep confirmed). Do NOT introduce pHash in AUD-04 findings unless evidence surfaces. |
| 10 | Scale failures at 100k | **Advisory-only.** The concrete code concerns ARE in CONCERNS.md Performance Bottlenecks + Scaling Limits — route AUD-06 citations via **CONCERNS.md names** per ROADMAP.md Success Criterion 5. No `D-NN` available; no "per Pitfall 10" phrasing. |
| 11 | "Verified backup" without re-hashing | **Advisory-only.** No M1 action; relevant to `EXEC-05` (v2). Flag as Open Question for cross-drive verification UI (ties into AUD-04 Missing per D-22). |
| 12 | "Unknown" as permanent | **Advisory-only.** Explicitly acceptable per D-07 (Unknown persistent). Decision-fatigue concerns relevant to AUD-07; surface via CONCERNS.md or Open Question. |
| 13 | No audit of human decisions | **Advisory-only, partially countered.** D-19 explicitly states `TrackingEntity.upddate`/`updater` is sufficient — do NOT write "per Pitfall 13" in REPORT.md. |
| 14 | Trust-the-substrate | **Advisory-only.** Relevant to Open Questions (`EXEC-05` two-phase independent-drive verification). No Phase 1 citation. |

**Rule for AUD-XX plan authors:** if you think you need to cite a pending pitfall number, re-read the concern — is it already in CONCERNS.md? If yes, cite CONCERNS.md by entry name. If no, flag as Open Question under the Open-Questions plan. Never write "per Pitfall 8" / "per Pitfall 10" / etc. in Phase 1 REPORT.md.

### Cross-cutting sections (removed per D-11)

PITFALLS.md 2026-04-24 rewrite removed Technical Debt Patterns, Integration Gotchas, Performance Traps, Security Mistakes, UX Pitfalls, "Looks Done But Isn't" Checklist, Recovery Strategies, Pitfall-to-Phase Mapping, and Pointers from CONCERNS.md. **Do NOT cite any of these sections** — they are gone from the file, and any historical reference in existing research docs is stale. Route via current PITFALLS.md *Current Project Rules* or CONCERNS.md.

---

## Validation Architecture

`workflow.nyquist_validation = false` in `.planning/config.json` — this section is OPTIONAL per agent rules, but the output spec lists it as mandatory, so it is included scoped to **grep-verifiable acceptance criteria against the REPORT.md markdown artifact**. This is not test-framework validation; it is structural validation of the markdown output itself.

### Plan 1 (Wave 1): Scaffold REPORT.md + Scope + Classification-scheme + wording amendments

**Acceptance** — all grep-verifiable against the written files post-plan:
- Directory `.planning/M1-gap-report/` exists.
- File `.planning/M1-gap-report/REPORT.md` exists and is non-empty.
- REPORT.md contains H1 `# Milestone 1 — Baseline-Backup Gap Report` (or equivalent; the exact title is planner's discretion under D-26 owner review cue).
- REPORT.md contains the exact strings: `<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->` and `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->` (exactly once each).
- REPORT.md contains H2 `## Scope` with grep-verifiable tokens listed above (Scaffolding Anchors § Scope-section mandatory content).
- REPORT.md contains H2 `## Classification Scheme` with all 4 bin names verbatim (`Original`, `Descendent`, `Invalid-or-ignore`, `Unknown`) and tokens listed above (Scaffolding Anchors § Classification-scheme mandatory content).
- REPORT.md contains H2 `## Code Capability Audit` and H3 headers for AUD-01..AUD-08 as stubs with the per-subsection template.
- REPORT.md contains H2 `## Open Questions` as an empty section (to be populated by the Open-Questions plan).
- PROJECT.md has targets 1 and 2 applied (see Wording-Edit Targets); grep-verifiable acceptance strings hold.
- REQUIREMENTS.md has targets 3–7 applied; grep-verifiable acceptance strings hold.
- No content appears above `<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->` except the H1 title and at most one empty line.
- No content appears below `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->`.

**Single-writer guarantee:** Wave 1 is exactly one plan. No merge-conflict risk.

### Plans 2–9 (Wave 2): AUD-01..AUD-08 subsection writers (one plan per AUD)

**Protocol invariant (D-29):** each plan writes ONLY its own AUD-XX subsection. Append-only inside a pre-stubbed H3. No plan modifies another plan's subsection or the scaffold headers.

**Per-AUD acceptance — grep-verifiable against REPORT.md:**

- **AUD-01:** H3 `### AUD-01 — Content-hashing pipeline` exists. Subsection contains the strings: `MediaFileVersion.filehash`, `Image.odid`, `odid`, `exifHash`, `orig_exif`, `(odid, type)`, `D-01`, `D-02`, `D-12`, `EMPTYHASH`. Cites `Service/Hash/MediaFileHash.java`, `Service/Hash/JPGHash.java`, `Service/Hash/TIFFHash.java`, `Service/Hash/MP4Hash.java`, `DAL/Entity/MediaFileVersion.java`, `DAL/Entity/Image.java` with `path:line` or `path#method` anchors. Missing finding for exifHash persistence is present with D-12 reference. Pitfall 1 is NOT cited.
- **AUD-02:** H3 `### AUD-02 — EXIF read/write` exists. Subsection contains: `ExifReadWriteIMR`, `ExifReadWriteET`, `metadata-extractor`, `ExifTool`, `DateTimeOriginal`, `Make`, `Model`, `trusted`, `likely-rewritten`, `D-10`, `D-13`, `writeImageHash`, `writeXmpIntegrity`, `addBackupExif`, `D-25`. Lists the write-paths enumerated in research. Pitfall 4 is not cited as a guard (D-10 is). Pitfall 8 is not cited by number.
- **AUD-03:** H3 `### AUD-03 — Version-tree schema` exists. Subsection contains: `TrackingEntity`, `MediaFile`, `MediaFileVersion`, `MediaFileInstance`, `Image`, `odid`, `filehash`, `invalid`, `invalid_reason`, `invalid_note`, `stripped`, `damaged`, `truncated`, `manual`, `other`, `D-17`, `D-18`, `D-19`, `D-21`, `D-25`, `EmplyTables20231217.sql`, `hbm2ddl.auto=validate`. Mentions MakerNote cross-ref to AUD-08. Flags the Image unique-constraint drift (landmine 4) either as Missing, Broken, or Open Question. Pitfalls 6 and 7 are not cited as taxonomies.
- **AUD-04:** H3 `### AUD-04 — Comparison / duplicate views` exists. Subsection contains: `comparePanel.fxml`, `compareTableView.fxml`, `ComparePanelController`, `Duplicate.java`, `MATCH`, `DISTINCT`, `MIX`, `FolderSummaryDTO.compareWith`, `D-08`, `D-14`, `D-22`. States the absence of merge-metadata is by decision (D-08), not a gap. Pitfall 3 is not cited.
- **AUD-05:** H3 `### AUD-05 — Rename / file-writing pipeline` exists. Subsection contains: `RenameService.write`, `ExifReadWriteET.updateExif`, `JPGHash.addBackupExif`, `JPGHash.writeImageHash`, `JPGHash.writeXmpIntegrity`, `ExifService.addXmpHistoryEvent`, `exiftool`, `DateTimeOriginal`, `SubSecTimeOriginal`, `CreateDate`, `freeze`, `D-09`, `D-15`, `D-25`. Enumerates the freeze-set as a table. Pitfall 8 is not cited by number.
- **AUD-06:** H3 `### AUD-06 — Scale blockers` exists. Subsection contains ALL of the following CONCERNS.md-named items (ROADMAP.md Success Criterion 5): `EAGER fetch`, `CRUDDAOImpHib`, `c3p0.unreturnedConnectionTimeout`, `Hibernate DEBUG`, `loadDirectoryVersions`. Plus: `MediaFileVersion`, `commit-per-call`, `O(n²)`, `TIFFHash`, `Integer.MAX_VALUE`. Cross-references to CONCERNS.md by entry name. Names the must-land-before-library-scan subset. DB durability per D-24/D-25 mentioned. Pitfall 10 is not cited by number.
- **AUD-07:** H3 `### AUD-07 — UI / workflow for human-in-the-loop` exists. Subsection contains: `SummaryController`, `FileSummaryDTO`, `Set as original`, `Set as invalid`, `Set parent`, `setOnAction`, `TrackingEntity`, `D-16`, `D-19`, `D-22`, `D-23`. Cites `SummaryController.java:226-233` (or current line-range for the `FileSummaryDTO` stub). Pitfall 12 and Pitfall 13 are not cited by number.
- **AUD-08:** H3 `### AUD-08 — Integrity-check / file-parsing` exists. Subsection contains: `JPGHash.checkIntegrity`, `TIFFHash`, `MakerNote`, `37500`, `TODO kills it`, `D-17`, `D-18`. Cites `TIFFHash.java:224-237` (or current line-range for the TODO). Pitfall 6 is not cited as a taxonomy.

### Plan 10 (Wave 2): Open-Questions placeholder

**Acceptance:**
- H2 `## Open Questions` has at minimum the following items with a one-sentence description each (anchors below are candidate issues surfaced by research; owner may add / remove):
  1. **Authoritative mediaHash identity key:** entity annotation says `(odid, type)`; DB says `(odid, type, valid)` — which is the D-01 target? (Landmine 4.)
  2. **`org.nyusziful.Main.*` sibling package:** is `ImportService` / `FolderWatchService` / `HashChecker` an intentional `GOV-*` prototype outside the baseline-backup scope, or an accidental scope escape? (Landmine 8.)
  3. **Pre-M1 backup exists?** Per D-25 and CONTEXT.md STR-05 open question: does any pre-M1 backup exist that could serve as an independent provenance reference in the event of DB loss?
  4. **Which hash currently populates `MediaFileVersion.filehash`?** Per REQUIREMENTS.md STR-05 wording: verify from import code — this research confirms `fullHash` (per `MediaFileInstanceService.readMediaFileInstance:428` passing `imageDTO.fullHash`). **Status: resolved** by this research; Phase 2 may close this open question upfront.
  5. **Garmin FIT usage in the library** — per STR-05; `fit.jar` is bundled (system-scope) but no `import com.garmin` in `src/main/java` (STACK.md). Future data-state audit.
  6. **Source-camera / phone inventory** — v2 `DATA-02`.
  7. Additional items surfaced by AUD plans.

### Plan Check verifier

Per `.planning/config.json` `plan_check: true, verifier: true`: the planner's plan-check and verify steps should run the grep-verifiable criteria above. Recommended verifier command pattern (Bash, one per acceptance check):

```bash
grep -F 'path:line' '.planning/M1-gap-report/REPORT.md'
grep -F '<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->' '.planning/M1-gap-report/REPORT.md'
# ... per token per subsection.
```

---

## Environment Availability

Phase 1 is a documentation phase — the only "runtime" dependency is the ability to `Read` source files and `Write` the markdown artifact.

| Dependency | Required By | Available | Version | Fallback |
|------------|------------|-----------|---------|----------|
| Read access to `src/main/java/org/nyusziful/pictureorganizer/**` | All AUD plans | ✓ | n/a | — |
| Write access to `.planning/M1-gap-point/` | Scaffold plan | ✓ | n/a | — (plan creates directory) |
| Git commit privileges | All plans | ✓ | n/a | `config.commit_docs = true` |
| `grep` (ripgrep) | Verifier | ✓ | via Grep tool | — |
| No Java compiler needed | — | — | — | Phase 1 is markdown-only |
| No MySQL / ExifTool / JavaFX runtime needed | — | — | — | Phase 1 is markdown-only |

**No blocking dependencies. No fallbacks required.**

---

## Sources

### Primary (HIGH confidence — read directly this session)

Every `path:line` anchor in this file was verified by reading the target file during this research session (2026-04-24). Files read:

- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFile.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileInstance.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/JPGMediaFileInstance.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Media.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MetaData.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/CRUDDAOImpHib.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaFileVersionDAOImplHib.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java`
- `src/main/java/org/nyusziful/pictureorganizer/DAL/JPAConnection.java`
- `src/main/java/org/nyusziful/pictureorganizer/DTO/ImageDTO.java`
- `src/main/java/org/nyusziful/pictureorganizer/DTO/FolderSummaryDTO.java`
- `src/main/java/org/nyusziful/pictureorganizer/DTO/FileSummaryDTO.java`
- `src/main/java/org/nyusziful/pictureorganizer/DTO/VersionDTO.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/RenameService.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Rename/FileNameFactory.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/ComparePanelController.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/CompareTableViewController.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/Duplicate.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileVersionService.java`
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java`
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java`
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java`
- `src/main/java/org/nyusziful/Main/ImportService.java` (sibling package, used for landmine 8)
- `src/main/resources/META-INF/persistence.xml`
- `src/main/resources/c3p0.properties`
- `src/main/resources/log4j2.xml`
- `src/main/resources/SQL/EmplyTables20231217.sql` (canonical current schema)
- `src/main/resources/SQL/schema.sql`
- `src/main/resources/SQL/duplicateSchema.sql`
- `src/main/resources/fxml/comparePanel.fxml`
- `src/main/resources/fxml/compareTableView.fxml`
- `src/main/resources/fxml/summary.fxml`
- `createDB.sql` (pre-refactor snapshot — referenced only to confirm Landmine 3)

Planning docs consumed:
- `.planning/PROJECT.md`
- `.planning/REQUIREMENTS.md`
- `.planning/ROADMAP.md`
- `.planning/STATE.md`
- `.planning/config.json`
- `.planning/codebase/STRUCTURE.md`
- `.planning/codebase/ARCHITECTURE.md`
- `.planning/codebase/CONVENTIONS.md`
- `.planning/codebase/STACK.md`
- `.planning/codebase/INTEGRATIONS.md`
- `.planning/codebase/TESTING.md`
- `.planning/codebase/CONCERNS.md`
- `.planning/research/PITFALLS.md`
- `.planning/phases/01-scaffold-audit/01-CONTEXT.md`
- `.planning/phases/01-scaffold-audit/01-DISCUSSION-LOG.md` (spot-read for Pitfall verdicts)
- `.claude/CLAUDE.md`
- `MEMORY.md` (project skill memory, auto-context)

### Secondary (MEDIUM confidence)

- CONCERNS.md entry names and semantics (CONCERNS.md analysis date 2026-04-19; version-tree block updated 2026-04-20 after commit `5c29453`). Confidence MEDIUM because: entries were verified against source reads this session, but a file may have drifted between CONCERNS.md's date and today.

### Tertiary (LOW confidence) — none

All claims are either tool-verified or directly read from source this session.

---

## Assumptions Log

| # | Claim | Section | Risk if Wrong |
|---|-------|---------|---------------|
| A1 | `org.nyusziful.Main.*` is outside Phase 1's audit scope — surface only as Open Question | Landmine 8 | If owner intended sibling package in scope, AUD-05 writer-freeze set is under-documented. Downgrade via Open-Questions plan. |
| A2 | `.planning/M1-gap-report/` must be created by the scaffold plan (directory does not exist) | Scaffolding Anchors | If directory is created out-of-band, the `mkdir` step is redundant but harmless. |
| A3 | Phase-2 insertion-point marker strings (`<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->` etc.) are not yet conventional in this repo — proposed form is new | Scaffolding Anchors → Placeholder markers | If owner prefers a different marker scheme (e.g., nothing at all; append-only by section title grep), the Wave-1 plan can substitute. Owner-review cue already captured per D-26. |
| A4 | "Fold D-20 into STR-* rather than new CLS-05" — research recommends based on scope reading | Wording-Edit Targets → Optional Target 8 | If owner prefers a new CLS-05, the scaffold plan adds one line; no blocker. |
| A5 | Line numbers in this file were accurate as of 2026-04-24; executors MUST `Read` before citing | Landmine 2 | If an executor cites a stale line, reviewer catches it. Low risk per D-28 flexibility. |
| A6 | Image unique-constraint `(odid, type, valid)` vs `(odid, type)` drift is a real JPA/DB divergence | Landmine 4 | If Hibernate 6 DOES validate unique-key composition (contrary to my assertion), then the app would fail to start in the current DB state — which it demonstrably does not, per STATE.md "status: planning". Risk very low; drift is real. |
| A7 | `MetaData.java` is commented-out dead code, not an active entity | AUD-01 Missing | Read verified lines 6-9 are `/* @Entity @Table ... */`; class is not registered in `persistence.xml`. Low risk. |

**Action for the discuss-phase (if re-opened) / planner:** items A1, A3, A4 warrant owner confirmation. Item A6 warrants an AUD-03 explicit flag (already covered as Landmine 4 / AUD-03 Missing).

---

## Open Questions

Items this research could not resolve from sources alone — feed directly into the Open-Questions Wave-2 plan.

1. **Landmine 4 — Image unique-constraint drift.** Entity `@UniqueConstraint(columnNames = {"odid", "type"})` vs DB `UNIQUE KEY (odid, type, valid)`. Which is authoritative? (Confidence of the drift itself: HIGH; the direction of the fix is the open question.)
2. **Landmine 8 — `org.nyusziful.Main.*` sibling package in-scope or out?** `ImportService` / `FolderWatchService` / `HashChecker` carry the only live callers of `JPGHash.writeImageHash` / `writeXmpIntegrity` / `addBackupExif`. Scope as declared (CONTEXT.md Phase Boundary) says out. Owner's intent?
3. **Marker-string form** (scaffold plan — owner-review cue per D-26). Research proposed `<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->` / `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->`. Owner may prefer minimalist / no markers / title-grep.
4. **STR-05 pre-M1 backup** — does one exist? (Already a locked Open Question per CONTEXT.md Baseline Durability block; flagged here for inclusion in Open-Questions plan verbatim.)
5. **`hasValue` vs null-check discipline in `RenameService.getName`.** `mediaFileVersion.getMedia().stream().findFirst().get()` at `RenameService.java:149` will NPE if the version has no `Media`. Minor in-code concern; may surface in AUD-03 or AUD-05. Flag as Open Question if AUD-05 executor decides the rename pipeline is in scope for rob-ustness findings.
6. **Pitfall walkthrough resumption** — Pitfalls 8–14 are advisory-only per D-11. When should the owner resume the walkthrough to convert them into rules? Not an M1 blocker; Phase 2 can proceed with advisory-only routing.

---

## Metadata

**Confidence breakdown:**
- Per-AUD evidence index: **HIGH** — every anchor was read from source this session.
- Wording-edit targets: **HIGH** — verbatim current strings read from PROJECT.md / REQUIREMENTS.md this session.
- PITFALLS.md adoption map: **HIGH** — verdict table copied from CONTEXT.md and cross-checked against PITFALLS.md Current Project Rules section.
- Scaffolding anchors: **MEDIUM** — based on D-26 owner-review cue; marker-string form is a Claude's-Discretion proposal (A3).
- Landmines: **HIGH** — all landmines verified via tool (grep, Read).
- Validation architecture: **HIGH** — acceptance criteria are grep-strings against the markdown artifact, not test code.

**Research date:** 2026-04-24
**Valid until:** ~2026-05-24 (30 days, given stable codebase under low-frequency edits; expect line-number drift on `SummaryController.java`, `MediaGeneralDAOImplHib.java`, `JPGHash.java` faster — re-verify anchors before each Wave-2 plan executes, per Landmine 2 / D-28).

## RESEARCH COMPLETE
