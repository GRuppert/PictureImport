---
phase: 01-scaffold-audit
plan: 03
subsystem: gap-report-audit
tags: [audit, hashing, report, append-only]
requires:
  - "01-01: REPORT.md scaffolded with AUD-01-BODY sentinel"
  - "01-02: REQUIREMENTS.md AUD-01 reworded to distributed-three-hash framing"
provides:
  - "REPORT.md § AUD-01: Hashing — Present/Missing/Broken audit body"
affects:
  - .planning/M1-gap-report/REPORT.md
tech_stack:
  added: []
  patterns:
    - "single-writer append at HTML-comment sentinel"
    - "path:line citation style (CONCERNS.md analog)"
    - "(D-NN) decision back-references (PITFALLS.md Current Project Rules analog)"
key_files:
  created: []
  modified:
    - .planning/M1-gap-report/REPORT.md
decisions:
  - "Cited TIFFHash.readDigest at :355 (method head) rather than :355-380 hint range — single-line method declaration, range hint was research drift"
  - "Added JPGHash.readDigest method-head citation (:481) alongside the :519 exifHash assignment for navigability"
  - "Added MediaFileInstanceService.readMediaFileInstance range :398-433 in the Descendent-signal Missing bullet to anchor 'no branch on metaHash≠odid' claim"
  - "Open question for Phase 2 Strategy: exifHash persistence — column on Image vs new entity. Both are mechanically minor; trade-off is whether exifHash is conceptually a property of the Image (mediaHash key) or of the MediaFileVersion (per-version metadata that may differ across copies). Defer to Phase 2."
metrics:
  duration: ~12m
  tasks_completed: 1
  files_modified: 1
  completed_date: 2026-04-25
---

# Phase 01 Plan 03: AUD-01 Hashing Audit Summary

Populated `.planning/M1-gap-report/REPORT.md § AUD-01: Hashing` with a Present / Missing / Broken audit of the content-hashing pipeline anchored to 17 `path:line` citations from `src/main/java/org/nyusziful/pictureorganizer/**`, framed as distributed three-hash identity (`fullHash`→`MediaFileVersion.filehash`, `mediaHash`→`Image.odid`, `exifHash`→missing) per D-01/D-02/D-12.

## Citations Made

All anchors verified live against the working tree before edit:

**MediaFileHash.java**
- `:26` — `EMPTYHASH` constant (sentinel for failed hashes)
- `:75-120` — cache record, `keyFor`, `getHash` cache miss/hit logic
- `:144` — `MediaFileHash#compute`, fullHash assignment
- `:163-185` — `MediaFileHash#getDigest` per-type dispatch (TIFF/JPG/MP4)

**JPGHash.java**
- `:481` — `readDigest` method head (added as navigability anchor)
- `:519` — `imageDTO.exifHash = MediaFileHash.processHash(digest)`

**TIFFHash.java**
- `:29-155` — `getPointers` (IFD `StripOffsets`/`TileOffsets` walk)
- `:355` — `readDigest` wrapper method head

**MP4Hash.java**
- `:39-100` — `readDigest` `mdat` atom box-walk

**DTO/ImageDTO.java**
- `:11-13` — `mediaHash`, `exifHash`, `fullHash` fields

**DAL/Entity/MediaFileVersion.java**
- `:23-24` — `@Column(name = "filehash")`
- `:101-106` — `equals` with `filehash + size` fallback + TODO at line 105

**DAL/Entity/Image.java**
- `:14-25` — table declaration with `@UniqueConstraint(columnNames = {"odid", "type"})`; `@Column(name = "odid")` at `:24`
- `:60-61` — `@Column(name = "orig_exif") private byte[] exif`

**Service/MediaFileInstanceService.java**
- `:398` — `MediaFileHash.getHash(filePath.toFile())`
- `:405` — `new Image(imageDTO.mediaHash, …)`
- `:428` — `createMediaFileVersion(…, imageDTO, …)` (passes `imageDTO.fullHash`)
- `:398-433` — span for the absent metaHash≠odid Descendent-signal branch

**Service/Hash/HashToFile.java**
- `:19` — CLI text-file dump of `mediaHash` + `exifHash`

**Service/Hash/VerifyHash.java**
- `:36` — CLI compare of `exifHash` (cited only in the Missing bullet's call-site enumeration)

## Anchor Drift Observed

- **TIFFHash.readDigest** — research hint was `:355-380`. Verified: the method declaration is on `:355` and runs through `:380`, so the range is accurate. Cited as `:355` (method head) for parity with the JPGHash citation style; the body was not excerpted (one-line summary sufficient per D-28).
- **MediaFileHash.compute** — research hint was "around `:144`". Verified exact: `imageDTO.fullHash = processHash(md5Digest.digest());` is line 144.
- **MediaFileVersion.equals** — research hint placed the `//TODO for broken files this might be not ok` at line ~105. Verified: the TODO is on line 105 (end-of-statement comment in the boolean expression). The 4-line excerpt in the Broken bullet uses the actual current source verbatim, including the `(filehash != null && filehash.equals(other.filehash))` null-safe form (which is slightly more defensive than the `Objects.equals` form sketched in the plan template — adopted current source).

No `path#method` fallback was needed; all numeric anchors verified within ≤1 line of the research hints.

## Acceptance Grep Results

| Check | Required | Actual |
|---|---|---|
| `<!-- AUD-01-BODY -->` consumed | 0 | 0 |
| Sibling AUD-0[2-8] sentinels intact | 7 | 7 |
| `### AUD-01: Hashing` H3 | 1 | 1 |
| `path:line` citations in AUD-01 body | ≥8 | 17 |
| Required-token matches (`D-01/D-02/D-12`, `EMPTYHASH`, `MediaFileVersion.filehash`, `Image.odid`, `(odid, type)`, `orig_exif`, `exifHash`, `ImageDTO`, `MediaFileHash`, `JPGHash`, `TIFFHash`, `MP4Hash`, `HashToFile`, CONCERNS entry name, TODO excerpt) | all present | 24 hits |
| `Pitfall 1` / `per Pitfall` (negative) | 0 | 0 |
| Phase-2 insertion markers intact | 2 | 2 |

## Deviations from Plan

None. The plan's template was adopted with two minor improvements:
1. Added a `MediaFileHash#compute` / `MediaFileHash#getDigest` method-name qualifier per Landmine 2 (hot-drift insurance). The line numbers were live-verified, so this is belt-and-suspenders.
2. Used the **current** source text for the `MediaFileVersion.equals` excerpt (`(filehash != null && filehash.equals(other.filehash))`) rather than the plan template's sketch (`Objects.equals(getFilehash(), other.getFilehash())`). The current source is what AUD-03 will eventually need to flag; preserving the actual form keeps the audit honest.

## Open Decisions Passed to Phase 2

- **exifHash persistence closure direction (D-12 follow-on):** column on `Image` vs new entity. Both are mechanically minor diffs (one schema migration + one write-path assignment in `MediaFileInstanceService.readMediaFileInstance` near `:405`). The choice is conceptual:
  - **Column on `Image`** — treats `exifHash` as a property of the mediaHash-keyed identity (the `(odid, type)` row). Simpler. But: a single `Image` row can have multiple `MediaFileVersion`s, each potentially with a different `exifHash` if the EXIF was rewritten between versions — so a column on `Image` only stores the first-seen value, defeating the Descendent-signal use-case.
  - **Column on `MediaFileVersion`** — per-version `exif_hash` column alongside `filehash`. Captures the EXIF-rewrite-as-Descendent signal natively (the metaHash≠odid case in the Missing bullet). Slightly larger surface (every version row has the column, even when EXIF didn't change).
  - **Recommendation for Phase 2 Strategy:** column on `MediaFileVersion`, because the entire reason to persist `exifHash` per D-12 is the Descendent-signal use-case — and that use-case requires per-version values.

- **`MediaFileVersion.equals` distributed-identity retrofit:** flagged as Broken in AUD-01, cross-listed to AUD-03. Phase 2 needs to decide whether the `id == -1` fallback is even desirable in a world where the equality contract should respect distributed identity, or whether unsaved-version equality should be deferred to a separate explicit `isSameContent(MediaFileVersion)` method.

## Self-Check: PASSED

- File `.planning/M1-gap-report/REPORT.md` exists and contains `### AUD-01: Hashing` populated body.
- Commit `aeba1b0` exists in `git log` on branch `claude1`.
- All acceptance grep checks pass (table above).
