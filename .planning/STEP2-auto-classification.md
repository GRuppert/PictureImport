# Step 2 — Auto-Classification (DRAFT)

**Drafted:** 2026-06-19
**Anchored to:** `IMPLEMENTATION-CHECKLIST.md` Step 2 · `DATA-STATE-AUDIT.md` · `M1-gap-report/REPORT.md` (`### classification`, `### lineage`)
**Scope:** A DB-only pass over the Step-1 columns that fills the 4-bin classification and the lineage edges, leaving genuinely ambiguous cases as a *persistent* UNKNOWN for Step-3 human review. **No file I/O** — every signal already lives in the DB.

> Run against `pictureorganizer_parallel` first (validate), then against the production baseline once it's promoted. All figures below are from the parallel data-state audit.

## Objective & invariants

- **DB-only.** Never re-read the ~1.1M files; operate purely on Step-1 columns.
- **Non-destructive.** Set classification / parent columns only; never move or delete. (Dedup is v2, gated on two-phase verification.)
- **UNKNOWN is a recorded, sticky state** (CLS-04) — distinguish "decided Unknown" from "not yet processed", and never collapse Unknown into Original/Descendent under pressure.
- **Human-in-the-loop.** Auto-classify only the unambiguous; everything else is queued for Step 3. The human reviews the *rules/seed lists*, not every file.
- **pHash is a proposer only**, never a classifier (pitfalls research).
- **Idempotent & decision-preserving.** Re-runnable; only promotes `UNKNOWN → decided`; never overwrites a row a human decided (guard on `parent_evidence = MANUAL` / a manual marker).

## Schema addition (one small migration — Liquibase V6)

The 4 bins need an explicit home so UNKNOWN is persistent (CLS-04). Invalid already lives in `invalid`/`invalid_reason`; Original/Descendent/Unknown otherwise have no column.

- `classification` ENUM(`ORIGINAL`,`DESCENDENT`,`INVALID`,`UNKNOWN`) NOT NULL DEFAULT `UNKNOWN` on `media_file_version`.
- (`parent_id`, `parent_evidence` already exist for the lineage edge.)
- Ships as **V6 in the now-single-source Liquibase changelog** — `mvn liquibase:update` applies it to parallel and prod alike; entity gets the `@Enumerated(STRING)` field so `validate` matches.

## Inputs (all populated by Step 1)

| signal | column |
|---|---|
| full-byte identity | `media_file_version.filehash` |
| visual identity (mediaHash) | `image.odid` (via `media_image`, `media_type='MAIN'`) |
| per-image EXIF hash | `media_image.exif_hash` |
| device | `image.camera_make` / `camera_model` / `camera_serial` |
| writer | `media_file_version.software`, `exif_modify_date`, `exif_digitized_date` |
| fault | `media_file_version.invalid` / `invalid_reason` |
| location / time | `media_file_instance` → `folder.drive_id`, `date_mod`; `date_stored*` |

## Lineage model (grounded in the data)

A **lineage cluster** = all versions sharing one image identity (`image.id` = odid+type), joined `media_file_version → media_image(MAIN) → image`. Same mediaHash, possibly different `filehash` = same picture, different bytes = original-vs-descendant candidates.

Observed distribution (parallel):
- 251,977 single-version images (no lineage to infer).
- **~56,300 multi-version images** (2→46,767 · 3→7,339 · 4→2,201 · 5–9→tiny) = the descendant working set.
- **Degenerate outliers to quarantine:** one "image" with 14,457 versions, others at 170/164/51 — sentinel/empty mediaHash buckets (likely STRIPPED/empty content collapsing to one odid). Exclude clusters above a sanity cap (and known-empty sentinel odids) from auto-lineage → route to UNKNOWN/Step-3.

## Trust tiers (seeded from DATA-02)

Two owner-reviewed seed lists (config/table, not silently hardcoded):

1. **`software` → {FIRMWARE, EDITOR, VIEWER, UNKNOWN}.** From the real distribution:
   - FIRMWARE (Original signal): `ILCE-* v*` (Sony Alpha), `Digital Camera FinePix * Ver*` (Fuji), `DSC Firmware *`, phone build-IDs (`I8190N*`, `I9195I*`, `I9192*`), `Windows Phone`, bare iOS versions (`12.2`, `12.1.4`).
   - EDITOR (Descendent signal): `* converter` (Nokia RAW-to-DNG), `Picasa *`, `ACD Systems *`.
   - VIEWER (ambiguous — owner call whether it demotes): `Microsoft Windows Photo Viewer *`.
2. **`make`/`model` → device trust tier.** Serial-writing brands (Sony, Fuji) rank higher than phones (no serial). 16,637 images have no make/model → lowest tier.

## Classification rules (ordered — each builds on the prior)

- **R0 — carry Invalid.** `invalid=1` → `classification=INVALID` (reason already set in Step 1). 12,234 rows.
- **R1 — lineage edges in real clusters.** For each non-degenerate multi-version cluster: choose the **root** = the version with FIRMWARE software AND make/model present AND not STRIPPED, tie-broken by earliest `exif_digitized_date` then `date_stored`. If exactly one such root exists, set the other versions' `parent_id = root`, `parent_evidence = HASH`, `classification = DESCENDENT`. No clear single firmware root → whole cluster stays UNKNOWN (Step 3).
- **R2 — Originals.** A cluster root, or a singleton, with FIRMWARE software + make/model + not invalid → `classification = ORIGINAL`.
- **R3 — Invalid propagation.** Descendants of an INVALID/STRIPPED root are flagged as needing a healthy alternative (likely a *derived query* rather than a stored flag — see open Q4).
- **R4 — Unknown (sticky).** Everything R0–R3 didn't decide stays UNKNOWN: no-provenance singletons (no make/model, EDITOR-only, or STRIPPED), degenerate buckets, ambiguous clusters. Recorded explicitly, queued for Step 3.

## Cross-drive healthy-alternative (backup readiness)

Read-only query per logical `media_file`: which byte-healthy (`invalid=0`) instances exist and on which drives. Surfaces files with ≥2 independent healthy copies (backup-safe) vs single-copy-at-risk. Context: 85% of contents already exist on both D: and E:. Feeds Step-3 UI and v2 dedup (never auto-deletes here).

## Outputs

- `media_file_version.classification` populated for all rows.
- `parent_id` / `parent_evidence` set for unambiguous descendant edges.
- Owner-reviewed trust-tier seed lists (software + device).
- Step-3 review queues: ambiguous clusters, degenerate buckets, no-provenance singletons, invalid-with-no-healthy-alternative.

## Ordering / dependencies

1. V6 `classification` column applied (Liquibase) + entity field; `validate` green.
2. Owner reviews/locks the two seed lists (the only human gate before the bulk UPDATE).
3. Build lineage clusters → R0…R4 as a sequence of JPQL/SQL UPDATEs (idempotent, decision-preserving).
4. Validate counts on parallel; eyeball a sample of each bin; then run on the promoted production baseline.

## Open questions / risks

1. **Degenerate odid buckets** (14,457-version cluster) — confirm they're empty/sentinel mediaHash and that they're already INVALID/STRIPPED; if not, decide handling. Must not pollute lineage.
2. **Stored vs derived "Original".** Proposed: stored ENUM (CLS-04 needs persistent Unknown). Confirm.
3. **Device-class exceptions** (in-camera HDR, iPhone Live Photo, iCloud "Optimize Storage", messenger re-encode) — legitimately produce multiple camera-authored byte versions of one image; the firmware-root rule mostly handles them, but they belong on the trust-tier review list.
4. **"Rehoming candidate"** — stored flag on the instance/version, or a derived query? (Leaning derived.)
5. **VIEWER software** (Windows Photo Viewer) — does its presence imply the bytes were rewritten (→ DESCENDENT) or just opened (→ ignore)? Conservative = treat as EDITOR. Owner call.
6. **Promotion** — run Step 2 on parallel only, or first promote the parallel baseline onto a production schema? (Tracked in STATE.md caveats.)
