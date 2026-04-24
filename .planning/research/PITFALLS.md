# Pitfalls — Project Position

**Domain:** Provenance / lineage / bit-rot-detection / baseline-backup for a multi-TB, ~100k-file personal photo+video archive
**Milestone:** M1 — Baseline-backup gap report (code + strategy only, no data scan)
**Status (2026-04-24, discussion closed):** This file records the **project's position**, not unreviewed research. Section *Current Project Rules* holds the rules decided during Phase 1 owner review (`D-NN` references resolve to `.planning/phases/01-scaffold-audit/01-CONTEXT.md`). 7 of 14 pitfalls walked (1, 2, 3, 4, 5, 6, 7). Section *Pending Owner Review* holds the remaining 7 (8–14) — **advisory heuristics only, NOT project rules**: the planner, researcher, and Phase 2 Strategy agent must not cite them as guards in REPORT.md under STR-04. Where a pending concern overlaps something already in `.planning/codebase/CONCERNS.md`, cite CONCERNS.md directly in the relevant audit subsection; otherwise flag as an Open Question.

---

## Current Project Rules

Positive statements of what the project believes about hashing identity, classification, lineage, and EXIF handling. Decided during Phase 1 owner review (2026-04-23 → 2026-04-24).

### Hashing identity

Three hashes, **distributed** across the existing schema. No single column carries combined identity.

- `fullHash` → `MediaFileVersion.filehash` — whole-file MD5. A new `fullHash` means a new version.
- `mediaHash` → `Image.odid` (reached via `MediaFileVersion → Media → Image`; unique on `(odid, type)`) — pixel/payload MD5. Stable across pure metadata rewrites; the signal for "same pixels, different metadata".
- `exifHash` — computable from `Image.orig_exif` (raw EXIF blob already stored as `byte[]`), **not currently persisted**. Real gap. AUD-01 flags this as **Missing**; Phase 2 closure = add a persistence column and populate from the existing blob.

Import / rehash code paths must write each hash to its own slot; `MediaFileVersion.equals` and dedup paths must respect the distributed identity. *(D-01, D-02)*

**Sealed questions:**
- *"Should the schema collapse the three hashes into a single column?"* → No. The three hashes live on different entities by design.
- *"Should `MediaFileVersion.filehash` carry the combined identity?"* → No. `filehash` is `fullHash` only; `mediaHash` is `Image.odid`; `exifHash` needs a new persistence column.

### Classification — Original

**Original = native device output**, byte-identical to what the capturing device wrote. "Device" includes scanners. *(D-03)*

- **Multi-media-in-one-file containers** (iPhone Live Photo HEIC+MOV paired container, Lumia / Sony burst sequences where several Media live in one container file): one physical file = one Original; every Media row inside inherits Original. *(D-04)*
- **Independent physical files from one capture event:**
  - Both native device output → both Original (e.g., separate video + photo from a paired capture, both camera-written).
  - HDR stacked from SDR captures → HDR is Descendent, the SDR captures are Originals.
  - Sensor-native HDR + compatibility SDR → HDR is Original, SDR is Descendent (compatibility / downconversion layer).
  - General rule: **derived / compatibility / synthesized layer = Descendent**, even when the camera wrote both in the same session. *(D-05)*
- **Scans:** each physical scan is its own Original capture event (device = the scanner). Two scans of the same print produce different pixel data (alignment, scanner noise) and are **two separate Originals**, not duplicates and not siblings of one MediaFile. `DateTimeOriginal` may be blank or manual-entry for scans; `DateTimeDigitized` = scan instant. *(D-06)*

**Sealed questions:**
- *"Should there be a 'non-deterministic encoder' classification bin?"* → No. Every distinct file is just a file, classified by the native-vs-derived test.
- *"Should Live Photos force HEIC+MOV as a required pair-unit of classification?"* → No. Container intact = one Original. Sharing path split the pair into two files = each classified on its own merits.
- *"Should the M1 report list the cameras and tools in the user's library as an input to classification logic?"* → No. A device-class inventory is a v2 `DATA-02` open question (captured by STR-05) for the data-state audit; it is not a classification input.

### Classification — Lineage

- **Multiple Leaves per MediaFile are normal and allowed.** Report wording: **Leaf(s)** ideally known (plural). Middle ancestry may remain undecided. `Unknown` is a persistent state, never auto-collapsed into Original/Descendent under pressure. *(D-07, CLS-04)*
- **No DAG, no merge-from-both-branches operation.** Merging two diverged leaves = edit one leaf, producing a new child leaf that carries fields copied from the other branch. Standard strict parent-child. *(D-08)*
- **Legitimate post-capture edits** (DST correction, multi-camera clock sync, GPS-time calibration, intentional metadata touch-up) produce Descendent versions by the strict byte-identity rule. The wrong-time Original is preserved; the user picks whichever leaf to work from. *(D-09)*
- **Future filewatcher (`GOV-01`, deferred):** after the baseline, filesystem-change detection writes a new version automatically; parent = prior version at that location. Still strict parent-child; no DAG. M1 workflow uses manual Set-as-Parent — file-level `FileSummaryDTO` handlers are the known M1-scope UX gap (`SummaryController.java:226-233`).

**Sealed questions:**
- *"Should the M1 report recommend a pre-dedup divergence report to resolve diverged backups?"* → No. Multi-leaf is normal; dedup operates on byte-verified independent-drive instances, not on resolving metadata forks.
- *"Should the schema record what was in each version's sidecar/XMP/EXIF at classification time, to enable later metadata merging?"* → `Image.orig_exif` already stores the raw EXIF blob; that is the record. No additional structural change for this purpose.
- *"Should `isInvalid` or a DAG relationship combine two diverged edits?"* → No. Editing a leaf produces a new child leaf.

### EXIF / timestamp treatment

`DateTimeOriginal` is a **hint for finding** the Original, not ground truth. A rewritten capture-timestamp field is a strong Descendent signal — **byte-identity is the classification test**, not timestamp coherence across fields. *(D-10)*

AUD-02 scope:
- Enumerate which EXIF fields `ExifReadWriteIMR` / `ExifReadWriteET` **write back** — especially capture-timestamp fields (`DateTimeOriginal`, `CreateDate`, `SubSecTimeOriginal`). Any such write is a codebase-caused originality-loss candidate and cross-lists to the AUD-05 classification-time writer-freeze set.
- Split read fields into **trusted** (camera make / model / serial, `ImageNumber`, `GPSDateStamp` when present) and **likely-rewritten** (`DateTimeOriginal`, `ModifyDate`, filesystem `mtime`) for Descendent-detection signal design.

**Sealed questions:**
- *"Should the classifier cross-validate `DateTimeOriginal` against GPS-timestamp / `SubSecTimeOriginal` / MakerNote timestamps to recover the real capture moment?"* → No. Over-engineering for this project; byte-identity is the test.
- *"Should `DateTimeOriginal` + `mtime` + folder-name disagreement flag a file as Unknown?"* → No. Classification is by byte-identity, not by timestamp-field agreement.

### Classification — Invalid / fault finding

`Invalid` is **not** a version-tree dead-end and **not** a taxonomy split. It is a **persisted fault finding** that:
- Saves the cost of re-hashing / re-parsing — >90% of the library is intact; narrow the manual-decision queue by keeping findings on the row.
- Makes faults visible so human attention goes where it belongs.
- **Propagates through lineage** so the user can trace corruption through already-built edit chains and find byte-healthy instances on other drives for rehoming.

**Descendents of Invalid versions are expected and allowed.** The common scenario is discovering the fault *after* edits were made on the corrupted file (bit-rot or a metadata strip that wasn't visually striking). The flag enables rehoming, not tree pruning. *(D-17)*

**Persistence shape** *(D-18)*:
- `MediaFileVersion.invalid` — existing boolean.
- `invalid_reason` — enum: `stripped / damaged / truncated / manual / other`. Detection-source captured, not a separate classification bin. **Missing today** — AUD-03 Missing finding; closure = add column + `schema.sql` migration.
- `invalid_note` — TEXT, optional free-text for specifics (e.g., "MakerNote crash at offset 0x1F2A4", "bit-rot visible on render"). **Missing today** — AUD-03 Missing finding.

**Audit trail** *(D-19)*: `TrackingEntity`'s `upddate` / `updater` on the row is sufficient. No append-only `classification_decision` table. A later correction overwrites the prior finding on the row.

**Baseline inclusion rule** *(D-20)*:
- If a byte-healthy non-Invalid alternative exists anywhere in the MediaFile lineage across any drive, the Invalid version is **excluded** from the baseline.
- If no healthy alternative exists, the Invalid version **is included** in the baseline with its flag intact — principle: **avoid data loss ("no deprecation")**.
- Reclassification Valid → Invalid on a file that was in a prior baseline triggers exclusion-or-rehoming on the next baseline cut. The healthy-alternative search is a baseline precondition (feeds EXEC-05 two-phase independent-drive verification).

**Sealed questions:**
- *"Should `Invalid` be a version-tree dead-end that `setParent` refuses to traverse?"* → No. Descendents of Invalid are expected; they are exactly the lineage the flag helps trace for rehoming.
- *"Should every flip of the invalid flag be persisted in an append-only audit table?"* → No. `TrackingEntity` last-setter + timestamp is sufficient.
- *"Should the three failure modes (stripped / damaged / truncated) be separate classification bins?"* → No. They are detection sources for one flag; the `invalid_reason` enum captures the source.
- *"Should `Invalid` files always be excluded from the baseline?"* → No. Excluded only when a healthy alternative exists; included (flagged) when they are the only surviving copy. Principle: no data loss.
- *"Should the existing `checkIntegrity` be extended to exhaustively split damage types upfront?"* → No. Detection is opportunistic as files pass through the pipeline; the flag preserves the finding. (The MakerNote crash in `TIFFHash.java:224-237` is a separate concern — a code defect that produces false-Invalids on legitimate RAWs, retained as an AUD-08 finding, not a taxonomy question.)

### Baseline durability / provenance storage

DB-only provenance is a **known baseline-durability risk**. If the MySQL DB is lost, the baseline loses not just hash values but also classification state, Invalid flags (and their `invalid_reason` / `invalid_note`), lineage parent links, and `TrackingEntity` audit fields. Everything that makes rehoming possible (D-17..D-20) also depends on DB survival. *(D-24)*

**Closure is out of M1 scope.** In-band `porg:ImageHash` writeback is `EXEC-04`; the whole self-governance family (`GOV-01` folder-watcher, `GOV-02` EXIF-back-into-file, `GOV-03` post-EOI MD5 trailer) is explicitly deferred per PROJECT.md / REQUIREMENTS.md. The M1 gap report **names the risk** and **does not recommend remediation action**.

Code context: `JPGHash.writeImageHash` / `JPGHash.writeXmpIntegrity` / `JPGHash.hasImageHash` exist in `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` but are unreachable from any UI or import path. REPORT.md notes this as a **latent affordance for future `GOV-02`**, not an M1 action item. *(D-25)*

STR-05 open question (to list explicitly in REPORT.md): *does any pre-M1 backup exist that could serve as an independent provenance reference in the event of DB loss during or after baseline?*

**Sealed questions:**
- *"Should M1 wire `writeImageHash` into the baseline phase to write in-band provenance during classification?"* → No. `EXEC-04` / `GOV-02` is explicitly deferred per PROJECT.md; the baseline execution is itself post-M1.
- *"Should the M1 report recommend sidecar manifests for RAW/MP4 provenance?"* → No. `GOV-02` design question, not M1 scope. Report notes it as a future design choice, not a recommendation.
- *"Should baseline trust require file-level provenance proof before a baseline can be considered 'taken'?"* → No for M1. The report notes that post-baseline trust is strengthened by in-band proof; that is a `GOV-*` Strategy item, not a baseline precondition.

---

## Pending Owner Review

Raw researcher hypotheses that have **not been adjudicated** yet. Each will be walked with the owner and either folded into *Current Project Rules* above (possibly with sealed questions) or dropped. Do not treat these as project rules.

### Pitfall 8: In-place rewriting of image files as a provenance strategy

**What goes wrong:**
Writing `porg:ImageHash` / `porg:XmpIntegrity` into a JPEG's XMP APP1 segment (which `JPGHash.writeImageHash` already does) requires rewriting the file. The existing implementation does the right thing structurally — builds a new temp file, verifies `checkIntegrity` on it, then `Files.move` the original to `.bak` and the temp to the original path — but several failure modes need to be called out:
- Power loss / OS crash between the two `Files.move` calls leaves the file in `.bak` state with the new file missing. The filename is now `<original>.bak` — a future scan treats it as a non-image by extension.
- `Files.move` on Windows NTFS→NTFS is atomic only *within* the same volume; cross-drive rewrites (user stores library on an external drive, running the tool from C:) fall back to copy-then-delete, which widens the crash window.
- Even a successful rewrite **invalidates every file-level hash ever recorded for that file**. If the DB has `filehash` = whole-file MD5 before the rewrite, it's wrong after — but `mediaHash` (pixel-only) and `exifHash` are still valid.
- ExifTool, when used to write, preserves most bytes byte-for-byte but does re-layout APP segments and can drop MakerNote maker-pads if the MakerNote parsing fails. Running ExifTool on a file and then hashing it = new whole-file hash.
- For RAW (ARW/NEF/CR2), in-place rewriting is dangerous territory: the MakerNote contains offset pointers to other data that are positional; any write that shifts bytes can invalidate them. The codebase's stance should be: **do not rewrite RAW**. Use sidecars.
- For MP4, rewriting the `moov` atom (common when a tool sets metadata) changes every `stco`/`co64` offset table — again, not a byte-invariant operation.

**Why it happens:**
"Write the provenance back into the file" sounds like a cheap durability improvement; in practice it is a multi-format, failure-mode-rich operation where the tool itself becomes a source of byte divergence. The project wisely defers this for the baseline, but the gap report needs to call out that anything in the *existing* codebase that writes to image files (the `JPGHash.addBackupExif` path, the ExifTool write path in `ExifReadWriteET`) is also on this list.

**How to avoid:**
- Gap report should recommend: before the baseline classification is taken, **no tool in the codebase writes to image files**. Classify first, rewrite (with `writeImageHash`) only after classification is stable and committed.
- Rewrites must use a write-temp-then-rename-with-fsync pattern (`FileChannel.force(true)` before the rename) to close the crash window; atomic rename across drives needs an explicit cross-volume check.
- Every rewrite must update the DB's hashes in the same transaction — never rewrite and then "the hash will be recomputed next scan".
- For RAW and MP4: sidecar only (`.prov.xml` next to the file). The gap report should state this as a rule, not a recommendation.

**Warning signs:**
- Orphan `*.bak` files in the library — sign that a rewrite was interrupted.
- Any `MediaFileInstance` row whose `filehash` doesn't match the current file on disk while a more recent `.bak` sibling exists on the same directory.
- `JPGHash.addBackupExif` has a TODO "use it" (per CONCERNS.md) — wiring this up is a high-risk touch point that the gap report should recommend be deferred past the baseline.

**Phase to address:** Self-governance (explicitly deferred in PROJECT.md) — but the gap report must flag that any *existing* write path in the code is a latent version of this same risk, and the baseline should freeze all writers.

---

### Pitfall 9: Perceptual hashes as lineage evidence

**What goes wrong:**
pHash / dHash / aHash are tempting for "find all versions of this photo" because they survive re-compression and mild cropping. They also:
- **False-positive on burst sequences** — 10 frames shot at 10 fps are near-identical to a perceptual hash at typical Hamming thresholds. A system that uses a single threshold for "same logical image" will merge a burst into one `MediaFile`, silently losing 9 distinct captures.
- **False-positive on similar scenes** — two different sunsets on the same beach; two photos of the same monument from the same spot 10 minutes apart; scans of consecutive pages of an album.
- **False-negative on crops and rotations beyond ~15°** — dHash in particular struggles here.
- **Have no fixed threshold that separates FPs from FNs** for a library with mixed content — the Hamming distance threshold that works for sorted holidays will merge burst frames, the one that handles bursts misses re-crops.

For this project's goal (lineage / originality), pHash is at best a *candidate-proposer* — "these might be related, surface them for human review" — not a classifier. Using it as a classifier is how "trustworthy baseline" becomes "quietly merged two different holidays".

**Why it happens:**
pHash is fast and returns a nice number. "Automate the boring cases" is the natural urge for a 100k-file library; the boring cases include real ambiguities.

**How to avoid:**
- Gap report: the only role for pHash is to feed the comparison/collision UI (`Service/Comparison`, `comparePanel.fxml`) as a candidate source — surfaces pairs/clusters to the human, never marks anything as same / descendent without confirmation.
- Burst detection should be explicit: same camera, same day, `SubSecTimeOriginal` sequential, frame-to-frame Hamming distance consistently small — treat this as a known cluster shape, not as pairwise similarity.
- Use pHash in combination with camera-serial + capture timestamp: "pHash-similar *and* different camera/timestamp" = possibly unrelated, worth surfacing; "pHash-similar *and* same camera *and* timestamp within burst window" = burst, don't merge.

**Warning signs:**
- Comparison UI suggests two files from the same second are "duplicates" — burst-frame false positive.
- Comparison UI suggests two files from different dates / cameras are "duplicates" — scene similarity false positive.
- Any automated dedup logic using pHash alone with a single numeric threshold over the whole library — stop before it runs.

**Phase to address:** Comparison / Lineage — the gap report should pin pHash's role as "candidate proposer" and forbid automated classification from its output alone.

---

### Pitfall 10: Scale failures at 100k files that pass fine on 1k

**What goes wrong:**
The existing codebase has several patterns that work at dev-DB scale (hundreds to low thousands of files) and will fall over at ~100k / few TB:
- **Per-DAO-call transaction commit** (CONCERNS.md § Performance Bottlenecks — `CRUDDAOImpHib` commits/closes the EM on every `getById` unless `batch=true`). A 100k-file scan that does per-file DAO calls = 100k transactions. At ~10 ms each that's 17 minutes of pure transaction overhead; realistic measurements likely worse.
- **`EAGER` fetch on `MediaFileVersion`** (CONCERNS.md) — loading one version triggers queries for parent + mediaFile + media collection; the Version tree walk becomes N+1.
- **`loadDirectoryVersions` is O(n²) over folder pairs** (CONCERNS.md) — pairwise folder compares using `HashSet.retainAll` are fine for 10 folders, quadratic misery at the full library's directory count.
- **In-memory directory scans** — `MediaFileInstanceService.reOrganizeFilesInSubFolders` loads all paths into a `HashSet<Path>`. At a few TB NAS-scale this exhausts heap.
- **`c3p0.unreturnedConnectionTimeout=2`** (seconds — CONCERNS.md) — any operation that holds a connection longer than 2 s drops it. Hashing a 4K RAW file takes longer than 2 s easily; writing EXIF back through ExifTool chunked at 100 files (see `ExifReadWriteET` line 28 "single files have a different output format") takes *way* longer.
- **`ProgressLeakingTask` on a single thread** — the UI has a progress indicator, but `MainController.ReadTask` / `ReorganizatorTask` / `SyncTask` are all single-threaded; a multi-day hash pass has no resume checkpoint and no parallel-drive option.
- **Hash-of-pixel-matrix for RAW** (`TIFFHash.getPointers`) — for a ~30 MB ARW file, the current implementation reads the whole pixel matrix into a `byte[]` of size `pieceByteCounts` when `pieceOffsetsCount == 1` (`TIFFHash.java:90-107`) — a single `byte[] chunk = new byte[bufferSize]` with `bufferSize = Integer.MAX_VALUE`. At any image larger than ~2 GB-of-pixels this OOMs; for ordinary RAW it allocates the whole array just to digest it. The multi-piece branch uses 4 kB chunks correctly.

**Why it happens:**
The dev DB is `devpictureorganizer`, seed size appears to be hundreds of files based on `MediaGeneralDAOImplHib.main` running against it. None of the scale failures show up on that set.

**How to avoid:**
- Gap report must call out each of these as a pre-baseline blocker. At ~100k files, these aren't optimisations — they determine whether the baseline run completes at all.
- Concrete recommendations: move transaction boundary to the service/Task level (already `batch=true` escape hatch exists — default it for import/scan paths); switch `MediaFileVersion` EAGER relations to LAZY + `JOIN FETCH`; add an inverted-index pre-pass to `loadDirectoryVersions`; replace `Files.find(..., Integer.MAX_VALUE, ...)` with streaming `Files.walk` + commit-per-N-files; raise `unreturnedConnectionTimeout` to ≥60 s for long-running tasks; add resumable checkpoint (last scanned file in the DB, scan resumes from there).
- Before Phase 2 (first baseline scan), run a dry-run pass at 1 % sample (1k files) measuring rate — extrapolate honestly.

**Warning signs:**
- `c3p0`-unreturned-connection stack traces in the log (debugUnreturnedConnectionStackTraces is ON per CONCERNS.md) — every occurrence is a dropped connection mid-operation.
- Progress indicator moves smoothly for the first ~1k files then stalls — classic heap pressure / GC thrash as the in-memory set grows.
- The scan "completes" in under an hour on the production library — almost certainly didn't scan everything; check file count vs. filesystem count.

**Phase to address:** Performance / Infrastructure — gap report must list these as must-fix-before-baseline-scan items.

---

### Pitfall 11: "Verified backup on another drive" without actually verifying bytes

**What goes wrong:**
The simplest, most dangerous failure: the user (or the system) concludes "this file is safely backed up on Drive B, we can now dedup on Drive A" because a `MediaFileInstance` row exists on both drives with the same `MediaFileVersion` — but nothing actually re-hashed the bytes on Drive B. If Drive B's copy is corrupted (bit-rot, silent corruption during the original copy, a partial sync that never finished), deduping Drive A's copy is irreversible data loss.

The existing `verify.exe` CLI (`VerifyHash`) does re-hash, but nothing in the Summary-tree → dedup workflow gates on a recent verify result.

**Why it happens:**
Hashes in the DB are assumed to still represent the bytes on disk. On a multi-TB library that moves between drives over years, that assumption is statistically false for ≥1 file.

**How to avoid:**
- Gap report: a `MediaFileInstance` has a `lastVerified` timestamp; a version is eligible for dedup only if **two independent** instances have `lastVerified` within a configurable recency window AND both verified to the same hashes. "Independent" means different physical drives with different filesystem signatures.
- The verify pass must re-compute all three hashes (file, media, exif) and store them separately so a partial rewrite (say, EXIF got rewritten by another tool in the meantime) doesn't trigger a false-alarm integrity failure on the pixels.
- Dedup is a two-phase operation: (1) mark a `MediaFileInstance` as "dedup candidate" and wait; (2) run verification on the kept instance(s); (3) only then delete. Never single-phase.

**Warning signs:**
- `MediaFileInstance` rows whose `credate` is years old and that have never been re-verified — treat as unknown-state until re-hashed.
- Two instances of a version on two drives but both drives were the user's workflow "working" drive at different times — not actually independent copies, both may have been touched by the same bad cable / bad controller / bad RAM event.

**Phase to address:** Dedup / Integrity — gap report must place the verify phase *before* any dedup phase and require recent re-verification, not just "hash match in the DB".

---

### Pitfall 12: "Unknown" as a classification becomes permanent when it should be transient

**What goes wrong:**
The honest classification "I don't have enough evidence" (Unknown) gets stuck as the final state. Either:
- The UI makes it hard to work through the Unknown queue (decision fatigue; 100k files is a lot), so Unknown stays stuck.
- Or the inverse pitfall: the tool treats Unknown as "must classify before baseline", so the user races through them and ends up with low-confidence Originals / Descendents that weren't actually known.

Both are failures of the classification system itself — one refuses to make progress, the other fakes progress.

**Why it happens:**
Human-in-the-loop classification of 100k items is a grind. Any UI that presents them one at a time bogs down; any UI that demands resolution before committing the baseline pushes users to guess.

**How to avoid:**
- The gap report should treat Unknown as a valid, persistent, *partial* classification — a baseline can be taken with some percentage Unknown. The guarantee "no original is ever lost" does not require every file be classified Original; it requires that *no file classified as Descendent-safe-to-dedup* is actually an Original, and no file with Unknown status is ever deleted.
- Cluster aggressively for the Unknown queue: group by EXIF signature (camera+date+dimensions) so a user making one decision applies to N files; surface genuinely ambiguous ones as single items.
- Persist the *reason* a file is Unknown (no EXIF, multiple divergent versions, pHash cluster unreviewed, etc.) so a later re-scan can re-try just the resolvable reasons.

**Warning signs:**
- The Unknown queue shrinks much faster than the human could plausibly review — auto-classifier is over-confident.
- The Unknown queue never shrinks — cluster/group UI isn't helping; decision fatigue wins.

**Phase to address:** Classification / UI — gap report should explicitly budget for "X % Unknown is acceptable at baseline time" and define the guard-rails (never delete, never dedup, always visible).

---

### Pitfall 13: No audit of human decisions

**What goes wrong:**
A user clicks "Set as Original" on a version in the Summary tree. Six months later, running a fresh scan, the DB says version 47382 is the Original but nothing records *why* — was there a visual comparison? A hash match? A hunch? When the system later surfaces a new candidate that *also* looks original, the user has no context for the old decision.

Currently: `TrackingEntity` stamps `upddate`/`updater` on the row but doesn't preserve the prior value or capture why the change was made.

**Why it happens:**
Audit trails are boring plumbing. UI focus is always on *making* the decision, rarely on *defending* it later.

**How to avoid:**
- Gap report: add an append-only `classification_decision` table keyed by `MediaFileVersion.id` with `(decision, reason_code, free_text, actor, timestamp, evidence_snapshot)`. Evidence snapshot = compact JSON of the relevant hashes/EXIF at time of decision.
- Pre-fill `reason_code` from UI context (e.g. "original: byte-identical to reference", "invalid: checkIntegrity failed", "parent: pHash-match + same-camera-serial") so the default case requires no typing.
- Display the audit trail in the Version tree tooltip so a user revisiting a decision sees its basis.

**Warning signs:**
- A user asking "why did I mark this Original?" — the system should answer, not shrug.
- Two users (or the same user at different times) flipping a classification back and forth — each flip is a new row, the row history is the argument.

**Phase to address:** Classification / UI — gap report should include this as part of the classification-schema recommendation.

---

### Pitfall 14: Treating existing partial backups as authoritative

**What goes wrong:**
The library has accumulated across "many years across multiple partial, divergent backups" (PROJECT.md). The natural reflex: scan them all, build the version tree, assume what's there is what was originally captured. But any/all of those backups may themselves have been:
- Written to a drive with silent bit-rot (ZFS scrub sees it; NTFS doesn't).
- Copied through a utility that normalized timestamps / stripped ADS / changed mtime.
- Interrupted partway and completed "look-fine" without an integrity check.
- Pruned by a previous dedup attempt that used one-of the naive heuristics above.

The gap report must assume "nothing on the existing drives is trustworthy until re-verified from independent evidence", not "the library as it stands is the ground truth".

**Why it happens:**
Starting from "what exists on disk" feels like neutral empiricism. It's actually starting from a possibly-already-corrupted substrate.

**How to avoid:**
- Gap report should name explicitly: the baseline-backup *target state* is not "save what's here" — it is "identify what deserves to be saved". The verify-before-trust rule applies to the data, not just to future backups.
- Where a file has only one instance, its integrity can only be bounded by "does it parse, does it have non-defaulted EXIF, does its `mediaHash` look like a capture-time hash" — there's no cross-check. Flag as "single-instance, unverifiable" and classify Unknown.
- Where a file has multiple instances across drives, the *agreement* is the evidence: if three drives hold byte-identical copies, that's strong. If only two, weaker. If only one, weakest.
- Prefer evidence *older* than this tool: older backups that have been sitting cold (offline external drive, un-synced cloud) are less likely to have been touched by recent edits — they're epistemically more valuable than the current working copy.

**Warning signs:**
- Any classification logic that reads "the file is on disk, therefore it exists as the user intended" — no, it's on disk as whoever/whatever last wrote to it intended.
- Single-instance-only classifications being made Original with high confidence — the confidence is unearned.

**Phase to address:** Baseline / Classification — gap report must explicitly problematise the starting substrate.

---

*Previous cross-cutting sections (Technical Debt Patterns, Integration Gotchas, Performance Traps, Security Mistakes, UX Pitfalls, "Looks Done But Isn't" Checklist, Recovery Strategies, Pitfall-to-Phase Mapping, Pointers from CONCERNS.md) were built by cross-referencing the whole pitfall list and carried framings from pitfalls since rejected or reframed. They were removed on 2026-04-24 to avoid preserving dead leads. They will be rebuilt from adjudicated rules once the pitfall walkthrough is complete — or, where the underlying concern survives in CONCERNS.md already, they can be inlined into the report's audit sections directly without an intermediate pitfall file.*

---

## Sources

Only sources cited by content still present in this file are retained.

- `.planning/codebase/CONCERNS.md` — primary source for Pitfalls 6, 7, 8, 10, 11, 12, 13 and for codebase-specific anchors in the *Current Project Rules* section
- `.planning/codebase/ARCHITECTURE.md` — version-tree layering, singleton pattern, background-task plumbing
- `.planning/PROJECT.md` — classification scheme, Original definition, deferred self-governance
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — direct reading, for `readDigest` / `checkIntegrity` / `writeImageHash` / `addBackupExif` / `writeXmpIntegrity` behaviors
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java` — direct reading, for `//TODO kills it` MakerNote and single-piece-branch allocation pattern
- [Perceptual hashing — no fixed threshold, pHash vs dHash limits](https://rentafounder.com/the-problem-with-perceptual-hashes/) (Pitfall 9)
- [Perceptual hash comparison: pHash vs Blockhash false positives](http://littlesvr.ca/grumble/2015/04/27/perceptual-hash-comparison-phash-vs-blockhash-false-positives/) (Pitfall 9)
- [Perceptual hashing overview — Ofcom technical report (2022)](https://www.ofcom.org.uk/siteassets/resources/documents/research-and-data/online-research/other/perceptual-hashing-technology.pdf) (Pitfall 9)
- [ExifTool FAQ — how writes affect JPEG APP segments](https://exiftool.org/faq.html) (Pitfall 8)
- [ExifTool writing — APP segment handling](https://exiftool.org/writing.html) (Pitfall 8)
- [JPEG bit-rot / silent corruption overview](https://medium.com/vantage/how-to-protect-your-photos-from-bit-rot-9d0c6998121f) (Pitfall 6)
- [DiskTuna — types of JPEG corruption (header vs data vs truncation)](https://www.disktuna.com/jpeg-repair-manual-types-of-jpeg-corruption/) (Pitfall 6)
- [ExifTool forum — detecting corrupt images](https://exiftool.org/forum/index.php?topic=11449.0) (Pitfall 6)
- [silent_corruption_detector (GitHub)](https://github.com/jmstacey/silent_corruption_detector) (Pitfall 6)
- [MP4 moov atom positioning + `faststart` rewriting of chunk offsets](https://community.adobe.com/questions-506/mp4-faststart-moov-atom-placement-997998) (Pitfall 8)
- [MP4 file structure — progressive playback (Fabien Sanglard)](https://fabiensanglard.net/mobile_progressive_playback/index.php) (Pitfall 8)
- [ExifTool MakerNote bug fixes history](https://exiftool.org/ancient_history.html) (Pitfall 6)

---
*Pitfalls research: originally written 2026-04-22 as candidate hypotheses. Owner review: started 2026-04-23. Last edit: 2026-04-24.*
