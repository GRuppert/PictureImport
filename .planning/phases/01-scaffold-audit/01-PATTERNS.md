# Phase 1: Scaffold & Audit — Pattern Map

**Mapped:** 2026-04-24
**Files analyzed:** 3 (1 new doc, 2 surgical edits to existing planning docs)
**Analogs found:** 3 / 3

This phase is documentation-only. The "files to be created or modified" are markdown under `.planning/`, not Java / FXML / SQL. The standard source-code-analog search does not apply — the pattern map instead identifies the closest **existing planning documents** whose structure, citation style, and append-only discipline the new REPORT.md should copy.

---

## File Classification

| New / Modified File | Role | Data Flow | Closest Analog | Match Quality |
|---------------------|------|-----------|----------------|---------------|
| `.planning/M1-gap-report/REPORT.md` (new, append-only across wave 2) | planning doc — gap audit with bin/classification + per-capability Present/Missing/Broken bulletins | scaffold-then-append (wave 1 writes stubs; waves 2 plans append into their own H3 only) | `.planning/codebase/CONCERNS.md` (primary) + `.planning/research/PITFALLS.md` Current Project Rules section (secondary, for D-NN citation style) | strong — CONCERNS.md is per-capability Present/Missing/Broken-style with `path:line`; PITFALLS.md Current Project Rules models the `(D-NN)` back-ref style |
| `.planning/PROJECT.md` (edit — 2 surgical wording changes) | project charter — edit in place | in-place text replacement on lines 38 and 79 | existing PROJECT.md itself (preserve surrounding structure) | exact |
| `.planning/REQUIREMENTS.md` (edit — 5 surgical wording changes to CLS-02, CLS-03, CLS-04, AUD-01, AUD-03) | falsifiable requirement checklist — edit in place | in-place text replacement on lines 27, 28, 29, 35, 37 | existing REQUIREMENTS.md itself (preserve checklist + bold-ID-colon format) | exact |

---

## Pattern Assignments

### `.planning/M1-gap-report/REPORT.md` (gap audit document)

**Primary analog:** `.planning/codebase/CONCERNS.md`

Why: same shape — a single markdown file organized by capability dimension (Tech Debt, Known Bugs, Performance Bottlenecks, Fragile Areas, Scaling Limits, Missing Critical Features, Test Coverage Gaps). Each dimension contains named items with `Files:`/`Impact:`/`Fix approach:` sub-bullets. The Wave-2 plans (AUD-01..AUD-08) map one-to-one onto that per-capability pattern.

**Citation style — `path:line` + one-line summary, excerpts only when non-obvious** (matches D-28). Example from `CONCERNS.md:143-144`:

```markdown
**`EAGER` fetch on `MediaFileVersion` relations:**
- Problem: Three `FetchType.EAGER` associations on `MediaFileVersion` (`parent`, `mediaFile`, `media` via `@OneToMany`). Loading one version triggers a cascade of queries for every sibling version via the collection.
- Files: `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:29-56`
```

Copy the `path:line` anchor style verbatim. Use `UI/Contoller/` (typo preserved) per Landmine 1. When a range crosses methods, use the stable-pair style from Landmine 2: `MediaGeneralDAOImplHib.java:119-232 (loadDirectoryVersions, root-building → parent-reconciliation)`.

**Per-capability bulleting pattern** (from `CONCERNS.md:7-19`, the "Version tree — unfinished pieces" block):

```markdown
**<Short capability / defect label>:**
- Context: <1-3 sentence prose on what is present and how it got there>
- Concrete unfinished pieces that remain:
  - **<bullet label>** — `path:line` + one-line explanation.
- Files: `path`, `path`, `path`
- Impact: <what breaks / what is missing>
- Fix approach: <closure direction>
```

D-27 **reshapes this into a narrower Present / Missing / Broken template** (researcher explicitly ordered this — see `01-RESEARCH.md:162-182`). Template locked for each AUD-XX H3:

```markdown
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

No severity tags, no bin-impact tags, no scale-prep flag as structural fields (D-27). Those appear inline in prose where relevant.

**Secondary analog — D-NN back-reference pattern:** `.planning/research/PITFALLS.md` Current Project Rules section (lines 9–110).

PITFALLS.md models the exact `(D-NN)` citation form REPORT.md should adopt. Example from `PITFALLS.md:21`:

```markdown
Import / rehash code paths must write each hash to its own slot; `MediaFileVersion.equals` and dedup paths must respect the distributed identity. *(D-01, D-02)*
```

And the "Sealed questions:" sub-pattern (PITFALLS.md lines 23–25, 39–42, 51–54, 64–66, 89–94, 106–109) is useful for the Open Questions H2 section:

```markdown
**Sealed questions:**
- *"<question>"* → <answer>. <one-line rationale>
```

REPORT.md's Open Questions section should use the **unsealed** analogue — questions that are still live, not yet closed — but the structural form (italics question, arrow, answer / status) is the same.

**Tertiary analog — layer-organized prose with inline citations:** `.planning/codebase/ARCHITECTURE.md` (lines 16–61). Useful only as a style reference for the Classification Scheme section (which is discursive prose with bullets, not finding-oriented). Do not copy ARCHITECTURE's organization as the top-level REPORT.md shape — CONCERNS.md is the primary.

**Append-only discipline pattern (D-29).**

CONCERNS.md itself was extended over commits `5c1b35c` (initial map), `5c29453`, `e860ee3` — but those edits were **in-place modifications** by a single author of a single file with no coordination concern. Wave-2's 9 parallel plans cannot use that pattern; they need pre-stubbed sentinel H3 headings that each plan appends under without touching sibling sections.

The analog to copy is the `<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->` marker pattern proposed in `01-RESEARCH.md:120-158`. Apply same idea at H3 level: the scaffold plan writes each H3 stub (`### AUD-01 — Content-hashing pipeline` … `### AUD-08 — Integrity-check / file-parsing`) with an empty body containing only the template above. Each AUD plan uses `Edit` with an anchor match on the H3 heading text — **never** a full-file rewrite.

Concrete protocol for AUD-XX plans (applies uniformly to waves 2.1 through 2.8 and the Open-Questions plan):

1. `Read` REPORT.md to confirm the target H3 stub exists and is still empty (scaffolding intact).
2. `Edit` with `old_string` = the H3 heading line plus its template block; `new_string` = the same H3 heading plus populated findings. No plan touches any other plan's H3 span.
3. Verifier greps for the section-specific tokens listed in `01-RESEARCH.md:799-809` per AUD.

---

### `.planning/PROJECT.md` (surgical wording edits — 2 targets)

**Analog:** the file itself. Use `Edit` tool with **exact string match** on the surrounding context; do NOT rewrite the table or the checklist.

**Target 1 — PROJECT.md:79 (Key Decisions table, row 4, Rationale cell).**

Surrounding context to match (verbatim, read 2026-04-24):

```markdown
| Classification set = Original / Descendent / Invalid-or-ignore / Unknown | "Invalid-or-ignore" is richer than "broken" — acts as a version-tree dead-end, populated both automatically and manually | — Pending |
```

Edit replaces `acts as a version-tree dead-end` with `persisted fault finding with lineage propagation (per D-17)`. Preserve the leading `|` and trailing `| — Pending |` table delimiters.

**Target 2 — PROJECT.md:38 (Active requirements checklist).**

Surrounding context:

```markdown
- [ ] "Invalid-or-ignore" role captured: version-tree dead-end (auto from unparseable/stripped metadata; manual from failed edits)
```

Edit replaces `version-tree dead-end` with `fault finding`. Preserve `- [ ]` checklist prefix.

**Grep-verifiable acceptance** (per `01-RESEARCH.md:619, 626`):
- After edits: PROJECT.md contains `persisted fault finding` and references `D-17`.
- PROJECT.md does NOT contain the substring `version-tree dead-end` anywhere.

**No new headings, no new bullets.** Surgical in-place only.

---

### `.planning/REQUIREMENTS.md` (surgical wording edits — 5 targets, optionally 6)

**Analog:** the file itself. Preserve the bold-ID-colon format `- [ ] **CLS-02**: …` on every touched line.

Surrounding context already on disk (lines 26–42 read 2026-04-24):

```markdown
- [ ] **CLS-01**: The report records the four classification bins and their roles: Original / Descendent / Invalid-or-ignore (version-tree dead-end) / Unknown
- [ ] **CLS-02**: The report captures the Original definition ("byte-identical to camera") together with documented device-class exceptions surfaced by research (in-camera HDR, iPhone Live Photos, iCloud "Optimize Storage", messenger re-encode) so that the gap report calls for a per-source-device trust tier
- [ ] **CLS-03**: The report captures the Invalid-or-ignore role as a version-tree dead-end with two population sources (auto: unparseable / stripped / truncated; manual: failed-edit quarantine), and splits "broken" into the three distinct failure modes identified in research so detection routes each correctly
- [ ] **CLS-04**: The report captures the partial-lineage tolerance: Original required per file, Leaf ideally known, middle ancestry may remain undecided — and explicitly flags that "Unknown" must be a persistent state, not collapsed into Original/Descendent under pressure
```

And lines 35, 37:

```markdown
- [ ] **AUD-01**: Audit of the content-hashing pipeline (`Service/Hash/MediaFileHash`, `JPGHash`, `TIFFHash`, `MP4Hash`) — what it currently computes, whether it distinguishes file-level / media-payload / EXIF hashes, and specifically whether `MediaFileVersion.filehash` as a single column is sufficient to carry a three-hash identity
- [ ] **AUD-03**: Audit of the version-tree schema and services (`MediaFile` / `MediaFileVersion` / `MediaFileInstance`, associated DAOs and services) — whether it can carry the 4-bin classification, a per-decision audit trail, a three-hash identity, and a trust-tier field without structural rework; what SQL/schema changes would be required
```

**Exact target strings and replacements:** verbatim in `01-RESEARCH.md:630-663`. The executor MUST:

1. Read REQUIREMENTS.md first (Landmine 2 — line numbers drift).
2. Use `Edit` tool with `old_string` long enough to be unique (the entire `- [ ] **<ID>**:` line is the safest match).
3. Preserve the `- [ ]`, `**<ID>**:` prefix exactly — a breaking checkbox break would cascade through every downstream grep verifier.
4. Do NOT touch CLS-01 (untargeted). Do NOT touch any STR-*, SCOPE-*, RPT-*, AUD-02, AUD-04..AUD-08 lines.

**Note on CLS-01 mention of "version-tree dead-end":** `CLS-01` at line 26 also contains the phrase `(version-tree dead-end)` in the parenthetical. Per RESEARCH.md whole-file-scope acceptance (`01-RESEARCH.md:670`): *"the following strings must NOT appear ... `version-tree dead-end` ..."*. The planner must decide whether CLS-01's parenthetical counts as a target — research did not list it, but the whole-file-scope grep test will fail if left in. **Flag as Open Question to planner / owner:** add CLS-01 to the target list, or exempt CLS-01 from the whole-file grep? Default recommendation: add CLS-01 to the target list (change `(version-tree dead-end)` to `(persisted fault finding)`), keep the whole-file grep strict.

**Optional Target 6 — potential new CLS requirement for D-20 baseline-inclusion rule.** Research recommends **folding into STR-\* for Phase 2 instead of creating CLS-05** (`01-RESEARCH.md:665-667`). Planner default: skip (no new line); mark Claude's-Discretion per CONTEXT.md. Owner override welcome.

---

## Shared Patterns

### Citation style

**Source:** `.planning/codebase/CONCERNS.md` (used throughout).
**Apply to:** every AUD-XX finding in REPORT.md.

Inline-code path anchors, range OR single line, method name in parens when helpful:

```markdown
- Files: `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:29-56`
- Files: `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/CRUDDAOImpHib.java:30-52, 61-81, 120-138, 146-167, 190-209`
- Files: `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/SummaryController.java:119-233`
```

Rules:
- Always the backtick-wrapped form so markdown renders as code.
- Preserve `UI/Contoller/` typo (Landmine 1).
- Prefer `path#method` over `path:line` in hot-drift zones (`SummaryController.java`, `MediaGeneralDAOImplHib.java`, `JPGHash.java`) per Landmine 2.
- When pointing into a CONCERNS.md entry, cite the entry **by label** not by CONCERNS.md line number: e.g., "CONCERNS.md *Performance Bottlenecks → `EAGER` fetch on `MediaFileVersion` relations*". Concern labels are stable; concern-file line numbers are not.

### Decision back-references

**Source:** `.planning/research/PITFALLS.md` Current Project Rules (lines 9–110).
**Apply to:** every REPORT.md claim that maps to a locked decision.

Pattern — italicised D-NN list at the sentence end:

```markdown
… <claim that derives from a locked decision>. *(D-17, D-18)*
```

Never cite by pitfall number (Landmine 6, 7). Never cite advisory-only pitfalls 8–14 as guards.

### Excerpt discipline

**Source:** CONCERNS.md line-143-144 style (one-line problem + Files + Impact + Fix). RESEARCH.md D-28.
**Apply to:** Missing and Broken bullets where a one-line summary would be insufficient.

2–5 lines max. Only when the cited line's behaviour is non-obvious (e.g., the O(n²) nesting in `loadDirectoryVersions`, a TODO-bearing branch, a multi-step non-atomic `Files.move` chain). Do **not** excerpt imports, boilerplate, or single-variable assignments.

### Append-only file-scope discipline

**Source:** research recommendation in `01-RESEARCH.md:120-160` (HTML-comment insertion-point markers).
**Apply to:** every Wave-2 AUD plan.

- Scaffold plan pre-writes every H3 with a stub template body.
- Each Wave-2 plan `Edit`s under its own H3 only, using the template + H3 heading as `old_string` anchor.
- Phase-2 insertion markers (`<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->`, `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->`) are written once by the scaffold plan; no Phase 1 plan ever touches content above the exec-summary marker or below the strategy marker.
- No `Write` (full-file) operations on REPORT.md after the scaffold plan. `Edit` only, for every Wave-2 plan.

This is not an analog copied from existing practice — it is a synthesised pattern. The existing repo has no precedent for parallel-writer markdown append (CONCERNS.md was edited sequentially by one author). The marker pattern is owner-reviewable under D-26 / A3.

### Typo preservation

**Source:** `.planning/codebase/CONVENTIONS.md:152` + `.planning/PROJECT.md:50` ("Renaming packages / removing the `UI.Contoller` typo … — preserve existing conventions").
**Apply to:** every `path` citation in REPORT.md that touches `UI/Contoller/*`.

Never silently correct to `UI/Controller/`. Acceptance check (grep): `UI/Contoller/SummaryController.java` appears in AUD-07 at least once; `UI/Controller/` (with the r) does NOT appear anywhere in REPORT.md.

---

## No Analog Found

None. All three files have strong in-repo analogs.

| File | Role | Data Flow | Reason |
|------|------|-----------|--------|
| — | — | — | — |

---

## Metadata

**Analog search scope:** `.planning/` recursively (planning docs only). Source tree (`src/**`) intentionally not searched — this phase does not create source code.

**Files scanned (read this session for analog extraction):**
- `.planning/codebase/CONCERNS.md` (full, 329 lines)
- `.planning/codebase/ARCHITECTURE.md` (lines 1–80)
- `.planning/research/PITFALLS.md` (lines 1–115, the Current Project Rules section)
- `.planning/PROJECT.md` (full, 101 lines)
- `.planning/REQUIREMENTS.md` (lines 1–51)

**Not re-read (already fully in context via research file citation):**
- Source-tree files cited in `01-RESEARCH.md` Per-AUD Evidence Index (lines 209–608) — planners `Read` these at execution time, not the pattern mapper.

**Git log sampled** for CONCERNS.md extension history: 3 commits (`5c1b35c`, `5c29453`, `e860ee3`), all single-author in-place edits. No multi-writer precedent — confirms the H3-sentinel marker pattern is a Phase-1-invented protocol, flagged as Claude's-Discretion under D-29 / A3.

**Pattern extraction date:** 2026-04-24

## PATTERN MAPPING COMPLETE
