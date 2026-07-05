# Step 2 — Classification Playbook (deterministic, re-runnable)

**Authoritative SQL for the full Step 2 execution against `pictureorganizer_parallel`
(or a promoted DB after V6+V7 apply).** This is the runbook: preflight → optional
cleanup → sibling grouping → 4-bin classifier → parent linkage → V7 confidence/evidence
→ post-verify. Every UPDATE is deterministic and idempotent; re-running on a clean
state is a no-op (each step re-derives its plan from the current data).

> Scope: this doc contains *all* the SQL to reproduce Step 2 end-to-end. Rules live
> here or in `STEP2-trust-tiers.md` (confidence assignment) and `STEP2-auto-classification.md`
> (design). If you touch a rule in one place, update the other.

## Prerequisites

- Liquibase changelog applied through **V7** (`classification`, `classification_confidence`,
  `classification_evidence` columns on `media_file_version`). Run
  `mvn liquibase:update -Dliquibase.url='jdbc:mysql://…/pictureorganizer_parallel?…'` if unsure.
- Working schema is `pictureorganizer_parallel` (throwaway). Prod `pictureorganizer` is
  OLD data — do not touch until owner promotes.
- Client: `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe`, user/pass `picture`/`picture`.

## Run order (each step depends on the prior)

| # | Step | Idempotent? | Depends on |
|---|---|---|---|
| 0 | Preflight probes | read-only | V6/V7 applied |
| 1 | **Merge duplicate media_files** (one-off cleanup) | yes — no-op on clean state | scan complete |
| 2 | **Sibling `main_id` grouping** (heterogeneous-ext only) | yes | step 1 |
| 3 | **4-bin classifier** UPDATE | yes | step 1 (dupes bias counts) |
| 4 | **R2 parent linkage** | yes | step 3 (needs `classification` populated) |
| 5 | **V7 confidence + evidence** | yes | step 4 (needs `parent_id` populated) |
| 6 | Post-verify invariants | read-only | step 5 |

**Owner note (2026-07-05):** step 1 (merge) fixes a Step-1 concurrency bug in the scan
(`MediaFileInstanceService.readMediaFileInstance` — two threads race on
`getMediafileByImage`, both create a fresh `media_file` for the same photo). The proper
Java-side fix (application-level lock on `mediaHash.intern()` around find-or-create, plus
cleaning up the duplicate-lookup copy-paste at lines 683/686) is tracked in
`.claude/STEP2-HANDOFF.md` item 3b — a DB unique constraint is deferred pending the
multi-image identity design. Until then, step 1 is the cleanup pass.

## Reusable predicates (verbatim — changing any of these changes the result)

```
-- file extension (type)
ext      := UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1))

-- EDITOR software set (Nokia RAW-to-DNG converter is NOT here — it is original-producing).
-- Base set (2026-06-20) + 2026-07-05 tail promotions (see STEP2-trust-tiers.md).
editor   := v.software LIKE 'Microsoft Windows Photo%' OR v.software LIKE 'Windows Photo Editor%'
         OR v.software LIKE 'Microsoft Windows Live Photo Gallery%'
         OR v.software LIKE 'Picasa%' OR v.software LIKE 'ACD Systems%' OR v.software LIKE 'Adobe %'
         OR v.software LIKE 'Image Data Converter%' OR v.software LIKE 'PictureProject%'
         OR v.software LIKE 'PhotoImpression%' OR v.software LIKE 'digiKam%' OR v.software LIKE 'Hugin %'
         OR v.software LIKE 'darktable %' OR v.software LIKE 'GIMP%' OR v.software LIKE 'IrfanView%'
         OR v.software LIKE 'XnView%' OR v.software = 'Google' OR v.software LIKE 'Snapseed%'
         -- promoted from UNKNOWN tail 2026-07-05:
         OR v.software LIKE 'Microsoft ICE%' OR v.software LIKE 'EZtouch%'
         OR v.software LIKE 'Aperture%' OR v.software = 'PlayMemories Home'
         OR v.software LIKE 'Paint Shop Pro%' OR v.software LIKE 'Capture One%'
         OR v.software = 'Edit' OR v.software LIKE 'Harry''s LapTimer%'
         OR v.software = 'Camera360' OR v.software LIKE 'Photomatix Pro%'
         OR v.software LIKE 'QuickTime %' OR v.software LIKE 'ExifPrint%'
         OR v.software = 'ImageReady' OR v.software = 'Imaging Edge'
         OR v.software LIKE 'Nero PhotoSnap%' OR v.software LIKE 'Paint.NET %'
         OR v.software LIKE 'PhotoFiltre%' OR v.software LIKE 'RawTherapee%'
         OR v.software LIKE 'Watermark Factory%'

-- temporal edit signal (file modified after capture)
ts       := v.exif_modify_date IS NOT NULL AND v.exif_digitized_date IS NOT NULL
            AND v.exif_modify_date <> v.exif_digitized_date

-- no real mediaHash (placeholder odid buckets — sentinel)
sentinel := i.odid LIKE 'ZZZZZ%' OR i.odid LIKE 'XXXXX%'

-- device provenance present
has_make := i.camera_make IS NOT NULL AND i.camera_make <> ''

-- video containers (classified format-aware, NOT gated on has_make)
video    := ext IN ('MP4','MOV','MTS','AVI','3GP','MPG','M4V','WMV','MKV','FLV','M2TS','VOB')

-- RAW containers (for evidence RAW code)
raw      := ext IN ('ARW','DNG','NEF','TIF','TIFF')

-- non-media (owner 2026-06-20: ignore — not part of the photo classification)
nonmedia := ext IN ('GPX','PDF','XLSX','XLS','DOC','DOCX','SFV','NAR','TXT','ZIP')
```

## The classification cascade (priority order — DO NOT REORDER)

Assigns exactly one of `INVALID / DESCENDENT / ORIGINAL / UNKNOWN` per version.
Non-media rows are left untouched (they keep their prior classification, default `UNKNOWN`).

1. `invalid = 1`                              → **INVALID**            (R0)
2. `nonmedia`                                  → **untouched** (leave; owner: ignore)
3. `editor OR ts`                              → **DESCENDENT**         (R1b / R2 evidence)
4. `video AND (NOT sentinel OR has_make)`      → **ORIGINAL**           (R1-video)
5. `sentinel`                                  → **UNKNOWN**            (no visual identity)
6. `has_make`                                  → **ORIGINAL**           (R1)
7. else                                        → **UNKNOWN**            (R4, sticky)

Rationale: INVALID wins over everything (1). Non-media is removed before any photo rule (2). A
positive edit signal demotes before any ORIGINAL claim, so an edited camera file is never
mislabeled ORIGINAL (3 before 4/6). Video bypasses the `has_make` gate (4) **before** the
sentinel guard, because MP4/3GP are real-hash-no-metadata and MOV-family are sentinel-with-make
— both are device originals. Sentinel→UNKNOWN (5) only applies to non-video. `has_make`→ORIGINAL
(6) is the image original rule. Everything left is sticky UNKNOWN (7).

---

## Step 0 — Preflight

Verify V6/V7 columns and current row counts before running anything.

```sql
-- Columns present + row totals
SELECT column_name, data_type, character_maximum_length AS len, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'pictureorganizer_parallel'
  AND table_name   = 'media_file_version'
  AND column_name IN ('classification','classification_confidence','classification_evidence')
ORDER BY ordinal_position;

SELECT
  (SELECT COUNT(*) FROM media_file)          AS mf_total,
  (SELECT COUNT(*) FROM media_file_version)  AS mfv_total,
  (SELECT COUNT(*) FROM media_file_instance) AS mfi_total;

-- Current classification distribution (pre-run baseline)
SELECT classification, COUNT(*) AS n FROM media_file_version GROUP BY classification;
```

Expected on a fresh V7-applied DB: `UNKNOWN` + `INVALID` (from R0) only; `HIGH/MEDIUM/LOW`
confidence and evidence columns NULL.

---

## Step 1 — Merge duplicate media_files (one-off cleanup)

**Why:** The Step-1 scan can race and create multiple `media_file` rows for what is
provably the same photo (same `image_id + file_type + shotnumber`, sentinel odids excluded).
This step collapses each group of duplicates into one `media_file` with N versions.
Idempotent — a no-op on a clean state (no groups of size > 1).

**Algorithm:** winner = `MIN(media_file.id)` per identity triple; losers' versions and
instances re-parent to winner; any `media_file.main_id` referencing a loser re-points to
its winner; losers are deleted.

```sql
START TRANSACTION;

-- 1a. (mf_id, image_id, file_type, shotnumber) map, sentinel-filtered.
DROP TEMPORARY TABLE IF EXISTS t_mf_image;
CREATE TEMPORARY TABLE t_mf_image (
  mf_id INT NOT NULL PRIMARY KEY,
  image_id INT NOT NULL,
  file_type VARCHAR(16),
  shotnumber INT,
  KEY ix_key (image_id, file_type, shotnumber)
) ENGINE=InnoDB;

INSERT INTO t_mf_image
SELECT mf.id, mi.image_id, mf.file_type, mf.shotnumber
FROM media_file mf
JOIN media_file_version mfv ON mfv.media_file_id = mf.id
JOIN media_image mi ON mi.media_file_version_id = mfv.id AND mi.media_type='MAIN'
JOIN image img ON img.id = mi.image_id
WHERE img.odid NOT LIKE 'ZZZZZ%' AND img.odid NOT LIKE 'XXXXX%'
GROUP BY mf.id, mi.image_id, mf.file_type, mf.shotnumber;

-- 1b. Winners per identity triple.
DROP TEMPORARY TABLE IF EXISTS t_winner;
CREATE TEMPORARY TABLE t_winner (
  image_id INT NOT NULL,
  file_type VARCHAR(16),
  shotnumber INT,
  winner_id INT NOT NULL,
  KEY ix_win_key (image_id, file_type, shotnumber)
) ENGINE=InnoDB;

INSERT INTO t_winner (image_id, file_type, shotnumber, winner_id)
SELECT image_id, file_type, shotnumber, MIN(mf_id)
FROM t_mf_image
GROUP BY image_id, file_type, shotnumber
HAVING COUNT(*) > 1;

-- 1c. Losers-to-winners map.
DROP TEMPORARY TABLE IF EXISTS t_dupe_plan;
CREATE TEMPORARY TABLE t_dupe_plan (
  loser_id INT NOT NULL PRIMARY KEY,
  winner_id INT NOT NULL
) ENGINE=InnoDB;

INSERT INTO t_dupe_plan (loser_id, winner_id)
SELECT k.mf_id, w.winner_id
FROM t_mf_image k
JOIN t_winner w
  ON w.image_id = k.image_id
 AND w.file_type <=> k.file_type       -- NULL-safe: shotnumber IS NULL is default (non-bracket)
 AND w.shotnumber <=> k.shotnumber
WHERE k.mf_id <> w.winner_id;

-- Sanity check (dry-run): plan counts before applying.
SELECT COUNT(*) AS plan_losers, COUNT(DISTINCT winner_id) AS plan_winners FROM t_dupe_plan;

-- 1d. Re-point FKs pointing at losers -> winners (all three FKs on media_file.id).
UPDATE media_file_version mfv
JOIN t_dupe_plan p ON p.loser_id = mfv.media_file_id
SET mfv.media_file_id = p.winner_id;

UPDATE media_file_instance mfi
JOIN t_dupe_plan p ON p.loser_id = mfi.media_file_id
SET mfi.media_file_id = p.winner_id;

UPDATE media_file mf
JOIN t_dupe_plan p ON p.loser_id = mf.main_id
SET mf.main_id = p.winner_id;

-- 1e. Delete loser media_files.
DELETE mf FROM media_file mf
JOIN t_dupe_plan p ON p.loser_id = mf.id;

COMMIT;

DROP TEMPORARY TABLE IF EXISTS t_mf_image;
DROP TEMPORARY TABLE IF EXISTS t_winner;
DROP TEMPORARY TABLE IF EXISTS t_dupe_plan;
```

**Verify (no remaining dupes):**

```sql
SELECT COUNT(*) AS remaining_dupe_groups
FROM (
  SELECT mi.image_id, mf.file_type, mf.shotnumber
  FROM media_file mf
  JOIN media_file_version mfv ON mfv.media_file_id = mf.id
  JOIN media_image mi ON mi.media_file_version_id = mfv.id AND mi.media_type='MAIN'
  JOIN image img ON img.id = mi.image_id
  WHERE img.odid NOT LIKE 'ZZZZZ%' AND img.odid NOT LIKE 'XXXXX%'
  GROUP BY mf.id, mi.image_id, mf.file_type, mf.shotnumber
) per_mf
GROUP BY image_id, file_type, shotnumber
HAVING COUNT(*) > 1;
-- Expected: empty result set.
```

*Recorded run (parallel, 2026-07-05):* 27,258 groups / 30,558 losers merged;
`media_file` 355,731 → 325,173; versions/instances unchanged (all re-parented).

---

## Step 2 — Sibling `main_id` grouping

**Why:** Wire the sibling link between `media_file` rows that represent different
representations of the same capture (RAW+JPG pair, in-camera-HDR bracket, Live-Photo pair).
The sibling group is keyed on `(basename, shotnumber, capture-time)`; the "main" of each
group is designated per rank (RAW > pixel-count > lowest id).

**Same-extension pairs are excluded** — investigation 2026-07-05 showed they're duplicates
that Step-1's race missed (should have been collapsed by step 1). Only heterogeneous-extension
groups become siblings.

```sql
START TRANSACTION;

DROP TEMPORARY TABLE IF EXISTS t_sibling_plan;
CREATE TEMPORARY TABLE t_sibling_plan (
  mf_id INT NOT NULL PRIMARY KEY,
  new_main_id INT NULL,
  new_standalone TINYINT NOT NULL         -- 0 = FALSE, 1 = TRUE
) ENGINE=InnoDB;

-- Buckets A + B: sibling members and lone-with-signals.
INSERT INTO t_sibling_plan (mf_id, new_main_id, new_standalone)
WITH mf_key AS (
  SELECT
    mf.id AS mf_id,
    LOWER(SUBSTRING_INDEX(mf.original_filename, '.', 1)) AS basename,
    UPPER(SUBSTRING_INDEX(mf.original_filename, '.', -1)) AS ext,
    (UPPER(SUBSTRING_INDEX(mf.original_filename, '.', -1)) IN ('ARW','DNG','NEF','TIF','TIFF')) AS is_raw,
    mf.shotnumber,
    MIN(v.exif_digitized_date) AS digitized,
    MAX(COALESCE(i.pixel_width, 0) * COALESCE(i.pixel_height, 0)) AS pixels
  FROM media_file mf
  JOIN media_file_version v ON v.media_file_id = mf.id
  LEFT JOIN media_image mi ON mi.media_file_version_id = v.id AND mi.media_type = 'MAIN'
  LEFT JOIN image i ON i.id = mi.image_id
  WHERE mf.shotnumber IS NOT NULL
    AND mf.original_filename IS NOT NULL
    AND v.exif_digitized_date IS NOT NULL AND v.exif_digitized_date <> ''
  GROUP BY mf.id, basename, ext, is_raw, mf.shotnumber
),
sib AS (
  SELECT basename, shotnumber, digitized
  FROM mf_key
  GROUP BY basename, shotnumber, digitized
  HAVING COUNT(*) > 1 AND COUNT(DISTINCT ext) > 1     -- heterogeneous-ext only
),
ranked AS (
  SELECT k.*,
         ROW_NUMBER() OVER (
           PARTITION BY k.basename, k.shotnumber, k.digitized
           ORDER BY k.is_raw DESC, k.pixels DESC, k.mf_id ASC
         ) AS rnk
  FROM mf_key k
  JOIN sib s ON s.basename=k.basename AND s.shotnumber=k.shotnumber AND s.digitized=k.digitized
),
mains AS (
  SELECT basename, shotnumber, digitized, mf_id AS main_mf_id
  FROM ranked
  WHERE rnk = 1
)
-- Bucket A: sibling members
SELECT r.mf_id,
       CASE WHEN r.rnk = 1 THEN NULL ELSE m.main_mf_id END,
       0
FROM ranked r
JOIN mains m ON m.basename=r.basename AND m.shotnumber=r.shotnumber AND m.digitized=r.digitized
UNION ALL
-- Bucket B: mf_key rows not in a sibling group (includes same-ext-excluded members) → standalone
SELECT k.mf_id, NULL, 1
FROM mf_key k
WHERE NOT EXISTS (SELECT 1 FROM ranked r2 WHERE r2.mf_id = k.mf_id);

-- Bucket C: stale standalone=FALSE with missing signals (defensive; MySQL forbids double-referencing t_sibling_plan).
DROP TEMPORARY TABLE IF EXISTS t_covered;
CREATE TEMPORARY TABLE t_covered (mf_id INT NOT NULL PRIMARY KEY) ENGINE=InnoDB;
INSERT INTO t_covered SELECT mf_id FROM t_sibling_plan;

INSERT INTO t_sibling_plan (mf_id, new_main_id, new_standalone)
SELECT mf.id, NULL, 1
FROM media_file mf
WHERE mf.standalone = 0
  AND NOT EXISTS (SELECT 1 FROM t_covered c WHERE c.mf_id = mf.id);

-- Sanity: plan totals.
SELECT COUNT(*)                    AS plan_total,
       SUM(new_standalone = 0)      AS plan_false,
       SUM(new_standalone = 1)      AS plan_true,
       SUM(new_main_id IS NOT NULL) AS plan_main_id_set
FROM t_sibling_plan;

-- Apply.
UPDATE media_file mf
JOIN t_sibling_plan p ON p.mf_id = mf.id
SET mf.standalone = p.new_standalone,
    mf.main_id    = p.new_main_id;

COMMIT;

DROP TEMPORARY TABLE IF EXISTS t_sibling_plan;
DROP TEMPORARY TABLE IF EXISTS t_covered;
```

**Verify:**

```sql
-- Invariants: no self-loop, no dangling main_id, every main is standalone=FALSE.
SELECT SUM(main_id = id)  AS self_loops              FROM media_file WHERE main_id IS NOT NULL;
SELECT SUM(m2.id IS NULL) AS dangling_main_id
FROM media_file mf LEFT JOIN media_file m2 ON m2.id = mf.main_id
WHERE mf.main_id IS NOT NULL;
SELECT SUM(m2.standalone <> 0) AS main_not_standalone_false
FROM media_file mf JOIN media_file m2 ON m2.id = mf.main_id;
```

*Recorded run (parallel, 2026-07-05):* 12,735 groups → 25,470 rows `standalone=FALSE` (12,735
mains + 12,735 non-mains with `main_id` set); 166,250 lone-with-signals → `standalone=TRUE`;
164,011 missing-signal rows untouched.

---

## Step 3 — 4-bin classifier (single-pass UPDATE)

One statement = no ordering ambiguity. Re-runnable. Non-media rows keep their current
classification (default `UNKNOWN` from V6). Add the decision-preserving guard
(`AND (v.parent_evidence IS NULL OR v.parent_evidence <> 'MANUAL')`) once manual review exists.

```sql
UPDATE media_file_version v
JOIN media_image mi ON mi.media_file_version_id = v.id AND mi.media_type = 'MAIN'
JOIN image i        ON mi.image_id = i.id
LEFT JOIN media_file mf ON v.media_file_id = mf.id
SET v.classification = CASE
    WHEN v.invalid = 1 THEN 'INVALID'
    WHEN UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1))
         IN ('GPX','PDF','XLSX','XLS','DOC','DOCX','SFV','NAR','TXT','ZIP') THEN v.classification
    WHEN (v.software LIKE 'Microsoft Windows Photo%' OR v.software LIKE 'Windows Photo Editor%'
       OR v.software LIKE 'Microsoft Windows Live Photo Gallery%'
       OR v.software LIKE 'Picasa%' OR v.software LIKE 'ACD Systems%' OR v.software LIKE 'Adobe %'
       OR v.software LIKE 'Image Data Converter%' OR v.software LIKE 'PictureProject%'
       OR v.software LIKE 'PhotoImpression%' OR v.software LIKE 'digiKam%' OR v.software LIKE 'Hugin %'
       OR v.software LIKE 'darktable %' OR v.software LIKE 'GIMP%' OR v.software LIKE 'IrfanView%'
       OR v.software LIKE 'XnView%' OR v.software = 'Google' OR v.software LIKE 'Snapseed%'
       OR v.software LIKE 'Microsoft ICE%' OR v.software LIKE 'EZtouch%'
       OR v.software LIKE 'Aperture%' OR v.software = 'PlayMemories Home'
       OR v.software LIKE 'Paint Shop Pro%' OR v.software LIKE 'Capture One%'
       OR v.software = 'Edit' OR v.software LIKE 'Harry''s LapTimer%'
       OR v.software = 'Camera360' OR v.software LIKE 'Photomatix Pro%'
       OR v.software LIKE 'QuickTime %' OR v.software LIKE 'ExifPrint%'
       OR v.software = 'ImageReady' OR v.software = 'Imaging Edge'
       OR v.software LIKE 'Nero PhotoSnap%' OR v.software LIKE 'Paint.NET %'
       OR v.software LIKE 'PhotoFiltre%' OR v.software LIKE 'RawTherapee%'
       OR v.software LIKE 'Watermark Factory%')
      OR (v.exif_modify_date IS NOT NULL AND v.exif_digitized_date IS NOT NULL
          AND v.exif_modify_date <> v.exif_digitized_date)
        THEN 'DESCENDENT'
    WHEN UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1))
         IN ('MP4','MOV','MTS','AVI','3GP','MPG','M4V','WMV','MKV','FLV','M2TS','VOB')
        THEN (CASE WHEN NOT (i.odid LIKE 'ZZZZZ%' OR i.odid LIKE 'XXXXX%')
                     OR (i.camera_make IS NOT NULL AND i.camera_make <> '')
                   THEN 'ORIGINAL' ELSE 'UNKNOWN' END)
    WHEN i.odid LIKE 'ZZZZZ%' OR i.odid LIKE 'XXXXX%' THEN 'UNKNOWN'
    WHEN i.camera_make IS NOT NULL AND i.camera_make <> '' THEN 'ORIGINAL'
    ELSE 'UNKNOWN'
END;
```

**Verify — dry-run mirror + tier totals:**

```sql
-- Per-ext breakdown mirroring the cascade (compare against STEP2-rule-analysis.md).
SELECT ext, COUNT(*) total,
  SUM(tier='ORIGINAL') orig, SUM(tier='DESCENDENT') descend,
  SUM(tier='UNKNOWN') unknown, SUM(tier='INVALID') invalid
FROM (
  SELECT ext,
    CASE
      WHEN inv=1 THEN 'INVALID'
      WHEN ext IN ('GPX','PDF','XLSX','XLS','DOC','DOCX','SFV','NAR','TXT','ZIP') THEN 'NONMEDIA'
      WHEN editor OR ts THEN 'DESCENDENT'
      WHEN ext IN ('MP4','MOV','MTS','AVI','3GP','MPG','M4V','WMV','MKV','FLV','M2TS','VOB')
        THEN (CASE WHEN (NOT sentinel) OR has_make THEN 'ORIGINAL' ELSE 'UNKNOWN' END)
      WHEN sentinel THEN 'UNKNOWN'
      WHEN has_make THEN 'ORIGINAL'
      ELSE 'UNKNOWN'
    END tier
  FROM (
    SELECT COALESCE(UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1)),'(none)') ext,
      v.invalid inv,
      (v.software LIKE 'Microsoft Windows Photo%' OR v.software LIKE 'Windows Photo Editor%' OR v.software LIKE 'Microsoft Windows Live Photo Gallery%' OR v.software LIKE 'Picasa%' OR v.software LIKE 'ACD Systems%' OR v.software LIKE 'Adobe %' OR v.software LIKE 'Image Data Converter%' OR v.software LIKE 'PictureProject%' OR v.software LIKE 'PhotoImpression%' OR v.software LIKE 'digiKam%' OR v.software LIKE 'Hugin %' OR v.software LIKE 'darktable %' OR v.software LIKE 'GIMP%' OR v.software LIKE 'IrfanView%' OR v.software LIKE 'XnView%' OR v.software = 'Google' OR v.software LIKE 'Snapseed%' OR v.software LIKE 'Microsoft ICE%' OR v.software LIKE 'EZtouch%' OR v.software LIKE 'Aperture%' OR v.software = 'PlayMemories Home' OR v.software LIKE 'Paint Shop Pro%' OR v.software LIKE 'Capture One%' OR v.software = 'Edit' OR v.software LIKE 'Harry''s LapTimer%' OR v.software = 'Camera360' OR v.software LIKE 'Photomatix Pro%' OR v.software LIKE 'QuickTime %' OR v.software LIKE 'ExifPrint%' OR v.software = 'ImageReady' OR v.software = 'Imaging Edge' OR v.software LIKE 'Nero PhotoSnap%' OR v.software LIKE 'Paint.NET %' OR v.software LIKE 'PhotoFiltre%' OR v.software LIKE 'RawTherapee%' OR v.software LIKE 'Watermark Factory%') editor,
      (v.exif_modify_date IS NOT NULL AND v.exif_digitized_date IS NOT NULL AND v.exif_modify_date <> v.exif_digitized_date) ts,
      (i.odid LIKE 'ZZZZZ%' OR i.odid LIKE 'XXXXX%') sentinel,
      (i.camera_make IS NOT NULL AND i.camera_make <> '') has_make
    FROM media_file_version v
    JOIN media_image mi ON mi.media_file_version_id=v.id AND mi.media_type='MAIN'
    JOIN image i ON mi.image_id=i.id
    LEFT JOIN media_file mf ON v.media_file_id=mf.id
  ) b
) x GROUP BY ext ORDER BY total DESC;

-- Overall totals cross-check.
SELECT classification, COUNT(*) AS n FROM media_file_version GROUP BY classification ORDER BY n DESC;
```

*Recorded run (parallel, 2026-07-05):* ORIGINAL 335,039 · DESCENDENT 36,740 · INVALID 12,234
· UNKNOWN 7,098 · non-media untouched 154. Total 391,265 ✓ against
`STEP2-rule-analysis.md`'s projected shape.

---

## Step 4 — R2 parent linkage

**Why:** For each DESCENDENT, wire `parent_id` to the earliest ORIGINAL in the same real
(non-sentinel) mediaHash cluster. Tie-break: `exif_digitized_date` → `date_stored_utc` → `id`.
All wired links get `parent_evidence='HASH'`. This populates the HAS_PARENT vs ORPHAN signal
needed by Step 5.

```sql
START TRANSACTION;

-- Materialize per-version cluster fact + classification.
DROP TEMPORARY TABLE IF EXISTS t_cluster;
CREATE TEMPORARY TABLE t_cluster (
  ver_id INT NOT NULL PRIMARY KEY,
  image_id INT NOT NULL,
  classification VARCHAR(16),
  exif_digitized_date VARCHAR(40),
  date_stored_utc DATETIME(6),
  KEY ix_image_class (image_id, classification)
) ENGINE=InnoDB;

INSERT INTO t_cluster (ver_id, image_id, classification, exif_digitized_date, date_stored_utc)
SELECT v.id, mi.image_id, v.classification, v.exif_digitized_date, v.date_stored_utc
FROM media_file_version v
JOIN media_image mi ON mi.media_file_version_id = v.id AND mi.media_type = 'MAIN'
JOIN image img ON img.id = mi.image_id
WHERE img.odid NOT LIKE 'ZZZZZ%' AND img.odid NOT LIKE 'XXXXX%';

-- Rank ORIGINALs within each cluster (earliest first).
DROP TEMPORARY TABLE IF EXISTS t_orig_ranked;
CREATE TEMPORARY TABLE t_orig_ranked (
  image_id INT NOT NULL,
  ver_id INT NOT NULL,
  rnk INT NOT NULL,
  KEY ix_image_rnk (image_id, rnk)
) ENGINE=InnoDB;

INSERT INTO t_orig_ranked (image_id, ver_id, rnk)
SELECT image_id, ver_id,
       ROW_NUMBER() OVER (PARTITION BY image_id
                          ORDER BY COALESCE(exif_digitized_date, '9999:99:99 99:99:99'),
                                   COALESCE(date_stored_utc, '9999-12-31 23:59:59'),
                                   ver_id)
FROM t_cluster
WHERE classification = 'ORIGINAL';

-- (descendent, parent) plan.
DROP TEMPORARY TABLE IF EXISTS t_parent_map;
CREATE TEMPORARY TABLE t_parent_map (
  descendent_id INT NOT NULL PRIMARY KEY,
  parent_id INT NOT NULL
) ENGINE=InnoDB;

INSERT INTO t_parent_map (descendent_id, parent_id)
SELECT d.ver_id, o.ver_id
FROM t_cluster d
JOIN t_orig_ranked o ON o.image_id = d.image_id AND o.rnk = 1
WHERE d.classification = 'DESCENDENT';

SELECT COUNT(*) AS has_parent_count FROM t_parent_map;

-- Apply.
UPDATE media_file_version d
JOIN t_parent_map m ON m.descendent_id = d.id
SET d.parent_id = m.parent_id,
    d.parent_evidence = 'HASH';

COMMIT;

DROP TEMPORARY TABLE IF EXISTS t_cluster;
DROP TEMPORARY TABLE IF EXISTS t_orig_ranked;
DROP TEMPORARY TABLE IF EXISTS t_parent_map;
```

**Verify:**

```sql
SELECT COUNT(*) AS self_parent_violations
FROM media_file_version WHERE parent_id = id;

SELECT COUNT(*) AS non_original_parents
FROM media_file_version d
JOIN media_file_version p ON p.id = d.parent_id
WHERE p.classification <> 'ORIGINAL';

SELECT SUM(parent_id IS NOT NULL) AS has_parent,
       SUM(parent_id IS NULL)     AS orphan,
       COUNT(*)                    AS total_descendents
FROM media_file_version
WHERE classification = 'DESCENDENT';
```

*Recorded run (parallel, 2026-07-05):* 20,755 DESCENDENTs got a parent; 15,985 stayed
orphan; 0 self-parent, 0 non-original parents.

---

## Step 5 — V7 confidence + evidence population

Applies the rules from `STEP2-trust-tiers.md` §"Confidence assignment":

- **ORIGINAL/video** → confidence `MEDIUM` (flat, owner 2026-07-05). Evidence:
  `VIDEO_REALHASH` if not sentinel; `VIDEO_CAMERA` if `has_make` (both possible).
- **ORIGINAL/image with DATES_CONSISTENT** (`exif_modify_date = exif_digitized_date`, both
  present) → `HIGH`. Evidence: `FIRMWARE,CAMERA?,DATES_CONSISTENT,RAW?`.
- **ORIGINAL/image without corroborating date** → `MEDIUM`. Evidence: `FIRMWARE,CAMERA?,RAW?`.
- **DESCENDENT with `parent_id`** → `HIGH`. Evidence: `EDITOR?,MODIFY_NE_ORIGINAL?,HAS_PARENT`.
- **DESCENDENT without `parent_id`** (ORPHAN) → `LOW` (Step-3 gate before backup, owner
  2026-07-05). Evidence: `EDITOR?,MODIFY_NE_ORIGINAL?,ORPHAN`.
- **INVALID / UNKNOWN** → confidence NULL, evidence NULL (not assessed).

```sql
UPDATE media_file_version v
JOIN media_image mi ON mi.media_file_version_id = v.id AND mi.media_type = 'MAIN'
JOIN image i        ON mi.image_id = i.id
LEFT JOIN media_file mf ON v.media_file_id = mf.id
SET
  v.classification_confidence = CASE
    WHEN v.classification = 'ORIGINAL'
         AND UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1))
              IN ('MP4','MOV','MTS','AVI','3GP','MPG','M4V','WMV','MKV','FLV','M2TS','VOB')
      THEN 'MEDIUM'                                          -- video (flat MEDIUM)
    WHEN v.classification = 'ORIGINAL'
         AND v.exif_modify_date IS NOT NULL AND v.exif_digitized_date IS NOT NULL
         AND v.exif_modify_date = v.exif_digitized_date
      THEN 'HIGH'                                            -- image, DATES_CONSISTENT
    WHEN v.classification = 'ORIGINAL'
      THEN 'MEDIUM'                                          -- image, missing corroborating date
    WHEN v.classification = 'DESCENDENT' AND v.parent_id IS NOT NULL
      THEN 'HIGH'                                            -- HAS_PARENT
    WHEN v.classification = 'DESCENDENT'
      THEN 'LOW'                                             -- ORPHAN
    ELSE NULL                                                -- INVALID, UNKNOWN
  END,
  v.classification_evidence = CASE
    WHEN v.classification = 'ORIGINAL'
         AND UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1))
              IN ('MP4','MOV','MTS','AVI','3GP','MPG','M4V','WMV','MKV','FLV','M2TS','VOB')
      THEN NULLIF(CONCAT_WS(',',
        CASE WHEN NOT (i.odid LIKE 'ZZZZZ%' OR i.odid LIKE 'XXXXX%') THEN 'VIDEO_REALHASH' END,
        CASE WHEN i.camera_make IS NOT NULL AND i.camera_make <> '' THEN 'VIDEO_CAMERA' END
      ), '')
    WHEN v.classification = 'ORIGINAL'
      THEN CONCAT_WS(',',
        'FIRMWARE',
        CASE WHEN i.camera_make IS NOT NULL AND i.camera_make <> '' THEN 'CAMERA' END,
        CASE WHEN v.exif_modify_date IS NOT NULL AND v.exif_digitized_date IS NOT NULL
                  AND v.exif_modify_date = v.exif_digitized_date THEN 'DATES_CONSISTENT' END,
        CASE WHEN UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1))
             IN ('ARW','DNG','NEF','TIF','TIFF') THEN 'RAW' END
      )
    WHEN v.classification = 'DESCENDENT'
      THEN CONCAT_WS(',',
        CASE WHEN (v.software LIKE 'Microsoft Windows Photo%' OR v.software LIKE 'Windows Photo Editor%'
                OR v.software LIKE 'Microsoft Windows Live Photo Gallery%'
                OR v.software LIKE 'Picasa%' OR v.software LIKE 'ACD Systems%' OR v.software LIKE 'Adobe %'
                OR v.software LIKE 'Image Data Converter%' OR v.software LIKE 'PictureProject%'
                OR v.software LIKE 'PhotoImpression%' OR v.software LIKE 'digiKam%' OR v.software LIKE 'Hugin %'
                OR v.software LIKE 'darktable %' OR v.software LIKE 'GIMP%' OR v.software LIKE 'IrfanView%'
                OR v.software LIKE 'XnView%' OR v.software = 'Google' OR v.software LIKE 'Snapseed%'
                OR v.software LIKE 'Microsoft ICE%' OR v.software LIKE 'EZtouch%'
                OR v.software LIKE 'Aperture%' OR v.software = 'PlayMemories Home'
                OR v.software LIKE 'Paint Shop Pro%' OR v.software LIKE 'Capture One%'
                OR v.software = 'Edit' OR v.software LIKE 'Harry''s LapTimer%'
                OR v.software = 'Camera360' OR v.software LIKE 'Photomatix Pro%'
                OR v.software LIKE 'QuickTime %' OR v.software LIKE 'ExifPrint%'
                OR v.software = 'ImageReady' OR v.software = 'Imaging Edge'
                OR v.software LIKE 'Nero PhotoSnap%' OR v.software LIKE 'Paint.NET %'
                OR v.software LIKE 'PhotoFiltre%' OR v.software LIKE 'RawTherapee%'
                OR v.software LIKE 'Watermark Factory%') THEN 'EDITOR' END,
        CASE WHEN v.exif_modify_date IS NOT NULL AND v.exif_digitized_date IS NOT NULL
                  AND v.exif_modify_date <> v.exif_digitized_date THEN 'MODIFY_NE_ORIGINAL' END,
        CASE WHEN v.parent_id IS NOT NULL THEN 'HAS_PARENT' ELSE 'ORPHAN' END
      )
    ELSE NULL
  END;
```

**Verify:**

```sql
-- Confidence distribution by classification (should reconcile against Step 3 + Step 4).
SELECT classification, classification_confidence, COUNT(*) AS n
FROM media_file_version
GROUP BY classification, classification_confidence
ORDER BY classification, classification_confidence;

-- Evidence coverage — should be 100% for ORIGINAL/DESCENDENT, 0 for INVALID/UNKNOWN.
SELECT
  SUM(classification IN ('ORIGINAL','DESCENDENT') AND classification_evidence IS NOT NULL) AS with_evidence,
  SUM(classification IN ('ORIGINAL','DESCENDENT') AND classification_evidence IS NULL)     AS missing_evidence,
  SUM(classification IN ('INVALID','UNKNOWN') AND classification_evidence IS NOT NULL)      AS wrongly_set_evidence
FROM media_file_version;

-- Top evidence combos.
SELECT classification_evidence, COUNT(*) AS n
FROM media_file_version
WHERE classification_evidence IS NOT NULL
GROUP BY classification_evidence
ORDER BY n DESC
LIMIT 20;
```

*Recorded run (parallel, 2026-07-05):*
- ORIGINAL/HIGH 294,688 · ORIGINAL/MEDIUM 40,351
- DESCENDENT/HIGH 20,755 · DESCENDENT/LOW 15,985
- INVALID/NULL 12,234 · UNKNOWN/NULL 7,252
- 371,779 rows with evidence; 0 missing; 0 wrongly set on INVALID/UNKNOWN.
- Top combos: `FIRMWARE,CAMERA,DATES_CONSISTENT` (161,476), `…,RAW` (133,212 — RAW trust
  backbone), `MODIFY_NE_ORIGINAL,HAS_PARENT` (20,005), `EDITOR,MODIFY_NE_ORIGINAL,ORPHAN` (8,846),
  `VIDEO_CAMERA` (8,482), `VIDEO_REALHASH` (5,330).

---

## Step 6 — Post-verify invariants (final)

```sql
-- Every parent is ORIGINAL, no self-parents.
SELECT COUNT(*) AS non_original_parents
FROM media_file_version d
JOIN media_file_version p ON p.id = d.parent_id
WHERE p.classification <> 'ORIGINAL';

SELECT COUNT(*) AS self_parents
FROM media_file_version WHERE parent_id = id;

-- HAS_PARENT evidence agrees with parent_id populated.
SELECT
  SUM(FIND_IN_SET('HAS_PARENT', classification_evidence) > 0 AND parent_id IS NULL) AS has_parent_evidence_no_parent,
  SUM(FIND_IN_SET('ORPHAN', classification_evidence) > 0 AND parent_id IS NOT NULL)  AS orphan_evidence_has_parent
FROM media_file_version
WHERE classification = 'DESCENDENT';

-- Backup-anchor headline: ORIGINAL/HIGH count.
SELECT COUNT(*) AS backup_anchors
FROM media_file_version
WHERE classification='ORIGINAL' AND classification_confidence='HIGH';
```

## Known blind spots baked into this playbook (see STEP2-rule-analysis.md)

- **Uniform DST shifts on RAW are invisible** — `ts` can't fire (modify==digitized), and
  same-odid date variance is nil; needs the shot-level sibling link or import-populated
  `xmp_history_count`.
- **MOV-family sentinel hash** — handled by R1-video via make/model, but no visual dedup/lineage.
- **Multi-parent / panorama lineage** — the schema is single-parent (`parent_id @ManyToOne`);
  a composite ORIGINAL is linked to only one of its N sources. Deferred pending a
  `version_parents` many-to-many.
- **Multi-image containers (burst-in-one-file)** — the schema supports it (multiple
  `media_image` rows per version), but the current classifier assumes one MAIN image per
  version. When multi-image support arrives, the R2 cluster grouping and V7 evidence codes
  will need extending.
