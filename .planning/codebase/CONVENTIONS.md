# Coding Conventions

**Analysis Date:** 2026-04-19

## Language & Build

**Java Version:** 21 (source + target)
- Declared in `pom.xml` as `<maven.compiler.source>21</maven.compiler.source>` / `<maven.compiler.target>21</maven.compiler.target>`
- Build system: Maven (`pom.xml`); no Gradle / wrapper

**Modern Java features in use:**
- `record` types (e.g. `CacheKey` inner record in `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java`)
- Text block / switch expressions are NOT used consistently; classic `switch` statements dominate (`MediaFileHash.getDigest`, `JPGHash.readSegment`)
- `var` is NOT used — explicit types everywhere
- `List.of(...)` / `Arrays.asList(...)` both appear

**No formatter config committed:**
- No `.editorconfig`, Checkstyle, Spotless, Spotbugs, or google-java-format config found
- Formatting is therefore de-facto IDE-driven (NetBeans-style header still present in legacy files, IntelliJ-style in newer files)

## Naming Patterns

**Packages:**
- Root: `org.nyusziful.pictureorganizer` (main application)
- Sibling root: `org.nyusziful.Main` (the newer import/watch flow — **mixes `PascalCase` segment `Main` into a package name**, which violates the standard `lowercase.only` package convention but is the pattern actually used)
- Layered sub-packages use `PascalCase` segments: `.DAL.DAO`, `.DAL.Entity`, `.DTO`, `.Service.Hash`, `.Service.ExifUtils`, `.Service.Rename`, `.Service.Comparison`, `.UI.Controller`

**Classes:**
- `PascalCase` (e.g. `FolderWatchService`, `JPGHash`, `MediaFileVersionDAOImplHib`)
- DAO impls are suffixed `...DAOImplHib` (Hibernate) or `...DAOImplLocal`
- Entity classes match the DB table name (e.g. `MediaFileVersion`, `JPGMediaFileInstance`)
- A few classes break convention: `writeIfd.java`, `m_old.java`, `fileRenamerTest.java`, `fileVersionTest.java`, `mediaDirectoryTest.java` — lowercase first letter; these should be renamed but are left alone

**Methods:**
- `camelCase` (e.g. `getMediafileVersionByFileHash`, `writeImageHash`, `checkBackupExif`)
- Boolean predicates prefer `is...` / `has...` / `check...` (`hasImageHash`, `isPaused`, `checkIntegrity`)

**Fields:**
- Instance fields: `camelCase` (`watchDir`, `hashChecker`, `tempDir`)
- `private final` is the default for injected collaborators
- `volatile` is used for state shared between the watch thread and callers (`FolderWatchService.paused`, `running`, `listener`)

**Constants:**
- `UPPER_SNAKE_CASE` for immutable statics (`XMPMM_NS`, `PORG_PREFIX`, `BACKUPID`, `SOFTWARE_VERSION`, `WATCH_TIMEOUT_SEC`, `TEST_JPG`)
- Logger instance is conventionally `private static final Logger LOG` (e.g. `src/main/java/org/nyusziful/Main/ImportService.java:36`, `MediaFileHash.java:57`, `JPGHash.java:33`)
- A handful of old files expose non-final statics (`MediaFileHash.EMPTYHASH` is `public static String`, not `final`) — legacy

**Enums:**
- `PascalCase` enum type, `UPPER_SNAKE_CASE` constants (`FileStatus.NOT_IN_DB`, `FileStatus.EXIF_BACKUP_MISSING`, `FileStatus.HASH_MISSING`, `JPAConnection.DBMode.TEST / PROD`, `MediaFileHash.Type.JPG`)

## File Headers

**Legacy files:** Carry the NetBeans-generated banner:
```java
/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
```
Seen in e.g. `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java`, `JPGHash.java`, `TIFFHash.java`, `MP4Hash.java`, `ExifService.java`.

**Newer files:** No header, just `package` line (e.g. `src/main/java/org/nyusziful/Main/FolderWatchService.java`, `ImportService.java`, `HashChecker.java`, `XmpHistoryWriter.java`).

When adding new files, **do not add the NetBeans header**.

## Javadoc Style

Newer code has rich class- and method-level Javadoc with:
- `<p>` paragraph breaks
- `<ol>` / `<ul>` ordered/unordered lists
- `@param` / `@return` / `@throws` tags
- `{@link ...}` cross-references
- Inline `{@code ...}` for identifiers

Examples of the target style: `src/main/java/org/nyusziful/Main/ImportService.java:24-33`, `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java:25-50`, `src/main/java/org/nyusziful/Main/FolderWatchService.java:13-26`.

Legacy files often have stub Javadoc (`/** @author gabor */`) — leave as-is, but add proper Javadoc when touching them.

## Code Style

**Indentation:** 4 spaces (no tabs).

**Braces:** K&R / "egyptian" (`if (...) {` same line); short guard clauses occasionally on the same line (`if (running) return;`).

**Line length:** No hard limit enforced; typical soft wrap ≈ 120. Long Hibernate JPQL queries and long `printf` format strings routinely exceed it.

**Imports:**
- Explicit imports (no `*` wildcards in most files, though a few legacy files use `java.io.*`, `java.nio.file.*`)
- Standard grouping observed in newer code:
  1. Third-party (`com.adobe...`, `com.drew...`, `org.apache...`)
  2. JUnit / Jakarta
  3. Project (`org.nyusziful...`)
  4. `java.*` / `javax.*`
  5. `static` imports last
- **Do not re-order imports of legacy files you don't otherwise touch** — it creates noise commits.

## Error Handling

**Exception types used:**
- `IOException` (checked) — thrown from file-IO helpers, scanners, hashers; propagated via `throws` on the hot path, converted to `return false` / `return null` at orchestration boundaries
- `XMPException` (checked, from `com.adobe.internal.xmp`) — handled alongside `IOException` at the `XmpHistoryWriter` / `JPGHash` boundary
- `RuntimeException` — caught to detect "ExifTool missing on PATH" in `ImportService.importFile` (`src/main/java/org/nyusziful/Main/ImportService.java:138-142`)
- `NoSuchAlgorithmException` — swallowed (hash methods return the empty DTO), because MD5 is guaranteed in the JRE

**Patterns:**

1. **Boolean-return orchestration methods swallow and log** — the import pipeline returns `false` rather than propagating, and logs via SLF4J:
   ```java
   public boolean writeImageHash(File file, String hexHash) {
       try {
           ...
           return XmpAppSegment.rewriteWithXmpSegment(file, struct, xmpSeg, newSeg);
       } catch (Exception e) {
           LOG.error("writeImageHash failed for {}: {}", file, e.getMessage());
           return false;
       }
   }
   ```
   Seen in `JPGHash.writeImageHash`, `readImageHash`, `writeXmpIntegrity`, `verifyXmpIntegrity`.

2. **Manual transaction rollback** in DAO-ish code:
   ```java
   try {
       ...
       tx.commit();
   } catch (RuntimeException e) {
       try { if (tx.isActive()) tx.rollback(); } catch (RuntimeException ignore) { /* best-effort */ }
       throw e;
   }
   ```
   `ImportService.writeHistory:74-78`, `MediaFileVersionDAOImplHib.getMediafileVersionByFileHash:30-42`.

3. **Empty / swallowed catches** appear in legacy code (`catch (Exception e) { }` in `MediaFileHash.compute:156-158`, `JPGHash.readDigest:548-549`) — **do not add new ones**; prefer SLF4J warn/error.

4. **Best-effort with comment** — when a failure should not abort the flow:
   ```java
   try { if (tx.isActive()) tx.rollback(); } catch (RuntimeException ignore) { /* best-effort */ }
   ```

**try-with-resources:**
- Used consistently for `InputStream` / `OutputStream` / `FileInputStream` / `DigestInputStream` / `BufferedInputStream` — see `JPGHash.scan:341-349`, `XmpHistoryWriter.readOrCreateXmpMeta:110-112`, `HashSpeedComparisonTest.plainMd5:94-100`.
- Legacy code in `JPGHash.addBackupExif` still uses manual `close()` calls — do not replicate.

## Logging

**Framework:** SLF4J 2.0.5 API (`org.slf4j:slf4j-api`) backed by Log4j 2.20 (`org.apache.logging.log4j:log4j-slf4j2-impl`).
- Runtime config: `src/main/resources/log4j2.xml`
- Appenders: Console (`STDOUT`) + rolling file (`../pictureOrganizer/logs/logAllfile.log`)
- Root level: `info`; Hibernate loggers at `debug`/`trace`

**Logger instantiation:**
```java
private static final Logger LOG = LoggerFactory.getLogger(ClassName.class);
```
- Variable name is `LOG` (uppercase) — used in `ImportService`, `JPGHash`, `MediaFileHash`, `TIFFHash`, `MP4Hash`, `XmpHistoryWriter`, `ExifReadWriteIMR`, etc.
- A few legacy files use different names (`log`, `logger`) — leave when untouched.

**Placeholder style:** SLF4J `{}` placeholders, not `String.format`:
```java
LOG.warn("importFile: XMP history write skipped for {} (ExifTool unavailable?): {}",
         file, e.getMessage());
```

**`System.out.println` is still present** in ~29 files for legacy debugging/benchmark output. Acceptable in:
- `HashSpeedComparisonTest` (a benchmark, by design)
- `main(String[] args)` smoke-test entrypoints inside service classes (`MediaFileHash.main`, `JPGHash.main`, `ExifService.main`)
- Do NOT use `System.out` in new production code paths.

## Nullability

**`Optional<T>` is NOT used** in business/service code (only appears in JavaFX `TableColumn`-related DTO getters: `DirectorySummaryDTO`, `FolderSummaryDTO`, `FileSummaryDTO`).

**Null returns are the contract:**
- `JPGHash.readImageHash(File)` → `String or null`
- `MediaFileVersionDAOImplHib.getMediafileVersionByFileHash(String)` → entity or `null`
- `XmpAppSegment.findXmpApp1(...)` → segment or `null`

Callers defend with explicit null checks (`if (xmpSeg == null) return false;`).

**Annotations:**
- `org.jetbrains.annotations` is on the classpath (`pom.xml`) but `@Nullable` / `@NotNull` are **not** used systematically
- Do not introduce them on a per-file basis; consistency is lacking

**Sentinel constants** are preferred over null in hash code:
- `MediaFileHash.EMPTYHASH = "XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"` — "no hash computable"
- `MediaFileHash.UNKNOWN   = "ZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZ"` — "unknown file type"
- Callers compare with `.equals(...)` (`if (MediaFileHash.EMPTYHASH.equals(imageHash)) ...`)

## Concurrency

- `FolderWatchService` runs a daemon thread (`src/main/java/org/nyusziful/Main/FolderWatchService.java:70-72`)
- Shared mutable state uses `volatile` (`running`, `paused`, `listener`) — no `synchronized` blocks
- `ConcurrentHashMap` backs `MediaFileHash.CACHE` (line 77)
- Tests use `BlockingQueue` / `LinkedBlockingQueue` to receive cross-thread events (see `FolderWatchImportTest:54`)

## Function / Method Design

**Size:** Wide range. Hashing / parsing methods are long (100+ lines) due to byte-level protocol handling — tolerated for that domain (`JPGHash.scan`, `JPGHash.addBackupExif`). Service orchestrators are short (`ImportService.importFile` ≈ 25 lines).

**Parameters:** `File` is the universal handle for file-system input (not `Path`). `Path` is used only at the `FolderWatchService` / temp-directory boundary.

**Return values:**
- Orchestration / side-effect methods return `boolean` (success indicator)
- Read methods return either the value or `null`
- DTOs (`ImageDTO`, `Meta`) are passed in and mutated (see `JPGHash.readDigest(byte[], ImageDTO)`) — **in-out parameter pattern**, a deliberate choice to avoid allocating many wrapper DTOs while scanning large files

## Module / Access Visibility

- `public` on service static methods that act as the API (`JPGHash.writeImageHash`, `ExifService.addXmpHistoryEvent`)
- `static final` package-private constants on helper classes (`XmpHistoryWriter.XMPMM_NS`, `STEVT_NS`) — intentionally exposed to tests in the same package
- Inner classes: `static class` for test-parameter holders (`HashTest.TestData`, `JPGHashTest.TestData`) and for event carriers (`FolderWatchImportTest.FileEvent`)

## Where to Add New Code

| Kind of code | Location |
|---|---|
| Import / folder-watch orchestration | `src/main/java/org/nyusziful/Main/` |
| Hash / file-structure parsing | `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/` |
| EXIF / XMP read-write | `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/` |
| JPA entities | `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/` |
| DAOs | `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/` (interface + `...DAOImplHib` impl) |
| DTOs | `src/main/java/org/nyusziful/pictureorganizer/DTO/` |
| UI controllers / JavaFX | `src/main/java/org/nyusziful/pictureorganizer/UI/` |

When adding a new service method on the import pipeline, wire it via `ImportService` rather than teaching callers to call `JPGHash` / `ExifService` directly.

---

*Convention analysis: 2026-04-19*
