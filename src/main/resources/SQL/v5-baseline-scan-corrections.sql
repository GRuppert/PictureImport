-- =====================================================================
-- V5 — Baseline-scan corrections
-- Mirror of: src/main/resources/db/changelog/v5-baseline-scan-corrections.xml
--
-- Target: an EXISTING MySQL database already populated by a baseline scan
--         (the production library DB on the other PC). Manual-application
--         mirror of the Liquibase changeset — same effect, run by hand.
--
-- Before running:
--   1. BACK UP: mysqldump -u <user> -p <schema> > backup_pre_v5.sql
--   2. USE pictureorganizer;   (or devpictureorganizer for dev)
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. media_file_version -- index the per-file filehash lookup
--
--    getMediafileVersionByFileHash runs once per scanned file. Without an
--    index this is a full table scan whose cost grows with row count, so
--    the scan slows as the library grows. Mirrors @Index(idx_mfv_filehash)
--    on the MediaFileVersion entity.
--
--    NOT re-runnable: CREATE INDEX errors if the index already exists.
--    Pre-check (skip section 1 if this returns a row):
--      SHOW INDEX FROM media_file_version WHERE Key_name = 'idx_mfv_filehash';
-- ---------------------------------------------------------------------
CREATE INDEX `idx_mfv_filehash` ON `media_file_version` (`filehash`);

-- ---------------------------------------------------------------------
-- 2. media_file_version -- lift the false STRIPPED flag on RAW rows
--
--    RAW is read-only; its exifHash is never computed, so the STRIPPED
--    rule is now JPG-only (MediaFileVersionService.invalidReasonFor).
--    RAW media/full hashes were always correct -> DB-only fix, no rescan.
--    Idempotent (re-run matches 0 rows); touches only RAW rows whose sole
--    reason is STRIPPED, leaving real TRUNCATED/DAMAGED RAW untouched.
-- ---------------------------------------------------------------------
UPDATE `media_file_version`
SET `invalid` = 0,
    `invalid_reason` = NULL
WHERE `file_type` = 'RAW'
  AND `invalid_reason` = 'STRIPPED';

-- Post-checks (expect 0 rows each):
--   SELECT COUNT(*) FROM media_file_version
--   WHERE file_type = 'RAW' AND invalid_reason = 'STRIPPED';
--   SHOW INDEX FROM media_file_version WHERE Key_name = 'idx_mfv_filehash';  -- expect 1 row

-- =====================================================================
-- Rollback (undo) -- run only to revert:
--   DROP INDEX `idx_mfv_filehash` ON `media_file_version`;
--   -- (the RAW STRIPPED data fix is intentionally not reversed)
-- =====================================================================
