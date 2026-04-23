# Pitfalls Research

**Domain:** Provenance / lineage / bit-rot-detection / baseline-backup for a multi-TB, ~100k-file personal photo+video archive
**Milestone:** M1 — Baseline-backup gap report (code + strategy only, no data scan)
**Researched:** 2026-04-22
**Confidence:** HIGH on well-documented failure modes (EXIF mutability, cloud-sync mtime rewrites, pHash limits, FS-level metadata loss); MEDIUM on specific camera-model byte-determinism claims (noted inline).

This file feeds the gap report's "what to guard against" column. Every entry is specific to this brownfield project — the existing codebase already has JPG/TIFF/MP4 hashing, EXIF read/write, a `MediaFile/MediaFileVersion/MediaFileInstance` tree, and compare/dedup views; many pitfalls below map to places in that code that either already address the pitfall (imperfectly) or will have to when downstream phases land. Cross-references to `.planning/codebase/CONCERNS.md` are called out where the existing concern is load-bearing for this goal.

---

## Critical Pitfalls

### Pitfall 1: `MessageDigest.getInstance("MD5")` over the whole file as "the" original identity

**What goes wrong:**
Treating `MD5(bytes-of-file)` as the canonical identity of an "Original" breaks the moment anything touches the file. Two byte-identical camera outputs produce the same whole-file MD5 only until the first of these happens:
- Any EXIF writer (Lightroom "Save Metadata to File", ExifTool, Apple Photos edit-in-place, `ExifReadWriteET` / `ExifReadWriteIMR` in this very codebase) rewrites an APP1 segment and the file hash changes even though the pixel payload is byte-identical.
- An XMP sidecar writer that instead writes into an inline XMP APP1 segment (Adobe tooling does both, depending on setting) — same effect.
- A "metadata strip" operation (common on social-media uploads, some phone backup tools) removes EXIF entirely; pixels are untouched; file hash is now different and `size` is smaller.
- A re-encoder that preserves visual quality (WhatsApp, Messenger, Telegram, iMessage fallback when HEIC → JPEG, Facebook) — this time even `mediaHash` (JPEG scan-only MD5) changes.

The existing code already knows this — `JPGHash.readDigest` splits into `mediaHash` (MD5 over the SOS..EOI scan segments only, skipping APP segments) and `exifHash` (MD5 over the EXIF APP1 bytes), and `TIFFHash.readDigest` hashes only the pixel matrix reached through the IFD pointers. The pitfall is **losing this discipline at the DB/report layer** — e.g. reporting "file byte-equal across drives" when what was actually compared was only `mediaHash`, or the other way around.

**Why it happens:**
"Hash" is a one-word concept in most people's heads; the codebase correctly splits it into three (file, media, exif) but the version-tree model (`MediaFileVersion.filehash` column) uses a single string, and `MediaFileVersion.equals` compares `filehash + size` — which is whichever hash the creation path filled in. A sloppy import or a mixed-source dataset produces versions that look comparable but aren't.

**How to avoid:**
- Gap report must call out explicitly: "Original = byte-identical" is a whole-file MD5 claim; `mediaHash` (pixel-only) is the weaker but more durable identity; `exifHash` is the separable provenance identity. A file is Original only when all three match a known-pristine reference, OR the file carries verifiable in-band proof (the `porg:ImageHash` XMP field that `JPGHash.writeImageHash` already implements).
- In DB terms: the report should flag that `MediaFileVersion.filehash` is ambiguous today and downstream phases need at minimum (`mediaHash`, `exifHash`, `fileSize`, optional `fileHash`) as the version identity — not a single string.
- Never use file-level MD5 alone to claim "byte-identical to camera" — there are real, benign reasons two camera-identical files differ at file level (see Pitfall 2).

**Warning signs:**
- Two `MediaFileInstance`s of the same `MediaFileVersion` report different file sizes — the filehash is lying about *what* it hashed.
- Any code path that reads `mediaHash` and writes it into a column named `filehash` (or vice versa) — search for `filehash`/`mediaHash`/`exifHash` cross-assignments.
- `MediaFileVersion.equals` collisions for `id == -1` (already flagged in CONCERNS.md — broken files with same length short-circuit to equal).

**Phase to address:** Hashing / Lineage / Classification — the gap report should recommend Phase 2 formalise the three-hash identity and backfill.

---

### Pitfall 2: Treating benign camera-side non-determinism as corruption

**What goes wrong:**
A small but real class of files are not byte-deterministic *out of the camera*. Two untouched copies of "the same shot" can differ at file level, even at `mediaHash` level, for reasons that have nothing to do with bit-rot or editing. Concrete cases:
- **In-camera HDR / multi-shot blending** (Sony α with DRO/HDR bracketing, Nikon Active D-Lighting HDR mode, Pixel Night Sight, iPhone Smart HDR). The JPEG that lands on the card is the result of an algorithmic merge of multiple exposures; the encode includes metadata about timestamps/milliseconds of each component shot that the camera firmware writes to APP segments. MEDIUM confidence that the JPEG entropy stream itself is non-deterministic across identical scenes on some firmwares — HIGH confidence that the APP1/APP11 metadata is.
- **JPEG entropy coding is not mandated to be bit-deterministic** — the JPEG spec allows freedom in entropy-coded segment arrangement, so two "re-saves at quality 100" can differ. This is why saving an image twice through ImageMagick with identical settings can produce different bytes.
- **iPhone Live Photos** are a *pair* of files (HEIC + MOV) sharing an asset identifier. Exporting from iCloud Photos / the Photos app can re-encode depending on the sharing path: AirDrop between Apple devices preserves HEIC+MOV; AirDrop to non-Apple, email, or "Most Compatible" setting re-encodes to JPEG+H.264 with different bytes; iCloud "Optimize iPhone Storage" downloads a *fresh encode* of a lower-res JPEG that is **not** the original bytes and **not** tagged as a derivative in any EXIF field.
- **Android camera apps** that support "save original + processed" write both — the processed has identical `DateTimeOriginal` but different pixels.
- **Garmin/GoPro FIT-tagged videos** (Garmin FIT SDK is bundled as `fit.jar` in this project) carry telemetry atoms whose byte layout depends on which firmware wrote them; two cards of the same trip can produce different MP4 bytes for the same camera.

**Why it happens:**
"Camera writes file; file is deterministic" is a reasonable prior that happens to be wrong for ~5-15 % of a modern personal library (rough estimate — varies wildly with phone/camera mix). A system that treats non-identical bytes as "corrupted / needs classification" will false-positive heavily on anything iPhone-sourced or HDR-sourced.

**How to avoid:**
- The gap report must list the cameras and tools that produce the user's library and explicitly say which ones can be expected to produce byte-deterministic output (dedicated Sony/Nikon/Canon non-HDR modes, RAW files always deterministic at payload level) vs. which cannot (iPhone Live Photos, in-camera HDR JPEGs, re-exports from iCloud, WhatsApp/Messenger uploads). This list becomes an input to the classification logic.
- For non-deterministic-source files, "Original" is reachable only through the *pixel* hash (`mediaHash`) plus EXIF evidence (camera make/model, serial, `DateTimeOriginal`, `SubSecTimeOriginal`) — not through file-level MD5.
- Reserve "Original" classification for files whose byte-identity OR pixel-identity is reproducibly stable across independent copies of the same capture event; for iPhone Live Photos in particular, the HEIC+MOV *pair* is the unit — classifying one without the other is a partial answer.

**Warning signs:**
- A single logical shot produces more than one `MediaFileVersion` row from the import scan, all with the same `DateTimeOriginal` down to the second, same camera model, same `ImageWidth`×`ImageHeight` — likely same capture, non-deterministic encoder. False-positive risk if auto-classified as "Descendent".
- `mediaHash` matches across versions but `filehash` differs — this is the normal case for "metadata rewritten, pixels intact", **not** for non-deterministic camera output. The distinction matters for the gap-report recommendation.

**Phase to address:** Classification / Lineage — the report should recommend `mediaHash`-first identity for the deterministic-pixels case, and a side-channel "capture signature" (camera + serial + full timestamp + dimensions) for the non-deterministic-encode case.

---

### Pitfall 3: "Merge from two forks of the same original" after years of divergent backups

**What goes wrong:**
The target library has multiple partial backups that diverged years ago. Drive A has `IMG_1234.JPG` with EXIF title "Barcelona 2015"; Drive B has `IMG_1234.JPG` with XMP rating 4 stars and a crop; Drive C has the same file untouched. The naive version tree treats these as three versions of one `MediaFile` and a human picks one — but the **information** is split: picking any single version loses what's unique to the others.

Existing code path: `SummaryController` "Collision tree" highlights exactly this (two+ non-merged versions in the same `MediaDirectory`), and `FolderSummaryDTO.compareWith` surfaces MATCH/DISTINCT/MIX. But there is no "merge metadata from both branches" operation — only "pick one as Original / Parent / Invalid".

**Why it happens:**
Version trees are naturally tree-shaped; merges are DAGs. Once a library has been forked by a backup and both forks received independent edits, a pure parent/child linkage can't represent "both metadata sets are canonical, please combine". The `isInvalid` flag is a too-blunt tool here — marking the 4-star version invalid loses the star.

**How to avoid:**
- Gap report should name this failure mode explicitly and recommend: before any dedup/delete phase, run a **pre-dedup divergence report** that lists every `MediaFile` whose versions have non-overlapping EXIF/XMP fields (as opposed to just divergent pixel content). These need human merge, not auto-resolution.
- The "Leaf" classification target is misleading for divergent forks — there isn't one leaf, there are two, and the user must either accept losing one fork's edits or produce a new combined version.
- DB-schema recommendation: record *what was in each version's sidecar/XMP/EXIF* at classification time, not just the hash — so that a later merge can pull the fields back.

**Warning signs:**
- `FolderSummaryDTO.compareWith` returns `MIX` (some versions match, some don't) across two+ folders repeatedly for the same date range.
- The Collision tree has many entries where "Set as original" would be equally defensible for either candidate — that's the sign of a diverged merge, not an unambiguous lineage.

**Phase to address:** Lineage / Classification — gap report must flag this *before* any dedup phase; dedup with unresolved forks is irreversible data loss.

---

### Pitfall 4: Trusting `DateTimeOriginal` as ground truth

**What goes wrong:**
`DateTimeOriginal`, `DateTimeDigitized`, `CreateDate`, and filesystem `mtime`/`ctime` are all writable by everything downstream of the camera, and they routinely disagree:
- Lightroom's "Edit Capture Time" writes `DateTimeOriginal` back (when "Save Metadata to File" is enabled); the EXIF is no longer what the camera wrote.
- Photoshop "Save As" updates `ModifyDate` but may leave `DateTimeOriginal` intact — *or* may clear it depending on the "Preserve Metadata" setting chosen on export.
- Apple Photos on macOS can rewrite `DateTimeOriginal` when the user uses "Adjust Date and Time" — the original is gone unless the user kept an unmodified duplicate.
- Picasa historically wrote its own timestamp fields without clearing EXIF ones — the file carries two inconsistent dates.
- Scans (flatbed, phone camera of a print) often have `DateTimeOriginal = scan date` and `DateTimeDigitized = scan date` — both lie about the real capture.
- Filesystem `mtime` is rewritten by any copy operation on FAT32/exFAT (seconds precision), by most cloud-sync tools (OneDrive, Google Drive, Dropbox have all been documented changing mtime on upload), and by Windows `robocopy /MIR` under some flag combinations.
- Time-zone is not stored alongside `DateTimeOriginal` unless `OffsetTimeOriginal` is present — that tag arrived in EXIF 2.31 (2016), so anything from older cameras has bare-local-time strings with unknown offset.

**Why it happens:**
EXIF timestamps look authoritative (they're tagged "Original") but the spec only says what they *should* contain; it doesn't make them immutable. Most personal libraries have been through at least one tool that rewrote timestamps benevolently.

**How to avoid:**
- Treat `DateTimeOriginal` as a strong hint, not ground truth. Cross-validate against: GPS-timestamp (`GPSDateStamp`/`GPSTimeStamp` in UTC — harder to accidentally overwrite), `SubSecTimeOriginal`, camera-serial + sequence number (`ImageNumber` on some bodies) for ordering within a session, MakerNote-embedded timestamps.
- The gap report should enumerate *which* fields the existing code reads and writes and classify each as "trusted" vs "likely-rewritten". Specifically: does `ExifReadWriteIMR`/`ExifReadWriteET` write `DateTimeOriginal` back? If yes, the codebase itself is a candidate cause of rewrites.
- For the "Unknown" classification: if `DateTimeOriginal` and `mtime` and the `YYYY-MM-DD` folder name disagree by more than a day, flag as Unknown, not auto-classify.

**Warning signs:**
- `DateTimeOriginal == DateTimeDigitized == ModifyDate` exactly — this is either an untouched original (good) or a file that was re-saved and all three were rewritten together (bad). Indistinguishable without another signal.
- `DateTimeOriginal` in the year 1970/2000/2036 — classic defaults after battery drain or firmware reset.
- Bulk of files show `mtime` within a single minute of each other but `DateTimeOriginal` spanning years — this is a copy operation, not a capture event. `mtime` is worthless here.

**Phase to address:** Classification / Data-scanning — affects every rule that uses dates to group or de-collide files.

---

### Pitfall 5: DB-only hash storage is a single point of failure

**What goes wrong:**
If the canonical provenance evidence lives only in the MySQL DB (`MediaFileVersion.filehash`, etc.) and the DB is lost, corrupted, or gets out of sync with the filesystem, the baseline backup becomes *untrustable* — every file is now "Unknown" because the evidence that it was once classified is gone. The inverse — storing *only* in the file with no central index — means no cross-drive queries, no collision detection, and every scan re-derives everything.

This is a named future-vision concern in PROJECT.md ("file-level self-governance — writing EXIF back into the JPG, appending full MD5 after the JPEG EOI marker — future milestone"). The pitfall is **shipping the baseline while this future work is still future** — the resulting baseline depends on DB durability for its trustworthiness.

**Why it happens:**
The DB is easier to query; writing back to files is slow, risky (see Pitfall 8), and requires format-specific plumbing. The codebase already has partial infrastructure — `JPGHash.writeImageHash` writes `porg:ImageHash` into an XMP APP1 segment, `JPGHash.writeXmpIntegrity` adds a tamper-detection hash over the `porg:` subtree — but no workflow calls them on import.

**How to avoid:**
- Gap report must explicitly rate the baseline's durability: DB-only = single point of failure; DB + file-level = two-layer provenance. Recommend that the baseline phase includes writing `porg:ImageHash` (already implemented!) into every Original-classified file, so the classification survives DB loss.
- For formats where in-band writing is lossy or risky (RAW, MP4), fall back to a *sidecar* manifest (one `<filename>.prov.xml` or a per-directory `.provenance.json`) that carries the same info. Losing the DB + losing sidecars is the failure mode, which is much less likely than losing just the DB.
- For MP4, Garmin FIT, and other containers where rewriting headers changes bytes (and therefore invalidates any file-level hash), the sidecar approach is the only safe option.

**Warning signs:**
- The gap report lists a baseline-ready state and the only system that can reconstruct the classification is `mysqldump`.
- `JPGHash.writeImageHash` / `writeXmpIntegrity` / `hasImageHash` exist in code but are unreachable from any UI action.

**Phase to address:** Baseline / Self-governance — gap report should explicitly recommend calling `writeImageHash` on every file classified as Original as a deliverable of the baseline phase, not a future milestone. The code is already there; it's a wiring job.

---

### Pitfall 6: "Broken" conflates three very different things

**What goes wrong:**
A file can be "broken" in at least three distinct ways that this system must distinguish:
1. **Stripped metadata** (EXIF removed by a social-media export, WhatsApp, "Save for Web"): pixels intact, EXIF gone. Not corruption — an intentional transform. Descendent-legal.
2. **Damaged metadata** (byte flip inside the APP1 segment, truncated XMP packet, mis-terminated IFD chain): parsers will throw, but the JPEG scan segments may still decode. Corruption — should be Invalid.
3. **Truncated file** (interrupted copy, missing EOI marker, partial download): decoders may or may not render, hash is different from any reference, size is wrong. Corruption — should be Invalid.

A single "isValid" flag can't represent these. The existing `checkIntegrity` in `JPGHash` (`src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java:88-105`) checks only that segment addresses and lengths add up to file length — it will return `true` for case (1), `false` for case (3), and *either* for case (2) depending on which segment was hit.

**Why it happens:**
"Broken" is a one-bit signal; the taxonomy needs more bits. The PROJECT.md classification (Original / Descendent / Invalid-or-ignore / Unknown) implicitly groups (2) and (3) under Invalid, but needs to route (1) to Descendent-or-Unknown, not Invalid.

**How to avoid:**
- Gap report should define the three sub-cases above as separate detection rules and point out that the existing `checkIntegrity` is insufficient — it needs to be supplemented by: (a) an EXIF-parseability check (separate from integrity), (b) a scan-decode check (actually render the JPEG — catches corrupted DCT data that doesn't break the APP structure), (c) a "has EXIF at all" check (the Descendent marker for stripped-metadata files).
- For TIFF/RAW: the existing `TIFFHash.readIFDirectory` returns `false` on broken sub-IFDs but adds a warning message — this warning needs to become a first-class signal on the `MediaFileVersion`, not a log line.
- The MakerNote TODO in `TIFFHash.java:224-225` ("kills it") is a direct instance of this pitfall: certain MakerNote tag IDs crash the parser, which by the current code path would make a perfectly valid Sony/Nikon file look "broken".

**Warning signs:**
- A file marked Invalid that nevertheless opens, renders, and looks correct in a viewer — that's case (1) misclassified as (2) or (3).
- A file marked valid that produces different `mediaHash` on every run — partial read / truncated file that the hasher tolerates silently.
- CONCERNS.md Known Bugs: `MediaFileVersion.equals` may collide for broken files when both ids are `-1` and hash+size match — the "broken" category leaking into equality is the same conflation.

**Phase to address:** Integrity-detection — the gap report must distinguish these three causes as separate detection rules and call out the MakerNote crash as a blocker to accurate classification.

---

### Pitfall 7: The `Invalid-or-ignore` role as a silent leak

**What goes wrong:**
PROJECT.md defines Invalid as a version-tree *dead-end* — a file that must not carry descendents. The failure mode is subtle: mark a file Invalid, then later a user (or automated process) creates a new version that turns out to have been built from it — the chain now implicitly depends on an Invalid ancestor that nothing flags as problematic. Or the user reclassifies Invalid → Original three months later and the Set-as-Parent operations that happened in between assumed it was Invalid.

`MediaFileVersionService.setAsInvalid` exists today. `setParent` uses `isAncestor` as a cycle guard (fixed in commit `5c29453`, per CONCERNS.md) but does **not** refuse to parent through an Invalid node. And "I changed my mind, it wasn't invalid" has no audit trail.

**Why it happens:**
Classifications are treated as truth-in-the-DB, not as a decision made at a point in time. The system versions the files but not the classifications *of* the files.

**How to avoid:**
- Gap report should recommend: classifications are first-class audited decisions, not mutable booleans. Every `setAsOriginal` / `setAsInvalid` / `setParent` should persist (`who, when, why, what-was-before, what-is-now`) to an append-only `classification_decision` table. `TrackingEntity` already has `credate`/`creator`/`upddate`/`updater` via `@PrePersist`/`@PreUpdate` — that covers who & when on the row itself but does not preserve history after an overwrite.
- `setParent` must refuse to parent a version onto an `isInvalid()` node, or warn explicitly. Cycle detection was fixed; dead-end-through-invalid was not.
- When a version flips from Invalid back to non-Invalid, its existing descendents (if any) must be re-evaluated — this is a fixup pass, not a silent flag flip.

**Warning signs:**
- Any `MediaFileVersion` whose `isInvalid()` is true and whose id appears in another row's `parent_id` — this is the leak.
- The Summary tree shows a "Collision" that resolved months ago but one of the versions has since been flipped Invalid — the collision is still real, but the current UI may hide it.

**Phase to address:** Classification / DB-schema — gap report should call for classification history (audit trail) as a dependency of trusting the baseline.

---

### Pitfall 8: In-place rewriting of image files as a provenance strategy

**What goes wrong:**
Writing `porg:ImageHash` / `porg:XmpIntegrity` into a JPEG's XMP APP1 segment (which `JPGHash.writeImageHash` already does) requires rewriting the file. The existing implementation does the right thing structurally — builds a new temp file, verifies `checkIntegrity` on it, then `Files.move` the original to `.bak` and the temp to the original path — but several failure modes need to be called out:
- Power loss / OS crash between the two `Files.move` calls leaves the file in `.bak` state with the new file missing. The filename is now `<original>.bak` — a future scan treats it as a non-image by extension.
- `Files.move` on Windows NTFS→NTFS is atomic only *within* the same volume; cross-drive rewrites (user stores library on an external drive, running the tool from C:) fall back to copy-then-delete, which widens the crash window.
- Even a successful rewrite **invalidates every file-level hash ever recorded for that file**. If the DB has `filehash` = whole-file MD5 before the rewrite, it's wrong after — but `mediaHash` (pixel-only) and `exifHash` are still valid. This is exactly why the three-hash model matters.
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
- `JPGHash.addBackupExif` has a TODO "use it" (per CONCERNS.md — "JPG backup-exif 'use it' path") — wiring this up is a high-risk touch point that the gap report should recommend be deferred past the baseline.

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
- Copied through a utility that normalized timestamps / stripped ADS / changed mtime (see Pitfall 4).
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

## Technical Debt Patterns

Patterns already in the codebase (per CONCERNS.md or observable in the hash sources) that are acceptable short-term shortcuts but load-bearing long-term risks for this project.

| Shortcut | Immediate Benefit | Long-term Cost | When Acceptable |
|----------|-------------------|----------------|-----------------|
| Single `filehash` string on `MediaFileVersion` | DB schema is simple, existing comparisons work | Cannot distinguish file-level vs pixel-level vs EXIF-level identity; the classifier can't actually prove "byte-identical to camera" | Never for this project's end goal; acceptable only as transitional state during migration to the three-hash schema |
| `MediaFileVersion.equals` treats `id == -1 && filehash+size match` as equal (CONCERNS.md) | Lets in-memory sets work during import | Broken files (empty hash) collide with each other; the "Invalid" class pollutes equality | Never for broken files — the TODO comment is literally the bug |
| `@FetchType.EAGER` on `MediaFileVersion` (CONCERNS.md) | Simpler code, lazy-loading bugs don't exist | N+1 queries on every tree walk; catastrophic at 100k | Only until Phase 2's performance pass; must be LAZY before first full-library scan |
| Per-call transaction commit in `CRUDDAOImpHib` (CONCERNS.md) | Simple mental model, no dangling transactions | 100k * per-call commit overhead; bulk operations are thousands of times slower than they should be | During dev against 1k-file DB; never at library scale |
| `JPGHash.writeImageHash` exists but nothing calls it | Zero risk of rewriting files during current work | Baseline provenance depends solely on the DB | Acceptable *during* the baseline classification; unacceptable *after* — classified Originals should carry in-band proof |
| `TIFFHash.readIFDirectory` returns false on "broken" sub-IFD including MakerNote (line 224 "kills it") | Parser doesn't crash on weird RAWs | A valid Sony/Nikon/Canon RAW may be mis-classified as Invalid; the user's actual library is exactly the case this hits | Never — this directly produces false-Invalid classifications on the real target data |
| Time-zone unaware `DateTimeOriginal` trust | "Year-month-day" folder naming works for the bulk of files | Rare but real edge cases around DST / travel produce off-by-one-day groupings | For folder-name fuzzy matching only, never for lineage comparison |
| DB-only provenance (CONCERNS.md deferral of "self-governance") | Keeps Milestone 1 scope tight | The baseline is only as durable as one MySQL DB | Acceptable through Milestone 1 (report-only); unacceptable past baseline execution — see Pitfall 5 |
| Single-threaded `ProgressLeakingTask` for scan | Simple, no concurrency bugs | Multi-day scan, no parallelism, no checkpoint/resume | Never for a 100k-file scan; acceptable in dev |

---

## Integration Gotchas

External tools / libraries the system touches that have format-specific failure modes.

| Integration | Common Mistake | Correct Approach |
|-------------|----------------|------------------|
| **ExifTool (ExifReadWriteET)** | Running per-file (slow, "single files have a different output format" per line 28). Running in write mode without `-overwrite_original_in_place` and assuming the original bytes are preserved | Always run batched (≥100 files per ExifTool invocation); for writes, use `-overwrite_original_in_place` *and* re-hash after; never use the output-format-different single-file path in automation |
| **metadata-extractor (ExifReadWriteIMR)** | Trusting that "EXIF parsed OK" = "file metadata is well-formed". metadata-extractor is tolerant — it extracts what it can and silently skips broken sub-directories | Cross-check: parse with both metadata-extractor *and* ExifTool; disagreement = the file is the interesting case, not either tool's output |
| **Apple Photos / iCloud export** | Assuming "Export Unmodified Original" returns the bytes Apple imported. It returns the bytes Apple *stored*, which may be the re-encode from "Optimize Storage" that is not the camera original | Disable "Optimize iPhone Storage" on the source device before export; for files with any chance of having gone through iCloud, never trust file-level MD5 for originality |
| **WhatsApp / Messenger / iMessage (as a source)** | Treating received images as candidates for "Original" | Never Original — always Descendent (stripped metadata, re-encoded, sometimes downscaled). A one-line detector: no EXIF + dimension divides to a multiple of 800/1080 + `Software` tag mentions "WhatsApp" / "Messenger" → safe auto-classify as Descendent-from-messenger |
| **Adobe Lightroom (as a writer)** | Assuming "Save Metadata to File" preserves everything except the tags being written | It also rewrites `DateTimeOriginal` if "Edit Capture Time" was ever used on the photo; it updates the IPTCDigest; it may normalize XMP packet whitespace. Every Save Metadata is a file rewrite — treat post-Lightroom files as Descendents unless pixel-hash matches a reference |
| **MySQL + Hibernate (this codebase)** | Assuming schema migrations happen automatically — `hbm2ddl.auto=validate` means startup *refuses* to boot on schema mismatch (a safety feature, not a migration) | Any schema change from this project (three-hash, classification-decision audit table, `lastVerified` timestamp) must ship as a hand-written SQL migration under `src/main/resources/SQL/` with matching entity annotations |
| **MP4 / QuickTime toolchain (FFmpeg, any editor)** | Assuming `-c:v copy -c:a copy` is a byte-preserving copy | It isn't — `-movflags +faststart` moves the `moov` atom and rewrites every chunk offset. Even without `faststart`, atom order can change. For MP4 provenance, hash the video track bytes and the audio track bytes separately via `ffprobe`-identified offsets; or rely on the side-channel identity (camera + timestamp + duration) |
| **Garmin FIT SDK (bundled `fit.jar`)** | Currently unused per CONCERNS.md, but if wired up: treating FIT-enriched MP4 as a different file-type from plain MP4 | The FIT overlay is an atom in the MP4; it's still an MP4 for hashing. The *telemetry* is not part of visual identity — skip it when defining video-`mediaHash` |
| **Picasa (legacy source)** | Trusting the `picasa.ini` files as sidecar metadata — they're authoritative for the user's curation but use a timestamp format different from EXIF | Ingest `picasa.ini` as supplementary evidence (keywords, star ratings) not as primary timestamps. Many fields have no EXIF equivalent |

---

## Performance Traps

Scale thresholds specific to this project's target (~100k files, few TB, local library).

| Trap | Symptoms | Prevention | When It Breaks |
|------|----------|------------|----------------|
| `CRUDDAOImpHib` per-call commit (default `batch=false`) | Import rate plateaus at ~100 files/sec regardless of hardware | Default the import/scan paths to `batch=true`; commit per 500-file chunk | ~10k files in, task duration estimate becomes clearly "overnight, not minutes" |
| `MediaFileVersion` EAGER fetches | `SELECT ... FROM media_file_version` followed by dozens of per-row sub-queries for `parent`, `mediaFile`, `media` | Switch to LAZY + explicit `JOIN FETCH` in `loadDirectoryVersions` | First full-library Summary tree load — the devDB's few hundred versions hide this |
| `loadDirectoryVersions` O(n²) pairwise folder compare | Tree expansion takes seconds → minutes for heavily-collided directories | Invert the index: map `Folder` → set of `MediaFileVersionId`; collision detection becomes set-intersection keyed by the inverted index | When any directory has ≥50 collided versions; at real library size this is many directories |
| `TIFFHash` single-piece branch allocates `byte[pieceByteCounts]` | OOM when RAW files ≥1 GB pixel matrix (rare but real for high-res stitched RAW) | Use the same 4 kB chunk loop the multi-piece branch uses; single-piece is the simpler case of the same pattern | At any ARW/NEF/CR2 over ~200 MB, heap pressure starts mattering |
| In-memory path set from `Files.find(..., Integer.MAX_VALUE, ...)` | Heap usage grows linearly with file count; at ~1M paths on a NAS the JVM OOMs before the scan starts | Switch to streaming `Files.walk` with per-file processing; never materialise the full path set | NAS mount pointing at the full library |
| `c3p0.unreturnedConnectionTimeout=2 s` + long-running hash | Dropped connection mid-scan, `unreturnedConnection` stack trace in log, transaction rolled back, scan restarts from where it thought it was | Raise to ≥60 s for background-task connections; split long-running tasks into short DAO units | First ARW file in the scan — single-file hash can easily exceed 2 s |
| Hibernate SQL logging at DEBUG/TRACE (CONCERNS.md) | Log file grows at MB/sec during import; disk fills; logger itself becomes the bottleneck | Root logger at INFO; Hibernate categories off except for schema validation on boot | Any scan at real scale — log volume dominates over work |
| Single `EntityManager` shared across tasks (CONCERNS.md "fragile areas") | Race conditions when Summary tree refresh overlaps import task; flush-at-wrong-moment corrupts in-flight state | EM-per-task via `EntityManagerFactory.createEntityManager()`; commit-and-close inside each task | Any time two tasks run back-to-back (already possible in current UI) |

---

## Security Mistakes

Domain-specific — these are about data integrity and user-trust more than web-style security.

| Mistake | Risk | Prevention |
|---------|------|------------|
| Destructive ops (move, dedup, delete) trigger-able before classification is stable | Irreversible loss of originals | Enforce at the service layer: any destructive op requires an explicit "confirmed classification age ≥ X" check against the `classification_decision` table |
| Plaintext MySQL creds `picture/picture` in `persistence.xml` (CONCERNS.md) | On a personal workstation: low. If the laptop is ever stolen / the repo is ever pushed public: the DB is compromised, and the DB is the baseline's source of truth | Move to env vars / `local.properties` (already in CONCERNS.md recommendations) — but the specific angle here is: the DB is also the provenance oracle, so its integrity matters beyond connection-security |
| Deleting `*.bak` files without checking if they're orphans of an interrupted `writeImageHash` (Pitfall 8) | Loss of original bytes when the rewrite was mid-process | Before any routine `.bak` cleanup: verify the corresponding primary file parses cleanly and its `porg:XmpIntegrity` verifies |
| `hash.exe` / `verify.exe` writing hashes to a file that can be deleted or edited without trace | Integrity report becomes un-verifiable | Sign or append an integrity footer; or record the hash file's own hash into the DB |
| EXIF GPS data carried into shared backups without stripping | Accidental PII disclosure if backups are ever shared (family photos with home-address GPS) | Not a pitfall to "avoid" — a decision to make: the baseline preserves everything; any *derived* shareable archive strips GPS |
| `DSC08806.jpg.bak` committed to repo (CONCERNS.md) | Personal photo in git history; EXIF may carry GPS / serial-number | Purge from history; add `*.jpg.bak`, `*.jpg`, `*.raw`, `*.arw`, `*.nef`, `*.cr2`, `*.mp4` to `.gitignore` |

---

## UX Pitfalls

Human-in-the-loop specifics for 100k-file classification.

| Pitfall | User Impact | Better Approach |
|---------|-------------|-----------------|
| Per-file decision queue for Unknowns | Decision fatigue; wrong answers; skip-through | Cluster by (camera, date-range, pHash-neighbourhood); surface *clusters* for one-click resolution; single items only when evidence is genuinely split |
| Presenting versions side-by-side without surfacing *why* they differ | User can't tell a metadata-only diff from a pixel diff at a glance | Colour-code the diff explicitly: pixel-different, EXIF-different, XMP-different, file-size-different — these are very different claims |
| No undo for classifications | One mis-click permanently flips an Invalid to Original | Every classification is a new row in `classification_decision`; the "current" state is the latest row; undo is "insert a row restoring the prior state" |
| Progress bar that reports file-count but not size-weighted progress | 40% "done" at file 40k when the remaining 60k includes every RAW and video in the library — actually 80% of work remains | Size-weighted progress; or two parallel bars (file count + bytes) |
| "Scan complete" without a summary of what was classified | User has no idea whether the run was useful | End-of-run summary: N Original, N Descendent, N Invalid, N Unknown, N errors; highlighted Unknown-growth rate vs previous runs |
| Version tree "Set as Parent" has no explanation of why rejected when cycle/dead-end (Pitfall 7) | User tries, nothing happens, no feedback (CONCERNS.md notes this was partially fixed in commit `5c29453` for the version-count case; the Invalid-ancestor case is unaddressed) | Every rejected operation produces a visible message with the concrete reason |
| Context menu on `FileSummaryDTO` is stubbed (CONCERNS.md) | User right-clicks a file entry and gets a debug `JOptionPane.showMessageDialog("Works on ...")` | Wire the per-file handlers to mirror the folder-level handlers; the gap report should flag this as a must-fix before classification can be done at file granularity |
| Hidden dependency: classifying a folder-level Original changes per-file Originality downstream | User doesn't realise one folder-level click affected 200 files | Preview the impact: "This will set X files as Original, Y as Descendent of those" before confirming |

---

## "Looks Done But Isn't" Checklist

Things that appear complete in the current codebase but are missing critical pieces for the baseline goal.

- [ ] **Whole-file hashing:** Present via `MessageDigest` in several paths — but the gap report should verify: does the canonical `filehash` column store file-level, pixel-level, or mixed? `ImageDTO` has `mediaHash`, `exifHash`, `exifBackup` — check which one lands in `MediaFileVersion.filehash` on import.
- [ ] **`JPGHash.writeImageHash` in-band provenance:** Code exists, tested in isolation — but no UI action or import path calls it. Classified Originals do not currently carry in-band proof. Wire it into the classification commit path.
- [ ] **`JPGHash.checkIntegrity`:** Returns a single boolean — but (per Pitfall 6) cannot distinguish stripped metadata from damaged metadata from truncation. Needs to be split into separate detection rules before the Invalid classification can be trusted.
- [ ] **`MediaFileVersionService.setAsInvalid`:** Sets the flag — but does not prevent future `setParent` from traversing through the invalid node (Pitfall 7). Not a complete "version-tree dead-end" as PROJECT.md describes.
- [ ] **`MediaFileVersionService.setAsOriginal` / `setAsInvalid`:** Works at folder level, stubbed at file level (CONCERNS.md, Pitfall 7). Classification at individual-file granularity is not actually available in the UI.
- [ ] **Version tree display (`SummaryController.versionTree`):** Works — but `specificVersions` is populated only on root nodes (CONCERNS.md); child-node tooltips' "New Files" section is silently empty. User cannot tell from the UI what's unique to a non-root branch.
- [ ] **`TIFFHash` RAW support:** Supports Sony/Nikon/Canon IFD structure — but the MakerNote branch is marked `//TODO kills it` (Pitfall 6). Real RAW files from the target library will crash parsing.
- [ ] **Hash/verify CLIs (`hash.exe`, `verify.exe`):** Work standalone — but no integration path uses verify-results to gate dedup (Pitfall 11). Verify is available but not trusted.
- [ ] **MP4 hashing (`MP4Hash`):** Hashes happen — but gap report should verify whether they hash the full container (breaks on any moov-atom move — Pitfall 8, Integration Gotchas) or just the video track bytes.
- [ ] **`MediaFileVersion.parent`:** Schema supports it — but parent linkage is manual-only, zero auto-inference (per ARCHITECTURE.md). At 100k files, purely-manual parent assignment does not scale to "identify the Leaf" without at least candidate-proposal automation.
- [ ] **`isAncestor` cycle detection:** Fixed in commit `5c29453` — verify the fix is in place *and* that the Invalid-ancestor leak (Pitfall 7) is a separate unfixed hole.
- [ ] **Rename pipeline (`RenameService`):** Produces filenames that encode hash + date — but the hash embedded in the filename is one hash, picked once, and reading it back doesn't prove the file hasn't been altered since. Renames can be useful hints, not integrity evidence.
- [ ] **Classification set in PROJECT.md:** Documented as Original / Descendent / Invalid / Unknown — but the `MediaFileVersion` entity does not currently have a classification column distinct from `isOriginal` / `isInvalid` booleans. "Descendent" and "Unknown" have no explicit persistence today — verify this gap in the report.

---

## Recovery Strategies

When these pitfalls land despite prevention, how bad is the recovery and what's the shape of it.

| Pitfall | Recovery Cost | Recovery Steps |
|---------|---------------|----------------|
| Deduped a file that was actually a distinct variant | HIGH — byte-level data loss | Restore from the pre-dedup backup (this is why the baseline happens *before* dedup); if no pre-dedup backup exists, the loss is permanent. Recovery is impossible without independent copy → this is the whole point of requiring two-phase dedup |
| DB corrupted / lost while classifications are DB-only | HIGH if `writeImageHash` wasn't used; MEDIUM if it was | Rescan; classifications that were written in-band (`porg:ImageHash`, `porg:XmpIntegrity`) recover for free. Manual decisions (set-as-parent) that weren't captured in-band are lost; the `classification_decision` table restored from DB backup is the fallback |
| False-positive `Invalid` due to MakerNote crash (Pitfall 6) | LOW — flag fix + reclassify | Fix the TIFFHash MakerNote branch; run a targeted re-scan over all `Invalid` files to re-evaluate; those that now parse cleanly revert to Unknown pending human re-review |
| Accidentally rewrote files in-place, corrupted mid-rewrite | MEDIUM — per-file recovery from `.bak` | The existing `addBackupExif` code creates `.bak` before `Files.move` — scan for orphan `.bak` files and verify which side is the intended version. Long-term: keep rewrites off until baseline is stable (Pitfall 8) |
| Merged two diverged forks, lost one fork's metadata (Pitfall 3) | MEDIUM — re-ingest from the source drive | If the lost-fork file still exists on disk, re-ingest as a new version and merge deliberately this time. If it was deleted in dedup, see first row |
| Classified Original from a single-instance unverified source (Pitfall 14) | LOW as long as it's a classification error, not a data loss — reclassify to Unknown | No data was lost; the trust-rating of one classification was wrong. Re-run with stricter "multi-instance required for Original" rule |
| False-match from pHash-only dedup (Pitfall 9) | HIGH — similar to dedup-variant loss | Two-phase dedup with human confirmation prevents this from landing; if it did land, first row recovery |
| `c3p0` connection dropped mid-scan (Pitfall 10) | LOW — resume from checkpoint | Requires that the scan has checkpoints; at minimum, commit progress per-directory so the next run picks up from a known folder. Raise `unreturnedConnectionTimeout` and re-run |

---

## Pitfall-to-Phase Mapping

How the gap report should order these into downstream phases.

| Pitfall | Prevention Phase | Verification |
|---------|------------------|--------------|
| 1 — whole-file MD5 as Original identity | Phase 2 (hashing schema / three-hash identity) | Schema has separate (file, media, exif) hashes; classification code uses media-hash for pixel-identity claims, file-hash only for strict byte-identity |
| 2 — benign camera non-determinism | Phase 2 + Phase 3 (classification) | Classification rules document per-source-device determinism; iPhone Live Photos treated as pair-unit |
| 3 — merge from divergent forks | Phase 3 (classification) + pre-dedup divergence report | Divergence report runs before any dedup; forks with field-level differences flagged for human merge |
| 4 — `DateTimeOriginal` trust | Phase 3 (classification rules) | Time fields tiered by trustworthiness; cross-validation with GPS + camera serial + folder date |
| 5 — DB-only provenance | Phase 4 (baseline execution) | Every Original-classified file has `porg:ImageHash` written in-band; sidecars for RAW/MP4 |
| 6 — "Broken" conflates 3 things | Phase 2 (integrity detection) + TIFFHash MakerNote fix | Three separate detection rules; false-Invalid rate on a sample of RAWs measured as near-zero |
| 7 — Invalid as silent leak | Phase 3 (classification mutations) | `setParent` refuses to traverse Invalid nodes; `classification_decision` audit table exists |
| 8 — in-place rewrite risks | Deferred past baseline (PROJECT.md deferral) | No file-writer runs during classification; rewrite paths documented as post-baseline-only |
| 9 — pHash as lineage evidence | Phase 3 (comparison UI) | pHash only feeds candidate proposals; no automated classification from pHash alone |
| 10 — scale failures | Phase 1-2 (pre-scan must-fix) | Full-library dry-run completes in estimated time; no c3p0 stack traces; no OOM |
| 11 — verified without re-verifying | Phase 4 (verification) + Phase 5 (dedup) | Dedup gated on recent independent verify from ≥2 drives |
| 12 — Unknown as permanent | Phase 3-4 (classification + baseline) | Acceptable % Unknown defined and stated in the baseline output; Unknown files protected from dedup forever |
| 13 — no audit of human decisions | Phase 3 (classification schema) | `classification_decision` append-only table wired to every UI mutation |
| 14 — trusting existing partial backups | Phase 1 (gap report statement) + Phase 4 (verify pass) | Gap report explicitly problematises source; verify pass is mandatory before baseline classification commits |

---

## Pointers from CONCERNS.md that must carry into the gap report

Direct cross-references — these are not re-analyses, they are items the gap report should explicitly cite when recommending what Phase 1 must address:

- **Tech Debt → Version tree (commit `5c29453` context):** Cycle detection is fixed; the FileSummaryDTO context menu is still stubbed; `specificVersions` populated only on root nodes; second-pass parent reconciliation lacks a `break`. All three gap-relevant for classification UX (Pitfall 7, Pitfall 12, "Looks Done But Isn't" list).
- **Known Bugs → `MediaFileVersion.equals` may collide for broken files:** Directly produces the false-equality problem described in Pitfall 1 and Pitfall 6.
- **Known Bugs → `NPE in PresetUseCases.readFileMeta`:** Unreachable path without crash — blocks any use of that class for classification passes. Delete or fix before it's called.
- **Known Bugs → "Broken datasets under Szétszedni":** Existing TODO-listed corrupt directories that the gap report should explicitly state will need manual handling, not automated classification. Sample data for the pitfalls above.
- **Security → Plaintext DB creds:** The baseline's source of truth is this DB; creds matter beyond conventional web-security (Pitfall 5, Security table).
- **Performance → `EAGER` fetch on `MediaFileVersion`, `CRUDDAOImpHib` per-call commits, `c3p0.unreturnedConnectionTimeout=2 s`, Hibernate DEBUG/TRACE logging:** All four are must-fix-before-first-scan items (Pitfall 10, Performance Traps table).
- **Fragile → `TIFFHash` "kills it" MakerNote:** Direct Invalid-false-positive generator on the user's real RAW library (Pitfall 6).
- **Fragile → `ExifReadWriteIMR`/`ExifReadWriteET` mix:** Any write path is a Pitfall 8 risk; the gap report must freeze all writers during baseline classification.
- **Missing Critical Features → "JPG backup-exif 'use it' path" (`JPGHash.addBackupExif`), "New-version creation on exif backup" (`JPGMediaFileInstance.addExifbackup` commented out), "Re-organise existing files in subfolders" (body commented out):** Three features that would each bite the baseline if wired up naïvely (Pitfall 8).
- **Test Coverage Gaps → Summary/Version tree has no tests, Exif tests are prototypes, absolute-path test fixtures:** The features most central to classification have zero automated regression safety. The gap report should recommend integration-test coverage as a Phase 2 dependency, not a nice-to-have.

---

## Sources

Domain evidence — combines direct code reading, CONCERNS.md (for brownfield-specific entries), and web sources for the ecosystem-level claims. Confidence levels noted inline per pitfall.

- `.planning/codebase/CONCERNS.md` (primary source for Pitfalls 1, 6, 7, 8, 10, and the entire "Pointers from CONCERNS.md" section)
- `.planning/codebase/ARCHITECTURE.md` (version-tree layering, singleton pattern, background-task plumbing)
- `.planning/PROJECT.md` (classification scheme, Original definition, deferred self-governance)
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/JPGHash.java` — direct reading, for `readDigest` / `checkIntegrity` / `writeImageHash` / `addBackupExif` / `writeXmpIntegrity` behaviors
- `src/main/java/org/nyusziful/pictureorganizer/Service/Hash/TIFFHash.java` — direct reading, for `//TODO kills it` MakerNote and single-piece-branch allocation pattern
- [Perceptual hashing — no fixed threshold, pHash vs dHash limits (phash.org benchmark thesis, rentafounder write-up)](https://rentafounder.com/the-problem-with-perceptual-hashes/) (Pitfall 9)
- [Perceptual hash comparison: pHash vs Blockhash (false positive analysis)](http://littlesvr.ca/grumble/2015/04/27/perceptual-hash-comparison-phash-vs-blockhash-false-positives/) (Pitfall 9)
- [Perceptual hashing overview — Ofcom technical report (2022)](https://www.ofcom.org.uk/siteassets/resources/documents/research-and-data/online-research/other/perceptual-hashing-technology.pdf) (Pitfall 9)
- [ExifTool FAQ — how writes affect JPEG APP segments, preview-image offset invalidation](https://exiftool.org/faq.html) (Pitfall 1, Pitfall 8, Integration Gotchas)
- [ExifTool writing — APP segment handling, preview pointers outside EXIF](https://exiftool.org/writing.html) (Pitfall 1, Pitfall 8)
- [Apple Support — HEIF / HEVC media, iCloud Photos preservation rules](https://support.apple.com/en-us/116944) (Pitfall 2)
- [Live Photos storage as HEIC+MOV pair](https://www.whexy.com/dyn/ec968903-2fab-44ac-8003-62d14cacc2f5) (Pitfall 2)
- [Avoiding HEIC on iPhone transfer — automatic re-encoding path](https://appletoolbox.com/how-to-avoid-heic-format-when-transferring-photos-from-your-iphone/) (Pitfall 2)
- [OneDrive changes file metadata / upload dates on photo sync — Microsoft Community Hub reports](https://techcommunity.microsoft.com/discussions/onedriveforbusiness/onedrive-changes-metadata-on-files/4133134) (Pitfall 4)
- [OneDrive photo upload date mismatches](https://learn.microsoft.com/en-us/answers/questions/5228303/why-does-onedrive-change-the-date-of-uploaded-phot) (Pitfall 4)
- [Lightroom Queen — DateTimeOriginal vs DateTimeDigitized vs CreateDate](https://www.lightroomqueen.com/community/threads/all-those-confusing-dates-and-times.47011/) (Pitfall 4)
- [Adobe community — "Date time original vs. Date time digitized"](https://community.adobe.com/t5/lightroom-classic-discussions/date-time-original-vs-date-time-digitized/td-p/9464478) (Pitfall 4)
- [NTFS Alternate Data Streams dropped on copy to FAT32/exFAT — Microsoft Learn](https://learn.microsoft.com/en-us/archive/blogs/askcore/alternate-data-streams-in-ntfs) (Pitfall 4)
- [JPEG bit-rot / silent corruption — Vantage article](https://medium.com/vantage/how-to-protect-your-photos-from-bit-rot-9d0c6998121f) (Pitfall 6)
- [DiskTuna — types of JPEG corruption (header vs data vs truncation)](https://www.disktuna.com/jpeg-repair-manual-types-of-jpeg-corruption/) (Pitfall 6)
- [ExifTool forum — detecting corrupt images, which warnings indicate serious JPG corruption](https://exiftool.org/forum/index.php?topic=11449.0) (Pitfall 6)
- [silent_corruption_detector (GitHub) — bit-rot detection approach](https://github.com/jmstacey/silent_corruption_detector) (Pitfall 6)
- [MP4 moov atom positioning + `faststart` rewriting of chunk offsets](https://community.adobe.com/questions-506/mp4-faststart-moov-atom-placement-997998) (Pitfall 8, Integration Gotchas)
- [MP4 file structure — progressive playback story (Fabien Sanglard)](https://fabiensanglard.net/mobile_progressive_playback/index.php) (Pitfall 8, Integration Gotchas)
- [ExifTool ancient history — MakerNote bug fixes (multiple maker note blocks caused runtime error)](https://exiftool.org/ancient_history.html) (Pitfall 6 — supports "MakerNote parsing is a known minefield")
- [Unknown Exif tags / MakerNote in Canon CR2 — dpreview thread](https://www.dpreview.com/forums/thread/1643338) (Pitfall 6)

---
*Pitfalls research for: PictureOrganizer baseline-backup gap analysis*
*Researched: 2026-04-22*
