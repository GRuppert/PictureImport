-- =====================================================================
-- V4 — Parsed-EXIF columns for the read-only baseline scan
-- Mirror of: src/main/resources/db/changelog/v4-parsed-exif-columns.xml
-- Design:    .planning/M1-gap-report/PARSED-COLUMNS-PROPOSAL.md
--
-- Target: an EXISTING MySQL 8 database already at the V1-V3 schema
--         (the production library DB on the other PC). Run-once migration
--         (ADD COLUMN is not re-runnable on MySQL 8 -- it errors if the
--         column already exists).
--
-- Before running:
--   1. BACK UP the database:
--        mysqldump -u <user> -p <schema> > backup_pre_v4.sql
--   2. Select the right schema for the environment:
--        prod:  USE pictureorganizer;
--        dev:   USE devpictureorganizer;
--      (or invoke: mysql -u <user> -p <schema> < v4-parsed-exif-columns.sql)
--
-- Sections 1-4 (column adds) are always safe and are all the baseline
-- scan requires. Section 5 (unique-key change) is CONDITIONAL -- read
-- its guard first.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. image -- identity-stable parsed columns
-- ---------------------------------------------------------------------
ALTER TABLE `image`
  ADD COLUMN `camera_serial` varchar(64) DEFAULT NULL AFTER `camera_model`,
  ADD COLUMN `pixel_width`   int         DEFAULT NULL AFTER `camera_serial`,
  ADD COLUMN `pixel_height`  int         DEFAULT NULL AFTER `pixel_width`;

-- ---------------------------------------------------------------------
-- 2. media_image -- per-embedded-image EXIF hash (HashSlots third slot)
-- ---------------------------------------------------------------------
ALTER TABLE `media_image`
  ADD COLUMN `exif_hash` varchar(32) DEFAULT NULL;

-- ---------------------------------------------------------------------
-- 3. media_file_version -- whole-file writer facts (IFD0)
-- ---------------------------------------------------------------------
ALTER TABLE `media_file_version`
  ADD COLUMN `software`            varchar(128) DEFAULT NULL,
  ADD COLUMN `exif_modify_date`    varchar(40)  DEFAULT NULL,
  ADD COLUMN `exif_digitized_date` varchar(40)  DEFAULT NULL,
  ADD COLUMN `xmp_history_count`   int          DEFAULT NULL;

-- ---------------------------------------------------------------------
-- 4. media_file_version -- classification + lineage columns (D-18)
-- ---------------------------------------------------------------------
ALTER TABLE `media_file_version`
  ADD COLUMN `invalid_reason`  varchar(16)   DEFAULT NULL,
  ADD COLUMN `invalid_note`    varchar(2048) DEFAULT NULL,
  ADD COLUMN `parent_evidence` varchar(16)   DEFAULT NULL;

-- ---------------------------------------------------------------------
-- 5. image -- tighten ODID_UNIQUE to (odid, type)   *** CONDITIONAL ***
--
--    Resolves Open Question #2: drops `valid` from the unique key, so
--    there is one Image row per (odid, type) identity.
--
--    Run ONLY if the residue check below returns ZERO rows -- otherwise
--    ADD UNIQUE KEY fails on duplicate (odid, type) pairs left over from
--    the historical hash-repair campaigns (valid=false rows). The column
--    adds in sections 1-4 do NOT depend on this; it can be deferred.
--
--    Residue check (run first, expect 0 rows):
--      SELECT odid, type, COUNT(*) FROM image
--      GROUP BY odid, type HAVING COUNT(*) > 1;
--
--    Confirm the index name first (some installs may differ):
--      SHOW INDEX FROM image WHERE Key_name = 'ODID_UNIQUE';
-- ---------------------------------------------------------------------
ALTER TABLE `image`
  DROP INDEX `ODID_UNIQUE`,
  ADD UNIQUE KEY `ODID_UNIQUE` (`odid`,`type`);

-- =====================================================================
-- Rollback (undo) -- run only to revert this migration:
--
-- ALTER TABLE `image`
--   DROP INDEX `ODID_UNIQUE`,
--   ADD UNIQUE KEY `ODID_UNIQUE` (`odid`,`type`,`valid`);
-- ALTER TABLE `media_file_version`
--   DROP COLUMN `invalid_reason`,
--   DROP COLUMN `invalid_note`,
--   DROP COLUMN `parent_evidence`;
-- ALTER TABLE `media_file_version`
--   DROP COLUMN `software`,
--   DROP COLUMN `exif_modify_date`,
--   DROP COLUMN `exif_digitized_date`,
--   DROP COLUMN `xmp_history_count`;
-- ALTER TABLE `media_image`
--   DROP COLUMN `exif_hash`;
-- ALTER TABLE `image`
--   DROP COLUMN `camera_serial`,
--   DROP COLUMN `pixel_width`,
--   DROP COLUMN `pixel_height`;
-- =====================================================================
