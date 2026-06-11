# Handoff — Import orchestrator refactor

**Status: COMPLETE (2026-06-11).** All four phases landed on branch `claude1`;
`mvn test` is fully green (129 tests, 0 failures; 17 pre-existing
ExifTool/resource-gated skips). This file is now a record of what shipped plus
the open items; the phase-by-phase plan it used to contain is in git history.

## What shipped

- **Phase 1** (`8ead13a`) — `CanonicalHash → ImageHash` rename everywhere;
  `MediaFileHash.getHash` cache keyed on `(canonicalPath, lastModified, size)`
  with a `forceCalc` overload; big-I/O javadoc on the digest readers.
- **Phase 2** (`705e8eb`) — `XmpStore` choke-point (interface + `XmpMutation`
  + `JpegXmpStore` singleton). All XMP reads/writes go through it; `JPGHash`'s
  static XMP methods delegate for compatibility.
- **Phase 3** (`def1def`) — `porg:XmpIntegrity` recomputed as a post-condition
  of every `XmpStore.update`; the hash input is canonicalised through a
  parse→serialise cycle (XMPCore orders struct fields differently for fresh vs
  parsed trees — without this the integrity value never survived a read-back).
  `XmpHistoryWriter.addEvent` is pure Java (no ExifTool); structurally broken
  JPGs (e.g. the corrupt-APP1-length Samsung fixture) are refused
  byte-untouched. `importFile` is strict end-to-end — history is the
  provenance trail, not best-effort.
- **Phase 4** (`19f2b55`) — `importFile` is an idempotent state machine:
  persistence via `MediaFileInstanceService.readMediaFileInstance` (idempotent
  by drive+path), then only the missing steps run (EXIF backup → hash embed →
  IMPORT history). Non-JPG throws `UnsupportedImportTypeException`; an
  embedded hash contradicting the computed one throws
  `DivergentImportException`. `writeHistory` and the per-step facades are
  deleted. Pre-import filesystem create/modify dates are recorded in the
  IMPORT history event (`_fsCreated`/`_fsModified`) **and** restored onto the
  file after the last rewrite. A second `importFile` run changes zero bytes
  (asserted).
- **Watcher** (`59f90d7`) — `FolderWatchService` delegates to
  `com.avantra:folderwatch` 0.1.0 (recursive ReadDirectoryChangesW + IOCP via
  FFM; settled events with writer-lock probing). **Runtime requires JDK ≥ 25.**
- **`ImportE2ETest`** (`8b784bb`) — byte-level import contract: exactly two
  segments added (BACKUPID + XMP), removing them reproduces the pristine file;
  `.bak` is byte-identical to the original; media hash unchanged; full EXIF
  readable with the same values; live Exif matches the backup copy. Caught and
  fixed: MPF-trailer double-backup (backup now covers the main image's first
  Exif only) and two file-handle leaks.
- **Latent defect fixes** (`f5942c8`) — DAOs no longer capture `JPAConnection`
  at construction (test-mode `resetInstance()` works for singleton services);
  `readMediaFileInstance(File)` null-Boolean NPE; `readFileMeta(File, ZoneId)`
  stream leak.
- **Test repairs** (`3fe3fd1`) — `MediaTest` / `MediaDirectoryServiceTest`
  truncate the H2 default schema instead of hardcoded `testpictureorganizer.*`.

## Key APIs

```java
// org.nyusziful.Main.ImportService
public boolean importFile(File file);   // idempotent; throws on unsupported type / divergence

// org.nyusziful.pictureorganizer.Service.Hash.XmpStore (impl: JpegXmpStore.getInstance())
boolean update(File file, XmpMutation mutation);  // mutate + integrity recompute + atomic rewrite
String  readImageHash(File file);
boolean hasImageHash(File file);
boolean writeImageHash(File file, String hexHash);
String  readXmpIntegrity(File file);
boolean verifyXmpIntegrity(File file);

// org.nyusziful.pictureorganizer.Service.ExifUtils.XmpHistoryWriter
public static void addEvent(File file, String ver, List<MetadataChange> changes, String previousImageHash);
public static int countHistoryEvents(File file);
```

## Open items (not started)

- **Phase 5 — RAW support (separate branch).** `SidecarXmpStore` impl
  (`ExifService.createXmp` when the sidecar is missing); route TIFF types;
  RAW originality/chain-of-custody design (record `mediaHash` + `fullHash` in
  the sidecar at import; "verify originality" batch job; decide
  warn/quarantine/version on mismatch).
- **Merge notes for master:** runtime needs JDK ≥ 25 (folderwatch is
  class-file 69 / FFM) while the pom still targets 21; verify the prod MySQL
  schema against the liquibase changelogs before running against the real DB
  (`hbm2ddl.auto=validate` refuses otherwise).
- **`readMediaFileInstance` cleanups:** magic-string `whatToSave` set should be
  an `EnumSet`; duplicated `getMediafileByImage` call at
  `MediaFileInstanceService.java:420-423` (second overwrites the first);
  `notes` is mutated but never read after return.
- **`JPGHash.validateAgainstBackupExif`:** discarded
  `Arrays.equals(hash.exif, backup);` statement (dead code, owner to rule on);
  pairing assumes one Exif + one Backup (fine since main-image-only backup).
- **Watcher → import wiring:** `FolderWatchService` still only reports status;
  hooking detected files into `importFile` is future-milestone territory
  (GOV-*, see `.planning/M1-gap-report/REPORT.md`).
- **Hash-design sidebar:** trailing `[MAGIC][fullHash]` whole-file integrity
  scheme — deferred, see `.claude/HASH_DESIGN_MEMO.md`.

## Conventions (unchanged)

- Don't chain Bash commands with `&&`/`;`; separate calls. Single-quote
  Windows paths. Don't commit without asking. ExifTool is on PATH; tests that
  need it guard with `Assume`.
