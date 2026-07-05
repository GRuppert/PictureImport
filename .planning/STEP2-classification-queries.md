# Step 2 — Classification Queries (deterministic, ordered)

**Authoritative SQL for the 4-bin classification as developed/validated 2026-06-20 against
`pictureorganizer_parallel`.** The decision is a **priority cascade**: the WHEN-clauses are
evaluated top-to-bottom and **the order is load-bearing** — do not reorder. This is the exact
logic that produced the file-type × tier breakdown in `STEP2-rule-analysis.md`.

> Scope: the 4 bins only (ORIGINAL/DESCENDENT/INVALID/UNKNOWN). The V7 confidence/evidence
> layer is not yet folded into these queries. Run on `pictureorganizer_parallel`; the prod
> schema is OLD data — do not touch.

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

-- no real mediaHash (placeholder odid buckets)
sentinel := i.odid LIKE 'ZZZZZ%' OR i.odid LIKE 'XXXXX%'

-- device provenance present
has_make := i.camera_make IS NOT NULL AND i.camera_make <> ''

-- video containers (classified format-aware, NOT gated on has_make)
video    := ext IN ('MP4','MOV','MTS','AVI','3GP','MPG','M4V','WMV','MKV','FLV','M2TS','VOB')

-- non-media (owner 2026-06-20: ignore — not part of the photo classification)
nonmedia := ext IN ('GPX','PDF','XLSX','XLS','DOC','DOCX','SFV','NAR','TXT','ZIP')
```

## The cascade (priority order — DO NOT REORDER)

1. `invalid = 1`                              → **INVALID**            (R0)
2. `nonmedia`                                  → **excluded** (leave/skip; owner: ignore)
3. `editor OR ts`                              → **DESCENDENT**         (R1b / R2 evidence)
4. `video AND (NOT sentinel OR has_make)`      → **ORIGINAL**           (R1-video)
5. `sentinel`                                  → **UNKNOWN**            (no visual identity)
6. `has_make`                                  → **ORIGINAL**           (R1)
7. else                                        → **UNKNOWN**            (R4, sticky)

Rationale for the order: INVALID wins over everything (1). Non-media is removed before any photo
rule (2). A positive edit signal demotes before any ORIGINAL claim, so an edited camera file is
never mislabeled ORIGINAL (3 before 4/6). Video bypasses the `has_make` gate (4) **before** the
sentinel guard, because MP4/3GP are real-hash-no-metadata and MOV-family are sentinel-with-make —
both are device originals. Sentinel→UNKNOWN (5) only applies to non-video. `has_make`→ORIGINAL (6)
is the image original rule. Everything left is sticky UNKNOWN (7).

## Canonical classifier — single-pass UPDATE (deterministic, idempotent)

One statement = no ordering ambiguity. Re-runnable. Add the decision-preserving guard
(`AND v.parent_evidence IS NULL OR v.parent_evidence <> 'MANUAL'`) once manual review exists.

```sql
UPDATE media_file_version v
JOIN media_image mi ON mi.media_file_version_id = v.id AND mi.media_type = 'MAIN'
JOIN image i        ON mi.image_id = i.id
LEFT JOIN media_file mf ON v.media_file_id = mf.id
SET v.classification = CASE
    WHEN v.invalid = 1 THEN 'INVALID'
    WHEN UPPER(SUBSTRING_INDEX(mf.original_filename,'.',-1))
         IN ('GPX','PDF','XLSX','XLS','DOC','DOCX','SFV','NAR','TXT','ZIP') THEN v.classification  -- non-media: leave untouched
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

## Validation — breakdown by type (the SELECT mirror of the cascade)

Run this before/after the UPDATE to confirm counts match `STEP2-rule-analysis.md`:

```sql
SELECT ext, COUNT(*) total,
  SUM(tier='ORIGINAL') orig, SUM(tier='DESCENDENT') descend,
  SUM(tier='UNKNOWN') unknown, SUM(tier='INVALID') invalid
FROM (
  SELECT ext,
    CASE
      WHEN inv=1 THEN 'INVALID'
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
```

## Known blind spots baked into this version (see STEP2-rule-analysis.md)

- **Uniform DST shifts on RAW are invisible** — `ts` can't fire (modify==digitized), and same-odid
  date variance is nil; needs the shot-level sibling link or import-populated `xmp_history_count`.
- **MOV-family sentinel hash** — handled by R1-video via make/model, but no visual dedup/lineage.
- **Confidence (V7) not applied here** — these queries assign the 4 bins only.
