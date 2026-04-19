# External Integrations

**Analysis Date:** 2026-04-19

## APIs & External Services

No network-facing APIs (REST, GraphQL, gRPC, cloud SDKs) are integrated. PictureImport is an offline desktop application; every "integration" is either a local process, a bundled JVM library, or the local filesystem. Detected integration surfaces below:

**External Process (shelled out):**
- **ExifTool** (Phil Harvey's `exiftool` binary) — Required on `PATH`.
  - Invoker: `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java`
    - `exifTool(String[] parameters, File directory)` uses `Runtime.getRuntime().exec(parameters, null, directory)` with two reader threads for stdout/stderr on `ISO-8859-1`.
    - `exifTool_builder(...)` is an alternative `ProcessBuilder`-based implementation (currently unused).
  - Facade: `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifService.java` exposes `getExif(...)`, `createXmp(File)`, `updateExif(List<String>, File)`, `addXmpHistoryEvent(...)`.
  - Used by:
    - `src/main/java/org/nyusziful/Main/ImportService.java#importFile(File)` — appends an IMPORT event to `xmpMM:History` (best-effort, catches `RuntimeException` from a missing binary and logs a warning without failing the import).
    - `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java#writeXmpToImageViaExifTool` — writes mutated XMP back into JPEGs via `-xmp<=<tmp>.xmp`.
  - Failure mode: if `exiftool` is not on `PATH`, a `RuntimeException` surfaces from the shell call; `ImportService.importFile` downgrades it to a `WARN` log so DB + embedded image hash writes still succeed.

**External Process (minor):**
- **Windows `cmd /c vol`** — `src/main/java/org/nyusziful/pictureorganizer/Service/DriveService.java:30` shells out (`Runtime.getRuntime().exec("cmd /c vol "+ letter + ":")`) to read Windows drive labels. Windows-only.
- **PowerShell `Get-FileHash`** — Dead/experimental code in `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java#getFullHashPS` (builds a `powershell.exe Get-ChildItem ... | Get-FileHash -Algorithm MD5 >> e:\ps.md5` pipeline). Not invoked from the active import path.

**In-process libraries (bundled JARs, treated as integrations because they parse external container formats):**
- **metadata-extractor** (`com.drewnoakes:metadata-extractor:2.19.0`) - Reads EXIF/XMP/container metadata from JPEG, TIFF (incl. ARW/DNG/NEF), PNG, BMP, GIF, AVI, QuickTime/MOV, MP4, HEIF. Entry points in `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java#readDrew` and `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java#readXmpMetaFromImage`.
- **Adobe XMP Core** (`com.adobe.xmp:xmpcore:6.1.11`) - Mutates and serialises XMP packets. Used in `XmpHistoryWriter.java` to register the proprietary `porg` namespace (`https://pictureorganizer.nyusziful.org/xmp/1.0/`) and append `xmpMM:History` structs with `stEvt:`/`porg:` fields. `XMPMetaFactory.serializeToBuffer(..., SerializeOptions().setUseCompactFormat(true))` is used before ExifTool embeds the result.
- **Garmin FIT SDK** (`com.garmin.fit:FIT:2.0.20.16`, system-scoped jar at `src/main/resources/fit.jar`) - Declared as a system dependency; imported by `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/IfdNames.java` and `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java`. Not exercised from the filesystem-watch/import flow analysed here.

## Data Storage

**Databases:**
- **MySQL 8** (production/dev)
  - Connection: `jdbc:mysql://127.0.0.1:3306/pictureorganizer` (PROD) or `jdbc:mysql://127.0.0.1:3306/devpictureorganizer` (DEV), with `useUnicode=yes&characterEncoding=UTF-8`.
  - Credentials: `picture`/`picture`, hardcoded in `src/main/resources/META-INF/persistence.xml` (lines 32-33).
  - Driver: `mysql:mysql-connector-java:8.0.29`.
  - Client: Hibernate 6.4.4.Final via Jakarta Persistence.
  - Pool: c3p0 (`hibernate-c3p0` + `src/main/resources/c3p0.properties`).
  - Schema: managed externally via scripts in `src/main/resources/SQL/` (`schema.sql`, `duplicateSchema.sql`, `Drive20231217.sql`, `EmplyTables20231217.sql`, `VersionCleanUpHelper.sql`) and project-root ad-hoc scripts (`createDB.sql`, `albums.sql`, `migration_of_media_file.sql`, `check_migration.sql`, `non-hashed_duplicates.sql`, `original_names.sql`, `query.sql`). Hibernate `hbm2ddl.auto=validate` at runtime.
  - Entrypoint: `src/main/java/org/nyusziful/pictureorganizer/DAL/JPAConnection.java` (singleton, mode enum `TEST`/`DEV`/`PROD`, defaults to `PROD`). Secondary `src/main/java/org/nyusziful/pictureorganizer/DAL/HibConnection.java` builds a bare Hibernate `SessionFactory` from `persistence.xml`.
  - DAOs: `src/main/java/org/nyusziful/pictureorganizer/DAL/DAO/` (e.g. `MediaFileVersionDAOImplHib`).
- **H2 in-memory** (test-only)
  - Persistence unit: `h2-picture` in `src/main/resources/META-INF/persistence.xml`.
  - URL: `jdbc:h2:mem:testpictorg;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE`, user `sa`.
  - Dialect: `org.hibernate.dialect.H2Dialect`; `hbm2ddl.auto=create-drop`.
  - Activated via `JPAConnection.setMode(DBMode.TEST)` before `getInstance()`.

**File Storage:**
- Local filesystem only. No S3 / Azure Blob / GCS / network share abstractions detected.
- Media files live on the user's drives (Windows paths like `G:\Pictures\Photos\...` hard-coded in `main(...)` stubs of `MediaFileHash`, `ExifReadWriteIMR`, `ExifReadWriteET`).
- Integrity sidecars: for each JPEG the importer writes a `<file>.bak` EXIF backup (`BACKUPID` APP1 segment + `.bak` sidecar) via `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java#addBackupExif`.
- Logs roll to `../pictureOrganizer/logs/logAllfile.log` (config: `src/main/resources/log4j2.xml`).

**Caching:**
- In-process `ConcurrentHashMap` at `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java#CACHE` keyed by `(canonicalPath, lastModified, size)` → `ImageDTO`. Memory-only, process-lifetime.
- JVM-managed `java.util.prefs.Preferences.userNodeForPackage(PictureOrganizer.class)` in `src/main/java/org/nyusziful/pictureorganizer/Main/CommonProperties.java` persists user-chosen input/output directories (`InputDirectory`, `OutputDirectory`) to the OS preference backing store (Windows registry).

## Authentication & Identity

**Auth Provider:**
- None. Single-user desktop application with no login, tokens, OAuth, SSO, or session management.
- Database is authenticated via hard-coded JDBC username/password (`picture`/`picture`) in `persistence.xml` (lines 32-33). There is no auth layer above the DB.

## Monitoring & Observability

**Error Tracking:**
- None. No Sentry / Rollbar / Bugsnag / Datadog SDK in `pom.xml`.

**Logs:**
- Log4j2 + SLF4J. Config: `src/main/resources/log4j2.xml`.
  - Console appender (`STDOUT`) and rolling file appender (`FILE`) writing to `${basePath}/logAllfile.log` with `basePath=../pictureOrganizer/logs`, 19500 KB rollover, 10 file retention.
  - Hibernate SQL + bind parameters logged at DEBUG/TRACE; `com.mchange` (c3p0) at DEBUG.
  - Root level: `INFO`.

**Metrics:**
- None.

## CI/CD & Deployment

**Hosting:**
- Desktop Windows. Distribution artefacts produced by `mvn package`:
  - `target/pictureOrganizer-3.0-SNAPSHOT-jar-with-dependencies.jar` (fat jar, `maven-assembly-plugin`).
  - `target/hash.exe` (launch4j console wrapper, main class `org.nyusziful.pictureorganizer.Service.Hash.HashToFile`).
  - `target/verify.exe` (launch4j GUI wrapper, main class `org.nyusziful.pictureorganizer.Service.Hash.VerifyHash`).
  - JavaFX main app launched via `javafx-maven-plugin` or directly via `mainClass=org.nyusziful.pictureorganizer.Main.PictureOrganizer`.

**CI Pipeline:**
- None detected. No `.github/workflows/`, `.gitlab-ci.yml`, `Jenkinsfile`, `.circleci/`, `azure-pipelines.yml`, or `bitbucket-pipelines.yml` found at the repo root.

## Environment Configuration

**Required env vars:**
- None read from `System.getenv(...)` in the analysed code. Configuration is via:
  - `persistence.xml` (hardcoded DB credentials + dynamically-built URL in `JPAConnection`).
  - `log4j2.xml` (hardcoded log path).
  - `c3p0.properties`.
  - Java `Preferences` (user-scoped, for input/output dirs).

**Secrets location:**
- DB credentials are committed to source control in `src/main/resources/META-INF/persistence.xml` (see CONCERNS.md when written). No `.env`, `.env.*`, `credentials.*`, or `secrets/` files detected in the repo.

## Filesystem Watchers

- **`java.nio.file.WatchService`** (JDK-native, `FileSystems.getDefault().newWatchService()`) — primary real-time integration point.
  - Location: `src/main/java/org/nyusziful/Main/FolderWatchService.java`.
  - Registers `StandardWatchEventKinds.ENTRY_CREATE` on a single `Path watchDir`. Runs a daemon thread `"FolderWatchService"` looping on `watchService.take()`.
  - For each new `.jpg`/`.jpeg`, sleeps 200 ms (let the OS flush the file), computes the media-only hash via `MediaFileHash.getHash(file)`, then reports a `Set<FileStatus>` (`NOT_IN_DB`, `EXIF_BACKUP_MISSING`, `HASH_MISSING`) to a registered `FileEventListener`.
  - DB existence check is delegated via the `src/main/java/org/nyusziful/Main/HashChecker.java` interface (production: Hibernate/MySQL DAL; tests: in-memory double).
  - Exposes `pause()` / `resume()` (volatile flag) and `stop()` (interrupts the thread and closes the `WatchService`).

## Metadata Extraction / Writing

- **Reading (in-process)**: `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java`
  - `readDrew(InputStream, String name)` dispatches by extension to the appropriate metadata-extractor reader: `JpegMetadataReader`, `TiffMetadataReader` (also handles ARW/DNG/NEF), `PngMetadataReader`, `BmpMetadataReader`, `GifMetadataReader`, `AviMetadataReader`, `QuickTimeMetadataReader`, `Mp4MetadataReader`, `HeifMetadataReader`.
  - XMP sidecars (`.xmp`) parsed directly with `XMPMetaFactory.parse(inputStream)`.
  - Produces `Meta` DTOs populated from tags including `Model`, `Make`, `Date/Time Original`, `Offset Time Original` (`0x9011`), `Creation Time` (MP4), `xmp:Rating`, `Orientation`, Sony Makernote `Sequence Number`, `Image Quality`, `Duration`, `Keywords`, `Image Description`.
- **Writing (via ExifTool)**: `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteET.java`
  - `updateExif(List<String>, File)` runs `exiftool -overwrite_original <args...>` in the target directory.
  - `createXmp(File)` generates a `.xmp` sidecar via `exiftool <file> -o <file>.xmp`.
- **XMP History writing (hybrid)**: `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java`
  - XMP sidecars: mutated in-memory with Adobe XMP Core and written directly (temp-file + atomic rename).
  - JPEGs: XMP extracted via metadata-extractor, mutated with XMP Core, serialised to a `porg_xmp_*.xmp` temp file, then embedded back with `exiftool -xmp<=<tmp>`.
  - Registers custom namespace `porg` → `https://pictureorganizer.nyusziful.org/xmp/1.0/` once in a static initialiser; appends `xmpMM:History` structs with `stEvt:when`, `stEvt:ver`, `porg:changes` (an ordered array of JSON-serialised `MetadataChange` records), and optional `porg:previousImageHash`.

## Hashing (Media-content MD5)

All hashing is JDK-native (`java.security.MessageDigest` with algorithm `"MD5"`, wrapped in `DigestInputStream`). No third-party hashing lib. Entry points:

- **Dispatcher**: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java`
  - Enum `Type` maps extensions → hasher: `MP4`/`3GP` → MP4 hasher; `JPG`/`JPEG` → JPG hasher; `ARW`/`DNG`/`NEF`/`TIF`/`TIFF` → TIFF hasher.
  - `getHash(File)` / `getHash(File, boolean forceCalc)` consult a `ConcurrentHashMap` cache keyed by `(canonicalPath, lastModified, size)` before reading the file.
  - `compute(File)` loads the whole file into a `byte[]` (for files < `Integer.MAX_VALUE - 5`) and streams through a single `DigestInputStream` to compute the `fullHash`, then calls the per-type `readDigest(byte[], ImageDTO)` to compute the `mediaHash`.
  - Constants: `EMPTYHASH = "X"*32`, `UNKNOWN = "Z"*32`.
- **JPEG**: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — parses APP1/APP2/COM segments (`JPEGMediaFileStruct`, `JPEGSegment`, `XmpAppSegment`), hashes only the entropy-coded image data. Writes/reads the `porg:ImageHash` and `porg:XmpIntegrity` XMP fields inline (without shelling ExifTool) and manages a `BACKUPID` APP1 segment + `.bak` sidecar.
- **MP4/3GP**: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MP4Hash.java` — walks the ISO-BMFF box tree, hashes only the `mdat` box payload.
- **TIFF/RAW (ARW/DNG/NEF)**: `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java` + `TIFFMediaFileStruct`, `Ifd`, `ImageFileDirectory`, `IfdTag`, `IfdNames` — hashes IFD-referenced image strips/tiles (tags 273/324 offsets, 279/325 byte counts).

## Webhooks & Callbacks

**Incoming:**
- None. No HTTP server, no webhook receivers.

**Outgoing:**
- None.

## Email / Messaging / Notifications

- None detected (no JavaMail, no Twilio, no Slack SDK, no MQ client).

---

*Integration audit: 2026-04-19*
