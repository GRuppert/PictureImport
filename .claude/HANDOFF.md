# Handoff — Import orchestrator refactor (Phases 1–4)

## Current state

- Branch: `claude1`. Working tree has uncommitted tranche A/B + the integration
  test below; commit them in logically-scoped chunks when landing the phases,
  not in one blob.
- `src/test/java/org/nyusziful/Main/ImportIntegrationTest.java` exists and is
  **red at step 3** (`porg:XmpIntegrity must verify right after import`). This
  is expected — the failure exposes real rot in `ImportService.importFile` and
  in the integrity-hash design. Phase 3 makes it green; don't chase the
  symptom before the refactor lands.
- `mvn -Dtest=FolderWatchImportTest test` is green.
- `mvn -Dtest=HashUnitTest test` is green (50/50).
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
   And the *previous* handoff's claim that "integrity covers the `porg:`
   subtree only" was wrong in two directions:
     - The code hashes the **whole** serialised XMP packet with only
       `porg:XmpIntegrity` zeroed (`JPGHash.writeXmpIntegrity` / `verifyXmpIntegrity`).
     - The user's design intent is **also** that integrity must cover xmpMM:History
       — history tampering must be detectable. So the whole-packet hash is
       correct; what's missing is recomputing it after every XMP write.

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

### Phase 1 — rename + cache + javadoc (mechanical, safe)

- Rename `CanonicalHash` → `ImageHash` everywhere:
  - `JPGHash.PORG_CANONICAL_HASH` → `PORG_IMAGE_HASH`
  - `JPGHash.readCanonicalHash` / `writeCanonicalHash` / `hasCanonicalHash` →
    `readImageHash` / `writeImageHash` / `hasImageHash`
  - XMP property `porg:CanonicalHash` → `porg:ImageHash`
  - Test assertions in `FolderWatchImportTest` and `ImportIntegrationTest`
    updated accordingly
- Delete `ImportService.computeCanonicalHash` facade. Callers take
  `MediaFileHash.getHash(file)` directly.
- Add `MediaFileHash.getHash(File, boolean forceCalc)` + cache.
- Add the big-I/O javadoc block to the four entry points listed above.
- No semantic change. Both existing tests (Folder and Integration) run the
  same paths; `FolderWatchImportTest` stays green, `ImportIntegrationTest`
  stays red with the same failure mode.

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

1. Read this file.
2. `git status` — confirm branch `claude1`, confirm uncommitted tranche A/B
   state (scan for the files listed in §Current state).
3. Land phases in order. After each phase, run:
   - `mvn -Dtest=HashUnitTest test`
   - `mvn -Dtest=FolderWatchImportTest test`
   - `mvn -Dtest=ImportIntegrationTest test`
   - Phase 1 & 2: Integration test stays red at the same line (98).
   - Phase 3: Integration test goes green. Both other tests still green.
   - Phase 4: rewrite `FolderWatchImportTest` to use `importFile`; all three
     green.
4. Commit each phase separately with a focused message. Do not sweep phases
   together. Do not commit without asking the user first.
5. If a phase uncovers an invariant the user hasn't confirmed, stop and ask.
