# File integrity and identity — design

## Problem

A personal photo archive with:

- ~300k files across many drives, backups of backups.
- Multiple byte-distinct copies of the same content — damaged, Lightroom re-exports, metadata-only variants, genuine content variants (spot cleaning, brightness mods, crops).
- No edit history: porg is two weeks old, the archive is a decade old.
- porg will modify files going forward (XMP writes); integrity must work across those writes.

For any file on disk we need to answer:

1. Which `MediaFileVersion` is this? (**identity**)
2. Has it changed since porg last wrote it? (**integrity**)
3. Can it still be reconciled if the DB is lost? (**durability**)

## Design: three layers, three jobs

| layer | role | what it survives |
|---|---|---|
| **DB** | fast index, mutable | process restart, steady-state lookups |
| **XMP `porg:` block** | portable identity carried in the file | DB loss, copy across drives, Lightroom round-trip |
| **Trailer** `[MAGIC][fullHash]` | self-contained bytewise integrity attestation | DB loss + XMP stripping (DR only) |

Each layer is independent. Any one missing, the others still function.

### DB layer

Already exists. Relevant entities:

- `Image` — content identity. `odid` = mediaHash, `originalFileHash` / `bestimateFileHash` for canonical fullHash tracking, `parent`/`children` = content-variant tree, `valid` + `correctHash()` for fixable identity.
- `MediaFile` — logical file, `mainMediaFile` pairs RAW+JPG.
- `MediaFileVersion` — byte-distinct state, `filehash` (fullHash) + `size` + `parent` chain + `invalid` flag.
- `MediaFileInstance` — physical copy on a `Drive` (with `backup` flag), unique on `(folder, filename)`, `dateMod` as mtime cache.

No schema change needed for the core model. One field to add: `MediaFileInstance.lastVerifiedHashAt` so integrity sweeps are resumable and prioritizable.

### XMP `porg:` block

Mandatory on every version write. Carries everything needed to rebuild the DB from files alone:

- `porg:mediaHash` — pixel-data hash, identity anchor.
- `porg:versionId` — stable UUID for the `MediaFileVersion`.
- `porg:imageId` — stable UUID for the `Image`.
- `porg:parentVersionId` — version-chain link; null for discovered originals.
- `porg:originalFilename`, `porg:dateStored`, `porg:originalityScore` — provenance.

XMP survives Lightroom / Photoshop / Preview round-trips. `versionId` alone is opaque without the DB, but the full `porg:` block is self-describing: DB-gone means "scan every file, parse XMP, repopulate" — boring, feasible, documented.

### Trailer (optional, format-scoped)

`[MAGIC][MD5(bytes[0..length-N])]` appended after all other writes. Written last so the hash covers the XMP block we just wrote.

Purpose: the one thing XMP can't hold — a hash of the complete file *including* its own XMP, because of the chicken-and-egg.

Scope:

- **JPEG** — safe, post-EOI trailers are standard-tolerated. Implement first.
- **MP4** — post-MDAT mostly safe, needs dedicated player/app tests before shipping.
- **TIFF, RAW, HEIC** — skip. Compatibility risk > DR value. Rely on XMP + periodic DB-fullHash verify instead.

Semantics:

- Trailer missing → silent. External tools strip it; this is common and means nothing.
- Trailer present and matches → DR integrity confirmed.
- Trailer present and mismatched → real corruption / bit-flip signal, investigate.

Non-goal: tamper detection. MD5 with no secret is corruption-evidence only. Adversarial integrity would need HMAC or a signature; not the threat model.

## Scanner lookup order

When a file appears in a watched tree or during a bulk scan, identify via fallbacks of increasing cost:

1. `MediaFileInstance(folder, filename)` with matching `(size, mtime)` — microseconds, steady-state.
2. Parse XMP, read `porg:versionId` — small read, DB lookup. Covers rename / move / copy-in.
3. `MediaFileVersion.filehash` — full file hash, DB lookup. Covers XMP-stripped but byte-identical files.
4. `Image.mediaHash` — media-data hash, DB lookup. Covers re-exported files with same pixels, different wrapper.
5. Miss → new `MediaFileVersion`, possibly new `Image`.

## Reconciling the legacy archive

Pre-porg files have no `porg:` block, no trailer, no history. Ingest is **scan-only — move nothing until the DB has a complete picture**.

For each `mediaHash` group (same pixels, N byte-distinct copies):

- Every copy becomes its own `MediaFileVersion`. Do not merge EXIF into a "canonical" file — JPEG EXIF is TIFF-format with absolute IFD offsets, and re-packing risks invalidating pointers. Preserve every byte-distinct copy as a row; the DB is the archive.
- Score each version for originality. All signals parseable at scan time:
  - EXIF `Software` empty or camera-native.
  - EXIF `ModifyDate == DateTimeOriginal`.
  - No `xmpMM:History` or only a single camera-ingest entry.
  - Filename matches camera pattern (`DSC_####`, `IMG_####`, `_MG_####`, etc.).
  - Largest `size` in the group (JPEG re-encode shrinks).
  - Structural validity (`exiftool -validate`, `ffmpeg -v error`) — failures flip `MediaFileVersion.invalid = true`.
- Canonical = highest-scoring version. Write its fullHash into `Image.bestimateFileHash`. Log ties with a deterministic tie-breaker (lowest `dateStored`, shortest path) and flag for human review.
- Non-canonical versions stay as frozen archive rows — evidence, not candidates.

Sequence between pre-porg versions is unrecoverable; score for originality instead. From the first porg write forward, the `MediaFileVersion.parent` chain + `dateStored` give real sequence.

## Backup and integrity model

- **Clean pool** = one `MediaFileInstance` per canonical `MediaFileVersion`, on the primary drive.
- **3-2-1 replicates only the clean pool** to two `Drive(backup=true)` drives. Each replica is its own `MediaFileInstance`, `filehash`-verified on arrival.
- **Non-canonical versions** keep a single cold-archive instance each. Don't multiply evidence across backups.
- **Sync fast-path**: `(size, mtime)` per instance. Covers the "nothing changed" case cheaply.
- **Integrity sweep**: scheduled rehash pass against `MediaFileVersion.filehash`. Catches bitrot and single-bit-flips that size/mtime miss. Prioritized by `lastVerifiedHashAt` — resumable across runs.
- **Mismatch resolution**: multiple instances exist. Majority of matching fullHashes wins; odd one out flagged for repair from a peer. If all disagree, canonical itself may be corrupt — investigate against archive versions.

## Disaster recovery

1. **Drive survives, DB lost** → walk every file, parse `porg:` block, repopulate all four entity types. Verify files against their trailer where present; run a full-hash pass for files without.
2. **Primary lost, backup survives** → restore clean pool. Content-verified on arrival, same as initial sync.
3. **Primary + one backup lost, offsite survives** → same, from offsite.

The XMP `porg:` block is what makes step 1 possible at all. The trailer is what makes step 1 *verifiable per-file* without external state.

## Benchmark

`HashSpeedComparisonTest.java`, DSC08806.jpg (3.4 MB), 100 iterations after 5 warmup:

| method                                    | ms/op | vs trailer |
| ----------------------------------------- | -----:| ----------:|
| plain MD5 (streaming full file)           |  8.47 |       30×  |
| trailer read (last 32 B)                  |  0.28 |        1×  |
| structure parse + masked-region MD5       | 66.15 |      236×  |

Caveats: warm cache, single file, post-warmup. Cold-disk numbers are 10–100× worse. Keep as `bench/`, don't run in CI.

The 236× figure is not an argument for the trailer — it's the cost of the zero-out-and-rehash alternative we've dropped. Honest steady-state comparison: DB lookup (µs) vs trailer (0.28 ms) vs full hash (8.47 ms). DB wins whenever it's available.

## Non-goals

- Tamper detection. MD5 is corruption-evidence only.
- A "hash excluding XMP history" fallback. Reintroduces the format-parse cost the trailer was meant to skip, and doesn't survive external rewrites.
- Trailer support for TIFF / RAW / HEIC. Compatibility risk outweighs DR value.
- Recovering temporal sequence for pre-porg versions. Score for originality instead.

## Open decisions

- **Trailer present but fullHash mismatch**: log loudly, consult DB, fall through to peer-instance comparison. Quarantine vs repair-from-peer policy undecided.
- **Trailer missing for a DB-known file**: rebuild silently on the next porg-managed write. External round-trips are common; not an alarm.
- **MP4 trailer compatibility**: dedicated test across common players / apps before shipping.
- **`MediaFileVersion.originalityScore`**: store the score + signal-breakdown JSON (auditable), or compute on demand. Recommendation: store.
- **Build order**: XMP `porg:` block first (unblocks DB rebuild, scanner tier 2, DR). Trailer for JPEG second. MP4 trailer deferred until tested.
