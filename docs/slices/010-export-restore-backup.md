---
id: "010"
status: in_progress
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

Not started.
