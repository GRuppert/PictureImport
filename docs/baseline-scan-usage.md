# Baseline scan — usage & tuning

Operational runbook for the read-only baseline scan (`org.nyusziful.Main.BaselineScan`).
Covers how to run it, the parallel-scan knobs, recommended settings per machine, the
profiler, and how to benchmark cold reads. Measured reference numbers are at the bottom.

## Build

```
mvn -q package -DskipTests
# After a dependency change use a clean build (a stale fat jar causes
# ClassNotFoundException on the main class):
mvn -q clean package -DskipTests
```
Jar: `target\pictureOrganizer-3.0-SNAPSHOT-jar-with-dependencies.jar`
Runtime: JDK 25. Local MySQL schema `pictureorganizer` (user/pass `picture`/`picture`).

## Run

```
java -cp "target\pictureOrganizer-3.0-SNAPSHOT-jar-with-dependencies.jar" ^
     org.nyusziful.Main.BaselineScan <root> [options]
```

Arguments:
| arg | meaning |
|---|---|
| `<root>` | folder to scan (required) |
| `--register-drive` | register the drive letter if not already in the DB |
| `--create-schema` | bootstrap the schema on a fresh DB (`hbm2ddl=update`) before scanning |
| `--force` | re-process every file even if size+mtime are unchanged (normally unchanged files are skipped) |
| `--sample <pct>` | sample mode: process every Nth file and extrapolate (single-file path; no parallel pipeline) |
| `--original` | mark scanned versions as originals (sidecar JPG↔RAW pairing) |

Telemetry: one CSV line per run is appended to `scan_telemetry.csv` in the working dir.

### Test run against a throwaway DB (don't touch prod)

`-Dporg.db.schema=<name>` points the scan at a different MySQL schema. Combine with
`--create-schema` to create it (with the right collation) and build the tables on the fly:

```
java -Dporg.db.schema=pictureorganizer_test -Dporg.scan.parallel=true ^
     -cp "target\...-jar-with-dependencies.jar" ^
     org.nyusziful.Main.BaselineScan E:\DryRun --create-schema --register-drive
```

Prod (`pictureorganizer`) is untouched. The name is restricted to `[A-Za-z0-9_]`. Without
`--create-schema` the run validates against an existing schema and fails fast if it's absent
(so a typo can't silently write to prod). To wipe a test DB between runs:
`DROP DATABASE pictureorganizer_test;` then re-run with `--create-schema`.

## Parallel scan (the fast path)

Full mode can run a bounded **read → compute → DB** pipeline: reader threads read file
bytes, compute threads do hash + EXIF, and the single DB thread does resolve + write.
Hash + EXIF (the "COMPUTE" stage) is ~85% of per-file cost and has no DB dependency, so
running it across files is where the speed-up comes from. Enabled with a system property,
**full mode only** (not `--sample`):

| `-D` property | default | what it does |
|---|---|---|
| `porg.scan.parallel=true` | off | enable the streaming pipeline |
| `porg.scan.read.threads=N` | `2` | **reader threads — size to storage** (the spindle-sensitive knob) |
| `porg.scan.compute.threads=N` | CPU cores | hash + EXIF worker threads — size to cores |
| `porg.scan.inflight.mb=N` | `1024` | **memory budget for buffered files (MB)** = backpressure. Bounds total bytes read-but-not-yet-hashed, so large videos can't blow the heap. Raise for more read-ahead on big-RAM boxes. |

The reader and compute stages are decoupled by a bounded queue, so backpressure balances
them automatically: on slow storage the readers gate and compute idles (correct, you're at
the disk floor); on fast storage the readers keep the queue full and compute saturates cores.
A pipeline miss (file ≥ 2 GB, read/compute error, or a file not in the walk) falls back to
inline compute — correctness never depends on the pipeline.

### Recommended settings per machine

| machine | command additions | expected |
|---|---|---|
| **multi-disk array** | `-Dporg.scan.parallel=true -Dporg.scan.read.threads=3` (or 4) | ~5–6× vs serial |
| **single disk** | `-Dporg.scan.parallel=true -Dporg.scan.read.threads=1` (or 2) | ~2× (disk-bound; 1 sequential reader avoids seek-thrash) |
| **SSD** | `-Dporg.scan.parallel=true` (default read=2) | ~4× |

`read.threads` should roughly match how many concurrent reads the storage services well
(≈ spindle count for an array; 1–2 for a single disk). Over-reading a single spindle causes
seek-thrash; under-reading an array leaves throughput on the table. Even a wrong setting still
beats serial — it degrades gracefully, never regresses.

Example (array, cold):
```
java -Dporg.scan.parallel=true -Dporg.scan.read.threads=4 ^
     -cp "target\...-jar-with-dependencies.jar" ^
     org.nyusziful.Main.BaselineScan E:\Photos --force
```

## Profiling

`-Dporg.scan.profile=true` prints a per-stage breakdown at the end (hash / exif / db
resolve / db write / folder read, plus COMPUTE-vs-DB totals and an estimated pipeline
ceiling). Zero cost when off. In parallel mode the per-file hash/exif lines reflect
join-wait, not work — read the end-to-end `files/s` line instead.

## Benchmarking cold reads

The OS file cache makes a second run read from RAM. The real library (>> RAM) is always
effectively cold, so to get representative numbers, purge the standby cache before each cold
run. Requires an **elevated** shell (`SeProfileSingleProcessPrivilege`):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File "dropcache.ps1"
```
Expect `Standby cache purged OK`. Sanity check it worked: the next run's `hash` stage (serial)
or MB/s should drop to cold levels (~100 MB/s on a single HDD vs ~600+ warm). Re-purge before
every cold measurement — one scan re-warms the cache.

## Reference numbers (dry-run set, 391 files, 20-core box)

| volume / config | total | files/s | MB/s |
|---|---|---|---|
| F: SSD, serial | 32.2 s | 12.2 | 167 |
| F: SSD, parallel (read=2) | 7.9 s | 49.2 | 677 |
| E: 3-disk array, serial (cold) | 49.6 s | 7.9 | 108 |
| E: array, parallel read=1 (cold) | 22.1 s | 17.7 | 243 |
| E: array, parallel read=4 (cold) | 8.8 s | 44.6 | 613 |

Memory stayed flat (~0.5–1 GB peak) in all parallel runs thanks to the bounded queue.

## Related

- Schema bootstrap / migrations: `src/main/resources/db/changelog/` (Liquibase, canonical),
  mirrored manual SQL in `src/main/resources/SQL/`.
- The `idx_mfv_filehash` index (V5) is required for the per-file `filehash` lookup not to
  become a full table scan as the DB grows.
