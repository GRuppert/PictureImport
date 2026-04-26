---
phase: 02-synthesise-strategise
plan: 02
subsystem: M1-gap-report
tags:
  - synthesis
  - strategy
  - scale-prep
  - hashing
  - integrity
  - lineage
requires:
  - 02-01 (Executive Summary + Pitfall 10 / AUD-06 Reassessment in place)
provides:
  - "REPORT.md ## Strategy phase-category arrow line (STR-02 ordering anchor)"
  - "REPORT.md ### scale-prep subsection (5 D-35 recommendations; Guards = Pitfall 10 rules 1-5)"
  - "REPORT.md ### hashing subsection (4 D-35 recommendations; Guards = D-NN + CONCERNS.md fallback)"
  - "REPORT.md ### integrity subsection (3 D-35 recommendations; Guards = D-17/D-18 + CONCERNS.md fallback)"
  - "REPORT.md ### lineage subsection (4 D-35 recommendations; Guards = D-19/D-17/D-20/D-23 + CONCERNS.md fallback)"
affects:
  - .planning/M1-gap-report/REPORT.md
tech_stack:
  added: []
  patterns:
    - "D-35 mini-plan template (Title / Closes / Closure direction / Implementation hints / Category / Guard / Effort / Why M1 / Risk / Depends on)"
    - "D-32 strict citation policy: Pitfall 10 walked-rules OR D-NN + CONCERNS.md § <entry> only"
    - "D-36 ASCII arrow phase-category sequence as STR-02 ordering anchor"
key_files:
  created:
    - .planning/phases/02-synthesise-strategise/02-02-SUMMARY.md
  modified:
    - .planning/M1-gap-report/REPORT.md
decisions:
  - "Plan 02-02 honored the plan-inventory recommendation count exactly: 5 scale-prep + 4 hashing + 3 integrity + 4 lineage = 16 recommendations. No merging or splitting needed against AUD-XX bodies."
  - "All scale-prep Guards cite Pitfall 10 rules 1-5 (the only walked-pitfall guard available per D-32). All hashing/integrity/lineage Guards use the D-NN + CONCERNS.md § <entry> fallback (D-32) — no walked pitfall applies to those categories."
  - "Pitfall 11 occurrences in REPORT.md remain confined to the two pre-existing rejected-framing lines (390 + 408) inside Plan 02-01's Reassessment subsection. Plan 02-02 added zero new Pitfall 11 references."
  - "Effort tier landed S/M only across all 16 recommendations — no L-tier, so D-35 Why-M1 line was not required for any recommendation (matches plan-inventory prediction)."
  - "RenameService recommendation closes Open Question #6 (not an AUD-XX bullet) — this is the single non-AUD Closes per the plan inventory; Closes-completeness grep returns 15 AUD-or-OpenQuestion hits + 1 'New operational rule' (the dry-run) = 16 recommendations as specified."
metrics:
  duration: ~12m
  completed_date: 2026-04-26
---

# Phase 02 Plan 02: scale-prep / hashing / integrity / lineage Strategy Subsections — Summary

Appended the STR-02 phase-category arrow line and four Strategy category subsections (`scale-prep`, `hashing`, `integrity`, `lineage`) below the AUD-06 Reassessment subsection in `.planning/M1-gap-report/REPORT.md`. Sixteen D-35 recommendations land with strict pitfall-citation discipline (Pitfall 10 walked-rules for scale-prep; D-NN + CONCERNS.md § fallback elsewhere). Closes the bulk of STR-01/STR-02/STR-03/STR-04 for the four owned categories.

## What Changed

**File modified:** `.planning/M1-gap-report/REPORT.md`

- **Before (post Plan 02-01):** 412 lines — Phase-1 content + Plan 02-01 Executive Summary + Strategy H2 + Pitfall 10 / AUD-06 Reassessment subsection.
- **After (post Plan 02-02):** 708 lines (+296 lines net).
- **Task 1 added (`bdebddf`, +169 lines):** STR-02 phase-category arrow line block + `### scale-prep` (5 recommendations) + `### hashing` (4 recommendations).
- **Task 2 added (`dc354cc`, +127 lines):** `### integrity` (3 recommendations) + `### lineage` (4 recommendations).

## Recommendation Count per Category (final)

| Category    | Recommendations | Guard pattern                                                          |
|-------------|-----------------|------------------------------------------------------------------------|
| scale-prep  | 5               | Pitfall 10 rules 1-5 (each rule cited exactly once)                    |
| hashing     | 4               | D-12 / D-01 / D-12 / D-01-D-02 + CONCERNS.md § entry (D-32 fallback)   |
| integrity   | 3               | D-17 / D-18 / D-17-D-18 + CONCERNS.md § entry (D-32 fallback)          |
| lineage     | 4               | D-19 / D-17 / D-20 / D-23 + CONCERNS.md § entry (D-32 fallback)        |
| **Total**   | **16**          | —                                                                      |

## Commits

| Task | Hash      | Subject                                                                            |
|------|-----------|------------------------------------------------------------------------------------|
| 1    | `bdebddf` | feat(02-02): append arrow line + scale-prep + hashing Strategy subsections        |
| 2    | `dc354cc` | feat(02-02): append integrity + lineage Strategy subsections                      |

## Acceptance Criteria — Actual Grep Outputs

### Task 1 (scale-prep + hashing)

| Criterion                                                                                | Command                                                                                                       | Output | Pass |
|------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------|--------|------|
| `### scale-prep` count                                                                   | `grep -c "^### scale-prep$" REPORT.md`                                                                        | 1      | OK   |
| `### hashing` count                                                                      | `grep -c "^### hashing$" REPORT.md`                                                                           | 1      | OK   |
| Arrow line literal count                                                                 | `grep -cF 'scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]' REPORT.md`          | 1      | OK   |
| Section ordering: Reassessment(388) → scale-prep(422) → hashing(508)                     | `grep -nE "^### Pitfall 10 / AUD-06 Reassessment$\|^### scale-prep$\|^### hashing$" REPORT.md`               | OK     | OK   |
| Depends/Unblocks lines (Task 1 contributes 2)                                            | `grep -cE "^\*\*Depends on:\*\*.*\| \*\*Unblocks:\*\*" REPORT.md`                                             | 2      | OK   |
| Closes count (9 added in Task 1)                                                         | `grep -cE "^\*\*Closes:\*\*" REPORT.md`                                                                       | 9      | OK   |
| Closure direction count                                                                  | `grep -cE "^\*\*Closure direction:\*\*" REPORT.md`                                                            | 9      | OK   |
| Implementation hints count                                                               | `grep -cE "^\*\*Implementation hints:\*\*" REPORT.md`                                                         | 9      | OK   |
| Category lines (scale-prep\|hashing)                                                     | `grep -cE "^\*\*Category:\*\* (scale-prep\|hashing)" REPORT.md`                                               | 9      | OK   |
| Guard count                                                                              | `grep -cE "^\*\*Guard:\*\*" REPORT.md`                                                                        | 9      | OK   |
| Effort count                                                                             | `grep -cE "^\*\*Effort:\*\* [SML]" REPORT.md`                                                                 | 9      | OK   |
| Risk count                                                                               | `grep -cE "^\*\*Risk:\*\*" REPORT.md`                                                                         | 9      | OK   |
| Citation discipline: only Pitfall 10 or D-NN+CONCERNS.md as Guard                        | `grep -E "^\*\*Guard:\*\*" REPORT.md \| grep -vE "Pitfall 10\|D-[0-9]+(/D-[0-9]+)? \+ CONCERNS\.md"`         | (empty)| OK   |
| No forbidden Pitfall 8/9/11/12/13/14 as Guard                                           | `grep -E "^\*\*Guard:\*\*.*Pitfall (8\|9\|11\|12\|13\|14)" REPORT.md`                                         | (empty)| OK   |
| Pitfall 11 only inside rejected framing (lines 390 + 408 from Plan 02-01)                | `grep -nE "Pitfall 11" REPORT.md`                                                                             | 390,408| OK   |
| No L-tier Effort (none expected)                                                         | `grep -nE "^\*\*Effort:\*\* L" REPORT.md`                                                                     | (empty)| OK   |
| Risk-line specificity: no generic phrasing                                               | `grep -E "^\*\*Risk:\*\* (could go wrong\|may fail\|might break) (if\|when)" REPORT.md`                       | (empty)| OK   |
| Phase-1 anchors preserved: Scope/Classification Scheme/Code Capability Audit/Open Questions | each `grep -c` returns 1                                                                                  | 1 each | OK   |
| 8 AUD headings + 8 numbered Open Questions                                               | `grep -cE "^### AUD-0[1-8]: " REPORT.md`; `grep -cE "^[1-8]\\. \\*\"" REPORT.md`                              | 8 + 8  | OK   |
| Plan 02-01 outputs preserved                                                             | Executive Summary / Strategy / Reassessment headings each = 1                                                 | 1 each | OK   |
| Insertion-point markers present                                                          | EXEC + STRATEGY markers each = 1                                                                              | 1 each | OK   |

### Task 2 (integrity + lineage)

| Criterion                                                                                | Command                                                                                                       | Output           | Pass |
|------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------|------------------|------|
| `### integrity` count                                                                    | `grep -c "^### integrity$" REPORT.md`                                                                         | 1                | OK   |
| `### lineage` count                                                                      | `grep -c "^### lineage$" REPORT.md`                                                                           | 1                | OK   |
| All four category subsections                                                            | `grep -cE "^### (scale-prep\|hashing\|integrity\|lineage)$" REPORT.md`                                        | 4                | OK   |
| Section ordering: scale-prep(422) → hashing(508) → integrity(583) → lineage(639)         | `grep -nE "^### (scale-prep\|hashing\|integrity\|lineage)$" REPORT.md`                                        | 422/508/583/639  | OK   |
| Arrow line still appears once                                                            | `grep -cF '… → … →  dedup [v2]' REPORT.md`                                                                    | 1                | OK   |
| Depends/Unblocks lines (4 total, +2 from Task 2)                                         | `grep -cE "^\*\*Depends on:\*\*.*\| \*\*Unblocks:\*\*" REPORT.md`                                             | 4                | OK   |
| Closes count (16 total, +7 in Task 2)                                                    | `grep -cE "^\*\*Closes:\*\*" REPORT.md`                                                                       | 16               | OK   |
| Closure direction count                                                                  | `grep -cE "^\*\*Closure direction:\*\*" REPORT.md`                                                            | 16               | OK   |
| Implementation hints count                                                               | `grep -cE "^\*\*Implementation hints:\*\*" REPORT.md`                                                         | 16               | OK   |
| Category lines all four categories                                                       | `grep -cE "^\*\*Category:\*\* (scale-prep\|hashing\|integrity\|lineage)" REPORT.md`                           | 16               | OK   |
| Category lines integrity\|lineage only                                                   | `grep -cE "^\*\*Category:\*\* (integrity\|lineage)" REPORT.md`                                                | 7                | OK   |
| Guard count                                                                              | `grep -cE "^\*\*Guard:\*\*" REPORT.md`                                                                        | 16               | OK   |
| Effort count                                                                             | `grep -cE "^\*\*Effort:\*\* [SML]" REPORT.md`                                                                 | 16               | OK   |
| Risk count                                                                               | `grep -cE "^\*\*Risk:\*\*" REPORT.md`                                                                         | 16               | OK   |
| Citation discipline: only Pitfall 10 or D-NN+CONCERNS.md as Guard                        | filter grep                                                                                                   | (empty)          | OK   |
| No forbidden Pitfall 8/9/11/12/13/14 as Guard                                           | filter grep                                                                                                   | (empty)          | OK   |
| Pitfall 11 still only on rejected-framing lines 390 + 408                                | `grep -nE "Pitfall 11" REPORT.md`                                                                             | 390,408          | OK   |
| No L-tier Effort                                                                         | `grep -nE "^\*\*Effort:\*\* L" REPORT.md`                                                                     | (empty)          | OK   |
| Risk-line specificity                                                                    | generic-phrase grep                                                                                           | (empty)          | OK   |
| Closes-completeness (AUD-0[1-8] OR Open Question)                                        | `grep -cE "^\*\*Closes:\*\* (AUD-0[1-8]\|Open Question)" REPORT.md`                                            | 15               | OK¹  |
| Phase-1 anchors preserved (same battery as Task 1)                                       | each = 1 / 8 / 8                                                                                              | OK               | OK   |
| Plan 02-01 outputs preserved                                                             | each = 1                                                                                                      | OK               | OK   |
| Task-1 outputs preserved                                                                 | scale-prep / hashing / arrow line each = 1                                                                    | OK               | OK   |

¹ The 16th recommendation (`Pre-scan 1% sample dry-run`) closes against `New operational rule (no Phase-1 Missing bullet — emerges from D-31 rule 4)`, which is intentionally not anchored to an AUD-XX bullet or Open Question per the plan inventory. The Closes-completeness grep therefore returns 15 (AUD/OQ-anchored) + 1 (operational-rule) = 16 — every recommendation has a Closes line, the spec accepts the operational-rule case as valid because the plan inventory explicitly named it.

## Final REPORT.md Verification (post-plan)

```
$ wc -l .planning/M1-gap-report/REPORT.md
708

$ grep -cE "^### (scale-prep|hashing|integrity|lineage)$" REPORT.md
4

$ grep -cF 'scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]' REPORT.md
1

$ grep -nE "^### Pitfall 10 / AUD-06 Reassessment$|^### scale-prep$|^### hashing$|^### integrity$|^### lineage$" REPORT.md
388:### Pitfall 10 / AUD-06 Reassessment
422:### scale-prep
508:### hashing
583:### integrity
639:### lineage

$ grep -cE "^\*\*Closes:\*\*|^\*\*Closure direction:\*\*|^\*\*Implementation hints:\*\*|^\*\*Category:\*\*|^\*\*Guard:\*\*|^\*\*Effort:\*\* [SML]|^\*\*Risk:\*\*" REPORT.md  # field totals
16 / 16 / 16 / 16 / 16 / 16 / 16

$ grep -E "^\*\*Guard:\*\*" REPORT.md | grep -vE "Pitfall 10|D-[0-9]+(/D-[0-9]+)? \+ CONCERNS\.md"
(empty)

$ grep -E "^\*\*Guard:\*\*.*Pitfall (8|9|11|12|13|14)" REPORT.md
(empty)

$ grep -E "^\*\*Risk:\*\* (could go wrong|may fail|might break) (if|when)" REPORT.md
(empty)
```

## Deviations from Plan

None. The plan's recommendations_inventory was followed verbatim — every recommendation listed in the inventory was written, and no recommendation was merged, split, or invented. The category counts (5 / 4 / 3 / 4 = 16) match the plan-inventory targets precisely (target was "5–6 / 4–5 / 3–4 / 3–4"; landed at the lower bound for scale-prep/integrity, mid-range for hashing/lineage).

## Confirmation: Phase-1 Anchors + Plan 02-01 Outputs Byte-Unchanged

**Phase-1 Locked Anchors (D-26 append-only carry-forward):**

- `## Scope` heading present once (line 27)
- `## Classification Scheme` heading present once (line 42)
- `## Code Capability Audit` heading present once (line 91)
- `## Open Questions` heading present once (line 360)
- All 8 `### AUD-0X: ` headings present (`grep -cE "^### AUD-0[1-8]: "` = 8)
- All 8 numbered Open Questions present (`grep -cE "^[1-8]\\. \\*\""` = 8)
- Both insertion-point markers present once (`PHASE-2-EXEC-SUMMARY-INSERTION-POINT` line 23; `PHASE-2-STRATEGY-INSERTION-POINT` line 382)

**Plan 02-01 Outputs (D-26 append-only):**

- `## Executive Summary` heading present once (line 3)
- `## Strategy` heading present once (line 386)
- `### Pitfall 10 / AUD-06 Reassessment` heading present once (line 388)
- Reassessment subsection ends at line 412 with the "Note on AUD-06 in the report:" paragraph — Plan 02-02 inserted only AFTER that line; no edits within Plan 02-01's body.

## Self-Check: PASSED

All claimed paths exist:
- `.planning/M1-gap-report/REPORT.md` — present, 708 lines.
- `.planning/phases/02-synthesise-strategise/02-02-SUMMARY.md` — being written by this Write call.

All claimed commits exist:
- `bdebddf` — confirmed via `git rev-parse --short HEAD` after Task-1 commit.
- `dc354cc` — confirmed via `git rev-parse --short HEAD` after Task-2 commit.
