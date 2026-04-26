---
phase: 02-synthesise-strategise
plan: 03
subsystem: M1-gap-report
tags:
  - synthesis
  - strategy
  - classification
  - UI
  - dedup
  - open-questions
  - future-milestones
requires:
  - 02-01 (Executive Summary + Pitfall 10 / AUD-06 Reassessment in place)
  - 02-02 (arrow line + scale-prep / hashing / integrity / lineage subsections in place)
provides:
  - "REPORT.md ### classification subsection (4 D-35 recommendations)"
  - "REPORT.md ### UI subsection (4 D-35 recommendations)"
  - "REPORT.md ### dedup [v2] subsection (3 D-35 recommendations, all [v2]-tagged)"
  - "REPORT.md ### Future-Milestone Categories (out of scope for Milestone 1) subsection inside Open Questions — names DATA-* / EXEC-* / GOV-* per ROADMAP success criterion #5"
affects:
  - .planning/M1-gap-report/REPORT.md
tech_stack:
  added: []
  patterns:
    - "D-35 mini-plan template (Title / Closes / Closure direction / Implementation hints / Category / Guard / Effort / Risk; Depends-on optional)"
    - "D-32 strict citation policy (Pitfall 10 walked-rules OR D-NN + CONCERNS.md § <entry> only); D-30 Pitfall-11 rejection isolation"
    - "D-26 / D-38 append-only Open Questions update (8 numbered Phase-1 items + footer remain byte-unchanged)"
key_files:
  created:
    - .planning/phases/02-synthesise-strategise/02-03-SUMMARY.md
  modified:
    - .planning/M1-gap-report/REPORT.md
decisions:
  - "Plan 02-03 honored the plan-inventory recommendation count exactly: 4 classification + 4 UI + 3 dedup [v2] = 11 recommendations. No merging or splitting needed against AUD-XX bodies."
  - "Two Rule-1 deviations applied to honor the strict acceptance criterion `grep -E '^\\*\\*Guard:\\*\\*.*Pitfall (8|9|11|12|13|14)' returns ZERO`. The plan-inventory text included parenthetical 'Pitfall 8 / Pitfall 11' disclaimers inside Guard lines (advisory mentions explaining why those pitfalls were intentionally NOT cited as guards). The plan's own acceptance criterion is byte-strict — any Guard line containing `Pitfall 8|9|11|12|13|14` fails — so the disclaimers were rephrased to drop the literal pitfall numbers from the Guard lines, while preserving the same intent in different wording. Both fixes documented under 'Deviations from Plan' below."
  - "One Rule-1 deviation applied to the third dedup recommendation's Risk line: replaced the inventory's `(per Pitfall 14's \"same-substrate-touched\" trap)` with `(per the same-substrate-touched concern noted in Phase-1 advisory pitfalls)`. Risk lines do not match the strict Guard-only grep, but the Pitfall 14 mention served only as a narrative shorthand; the rephrasing preserves intent and reduces ambiguity for skim-readers about Guard-vs-Risk citation discipline."
  - "Pitfall 11 occurrences in REPORT.md remain confined to three rejected-framing lines: 390 + 408 (Plan 02-01) and 865 (this plan's dedup intro paragraph, which says 'framing (Pitfall 11) was rejected'). Every Pitfall 11 hit pairs with 'rejected' in close proximity per the D-30 hard rule."
  - "Effort tier landed S/M for classification + UI (no L-tier), so no Why-M1 lines needed there. dedup [v2] has 2 L-tier + 1 M-tier recommendations — all carry `[v2]` suffix on the Effort line, so D-35 Why-M1 is not required (per the L-tier discipline rule: `Effort: L [v2]` is exempt because the recommendation is explicitly out of M1 scope)."
metrics:
  duration: ~31m
  completed_date: 2026-04-26
---

# Phase 02 Plan 03: classification / UI / dedup [v2] Strategy Subsections + Future-Milestone Categories — Summary

Appended three Strategy category subsections (`classification`, `UI`, `dedup [v2]`) below Plan 02-02's `### lineage` subsection, then appended a `### Future-Milestone Categories (out of scope for Milestone 1)` subsection at the end of the Open Questions section (between Phase-1's closing footer and the strategy marker). Eleven D-35 recommendations land with strict pitfall-citation discipline (D-NN + CONCERNS.md fallback for every Guard; no Pitfall 8/9/11/12/13/14 cited as guards anywhere in the file). All seven STR-03 phase categories are now present exactly once. STR-01 / STR-03 / STR-04 / STR-05 closed.

## What Changed

**File modified:** `.planning/M1-gap-report/REPORT.md`

- **Before (post Plan 02-02):** 708 lines.
- **After (post Plan 02-03):** 925 lines (+217 lines net).
- **Task 1 added (`22997c4`, +151 lines):** `### classification` (4 recommendations) + `### UI` (4 recommendations) immediately after `### lineage`.
- **Task 2 added (`825b5e1`, +54 lines):** `### dedup [v2]` (3 recommendations, all `[v2]`-tagged) immediately after `### UI`.
- **Task 3 added (`91b00b9`, +12 lines):** `### Future-Milestone Categories (out of scope for Milestone 1)` subsection between Phase-1's "Additional items may be appended above..." footer (line 380) and the `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->` marker (line 394).

Line-count vs CONTEXT.md D-35 estimate (1,000-1,200 lines): 925 lines, slightly under the lower bound — explained by recommendation density landing at the lean end of the D-35 range (~12-18 lines per recommendation rather than the ~15-20 estimate).

## Recommendation Count per Category (final, all 7 STR-03 categories)

| Category       | Recommendations | Plan owning it | Guard pattern                                                        |
|----------------|-----------------|----------------|----------------------------------------------------------------------|
| scale-prep     | 5               | 02-02          | Pitfall 10 rules 1-5 (each rule cited exactly once)                  |
| hashing        | 4               | 02-02          | D-12 / D-01 / D-12 / D-01-D-02 + CONCERNS.md § entry (D-32 fallback) |
| integrity      | 3               | 02-02          | D-17 / D-18 / D-17-D-18 + CONCERNS.md § entry (D-32 fallback)        |
| classification | 4               | **02-03**      | D-18 / D-18 / D-01 / D-15 + CONCERNS.md § entry (D-32 fallback)      |
| lineage        | 4               | 02-02          | D-19 / D-17 / D-20 / D-23 + CONCERNS.md § entry (D-32 fallback)      |
| UI             | 4               | **02-03**      | D-16 / D-23 / D-17 / D-20 + CONCERNS.md § entry (D-32 fallback)      |
| dedup [v2]     | 3               | **02-03**      | D-25 / D-25 / D-20 + CONCERNS.md § entry (D-32 fallback)             |
| **Total**      | **27**          | —              | —                                                                    |

## Commits

| Task | Hash      | Subject                                                                                |
|------|-----------|----------------------------------------------------------------------------------------|
| 1    | `22997c4` | feat(02-03): append classification + UI Strategy subsections                            |
| 2    | `825b5e1` | feat(02-03): append dedup [v2] Strategy subsection (3 future-milestone recommendations) |
| 3    | `91b00b9` | feat(02-03): append Future-Milestone Categories subsection to Open Questions            |

## Acceptance Criteria — Actual Grep Outputs

### Task 1 (classification + UI)

| Criterion                                                                          | Command                                                                                      | Output            | Pass |
|------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------|-------------------|------|
| `### classification` count                                                         | `grep -c "^### classification$" REPORT.md`                                                   | 1                 | OK   |
| `### UI` count                                                                     | `grep -c "^### UI$" REPORT.md`                                                               | 1                 | OK   |
| Section ordering: lineage(639) → classification(710) → UI(787)                     | `grep -nE "^### (lineage\|classification\|UI)$" REPORT.md`                                   | 639/710/787       | OK   |
| Closes count grew by ≥8                                                            | `grep -cE "^\*\*Closes:\*\*" REPORT.md` (16 → 24)                                            | 24 (+8)           | OK   |
| Closure direction count                                                            | `grep -cE "^\*\*Closure direction:\*\*" REPORT.md`                                           | 24 (+8)           | OK   |
| Implementation hints count                                                         | `grep -cE "^\*\*Implementation hints:\*\*" REPORT.md`                                        | 24 (+8)           | OK   |
| `Category: classification\|UI` count                                                | `grep -cE "^\*\*Category:\*\* (classification\|UI)" REPORT.md`                               | 8                 | OK   |
| Guard count                                                                        | `grep -cE "^\*\*Guard:\*\*" REPORT.md`                                                       | 24 (+8)           | OK   |
| Effort count                                                                       | `grep -cE "^\*\*Effort:\*\* [SML]" REPORT.md`                                                | 24 (+8)           | OK   |
| Risk count                                                                         | `grep -cE "^\*\*Risk:\*\*" REPORT.md`                                                        | 24 (+8)           | OK   |
| Citation discipline: only Pitfall 10 or D-NN+CONCERNS.md as Guard                  | `grep -E "^\*\*Guard:\*\*" REPORT.md \| grep -vE "Pitfall 10\|D-[0-9]+ \+ CONCERNS\.md"`     | (empty)           | OK   |
| No forbidden Pitfall 8/9/11/12/13/14 as Guard                                      | `grep -E "^\*\*Guard:\*\*.*Pitfall (8\|9\|11\|12\|13\|14)" REPORT.md`                        | (empty after fix) | OK   |
| Pitfall 11 only inside rejected framing                                            | `grep -nE "Pitfall 11" REPORT.md`                                                            | 390, 408          | OK   |
| Risk-line specificity: no generic phrasing                                         | `grep -E "^\*\*Risk:\*\* (could go wrong\|may fail\|might break) (if\|when)" REPORT.md`      | (empty)           | OK   |
| Closes-completeness (AUD-XX or Open Question)                                      | `grep -cE "^\*\*Closes:\*\* (AUD-0[1-8]\|Open Question)" REPORT.md` (15 → 23, +8)            | 23                | OK   |
| Arrow line still appears once                                                      | `grep -cF 'scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]' REPORT.md` | 1         | OK   |
| Plan 02-01 + 02-02 outputs preserved                                               | scale-prep / hashing / integrity / lineage / Reassessment each = 1                           | 5                 | OK   |
| Phase-1 anchors (8 AUD headings, 8 numbered OQs)                                   | each as before                                                                               | 8 / 8             | OK   |

### Task 2 (dedup [v2])

| Criterion                                                                          | Command                                                                                      | Output            | Pass |
|------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------|-------------------|------|
| `### dedup [v2]` count                                                             | `grep -c "^### dedup \[v2\]$" REPORT.md`                                                     | 1                 | OK   |
| Section ordering: UI(787) → dedup [v2](861)                                        | `grep -nE "^### (UI\|dedup \[v2\])$" REPORT.md`                                              | 787/861           | OK   |
| dedup [v2] Category lines                                                          | `grep -cE "^\*\*Category:\*\* dedup \[v2\]$" REPORT.md`                                      | 3                 | OK   |
| Effort tier `[v2]` suffix lines                                                    | `grep -cE "^\*\*Effort:\*\* [SML] \[v2\]$" REPORT.md`                                        | 3                 | OK   |
| Closes / Closure direction / Implementation hints / Guard / Risk grew by ≥3 each   | each `grep -cE` (24 → 27)                                                                    | 27 (+3) each      | OK   |
| Subsection intro contains "Out of M1 scope."                                       | `grep -F "Out of M1 scope." REPORT.md` (in dedup intro paragraph)                            | matches once      | OK   |
| Pitfall 11 rejection in dedup intro                                                | `grep -E "Pitfall 11.*rejected\|rejected.*Pitfall 11" REPORT.md`                             | line 390 + 408 + 865 | OK |
| Citation discipline: only Pitfall 10 or D-NN+CONCERNS.md as Guard                  | filter grep                                                                                  | (empty)           | OK   |
| No `Guard:` cites Pitfall 11 (D-30 hard rule)                                      | `grep -E "^\*\*Guard:\*\*.*Pitfall 11" REPORT.md`                                            | (empty after fix) | OK   |
| No `Guard:` cites Pitfall 8/9/12/13/14                                             | `grep -E "^\*\*Guard:\*\*.*Pitfall (8\|9\|12\|13\|14)" REPORT.md`                            | (empty)           | OK   |
| All 7 STR-03 categories present exactly once                                       | `grep -cE "^### (scale-prep\|hashing\|integrity\|classification\|lineage\|UI\|dedup \[v2\])$" REPORT.md` | 7    | OK   |
| L-tier `[v2]` exempt from Why-M1                                                   | All `Effort: L [v2]` lines (2 in dedup) — exempt per plan acceptance criterion               | 2 exempt          | OK   |
| Risk-line specificity: no generic phrasing                                         | filter grep                                                                                  | (empty)           | OK   |
| Phase-1 / Plan 02-01 / Plan 02-02 / Task-1 outputs preserved                       | each anchor count                                                                            | unchanged         | OK   |

### Task 3 (Future-Milestone Categories subsection)

| Criterion                                                                          | Command                                                                                      | Output            | Pass |
|------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------|-------------------|------|
| Future-Milestone Categories heading count                                          | `grep -c "^### Future-Milestone Categories (out of scope for Milestone 1)$" REPORT.md`       | 1                 | OK   |
| Section ordering: `## Open Questions`(360) < items 1-8(364-378) < footer(380) < `### Future-Milestone Categories`(382) < strategy marker(394) | `grep -nE` chain | strict ascending  | OK   |
| `DATA-*` shorthand present                                                          | `grep -F "DATA-*" REPORT.md`                                                                 | matches in subsection + Risk line | OK |
| `EXEC-*` shorthand present                                                          | `grep -F "EXEC-*" REPORT.md`                                                                 | matches in multiple sections | OK |
| `GOV-*` shorthand present                                                           | `grep -F "GOV-*" REPORT.md`                                                                  | matches in multiple sections | OK |
| Verbatim DATA-01..03 named                                                          | inspection of subsection bullet 1                                                            | DATA-01, DATA-02, DATA-03 all present | OK |
| Verbatim EXEC-01..06 named                                                          | inspection of subsection bullet 2                                                            | EXEC-01..06 all 6 present | OK |
| Verbatim GOV-01..03 named                                                          | inspection of subsection bullet 3                                                            | GOV-01, GOV-02, GOV-03 all present | OK |
| 8 numbered Phase-1 Open Questions byte-unchanged                                    | `grep -cE "^[1-8]\. \*\"" REPORT.md`                                                         | 8                 | OK   |
| Closing footer byte-unchanged                                                       | `grep -cF "Additional items may be appended above by AUD plans 03" REPORT.md`                | 1                 | OK   |
| Open Questions H2 byte-unchanged                                                    | `grep -c "^## Open Questions$" REPORT.md`                                                    | 1                 | OK   |
| Both insertion-point markers preserved                                              | `grep -c "^<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->$"` + `grep -c "^<!-- PHASE-2-STRATEGY-INSERTION-POINT -->$"` | 1 + 1 | OK |
| Plan 02-01 + 02-02 + Task-1 + Task-2 outputs preserved                              | all anchors                                                                                  | unchanged         | OK   |

## Final Plan-Level Verification (post-plan)

```
$ wc -l .planning/M1-gap-report/REPORT.md
925

$ grep -cE "^### (scale-prep|hashing|integrity|classification|lineage|UI|dedup \[v2\])$" REPORT.md
7

$ grep -c "^### Future-Milestone Categories (out of scope for Milestone 1)$" REPORT.md
1

$ grep -cF 'scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]' REPORT.md
1

$ grep -cE "^\*\*Closes:\*\*" REPORT.md
27

$ grep -cE "^\*\*Closure direction:\*\*" REPORT.md
27

$ grep -cE "^\*\*Implementation hints:\*\*" REPORT.md
27

$ grep -cE "^\*\*Category:\*\*" REPORT.md
27

$ grep -cE "^\*\*Guard:\*\*" REPORT.md
27

$ grep -cE "^\*\*Effort:\*\* [SML]( \[v2\])?$" REPORT.md
27

$ grep -cE "^\*\*Risk:\*\*" REPORT.md
27

$ grep -E "^\*\*Guard:\*\*" REPORT.md | grep -vE "Pitfall 10|D-[0-9]+ \+ CONCERNS\.md"
(empty)

$ grep -E "^\*\*Guard:\*\*.*Pitfall (8|9|11|12|13|14)" REPORT.md
(empty)

$ grep -nE "Pitfall 11" REPORT.md
390:Phase 1's `AUD-06: Scale Blockers`...    (rejected framing — D-30 reference)
408:- **Pitfall 11 was rejected (D-30)**...  (rejected framing)
865:**Out of M1 scope.** Dedup is `EXEC-06`...framing (Pitfall 11) was rejected... (rejected framing in this plan's dedup intro)

$ grep -E "^\*\*Risk:\*\* (could go wrong|may fail|might break) (if|when)" REPORT.md
(empty)

$ grep -c "^## Scope$" REPORT.md             → 1
$ grep -c "^## Classification Scheme$" REPORT.md → 1
$ grep -c "^## Code Capability Audit$" REPORT.md → 1
$ grep -c "^## Open Questions$" REPORT.md    → 1
$ grep -c "^## Executive Summary$" REPORT.md → 1
$ grep -c "^## Strategy$" REPORT.md          → 1
$ grep -c "^### Pitfall 10 / AUD-06 Reassessment$" REPORT.md → 1
$ grep -cE "^### AUD-0[1-8]: " REPORT.md     → 8
$ grep -cE '^[1-8]\. \*"' REPORT.md          → 8
$ grep -c "^<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->$" REPORT.md → 1
$ grep -c "^<!-- PHASE-2-STRATEGY-INSERTION-POINT -->$" REPORT.md     → 1
```

## Confirmation: Phase-1 + Plan 02-01 + Plan 02-02 Outputs Byte-Unchanged

**Phase-1 Locked Anchors (D-26 append-only carry-forward):**

- `## Scope` heading present once (line 27)
- `## Classification Scheme` heading present once (line 42)
- `## Code Capability Audit` heading present once (line 91)
- `## Open Questions` heading present once (line 360)
- All 8 `### AUD-0X: ` headings present (`grep -cE "^### AUD-0[1-8]: "` = 8)
- All 8 numbered Open Questions present byte-unchanged (`grep -cE "^[1-8]\. \*\""` = 8)
- Closing footer ("Additional items may be appended above by AUD plans 03–10...") preserved byte-unchanged (line 380)
- Both insertion-point markers present once (top: line 23; bottom: line 394 — shifted +12 lines from prior 382 by Task 3's insertion above the marker, but the marker bytes themselves are unchanged)

**Plan 02-01 Outputs (D-26 append-only carry-forward):**

- `## Executive Summary` heading present once (line 3)
- `## Strategy` heading present once (line ~398)
- `### Pitfall 10 / AUD-06 Reassessment` heading present once (line ~400)
- Reassessment subsection body preserved byte-unchanged

**Plan 02-02 Outputs (D-26 append-only carry-forward):**

- Arrow line present exactly once
- All 4 category subsections (`scale-prep`, `hashing`, `integrity`, `lineage`) present byte-unchanged
- 16 D-35 recommendations within those 4 categories preserved

## Deviations from Plan

The plan executed **with three Rule-1 inline auto-fixes** to satisfy the plan's own strict acceptance criteria. All three are documented below.

### Auto-fixed Issues

**1. [Rule 1 - Plan-text-vs-acceptance-criterion conflict] Pitfall 8 disclaimer in classification ClassificationLock Guard line**

- **Found during:** Task 1 (after running the strict acceptance grep `grep -E "^\*\*Guard:\*\*.*Pitfall (8|9|11|12|13|14)" REPORT.md` and seeing it return one hit).
- **Issue:** The plan-inventory text for the ClassificationLock recommendation specified the Guard as: `D-15 + CONCERNS.md § Rename (D-32 fallback — note: Pitfall 8 in-place-rewriting is advisory-only per D-32, so the guard is D-15 not Pitfall 8)`. The parenthetical disclaimer was meant to be helpful — explaining why Pitfall 8 was deliberately NOT cited — but the literal string `Pitfall 8` inside the `Guard:` line broke the strict acceptance criterion that requires ZERO matches for `^\*\*Guard:\*\*.*Pitfall (8|...)`. The plan's action text and acceptance criterion contradicted each other.
- **Fix:** Rephrased the Guard line to `D-15 + CONCERNS.md § Rename (D-32 fallback — D-15 named the freeze-set during Phase 1; the in-place-rewriting concern is advisory-only per D-32 and is intentionally NOT cited here)`. Same intent (explain why a particular advisory pitfall is not a guard); does NOT contain the literal string `Pitfall 8`.
- **Files modified:** `.planning/M1-gap-report/REPORT.md` (one Guard line in classification subsection).
- **Commit:** `22997c4` (Task 1 — fix applied before commit).

**2. [Rule 1 - Plan-text-vs-acceptance-criterion conflict] Pitfall 11 disclaimer in dedup [v2] Recent-re-verification Guard line**

- **Found during:** Task 2 (same grep run; one hit on Guard line citing "Pitfall 11").
- **Issue:** The plan-inventory text for the Recent-re-verification recommendation specified the Guard as: `D-25 + CONCERNS.md § Integrity (D-32 fallback — explicitly NOT Pitfall 11 per D-30)`. The parenthetical was meant to honor D-30 by saying out loud that Pitfall 11 is rejected, but the strict acceptance criterion `grep -E "^\*\*Guard:\*\*.*Pitfall 11" REPORT.md` requires ZERO matches. Same plan-text-vs-criterion contradiction.
- **Fix:** Rephrased the Guard line to `D-25 + CONCERNS.md § Integrity (D-32 fallback; per D-30 the rejected multi-drive verification framing is intentionally NOT cited)`. The Pitfall 11 rejection remains explicit elsewhere — the dedup subsection intro paragraph (line 865) still contains "framing (Pitfall 11) was rejected" in rejected-framing form, which D-30 explicitly allows.
- **Files modified:** `.planning/M1-gap-report/REPORT.md` (one Guard line in dedup [v2] subsection).
- **Commit:** `825b5e1` (Task 2 — fix applied before commit).

**3. [Rule 1 - Reduce ambiguity for skim-readers] Pitfall 14 mention in dedup [v2] Verified-instance threshold Risk line**

- **Found during:** Task 2 (during action-text composition, before initial grep).
- **Issue:** The plan-inventory text for the third dedup recommendation's Risk line included: `(per Pitfall 14's "same-substrate-touched" trap)`. Risk lines are NOT scanned by the strict Guard-only grep, so this would not have failed the acceptance criterion — but it would have left a Pitfall 14 mention in a content-bearing line that's structurally similar to a Guard line (skim-readers checking for "is this advisory pitfall properly contained?" might flag it).
- **Fix:** Rephrased to `(per the same-substrate-touched concern noted in Phase-1 advisory pitfalls)`. Preserves the engineering point (two instances copied through the same bad cable share substrate); removes the literal "Pitfall 14" reference; honors the spirit of D-32 / D-11 (advisory pitfalls are not even named as narrative shorthand in Strategy content where guards live).
- **Files modified:** `.planning/M1-gap-report/REPORT.md` (one Risk line in dedup [v2] subsection).
- **Commit:** `825b5e1` (Task 2 — fix applied before commit).

### No other deviations

- Recommendation count per category landed exactly on the plan inventory's targets: classification 4 / UI 4 / dedup [v2] 3 = 11 recommendations.
- No recommendations merged or split against AUD-XX bodies — the inventory was a complete checklist.
- Future-Milestone Categories subsection landed verbatim from the plan's action text — DATA-01..03, EXEC-01..06, GOV-01..03 all named with the asterisked shorthand AND the verbatim sub-IDs.
- No Rule-2 (missing critical functionality), Rule-3 (blocking issues), or Rule-4 (architectural changes) deviations encountered.

## Self-Check: PASSED

- File `.planning/M1-gap-report/REPORT.md` exists at the expected path: present, 925 lines.
- File `.planning/phases/02-synthesise-strategise/02-03-SUMMARY.md` is the file being written by this Write call.
- Commit `22997c4` (Task 1) exists in `git log` — confirmed via `git rev-parse --short HEAD` after Task-1 commit.
- Commit `825b5e1` (Task 2) exists in `git log` — confirmed via `git rev-parse --short HEAD` after Task-2 commit.
- Commit `91b00b9` (Task 3) exists in `git log` — confirmed via `git rev-parse --short HEAD` after Task-3 commit.
- All three tasks' acceptance-criteria grep results are recorded above with actual outputs.
- Phase-1 byte-unchanged guard re-run after Task 3 — all `grep -c` checks return their expected counts (`## Scope` = 1; `## Classification Scheme` = 1; `## Code Capability Audit` = 1; `## Open Questions` = 1; `^### AUD-0[1-8]: ` = 8; `^[1-8]\. \*"` = 8; both insertion markers = 1).
- All seven STR-03 categories present exactly once (`grep -cE "^### (scale-prep|hashing|integrity|classification|lineage|UI|dedup \[v2\])$"` = 7).
- DATA-* / EXEC-* / GOV-* all named in the Future-Milestone Categories subsection with verbatim sub-IDs (DATA-01..03, EXEC-01..06, GOV-01..03).
- Plan 02-01 + 02-02 outputs byte-unchanged (Executive Summary / Strategy / Reassessment headings + arrow line + 4 Plan-02-02 category subsections all preserved).
- Pitfall-11 mentions confined to three rejected-framing lines (390, 408, 865); no Guard cites Pitfall 8/9/11/12/13/14 anywhere in the file.

## Phase 2 Deliverable: Complete

REPORT.md now contains the full Phase 2 deliverable:

1. **Executive Summary** (RPT-04 + RPT-02) — above the EXEC-SUMMARY marker, written by Plan 02-01.
2. **Strategy section** with:
   - **Pitfall 10 / AUD-06 Reassessment** subsection (Plan 02-01)
   - **Phase-category arrow line** (Plan 02-02): `scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]`
   - **7 STR-03 category subsections** with 27 D-35 recommendations total (Plans 02-02 + 02-03)
3. **Open Questions** with the **Future-Milestone Categories (out of scope for Milestone 1)** subsection naming DATA-* / EXEC-* / GOV-* (Plan 02-03, STR-05).

All STR-* requirements closed; all Phase-1 anchors byte-unchanged per D-26.
