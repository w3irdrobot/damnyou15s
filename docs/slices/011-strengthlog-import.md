---
id: "011"
status: done
depends_on: ["002", "003", "009"]
blockers: []
---

# 011 — Import from StrengthLog

## Outcome

Alex picks his StrengthLog workout export, sees what will be imported, confirms,
and his history is in the app. The body measurements export brings in his body
weight the same way.

## Scope

One import screen for either CSV, with detection of which file it is, a preview,
progress, done, and failure states, plus the History empty state's import button
and the Settings row.

## Dependencies and decisions

Depends on 002 (movement matching and custom movements), 003 (all set shapes),
and 009 (body weight). The format is in [specs/strengthlog-
export.md](../specs/strengthlog-export.md) and the mapping is D-021 and D-020,
spelled out in the design's import section. Read both before starting. Note the
header has two `calories` columns, so parse by position. The spec's synthetic
samples are the test fixtures; Alex's real files have never been seen by an
agent.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `ByPQv7hvIK`: Intro and Choose a file
- `v0qWkeHiT6`: Preview, workouts file: counts, already-imported skipped, lb/kg
  question, names becoming custom movements with inferred kind
- `SyOeThxHxi`: Preview, body measurements file
- `q0AOfLOU6r`: In progress
- `pJnUfnsmxe`: Done, with Import another file
- `EXh4fHzZEb`: File can't be read
- `1MwzoVkWNU`: History empty, with the import button and its sentence "If you
  have a StrengthLog export, you can bring your old ones in.", which slice 001
  left out
- `RQ34pIKr8v`: Settings: import row

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. Materialize the spec's two synthetic samples as test fixtures with CRLF line
   endings and no final newline, as the spec describes.
1. A CSV reader handling quoted fields, and a parser per file producing typed
   rows; file type is detected from the header.
1. A pure mapping step from rows to workouts, movement entries, sets, and body
   weight entries following D-021, including name matching against the bundled
   list (case-insensitive, exact after trimming) and kind inference for
   unmatched names. A custom distance movement whose rows came from
   `distanceFT` gets the short scale (D-026).
1. A preview model with counts, already-imported workouts (matched on start and
   end) and body weight entries (matched on timestamp), and the list of new
   custom movements.
1. The screens from the frames; the import itself runs in one transaction off
   the main thread.

## Acceptance criteria

- [ ] Importing the synthetic workouts sample produces 3 workouts with the sets,
      kinds, and notes D-021 specifies, asserted set by set in a test.
- [ ] Superset rows interleaved in the file come out grouped by exercise in
      first-appearance order.
- [ ] Zero distance and zero time import as blank; those sets are kept as done
      sets.
- [ ] Importing the same file twice adds nothing the second time, and the
      preview says so.
- [ ] Only `bodyweight` rows are taken from the measurements sample, with their
      units honored.
- [ ] A file that is neither format, or has the wrong column count, shows the
      failure screen and writes nothing.
- [ ] Choosing kg at the preview stores different gram values than choosing lb.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames. The parser has only ever met
synthetic data. Alex's first real import is the real test; ask him to check the
preview counts against the spec's (47 workouts, 1,339 sets, 11 body weight
entries) before confirming.

## Results

Done 2026-12-06, merged to `master` as two signed commits, `fe16b76` ("Parse
and import StrengthLog exports in one transaction") and `6d90e91` ("Preview
and confirm StrengthLog imports from History and Settings"). Implementer
Codex gpt-6.2-sol, rebase by Claude Opus 5.5; reviewers Claude Opus 5.5 and
Codex gpt-6.2-sol (three rounds plus the rebase review); independent final
review by Claude Fable 5.2 (PASS). Evidence, including the final reviewer's 33
refused and many accepted test files, is in the PM's git-ignored
`.pm/evidence/011/`.

The final reviewer found no input that gets accepted and stored wrong:

- Both synthetic samples, byte for byte, import exactly as D-021 says, checked
  set by set in the database; supersets regroup by exercise in first-appearance
  order; zero distance or time imports as blank done sets.
- Importing the same file twice adds nothing and the preview says so; a newer
  export adds only the new workouts.
- Only `bodyweight` rows come from the measurements file, with units honored.
- Files that are neither format, have the wrong column count, or break the
  spec's rules show the failure screen and write nothing; a failure midway
  writes nothing (one transaction).
- kg at the preview stores different grams than lb.
- A file shaped like the real export (1,339 sets in 47 workouts) previews and
  imports in about 6 seconds each, with the UI responsive.
- Timed rows for a name that is weight × reps in the app (Flutter Kicks) go to
  "Flutter Kicks (timed)" (D-026 addendum).
- `check` passes at both commits; a full `connectedCheck` passed 115 of 115.

Follow-ups moved to slice 013: the failure screen gives no reason (the parser
has one; showing it matters for Alex's one real import), and a picker test on
`master` races the keypad. Frame `v0qWkeHiT6` labels Walking "Time"; the build
follows D-021 (distance with a time). The import screens have no instrumented
test; the final reviewer drove them by hand.

Alex's check on the phone: the first real preview should read 47 workouts,
1,339 sets, and 11 body weight entries before he confirms.
