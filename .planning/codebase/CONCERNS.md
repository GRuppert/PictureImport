# Codebase Concerns

**Analysis Date:** 2026-04-19

PictureImport is mid-refactor (the "import orchestrator refactor, Phases 1–4" documented in `.claude/HANDOFF.md`). Several concerns below are the drivers of that refactor.

## Tech Debt

### Mid-flight refactor — Phase 1 uncommitted, Phases 2–4 outstanding
- Issue: `.claude/HANDOFF.md:1-361` documents a four-phase refactor. Phase 1 is done in the working tree but **not committed** (HANDOFF lines 3-24). Phases 2–4 (extract `XmpStore`, push integrity into `XmpStore.update`, make `importFile` idempotent) are pending.
- Files modified in working tree per `git status`: `src/main/java/org/nyusziful/Main/ImportService.java`, `src/main/java/org/nyusziful/Main/HashChecker.java`, `src/main/java/org/nyusziful/Main/FolderWatchService.java`, `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java`, `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java`, `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java`, `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java`, `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java`, `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java`.
- Impact: `ImportIntegrationTest.happyPath_importThenEditMetadataThenAmendHistory` is red at `src/test/java/org/nyusziful/Main/ImportIntegrationTest.java:99-100` ("porg:XmpIntegrity must verify right after import"). Every caller writing XMP must remember to call `JPGHash.writeXmpIntegrity` afterwards — convention-only; `addXmpHistoryEvent` does not do it.
- Fix approach: land Phases 2–4 per HANDOFF (introduce `XmpStore`, make `update()` recompute integrity as a post-condition, rewrite `importFile` as an idempotent state machine, delete `writeHistory`). One commit per phase.

### `ImportService.writeHistory` is a half-reimplementation of `MediaFileInstanceService.readMediaFileInstance`
- Issue: `src/main/java/org/nyusziful/Main/ImportService.java:47-79` persists `Image -> MediaFileVersion -> MediaFile` directly, bypassing `MediaFileInstanceService.readMediaFileInstance` at `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java` (~line 415-430). Wrong name (persists entities, doesn't write history), de-dupes nothing, never creates a `MediaFileInstance`, leaves `cameraMake`/`cameraModel`/`dateTaken` null despite `ExifService.readMeta(file, ZoneId)` being available.
- Impact: re-running `importFile` on an already-imported file throws a `UNIQUE(odid, type)` violation because `writeHistory` always `em.persist(new Image(...))` at `ImportService.java:56-57`. No idempotency.
- Fix approach: HANDOFF Phase 4 — delete `writeHistory`, have `importFile` delegate persistence to `MediaFileInstanceService.readMediaFileInstance`.

### Double file read per import
- Issue: `src/main/java/org/nyusziful/Main/ImportService.java:120` calls `MediaFileHash.getHash(file)`, then `writeHistory(file, imageHash)` at line 127 calls it *again* at `ImportService.java:48` — a second full-file digest pass.
- Impact: O(filesize) wasted I/O per import — for JPG ~8 ms; for future RAW/MP4 support (30 MB – GB) catastrophic.
- Fix approach: Phase 1 added a `ConcurrentHashMap<CacheKey, ImageDTO>` cache in `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:75-120` — second call now hits cache. Confirm no `forceCalc=true` on the redundant call; `writeHistory` goes away entirely in Phase 4.

### TODO/FIXME markers (31 hits)
Notable production-side:
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:112` `//TODO use it` on `addBackupExif(File, boolean)` — suggests incomplete consolidation.
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:224` `//TODO kills it` beside `if (ifdTag.tagId == 37500) recognizedSubDirs.add(ifdTag); //MakerNote`. Recursing into MakerNote is flagged catastrophic. Live in-production hazard for RAW scanning.
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:235` `//TODO this is missing`.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/JPGMediaFileInstance.java:30` `//TODO this should be a new Version`.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DBConnection.java:46` `//TODO need to implement as a background task`.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:105` `//TODO for broken files this might be not ok` — equality wrong for corrupt files.
- `src/main/java/org/nyusziful/pictureorganizer/Main/PictureOrganizer.java:52` `// TODO check running task - stop - wait for commit`.
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:27` `//TODO handle it!` on ExifTool chunk batching.
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java:170` `//TODO thmbnail meta should be separated`.
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java:366, 396`.
- `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/MediafileDAOImplLocal.java:11` `//TODO from global param`.
- Fix approach: triage — TIFFHash MakerNote and `MediaFileVersion.equals` are correctness risks; rest is polish.

### Empty exception catch blocks (19 files)
- Production hot-path offenders:
  - `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:548-549` — `readDigest` swallows all; corrupt JPEG yields silent `mediaHash == null`.
  - `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:376-378` — same.
  - `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java:98-99` — same.
  - `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:156-158` — `getDigest` failures swallowed with commented-out `errorOut("Hash", e)`.
  - `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:184-185, 197-198, 226-227, 238-239` — ExifTool reader threads silently discard `IOException`.
- Impact: hashing failures produce a quietly-incorrect result that downstream identity lookups treat as real. Hash-based identity collision waiting to happen.
- Fix approach: minimum `LOG.warn("context", e)`; decide per site: propagate / sentinel / log-and-continue.

### 125 `System.out.println` / `e.printStackTrace` calls across 26 production files
- Highest density: `src/main/java/org/nyusziful/pictureorganizer/Main/PresetUseCases.java` (49), `src/main/java/org/nyusziful/pictureorganizer/DAL/DBConnection.java` (4), `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/MainController.java` (6).
- Impact: no structured logging, no filtering, noisy tests.
- Fix approach: mechanical sweep to `LOG.debug(...)` / `LOG.warn(..., e)`.

### Typo in package path: `UI/Contoller`
- `src/main/java/org/nyusziful/pictureorganizer/UI/Contoller/` should be `Controller`. Carried through to the package name so renaming cascades into imports and FXML `fx:controller=` references.
- Fix: IDE package refactor on a dedicated branch.

### `readMediaFileInstance` copy-paste bug
- `src/main/java/org/nyusziful/pictureorganizer/Service/MediaFileInstanceService.java:420` and `:423` call `MediaFileService.getInstance().getMediafileByImage(imageDTO.mediaHash, imageDTO.type, meta.shotnumber)` twice with identical arguments; the second overwrites the first. HANDOFF lines 283-288 call this out.
- Fix: delete line 423, use the `fromDB` captured at 420. Out of scope per HANDOFF line 285.

### Magic strings for `whatToSave` flags
- `Set<String>` holding `"image"`, `"version"`, `"mediaFile"`, `"instance"` in `MediaFileInstanceService.readMediaFileInstance`. HANDOFF 283-284.
- Fix: `EnumSet<DirtyFlag>`. Deferred.

### `MediaFileVersion.equals` self-inconsistent for transient entities
- `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/MediaFileVersion.java:105`: two transient objects (`id == -1`) with `null` filehash compare as not-equal; one transient + one persisted with matching `(filehash, size)` compare as equal. Out of sync with `hashCode`.
- Fix: align `equals`/`hashCode`; decide stable identity for transients (e.g. UUID field).

### `JPEGSegment.id` uses fragile 6-byte string prefix comparisons
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:136, 179, 182, 185` compare `segment.getId().equals("Exif\0\0")`, `BACKUPID`, `BACKUP_EST_ID`, `"http:/"`. The `"http:/"` case is a 6-byte prefix of the full 29-byte XMP namespace identifier, truncated because `readAPP` reads exactly 6 header bytes at `JPGHash.java:277-278`. Any future APP1 beginning with those bytes is mis-identified.
- Fix: classify APP1 by the full 29-byte namespace or use an `APP1Kind` enum computed once in `readAPP`.

### `JPGHash.addBackupExif` non-atomic multi-move on Windows
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:113-162` writes `file.new`, then `Files.move(file, file.bak)`, then `Files.move(file.new, file)`. Both moves are non-atomic across the crash window between them. Dying between them leaves original at `.bak`, new at `.new`, nothing at `file`.
- Fix: single `Files.move(tmp, file, REPLACE_EXISTING, ATOMIC_MOVE)`; only then create the `.bak` sidecar (or skip since BACKUPID now lives in-file).

## Known Bugs

### `porg:XmpIntegrity` stale immediately after import
- Symptoms: `src/test/java/org/nyusziful/Main/ImportIntegrationTest.java:99-100` — `JPGHash.verifyXmpIntegrity(file)` returns false after `importFile`.
- Files: `src/main/java/org/nyusziful/Main/ImportService.java:127-134`.
- Trigger: orchestrator writes `porg:ImageHash`, then `writeXmpIntegrity`, then `addXmpHistoryEvent` -> `XmpHistoryWriter.writeXmpToImageViaExifTool` rewrites the XMP packet *without* updating `porg:XmpIntegrity`.
- Workaround: none interim — red is expected until HANDOFF Phase 3.

### `validateAgainstBackupExif` computes a comparison and throws it away
- Symptoms: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:190` does `Arrays.equals(hash.exif, backup);` and discards the return value.
- Files: `JPGHash.java:190-191`.
- Impact: at best dead code. At worst the author meant to verify `hash.exif` vs `backup` and forgot to wire the result.
- Workaround: none — call sites rely on line 191's `Arrays.equals(exif, backup)`. Audit the method's contract; delete 190 or fix semantics.

### `HashChecker` has no production wiring
- `src/main/java/org/nyusziful/Main/HashChecker.java:10-16` has a single implementation: the lambda in `src/test/java/org/nyusziful/Main/FolderWatchImportTest.java:66`. No production site wires this.
- Trigger: starting the watch service from the real UI.
- Fix: wire through `PictureOrganizer`/`MainController`.

### `importFile` silently succeeds when ExifTool fails
- `src/main/java/org/nyusziful/Main/ImportService.java:132-142` catches `IOException | XMPException` and bare `RuntimeException` from `ExifService.addXmpHistoryEvent`, logs a warning, returns `true`. Import reports success though the `xmpMM:History` IMPORT entry was never written.
- Trigger: ExifTool not on PATH, wrong ExifTool, transient spawn failure.
- Fix: HANDOFF Phase 3 drops the ExifTool shell-out entirely.

### `exifTool` reader threads race with `waitFor()`
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:167-206` spawns two unbound reader threads for stdout/stderr, then calls `p.waitFor()` without joining them. Short messages may be missed; under concurrent callers, the returned `lines` list can be incomplete.
- Impact: flaky `readFileMeta` parsing; silently wrong `Meta` records.
- Fix: `ProcessBuilder.redirectErrorStream(true)` + single blocking reader, or explicit `thread.join()` after `waitFor`.

## Security Considerations

### Path traversal / symlink following during folder walks
- `src/main/java/org/nyusziful/Main/FolderWatchService.java:112-114` resolves `watchDir.resolve(context())` from a raw `ENTRY_CREATE` path, then reads the file. A symlink planted inside `watchDir` redirects `MediaFileHash.getHash` to arbitrary filesystem locations. `isJpeg` (`FolderWatchService.java:155-159`) only checks `isFile()` and extension.
- Mitigation: none.
- Recommendation: canonicalise the resolved path and assert `watchDir.toRealPath()` is a prefix. Reject symlinks unless explicitly allow-listed.

### XXE / external entity risk in XMP parsing
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/XmpAppSegment.java:103-108` (`XMPMetaFactory.parseFromString`) and `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java:104-130` (`XMPMetaFactory.parse(InputStream)`) rely on Adobe XMPCore's default Xerces configuration. A malicious sidecar / embedded XMP with `<!DOCTYPE ...>` and external entity references could trigger local file reads or billion-laughs DoS.
- Mitigation: none explicit.
- Recommendation: audit XMPCore's effective Xerces settings; document the threat model (XMP produced by cameras/trusted editors, not attackers).

### `BACKUPID` replacement overwrites without length check
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:137-141` writes `BACKUPID.getBytes()` (6 bytes) into offset 4..9 of an EXIF segment's buffer. A crafted JPEG with an EXIF segment < 10 bytes overflows `bytes`; AIOOBE is not caught by the outer `catch (IOException)` at line 157.
- Recommendation: assert `bytes.length >= 4 + BACKUPID.length()`; broaden catch to `IOException | RuntimeException`.

### Hash collision handling — MD5 assumed unique
- MD5 everywhere: `MediaFileHash.compute:126`, `JPGHash.readDigest:484`, `JPGHash.writeXmpIntegrity:630`, `MP4Hash.readDigest:42`, `TIFFHash.readDigest:357`. `Image.odid` UNIQUE column; `DivergentImportException` envisioned (HANDOFF 155).
- Accepted non-goal per `.claude/HASH_DESIGN_MEMO.md:68-69` ("MD5 is corruption-evidence only").
- Recommendation: document explicitly. If threat model widens, add parallel `MediaFileVersion.sha256hash` column.

### Shell string concatenation in `DriveService`
- `src/main/java/org/nyusziful/pictureorganizer/Service/DriveService.java:30`: `Runtime.getRuntime().exec("cmd /c vol "+ letter + ":")`. `letter` must be validated upstream.
- Recommendation: assert `letter` matches `[A-Z]`; prefer the array form of `exec`.

## Performance Bottlenecks

### Full-file MD5 on every cache miss
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:122-161` streams the entire file through MD5 on miss. Numbers from `src/test/java/org/nyusziful/pictureorganizer/Service/Hash/HashSpeedComparisonTest.java` (DSC08806.jpg 3.4 MB, warm cache, per HASH_DESIGN_MEMO:118-127):
  - plain MD5 (streaming full file): 8.47 ms/op (30×)
  - trailer read last 32 B: 0.28 ms/op (1×)
  - structure parse + masked-region MD5: 66.15 ms/op (236×)
- Cold-disk cited as 10-100× worse. 300k files × 8 ms = 40 min warm; hours cold.
- Improvement path: trailing `[MAGIC][fullHash]` sidecar per HASH_DESIGN_MEMO:52-69 (JPG first, MP4 later, TIFF/RAW/HEIC never). Deferred per HANDOFF:35. Interim: the `CacheKey(canonicalPath, mtime, size)` cache at `MediaFileHash.java:77` absorbs same-process repeat reads.

### Full-file heap buffer loaded when file < 2 GB
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:133-138` allocates `new byte[in.available()]` when `file.length() < Integer.MAX_VALUE - 5`. For a 2 GB video, ~2 GB of heap. Javadoc at lines 92-99 calls this out.
- Improvement: make `readDigest` contracts streaming (`RandomAccessFile` / `BufferedInputStream` with `mark/reset`).

### TIFF pixel hashing uses `Math.pow(256, i)` per byte
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java:113-120, 125-133` computes `(long)(c * Math.pow(256, i))` in an inner loop.
- Improvement: `(c & 0xFFL) << (8 * i)` or just use `BasicFileReader.readEndianValue`.

### Caller-side JPEG double scan
- `JPGHash.writeImageHash` (`JPGHash.java:586-600`) and `writeXmpIntegrity` (`JPGHash.java:620-646`) each call `JPGHash.scan(file)` — a full JPEG walk — back-to-back. `hasImageHash -> readImageHash -> readPorgString -> scan` also re-scans. A single `importFile` call scans the file >= 5 times.
- Improvement: HANDOFF Phase 2's `XmpStore` performs load -> mutate -> re-hash -> rewrite in one pass. Adopt it.

## Fragile Areas

### Concurrency in `FolderWatchService`
- Files: `src/main/java/org/nyusziful/Main/FolderWatchService.java`.
- Why fragile:
  - `pause()`/`resume()` use `volatile` only (`FolderWatchService.java:49-51`) with a check-then-act at lines 111-119: an event dispatched between `pause()` setting the flag and the worker reading it can still be delivered. `FolderWatchImportTest:167-168` assumes `events.isEmpty()` after pause — a race window exists.
  - `handleNewFile` hard-codes `Thread.sleep(200)` at line 126 to let the OS finish writing. Slow disks / large files / network shares will trip it.
  - `WatchKey.reset()` failure at line 120 exits the loop without notifying the listener.
  - `stop()` closes the watch service and interrupts the thread but does not `join()`.
- Test coverage: only happy-path; no pause-race / slow-writer / parallel-copy / network-share / `reset()`-fail tests.

### Windows file locks across `Files.move` on JPG rewrites
- Files: `JPGHash.java:113-162`, `XmpAppSegment.java:150-205`, `XmpHistoryWriter.java:181-212`.
- Why fragile: on Windows a running watch worker or Explorer preview pane holds a read handle; `Files.move(..., REPLACE_EXISTING)` fails with `AccessDeniedException`. No retry loop.
- Mitigation: pause the watcher before rewrites (`FolderWatchImportTest:124-125` does this); wrap moves in bounded retry for the Explorer case.

### Hand-rolled singletons + test mode toggling
- `JPAConnection.shutdown()`/`resetInstance()`/`setMode(...)` dance in `@Before`/`@After` (`FolderWatchImportTest:57-63, 75-80`; `ImportIntegrationTest:57-71`).
- Why fragile: any test that forgets the `@After` restore leaks TEST mode into siblings; non-deterministic failures.
- Fix: JUnit rule or Spring/Guice scope.

### Two-phase XMP writing: Java -> temp.xmp -> ExifTool
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java:196-212`. Java side builds packet with Adobe XMPCore; ExifTool rewrites APP1. Two tools, two APP1 layouts, two "canonical compact form" definitions. ExifTool may normalise whitespace / field ordering differently than Adobe, desynchronising `porg:XmpIntegrity`.
- Fix: HANDOFF Phase 3 — pure Java via `XmpStore.update`.
- Canary: `ImportIntegrationTest` is currently red exactly here.

## Scaling Limits

### `CacheKey` map unbounded
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:77` — grows per-process. 300k files × ~200 B per DTO ~= 60 MB; fine for one-shot tools, creeps for a long-lived daemon.
- Scaling: access-ordered `LinkedHashMap` with `removeEldestEntry` + `ReentrantLock`. HANDOFF:188-190 notes this.

### XMP APP1 packet 65 KB hard ceiling
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/XmpAppSegment.java:44` — `MAX_PACKET_SIZE = 65504`. `buildApp1Segment` throws `IllegalArgumentException` past this (line 127-130). Each history entry ~= 300-500 bytes -> ~130-200 entries max before hard failure.
- Scaling: ExtendedXMP (chained APP1 segments) or prune/offload oldest to sidecar. Deferred.

### ExifTool process spawn per write
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java:167-206` spawns one `exiftool.exe` per call. 80-200 ms startup cost per invocation. 1000 files × 5 calls = 10 min of process startup alone.
- Scaling: ExifTool `-stay_open` mode, or per HANDOFF Phase 3 drop it for XMP writes entirely.

## Dependencies at Risk

### `com.adobe.internal.xmp`
- `internal` package — Adobe makes no stability guarantee. Transitive through `com.drewnoakes:metadata-extractor` or direct `com.adobe.xmp:xmpcore`.
- Impact: upgrading either breaks `XmpAppSegment.parseOrCreate`, `XmpHistoryWriter.appendHistoryEntry`, all `setProperty`/`appendArrayItem` calls.
- Plan: pin version explicitly in `pom.xml`; wrap XMP access behind `XmpStore` (HANDOFF Phase 2).

### External ExifTool binary on PATH
- Runtime-discovered, unpinned. `ExifReadWriteET.readFileMeta` `switch (line.substring(0, 4))` (`ExifReadWriteET.java:90-114`) depends on ExifTool's label-padding width. A new ExifTool version may silently break `Meta` parsing.
- Plan: pin version in deploy docs; drop ExifTool from write path per HANDOFF Phase 3; for reads, switch to `-json`/`-struct` instead of parsing human-readable output.

## Missing Critical Features

### Sidecar-based XMP for RAW / TIFF
- HANDOFF Phase 5 + HASH_DESIGN_MEMO:83-97 design `SidecarXmpStore` keeping RAW byte-identical with `.xmp` sidecars. Not yet built; `ImportService` refuses non-JPG.
- Blocks: all RAW (ARW, DNG, NEF, TIFF) ingest.

### `DivergentImportException` state-machine path
- HANDOFF:155 — "on-disk hash contradicts DB row for same path". Not implemented; `importFile` silently double-persists or throws `UNIQUE`.
- Blocks: re-import after Lightroom re-export.

### `porg:previousImageHash` chain never verified
- `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java:164-167` writes `previousImageHash` but nothing reads it back.
- Blocks: any "walk this image's version chain" feature.

### No "verify originality" batch job
- HASH_DESIGN_MEMO:302-309 — chain-of-custody for RAW needs a scheduled sweep comparing stored vs recomputed `porg:ImageHash`/`porg:FullHash`. `VerifyHash.java` exists but is out-of-scope for what it is.
- Blocks: bitrot / silent corruption detection.

### Camera make/model/dateTaken never populated
- `src/main/java/org/nyusziful/Main/ImportService.java:51-57` hardcodes `cameraMake = null; cameraModel = null;` despite `ExifService.readMeta(file, ZoneId)` being one call away. HANDOFF:57-59 confirms.
- Blocks: browse-by-camera, analytics.

## Test Coverage Gaps

### `FolderWatchService` concurrency
- Not tested: pause-race, slow-writer, parallel-copy, network-share delayed visibility, `WatchKey.reset()` failure, `stop()` during in-flight `handleNewFile`.
- Files: `src/test/java/org/nyusziful/Main/FolderWatchImportTest.java`.
- Risk: lost events = lost imports.
- Priority: High.

### `JPGHash.addBackupExif` failure modes
- Not tested: AIOOBE on EXIF < 10 bytes, interrupted move, re-run on already-backed-up (early `return true` via `isBackup()`), cross-volume `Files.move`.
- Files: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:113-162`.
- Priority: High.

### `XmpAppSegment.rewriteWithXmpSegment` edge cases
- Not tested: multiple APP1 segments (EXIF + BACKUPID + XMP), atomic-move failure during tmp-file finalise.
- Files: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/XmpAppSegment.java:150-205`.
- Priority: Medium.

### ExifTool error paths
- Not tested: non-zero exit, wrong version, stalled process (no `waitFor` timeout), label-switch misparse.
- Priority: Medium until HANDOFF Phase 3 lands.

### `ImportService` idempotency
- Not tested: re-running `importFile` on already-imported; partial completion + restart. `ImportIntegrationTest` covers only fresh-file happy path.
- Priority: High — Phase 4 is introducing this state-machine behaviour.

### TIFF/RAW hashing
- Not tested: `MakerNote` tagId 37500 recursion (`TIFFHash.java:224` `//TODO kills it`). Any RAW with populated MakerNote IFD silently produces wrong `mediaHash`.
- Priority: High once RAW support (Phase 5) lands.

### `MediaFileVersion.equals` for transient entities
- Not tested: two transient `id == -1` with identical `(filehash, size)`; one transient + one persisted.
- Priority: Low — latent until a call site exercises it.

*Concerns analysis: 2026-04-19*
