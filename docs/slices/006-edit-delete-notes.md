---
id: "006"
status: in_progress
depends_on: ["003"]
blockers: []
---

# 006 — Edit and delete sets, movements, and workouts; add notes

## Outcome

Alex can fix a mistyped set, swipe a set away, remove a movement, add a note to
a movement or a workout, correct a workout's start and end times, and delete a
workout, during the workout or later from history.

## Scope

Editing and deleting from both the active workout and workout detail, notes, and
time editing. Adding sets or movements to a past workout stays out (D-008,
confirmed during design).

## Dependencies and decisions

Depends on 003 so the edit sheet covers all three set shapes. Decisions D-008,
D-010, D-026. The note columns exist in schema version 1 (D-027), so this slice
adds no migration. Removing a movement offers Undo in a snackbar rather than a
confirmation (D-026). Swipe to delete is left only, with an Undo snackbar and no confirmation;
tapping a set opens the edit sheet. Deleting a workout does confirm.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `xEG77Hb2Lh`: Edit sheet for a set: Delete set, Save
- `9U-_WaC0og`: Swipe left on a set, mid-swipe
- `FEnQTQUdP-`: After swipe delete: sets renumber, Undo snackbar
- `1DXizrjwPU`: Movement overflow menu: Add note, Remove movement
- `dDYnifVdow`: Note sheet, shared by movement and workout notes
- `t3RR_iqdpV`: Workout detail with notes
- `I2QveDfYRI`: Workout menu: edit times, edit note, delete
- `OunOCGvR9A`: Edit start and end time sheet (stock date and time pickers)
- `i_tsWs7avN`: Delete workout confirmation
- `xIJj8ZLQrO`: Stop summary, Add note
- `44mVv0Hn71`: Stop confirmation. On API 26, a double tap on Stop lets the
  second tap land on the dialog's scrim and dismiss it, leaving the workout
  open (found in slice 004's review); fix it here with the other stop flows.
  Slice 001 left out its sentence "You can
  still edit it afterward from History." because editing did not exist yet;
  add it back here.

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. Set edit sheet reusing the entry fields for the movement's kind.
1. Swipe to delete with `SwipeToDismissBox`, end-to-start only; Undo restores
   the set in its original position.
1. Movement menu with note and remove; removing a movement removes its sets,
   with an Undo snackbar that restores the movement, its sets, and its
   position.
1. Note sheet for movement and workout notes, shown where the frames show them.
1. Workout detail menu: edit start and end with validation (end after start, not
   in the future), edit note, delete with confirmation.
1. The same edit and delete actions on sets and movements in workout detail.

## Acceptance criteria

- [ ] Editing a set changes it everywhere it is shown; deleting renumbers the
      remaining sets.
- [ ] Undo after a swipe delete restores the set exactly, including its
      position.
- [ ] Removing a movement or deleting a workout removes its rows from the
      database, verified by a DAO test.
- [ ] An end time before the start time is refused with a message.
- [ ] Notes persist and appear in the active workout, summary, and workout
      detail.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames.

## Results

Not started.
