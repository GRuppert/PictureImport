# Handoff — Baseline scan: perf, crash-resilience, schema tooling (branch `claude1`)

*Active as of 2026-06-18. Read this first on resume. The big body of work from the
2026-06-17/18 sessions is now **COMMITTED** (9 commits on `claude1`, nothing pushed).
Full usage runbook: **`docs/baseline-scan-usage.md`**.*

## Current state

- **Both production drives scanned** into the throwaway DB `pictureorganizer_parallel`
  (via `-Dporg.db.schema`): D: (628,658 files, 0 errors) and E: (500,053 files, 0 errors).
  Prod `pictureorganizer` (~623k rows) is untouched.
- **Full test suite green:** 151 run / 0 fail / 0 errors / 17 skipped.
- **Nothing pushed.** `claude1` is ahead of `master` by 9 commits, all local.
- Uncommitted by design: `scan_telemetry.csv` (scan output), `.claude/settings.local.json`
  (local), `.claude/SCAN-HANDOFF.md` (this file).

## Committed this session (newest first)

```
05937c3 test(scan): fix MediaTest rotation flakiness on fixture mtime
31b0c05 docs(scan): baseline scan usage runbook + cold-cache helper
8b0a880 chore(scan): drop per-file EXIF Meta debug print
0a1d2a8 feat(db): index media_file_version.filehash + V5 RAW-not-STRIPPED data fix
7a72200 feat(db): -Dporg.db.schema override for throwaway/parallel runs
a4ff01d feat(scan): streaming parallel pipeline, profiler, per-file crash resilience
4e95e20 perf(scan): collapse double file read; share buffer for hash+EXIF
4128b22 fix(hash): guard cyclic/runaway IFD recursion in TIFF parse
f66090e fix(hash): guard MP4 0-byte/truncated infinite loop
```

Highlights:
- **Crash family fixed.** MP4 0-byte infinite loop; TIFF cyclic/runaway IFD recursion
  (Sony ARWs with corrupted MakerNote → StackOverflow). The TIFF guard is a visited-offset
  Set + MAX_IFDS=4096 cap; well-formed files are byte-identical (ExifBufferEquivalenceTest).
  Belt-and-suspenders: the folder loop wraps per-file work in `catch(Throwable)` so the
  inline-compute fallback (DB thread) can't take the run down. Tests: `TIFFHashCycleTest`,
  `MP4HashTruncationTest`.
- **Verified on the real files:** `…D5C05213.ARW` / `…D5C05214.ARW` hash to their correct
  media identity (matches the hash in their filename); only the MakerNote metadata is
  corrupt, the raw image is intact.
- **filehash index ships via `@Index` on the entity** (the "Option #1" path), plus Liquibase
  V5 (`indexExists`/MARK_RAN) + RAW-not-STRIPPED data fix. Fresh `--create-schema` DBs now get
  the index automatically — the old manual `CREATE INDEX` interim step is gone.

## ⛔ Liquibase-bootstrap (old "Option #2") — investigated and REJECTED

Making `bootstrapSchema()` run the master changelog does NOT work: the changelog is a
**historical narrative**, never executed by anything (prod was built by raw SQL, fresh DBs by
hbm2ddl, tests by H2 hbm2ddl). Running it from empty throws — `v2-create-media-file-version`
does `CREATE TABLE … SELECT parent_id … FROM media_file_old`, but V1's `media_file` column is
`parent`, not `parent_id`, and V2 is a data-migration replay assuming populated V1 tables.
Proper Liquibase-owned bootstrap would need a consolidated "create current schema" changeset
(DDL dumped from live prod), NOT a V1→V5 replay. Not pursued — `@Index` covers the actual need
(idx_mfv_filehash on fresh bootstraps). See memory `project_liquibase_changelog_not_executable`.

## Measured performance (full production scans, 20-core box, parallel read=3 inflight=4096)

| drive | files | wall | files/s | MB/s | hash ms/file | peak heap |
|---|---|---|---|---|---|---|
| D: | 628,658 | 5.93 h | 29.4 | 461 | 13.8 | 28.3/30.7 GB (92%) |
| E: | 500,053 | 5.26 h | 26.4 | 417 | 24.0 | 26.3/30.7 GB (85%) |

Bottleneck is COMPUTE (hashing); E: is more RAW-heavy so ~2× the per-file hash cost. ~10 ms/file
of wall time is unaccounted by the profiler — almost certainly the **per-file commit**
(`mediaFileInstanceDAO.close()` at MediaFileInstanceService:~561, outside the profiled region);
628k/500k individual InnoDB commits. Batching commits is the biggest remaining win BUT it
coarsens the per-file resume granularity (ADR-001) — a design call for the user, not a unilateral
change. Peak heap was tight on D: (92%); a lower `inflight.mb` buys headroom for ~free.

## Open / pending

- **Push / open a PR** for `claude1` (9 commits) — not yet done; user hasn't asked.
- **Prod-vs-parallel comparison SQL** (join `pictureorganizer` vs `pictureorganizer_parallel`
  on filehash; diff mediaHash / exif_hash / invalid_reason) — requested earlier, NOT written.
- **Optional:** make the `ScanPipeline` compute-worker `catch(Throwable)` (~line 236) log the
  file path — currently silent; a worker-only failure only surfaces if the inline retry also
  fails. Low priority.
- **Commit-batching vs resumability** decision (see perf note) if more scan speed is wanted.
- **Backlog (pre-existing):** `VID DAMAGED` investigation; xstream `Unsafe` build warning
  (launch4j); inventory walk (`BaselineScan:117` `Files.find`) is fail-fast on an unreadable
  dir — per-folder processing is tolerant, but the upfront walk aborts the whole scan on one
  AccessDenied (run elevated, or switch to walkFileTree+visitFileFailed if it bites).

## Environment / how to run

> Full runbook: **`docs/baseline-scan-usage.md`**.

- **JDK 25** runtime. Local **MySQL** (`picture`/`picture`); client at
  `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe` (not on PATH; call full path, and
  from the Bash tool quote without the leading `&`).
- Build: `mvn -q package -DskipTests`. Jar: `target\pictureOrganizer-3.0-SNAPSHOT-jar-with-dependencies.jar`.
- Parallel scan of a drive into the throwaway DB (prod untouched), e.g. E::
  `java -Dporg.db.schema=pictureorganizer_parallel -Dporg.scan.parallel=true
   -Dporg.scan.read.threads=3 -Dporg.scan.inflight.mb=4096 -Dporg.scan.profile=true -cp "<jar>"
   org.nyusziful.Main.BaselineScan E:\Photo --create-schema --register-drive`
  (`--register-drive` required for a new volume; `--create-schema` is an idempotent no-op on an
  existing DB). The filehash index is created automatically now.
- Ad-hoc hashing of one file (debug): compile a tiny class against the jar calling
  `MediaFileHash.getHash(File)` — but **hardcode non-ASCII paths in UTF-8 source** (`javac
  -encoding UTF-8`); passing them as Bash args mangles characters like `ő` → file-not-found.

## Conventions / gotchas

- Don't chain Bash with `&&`/`;` — separate calls. Single-quote Windows paths. **Don't commit
  without asking.** `Co-Authored-By: Claude Opus 4.8 (1M context) <noreply@anthropic.com>`.
- **Hash/parser machinery is sensitive** (user has corrected unilateral changes) — MEASURE
  before optimizing, present options, lean on the exact-hash tests, verify empirically. This
  session's "EMPTYHASH" scare was a path-mangling artifact; the "MediaTest regression" was a
  pre-existing fixture-mtime flake — both only resolved by actually running things.
