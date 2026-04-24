# Phase 1: Scaffold & Audit — Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in `01-CONTEXT.md`; this log preserves the alternatives considered.

**Dates:** 2026-04-23 → 2026-04-24
**Phase:** 1 — Scaffold & Audit
**Primary area discussed:** PITFALLS.md validation (7 of 14 pitfalls walked)
**Secondary areas:** Invalid-flag shape, audit trail, baseline inclusion (AskUserQuestion); 4 structural gray areas left to Claude's discretion (D-26..D-29)

---

## Gray Area Selection (opening)

Presented 4 candidate gray areas: Report skeleton shape, Per-audit finding template, Evidence density, Plan decomposition.

**User response:** Redirected the discussion — asked to walk PITFALLS.md pitfalls instead because they disagreed with most research findings. Walkthrough style: one-pitfall-at-a-time, user names which.

---

## Pitfall 1: MD5 over whole file as "the" original identity

**Research position:** `MediaFileVersion.filehash` single column cannot carry three-hash identity; schema needs `(mediaHash, exifHash, fileSize, fileHash)` tuple.

**User position:** Three-hash identity is already **distributed** across the schema — `fullHash` on `MediaFileVersion.filehash`, `mediaHash` on `Image.odid`, `exifHash` **not persisted** (real gap). Schema doesn't collapse anything; the research premise is wrong.

**Codebase verification during discussion:** Read `MediaFileVersion.java:23-24`, `Image.java:24-25`, `Media.java:21-27`, `MetaData.java`. Confirmed user's schema reading.

**Verdict:** Rejected framing. Only surviving finding = exifHash non-persistence (AUD-01 Missing).
**Decisions:** D-01, D-02.

---

## Pitfall 2: Benign camera-side non-determinism as corruption

**Research position:** iPhone Live Photos / HDR / iCloud re-encoding / FIT-tagged MP4 are non-deterministic — 5–15% of libraries — need a "capture signature" (camera+serial+timestamp+dimensions) side-channel identity.

**User position (surfaced during Pitfall 1 discussion):** Reject the "non-deterministic encoder bin" framing. Classify by native-vs-derived test:
- Multi-media-in-one-file containers (Live Photo HEIC+MOV paired container, Lumia / Sony burst) → one file = one Original; Media rows inside inherit Original.
- Independent physical files from one capture event → Original iff native device output; derived / compatibility / synthesized layer = Descendent, even same-session.
- Thumbnails are lesser copies, not Originals.

**Verdict:** Reframed via D-04, D-05.

---

## Pitfall 3: Merge from two forks of the same original

**Research position:** Version trees are tree-shaped; merges are DAGs. Need a "pre-dedup divergence report" and a "merge metadata from both branches" operation.

**User position:** Multiple leaves are normal and allowed (A → B, A → C as siblings, both valid). "Merging metadata" = edit one leaf, producing a new child leaf with fields copied from the other branch. Strict parent-child only. No DAG.

**Addendum during discussion:** Future filewatcher (`GOV-01`) picks up file changes and writes a new version automatically — parent = prior version at that location. Still parent-child, no DAG. M1 uses manual Set-as-Parent (folder-level working; file-level stub is the M1 UX gap).

**Verdict:** Rejected.
**Decisions:** D-07, D-08, D-09.

---

## Pitfall 4: Trusting `DateTimeOriginal` as ground truth

**Research position:** Cross-validate `DateTimeOriginal` against GPS-timestamp / `SubSecTimeOriginal` / MakerNote to reach consensus. Flag Unknown when `DateTimeOriginal + mtime + folder-name` disagree.

**User position:** `DateTimeOriginal` is a **hint for finding** the Original, not ground truth. Rewritten timestamp = strong Descendent signal (byte-identity is the test, not timestamp coherence). Cross-validation consensus is over-engineering — rejected.
- **Scans** are their own capture class (device = scanner). Two scans = two Originals. `DateTimeOriginal` may be blank/manual; `DateTimeDigitized` = scan instant.
- Legitimate time corrections (DST, multi-camera sync, GPS calibration) produce Descendents by the strict rule; wrong-time Original is preserved.

**Verdict:** Partially accepted, reframed. Accepted: enumerate EXIF read/write paths (AUD-02). Rejected: cross-validation consensus.
**Decisions:** D-10, plus D-06 for scans.

---

## Live docs refresh (user request after 4 pitfalls)

User requested updated docs mid-walkthrough ("I start losing track"). Produced `01-CONTEXT.md` (in-progress) and `01-DISCUSS-CHECKPOINT.json` with per-pitfall verdicts and open threads.

## PITFALLS.md rewrite (user request)

User requested full PITFALLS.md rewrite — "I don't want to see versioning and therefore preserving false leads, just our current knowledge. We can still seal questions if otherwise they would come up again."

Rewrote PITFALLS.md:
- Removed all "rejected" verdict blocks + original research bodies for Pitfalls 1–4.
- Created *Current Project Rules* section with positive rule statements + sealed-question lists.
- Retained only Pending Owner Review section with untouched research for 5–14.
- Removed all cross-cutting sections (Technical Debt Patterns, Integration Gotchas, Performance Traps, Security Mistakes, UX Pitfalls, "Looks Done But Isn't" Checklist, Recovery Strategies, Pitfall-to-Phase Mapping, Pointers from CONCERNS.md) because they carried framings from rejected pitfalls inline.

**Decision:** D-11 locked (rewrite policy).

---

## Pitfalls 6 & 7 (walked together): Invalid semantics

**Research positions:**
- Pitfall 6: Split Invalid into three taxonomy bins (stripped / damaged / truncated), each with its own detection rule.
- Pitfall 7: `setParent` must refuse to traverse Invalid nodes (enforce the dead-end rule); add append-only `classification_decision` audit table.

**User position:** `Invalid` is **not** a dead-end and **not** a taxonomy split. It is a **persisted fault finding** whose role is:
- Save re-compute cost (>90% of library is intact; narrow the manual queue).
- Make faults visible for human attention.
- Propagate through lineage so the user can trace corruption through existing edit chains and find byte-healthy instances across drives for rehoming.
- Descendents of Invalid **are expected and allowed** — the common case is discovering the fault after edits were already made.

### AskUserQuestion responses

| Question | Options | Selected |
|----------|---------|----------|
| Flag shape | Bare boolean / Boolean + free-text / Boolean + enum + optional note | **Boolean + enum + optional note** |
| Audit trail | TrackingEntity only / Append-only classification_decision / Latest + short history | **TrackingEntity only** |
| Baseline inclusion for Invalid | Always excluded / Always included (flagged) / Included only if no healthy alternative | **Included only if no healthy alternative** (with user note: "If in the backup we have a valid version and it is turned invalid then it should be rejected. It might happen that we do not have a valid version of a file and we have to save that in the backup. We try to avoid deprecation") |

**Verdicts:** 6 rejected as taxonomy (MakerNote bug retained as AUD-08); 7 rejected.
**Decisions:** D-17, D-18, D-19, D-20, D-21, D-22, D-23.

---

## Pitfall 5: DB-only hash storage is a single point of failure (locked tacit)

Claude proposed the verdict ("ACCEPTED as a concern, bounded by milestone scope") and invited correction. User requested "move to planning" without correcting — tacit agreement.

**Position:**
- DB-only provenance is a known baseline-durability risk. Surface is broader than hash values — also classification state, Invalid flags/reasons, lineage parent links, audit fields.
- Closure is **out of M1 scope**: `EXEC-04` / `GOV-01` / `GOV-02` / `GOV-03` all deferred. M1 report names the risk, recommends no action.
- `JPGHash.writeImageHash` code exists, unreachable — note as latent affordance for `GOV-02`.

**Decisions:** D-24, D-25.

---

## Pitfalls 8–14 (not walked)

Owner requested move-to-planning before walking these. Left in PITFALLS.md's *Pending Owner Review* section. Labeled as **advisory heuristics only** for downstream agents — must not be cited in REPORT.md as locked guards under STR-04.

---

## Structural gray areas (original 4) — Claude's discretion defaults

Never walked directly. Claude picked defaults with explicit "owner review cue in PLAN.md" flags:
- D-26: Report skeleton = Phase 1 stubs only what it populates.
- D-27: Per-audit finding template = prose + Present / Missing / Broken bullets with `path:line` citations; no structural severity tags.
- D-28: Evidence density = citation-first, excerpts only when behaviour is non-obvious.
- D-29: Plan decomposition = 1 scaffold wave + 9 parallelisable append-only plans (AUD-01..AUD-08 + Open-Questions placeholder). Grouped-by-theme alternative noted for owner override.

---

## Deferred / noted-for-later

- Folder-watcher service (`GOV-01`) — out of M1, Phase 2 Strategy may cite as post-baseline closure path.
- In-band `porg:ImageHash` writeback (`EXEC-04`) — out of M1.
- Post-EOI MD5 trailer (`GOV-03`) — out of M1.

---

## Upstream wording amendments (planner-scope tasks)

Text-only edits identified during discussion; routed as planner-scope work:

- PROJECT.md Key Decisions row 4 — "version-tree dead-end" → "persisted fault finding" (per D-17)
- PROJECT.md Active req #6 — same
- REQUIREMENTS.md CLS-02 — add scanner as a device class (per D-06)
- REQUIREMENTS.md CLS-03 — "dead-end" language + three-way taxonomy language out; reason-enum language in (per D-17)
- REQUIREMENTS.md CLS-04 — "Leaf ideally known" → "Leaf(s) ideally known" (per D-07)
- REQUIREMENTS.md AUD-01 — premise change to distributed three-hash identity (per D-12)
- REQUIREMENTS.md AUD-03 — add missing `invalid_reason` / `invalid_note` columns to audit scope (per D-18)
- REQUIREMENTS.md — potentially a new CLS for D-20 baseline-inclusion rule, or fold into STR-*

---

*Discussion closed: 2026-04-24*
