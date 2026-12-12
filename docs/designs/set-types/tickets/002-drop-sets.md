---
id: "002"
status: planned
depends_on: ["001"]
blockers: []
os: linux
workload: heavy
---

# 002 — Log a drop set and see it wherever sets are listed

## Outcome

Alex can log a set as a drop with one tap, fix the tag afterward, and see
drops marked on set rows and in every one-line set summary, in the active
workout and in history.

## Scope

The "Drop sets" section of [the design](../design.md) and the drop rows of
its "What the screens draw" table. Frames
[`7jXyhY1BgM`](../../../specs/frames/7jXyhY1BgM.png) (logging a drop),
[`e3WsR8juFS`](../../../specs/frames/e3WsR8juFS.png) (edit sheet), and the
Bench Press card in
[`NkuXj2X1uZ`](../../../specs/frames/NkuXj2X1uZ.png) (a row with both Drop
and PR).

Included:

- **Log as drop** on the open card of a weight × reps movement that already
  has a set in this workout.
- The Drop tag on set rows, everywhere `SetRow` is used.
- ` → ` before a drop in `setsSummary`.
- A **Drop set** switch in the edit sheet for weight × reps sets, from the
  active workout and from history detail.

Unchanged on purpose: records and the progression chart (a drop is a set
like any other; do not edit `records/Records.kt`), set numbering and set
counts, the notification, and the rest timer, which starts after a drop as
after any set. There is no check that a drop is lighter than the set before
it, and the edit sheet's switch is offered on any weight × reps set,
including a movement's first. Supersets are ticket 003; the superset label
and rail that appear in frame `NkuXj2X1uZ` are not part of this ticket.

## Dependencies and decisions

Depends on 001 for `SetEntry.type`. Decisions: D-037, D-018 (the record
rule, unchanged), D-025 (formats follow the frames), D-026 and D-034 (the
double-tap guard on Log).

## Implementation plan

Likely files, under
`app/src/main/kotlin/io/github/w3irdrobot/damnyou15s/`:

- `data/SetValues.kt`, `data/WorkoutDao.kt`, `data/WorkoutRepository.kt`:
  `logSet` takes a type, defaulting to `NORMAL`; `updateSet` writes the type
  with the values.
- `format/Sets.kt`: `setsSummary` picks the separator from the next set's
  type.
- `ui/components/SetRow.kt`: the Drop tag, from `set.type`.
- `ui/workout/ActiveWorkoutViewModel.kt` and `ActiveWorkoutScreen.kt`: the
  button and a `logDrop()` that shares `logSet()`'s path and its one
  in-flight guard.
- `ui/sheets/EditSetSheet.kt`: the switch row; `onSave` carries the type.
  Its callers are the active workout screen and
  `ui/history/WorkoutDetailScreen.kt` with its view model.
- A `Switch` wrapper in `ui/components/` (proposed) with the colors from the
  design's table, if the stock call would otherwise be repeated.

Steps:

1. Thread the type through the DAO, repository, and `SetValues.toEntry`,
   with DAO tests.
2. Change `setsSummary` and extend `SetsTest`.
3. Add the Drop tag to `SetRow`.
4. Add `logDrop()` and the button, with view model tests.
5. Add the switch to the edit sheet and carry the type through both callers.
6. Add an instrumented test class (proposed:
   `app/src/androidTest/kotlin/.../DropSetTest.kt`) that logs a set, logs a
   drop, sees the tag, turns it off in the edit sheet, and sees it gone.

## Acceptance criteria

- [ ] Log as drop is absent on a weight × reps movement with no set in this
      workout, and on distance and timed movements. It is present once a
      weight × reps movement has a set.
- [ ] Log as drop with 185 and 6 in the fields stores one set at the next
      position with type `DROP` and the same numbers Log set would store.
      The fields keep their values, and the rest timer starts, or restarts
      if one was running.
- [ ] Log as drop with Reps empty shows the same field error as Log set and
      stores nothing.
- [ ] A double tap on Log as drop, or Log set followed by Log as drop inside
      the guard window, stores one set.
- [ ] A drop's row shows the Drop tag. A drop that is also a record shows
      Drop to the left of the PR badge, on the PR-tinted row.
- [ ] `setsSummary` over 225 × 8 normal, 185 × 6 drop, 135 × 9 drop,
      225 × 5 normal returns `225 × 8 → 185 × 6 → 135 × 9 · 225 × 5`. A line
      whose first set is a drop starts with no arrow. Bodyweight drops read
      `8 reps → 6 reps`.
- [ ] That arrow shows in the collapsed movement card, the "Last time"
      line, the stop summary's recap, and the movement page's session list,
      asserted through the view models that build them.
- [ ] The edit sheet shows the Drop set switch for a weight × reps set, in
      the active workout and in history detail, set to the stored type.
      Save writes the type and the numbers. Saving with only a number
      changed leaves the type as it was.
- [ ] The edit sheet shows no switch for distance and timed sets, and saving
      one never changes its stored type.
- [ ] Deleting a drop and tapping Undo puts it back as a drop at its old
      position.
- [ ] A record test shows a drop competing like any set: after a history
      whose most reps at 135 or heavier is 8, a 135 × 9 drop is a record.
      `git diff` shows no change to `records/Records.kt`.
- [ ] One normal set and two drops read "3 sets", and the button then reads
      "Log set 4".
- [ ] The values in the design's "What the screens draw" table for the Drop
      tag, Log as drop, the Drop set row, and the Switch are the ones in
      the code.
- [ ] Screenshots of the logging state and the edit sheet, taken on the API
      35 emulator, match frames `7jXyhY1BgM` and `e3WsR8juFS` in layout and
      copy for the parts this ticket adds.
- [ ] `nix develop -c ./gradlew check` passes, and the new instrumented
      class passes on the API 35 emulator with a nonzero test count.
      Readable to a maintainer, one concern per commit.

## Validation plan

- `nix develop -c ./gradlew check` for the DAO, format, record, and view
  model criteria.
- On the API 35 emulator (`nix develop -c scripts/emulator.sh start`), the
  new class and the existing classes for the screens this touches:

```sh
nix develop -c ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=io.github.w3irdrobot.damnyou15s.DropSetTest,io.github.w3irdrobot.damnyou15s.LogWorkoutTest,io.github.w3irdrobot.damnyou15s.EditSetTest,io.github.w3irdrobot.damnyou15s.SetRowTest,io.github.w3irdrobot.damnyou15s.DoubleTapTest
```

  Count the tests from the result XML in
  `app/build/outputs/androidTest-results/connected/debug/`; a run that finds
  no device passes with zero tests. Stop the emulator afterward.
- Screenshots as AGENTS.md describes, scaled against the 2x frame PNGs.

The full `connectedCheck` is left to ticket 003, the last one.

## Results

Not started.
