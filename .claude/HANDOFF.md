# Handoff — Import orchestrator refactor (Phases 1–4)

## Current state

- Branch: `claude1`.
- **Phase 1 is complete in the working tree but not committed.** All
  `CanonicalHash → ImageHash` renames done across production and test code,
  `MediaFileHash.getHash` cache + `forceCalc` overload added, big-I/O javadoc
  blocks added to `MediaFileHash.getHash`, `JPGHash.readDigest`,
  `TIFFHash.readDigest`, `MP4Hash.readDigest`. `ImportService.computeCanonicalHash`
  facade deleted; callers go through `MediaFileHash.getHash` directly.
  `XmpHistoryWriter`'s `previousCanonicalHash` parameter and the corresponding
  XMP field are now `previousImageHash`. Commit when ready (one tight commit
  for the rename + cache + javadoc, per the original "logically-scoped chunks"
  rule).
- `src/test/java/org/nyusziful/Main/ImportIntegrationTest.java` exists and is
  **red at step 3** (`porg:XmpIntegrity must verify right after import`,
  currently line 99 — was line 98 before Phase 1 added an import). This is
  expected — the failure exposes real rot in `ImportService.importFile` and in
  the integrity-hash design. Phase 3 makes it green; don't chase the symptom
  before the refactor lands.
- `mvn -Dtest=FolderWatchImportTest test` is green.
- `mvn -Dtest=HashUnitTest test` is green (50/50).
- `mvn -Dtest=XmpHistoryWriterTest test` is green (9/9).
- **Side-quest test added (uncommitted):**
  `src/test/java/org/nyusziful/pictureorganizer/Service/Hash/HashSpeedComparisonTest.java`
  — benchmarks plain-MD5 vs trailer-read vs structure-parse-and-mask. Numbers
  in `.claude/HASH_DESIGN_MEMO.md`. Developer-eyeball benchmark, no asserts;
  keep / move / delete is the user's call.
- **Hash-design sidebar:** `.claude/HASH_DESIGN_MEMO.md` captures a thread on
  whether to add a trailing `[MAGIC][fullHash]` to files for cheap whole-file
  integrity. **Decision: deferred — out of scope for this branch.** Keep
  `XmpIntegrity` as-is for Phase 3 (its scope is the XMP packet, which is a
  different concern from whole-file integrity). The trailer scheme can land on
  a separate branch later.
- User shell prefs: don't chain Bash commands with `&&` or `;`; separate Bash
  calls in parallel. Single-quote Windows paths in bash. Don't commit without
  asking.
- ExifTool is on the user's PATH. Tests that need it guard with
  `Assume.assumeTrue("ExifTool must be on PATH", exifToolAvailable())`.

## Why we're here

The integration test uncovered five concrete problems in the orchestrator the
user confirmed as real:

1. `ImportService.computeCanonicalHash` is a facade over `MediaFileHash.getHash`
   that discards `fullHash` and `type`. It also leads to the file being hashed
   **twice**: `importFile` calls `computeCanonicalHash`, then `writeHistory`
   calls `MediaFileHash.getHash` again to pull the type out. O(filesize) I/O
   wasted per import.
2. `importFile` has no idempotency guards. Re-running on an already-imported
   file throws a unique-constraint violation on `Image(odid, type)`.
3. Only JPG is covered. Other types silently fall through or corrupt.
4. `ImportService.writeHistory` is a crude half-reimplementation of
   `MediaFileInstanceService.readMediaFileInstance` — misnamed (it persists
   entities, doesn't write history), doesn't de-dupe `Image`, leaves camera
   make/model/dateTaken null despite `ExifService.readMeta` being available at
   the call site, and never creates a `MediaFileInstance` at all.
5. `porg:XmpIntegrity` is stale the instant `importFile` returns — it's
   written before `addXmpHistoryEvent`, which then rewrites the XMP packet.
   The previous handoff's claim that "integrity covers the `porg:` subtree
   only" was wrong, and is now resolved: the code hashes the **whole**
   serialised XMP packet with only `porg:XmpIntegrity` zeroed
   (`JPGHash.writeXmpIntegrity` / `verifyXmpIntegrity`), and the user's design
   intent **also** requires history tampering to be detectable. So the
   whole-packet hash is correct; what's missing is recomputing it after every
   XMP write. Phase 3 enforces that.

Also: "canonical hash" was a label the previous handoff coined. The user never
used it. The underlying data is `ImageDTO.mediaHash` produced by
`MediaFileHash`. Rename everywhere: `ImageHash` / `porg:ImageHash`.

## Design decisions (locked by the user)

- Rename `CanonicalHash` → `ImageHash` everywhere. No migration needed — branch
  isn't in production use.
- Integrity hash **covers the whole XMP packet**, including xmpMM:History. Any
  mutator that touches XMP must recompute it. Enforced structurally, not by
  convention (see Phase 2).
- `addXmpHistoryEvent` goes **Java-only** — drop the ExifTool shell-out in
  `XmpHistoryWriter.addEvent`, append history via the Adobe XMP library
  directly. Single-phase, no subprocess fork.
- Persistence delegates to `MediaFileInstanceService.readMediaFileInstance`.
  `ImportService.writeHistory` is deleted.
- `MediaFileHash.getHash` grows a cache so the "expensive re-read" footgun
  becomes a `MediaFileHash` problem, not a caller problem.
- RAW support is deferred. JPG-only for this branch; other types refused
  loudly in `importFile`.
- Out of scope for this branch: `readMediaFileInstance` cleanup (noted below).

## Architecture

### `XmpStore` — single choke-point for XMP writes

```java
public interface XmpStore {
    void update(File file, XmpMutation mutation);   // load → mutate → re-hash → rewrite, atomic
    String  readImageHash(File file);
    String  readXmpIntegrity(File file);
    boolean verifyXmpIntegrity(File file);
    // ...
}
@FunctionalInterface
public interface XmpMutation { void apply(XMPMeta meta); }
```

- `JpegXmpStore` — reads/writes APP1 inside the JPEG (current `XmpAppSegment`
  logic moves in here).
- `SidecarXmpStore` — reads/writes an `.xmp` next to the file; uses
  `ExifService.createXmp` when the sidecar is missing. **Not built in this
  branch.** Stubbed out and format routing refuses RAW for now.

`XmpStore.update` is the only way to mutate XMP. Its body:

```
1. Load packet (APP1 for JPG; sidecar for RAW)
2. Parse via XMPMetaFactory
3. mutation.apply(meta)              // user code mutates porg:*, xmpMM:History, etc.
4. Set porg:XmpIntegrity = ZERO_PLACEHOLDER
5. Serialise → MD5 → take first 8 bytes → base64-nopad
6. Set porg:XmpIntegrity = computed value
7. Re-serialise, rewrite APP1 segment / sidecar file atomically
```

Callers cannot skip the integrity recomputation — it's baked into the helper.
`writeImageHash`, `addXmpHistoryEvent`, and any future XMP mutator all go
through it.

### `ImportService.importFile` — idempotent state machine

Inputs: `File file`. The orchestrator computes three flags from the current
on-disk + DB state and acts only on the missing bits:

```
ImageDTO dto = MediaFileHash.getHash(file);           // cached
if (unsupportedType(dto.type)) throw new UnsupportedImportTypeException(...);

boolean notInDb   = dao.getMediafileVersionByFileHash(dto.mediaHash) == null;
boolean hashMissing    = store.readImageHash(file) == null;
boolean backupMissing  = !JPGHash.checkBackupExif(file);    // JPG-only for now

if (notInDb)          MediaFileInstanceService.getInstance().readMediaFileInstance(file);
if (backupMissing)    JPGHash.addBackupExif(file, true);
if (hashMissing)      store.update(file, meta -> meta.setProperty(PORG_NS, PORG_IMAGE_HASH, dto.mediaHash));
                      // integrity recomputed automatically by store.update

if (noImportHistoryEntry(file))
    store.update(file, meta -> XmpHistoryWriter.appendEvent(meta, IMPORT, dto, ...));
```

- Fully-imported file → every flag clear → no-op, returns `true`.
- Half-imported file → resumes exactly the missing steps.
- On-disk hash != DB hash for same file path → throws `DivergentImportException`.
  User decides (duplicate / new version / corruption). Do **not** silently
  create a second entity graph.
- `writeHistory` is deleted. Persistence is `readMediaFileInstance`'s job.

### `MediaFileHash` caching

Add to `MediaFileHash`:

```java
private record CacheKey(String canonicalPath, long lastModified, long size) {}
private static final ConcurrentHashMap<CacheKey, ImageDTO> CACHE = new ConcurrentHashMap<>();

public static ImageDTO getHash(File file) { return getHash(file, false); }

public static ImageDTO getHash(File file, boolean forceCalc) {
    CacheKey key = keyFor(file);
    if (!forceCalc) {
        ImageDTO hit = CACHE.get(key);
        if (hit != null) return hit;
    }
    ImageDTO dto = compute(file);   // the existing body of getHash(File)
    CACHE.put(key, dto);
    return dto;
}
```

- Key uses **canonical** path (not `getAbsolutePath`) — stable across
  symlink/.././ variants.
- `forceCalc = true` bypasses lookup but still writes the fresh result back.
- Any file mutation changes `lastModified` and/or `size` ⇒ different key ⇒
  natural miss. No explicit invalidation API needed.
- No LRU for now — caches grow unboundedly but keys are per-file. If memory
  becomes a concern, wrap with a size-capped LRU (`LinkedHashMap` access-order
  with `removeEldestEntry`, guarded by a `ReentrantLock`). Follow-up, not now.

### Javadoc warnings

`MediaFileHash.getHash`, `JPGHash.readDigest`, `TIFFHash.readDigest`,
`MP4Hash.readDigest` all get a Javadoc block:

```
/**
 * ...
 * <p><strong>I/O cost:</strong> reads the entire file (O(filesize) bytes of
 * I/O and, for files under 2 GB, O(filesize) heap memory). For JPG ~3 MB this
 * is negligible; for RAW (~30–100 MB) and video (~GB) it is not. Prefer the
 * cached {@link #getHash(File)} over {@link #getHash(File, boolean)} with
 * {@code forceCalc=true}.
 */
```

## Phases

### Phase 1 — rename + cache + javadoc (mechanical, safe) — **DONE in working tree, uncommitted**

- Renamed `CanonicalHash` → `ImageHash` everywhere:
  - `JPGHash.PORG_CANONICAL_HASH` → `PORG_IMAGE_HASH`
  - `JPGHash.readCanonicalHash` / `writeCanonicalHash` / `hasCanonicalHash` →
    `readImageHash` / `writeImageHash` / `hasImageHash`
  - `ImportService.writeCanonicalHashToFile` / `readCanonicalHashFromFile` →
    `writeImageHashToFile` / `readImageHashFromFile`
  - `XmpHistoryWriter` parameter `previousCanonicalHash` (and the XMP field
    `porg:previousCanonicalHash`) → `previousImageHash`. Same rename applied
    in `ExifService.addXmpHistoryEvent`'s signature.
  - XMP property `porg:CanonicalHash` → `porg:ImageHash`
  - Test assertions in `FolderWatchImportTest`, `ImportIntegrationTest`, and
    `XmpHistoryWriterTest` updated accordingly.
- Deleted `ImportService.computeCanonicalHash` facade. Callers take
  `MediaFileHash.getHash(file)` directly (tests use `forceCalc=true` where
  they need a fresh read regardless of cache).
- Added `MediaFileHash.getHash(File, boolean forceCalc)` + the
  `ConcurrentHashMap<CacheKey, ImageDTO>` cache. `CacheKey` is `(canonicalPath,
  lastModified, size)` with `getAbsolutePath` fallback on `IOException`. No
  LRU bound.
- Added the big-I/O javadoc block to `MediaFileHash.getHash`,
  `JPGHash.readDigest`, `TIFFHash.readDigest`, `MP4Hash.readDigest`.
- No semantic change. Test outcomes match prediction: HashUnitTest 50/50
  green, FolderWatchImportTest green, XmpHistoryWriterTest 9/9 green,
  ImportIntegrationTest still red at the same assertion (now line 99).

### Phase 2 — introduce `XmpStore`, no behaviour change

- Interface + `JpegXmpStore` impl. Move the current body of `XmpAppSegment` /
  `JPGHash.writeXmpIntegrity` / `writeImageHash` / `readImageHash` into the
  impl.
- Existing callers switch to `XmpStore`. ImportService still does the **same
  steps in the same order** — no integrity post-condition yet.
- `ImportIntegrationTest` stays red; nothing's been fixed yet, just
  restructured.

### Phase 3 — integrity as a post-condition of `XmpStore.update`

- Every `update()` call ends by recomputing `porg:XmpIntegrity`.
- Replace `XmpHistoryWriter.addEvent`'s ExifTool shell-out with direct Adobe
  XMP library writes. The method's signature stays the same externally, but
  its body is now pure Java and executes inside an `XmpStore.update` lambda.
- `ImportService.importFile` no longer calls `writeXmpIntegrity` explicitly —
  `update` handles it.
- `ImportIntegrationTest` goes green at steps 3 and 7. Step 5 (hash unchanged
  after `-Rating=5`) already passed; step 9 (history count == 2) already
  passed. Step 7 (integrity after xmpMM:History amendment) is the canary the
  user asked for and is exactly what this phase makes valid.

### Phase 4 — `importFile` becomes the state machine; delete `writeHistory`

- `ImportService.writeHistory` deleted.
- `importFile` delegates persistence to
  `MediaFileInstanceService.readMediaFileInstance`.
- Computes the three flags described above and acts idempotently.
- Throws `UnsupportedImportTypeException` for non-JPG (RAW/video/other).
- Throws `DivergentImportException` when on-disk hash contradicts the DB row.
- `FolderWatchImportTest` needs updating — it currently calls `writeHistory`
  and `createExifBackup` and `writeCanonicalHashToFile` directly. Rewrite it
  to call `importFile` once and assert on the result state (flags clear, DB
  row exists, hash embedded, backup exists, XMP has exactly one IMPORT
  history entry).

### Phase 5 — RAW (deferred, separate branch)

- `SidecarXmpStore` impl (sidecar via `ExifService.createXmp`).
- `ImportService` routes `TIFF` types to sidecar store.
- RAW backup policy — see note below.
- New `ImportIntegrationTest` method for RAW.

## Notes to revisit (not for this branch)

### `readMediaFileInstance` cleanups

- Uses a `Set<String> whatToSave` with magic strings (`"image"`, `"version"`,
  `"mediaFile"`, `"instance"`). Should be an `EnumSet<DirtyFlag>`.
- At lines 420 and 423, `MediaFileService.getInstance().getMediafileByImage(...)`
  is called twice with the same arguments. The second call overwrites
  whatever the first returned. Looks like a copy-paste bug from an earlier
  refactor. Delete the duplicate.
- `notes` parameter gets mutated by concatenation in two branches but is
  never read after return. Probably a leftover logging hook; audit callers.

### RAW originality / chain-of-custody problem

The user raised this. A RAW-with-sidecar approach keeps the RAW file
byte-identical, which is the point — but it means we have **no tamper
evidence on the RAW itself**. The sidecar records `ImageDTO.mediaHash` and
`ImageDTO.fullHash`; any modification of the RAW changes `fullHash` (and
possibly `mediaHash`). For that to be meaningful we need:

1. Record **both** `mediaHash` and `fullHash` in the sidecar at import time.
2. On every access that cares about originality (display, export, DB re-sync),
   re-hash the RAW and compare.
3. Decide what happens on mismatch — warn, quarantine, version?

Option (3) is the real design question. Cheap option: store a
`porg:ImageHash` + `porg:FullHash` + `porg:ImportedAt` triple in the sidecar,
have a "verify originality" button/batch-job that re-hashes and compares.
Expensive option: on every DB op, force a re-hash (O(filesize) per op —
unacceptable for batch workflows). Deferred pending user decision.

Related: the image hash (`mediaHash`) is stable across metadata edits by
design (it hashes media-data only — IDATs in JPEG, pixel matrix in TIFF).
That's what makes it useful as an identity key. `fullHash` is the integrity
check *for that identity*.

## Key APIs (post-refactor)

```java
// org.nyusziful.pictureorganizer.Service.Hash.MediaFileHash
public static ImageDTO getHash(File file);                      // cached
public static ImageDTO getHash(File file, boolean forceCalc);   // bypasses cache on true

// org.nyusziful.pictureorganizer.Service.Hash.XmpStore (new)
public interface XmpStore {
    void update(File file, XmpMutation mutation);
    String  readImageHash(File file);
    String  readXmpIntegrity(File file);
    boolean verifyXmpIntegrity(File file);
    boolean hasImageHash(File file);
}

// org.nyusziful.Main.ImportService
public boolean importFile(File file);    // idempotent; throws on unsupported type / divergence

// org.nyusziful.pictureorganizer.Service.MediaFileInstanceService (existing)
public MediaFileInstance readMediaFileInstance(File file);    // the persistence path
```

## Resume procedure

1. Read this file. Skim `.claude/HASH_DESIGN_MEMO.md` if you need the trailer
   sidebar context — but it's deferred, so don't act on it.
2. `git status` — confirm branch `claude1`. Expect the Phase 1 changes plus
   the new `HashSpeedComparisonTest.java` and `HASH_DESIGN_MEMO.md` to be
   uncommitted. Ask the user before committing Phase 1.
3. Land phases in order. After each phase, run:
   - `mvn -Dtest=HashUnitTest test`
   - `mvn -Dtest=FolderWatchImportTest test`
   - `mvn -Dtest=XmpHistoryWriterTest test`
   - `mvn -Dtest=ImportIntegrationTest test`
   - Phase 1 (already done) & Phase 2: Integration test stays red at the
     `XmpIntegrity must verify right after import` assertion (~line 99).
   - Phase 3: Integration test goes green. Other tests still green.
   - Phase 4: rewrite `FolderWatchImportTest` to use `importFile`; all
     four green.
4. Commit each phase separately with a focused message. Do not sweep phases
   together. Do not commit without asking the user first. The
   `HashSpeedComparisonTest.java` + `HASH_DESIGN_MEMO.md` pair is independent
   of the refactor — commit (or discard) on its own; don't bundle with a
   refactor phase.
5. If a phase uncovers an invariant the user hasn't confirmed, stop and ask.
