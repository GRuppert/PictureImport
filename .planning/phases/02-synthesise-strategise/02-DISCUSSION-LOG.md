# Phase 2: Synthesise & Strategise — Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in `02-CONTEXT.md` — this log preserves the alternatives considered.

**Date:** 2026-04-25
**Phase:** 02-synthesise-strategise
**Areas discussed:** Pitfall-citation policy for STR-04; Strategy structure & recommendation depth
**Areas defaulted (owner-review cues):** Phase ordering notation; Executive Summary depth + RPT-02 self-containment; Open Questions update; Plan decomposition

---

## Gray-Area Selection

| Option | Description | Selected |
|--------|-------------|----------|
| Pitfall-citation policy (STR-04) | ROADMAP success criterion #4 names Pitfall 10 (scale-prep) and Pitfall 11 (verify-before-dedup) as ordering anchors; Phase-1 D-11 says don't cite unwalked pitfalls as guards. | ✓ |
| Strategy structure & recommendation depth | How are recommendations grouped (gap-by-gap / by phase-category / by AUD-XX) AND how dense is each entry. | ✓ |
| Phase ordering & dependency notation | Numbered list / ASCII arrows / Mermaid / roadmap-ready format with concrete proposed phase numbers. | (defaulted: D-36) |
| Executive Summary depth + RPT-02 self-contained-ness + Open Questions update + plan decomposition | Bundled housekeeping. | (defaulted: D-37, D-38, D-39) |

**User's choice:** Pitfall-citation policy (STR-04), Strategy structure & recommendation depth.

---

## Pitfall-citation policy (STR-04)

### Sub-question 1: How do we resolve the Pitfall 10 / 11 citation conflict?

(Originally presented as a 4-option AskUserQuestion; user requested clarification first; conflict re-explained in plain English; user pre-empted resolution with explicit verdict on each pitfall before the formal answer was selected.)

**User's verdict, given before the structured options were re-asked:**
> "Pitfall 11 is irrelevant, I have all the data on the local drives, gathered from all devices. Pitfall 10 seems to be valid."

**Outcome:** Pitfall 11 rejected. Pitfall 10 walked item-by-item against actual code rather than locked from the researcher hypothesis.

### Sub-question 2: Pitfall 10 — item-by-item verification

User pushed back on the AUD-06 framing of every individual scale-blocker item before accepting:

| AUD-06 item | User's pushback | Code-verified verdict |
|-------------|-----------------|------------------------|
| #2 `CRUDDAOImpHib` per-call commit | "states the solution there is a batch flag" | **Demoted.** `batch=true` escape hatch already on every CRUD method (`CRUDDAOImpHib.java:30-209`). Rule becomes "import path uses `batch=true`", not "fix the framework". |
| #1 EAGER fetch on `MediaFileVersion` | (accepted) | **Real blocker — kept.** |
| #5 `loadDirectoryVersions` O(n²) | "feels independent of the catalog size — single event, handful of copies" | **Rejected.** Verified per-MediaDirectory scope at `MediaGeneralDAOImplHib.java:120` (`WHERE mf.media_directory_id = (:id)`). Not library-wide. |
| #6 `reOrganizeFilesInSubFolders` heap | "empty, not implemented; loads files in single folder" | **Demoted to footnote.** Body commented out at `:235-296`; scoped to user-selected subtree. |
| #3 `c3p0.unreturnedConnectionTimeout=2 s` | "we can raise it. But why would you hold a connection while hashing?" | **Subsumed.** User identified the real architectural issue: connection should not be held during file I/O. Rule becomes "EM released before file I/O; `batch=true` is for DB-call clusters only", which fixes the root cause. |
| #8 `TIFFHash.getPointers` 2 GB allocation | "why would a tiff be 2GB? How many MP that would be?" | **Demoted to memory-waste footnote.** ~50–100 MP cameras allocate ~88–175 MB; ~600 MP needed to hit 2 GB at 14-bit (doesn't exist in cameras). Original "OOM on a subset of RAWs" framing was wrong. |

### Sub-question 3: Resumable scan checkpoint — refinement

**User's input:**
> "The resumable should work. There are built in checks to see if the file is already in the DB. So the function browse those fast, but still scan the folders not to miss anything which might have changed between two runs"

**Verified at `MediaFileInstanceService.java:369-394`:** `(drive, path) + size + mtime` guard short-circuits the hash recompute. Re-walk all folders catches new/changed files via mtime/size delta.

**Rule locked (D-31 rule 5):** "Future scan/import code must preserve this re-runnable idempotency — never replace it with a literal checkpoint-file or 'I scanned this folder already, skip it' shortcut." No checkpoint capability needed.

### Sub-question 4: AUD-06 reconciliation given D-26 (Phase 2 doesn't edit Phase 1's content)

| Option | Description | Selected |
|--------|-------------|----------|
| Keep D-26; Phase 2 Strategy adds a "Pitfall 10 Reassessment" subsection (Recommended) | AUD-06 stays as historical Phase-1 finding. Strategy section opens with a Reassessment subsection listing upgrades/demotions/rejections with rationale. Reader sees both views. | ✓ |
| Override D-26 narrowly — edit AUD-06 with footnote markers | Inline footnote markers in AUD-06 pointing to the Strategy reassessment. D-26's append-only contract weakens. | |
| Just lock the scrubbed list — leave reconciliation to the planner | Defer the structural decision. | |

**User's choice:** Keep D-26; add Reassessment subsection (D-33).

---

## Strategy structure & recommendation depth

### Sub-question 1: Section organization

| Option | Description | Selected |
|--------|-------------|----------|
| By phase-category (Recommended) | Top-level subsections = the 7 STR-03 categories. Roadmap-ready: each category becomes a future M2.x phase candidate. | ✓ |
| By source AUD-XX | Top-level subsections mirror Phase 1's AUD-01..AUD-08. Easy traceability from audit to closure but scatters the dependency chain. | |
| Gap-by-gap punch list | Flat list of one entry per Phase-1 Missing/Broken bullet (~30+ items). Maximum traceability; reads as a list, not a strategy. | |

**User's choice:** By phase-category (D-34).

### Sub-question 2: Per-recommendation density

| Option | Description | Selected |
|--------|-------------|----------|
| Bullet scope (Recommended) — 6-12 lines per rec | Closure direction + 2-3 implementation hints + Phase-1 finding it closes + category tag + guard citation. No effort tier, no risk note. Matches Phase 1's evidence-density discipline. | |
| One-line direction — ~2 lines per rec | Just the closure action + tags. Fast to write/skim, loses Phase 1's evidence-anchoring. | |
| Mini-plan with effort tier and risk — 15-20 lines per rec | Bullet scope + S/M/L effort tag + 1-sentence risk note. Heavier than Phase 1's density; decision-ready for ROADMAP.md. | ✓ |

**User's choice:** Mini-plan with effort tier and risk (D-35). Heavier than Claude's recommendation; user accepts the increased Phase-2 writing cost in exchange for decision-ready Strategy section content.

**Effort tier convention locked:**
- **S** = single file edit / single SQL migration / no test infrastructure changes
- **M** = multi-file refactor or new service component, requires test coverage updates
- **L** = architectural change touching multiple subsystems

**Risk note convention locked:** 1 sentence on the *specific* failure mode if implemented carelessly. Generic "could go wrong" risk notes rejected per the specifics_check in `02-CONTEXT.md` `<specifics>`.

---

## Defaulted areas (Claude defaults; owner-review cues in PLAN.md)

### Phase ordering notation (D-36)

**Default:** Top of Strategy section: ASCII-arrow line (`scale-prep → hashing → integrity → classification → lineage → UI; dedup [v2]`); per-category subsections open with prose "Depends on: / Unblocks:" lines; individual recommendations carry optional `Depends on:` field for non-obvious cross-category dependencies. No Mermaid (REPORT.md is plain markdown; matches D-28 evidence-density convention).

**Owner alternatives noted in PLAN.md:** (a) Mermaid block at top, (b) numbered list with prose deps, (c) roadmap-ready format with concrete M2.x phase numbers inline.

### Executive Summary depth + RPT-02 self-containment (D-37)

**Default:** Section-by-section breakdown matching the 4 ROADMAP questions in order, ~1 paragraph per question (5-15 lines each). RPT-02 satisfied by inlining context from Phase 1 audits *into the Exec Summary itself* (above the Phase-2-Exec-Summary marker, so D-26 is honored).

**Owner alternatives noted in PLAN.md:** (a) terser one-paragraph-total Exec Summary, (b) bullet lists instead of prose per question, (c) leading TL;DR sentence before the four questions.

### Open Questions update (D-38)

**Default:** Phase 1's 8 numbered items kept verbatim. New subsection appended at the end of Open Questions titled "Future-Milestone Categories (out of scope for Milestone 1)" naming DATA-* / EXEC-* / GOV-* per ROADMAP success criterion #5. No new numbered items added unless the strategy work surfaces a new genuine owner-decision.

**Owner alternatives noted in PLAN.md:** (a) restructure 8 items into status buckets, (b) add Phase-2-discovered owner-decision items to numbered list, (c) split v2 framing into a separate top-level section after Open Questions.

### Plan decomposition (D-39)

**Default:** 3 plans across 2 waves.
- Wave 1 (1 plan, sequential before Wave 2): Plan 02-01 = Exec Summary + AUD-06 Reassessment subsection.
- Wave 2 (2 parallel plans, append-only): Plan 02-02 = scale-prep / hashing / integrity / lineage Strategy categories; Plan 02-03 = classification / UI / dedup Strategy categories + Open Questions v2-framing append.

**Owner alternatives noted in PLAN.md:** (a) 2 plans (Exec Summary alone + everything else in one), (b) 1 plan (single comprehensive), (c) finer split per category (7+ plans).

---

## Claude's Discretion

The four defaulted decisions above (D-36, D-37, D-38, D-39) are Claude defaults with explicit owner-review cues in PLAN.md. Planner instructed to surface each cue prominently so owner can override before execution.

## Deferred Ideas

- Bit-rot detection over time on locally-aggregated drives (D-30 scope) — v2 EXEC-* internal sequencing if implemented; not a Phase-2 ordering anchor.
- Pitfalls 8, 9, 12, 13, 14 walkthrough — still in *Pending Owner Review* per Phase-1 D-11; Phase 2 does not walk them.
- Mermaid dependency diagram in Strategy section — D-36 default is ASCII arrows; owner may revisit.
