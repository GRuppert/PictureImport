# Step 2 — Trust-Tier Seed Lists (for owner review)

**Drafted:** 2026-06-20, from `pictureorganizer_parallel` (391,265 versions).
**Purpose:** the human gate before the R1/R2 classifying UPDATEs. Lock the EDITOR set and the device tiers; everything else follows by rule.

## Design: editor-list is authoritative (inverted rule)

Enumerating *firmware* is a losing game — 261 distinct software strings, most are bland camera version markers (`Ver.1.0`, `805234`, `Optio S V1.00`, phone build-IDs). Enumerating *editors* is small and stable.

**Rule:** a version is **camera-authored (ORIGINAL-eligible)** when its `software` is **not** in the EDITOR set **and** its image has a camera `make`/`model`. A version is a **DESCENDENT candidate** only when its `software` ∈ EDITOR set. This is conservative: we only demote on positive editor evidence (matches the "multi-originals are fine" decision — a non-editor re-save becomes an ORIGINAL sibling, never a wrong descendant).

Coverage with the current ruleset: FIRMWARE-matched 326,521 versions · EDITOR 15,474 · UNKNOWN-tail 11,608 (mostly firmware, see below) · NULL software 37,662 (→ device tier).

## EDITOR set — non-camera writers ⇒ their version is a DESCENDENT

Confirmed from the data (matched + promoted from the UNKNOWN tail):

| editor (match) | versions | note |
|---|---|---|
| `Nokia RAW-to-DNG converter%` | 3,955 | RAW→DNG conversion |
| `Microsoft Windows Photo Viewer%` | ~5,040 | owner decision: viewer = not a camera |
| `Microsoft Windows Photo Gallery%` | 154 | **add** |
| `Windows Photo Editor%` | 64 | **add** |
| `Picasa%` | 3,431 | |
| `ACD Systems%` | 1,834 | |
| `Adobe %` (Photoshop / Camera Raw / Lightroom / Elements) | ~1,000 | |
| `Image Data Converter%` | 299 | **add** — Sony RAW converter |
| `PictureProject%` | 436 | **add** — Nikon transfer/edit |
| `PhotoImpression%` | 98 | **add** — ArcSoft |
| `digiKam%` | 86 | **add** |
| `Hugin %` | 75 | **add** — panorama stitcher |
| `darktable %` | 65 | **add** |
| `GIMP%`, `IrfanView%`, `XnView%`, `Google`, `Snapseed%` | small | |

→ **Owner: confirm this list / add or remove any.** Everything here demotes a version to DESCENDENT (when it sits in a cluster with a camera-authored original).

## UNKNOWN tail (106 strings, 11,608 versions) — disposition

Almost all are **camera firmware** the regex missed; under the inverted rule they auto-resolve to ORIGINAL-eligible *if* the image has a camera make/model. No per-string decision needed — examples:
- generic markers: `Ver.1.0`, `Ver.1.00`, `Version 1.0700`, ` 1.8700`, `805234`, `705231`, `430643440200`, `v751-82`
- cameras: `Optio S V1.00`, `Optio 750Z Ver 1.00`, `KODAK EASYSHARE C613 …`, `Version 1.4400,SN:…`
- phones: `HD8.01.01.60.00`/`HD7…` (HTC), `I9505XXUFNB9` (Samsung S4), `R4GB001 prgCXC…` (Sony Ericsson)

The only UNKNOWN-tail entries that should be EDITOR are the ones promoted into the table above. → **Owner: anything in that tail you'd treat as an editor beyond the promotions?**

## Device tiers (make/model trust)

| tier | definition | examples | count |
|---|---|---|---|
| **T1 — high** | dedicated camera that writes a body serial | Sony `ILCE-*`, Fujifilm `FinePix *` | ~218k images, serial present |
| **T2 — medium** | identified make/model, no serial | phones (Apple/Samsung/Nokia/HTC/Sony Ericsson), compacts (Pentax Optio, Kodak) | bulk of the rest |
| **T3 — none** | no make/model | screenshots / downloads / heavily-stripped | 16,637 images |

`make/model` is the primary provenance signal; `camera_serial` (T1 only) is a tie-breaker / future per-device-tier refinement. T3 versions with no other signal stay UNKNOWN.

## How the tiers feed R1/R2

- **ORIGINAL** ⇐ software ∉ EDITOR set AND make/model present (T1/T2). T1 outranks T2 when choosing the canonical original in a cluster.
- **DESCENDENT** ⇐ software ∈ EDITOR set, inside a cluster that has ≥1 camera-authored original.
- **UNKNOWN** ⇐ T3 / no make/model / no usable signal / ambiguous cluster.

## Open items for owner

1. Confirm / edit the EDITOR set above (the one decision that matters most).
2. Anything in the UNKNOWN tail to treat as editor beyond the promotions?
3. OK to treat `make/model`-present + non-editor as ORIGINAL-eligible regardless of the (messy) software string? (recommended)
4. Materialization: keep these as `software LIKE`/`REGEXP` rules inside the R1/R2 SQL, or seed a `classification_software_tier` table? (Leaning rules-in-SQL for now; a table if it needs UI editing later.)
