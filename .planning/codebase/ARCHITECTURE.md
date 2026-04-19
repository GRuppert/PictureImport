# Architecture

**Analysis Date:** 2026-04-19

## Pattern Overview

**Overall:** Layered service architecture with a dedicated ingest pipeline. The project has two coexisting surfaces under a single Maven module:

1. **PictureImport ingest pipeline** (`org.nyusziful.Main`) — event-driven watcher → classifier → orchestrator → side-effects. Headless, daemon-thread based.
2. **PictureOrganizer JavaFX application** (`org.nyusziful.pictureorganizer.*`) — older GUI for browsing/renaming/comparing media with a layered DAL → Service → UI stack.

Both surfaces share the same Hash, ExifUtils, and DAL layers, with `ImportService` acting as the connective tissue.

**Key Characteristics:**
- **Format-polymorphic hashing:** a single `MediaFileHash` dispatcher delegates to format-specific hashers (`JPGHash`, `TIFFHash`, `MP4Hash`) via an enum `MediaFileHash.Type`; each hasher extracts the media-data bytes only, so metadata edits do not change the hash.
- **Singleton persistence context:** `JPAConnection` is a mode-switched singleton (`TEST`/`DEV`/`PROD`) selecting between `h2-picture` and `mysql-picture` persistence units at runtime.
- **Callback-style eventing:** `FolderWatchService` uses a `FileEventListener` interface rather than a reactive framework; status is reported as an `EnumSet<FileStatus>`.
- **Interface-seam for testability:** `HashChecker` is a single-method interface so tests can swap the Hibernate DAO for a lambda (see `FolderWatchImportTest.setUp`).
- **Idempotent, best-effort side-effects:** `ImportService.importFile` commits to DB, then writes in-file side-effects; the XMP-history/ExifTool step logs on failure rather than aborting the import.
- **Static-method service facades:** `ExifService` and `JPGHash` expose mostly static methods (facade over `ExifReadWriteIMR`/`ExifReadWriteET` and internal JPEG parsing), not injected instances.

## Layers

**Ingest entry (`org.nyusziful.Main`):**
- Purpose: Watch a directory and import newly-seen media files.
- Location: `src/main/java/org/nyusziful/Main/`
- Contains: `FolderWatchService`, `HashChecker` interface, `ImportService`.
- Depends on: Hash layer, ExifUtils layer, DAL (`JPAConnection`, entities), DTO.
- Used by: Integration tests under `src/test/java/org/nyusziful/Main/`. No production `public static void main` uses it yet — it is invoked from tests and intended to be wired into a future CLI/daemon.

**GUI entry (`org.nyusziful.pictureorganizer.Main`):**
- Purpose: JavaFX launcher for the older organizer UI.
- Location: `src/main/java/org/nyusziful/pictureorganizer/Main/`
- Contains: `PictureOrganizer` (JavaFX `Application` subclass, declared as `mainClass` in `pom.xml` line 18), `CommonProperties` (singleton user-prefs), `PresetUseCases`.
- Depends on: FXML resources under `src/main/resources/fxml/`, UI controllers, services.

**Service layer (`org.nyusziful.pictureorganizer.Service`):**
- Purpose: Business logic independent of UI and persistence wiring.
- Location: `src/main/java/org/nyusziful/pictureorganizer/Service/`
- Sub-packages with clear responsibilities:
  - `Hash/` — format-aware content hashing and JPEG/TIFF/MP4 byte-level structure parsing.
  - `ExifUtils/` — metadata read/write, with two backends (`ExifReadWriteIMR` = `metadata-extractor` + Adobe XMP Core in-process; `ExifReadWriteET` = ExifTool subprocess) fronted by `ExifService`.
  - `Rename/`, `TimeShift/`, `Comparison/` — GUI-feature-specific services.
  - Root classes: `DriveService`, `FolderService`, `ImageService`, `MediaDirectoryService`, `MediaFileGeneralService`, `MediaFileInstanceService`, `MediaFileService`, `MediaFileVersionService`, `Services` (misc helpers).
- Depends on: DAL for persistence, DTO/Model for data shapes.
- Used by: UI controllers, Main entries, tests.

**DAL layer (`org.nyusziful.pictureorganizer.DAL`):**
- Purpose: JPA/Hibernate persistence.
- Location: `src/main/java/org/nyusziful/pictureorganizer/DAL/`
- Pattern: DAO-per-aggregate with interface + `ImplHib` implementation extending a generic `CRUDDAOImpHib<T>` base. Example: `MediaFileVersionDAO` ← `MediaFileVersionDAOImplHib` ← `CRUDDAOImpHib<MediaFileVersion>`.
- Contains: DAOs under `DAL/DAO/`, entities under `DAL/Entity/`, connection singletons `DBConnection`, `HibConnection`, `JPAConnection` at the package root.
- Schema: JPA annotations on entities; Liquibase changelog under `src/main/resources/db/changelog/`; raw SQL under `src/main/resources/SQL/` and at project root (`albums.sql`, `createDB.sql`, etc.).

**DTO layer (`org.nyusziful.pictureorganizer.DTO`):**
- Purpose: Plain data carriers between layers (non-persistent).
- Location: `src/main/java/org/nyusziful/pictureorganizer/DTO/`
- Examples: `ImageDTO` (all public fields, used as hash-result and ingest-input), `ExifDTO`, `Meta`, `ProgressDTO`, `SummaryDTO`, `FolderSummaryDTO`, `VersionDTO`.

**Model layer (`org.nyusziful.pictureorganizer.Model`):**
- Purpose: Non-persistent domain objects used by GUI flows.
- Location: `src/main/java/org/nyusziful/pictureorganizer/Model/`
- Examples: `MediaDirectoryInstance`, `RenameFile`.

**UI layer (`org.nyusziful.pictureorganizer.UI`):**
- Purpose: JavaFX controllers and view models.
- Location: `src/main/java/org/nyusziful/pictureorganizer/UI/`
- Contains: `Contoller/` (FXML controllers — note spelling), `Elements/`, `Model/` (`TableViewMediaFileInstance`, `RenamingTask`, etc.), top-level task helpers (`CurrentTask`, `Progress`, `ProgressLeakingTask`).
- Depends on: Service layer, FXML in `src/main/resources/fxml/`.

## Data Flow

**PictureImport pipeline — watch → hash-check → import → XMP history:**

1. `FolderWatchService.start()` (`src/main/java/org/nyusziful/Main/FolderWatchService.java:65`) registers the watched directory for `ENTRY_CREATE` via the JDK `WatchService` API and launches a daemon thread running `watchLoop()`.
2. The loop filters to `.jpg`/`.jpeg` via `isJpeg()`, sleeps 200 ms for OS flush, then calls `handleNewFile(file)`.
3. `handleNewFile` (`FolderWatchService.java:124`) builds a `Set<FileStatus>`:
   - `MediaFileHash.getHash(file)` (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:100`) returns a cached `ImageDTO` keyed by `(canonicalPath, lastModified, size)`; internally dispatches on `Type.getType(file)` to `JPGHash.readDigest`, `TIFFHash.readDigest`, or `MP4Hash.readDigest`.
   - `HashChecker.isInDatabase(imageHash)` (`HashChecker.java:15`) — a single-method interface; production wiring uses `MediaFileVersionDAOImplHib.getMediafileVersionByFileHash`, tests use a lambda.
   - `new File(path + ".bak").exists()` checks for the EXIF-backup sidecar.
   - `JPGHash.hasImageHash(file)` checks for a `porg:ImageHash` in the JPEG XMP APP1 segment.
4. The status `EnumSet` and the `File` are pushed to the registered `FileEventListener`. The watch thread does not itself import — it only reports.
5. The listener (in production, application code; in tests, a `BlockingQueue`) calls `ImportService.importFile(file)` (`src/main/java/org/nyusziful/Main/ImportService.java:119`):
   - `MediaFileHash.getHash` — recompute/cache-hit the media hash.
   - `writeHistory(file, imageHash)` — JPA transaction inserts `Image` + `MediaFileVersion` + `MediaFile` and links them. Deliberately does *not* create a `MediaFileInstance` because the watcher has no `Drive/Folder` context yet (documented in javadoc, `ImportService.java:42-46`).
   - `JPGHash.addBackupExif(file, true)` — creates a `BACKUPID` APP1 segment and a `.bak` sidecar.
   - `JPGHash.writeImageHash(file, imageHash)` — embeds `porg:ImageHash` into the JPEG XMP APP1 segment.
   - `JPGHash.writeXmpIntegrity(file)` — writes `porg:XmpIntegrity` (covers the entire XMP packet including `xmpMM:History`).
   - `ExifService.addXmpHistoryEvent(file, "2.0", [_contentHash change], null)` — appends an `xmpMM:History` IMPORT event. Shells out to ExifTool; if unavailable, logs a warning and returns success anyway.
6. `FolderWatchService.pause()` / `resume()` let callers suspend event handling while performing writes without tearing the thread down.

**State Management:**
- **Watch state:** three `volatile` fields on `FolderWatchService` — `listener`, `paused`, `running`.
- **Hash cache:** process-lifetime `ConcurrentHashMap<CacheKey, ImageDTO>` on `MediaFileHash` keyed by `(canonicalPath, lastModified, size)`.
- **Persistence:** single `EntityManager` lazily created per call inside `JPAConnection.getEntityManager()`; transactions are begun on fetch and committed by callers (see `ImportService.writeHistory` and DAO methods).
- **GUI preferences:** `CommonProperties` singleton backed by `java.util.prefs.Preferences`.

## Key Abstractions

**`HashChecker` (production seam):**
- Purpose: Decouple the watcher from the DAL so tests can swap persistence.
- Examples: `src/main/java/org/nyusziful/Main/HashChecker.java`, test lambda in `src/test/java/org/nyusziful/Main/FolderWatchImportTest.java:66`.
- Pattern: Single-method functional interface.

**`FileEventListener` (callback hook):**
- Purpose: Carry `(File, EnumSet<FileStatus>)` out of the watch thread.
- Examples: `FolderWatchService.FileEventListener` nested interface at `FolderWatchService.java:36`.
- Pattern: Inner interface; callers provide a lambda and the watcher calls it from the watch thread.

**`Hasher` / `MediaFileSegment` / `MediaFileStruct<T>` (format polymorphism):**
- Purpose: Common contract for format-specific parsers. Each hasher walks its container format (JPEG APP segments / MP4 boxes / TIFF IFDs) and digests only the media-data bytes.
- Examples:
  - `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/Hasher.java` — marker interface with a `formatHash` static formatter.
  - `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileSegment.java` — `getStartAddress`/`getLength`.
  - `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileStruct.java` — generic container of segments with `drawMap`, termination/warning messages.
  - Concrete: `JPEGSegment`/`JPEGMediaFileStruct`, `ExifSegment`, `XmpAppSegment`, `TIFFMediaFileStruct`, `Ifd`, `IfdTag`, `ImageFileDirectory`.

**`ImageDTO` (hash-result carrier):**
- Purpose: Carry multiple hashes (`mediaHash`, `exifHash`, `fullHash`, `parentHash`), extracted EXIF, and type back from a hash computation.
- Location: `src/main/java/org/nyusziful/pictureorganizer/DTO/ImageDTO.java`.
- Pattern: Plain public-field DTO (not record, not bean).

**`MediaFileHash.Type` (format registry):**
- Purpose: Single source of truth for extension → format mapping, driving both dispatch and display.
- Location: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java:28-55`.
- Pattern: Enum with per-value extension array and a `static getType(File)` resolver.

**`ExifService` (metadata facade):**
- Purpose: Hide the choice between in-process (`ExifReadWriteIMR`) and out-of-process (`ExifReadWriteET`) metadata backends.
- Location: `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java`.
- Pattern: Stateless static facade that picks a backend per operation. `readFileMeta` uses IMR; `updateExif`, `getExif`, `createXmp` use ET; history writes are delegated to `XmpHistoryWriter`.

**`CRUDDAOImpHib<T>` (generic DAO base):**
- Purpose: Reusable CRUD boilerplate for JPA entities.
- Location: `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/CRUDDAOImpHib.java`.
- Pattern: Subclassed per entity — e.g. `MediaFileVersionDAOImplHib extends CRUDDAOImpHib<MediaFileVersion>`.

**`porg:` XMP namespace (durable identity):**
- Purpose: Carry identity and integrity in-file so the DB can be rebuilt from disk.
- Constants: `XmpHistoryWriter.PORG_NS = "https://pictureorganizer.nyusziful.org/xmp/1.0/"`, fields `ImageHash`, `XmpIntegrity`, `changes`, `previousImageHash`.
- Location: `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java:56-60`, used by `JPGHash` for in-file writes and by `ExifService.addXmpHistoryEvent` for history entries.

## Entry Points

**`PictureOrganizer.main` (JavaFX application):**
- Location: `src/main/java/org/nyusziful/pictureorganizer/Main/PictureOrganizer.java:64`.
- Triggers: Declared as `mainClass` in `pom.xml` line 18 and packaged via `maven-assembly-plugin` + `launch4j` into `target/pictureOrganizer-3.0-SNAPSHOT-jar-with-dependencies.jar` and native `.exe`.
- Responsibilities: `JPAConnection.setMode(DEV)`, load `fxml/main.fxml`, set stage size, `JPAConnection.shutdown()` on stop.

**`FolderWatchService` (ingest runtime):**
- Location: `src/main/java/org/nyusziful/Main/FolderWatchService.java`.
- Triggers: Instantiated by a host that provides a watched `Path` and a `HashChecker`. Currently only driven from `FolderWatchImportTest`; no shipping CLI wrapper.
- Responsibilities: OS file-system watcher, JPEG filtering, status classification, dispatch to listener.

**`ImportService` (orchestrator, not an entry point):**
- Location: `src/main/java/org/nyusziful/Main/ImportService.java`.
- Triggers: Called by a `FileEventListener` once a file is classified.
- Responsibilities: Runs the full import sequence documented in `importFile` javadoc (`ImportService.java:24-33`).

**Per-class `main` methods (developer harnesses, not production):**
- `MediaFileHash.main`, `JPGHash.main`, `ExifService.main` are ad-hoc harnesses pointing at hard-coded local paths (`G:\\...`, `H:\\...`). Not invoked by build tooling; useful only for interactive debugging.

## Error Handling

**Strategy:** Mixed — classic "empty/unknown sentinel" in hot paths (`MediaFileHash.EMPTYHASH = "XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"`, `MediaFileHash.UNKNOWN = "ZZ..."`) with SLF4J warn-logs; checked exceptions propagated at transactional/IO boundaries.

**Patterns:**
- **Sentinel returns from hash layer:** failures in `MediaFileHash.compute` swallow the exception, log via SLF4J, and return a DTO whose `mediaHash` remains `EMPTYHASH`. Callers check for `MediaFileHash.EMPTYHASH.equals(...)` (see `ImportService.importFile:122`).
- **Manual transaction rollback on `RuntimeException`:** `ImportService.writeHistory` begins a transaction, commits on success, and in `catch (RuntimeException)` rolls back inside a nested try (`if (tx.isActive()) tx.rollback()` wrapped in its own try/catch) before re-throwing.
- **Best-effort side-effect with warn-on-fail:** `ImportService.importFile` catches `IOException`, `XMPException`, and `RuntimeException` from the XMP-history write and logs at WARN — the DB row and in-file hash are already durable at that point.
- **Interrupted-thread preservation:** `FolderWatchService.handleNewFile` catches `InterruptedException` from `Thread.sleep` and calls `Thread.currentThread().interrupt()` before continuing.
- **Ignored close errors:** `FolderWatchService.stop` wraps `watchService.close()` in `catch (IOException ignored)`.

## Cross-Cutting Concerns

**Logging:**
- Framework: SLF4J API (`org.slf4j.Logger`, `LoggerFactory.getLogger(Class)`), with Log4j 2 config at `src/main/resources/log4j2.xml`.
- Pattern: `private static final Logger LOG = LoggerFactory.getLogger(ClassName.class);` on each class, parameterised messages (`LOG.warn("importFile: ... {}", e.getMessage())`).

**Persistence & transactions:**
- JPA via Hibernate 6.4.4 (`pom.xml` line 19), configured in `src/main/resources/META-INF/persistence.xml` with persistence units `mysql-picture` and `h2-picture`.
- Schema evolution via Liquibase changelog `src/main/resources/db/changelog/db.changelog-master.xml` (plus versioned includes `v1-initial-schema.xml`, `v2-normalization.xml`, `v3-current-additions.xml`).
- Connection pooling config: `src/main/resources/c3p0.properties`.
- Mode selection: `JPAConnection.setMode(DBMode.TEST|DEV|PROD)` called before first `getInstance()`. Tests call `shutdown()` + `resetInstance()` + `setMode(TEST)` in `@Before` and restore PROD in `@After` (see `FolderWatchImportTest.setUp`/`tearDown`).

**External-process integration:**
- ExifTool is invoked via `ProcessBuilder` by `ExifReadWriteET` (used by `ExifService.updateExif`, `createXmp`, `getExif`, and indirectly by `XmpHistoryWriter.writeXmpToImageViaExifTool`). Availability is probed in tests via `exiftool -ver` with `Assume.assumeTrue` skipping when absent (see `ImportIntegrationTest.exifToolAvailable`).

**Caching:**
- `MediaFileHash.CACHE` — per-process `ConcurrentHashMap` keyed by `(canonicalPath, mtime, size)`. Bypassable with `getHash(file, true)` which still writes back the fresh result.

**Authentication / Authorization:** Not applicable — this is a local desktop/headless tool against a local MySQL/H2 instance.

**Configuration:**
- User preferences: `java.util.prefs.Preferences` via `CommonProperties`.
- JDBC: hard-coded `jdbc:mysql://127.0.0.1:3306/{dev}pictureorganizer` inside `JPAConnection`, with the `dev` prefix toggled by `DBMode`.
- No `.env`-style secrets loader; credentials live in `persistence.xml`.

---

*Architecture analysis: 2026-04-19*
