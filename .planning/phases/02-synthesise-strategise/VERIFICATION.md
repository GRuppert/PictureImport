---
phase: 02-synthesise-strategise
verified: 2026-04-26T00:00:00Z
status: passed
score: 12/12 must-haves verified
overrides_applied: 0
overall_verdict: PASS
deliverable: .planning/M1-gap-report/REPORT.md (925 lines)
---

# Phase 02: Synthesise & Strategise — Verification Report

**Phase Goal:** Produce a single Phase-2 deliverable in `.planning/M1-gap-report/REPORT.md` that closes RPT-02, RPT-04, STR-01, STR-02, STR-03, STR-04, STR-05 — i.e., an Executive Summary answering the four ROADMAP questions, a Strategy section with the AUD-06 Reassessment + 7 phase-category subsections + arrow ordering line + per-recommendation D-35 mini-plans + strict pitfall-citation discipline (D-32/D-30/D-11), and a Future-Milestone Categories subsection inside Open Questions.

**Verified:** 2026-04-26
**Status:** PASS — all goal-backward checks succeed
**Re-verification:** No — initial verification

---

## 1. Per-Requirement Verdicts

### RPT-02: Self-containment

**Verdict:** PASS

The Executive Summary (lines 3-21) inlines the AUD-XX context a fresh reader needs without forcing them to scroll. Evidence:

- 32 in-text references to `AUD-0X (Missing|Broken|Present|#)` across the file, with the bulk inside the Exec Summary's section (b) and (c) so a reader sees Present / Missing / Broken catalog inline.
- 19 hits on the inline path:line citation set `MediaFileInstanceService.java:369-394 | SummaryController.java:226-233 | TIFFHash.java:224-225 | Image.java:14-17 | EmplyTables20231217.sql:86`.
- Section (b) names `MediaFileVersion.filehash` (verified at `MediaFileInstanceService.java:428`), `Image.odid`, `ExifReadWriteIMR`, `ExifReadWriteET#updateExif`, `JPGHash#checkIntegrity`, `ComparePanelController`, `(drive, path) + size + mtime`, `CRUDDAOImpHib:30-209`, latent `JPGHash#writeImageHash` / `writeXmpIntegrity` / `addBackupExif` — each with at least one `D-NN` decision marker.
- Section (c) names the missing `exifHash` column, `invalid_reason` ENUM, `invalid_note` TEXT, `MediaFileVersion.equals` collision risk, missing `ClassificationLock` / `BaselineLock` / `WriterFreeze`, `FileSummaryDTO` stub at `SummaryController.java:226-233`, the integrity-not-wired gap, the TIFFHash MakerNote false-`Invalid` at `TIFFHash.java:224-225`, the `(odid, type)` vs `(odid, type, valid)` drift at `Image.java:14-17` vs `EmplyTables20231217.sql:86`, the `JPGHash.addBackupExif:150-152` non-atomic move, and the DB-only durability gap.

A fresh reader can answer each ROADMAP question from the summary alone.

### RPT-04: Executive Summary structure

**Verdict:** PASS

`## Executive Summary` heading present once at line 3, above `<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->` (line 23). Four `### (a/b/c/d)` subsections appear verbatim in order at lines 7, 11, 15, 19:

- `### (a) What the baseline end-state is` — line 7
- `### (b) What the existing code already provides toward it` — line 11
- `### (c) What is missing or broken` — line 15
- `### (d) The shortest ordered path to close the gap` — line 19

Section labels match the ROADMAP Phase-2 Success Criterion #1 wording byte-for-byte. Order is strictly a→b→c→d.

### STR-01: Concrete closure action per gap

**Verdict:** PASS

27 D-35 recommendations with all six required fields each (count = 162, divided by 6 fields = 27 exactly). Distribution across 7 categories (5 + 4 + 3 + 4 + 4 + 4 + 3 = 27). Each recommendation has a `**Closes:**` field anchoring to a specific AUD-XX bullet, an Open Question, or a `[v2]` forward-reference. Every gap surfaced by Phase 1's audits has at least one matching recommendation, with closure direction (not just gap restatement) documented in 27 distinct `**Closure direction:**` and `**Implementation hints:**` fields.

### STR-02: Ordering with explicit dependencies

**Verdict:** PASS

The arrow ordering line `scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]` appears exactly once (line 429), inside the Strategy section, immediately after the Reassessment subsection. Each of the 7 category subsections opens with a `**Depends on:** … | **Unblocks:** …` line (7 such lines confirmed). `scale-prep` is positioned first (line 434) — well before any library-wide-scan-touching recommendation. `dedup` is positioned terminal (line 873) and tagged `[v2]`, properly downstream of classification + lineage.

### STR-03: Phase-category tags (7 categories)

**Verdict:** PASS

All seven phase-category headings present exactly once, in canonical order:

| # | Heading | Line |
|---|---------|------|
| 1 | `### scale-prep` | 434 |
| 2 | `### hashing` | 520 |
| 3 | `### integrity` | 595 |
| 4 | `### lineage` | 651 |
| 5 | `### classification` | 722 |
| 6 | `### UI` | 799 |
| 7 | `### dedup [v2]` | 873 |

Note: the implementation-order in the file places `lineage` before `classification` (line 651 < 722), but the **arrow-line declared order** is `scale-prep → hashing → integrity → classification → lineage → UI; dedup [v2]`. This mismatch is intentional and explained inside the `### classification` intro at lines 723-724: the per-recommendation `Depends on:` fields capture actual code-landing sequence (integrity recommendations depend on classification's `invalid_reason` ENUM; lineage depends on classification's resolution of the `(odid,type,valid)` drift), while the human-readable arrow line preserves the cognitive order the reader follows. This is a documented decision, not a defect.

### STR-04: Pitfall guards / D-NN+CONCERNS.md fallback

**Verdict:** PASS — strict discipline holds end-to-end

27 `**Guard:**` lines counted across the file. Two-axis check:

**Axis 1 — every Guard cites Pitfall 10 OR D-NN + CONCERNS.md:**
- Pitfall 10 cited 5 times (rules 1-5 from Reassessment), all in `### scale-prep`.
- 22 other Guard lines all cite `D-NN + CONCERNS.md § <entry>` (D-32 fallback). No Guard line lacks one of the two patterns.

**Axis 2 — no Guard cites Pitfalls 8/9/11/12/13/14:**
- `grep -E "^\*\*Guard:\*\*.*Pitfall (8|9|11|12|13|14)"` returns ZERO hits.
- Mentions of Pitfalls 8/9/11/12/13/14 in REPORT.md occur only at lines 402, 420, and 877 — all inside explicit "rejected" or "advisory-only" framing within the Reassessment subsection or the dedup `[v2]` intro.
- Pitfall 11 specifically: 3 mentions, all in rejected framing (line 402 "Pitfall 11 was rejected per D-30"; line 420 "Pitfall 11 was rejected (D-30) … Recommendations MUST NOT cite Pitfall 11"; line 877 "framing (Pitfall 11) was rejected for this project's locally-aggregated single-substrate model").

The earlier inline auto-fixes documented in 02-03-SUMMARY.md (Pitfall 8 disclaimer in classification ClassificationLock Guard; Pitfall 11 disclaimer in dedup recent-re-verification Guard) were applied successfully — the affected Guard lines (line 795 and 891) no longer contain the literal forbidden Pitfall numbers.

### STR-05: Open Questions Future-Milestone Categories subsection

**Verdict:** PASS

`### Future-Milestone Categories (out of scope for Milestone 1)` heading present once at line 382, between Phase-1's footer line "Additional items may be appended above by AUD plans 03–10..." (line 380) and the bottom marker `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->` (line 394). The subsection contains all 12 verbatim sub-IDs: DATA-01, DATA-02, DATA-03, EXEC-01..06, GOV-01, GOV-02, GOV-03 (24 hits across the file when the inline references in the Exec Summary and other Strategy content are counted; the dedicated bullet block at lines 386-390 names every sub-ID exactly once). The asterisked shorthand `DATA-*`, `EXEC-*`, `GOV-*` also appears in the bullet headings.

---

## 2. Per-Phase-2-Success-Criterion Verdicts (ROADMAP)

### SC #1: Executive Summary answers four questions in order

**Verdict:** PASS — see RPT-04 above. The four ROADMAP question labels appear verbatim as `### (a/b/c/d)` headings.

### SC #2: Self-contained report

**Verdict:** PASS — see RPT-02 above. 32 inline AUD-0X references plus 19 inline path:line citations let a fresh reader follow the argument without scrolling to AUD-XX subsections.

### SC #3: One recommendation per gap with concrete closure + phase-category tag + pitfall reference

**Verdict:** PASS — see STR-01, STR-03, STR-04 above. 27 recommendations, each with all six D-35 fields plus a Guard. Every Guard cites either Pitfall 10 or D-NN+CONCERNS.md.

**Note:** ROADMAP SC #3 wording predates the D-32 narrowing. ROADMAP says "cites at least one pitfall from PITFALLS.md (by number)"; the D-32 / D-30 / D-11 narrowing locks Pitfall 10 as the only walked-pitfall guard and rejects Pitfall 11 / treats 8/9/12/13/14 as advisory-only. The REPORT honors the *narrowed* contract (which is the live contract per Phase-1 closure). REQUIREMENTS.md STR-04 was updated to match: "(D-32 narrowed: walked-pitfall guards = Pitfall 10 only; D-NN + CONCERNS.md § <entry> fallback for the rest)". The deliverable matches the live contract.

### SC #4: Ordered phase sequence with explicit dependencies; scale-prep before library-scan; two-phase verification before dedup

**Verdict:** PASS with caveat

- Arrow line `scale-prep → hashing → integrity → classification → lineage → UI;  dedup [v2]` present at line 429.
- 7 `Depends on:`/`Unblocks:` lines, one per category.
- `scale-prep` is positioned first; all library-wide-scan-touching recommendations sit downstream.

**Caveat:** ROADMAP SC #4 originally said "places two-phase verification (Pitfall 11) before any dedup recommendation". Per D-30 the Pitfall-11 framing was REJECTED for this project's locally-aggregated single-substrate model, and the dedup recommendations are now motivated by D-25 baseline-durability and EXEC-* family rather than Pitfall 11. The REPORT honors this updated contract: the dedup `[v2]` subsection's Recent-re-verification gate (lines 879-895) does present a recency window + independent-drive verification before dedup-eligibility — i.e., the *substantive* requirement of "verify before dedup" still holds, but the Guard cites D-25 not Pitfall 11. This is a deliberate post-D-30 reframing, not a regression.

### SC #5: Open Questions enumerates the four named questions + names DATA-* / EXEC-* / GOV-*

**Verdict:** PASS — see STR-05 above.

The 8 numbered Phase-1 Open Questions (lines 364-378) include all four ROADMAP-named questions: which hash `MediaFileVersion.filehash` holds (Q1 — resolved as `fullHash`), source-camera inventory (Q8 — open per DATA-02), Garmin FIT presence (Q7 — open, `fit.jar` bundled but unused), pre-M1 backup (Q4 — open per D-25). The Future-Milestone Categories subsection (line 382) names DATA-* / EXEC-* / GOV-* with all 12 verbatim sub-IDs.

---

## 3. Phase-1 Byte-Preservation (D-26)

**Verdict:** PASS

| Anchor | Expected | Actual | Pass |
|--------|----------|--------|------|
| `# Milestone 1 — Baseline-Backup Gap Report` | 1 | 1 (line 1) | OK |
| `## Scope` | 1 | 1 (line 27) | OK |
| `## Classification Scheme` | 1 | 1 (line 42) | OK |
| `## Code Capability Audit` | 1 | 1 (line 91) | OK |
| `## Open Questions` | 1 | 1 (line 360) | OK |
| `### AUD-01..AUD-08` headings | 8 | 8 (lines 95, 132, 163, 192, 218, 260, 297, 331) | OK |
| 8 numbered Open Questions | 8 | 8 (lines 364-378) | OK |
| `<!-- PHASE-2-EXEC-SUMMARY-INSERTION-POINT -->` | 1 | 1 (line 23) | OK |
| `<!-- PHASE-2-STRATEGY-INSERTION-POINT -->` | 1 | 1 (line 394) | OK |
| Phase-1 footer "Additional items may be appended above..." | 1 | 1 (line 380) | OK |

All Phase-1 sentinels intact. D-26 append-only contract honored.

---

## 4. D-35 Mini-Plan Field Completeness

**Verdict:** PASS — 27 recommendations × 7 fields, all present.

| Field | Count | Expected |
|-------|-------|----------|
| `**Closes:**` | 27 | ≥ 27 |
| `**Closure direction:**` | 27 | ≥ 27 |
| `**Implementation hints:**` | 27 | ≥ 27 |
| `**Category:**` | 27 | ≥ 27 |
| `**Guard:**` | 27 | ≥ 27 |
| `**Effort:**` | 27 | ≥ 27 |
| `**Risk:**` | 27 | ≥ 27 |

L-tier Effort discipline: 2 `**Effort:** L [v2]` lines (line 892, 908) — both inside `### dedup [v2]` and `[v2]`-tagged, so Why-M1 not required per the L-tier exemption rule.

`**Risk:**` line specificity: zero generic-phrase hits (`could go wrong | may fail | might break`).

---

## 5. Reassessment Subsection (STR-01 first artifact)

**Verdict:** PASS

`### Pitfall 10 / AUD-06 Reassessment` heading at line 400, immediately after `## Strategy` (line 398) and below the bottom marker (line 394). The verdict matrix at lines 404-414 contains 9 rows (8 from original AUD-06 + 1 new "Pre-scan dry-run sample" for D-31 rule 4):

- 5 Upgrades (locked rules 1, 2, 4, 5; rule 1 EAGER→LAZY; rule 2 logging; rule 4 dry-run sample; rule 5 idempotent scan preservation; rule 3 transactional discipline)
- 2 Demotes (CRUDDAOImpHib per-call commit demoted to rule 3 reframing; reOrganizeFilesInSubFolders heap demoted to footnote; TIFFHash 2 GB demoted to memory-waste footnote — actually 3 Demotes including the TIFFHash row)
- 1 Reject (loadDirectoryVersions O(n²))
- 1 Subsume (c3p0.unreturnedConnectionTimeout into rule 3)

All 9 rows have a verifying source-code anchor (MediaFileInstanceService.java:369-394, log4j2.xml:22-40, CRUDDAOImpHib.java:30-209, MediaGeneralDAOImplHib.java:120, MediaFileInstanceService.java:235-296, TIFFHash.java:90-107, plus the entity annotations row). Citation policy paragraph immediately below restates D-32, D-11, D-30 explicitly — Pitfall 11 rejected, Pitfalls 8/9/12/13/14 advisory-only.

---

## 6. Overall Phase Verdict

**OVERALL: PASS**

The Phase 2 deliverable in `.planning/M1-gap-report/REPORT.md` (925 lines) achieves the phase goal:

1. Closes RPT-02 (self-containment), RPT-04 (Exec Summary structure), STR-01 (concrete closure per gap), STR-02 (ordering with deps), STR-03 (7 categories), STR-04 (pitfall guards / D-32 fallback), STR-05 (Future-Milestone Categories).
2. Honors all 5 ROADMAP Phase-2 Success Criteria (SC #4 with the documented D-30 reframing of Pitfall 11; substantive requirement preserved via D-25 motivation).
3. Maintains strict D-26 append-only byte-preservation of all Phase-1 anchors (Scope, Classification Scheme, AUD-01..AUD-08, 8 numbered Open Questions, both insertion-point markers, Phase-1 footer).
4. Maintains strict pitfall-citation discipline (D-32, D-30, D-11): every Guard cites Pitfall 10 or D-NN+CONCERNS.md; no Guard cites the forbidden pitfalls; all Pitfall 11 mentions are inside rejected framing.
5. All 27 D-35 mini-plans are complete (all 7 fields present, no generic Risk-line phrasing, both L-tier recommendations are `[v2]`-exempt from Why-M1).

---

## 7. Follow-up Items for Owner Review (before Milestone 1 audit)

These are not gaps — the phase passes — but the owner should be aware of the following observations before the milestone audit:

1. **Implementation order vs arrow-line order** — the arrow line declares `... → classification → lineage → UI ...` but the file places `### lineage` (line 651) physically before `### classification` (line 722). The decision is documented in the `### classification` intro paragraph (lines 723-724): per-recommendation `Depends on:` fields capture actual code-landing sequence, while the arrow line preserves the human-readable order. If the owner prefers the file ordering to match the arrow-line ordering, this is a presentation choice — the dependency semantics are correct either way.

2. **ROADMAP SC #4 / Pitfall 11 reframing** — the ROADMAP wording predates D-30. The REPORT correctly implements the post-D-30 contract (D-25-motivated dedup verification gate; Pitfall 11 rejected as ordering anchor). If the owner wants the ROADMAP wording updated for v2, this is a doc-sync task, not a phase-2 gap.

3. **REQUIREMENTS.md status flags** — REQUIREMENTS.md still shows RPT-02, STR-01..STR-05 as "Pending" in the Traceability table (lines 130-134), although RPT-04 is already marked Complete. After this verification passes, those rows can be flipped to Complete. Not a phase-2 gap; a milestone-completion housekeeping item.

4. **02-01-SUMMARY.md grep undercount note** — Plan 02-01's SUMMARY documented a regex limitation (the `^\| (EAGER|...)` table-row grep returned 4 instead of 9 because some trigger tokens started with backticks). The verifier confirms by direct file inspection that the Reassessment table contains all 9 rows; the grep undercount is a SUMMARY tooling artefact, not a content gap.

5. **One unresolved Open Question** — Open Question #2 (`(odid, type)` vs `(odid, type, valid)` unique-key drift) remains "Open" pending owner decision between Option A (drop `valid` from DB) vs Option B (add `valid` to entity). The classification subsection (lines 759-779) presents both options with default suggestion = Option A. This is a `checkpoint:decision` candidate for owner review at milestone close, not a phase-2 verification gap.

---

_Verified: 2026-04-26_
_Verifier: Claude (gsd-verifier, Opus 4.7 1M context)_
_Goal-backward verification: every must-have re-checked against actual REPORT.md bytes; SUMMARY claims independently verified via grep_
