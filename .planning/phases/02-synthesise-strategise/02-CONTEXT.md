# Phase 2: Synthesise & Strategise — Context

**Gathered:** 2026-04-25
**Status:** Ready for planning
**Discussion scope walked:** 2 of 4 surfaced gray areas (Pitfall-citation policy for STR-04; Strategy structure & recommendation depth). Pitfalls 10 and 11 walked to closure (D-30, D-31). 4 structural decisions recorded as Claude defaults with owner-review cues for the planner (D-36..D-39).

<domain>
## Phase Boundary

Append two sections to `.planning/M1-gap-report/REPORT.md`:

1. **Executive Summary** above the `PHASE-2-EXEC-SUMMARY-INSERTION-POINT` marker (top of file) — answers the four ROADMAP questions in order: (a) baseline end-state, (b) what existing code already provides, (c) what is missing or broken, (d) the shortest ordered path to close the gap.
2. **Strategy section** below the `PHASE-2-STRATEGY-INSERTION-POINT` marker (after Open Questions) — one mini-plan recommendation per gap from Phase 1's audits, organized by STR-03 phase-category, with explicit dependency arrows.

Plus an in-place update to the **Open Questions** section appending the v2 future-milestone framing (DATA-* / EXEC-* / GOV-*) per ROADMAP success criterion #5.

Phase 2 **does not edit** Phase 1's existing content (Scope, Classification Scheme, AUD-01..AUD-08, the 8 numbered Open Questions). Disagreements with AUD-06 are routed via a "Pitfall 10 / AUD-06 Reassessment" subsection inside the Strategy section per D-33.

Requirements covered: RPT-02, RPT-04, STR-01, STR-02, STR-03, STR-04, STR-05.

Locked upstream (not up for discussion): file location, the four Exec Summary questions and their order, the seven STR-03 phase categories, the requirement that recommendations cite at least one pitfall by number, the requirement that ordering places scale-prep before any library-wide scan.

</domain>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Project state and requirements
- `.planning/PROJECT.md` — Core Value, milestone scope, Out of Scope boundaries, Key Decisions
- `.planning/REQUIREMENTS.md` — v1 falsifiable requirements; STR-* (Phase 2's deliverables) and RPT-02/RPT-04 live here; v2 categories DATA-*/EXEC-*/GOV-* must be cited as future-milestone in Open Questions update
- `.planning/ROADMAP.md` — Phase 2 goal + 5 success criteria (verbatim); the "Future Milestones (informational)" block names DATA-*/EXEC-*/GOV-* explicitly

### Phase 1 outputs (the substrate Phase 2 synthesises)
- `.planning/M1-gap-report/REPORT.md` — the gap report itself; Phase 2 appends Exec Summary above the top marker and Strategy below the bottom marker. Phase 1's content (Scope, Classification, AUD-01..AUD-08, 8 numbered Open Questions) is locked per D-26.
- `.planning/phases/01-scaffold-audit/01-CONTEXT.md` — Phase 1 decisions D-01..D-29 (classification semantics, Invalid-flag semantics, three-hash identity, EXIF treatment, baseline-durability scope, evidence-density rule, advisory-only-pitfalls rule, plan decomposition for Phase 1)
- `.planning/phases/01-scaffold-audit/01-{01..11}-SUMMARY.md` — per-plan summaries with the actual amendments applied to PROJECT.md/REQUIREMENTS.md/REPORT.md sections

### Pitfalls and concerns (cited as guards under STR-04)
- `.planning/research/PITFALLS.md` — 14 pitfalls; current project rules at top, *Pending Owner Review* section (8, 9, 12, 13, 14 still advisory-only per D-11; 10 walked and reframed in D-31; 11 rejected in D-30)
- `.planning/codebase/CONCERNS.md` — code-level concerns; AUD-XX Phase 1 entries cite by name. STR-04 may cite CONCERNS.md entry name + D-NN as a complementary route per D-32

### Source code anchors (for re-runnable scan / hashing / writer-freeze claims)
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:368-394` — re-runnable idempotent scan: `(drive, path) + size + mtime` guard at `:369-394`. Future code must preserve this idempotency per D-31 rule 5.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/CRUDDAOImpHib.java:30-209` — `batch=true` escape hatch on every CRUD method; D-31 rule 3 requires import path uses it
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediaGeneralDAOImplHib.java:46-232` — `loadDirectoryVersions` and friends; verified per-MediaDirectory scope (not library-wide), reframing AUD-06 #5 per D-31
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:90-107` — `bufferSize = Integer.MAX_VALUE` single-piece branch; reframing AUD-06 #8 per D-31 (memory-waste, not OOM blocker)

</canonical_refs>

<decisions>
## Implementation Decisions

### Pitfall-citation policy (STR-04 resolution)

- **D-30 (Pitfall 11 — Rejected):** The multi-drive "two-phase independent-drive verification before dedup" framing does not apply to this project. Library data is aggregated locally from all source devices; there is no separate-backup-drive workflow whose copies need to be re-hashed before trusting them as a backup. Bit-rot detection over time is not a Phase-2 strategy ordering anchor — it would be a v2 / EXEC-* internal sequencing concern (re-verify pass before dedup), and EXEC-06 dedup is itself out of M1 scope. STR-04 does **not** cite Pitfall 11.
- **D-31 (Pitfall 10 — Reframed and accepted):** Original AUD-06 framing carried the researcher's recommendation list too uncritically. Verified against the actual code, the surviving rules are:
  1. **EAGER → LAZY + JOIN FETCH** on `MediaFileVersion` / `MediaFileInstance` / `MediaFile` hot paths before any library-wide scan (existing entity annotations confirmed real)
  2. **Hibernate DEBUG/TRACE logging turned down** for scan runs (`src/main/resources/log4j2.xml:22-40`)
  3. **Transactional-boundary discipline:** EM released before file I/O; `batch=true` reserved for clusters of DB calls only; **never bracket a hash computation inside a `batch=true` window**. Replaces the original "raise `c3p0.unreturnedConnectionTimeout` to 60 s" recommendation — that was a symptom-fix; the root cause is holding a connection during filesystem I/O.
  4. **Pre-scan 1 % sample dry-run** to measure rate before committing to a multi-day scan
  5. **Idempotent re-runnable scan:** preserve the existing `(drive, path) + size + mtime` guard at `MediaFileInstanceService.java:369-394`. Re-walk all folders every run (catches new/changed files via mtime/size delta); existing DB-presence check makes already-imported untouched files a fast skip. **Future scan/import code must not break this idempotency by replacing it with a literal checkpoint-file or a 'I scanned this folder already, skip it' shortcut.** No literal checkpoint capability needed.

  Demoted from blocker / rejected:
  - `CRUDDAOImpHib` per-call commit → escape hatch already exists; rule is "import path uses `batch=true`"
  - `loadDirectoryVersions` O(n²) → **rejected** (verified per-MediaDirectory scope at `MediaGeneralDAOImplHib.java:120`; not library-wide; bounded by realistic copy counts)
  - `reOrganizeFilesInSubFolders` heap → footnote (body commented out at `:235-296`; scoped to user-selected subtree, not library)
  - `TIFFHash` 2 GB allocation → memory-waste footnote (no real-world RAW reaches 2 GB pixel matrix; ~50–100 MP cameras allocate ~88–175 MB at most)
  - `c3p0.unreturnedConnectionTimeout=2 s` → subsumed by rule 3 (transactional-boundary discipline fixes the root cause)

- **D-32 (STR-04 citation policy):** Pitfall 10 (as reframed in D-31) is the sole sequencing-anchor citation Phase 2 Strategy uses. Pitfalls 8, 9, 12, 13, 14 remain advisory-only per Phase-1 D-11 — must NOT be cited as locked guards in REPORT.md. Where a recommendation has no walked-pitfall guard, it cites a CONCERNS.md entry name + a Phase-1 D-NN decision as the guard reference instead. Pitfall 5 (DB-only single-point-of-failure) is locked but its closure is `GOV-*` deferred per D-24/D-25 — Phase 2 Strategy may name it once but does not gate any M1 work on it.

- **D-33 (AUD-06 reconciliation):** Phase 2 Strategy opens with a **"Pitfall 10 / AUD-06 Reassessment"** subsection that explicitly lists what was upgraded / demoted / rejected from Phase 1's AUD-06 framing, with rationale. AUD-06 in REPORT.md stays as historical Phase-1 finding; D-26's append-only contract is preserved. Reader sees both views.

### Strategy section structure

- **D-34 (Section organization — by phase-category):** Strategy section's top-level subsections are the 7 STR-03 categories — `scale-prep`, `hashing`, `integrity`, `classification`, `lineage`, `UI`, `dedup` — in dependency order. Each category subsection contains the recommendations whose tag is that category, ordered by intra-category dependency. The category-level structure is what STR-02's "explicit dependency arrows" anchor on; intra-category ordering is annotation-level. Recommendations whose closure is entirely v2 (EXEC-* / GOV-*) are listed inside their natural category but tagged `[v2]` and explicitly noted as future-milestone.

- **D-35 (Per-recommendation density — mini-plan with effort tier and risk):** Each recommendation contains:
  - **Title** — concrete closure action (e.g., "Add `invalid_reason` ENUM column"), not a restatement of the gap
  - **Closure direction** — what the action does in plain language
  - **Implementation hints** — 2-3 bullets naming key files, approach choices, or sequencing constraints
  - **Closes** — explicit anchor to Phase 1 finding(s): `AUD-XX Missing → <bullet>` or `AUD-XX Broken → <bullet>`
  - **Category tag** — one of {scale-prep, hashing, integrity, classification, lineage, UI, dedup} per STR-03; may be tagged `[v2]` for explicitly-deferred items
  - **Guard citation** — `Pitfall 10` (per D-31, the only walked pitfall available as a sequencing anchor) OR `D-NN + CONCERNS.md § <entry>` per D-32
  - **Effort tier** — `S` (single-file or single SQL migration), `M` (multi-file refactor or new service component, requires test coverage updates), `L` (architectural change touching multiple subsystems)
  - **Risk** — 1 sentence on the failure mode if the recommendation is implemented carelessly (e.g., "existing `invalid=1` rows backfill to `invalid_reason='manual'` if not migrated explicitly, losing prior fault-source distinctions")
  - **Depends on** (optional) — anchors to other recommendations by category + title; only when dependency is non-obvious from category ordering

  Estimated final density: ~15-20 lines per recommendation. With ~30 gaps surfaced by Phase 1 audits, the Strategy section is ~450-600 lines plus per-category intros. REPORT.md final size estimate: ~1,000-1,200 lines.

### Phase ordering notation (Claude default — owner review cue in PLAN.md)

- **D-36:** Top of Strategy section opens with an ordered phase-category arrow line:

  ```
  scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]
  ```

  Each category subsection opens with a 1-line "**Depends on:** <upstream category> | **Unblocks:** <downstream category>" prose line. Each individual recommendation inside a category may carry a `Depends on:` field referencing prior recs by `<category> § <title>` when the dependency is non-obvious. No Mermaid (REPORT.md is plain markdown; ASCII arrows + prose match Phase 1's evidence-density convention per D-28).

  **Owner-review cue in PLAN.md:** Owner may prefer (a) a Mermaid diagram block at top, (b) a numbered list with prose deps instead of arrows, or (c) roadmap-ready format with concrete proposed phase numbers (M2.1, M2.2, …) inline next to each category. Default chosen: ASCII-arrow line + per-category prose deps, because it fits Phase 1's plain-markdown convention and doesn't pre-commit to specific M2 phase numbering before owner reviews the strategy.

### Executive Summary depth (Claude default — owner review cue in PLAN.md)

- **D-37:** Executive Summary uses a section-by-section breakdown matching the four ROADMAP questions in order:

  - **(a) Baseline end-state** — ~1 paragraph (5-10 lines): the trustworthy-baseline-backup goal in concrete terms (every file classified at minimum to bin Original/Descendent/Invalid/Unknown; every Original identifiable byte-for-byte; classification has a recorded human decision audit trail; Invalid lineage propagated per D-17 so rehoming is possible)
  - **(b) What existing code already provides** — ~1 paragraph (10-15 lines): condenses the AUD-XX Present catalogs into a single narrative — three-hash pipeline (`fullHash`/`mediaHash` persisted; `exifHash` computed but not persisted), 4-bin schema capacity intact, EXIF read+write paths live, folder-level Set-as-Parent fully wired, JPEG integrity check exists, Collision tree surfaces directories
  - **(c) What is missing or broken** — ~1 paragraph (10-15 lines): condenses AUD-XX Missing/Broken catalogs — `exifHash` persistence column, `invalid_reason`/`invalid_note` columns, `MediaFileVersion.equals` only compares filehash+size (collision risk), no `ClassificationLock`/`WriterFreeze`, FileSummaryDTO context-menu handlers stub, integrity-check not wired to invalid flag, `TIFFHash` MakerNote false-Invalid bug at `:224-225`. Plus the entity-vs-DB unique-key drift on Image (`(odid, type)` vs `(odid, type, valid)`).
  - **(d) Shortest ordered path** — ~1 paragraph (5-10 lines): forward-references the Strategy section's category sequence (`scale-prep → hashing → integrity → classification → lineage → UI`) with one-sentence-per-category rationale; concludes that dedup (EXEC-06) is v2 and depends on classification + lineage closure.

  **RPT-02 self-containment** is satisfied by inlining the necessary context from Phase 1 audits *into the Exec Summary itself* — readers do not have to scroll to AUD-XX subsections to follow the argument. D-26 (don't edit Phase 1's content) is honored because the inlining happens above the Phase-2-Exec-Summary marker.

  **Owner-review cue in PLAN.md:** Owner may prefer (a) terser one-paragraph-total Exec Summary, (b) denser per-question breakdown with bullet lists instead of prose, or (c) a leading TL;DR sentence before the four questions.

### Open Questions update (Claude default — owner review cue in PLAN.md)

- **D-38:** The 8 numbered Open Questions populated by Phase 1 (one resolved, four owner-decision, one deferred per D-11, two future-milestone) stay verbatim. Phase 2 appends a new subsection at the **end** of the Open Questions section titled **"Future-Milestone Categories (out of scope for Milestone 1)"** — names DATA-* / EXEC-* / GOV-* as v2 categories per ROADMAP success criterion #5, with one-sentence-per-category framing. No new numbered Open Questions are added by Phase 2 unless the strategy work surfaces a genuinely new owner-decision item.

  **Owner-review cue in PLAN.md:** Owner may prefer (a) restructuring the existing 8 items into status buckets (Resolved / Owner-decision / Deferred / Future-milestone), (b) adding new Phase-2-discovered owner-decision items to the numbered list, or (c) splitting the v2 framing into a separate "Future Milestones" top-level section after Open Questions. Default chosen: append-only, preserves Phase 1's numbering, satisfies the criterion minimally.

### Plan decomposition (Claude default — owner review cue in PLAN.md)

- **D-39:** **3 plans across 2 waves.**

  - **Wave 1 (1 plan, sequential before Wave 2):**
    - **Plan 02-01: Executive Summary + AUD-06 Reassessment subsection** — writes the Exec Summary above the top marker; writes the "Pitfall 10 / AUD-06 Reassessment" subsection that opens the Strategy section (placed below the bottom marker but is the first thing in Strategy). This plan must complete first because the Strategy categories (Wave 2) reference the Reassessment subsection's verdicts.
  - **Wave 2 (2 parallel plans, append-only below the strategy marker):**
    - **Plan 02-02: Strategy categories — scale-prep / hashing / integrity / lineage** — appends 4 category subsections.
    - **Plan 02-03: Strategy categories — classification / UI / dedup + Open Questions update** — appends 3 category subsections, then appends the v2-framing subsection inside Open Questions section (note: Open Questions section is above the strategy marker, but appending a subsection at its end does not violate D-26 because Phase 1's 8 numbered items remain untouched and the marker stays as the boundary for Phase-2 *new* sections; the Open Questions section is owned by Phase 2 STR-05 already).

  Discipline: Wave-2 plans append-only inside their assigned subsection ranges; no overlapping line ranges; no merge conflicts.

  **Owner-review cue in PLAN.md:** Owner may prefer (a) **2 plans** — Plan 02-01 = Exec Summary alone, Plan 02-02 = entire Strategy + Open Questions update + AUD-06 Reassessment, all in one wave; (b) **1 plan** — single comprehensive plan, no parallelism; (c) **finer split per category** — 7+ plans, one per STR-03 category. Default chosen: 3 plans × 2 waves matches Phase 1's pattern, gives ~15-25 minutes of parallel work in Wave 2, keeps the AUD-06 Reassessment writing colocated with Exec Summary (both are interpretive synthesis).

</decisions>

<code_context>
## Existing Code Insights

### Reusable Assets
- **Re-runnable idempotent scan** is already implemented in `MediaFileInstanceService.java:369-394` — `(drive, path) + size + mtime` guard short-circuits the hash recompute. No new resumable-checkpoint code needed (per D-31 rule 5).
- **`batch=true` escape hatch** exists on every `CRUDDAOImpHib` CRUD method (`:30-209`). Strategy recommendation for D-31 rule 3 is "import path uses it" — no framework changes needed.
- **`MediaGeneralDAOImplHib.loadDirectoryVersions`** is per-MediaDirectory (`:120` `WHERE mf.media_directory_id = (:id)`); the 3-pass nested loops at `:180-228` are bounded by versions in one MediaDirectory, not the library. AUD-06 #5 reframed accordingly.
- **`PHASE-2-EXEC-SUMMARY-INSERTION-POINT`** and **`PHASE-2-STRATEGY-INSERTION-POINT`** markers are already in REPORT.md per D-26 — Phase 2 plans append above/below these markers and do NOT touch Phase 1's content.

### Established Patterns
- Phase 1's evidence-density convention (D-28): `path:line` + one-line summary by default, 2-5 line code excerpts only when behaviour cannot be summarised in one line. Phase 2 Strategy recommendations follow the same convention for "implementation hints" — 2-3 hints, citation-first.
- Phase 1's wave pattern (D-29): 1 scaffold plan + N parallelisable append-only plans. Phase 2's D-39 mirrors this: 1 leading plan (Exec Summary + AUD-06 Reassessment) + 2 parallel append-only plans.
- Citations form: `src/main/java/.../File.java:NN` with `UI/Contoller/` typo preserved per CONVENTIONS.md.

### Integration Points
- Strategy recommendations targeting v2/EXEC-* or GOV-* don't change M1 source code; they enumerate the closure action for the future-milestone Strategy section, tagged `[v2]`. No code changes ship from Phase 2.
- Several recommendations (e.g., `invalid_reason` migration, `exifHash` persistence column) imply downstream M2 phases will modify `src/main/resources/SQL/<date>-...sql` and `src/main/resources/META-INF/persistence.xml` (per D-21, D-25); Phase 2 names these but does not write them.

</code_context>

<specifics>
## Specific Ideas

- **AUD-06 Reassessment subsection format** — explicit table or table-like list inside the Reassessment subsection: `Item | Original AUD-06 framing | After verification | Verdict (Upgrade / Demote / Reject)`. Each row cites the verifying source code anchor that drove the demotion/rejection. This is the audit trail for D-31 — readers can independently re-verify each demotion against the cited code.
- **Effort-tier discipline check** — when assigning S/M/L, agent should sanity-check against PROJECT.md's "no broad refactors / single-developer / incremental shippable value" stance. Any L-tier recommendation that's not a v2 deferral needs a "why this is M1-scope despite L tier" justification line.
- **Risk-note discipline check** — risk note must be specific to *this* recommendation's failure mode, not a generic "could go wrong if not done carefully". Bad: "Migration could fail." Good: "Existing rows with `invalid=1` get NULL `invalid_reason` and lose their fault-source provenance — backfill must set `invalid_reason='manual'` for pre-migration `invalid=1` rows."

</specifics>

<deferred>
## Deferred Ideas

- **Bit-rot detection over time on locally-aggregated drives** — out of M1 scope per D-30; lives inside v2 EXEC-05 internal sequencing if/when implemented. Not a Phase-2-Strategy ordering anchor.
- **Two-phase independent-drive verification before dedup (Pitfall 11 framing)** — rejected per D-30; does not apply to this project's single-substrate aggregated-locally model.
- **Mermaid dependency diagram in Strategy** — Owner may opt for it later (D-36 owner-review cue); default is ASCII-arrow line + per-category prose to match Phase 1's plain-markdown evidence-density convention.
- **Pitfalls 8, 9, 12, 13, 14 walkthrough** — still in *Pending Owner Review* per D-11; Phase 2 does not walk them. Owner may resume the walkthrough whenever convenient. Phase 2 Strategy treats them as advisory-only (no STR-04 citation).

</deferred>

<open_threads>
## Open Threads — Status at Discussion Close

### Walked areas (closed)

- [x] **Pitfall-citation policy for STR-04** — D-30 (Pitfall 11 rejected), D-31 (Pitfall 10 reframed), D-32 (STR-04 citation policy resolved), D-33 (AUD-06 reconciliation via Reassessment subsection). Sealed 2026-04-25.
- [x] **Strategy structure & recommendation depth** — D-34 (by phase-category), D-35 (mini-plan with S/M/L effort tier and 1-sentence risk note). Sealed 2026-04-25.

### Defaulted areas (Claude defaults — owner review cues in PLAN.md)

- [ ] **Phase ordering notation** — D-36 (ASCII arrows + per-category prose deps; no Mermaid). Owner may override during plan review.
- [ ] **Executive Summary depth + RPT-02 self-containment** — D-37 (section-by-section ~1 paragraph per ROADMAP question; inline AUD-XX context for self-containment). Owner may override.
- [ ] **Open Questions update** — D-38 (append-only v2-categories subsection; preserve Phase 1's 8 numbered items verbatim). Owner may override.
- [ ] **Plan decomposition** — D-39 (3 plans × 2 waves: Plan 02-01 Exec Summary + AUD-06 Reassessment; Plan 02-02 + 02-03 parallel category subsections). Owner may override.

### Phase-1 carry-forward (still in effect)

- [x] **D-11 advisory-only-pitfalls rule** — narrowed by D-32: Pitfall 10 (per D-31) is now a walked rule citable as guard. Pitfalls 8, 9, 11 (rejected per D-30), 12, 13, 14 remain non-citable.
- [x] **D-26 append-only contract** — Phase 2 honours; AUD-06 Reassessment is an additive subsection inside Strategy (D-33), not an in-place edit.
- [x] **D-28 evidence-density convention** — Phase 2 Strategy recommendations follow the same `path:line` citation-first pattern.

</open_threads>

---

*Phase: 02-synthesise-strategise*
*Discussion closed 2026-04-25 — ready for planning*
