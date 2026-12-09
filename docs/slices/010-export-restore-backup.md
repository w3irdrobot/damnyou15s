---
id: "010"
status: done
depends_on: ["006", "009"]
blockers: []
---

# 010 — Export, restore, and system backup

## Outcome

Alex can write his whole log to a JSON file, restore it on a new phone, and have
Android's backup pick the app up.

## Scope

JSON export and restore through the system file picker, the restore
confirmation, and the manifest's backup rules.

## Dependencies and decisions

Depends on 006 and 009 so the exported schema covers notes and body weight.
Decisions D-013, D-026. Restore replaces everything, after a confirmation that names the
file and its counts (the designer's proposal, approved with the set). The file
carries a format version. The confirmation's copy names body weight along
with workouts, movements, and settings (D-026). System backup on GrapheneOS (Seedvault) cannot be
verified on the emulator.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `RQ34pIKr8v`: Settings: export and restore rows
- `4jbKxip6Do`: Restore confirmation: "Replace everything?"

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. A versioned, documented JSON format in `docs/specs/backup-format.md` covering
   movements (custom ones and builtin references), workouts, sets, body weight,
   and settings.
1. Export via `ACTION_CREATE_DOCUMENT`; restore via `ACTION_OPEN_DOCUMENT`,
   parsed and validated fully before anything is written, then applied in one
   transaction.
1. Restore confirmation showing the file name and counts.
1. `dataExtractionRules` and `fullBackupContent` including the database and
   DataStore for both cloud backup and device transfer.

## Acceptance criteria

- [ ] Export, wipe app data, restore: every workout, set, note, custom movement,
      body weight entry, and setting is back, verified by a round-trip test
      comparing database contents.
- [ ] A truncated or wrong-version file is rejected with a message and changes
      nothing.
- [ ] A restore that fails midway leaves the existing data untouched.
- [ ] `adb shell bmgr backupnow` and restore of the app succeeds on the
      emulator.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames. A Seedvault backup and restore
on Alex's phone is the real test of system backup and is his to run; report it
as unverified until he does.

## Results

Done 2026-12-09, merged to `master` as six signed commits, "Add a versioned
JSON backup format and transactional restore" through "Clamp a stopped
workout's end to its start" (`b1c354e`). Implementer Maple Ergo, reviewer
Claude Opus 5.5 (one round, PASS). The first final reviewer, Codex
gpt-6.2-sol, found one blocking bug before its provider's content filter
stopped it. The team fixed the bug, and Claude Fable 5.2 finished the final
review: PASS at `b1c354e`. Evidence is in the PM's git-ignored
`.pm/evidence/010/`.

- Export writes the whole log and the settings to one JSON file
  (`docs/specs/backup-format.md`). Restore replaces everything in one Room
  transaction after a "Replace everything?" confirmation. If DataStore can't
  write, the rows and the settings go back as they were.
- Round trip at real size (011's import of the real-size fixture plus edge
  rows: 957 movements, 49 workouts, 1,348 sets) compared every row of all five
  tables and the settings, on the JVM and on an API 35 emulator. The device
  compare used Python on the pulled SQLite file, no app code. The edge rows
  covered unicode notes, null set fields, an empty workout, a movement with
  0 sets, and an unfinished workout, which comes back active with its
  notification.
- Final review bug: a Stop with the clock set back wrote an end before the
  start, and restore then refused the whole file. Stop now clamps the end to
  the start. Restore refuses only structurally broken files (envelope,
  version, settings ranges, ids, foreign keys); any row the app can hold
  round-trips exactly. The team's per-rule list is `FIXPASS.md` in the
  evidence.
- 25 bad files are refused with nothing changed, on the JVM and through the
  Settings reader on the device. The final reviewer also ran 1,379 mutated
  files: each was refused or stored exactly as read.
- An Undo offer from before a restore can't write old rows back (checked on a
  real clock).
- System backup: the manifest covers the database and both DataStore files;
  `bmgr backupnow`, `pm clear`, `bmgr restore` brought them back identical.
- `check` clean: 449 unit tests. API 35 `connectedCheck`: 160 tests,
  0 failures, in one run (from the XML).

Notes, not fixed:
- Process death between the Room commit and the settings write can pair the
  new log with the old settings. Values are stored in canonical units, so
  only the units shown could be wrong.
- A rest from a set that the restore removed can keep counting on the
  restored active workout.
- A hand-edited file whose `format` or `version` is an array or object crashes
  the read instead of showing the message. Nothing is written.
- Integers past 64 bits wrap. Only a hand-edited file can carry them.
- Test fixes:
  - `pendingUndoFromBeforeRestoreCannotWriteOldRowsBack` passes even without
    the barrier.
  - The real-size test sets a distance scale on the wrong id.
  - View-model tests from 008 and 011 sometimes fail with "Dispatchers.Main is
    used concurrently", because they never clear their view models.

Not checked: the system file picker by hand, API 26 and 37, a release (R8)
build, and Seedvault on Alex's phone.
