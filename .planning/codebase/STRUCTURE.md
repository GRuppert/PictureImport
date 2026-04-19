# Directory Structure

**Analysis Date:** 2026-04-19

Standard Maven layout. Two parallel top-level Java packages coexist: the newer `org.nyusziful.Main` (the import orchestrator under active refactor per `.claude/HANDOFF.md`) and the legacy `org.nyusziful.pictureorganizer` (JavaFX app + DAL + DTO + full service tree).

## Top-Level Layout

```
PictureImport/
├── .claude/                          # Claude Code session + per-project memory
│   ├── CLAUDE.md                     # project instructions (shell rules, style)
│   ├── HANDOFF.md                    # phased refactor handoff notes (Phases 1-4)
│   └── HASH_DESIGN_MEMO.md           # design memo: sidecar hash format
├── .planning/                        # GSD planning artifacts (this folder)
│   └── codebase/                     # codebase map (this file)
├── .vscode/                          # editor config
├── .idea/                            # IntelliJ config
├── pom.xml                           # Maven build, single module
├── README.md
├── TODO                              # free-text TODO list
├── WHATSNOW                          # free-text status notes
├── *.sql                             # migration / ad-hoc query scripts (root)
├── DSC08806.jpg.bak                  # legacy fixture copy (should be moved)
├── ARCHITECTURE_CONTEXT.md           # large legacy architecture notes
├── src/
│   ├── main/
│   │   ├── java/org/nyusziful/       # production code (two top-level packages — see below)
│   │   └── resources/                # classpath resources
│   └── test/
│       ├── java/org/nyusziful/       # tests mirror production packages
│       └── resources/                # binary media fixtures (LFS-tracked)
└── target/                           # Maven output (gitignored)
```

## Java Source Root — `src/main/java/org/nyusziful/`

Two co-existing top-level packages:

### `org.nyusziful.Main` — new import orchestrator (refactor target)

```
org/nyusziful/Main/
├── FolderWatchService.java           # Watches a directory via java.nio WatchService, emits ENTRY_CREATE events
├── HashChecker.java                  # Single-method interface (isKnown(hash)) — a dedup lookup port
└── ImportService.java                # Orchestrates: hash -> dedup -> persist -> write XMP -> history
```

Entry point for the new flow. Still wired only in tests (see `CONCERNS.md` — no production wiring). Driven by `.claude/HANDOFF.md` Phases 1-4.

### `org.nyusziful.pictureorganizer` — legacy JavaFX app + full service tree

```
org/nyusziful/pictureorganizer/
├── Main/
│   ├── PictureOrganizer.java         # JavaFX Application subclass (primary UI entry)
│   ├── CommonProperties.java
│   └── PresetUseCases.java           # (scripted / manual batch entry points — heavy System.out.println)
├── DAL/                              # Data Access Layer (Hibernate / JPA)
│   ├── DAO/                          # 11 DAO interfaces + Hibernate impls (`*DAOImplHib.java`) + one local (`MediafileDAOImplLocal.java`)
│   ├── Entity/                       # JPA entities — Drive, Folder, Media, MediaFile, MediaFileVersion, MediaFileInstance; polymorphic JPG/RAW/Video subtypes; TrackingEntity base
│   ├── DBConnection.java             # Hand-rolled JPA singleton (DBMode.PROD / DBMode.TEST switch)
│   └── HibConnection.java            # Alternate Hibernate-direct connection
├── DTO/                              # Data-transfer objects — Meta, ExifDTO, FolderDTO, SummaryDTO family, ProgressDTO, VersionDTO, MediafileInstanceDTO
├── Model/                            # UI-adjacent domain models (MediaDirectoryInstance, RenameFile)
├── Service/
│   ├── Services.java                 # Registry / facade
│   ├── ImageService.java
│   ├── MediaFileService.java
│   ├── MediaFileGeneralService.java
│   ├── MediaDirectoryService.java
│   ├── MediaFileInstanceService.java # Canonical read-or-create entry point (readMediaFileInstance)
│   ├── FolderService.java
│   ├── DriveService.java             # Shells out `cmd /c vol <letter>:` — Windows-only
│   ├── Comparison/                   # Duplicate detection + JavaFX compare UI glue
│   ├── ExifUtils/                    # EXIF/XMP I/O — see below
│   ├── Hash/                         # Media hashing + JPEG/TIFF/MP4 structural walkers — see below
│   ├── Rename/                       # File renaming logic (AnalyzingMediaFile, FileNameFactory, RenameService)
│   └── TimeShift/                    # EXIF timestamp shift tooling (Collector)
└── UI/                               # JavaFX controllers + elements
    ├── Contoller/                    # NOTE: typo — should be "Controller"
    │   ├── MainController.java       # main.fxml controller
    │   ├── SummaryController.java
    │   ├── Meta{2,}TableViewController.java
    │   └── Rename/                   # rename tab controllers + selection models
    ├── Elements/                     # custom JavaFX controls (DateRangePicker)
    ├── Model/                        # observable table-view models
    ├── CurrentTask.java / Progress.java / ProgressLeakingTask.java  # async UI task wiring
    └── StaticTools.java
```

## Hash Package — `org.nyusziful.pictureorganizer.Service.Hash`

The structural core of the project. Two responsibilities coexist:
1. Media-file digest computation (`MediaFileHash`, `JPGHash`, `MP4Hash`, `TIFFHash`)
2. Low-level parsers for JPEG / TIFF byte layouts (used by the hashers to mask volatile metadata regions)

```
Service/Hash/
├── Hasher.java                       # interface (MD5 wrapper contract)
├── MediaFileHash.java                # Public entry: getHash(File) with ConcurrentHashMap<CacheKey, ImageDTO> cache
├── JPGHash.java                      # Full JPEG structural walk; writes porg:ImageHash, porg:XmpIntegrity, addBackupExif
├── MP4Hash.java                      # Full-file MD5 (treats MP4 as opaque stream)
├── TIFFHash.java                     # TIFF IFD walk; currently unsafe on MakerNote recursion — see CONCERNS.md
├── VerifyHash.java                   # Chain-of-custody verification (out-of-scope for its placement)
├── BasicFileReader.java              # Endian-aware byte reader
├── BufferedRandomAccessFile.java     # Buffered RAF wrapper
├── RandomAccessStream.java / RandomAccessByteStream.java / ReadRange.java
├── MediaFileStruct.java / MediaFileSegment.java  # base types for file structure parsing
├── JPEGMediaFileStruct.java / JPEGSegment.java / JPGCursor.java
├── TIFFMediaFileStruct.java / ImageFileDirectory.java / Ifd.java / IfdTag.java / IfdNames.java / writeIfd.java
├── ExifSegment.java                  # EXIF APP1 segment parser
└── XmpAppSegment.java                # (note: appears to live here — XMP APP1 parse/write)
```

## ExifUtils Package — `org.nyusziful.pictureorganizer.Service.ExifUtils`

```
Service/ExifUtils/
├── ExifService.java                  # Facade — readMeta, addXmpHistoryEvent
├── ExifReadWriteET.java              # ExifTool-backed read/write (spawns `exiftool.exe`)
├── ExifReadWriteIMR.java             # Metadata-extractor (drewnoakes) based read path
├── XmpHistoryWriter.java             # Writes xmpMM:History entries + custom porg:* namespace
└── MetadataChange.java               # Delta type
```

## Test Source Root — `src/test/java/org/nyusziful/`

Mirrors production package layout:

```
org/nyusziful/
├── Main/                             # tests for the new import orchestrator
│   ├── FolderWatchImportTest.java    # watcher + import pipeline integration
│   └── ImportIntegrationTest.java    # full happy-path import + metadata edit + history amend (currently red)
└── pictureorganizer/
    ├── DAL/                          # Hibernate/H2 DAL tests
    ├── Service/
    │   ├── Backend/MediaTest.java
    │   ├── ExifUtils/                # ExifRead{,Write}, XmpHistoryWriterTest
    │   ├── Hash/                     # HashUnitTest, JPGHashTest, HashTest (parameterized), HashSpeedComparisonTest (benchmark)
    │   └── Rename/                   # fileRenamerTest / fileVersionTest / mediaDirectoryTest (legacy lowercase names)
```

## Resources — `src/main/resources/`

```
src/main/resources/
├── META-INF/persistence.xml          # JPA persistence units: `mysql-picture` (PROD) + `h2-picture` (TEST)
├── db/changelog/                     # Liquibase changelogs
│   ├── db.changelog-master.xml
│   ├── v1-initial-schema.xml
│   ├── v2-normalization.xml
│   └── v3-current-additions.xml
├── SQL/                              # Ad-hoc SQL (Drive seed, schema, cleanup)
├── fxml/                             # JavaFX layouts referenced by controllers in UI/Contoller/
│   ├── main.fxml
│   ├── comparePanel.fxml / compareTableView.fxml
│   ├── folderList.fxml / mediaDirectoryList.fxml / mediaFileTableView.fxml
│   ├── metaTableView.fxml / meta2TableView.fxml
│   ├── summary.fxml / tablePanel.fxml / timeline.fxml
├── styles/Styles.css + Charts.css
├── log4j2.xml                        # logging config
├── c3p0.properties                   # C3P0 connection-pool tuning
├── old.hibernate.cfg.xml             # legacy (unused)
└── fit.jar                           # bundled jar resource
```

## Test Resources — `src/test/resources/`

Real binary media fixtures (Git LFS-tracked):
- `DSC08806.jpg`, `DSC08806_bak.jpg` — reference JPEG + a copy with the BACKUPID APP1 segment
- `20160627_183440_GT-I9195I-20160627_173440.jpg` — structurally truncated, used for negative tests
- `.ARW`, `.dng` (RAW), `.MP4`, `.3GP` (video)
- Legacy parameterized-test fixtures with the expected hash in the filename

Loaded via context classloader: `getClass().getClassLoader().getResource(TEST_JPG).getFile()`.

## Naming Conventions Observed

### Classes
- `PascalCase` throughout production (`ImportService`, `FolderWatchService`, `XmpHistoryWriter`).
- DAO impls end in `*DAOImplHib` (`MediaFileDAOImplHib`) or `*DAOImplLocal` (`MediafileDAOImplLocal` — note legacy lowercase `f` in `Mediafile`).
- DTOs end in `*DTO` (`ExifDTO`, `FolderDTO`, `ProgressDTO`, `SummaryDTO`) except `Meta.java`.
- Services end in `*Service` (`ImportService`, `ExifService`, `MediaFileService`).
- Entities are bare (`Image`, `Folder`, `MediaFile`, `MediaFileVersion`, `MediaFileInstance`).
- Polymorphic media subtypes prefix `JPG` / `RAW` / `Video` (`JPGMediaFile`, `RAWMediaFileVersion`, `VideoMediaFileInstance`).
- Legacy lowercase-first-letter classes exist in tests (`fileRenamerTest`, `fileVersionTest`, `mediaDirectoryTest`) and one entity (`m_old`). Do not replicate.

### Packages
- Single vendor root: `org.nyusziful`.
- `Main` is used twice as a package name — once as a top-level (`org.nyusziful.Main`), once nested (`org.nyusziful.pictureorganizer.Main`). Confusing but intentional — the top-level `Main` houses the new import orchestrator; the nested `pictureorganizer.Main` houses the JavaFX `Application` subclass.
- **Typo: `UI/Contoller`** (missing `r`) — reflected in package name and FXML `fx:controller=` references. Renaming cascades into imports and FXML.

### Files
- Test files: `{ClassUnderTest}Test.java` — dominant.
- Integration tests often sit next to the class under test (Main/) or under a mirrored sub-package (Service/Hash/HashSpeedComparisonTest.java).
- SQL scripts live both at repo root (*.sql — legacy) and under `src/main/resources/SQL/` — prefer the latter for new scripts.
- Markdown memos colocated with Claude session state in `.claude/` (HANDOFF.md, HASH_DESIGN_MEMO.md).

## Where to Add New Code

| Intent | Location |
|--------|----------|
| New import-pipeline step | `src/main/java/org/nyusziful/Main/` |
| New media-type hasher | `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/{Format}Hash.java` + test in mirrored path |
| New XMP field | `XmpHistoryWriter.java` + `JPGHash.java` read/write sites + test in `XmpHistoryWriterTest` |
| New JPA entity | `src/main/java/org/nyusziful/pictureorganizer/DAL/Entity/` + DAO interface + `*DAOImplHib` + Liquibase changelog in `src/main/resources/db/changelog/` |
| New DTO | `src/main/java/org/nyusziful/pictureorganizer/DTO/` ending in `*DTO` |
| New JavaFX screen | FXML under `src/main/resources/fxml/` + controller in `UI/Contoller/` (keep the typo for now to avoid cascading rename) |
| New test fixture | `src/test/resources/` — commit as LFS (check `.gitattributes`) |
| New ad-hoc SQL | `src/main/resources/SQL/` |

## Special Directories

- `.claude/` — Claude Code session memory + the live `HANDOFF.md` that orchestrates the 4-phase refactor. Treat as authoritative session state.
- `.planning/` — GSD workflow output (this file lives here).
- `target/` — Maven build output; gitignored.
- `.idea/`, `.vscode/` — editor configs; partially committed.
- Repo root scatter — `ARCHITECTURE_CONTEXT.md`, `TODO`, `WHATSNOW`, `DSC08806.jpg.bak`, and the nine `*.sql` files at root are legacy and candidates for relocation (into `docs/`, `src/main/resources/SQL/`, and `src/test/resources/`).

*Structure analysis: 2026-04-19*
