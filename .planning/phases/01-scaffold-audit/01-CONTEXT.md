# Phase 1: Scaffold & Audit — Context

**Status:** Ready for planning — discussion closed 2026-04-24.
**Discussion scope walked:** 7 of 14 pitfalls (1, 2, 3, 4, 5, 6, 7). 4 structural gray areas locked as Claude's discretion with planner review cues (D-26..D-29). 8 pitfalls (8–14) flagged as advisory-only heuristics, not project rules.

<domain>
## Phase Boundary

Create `.planning/M1-gap-report/REPORT.md`; lock the **Classification scheme** section (4 bins with definitions); produce **8 AUD audit subsections** (AUD-01..AUD-08) with `path:line` evidence from `src/main/java/org/nyusziful/pictureorganizer/**`; state **Scope** (baseline-only, no data scan). Executive Summary and Strategy sections are Phase 2.

Requirements covered: RPT-01, RPT-03, RPT-05, SCOPE-01, SCOPE-02, CLS-01, CLS-02, CLS-03, CLS-04, AUD-01..AUD-08.

Locked upstream (not up for discussion): file path, 4-bin vocabulary, which 8 audits exist, `path:line` evidence requirement.

</domain>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Project state and requirements
- `.planning/PROJECT.md` — Core Value, milestone scope, Out of Scope boundaries, Key Decisions
- `.planning/REQUIREMENTS.md` — v1 falsifiable requirements; RPT-*, SCOPE-*, CLS-*, AUD-* live here
- `.planning/ROADMAP.md` — Phase 1 goal + success criteria (verbatim), Phase 2 dependency

### Codebase map (already produced, 2026-04-19)
- `.planning/codebase/STRUCTURE.md` — directory layout, naming conventions, where to add new code
- `.planning/codebase/ARCHITECTURE.md` — layers, entity hierarchy, service pattern
- `.planning/codebase/CONVENTIONS.md` — singleton pattern, `Contoller` typo (preserve), FXML controller conventions
- `.planning/codebase/STACK.md` — Java 21, JavaFX 23-ea+22, Hibernate 6.4.4, MySQL 8
- `.planning/codebase/INTEGRATIONS.md` — ExifTool shell-out, Garmin FIT SDK, launch4j CLI wrappers
- `.planning/codebase/TESTING.md` — JUnit 4, prototype/ignored tests, absolute-path fixtures
- `.planning/codebase/CONCERNS.md` — **AUD-06 must name items from this file by name**; also feeds AUD-01/03/05/07/08 with bug/fragility citations

### Research (partial adoption — see Per-pitfall verdicts below)
- `.planning/research/PITFALLS.md` — 14 pitfalls + cross-cutting sections. **Phase 1 does not adopt wholesale**; per-pitfall verdicts captured below and finalized once all 14 are walked.

### Source code anchors (confirmed during discussion)
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:23-24` — `@Column("filehash")` (fullHash carrier)
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Image.java:24-25` — `@Column("odid")` with `@UniqueConstraint(columnNames = {"odid", "type"})` (mediaHash carrier)
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/Media.java:21-27` — `MediaFileVersion` ↔ `Image` join with per-version overrides
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MetaData.java` — minimal (id, duration, location, orientation, keyword, rating, title); no metaHash column observed
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:226-233` — FileSummaryDTO context menu stub (file-level "Set as original / Set as invalid / Set parent" lacks `setOnAction` handlers)

</canonical_refs>

<decisions>
## Implementation Decisions

### Three-hash identity (from Pitfall 1)

- **D-01:** Identity is three hashes, **distributed** across existing schema — not a single collapsed column:
  - `fullHash` → `MediaFileVersion.filehash` (whole-file MD5; new fullHash = new version)
  - `mediaHash` → `Image.odid` (pixel/payload MD5 via `MediaFileVersion` → `Media` → `Image`; unique on `(odid, type)`)
  - `exifHash` / `metaHash` → **not currently persisted — real gap** (AUD-01 Missing finding, confirmed by user)
- **D-02:** PITFALLS.md Pitfall 1's "schema collapses three-hash identity" framing is **rejected**. Phase 2 Strategy does not cite Pitfall 1 as a guard; it cites only the "persist exifHash" gap sitting under it.

### Classification scheme — Original rule (CLS-02)

- **D-03:** **Original = native device output**, byte-identical to what the capturing device wrote. "Device" includes scanners.
- **D-04:** **Multi-media-in-one-file containers** (iPhone Live Photo HEIC+MOV paired container, Lumia / Sony burst sequences where several Media live in one container file): one physical file = one Original; all Media rows inside inherit Original.
- **D-05:** **Independent physical files** from one capture event:
  - Both native device output → both Original (e.g., separate video + photo from a paired capture, both camera-written)
  - HDR stacked from SDR captures → HDR is Descendent, the SDR captures are Original
  - Sensor-native HDR + compatibility SDR → HDR is Original, SDR is Descendent (compatibility / downconversion layer)
  - General rule: **derived / compatibility / synthesized layer = Descendent**, even when the camera wrote both in the same session.
- **D-06:** **Scanned media**: each physical scan = its own Original capture event (device = the scanner). Two scans of the same print produce different pixel data (alignment, scanner noise) and are **two separate Originals**, not duplicates and not siblings of one MediaFile. `DateTimeOriginal` may be unknown/manual-entry for scans; `DateTimeDigitized` = the scan instant.

### Classification scheme — Lineage rule (CLS-04)

- **D-07:** **Multiple Leaves per MediaFile are allowed and normal.** Report wording: "Leaf**(s)** ideally known" (plural), middle ancestry may remain undecided, `Unknown` is a persistent state — never auto-collapsed into Original/Descendent under pressure.
- **D-08:** **No DAG, no "merge metadata from both branches" operation.** Merging two diverged leaves = user edits one leaf, producing a new child leaf with values copied from the other branch. Standard strict parent-child only.
- **D-09:** **Legitimate post-capture edits** (DST correction, multi-camera clock sync, GPS-time calibration, intentional metadata touch-up) still produce Descendent versions by the strict "byte-identical to device output" rule. The wrong-time Original is preserved; the user picks whichever leaf to work from. No special handling in the schema or classification logic.

### EXIF / timestamp treatment (from Pitfall 4)

- **D-10:** `DateTimeOriginal` is a **hint for finding** the Original, not ground truth. If rewritten → strong evidence file is Descendent. The report does **not** recommend cross-validation across GPS-timestamp / SubSecTime / MakerNote to "recover the real capture moment" — byte-identity is the test, not timestamp coherence. Over-engineering rejected.

### Invalid / fault finding semantics (from Pitfalls 6 & 7)

- **D-17 (semantics):** `Invalid` is **not** a version-tree dead-end and **not** a taxonomy split. It is a **persisted fault finding** that:
  - Saves the cost of re-hashing / re-parsing (>90% of the library is intact; narrow the manual-decision queue).
  - Makes faults visible for human attention.
  - Propagates through lineage so the user can trace the corruption through already-built edit chains and find byte-healthy instances on other drives for rehoming.
  - Stripped metadata, bit-rot-damage, and truncation are **detection sources**, not separate classification bins. All flag the same `invalid` boolean.
  - **Descendents of Invalid versions are expected and allowed.** The common scenario is discovering the fault *after* edits were made on the corrupted file; the flag enables rehoming, not tree pruning.
- **D-18 (schema):** `MediaFileVersion.invalid` (existing boolean) + `invalid_reason` (enum: `stripped / damaged / truncated / manual / other`) + `invalid_note` (TEXT, optional free-text) — AUD-03 flags the two missing columns as a real Missing gap. Schema change = new columns + `schema.sql` migration.
- **D-19 (audit trail):** No append-only `classification_decision` table. `TrackingEntity`'s existing `upddate`/`updater` (last-setter + timestamp on the row itself) is sufficient. If a later correction is needed, it overwrites — prior findings are not preserved on the row.
- **D-20 (baseline inclusion):** Invalid is **excluded** from the baseline if a byte-healthy non-Invalid alternative for the same MediaFile lineage exists (on any drive, any instance). If no healthy alternative exists, the Invalid version **is** in the baseline, flag intact — principle: **avoid data loss ("no deprecation")**. Practical effect: a reclassification from Valid → Invalid on a file that was in a prior baseline triggers exclusion-or-rehoming on the next baseline cut. Feeds EXEC-05 (two-phase independent-drive verification) — the healthy-alternative search is a baseline precondition.

**Cascaded effect on AUD scopes:**

- **D-21 (AUD-03 additions):** Schema audit must flag the missing `invalid_reason` enum column and `invalid_note` TEXT column as real Missing items. Also verify: `MediaFileVersion.invalid` is actually persisted (not transient) and queryable for the rehoming search path (D-20). `setParent` does **not** refuse to parent through Invalid nodes — this is by design per D-17, not a bug (contrary to what Pitfall 7 originally claimed).
- **D-22 (AUD-04 additions):** Compare / duplicate view audit scope now includes: does the UI surface Invalid-lineage propagation? Does it let the human find byte-equivalent-or-byte-healthy instances across drives to rehome to? Current surface: `FolderSummaryDTO.compareWith`'s MATCH/DISTINCT/MIX is a starting point but doesn't filter by Invalid flag or surface cross-drive alternatives — likely Missing for the rehoming workflow.
- **D-23 (AUD-07 additions):** Human-in-the-loop workflow needs (a) fault-flagging UI on individual files, (b) "trace lineage from this Invalid node" view, (c) "find byte-healthy alternatives across drives" cross-reference view. File-level `FileSummaryDTO` stub (already known per D-16) is where (a) plugs in.

### PITFALLS.md canonical-ref handling (locked 2026-04-24)

- **D-11:** PITFALLS.md is rewritten to hold the **project's position**, not unreviewed research. Policy:
  - Rejected / reframed research bodies are **removed**, not annotated — no preservation of false leads.
  - Current project position lives in a *Current Project Rules* section written as positive rules with `(D-NN)` back-references.
  - "Sealed questions" are captured under each rule to prevent re-litigation (e.g., "Should the schema collapse the three hashes? → No. Reason: distributed by design.").
  - Still-unwalked pitfalls live in a *Pending Owner Review* section, clearly labelled as candidate concerns — not rules.
  - Cross-cutting sections that were built by cross-referencing the full pitfall list (Technical Debt Patterns, Integration Gotchas, Performance Traps, Security Mistakes, UX Pitfalls, "Looks Done But Isn't" Checklist, Recovery Strategies, Pitfall-to-Phase Mapping, Pointers from CONCERNS.md) were **removed** on 2026-04-24 to avoid carrying dead framings forward. They will be rebuilt from adjudicated rules once the full pitfall walkthrough is complete — or inlined directly into the gap report's audit sections where CONCERNS.md already carries the underlying concern.
  - REPORT.md (Phase 1 output) cites Current Project Rules by `D-NN`; REPORT.md (Phase 2 Strategy) uses Current Project Rules + surviving pending pitfalls to frame guards under STR-04.

### Audit scope adjustments locked so far

- **D-12 (AUD-01 re-scope):** REQUIREMENTS.md AUD-01 current phrasing assumes `MediaFileVersion.filehash` must carry three-hash identity by itself — **premise is wrong**. Re-scoped audit:
  - Confirm each of the three hashes writes to the right slot in every import / rename / hash-recompute code path
  - Confirm `MediaFileVersion.equals` / dedup paths respect the distributed identity (not just `filehash`)
  - Confirm `(odid, type)` is the right mediaHash identity key
  - **Flag exifHash non-persistence as a real Missing** gap with closure = add persistence column on `Image` (or equivalent) and populate from the already-computed value
  - Audit behavior when metaHash changes but `odid` stays constant — this is the EXIF-rewrite signal for Descendent detection
- **D-13 (AUD-02 additions):**
  - Enumerate which EXIF fields `ExifReadWriteIMR` / `ExifReadWriteET` **write back** — especially any capture-timestamp field (`DateTimeOriginal`, `CreateDate`, `SubSecTimeOriginal`). Such writes are **codebase-caused originality-loss** candidates and must be cross-listed with AUD-05's freeze set.
  - Split read fields into **"trusted"** (camera make/model/serial, `ImageNumber`, `GPSDateStamp` when present) vs **"likely-rewritten"** (`DateTimeOriginal`, `ModifyDate`, filesystem `mtime`) for Descendent-detection signal design.
  - No "cross-validation consensus" recommendation (per D-10).
- **D-14 (AUD-04 scope):** Compare/duplicate view audit scope is whether the UI lets the human pick a leaf to edit and set parents manually. No "merge metadata" capability needed or recommended (per D-08).
- **D-15 (AUD-05 freeze set):** Every code path that writes **any** timestamp field is part of the classification-time writer-freeze set (per D-09, D-13).
- **D-16 (AUD-07 M1-scope gap):** The file-level `FileSummaryDTO` Set-as-Parent stub (`SummaryController.java:226-233`, handlers missing) is the explicit M1-scope UX gap for human-in-the-loop lineage. Filewatcher-driven automatic new-version-on-mutation is deferred to `GOV-01`.

### Baseline durability / provenance storage (from Pitfall 5)

- **D-24 (locked 2026-04-24, tacit — owner accepted proposal without correction before requesting planning):** DB-only provenance is a known baseline-durability risk. The surface is **broader than just hash values**: the DB also carries classification state, Invalid flags and reasons, lineage parent links, and `TrackingEntity` audit fields (per D-18, D-19) — all of which disappear with the DB. Closure is **out of M1 scope**: in-band `porg:ImageHash` writeback is `EXEC-04`; the whole self-governance family (`GOV-01`/`GOV-02`/`GOV-03`) is explicitly deferred per PROJECT.md / REQUIREMENTS.md.
- **D-25 (AUD-03 + AUD-06 additions):**
  - AUD-03: confirm that the two columns `invalid_reason` and `invalid_note` are missing (per D-18) AND that no file-level provenance writeback path is currently wired — `JPGHash.writeImageHash` / `writeXmpIntegrity` / `hasImageHash` exist in code (`Service/Hash/JPGHash.java`) but no caller reaches them. That is a Missing-in-code affordance for `GOV-02`, not an M1 action item.
  - AUD-06 (scale blockers, also baseline durability): list DB-only provenance alongside the scale items as a **pre-baseline-trust risk** — acknowledge, do not remediate in M1.
  - Phase 2 Strategy tags the closure `GOV-*`, deferred per STR-03/STR-05. Report's Executive Summary names DB durability as part of the baseline-trust surface.
- STR-05 open question to list explicitly: does any pre-M1 backup exist that could serve as an independent provenance reference in the event of DB loss during or after baseline?

### Per-pitfall verdict table (so far)

| # | Title | Verdict | What survives into the report |
|---|-------|---------|-------------------------------|
| 1 | MD5 over whole file as "the" original identity | **Rejected framing** | Only the "persist exifHash" gap (AUD-01) |
| 2 | Benign camera-side non-determinism as corruption | **Reframed** via D-04/D-05 | Multi-media-in-file = one Original; independent-file judgement uses native-vs-derived test |
| 3 | Merge from two forks of the same original | **Rejected** | Multi-leaf allowed; no DAG; no pre-dedup divergence report; no merge-metadata operation |
| 4 | Trusting `DateTimeOriginal` as ground truth | **Partially accepted, reframed** | Enumerate EXIF read/write paths (AUD-02). No cross-validation consensus (D-10) |
| 6 | "Broken" conflates three very different things | **Rejected as taxonomy**; MakerNote false-Invalid bug retained | Three failure modes are detection sources for ONE flag (D-17). `invalid_reason` enum captures source. MakerNote crash (`TIFFHash.java:224-237`) stays as AUD-08 code defect |
| 7 | The `Invalid-or-ignore` role as a silent leak | **Rejected** | Invalid is not a dead-end; descendents allowed; `setParent` must NOT refuse Invalid traversal (D-17). No append-only audit table — TrackingEntity suffices (D-19) |
| 5 | DB-only hash storage is a single point of failure | **Accepted, scope-bounded** (tacit) | Named as baseline-durability risk with broader-than-hashes surface (classification/audit state). Closure tagged `GOV-*`, deferred. No M1 action. (D-24, D-25) |
| 8–14 | — | **Not walked** — see *Advisory-Only Pitfalls* guidance below |

### Advisory-Only Pitfalls (guidance to downstream agents)

Pitfalls **8, 9, 10, 11, 12, 13, 14** were not walked with the owner. They remain in `PITFALLS.md`'s *Pending Owner Review* section as researcher hypotheses.

**Rule for researcher / planner / Phase 2 strategy agent:**
- These pitfalls are **advisory heuristics**, not project rules. They may inform investigation direction but **must not be cited in REPORT.md as locked guards** under STR-04.
- Where a pending pitfall's concern overlaps something CONCERNS.md already documents as a concrete code-level risk (e.g., scale blockers in Pitfall 10 ↔ CONCERNS.md Performance Bottlenecks; in-place rewrite risk in Pitfall 8 ↔ `JPGHash.addBackupExif` + `ExifReadWriteET` write path), route the concern through the **CONCERNS.md citation** in the audit section, not through the pitfall number.
- If the audit work surfaces a concern whose closure direction is unclear because of an unwalked pitfall, **flag it as an Open Question for the owner** rather than picking a direction from the pitfall body.

### Claude's Discretion (structural gray areas — planner picks defaults, owner reviews)

The four original gray areas from the start of discussion were never walked. Planner proceeds with Claude-picked defaults; defaults are marked inline in `PLAN.md` so the owner can override.

- **D-26 (report skeleton shape):** Phase 1 stubs only the sections it populates (Scope, Classification scheme, 8 AUD subsections, Open Questions placeholder). Phase 2 appends Executive Summary (top) and Strategy (bottom) without touching Phase 1's output. **Owner review cue in PLAN.md.**
- **D-27 (per-audit finding template):** Each AUD-XX subsection uses a consistent template: short prose "what is this capability" → `Present` bullets (with `path:line` citations) → `Missing` bullets (with closure hint + `D-NN` or CONCERNS.md reference) → `Broken` bullets (with `path:line` + failure mode). No severity tags, no bin-impact tags, no scale-prep flag as structural fields — those appear inline in the text where relevant. **Owner review cue in PLAN.md.**
- **D-28 (evidence density):** **Citation-first, excerpts only when the cited line is non-obvious.** `path:line` + one-line summary is the default; a 2–5 line code excerpt is added only where the behaviour cannot be summarised in one line (e.g., an O(n²) loop pattern, a TODO-bearing branch). Avoids bloat while preserving readability. **Owner review cue in PLAN.md.**
- **D-29 (plan decomposition):** Phase 1 decomposes into **10 plans** run in two waves:
  - **Wave 1 (1 plan):** scaffold the REPORT.md file, the Scope section, and the Classification-scheme section (no audit content yet) — this creates the file + locked headings so all subsequent plans can append without coordinating on scaffolding.
  - **Wave 2 (9 plans, parallelisable):** 8 AUD subsections (AUD-01..AUD-08) + 1 Open-Questions placeholder plan. Each AUD plan writes only its own subsection — append-only, no overlapping line ranges, no merge conflicts. Planner MUST confirm the append-only discipline in the plan's Protocol section.
  - Alternative the owner may prefer: fewer grouped plans by theme (e.g., Hashing+Integrity, EXIF+Writers, Schema+UI, Scale). Trade-off: fewer plans = less parallelism; grouped plans = single-writer files, simpler coordination. **Owner review cue in PLAN.md.**

### Pending upstream wording amendments (planner-scope tasks)

The planner should create one plan (or fold into scaffold plan) covering these text edits. They are wording-only, no code changes:

- **PROJECT.md Key Decisions row 4** — "acts as a version-tree dead-end" → "persisted fault finding with lineage propagation (per D-17)"
- **PROJECT.md Active req #6** — "version-tree dead-end" → "fault finding"
- **REQUIREMENTS.md CLS-02** — add scanner as a device class (per D-06)
- **REQUIREMENTS.md CLS-03** — "version-tree dead-end" → "persisted fault finding"; drop the "splits 'broken' into three distinct failure modes identified in research so detection routes each correctly" language (per D-17) and replace with reason-enum language
- **REQUIREMENTS.md CLS-04** — "Leaf ideally known" → "Leaf(s) ideally known" (per D-07)
- **REQUIREMENTS.md AUD-01** — change premise from "single column sufficient for three-hash identity" to "distributed three-hash identity across `filehash` / `odid` / (missing) `exifHash` column" (per D-12)
- **REQUIREMENTS.md AUD-03** — add that schema audit also covers the two missing columns `invalid_reason` (enum) and `invalid_note` (TEXT) (per D-18)
- **REQUIREMENTS.md** — consider a new CLS requirement for the D-20 baseline-inclusion rule (Invalid excluded unless no healthy alternative), or fold it into STR-* for Phase 2.

</decisions>

<code_context>
## Existing Code Insights

### Reusable Assets
- Three-hash computation already exists: `Service/Hash/JPGHash.readDigest` (fullHash / mediaHash / exifHash separated), `Service/Hash/TIFFHash.readDigest` (pixel-matrix hash via IFD pointers), `Service/Hash/MP4Hash`.
- Schema already carries two of the three hashes (`MediaFileVersion.filehash`, `Image.odid`) — exifHash persistence is the identified gap.
- `SummaryController` folder-level Set-as-Parent is fully wired post-commit `5c29453` (cycle guard fixed, ambiguity surfaced via `JOptionPane`).
- `Image.orig_exif` (byte[]) stores the raw EXIF blob — exifHash can be derived from this without a re-parse.

### Established Patterns
- Single-table inheritance per media family (`MediaFileVersion` + subclasses `JPG / RAW / VIDEO`); audit must confirm classification logic works across all subclasses.
- Singleton services (`<X>Service.getInstance()`); write-path freeze logic (AUD-05) naturally attaches to the service singletons.
- Explicit `<class>` list in `persistence.xml` — any new entity (e.g., if exifHash persistence requires one) must be registered there.

### Integration Points
- `ExifReadWriteET` shells out to ExifTool — the freeze set (AUD-05) must cover the external process, not just in-process writers.
- `JPGHash.writeImageHash` already implements the `porg:ImageHash` XMP writeback mechanism — deferred per GOV-02, but presence in code is a partial pre-existing affordance worth noting in AUD-02.

</code_context>

<deferred>
## Deferred Ideas

- **Folder-watcher service** picking up filesystem changes and writing new versions automatically → `GOV-01`. Out of scope for Milestone 1. Phase 2 Strategy can cite it as the post-baseline closure path for "automatic new-version creation on file mutation" — tagged `GOV-*` per STR-03, deferred per STR-05.
- **In-band `porg:ImageHash` writeback** fully wired into the classification pipeline → `EXEC-04`. Code exists (`JPGHash.writeImageHash`); not wired. Mention only; do not recommend as M1 work.
- **Full content MD5 appended after JPEG EOI** → `GOV-03`. Explicitly deferred per PROJECT.md commit history.

</deferred>

<open_threads>
## Open Threads — Status at Discussion Close

### Pitfalls walkthrough

- [x] Pitfall 1 — rejected framing (D-01, D-02). Sealed.
- [x] Pitfall 2 — reframed via D-04/D-05. Sealed.
- [x] Pitfall 3 — rejected (D-07, D-08, D-09). Sealed.
- [x] Pitfall 4 — partially accepted, reframed (D-10). Sealed.
- [x] Pitfall 5 — accepted, scope-bounded (D-24, D-25). Sealed 2026-04-24 (tacit).
- [x] Pitfall 6 — rejected as taxonomy (D-17); MakerNote bug retained as AUD-08. Sealed.
- [x] Pitfall 7 — rejected (D-17..D-20). Invalid semantics fully rewritten.
- [ ] **Pitfalls 8–14 — not walked.** Owner requested move-to-planning before walking these.
  - They remain in `PITFALLS.md`'s *Pending Owner Review* section as researcher hypotheses.
  - **Planner / researcher / Phase 2 agent rule:** treat as advisory heuristics only; do NOT cite as locked guards in REPORT.md under STR-04. Route concerns through CONCERNS.md citations where the overlap is concrete; flag as Open Questions otherwise. See the "Advisory-Only Pitfalls" section above.
- Cross-cutting sections in PITFALLS.md were removed on 2026-04-24 per D-11 (rebuilt from adjudicated rules post-walkthrough, or inlined into REPORT.md audits directly).

### Meta-decisions

- [x] **PITFALLS.md treatment** — D-11 locked 2026-04-24.
- [x] **Baseline durability / provenance storage** — D-24 / D-25 locked 2026-04-24 (tacit).
- [ ] **REQUIREMENTS.md amendments** (wording only, no code) — routed as a planner-scope task: see *Pending upstream wording amendments* above. Full list captured; planner to fold into scaffold plan or a separate text-edit plan.
- [ ] **PROJECT.md amendments** (wording only, no code) — same routing as REQUIREMENTS.md.

### Original gray areas

- [x] Report skeleton shape — locked as D-26 (Phase 1 stubs only what it populates). Owner review cue in PLAN.md.
- [x] Per-audit finding template — locked as D-27 (prose + Present / Missing / Broken bullets with `path:line` citations; no structural severity tags). Owner review cue in PLAN.md.
- [x] Evidence density — locked as D-28 (citation-first, excerpts only when line behaviour is non-obvious). Owner review cue in PLAN.md.
- [x] Plan decomposition — locked as D-29 (1 scaffold wave + 9 parallelisable append-only plans; grouped-by-theme alternative noted). Owner review cue in PLAN.md.

</open_threads>

---

*Phase: 01-scaffold-audit*
*Discussion closed 2026-04-24 — ready for planning*
