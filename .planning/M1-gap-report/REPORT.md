# Milestone 1 — Baseline-Backup Gap Report

<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->
<!-- Phase 2 writes the Executive Summary section here.            -->
<!-- Phase 1 MUST NOT write above this marker.                     -->

## Scope

Milestone 1 covers **baseline-backup only**. The deliverable is this written gap analysis; no data was scanned to produce it. Two capability families are explicitly **deferred** and called out only as "future, out of scope for this milestone":

- the **folder-watcher** service that would capture filesystem changes after the baseline is taken (`GOV-01`, partial code exists in a sibling package);
- **file-level self-governance** — writing `porg:ImageHash` back into the JPEG XMP segment and appending a full-content MD5 after the JPEG EOI marker (`GOV-02`, `GOV-03`).

Because **no data was scanned**, the findings below are anchored entirely to source code under `src/main/java/org/nyusziful/pictureorganizer/**` and to the canonical current schema `src/main/resources/SQL/EmplyTables20231217.sql`. A future **data-state audit** on the real ~100k-file / few-TB library would additionally measure:

- `DATA-01` — how many files already have a hash recorded, how many have parseable EXIF, how many fall into each candidate classification bin;
- `DATA-02` — the source-camera / source-device inventory (from EXIF across the library) that grounds the per-device trust-tier work;
- `DATA-03` — the drive / backup-location inventory with per-drive counts and overlap estimates.

Those `DATA-*` items are explicitly out of M1 scope; they appear here only so a reader of this audit understands what this code-and-strategy review **does not** tell them.

## Classification Scheme

Milestone 1 fixes four classification bins, exactly as named in `PROJECT.md`:

- `Original`
- `Descendent`
- `Invalid-or-ignore`
- `Unknown`

### Original

**`Original` = native device output, byte-identical to what the capturing device wrote.** "Device" includes **scanners**. *(D-03, D-06)*

Device-class exceptions surfaced by research: **in-camera HDR**, **iPhone Live Photos**, **iCloud "Optimize Storage"** downloads, and **messenger re-encodes**. These are listed so the audit calls for a **per-source-device trust tier** when classification is executed — a per-device determination of what "the camera wrote" actually looks like on disk.

- **Multi-media-in-one-file containers** (iPhone Live Photo HEIC+MOV paired container; Lumia / Sony burst sequences where several Media live in one container file): one physical file = one `Original`; every `Media` row inside inherits `Original`. *(D-04)*
- **Independent physical files from one capture event:** both native device output = both `Original` (separate video + photo from a paired capture, both camera-written); HDR stacked from SDR captures = HDR is `Descendent`, the SDR captures are `Original`; sensor-native HDR + compatibility SDR = HDR is `Original`, SDR is `Descendent` (compatibility / downconversion layer). General rule: **derived / compatibility / synthesized layer = `Descendent`**, even when the camera wrote both in the same session. *(D-05)*
- **Scans:** each physical scan is its own `Original` capture event (device = the scanner). Two scans of the same print produce different pixel data (alignment, scanner noise) and are **two separate `Original`s**, not duplicates and not siblings of one `MediaFile`. `DateTimeOriginal` may be blank or manual-entry for scans; `DateTimeDigitized` = the scan instant. *(D-06)*

### Descendent

**`Descendent` = any version produced by transformation of an `Original` or another `Descendent`**, by the strict byte-identity rule. Legitimate post-capture edits (DST correction, multi-camera clock sync, GPS-time calibration, intentional metadata touch-up) still produce `Descendent` versions — the wrong-time `Original` is preserved, the user picks whichever leaf to work from. No special handling in the schema or classification logic. *(D-09)*

### Invalid-or-ignore

**`Invalid-or-ignore` is a persisted fault finding, NOT a lineage-pruning terminator and NOT a taxonomy split.** *(D-17)* The flag lives on `MediaFileVersion.invalid` (existing boolean) and serves three purposes:

1. saves the cost of re-hashing / re-parsing — >90% of the library is intact; narrow the manual-decision queue by keeping findings on the row;
2. makes faults visible so human attention goes where it belongs;
3. **propagates through lineage** so the user can trace corruption through already-built edit chains and find byte-healthy instances on other drives for rehoming.

**Descendents of `Invalid` versions are expected and allowed.** The common scenario is discovering the fault *after* edits were made on the corrupted file (bit-rot or a metadata strip that wasn't visually striking). The flag enables **rehoming**, not tree pruning.

**Persistence shape** *(D-18)*:

- `MediaFileVersion.invalid` — existing boolean, persisted as `tinyint unsigned` in the current schema.
- `invalid_reason` — enum: `stripped / damaged / truncated / manual / other`. Detection source captured, **not** a separate classification bin. **Missing today** — AUD-03 Missing finding; closure = add column + `schema.sql` migration.
- `invalid_note` — TEXT, optional free-text for specifics. **Missing today** — AUD-03 Missing finding.

**Audit trail** *(D-19)*: `TrackingEntity`'s `upddate` / `updater` on the row is sufficient. No append-only `classification_decision` table. A later correction overwrites the prior finding on the row.

**Baseline inclusion** *(D-20)*: if a byte-healthy non-`Invalid` alternative exists anywhere in the `MediaFile` lineage across any drive, the `Invalid` version is **excluded** from the baseline. If no healthy alternative exists, the `Invalid` version **is** in the baseline, flag intact — principle: **avoid data loss ("no deprecation")**. The healthy-alternative search is a baseline precondition.

### Unknown

**`Unknown` is a persistent state**, never auto-collapsed into `Original` / `Descendent` under pressure. *(D-07)* The honest classification "I do not have enough evidence" must remain available at baseline time; the guarantee "no `Original` is ever lost" does not require every file be classified `Original`, it requires that no file with `Unknown` status is ever deleted and no file classified `Descendent-safe-to-dedup` is actually an `Original`.

**Partial lineage is acceptable:** `Original` required per `MediaFile`, **Leaf(s) ideally known** (plural — multiple Leaves per `MediaFile` are allowed and normal per *(D-07)*), middle ancestry may remain undecided. No DAG, no merge-from-both-branches operation — merging two diverged leaves = edit one leaf, produce a new child leaf. Standard strict parent-child. *(D-08)*

## Code Capability Audit

Each AUD-XX subsection uses a consistent template *(D-27)*: short prose "what this capability does in the current codebase, plainly" then `**Present:**` bullets (with `path:line` citations), then `**Missing:**` bullets (with closure hint + `D-NN` or CONCERNS.md entry name), then `**Broken:**` bullets (with `path:line` + failure mode). Evidence is citation-first *(D-28)*: `path:line` + one-line summary by default; 2–5 line code excerpts only where the behaviour cannot be summarised in one line. The `UI/Contoller/` package typo is preserved in every path citation.

### AUD-01: Hashing

<!-- AUD-01-BODY -->

### AUD-02: EXIF

<!-- AUD-02-BODY -->

### AUD-03: Schema

<!-- AUD-03-BODY -->

### AUD-04: Comparison

<!-- AUD-04-BODY -->

### AUD-05: Rename & Writers

<!-- AUD-05-BODY -->

### AUD-06: Scale Blockers

<!-- AUD-06-BODY -->

### AUD-07: UI & Workflow

<!-- AUD-07-BODY -->

### AUD-08: Integrity & Parsing

<!-- AUD-08-BODY -->

## Open Questions

<!-- OPEN-QUESTIONS-BODY -->

<!-- PHASE-2-STRATEGY-INSERTION-POINT -->
<!-- Phase 2 writes the Strategy section here, below Open Questions.    -->
<!-- Phase 1 MUST NOT write below this marker.                          -->
