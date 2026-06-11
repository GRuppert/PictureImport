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
