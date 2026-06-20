# Project State

*The GSD planning framework that originally maintained this file was retired on 2026-06-10. This is now a plain status note, updated manually. Detailed per-plan execution history is archived under `.planning/phases/**`.*

## Reference

- Project definition: `.planning/PROJECT.md`
- Milestone 1 deliverable: `.planning/M1-gap-report/REPORT.md` (925 lines — Executive Summary, 8 audit sections, 27 strategy recommendations across 7 categories)
- Implementation checklist derived from the report: `.planning/M1-gap-report/IMPLEMENTATION-CHECKLIST.md`
- Execution map: `.planning/M1-gap-report/IMPLEMENTATION-CHECKLIST.md` (Step 0 → 1 → 2 → 3)
- Active code track: `.claude/SCAN-HANDOFF.md` — baseline-scan + schema-tooling on branch `claude1` (Step 0/1 done — see Status). The earlier import-orchestrator refactor (`.claude/HANDOFF.md`) is paused.
- Data-state audit (DATA-*): `.planning/DATA-STATE-AUDIT.md` — findings from the executed Step-1 scan
- Step 2 draft: `.planning/STEP2-auto-classification.md`

**Core value:** No original file is ever lost — for every file in the library, the system must make it possible to identify the original (byte-identical to how the camera wrote it) so that a trustworthy baseline backup is possible.

## Status

**Milestone 1 (Baseline-Backup Gap Report) — COMPLETE, 2026-04-26.** Report + 27 recommendations, re-projected into the Step 0→3 execution map.

**Step 0 (Foundation) — COMPLETE.** All schema migrations shipped (`exif_hash`, `invalid_reason`, `invalid_note`, `parent_evidence`, `camera_serial`, `software`, EXIF dates, pixel dims; `(odid,type)` unique-key decision = Option A). `ClassificationLock` and `HashSlots` stood up; `MediaFileVersion.equals` reworked to non-traversing identity; hot-path fetches mostly LAZY. Scale-prep proven by the Step-1 run completing at scale (perf in `SCAN-HANDOFF.md`). Schema is now Liquibase single-source (2026-06-19): `bootstrapSchema()` + tests + `mvn liquibase:update` all run the changelog; H2 path removed.

**Step 1 (One-pass digest) — BUILT & EXECUTED.** `BaselineScan` scanned both production drives (D: 628,658 + E: 500,053) into the throwaway schema **`pictureorganizer_parallel`** — 1,128,568 instances / 391,265 unique contents, 0 errors. This run doubles as the deferred **DATA-* data-state audit**; findings in `DATA-STATE-AUDIT.md`. `xmp_history_count` deliberately left NULL (deferred); `parent_evidence`/`parent_id` empty by design (lineage is Step 2/3, not the digest).

**Step 2 (auto-classification) — IN PROGRESS** (DB-only, against `pictureorganizer_parallel`).
- V6 Liquibase migration shipped: `media_file_version.classification` ENUM-as-varchar(16), default UNKNOWN (commit on `claude1`); applied to parallel (391,265 rows → UNKNOWN).
- **R0 done:** 12,234 `invalid=1` rows set to INVALID (379,031 still UNKNOWN).
- **Trust-tier seed lists built** → `.planning/STEP2-trust-tiers.md` — **awaiting owner sign-off** on 4 questions (esp. the EDITOR set). Design pivot: EDITOR list is authoritative; non-editor + camera make/model ⇒ ORIGINAL-eligible.
- **Next:** owner confirms EDITOR set → then R1 (Originals + sibling `main_id` wiring: RAW>HDR>highest-res) and R2 (descendant `parent_id` edges for editor-written versions). Full plan: `STEP2-auto-classification.md`.

### Caveats / not-yet-done
- The baseline ran into the **throwaway `pictureorganizer_parallel`**, not prod. Prod (`pictureorganizer`) is older import-orchestrator data and has NOT received the baseline scan. Promoting parallel → "the" production baseline is its own decision/step.
- Step 2 (auto-classification) and Step 3 (review UI) not started.

## Next steps

1. **Step 2 — auto-classification (DB-only, no re-scan).** Draft in `STEP2-auto-classification.md`: per-device trust tiers (seeded from the DATA-02 camera inventory), Original/Descendent detection, Invalid-propagation walk, cross-drive healthy-alternative queries (these populate `parent_id`/`parent_evidence`).
2. Decide whether/how to promote the parallel baseline onto a production schema (vs re-running the scan into prod).
3. Step 3 — manual-review UI (`FileSummaryDTO` context menu, fault badges, lineage-from-Invalid view).
4. (Paused) import-orchestrator refactor per `.claude/HANDOFF.md` if resumed.
