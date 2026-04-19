# Testing Patterns

**Analysis Date:** 2026-04-19

## Test Framework

- **JUnit 4.13.2** (`junit:junit`, `pom.xml:209-214`, scope `test`). No JUnit 5, no TestNG, no AssertJ.
- **Hamcrest 2.2** (`org.hamcrest:hamcrest-core`) is on the classpath but unused — tests rely on JUnit `Assert.*`, not `assertThat`.
- `maven-surefire-plugin:2.16` (`pom.xml:44-52`) — the only customization is adding `${java.home}/lib/jfxrt.jar` to the test classpath (legacy JavaFX shim).
- **No mocking framework** — no Mockito / PowerMock / EasyMock anywhere. Test doubles are hand-rolled lambdas against small single-method interfaces such as `src/main/java/org/nyusziful/Main/HashChecker.java`:
  ```java
  HashChecker checker = hash -> dao.getMediafileVersionByFileHash(hash) != null;
  ```
  (`src/test/java/org/nyusziful/Main/FolderWatchImportTest.java:66`)
- **Parameterized runner** in `src/test/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHashTest.java`, `HashTest.java`, and `src/test/java/org/nyusziful/pictureorganizer/Service/ExifUtils/ExifReadWriteTest.java`:
  ```java
  @RunWith(Parameterized.class)
  public class JPGHashTest {
      static class TestData { ... }
      private static final TestData[] TESTS = new TestData[] { ... };
      @Parameterized.Parameters
      public static List<TestData> data() { return Arrays.asList(TESTS); }
  }
  ```

**Run commands:**
```
mvn test
mvn test -Dtest=JPGHashTest
mvn test -Dtest=HashUnitTest#processHash_knownMD5EmptyString
```

## Test File Organization

Standard Maven layout under `src/test/java/`, packages mirror production. Key areas:
- `src/test/java/org/nyusziful/Main/` — `FolderWatchImportTest.java`, `ImportIntegrationTest.java` (integration tests for the newer import flow)
- `src/test/java/org/nyusziful/pictureorganizer/DAL/` — `ExifBlobTest.java`, `ImageServiceTest.java`, `MediaDirectoryServiceTest.java`
- `src/test/java/org/nyusziful/pictureorganizer/Service/Hash/` — `HashUnitTest.java` (pure unit), `JPGHashTest.java` (parameterized), `HashTest.java` (parameterized), `HashSpeedComparisonTest.java` (benchmark, no asserts)
- `src/test/java/org/nyusziful/pictureorganizer/Service/ExifUtils/` — `XmpHistoryWriterTest.java`, `ExifReadWriteTest.java`, `ExifReadTest.java`, `ExifWriteTest.java`, `ExifPreReadTest.java`
- `src/test/java/org/nyusziful/pictureorganizer/Service/Rename/` — `fileRenamerTest.java`, `fileVersionTest.java`, `mediaDirectoryTest.java` (legacy lowercase-first-letter names)
- `src/test/resources/` — real binary media fixtures

**Naming:** `{ClassUnderTest}Test` is dominant; legacy lowercase-first-letter classes (`fileRenamerTest`, `fileVersionTest`, `mediaDirectoryTest`) should not be replicated.

## Test Structure

**Integration tests** use a single `@Test` method organised into commented phases with Unicode box-drawing separators:
```java
@Test
public void testNewJpgImportScenario() throws Exception {
    // ── 1. Copy a pure JPEG (no hash, no backup) into the watched folder ──
    ...
    // ── 2. Wait for the watch service to detect the file ─────────────────
    ...
}
```
Seen in `src/test/java/org/nyusziful/Main/FolderWatchImportTest.java:83-174` and `src/test/java/org/nyusziful/Main/ImportIntegrationTest.java:74-135`.

**Unit tests** (e.g. `HashUnitTest`, `XmpHistoryWriterTest`) use many small `@Test` methods grouped by `// ── section ──` comments.

**Test-method naming styles (all three coexist):**
- `{method}_{condition}_{expectation}` — the pattern to prefer for new unit tests (`processHash_allZeroBytes_returns32Zeros`, `getType_jpg_returnsJPG`)
- Scenario style — `testNewJpgImportScenario`, `happyPath_importThenEditMetadataThenAmendHistory`
- Classic `testXxx` prefix — `testExifToMeta`, `testDeltaJsonFormat_withValues`

**@Before / @After** (JUnit 4, not JUnit 5 equivalents). `@Rule TemporaryFolder` is used in `src/test/java/org/nyusziful/pictureorganizer/Service/ExifUtils/XmpHistoryWriterTest.java:22-23`.

**Assertion style:** Always include a descriptive message as the first arg:
```java
assertTrue("Watcher should be paused", watcher.isPaused());
assertEquals("Persisted hash must match image hash", imageHash, record.getFilehash());
```

`Assume.assumeTrue(...)` is used to skip environment-dependent tests (`src/test/java/org/nyusziful/Main/ImportIntegrationTest.java:75`).

## Temporary Files and Fixtures

Two patterns coexist — both acceptable:
1. `Files.createTempDirectory(...)` + `FileUtils.deleteDirectory(...)` cleanup — used in `Main/` integration tests (`FolderWatchImportTest:68`, `ImportIntegrationTest:62`, `HashSpeedComparisonTest:43`).
2. `@Rule TemporaryFolder` — used in `XmpHistoryWriterTest.java`.

## Test Resources

- Location: `src/test/resources/` wired in by `pom.xml:28-32`.
- Real binary fixtures, hand-curated: `DSC08806.jpg`, `DSC08806_bak.jpg` (with BACKUPID APP1 segment), `20160627_183440_GT-I9195I-20160627_173440.jpg` (structurally truncated, used for negative tests), RAW (`.ARW`, `.dng`), video (`.MP4`, `.3GP`), and legacy parameterized-test fixtures with embedded hashes in the filename.
- Recent commit history (`0f6fec4 git commit test data added as LFS`, `2ad1ab3 lfs tracking`) indicates fixtures are tracked via **Git LFS**.
- Loading convention — always via the context class loader:
  ```java
  File src = new File(getClass().getClassLoader().getResource(TEST_JPG).getFile());
  ```
  Repeated identically in `FolderWatchImportTest:88`, `ImportIntegrationTest:78`, `HashUnitTest:324`, `JPGHashTest:61`, `HashSpeedComparisonTest:42`.
- **Never mutate the fixture in place** — copy to a temp dir first; `XmpHistoryWriterTest.testAddEventToJpg_fileReadableAfterWrite:177-185` explicitly asserts original CRC is unchanged.
- No fixture factories — real files only.

## Database Test Strategy

- In-memory H2 via a dedicated persistence unit `h2-picture` in `src/main/resources/META-INF/persistence.xml` (`hibernate.hbm2ddl.auto=create-drop`, `MODE=MySQL`).
- Production PU is `mysql-picture` (`validate` mode).
- Dep: `com.h2database:h2:2.2.224`, scope `test` (`pom.xml:280-285`).
- Required `@Before` sequence (order matters — must precede the first `JPAConnection.getInstance()` call):
  ```java
  JPAConnection.shutdown();
  JPAConnection.resetInstance();
  JPAConnection.setMode(JPAConnection.DBMode.TEST);
  ```
- Always restore in `@After`: `JPAConnection.setMode(JPAConnection.DBMode.PROD);`
- See `src/test/java/org/nyusziful/Main/ImportIntegrationTest.java:55-71`.

## External-Tool Dependencies

Some tests need **ExifTool** on `PATH`. They skip gracefully:
```java
private static boolean exifToolAvailable() {
    try {
        Process p = new ProcessBuilder("exiftool", "-ver").redirectErrorStream(true).start();
        return p.waitFor() == 0;
    } catch (Exception e) { return false; }
}
```
(`src/test/java/org/nyusziful/Main/ImportIntegrationTest.java:141-149`)

Missing-fixture degradation uses a `System.out.println("Skipping..."); return;` pattern (`XmpHistoryWriterTest:169-172`).

## Coverage Tooling

**None configured.** No JaCoCo, no Cobertura, no surefire-report coverage plugin in `pom.xml`.

## Test Types Present

- **Unit** — `HashUnitTest.java`, `XmpHistoryWriterTest.java`
- **Parameterized structural** — `JPGHashTest.java`, `HashTest.java`, `ExifReadWriteTest.java`
- **Integration (JPA + FS + optional ExifTool)** — `FolderWatchImportTest.java`, `ImportIntegrationTest.java`, the `DAL/*Test.java` family
- **Benchmark (no asserts)** — `HashSpeedComparisonTest.java` prints ms/op intentionally without assertions so it cannot be flaky on CI
- **E2E / UI** — none; JavaFX controllers are untested

## Common Patterns

- **Cross-thread verification** via `BlockingQueue` + `poll(timeout, TimeUnit)` (`FolderWatchImportTest:54-97`).
- **Byte-level diff helpers** as private static methods in the test class (`assertOnlyXmpAdded` in `FolderWatchImportTest.java:186-244`).
- **CRC "untouched" check** via `FileUtils.checksumCRC32(...)` (`XmpHistoryWriterTest.java:177-185`).
- **Parked prototype tests** use `@Ignore` + `fail("The test case is a prototype.")` (`ExifReadWriteTest.testGetExif`, `testUpdateExif`, `testReadMeta`).

## Adding a New Test — Rules

1. Put it under `src/test/java/` mirroring the production package.
2. Use JUnit 4 annotations only: `@Test`, `@Before`, `@After`, `@Ignore`, `@Rule TemporaryFolder`, `@RunWith(Parameterized.class)`.
3. `import static org.junit.Assert.*;` — do not introduce `assertThat` / Hamcrest.
4. DB-backed tests: `JPAConnection.shutdown() -> resetInstance() -> setMode(TEST)` in `@Before`; restore `setMode(PROD)` in `@After`.
5. FS tests: `Files.createTempDirectory(...)` + `FileUtils.deleteDirectory(...)`, or `@Rule TemporaryFolder`.
6. External-tool dependencies: guard with `Assume.assumeTrue("...", toolAvailable())`.
7. Cross-thread verification: `BlockingQueue` drained with `poll(timeout, TimeUnit)`.
8. Prefer `assertXxx(message, expected, actual)` over the two-arg overloads.
9. Do not add new lowercase-first-letter test class names.

*Testing analysis: 2026-04-19*
