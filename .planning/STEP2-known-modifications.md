# Step 2 — Known Modifications (human input)

**Source:** owner, 2026-06-20. Domain knowledge **not derivable from the data directly**.
Incomplete but trusted — use it to interpret signals, not as an exhaustive list.

## Definition of ORIGINAL (reaffirmed, = D-09)

An ORIGINAL is the file **byte-identical to how it left the imaging device.** ANY post-capture
edit — including a pure timestamp change — makes the version a **DESCENDENT**. The wrong-time
original is preserved if we still hold it. The list below is **detection clues** for spotting
descendants; it does not loosen this goal.

## General

- **RAW files are mainly untouched** — so RAW is a strong ORIGINAL prior. But a RAW that shows
  any of the modifications below is still a DESCENDENT.

## Known kinds of modification seen in this library

1. **Time shifts** ⇒ **DESCENDENT** (timestamp changed = no longer the device file)
   - **DST correction** — whole-hour offset between capture and write/modify time.
   - **Minute-level shift** — deliberate, to sync clocks across different cameras in post.
   - The shift is *valuable information*, not noise: it is stored in `image.date_corrected`
     (and will be captured in the future XMP structure). So: record the corrected time, AND
     classify the version DESCENDENT.

2. **Metadata-only edits** — title, description, rating added. No pixel change; mediaHash
   should be stable, file bytes change.

3. **Image rotation**
   - Re-encoded rotation produces a **new mediaHash** (pixels moved) → fragments the shot
     into separate `odid`s (see the rotation caveat in the plan).
   - **Orientation-flag flip** can be a **single-byte change** to the whole file → same pixels,
     new filehash, mediaHash effectively unchanged.

4. **Real pixel editing** — contrast, brightness, white balance, etc. Genuine descendant.

5. **Image compositions** — panoramas built with stitching software (e.g. Hugin). Output is a
   **new ORIGINAL** in its own right (no single device file produced it), whose **parents are
   multiple source frames**.

## Multi-parent originals (panorama / composite) — open structural gap

The schema models lineage as **single-parent**: `media_file_version.parent_id` and
`image.parent_id` are both `@ManyToOne` (one parent). A panorama has *N* source-frame parents,
which today's columns cannot represent. This is **not yet captured** in the planning docs
(only Hugin's presence in the EDITOR list is). Options to resolve later:
- classify the composite as ORIGINAL (it is one) and leave `parent_id` NULL, recording the
  multi-source fact elsewhere (evidence note / future XMP / a join table), OR
- add a `version_parents` link table for the rare N:1 cases.
Decision deferred — flagged here so it isn't lost.

## How this maps to classification

- RAW + camera make/model + no modification clue ⇒ ORIGINAL, high confidence.
- Whole-hour / minute time shift ⇒ **DESCENDENT**; store the offset in `date_corrected`.
- Metadata-only / orientation-flag edits ⇒ same pixels, new byte-version ⇒ **DESCENDENT**
  (low severity — the image content equals the original's, but it is not the device file).
  The orientation-flag flip is called out only because it is a single-byte change and easy
  to miss, not because it is exempt.
- Contrast/brightness/WB edits ⇒ **DESCENDENT** (real pixel edit).
- Panorama / stitched composite ⇒ a **new ORIGINAL with multiple parents** (no single
  device file produced it). See the multi-parent note below.
