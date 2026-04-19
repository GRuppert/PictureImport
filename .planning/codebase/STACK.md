# Technology Stack

**Analysis Date:** 2026-04-19

## Languages

**Primary:**
- Java 21 - All application code (source/target set in `pom.xml` via `maven.compiler.source`/`maven.compiler.target`)

**Secondary:**
- SQL (MySQL dialect) - Database schema and migration scripts under `src/main/resources/SQL/` and project-root `*.sql` files (e.g. `createDB.sql`, `albums.sql`, `migration_of_media_file.sql`, `duplicates.sql`)
- FXML - JavaFX UI layouts in `src/main/resources/fxml/` (e.g. `main.fxml`, `comparePanel.fxml`, `mediaFileTableView.fxml`)
- CSS - JavaFX stylesheets in `src/main/resources/styles/` (e.g. `Charts.css`)

## Runtime

**Environment:**
- JRE/JDK 21 (launch4j plugin pins `minVersion` to `${maven.compiler.target}` = 21 for both generated `.exe` launchers)

**Package Manager:**
- Maven - Build + dependency management via `pom.xml`
- Lockfile: none (Maven does not use lockfiles; versions pinned directly in `pom.xml`)

## Frameworks

**Core:**
- JavaFX 21 (with `java.fx.version` placeholder `23-ea+22` declared for `javafx-controls`/`javafx-fxml` in properties but overridden to `21` by concrete `javafx-base`/`javafx-graphics`/`javafx-controls`/`javafx-fxml`/`javafx-swing` deps) - Desktop UI, launched from `src/main/java/org/nyusziful/pictureorganizer/Main/PictureOrganizer.java` via `Application.start(Stage)` loading `/fxml/main.fxml`
- Hibernate ORM 6.4.4.Final (`hibernate-core`, `hibernate-c3p0`) - JPA provider
- Jakarta Persistence API 3.1.0 - JPA entity/EntityManager abstractions used by `src/main/java/org/nyusziful/pictureorganizer/DAL/JPAConnection.java` and `src/main/java/org/nyusziful/Main/ImportService.java`
- c3p0 (via `hibernate-c3p0`) - JDBC connection pool (config: `src/main/resources/c3p0.properties`)

**Testing:**
- JUnit 4.13.2 - Unit/integration test runner (all test classes use `org.junit.Test`, e.g. `src/test/java/org/nyusziful/Main/FolderWatchImportTest.java`, `src/test/java/org/nyusziful/Main/ImportIntegrationTest.java`, `src/test/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriterTest.java`, `src/test/java/org/nyusziful/pictureorganizer/Service/Hash/HashSpeedComparisonTest.java`)
- Hamcrest-core 2.2 - Matchers (test scope)
- H2 Database 2.2.224 (test scope) - In-memory DB backing the `h2-picture` persistence unit (MySQL compatibility mode) so integration tests do not need a running MySQL server

**Build/Dev:**
- `maven-compiler-plugin` 3.8.1 - Java compilation (source/target 21)
- `maven-surefire-plugin` 2.16 - Test execution (configured to add `${java.home}/lib/jfxrt.jar` to classpath)
- `maven-assembly-plugin` - Produces fat jar via `jar-with-dependencies` descriptor in the `package` phase
- `launch4j-maven-plugin` 2.3.3 - Wraps the fat jar into two Windows EXEs (`target/hash.exe` console launcher for `org.nyusziful.pictureorganizer.Service.Hash.HashToFile` and `target/verify.exe` GUI launcher for `org.nyusziful.pictureorganizer.Service.Hash.VerifyHash`)
- `javafx-maven-plugin` 0.0.8 - Runs the JavaFX app (main class `org.nyusziful.pictureorganizer.Main.PictureOrganizer`)

## Key Dependencies

**Critical (media/EXIF/hashing business logic):**
- `com.drewnoakes:metadata-extractor` 2.19.0 - Read-side EXIF/XMP/container parser. Heavily used by `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteIMR.java` (JPEG, TIFF, PNG, BMP, GIF, AVI, QuickTime/MOV, MP4, HEIF readers) and by `src/main/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriter.java` for pulling existing XMP out of a JPEG before amending it.
- `com.adobe.xmp:xmpcore` 6.1.11 - Adobe XMP Core for parsing/mutating/serialising XMP metadata. Used in `XmpHistoryWriter.java` (`XMPMetaFactory`, `XMPSchemaRegistry`, `PropertyOptions`, `SerializeOptions`) to append `xmpMM:History` entries with a proprietary `porg:` namespace (`https://pictureorganizer.nyusziful.org/xmp/1.0/`).
- `commons-io:commons-io` 2.11.0 - `FilenameUtils` (extension handling in `MediaFileHash.java`, `ExifReadWriteIMR.java`, `XmpHistoryWriter.java`) and `FileUtils` (test fixtures copy files into temp watch dirs).
- `com.garmin.fit:FIT` 2.0.20.16 - Garmin FIT SDK, declared with `<scope>system</scope>` and `<systemPath>${project.basedir}/src/main/resources/fit.jar</systemPath>` (bundled jar at `src/main/resources/fit.jar`). Imported only by `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/IfdNames.java` and `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — currently referenced but not a hot path for the import flow.
- `com.univocity:univocity-parsers` 2.9.1 - CSV/TSV parsing; imported in `src/main/java/org/nyusziful/pictureorganizer/Service/Comparison/StaticTools.java`.
- `mysql:mysql-connector-java` 8.0.29 - JDBC driver for production MySQL (`jdbc:mysql://127.0.0.1:3306/pictureorganizer` / `devpictureorganizer`).
- `org.modelmapper:modelmapper` 3.0.0 - Entity↔DTO mapping.

**Hashing (JDK-native, no external deps):**
- `java.security.MessageDigest` (MD5) + `java.security.DigestInputStream` - All content hashing in `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/MediaFileHash.java`, `JPGHash.java`, `MP4Hash.java`, `TIFFHash.java`. No third-party hashing library is used.

**Logging:**
- `org.slf4j:slf4j-api` 2.0.5 - Logging facade
- `org.apache.logging.log4j:log4j-slf4j2-impl` 2.20.0 - SLF4J → Log4j2 bridge
- `org.apache.logging.log4j:log4j-core` 2.20.0 + `log4j-api` 2.20.0 - Log4j2 implementation (config at `src/main/resources/log4j2.xml`, rolling file appender writing to `../pictureOrganizer/logs/logAllfile.log`)

**Infrastructure / misc:**
- `org.jetbrains:annotations` 23.1.0 - Nullability annotations (compile scope)

## Configuration

**Environment:**
- JPA/Hibernate: `src/main/resources/META-INF/persistence.xml` defines two persistence units:
  - `mysql-picture` (prod/dev): MySQL dialect, `hbm2ddl.auto=validate`, user `picture` / password `picture` hardcoded in XML, URL set programmatically in `JPAConnection` based on `DBMode` (`PROD` → `pictureorganizer`, `DEV` → `devpictureorganizer`).
  - `h2-picture` (test only): H2 in-memory (`jdbc:h2:mem:testpictorg;MODE=MySQL;DB_CLOSE_DELAY=-1`), `hbm2ddl.auto=create-drop`.
- Connection pool: `src/main/resources/c3p0.properties` (debug unreturned connection traces, 2s timeout, SLF4J logger).
- Logging: `src/main/resources/log4j2.xml` (console + rolling file, Hibernate SQL set to debug/trace).
- User preferences: `java.util.prefs.Preferences.userNodeForPackage(PictureOrganizer.class)` in `src/main/java/org/nyusziful/pictureorganizer/Main/CommonProperties.java` stores last input/output directories on the OS-native preference store.

**Key configs required at runtime:**
- MySQL reachable at `jdbc:mysql://127.0.0.1:3306/` with database `pictureorganizer` (or `devpictureorganizer` in DEV mode) and user `picture`/`picture`. **Plaintext credentials committed in `persistence.xml`.**
- `exiftool` on `PATH` for metadata-write operations (see INTEGRATIONS.md).
- Legacy `old.hibernate.cfg.xml` present at `src/main/resources/old.hibernate.cfg.xml` (not wired in — superseded by `persistence.xml`).

**Build:**
- `pom.xml` at project root — single-module Maven project.
- No `.gitignore`-listed `.env`/secrets files detected at the root (env-var secrets pattern is not used).

## Platform Requirements

**Development:**
- JDK 21
- Maven 3.x
- MySQL 8 server for non-test runs (or use `JPAConnection.setMode(DBMode.TEST)` to run against H2)
- ExifTool binary on `PATH` for XMP write and history-append features
- Windows is the development host (hard-coded `C:\` defaults in `CommonProperties`, launch4j produces `.exe` wrappers, absolute Windows paths in `main(...)` stubs across `MediaFileHash`, `ExifReadWriteIMR`, `ExifReadWriteET`)

**Production:**
- Windows desktop deployment via the two launch4j-generated executables (`target/hash.exe`, `target/verify.exe`) plus the JavaFX fat jar (`target/pictureOrganizer-3.0-SNAPSHOT-jar-with-dependencies.jar`).
- Local MySQL 8 instance on `127.0.0.1:3306`.

---

*Stack analysis: 2026-04-19*
