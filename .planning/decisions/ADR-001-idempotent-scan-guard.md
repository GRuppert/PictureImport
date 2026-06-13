# ADR-001 — The (drive, path) + size + mtime guard is the scan's resumability mechanism

**Status:** accepted (2026-06-11)
**Source:** REPORT.md scale-prep rule 5 (Pitfall 10 reassessment, D-31)

## Decision

The idempotent re-scan guard in
`MediaFileInstanceService.readMediaFileInstance` — instance looked up by
`(drive, path)`, re-read only when `size` or `mtime` differ from the persisted
row — is the canonical resumability mechanism for library-wide scans. Future
scan/import code MUST NOT replace it with:

- a literal checkpoint file ("scanned up to here"), or
- a folder-level shortcut ("this folder was already scanned, skip it").

## Rationale

An interrupted or repeated scan resumes correctly for free: already-imported,
untouched files short-circuit on the DB row (fast skip — no hashing, no EXIF
read), while new files (no row) and changed files (size/mtime delta) are picked
up on every walk. A checkpoint or folder-skip optimisation looks faster but
silently drops new-file detection inside "done" folders — exactly the regression
the multi-drive, partially-divergent backup situation cannot tolerate.

The guard also pairs with `MediaFileHash`'s cache key
`(canonicalPath, lastModified, size)`: both layers treat size+mtime as the
change signal, and import deliberately restores original file times after its
rewrites (Phase 4) without breaking either — the size change still triggers
re-reads where content actually changed.

## Consequences

- Walking the whole tree on every scan is the accepted cost; per-file skip is
  one indexed DB lookup.
- Code comment placed directly above the guard
  (`MediaFileInstanceService.readMediaFileInstance`, private overload)
  references this ADR.

## Known limitation — blind to silent bit-rot

The guard re-reads a file only when `size` or `mtime` differ. A corruption that
preserves both — a flipped bit on disk (classic bit-rot), the dominant integrity
risk for a multi-TB library on aging drives — does NOT trip the guard, so the
file is skipped and never re-hashed. Truncation / partial rewrites change
size/mtime and ARE caught; silent bit-rot is not.

Detecting silent bit-rot is therefore a separate, deliberate **force-rehash**
job (re-read every file, recompute `fullHash`, compare against the stored
`MediaFileVersion.filehash`), not something the normal rescan or the folder
watcher provides. `BaselineScan --force` does the re-read; the compare-and-flag
step is the follow-up item recorded under "Verification / bit-rot" in
IMPLEMENTATION-CHECKLIST.md. This is by design: the cheap incremental scan and
the expensive integrity sweep are different operations with different cadences.
