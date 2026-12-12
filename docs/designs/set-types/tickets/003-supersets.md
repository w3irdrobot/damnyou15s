---
id: "003"
status: planned
depends_on: ["002"]
blockers: []
os: linux
workload: heavy
---

# 003 — Link movements into a superset that switches cards and rests once a round

## Outcome

Alex can add a movement to another as a superset from the card's menu. The
cards sit together under a "Superset" label, logging a set moves him to the
next movement by itself, and the rest timer waits until the round is done.
History shows the same grouping.

## Scope

The "Supersets" section of [the design](../design.md), its definition of a
superset under "Data", and the superset rows of "What the screens draw".
Frames [`uieEspyywJ`](../../../specs/frames/uieEspyywJ.png) (logging),
[`raip-pYyKg`](../../../specs/frames/raip-pYyKg.png) (menu), and
[`NkuXj2X1uZ`](../../../specs/frames/NkuXj2X1uZ.png) (history detail).

Included:

- One pure function that finds the supersets in a workout's movements: runs
  of two or more neighbors, by position, sharing a non-null `supersetGroup`.
  Drawing and logging both use it.
- **Add superset movement** in the active workout's card menu, through the
  existing picker, for picking and for creating a custom movement.
- **Remove from superset** on a member's menu, in the active workout and in
  history detail.
- The label, rail, and spacing in the active workout and in history detail.
- The logging rule: a member that is not last starts no rest, ends a running
  one, and opens the next member; the last member starts the rest and opens
  the first.

Left out on purpose: reordering movements, linking two cards without the
picker, Add superset movement in history detail (it has no picker), superset
marks on the History list, the stop summary, the movement page, or the
notification, and any change to the StrengthLog importer. The app does not
tidy group numbers: a movement left with a number nobody shares is a normal
movement and keeps the number.

## Dependencies and decisions

Depends on 002, which changes the same screens, view models, and DAO, and on
001 for `WorkoutMovement.supersetGroup`. Decisions: D-037, D-009 and D-033
(the rest timer, whose only writer is the workout service; end a rest through
`RestTimerController.skip`, as the Skip button does), D-030 (the picker's
Create path), D-034 (Undo).

## Implementation plan

Likely files, under
`app/src/main/kotlin/io/github/w3irdrobot/damnyou15s/`:

- `data/` (proposed `Supersets.kt`): the pure function over a workout's
  movements in position order.
- `data/WorkoutDao.kt` and `data/WorkoutRepository.kt`: an
  add-to-superset transaction and a remove-from-superset transaction, as the
  design's "Supersets" section lists them. `addMovement` stays as it is for
  the plain Add movement button.
- `ui/AppNavHost.kt`: `MovementPickerRoute` gains an optional anchor, the
  `WorkoutMovement` id of the card whose menu opened the picker.
- `ui/workout/MovementPickerViewModel.kt`: `pick` and `create` use the
  superset path when the anchor is set. If the anchor's entry no longer
  exists when the pick lands, add the movement the plain way.
- `ui/components/OverflowMenu.kt`: the two menu items on `MovementMenu`, and
  the menu's width.
- `ui/workout/ActiveWorkoutViewModel.kt` and `ActiveWorkoutScreen.kt`: each
  movement's place in a superset in the UI state, the block drawing, and the
  logging rule inside the existing log path, after the set is written.
- `ui/history/WorkoutDetailScreen.kt` and `WorkoutDetailViewModel.kt`: the
  block drawing and Remove from superset.

Steps:

1. Write the superset function and its unit tests.
2. Write the two DAO transactions with tests for positions and group
   numbers.
3. Route the picker through the superset path.
4. Add the menu items.
5. Draw the block in the active workout, then in history detail.
6. Add the logging rule, with view model tests using the existing rest timer
   test doubles.
7. Add an instrumented test class (proposed:
   `app/src/androidTest/kotlin/.../SupersetTest.kt`) that builds a two-way
   superset through the menu and picker, logs a round, and checks the card
   switch and that the rest bar shows only after the second movement.

## Acceptance criteria

- [ ] The superset function, over group numbers in position order: `null,
      1, 1, null` gives one superset of the middle two; `1, null, 1` gives
      none; `1, 1, 2, 2` gives two; `1, 1, 1` gives one of three; a single
      `5` gives none.
- [ ] Add superset movement from a card that is not in a superset, picking
      a movement not in the workout: both entries share a new group number,
      one more than the highest in the workout, or 1 when there is none.
      The new entry sits at the card's position plus one, later movements
      move down one, and positions run 1 to n with no gap or repeat. The
      workout screen shows the new card open.
- [ ] From either member of an existing superset, the new entry takes that
      superset's number and sits right after its last member.
- [ ] Picking a movement that is already in the workout moves its existing
      entry, with the same id, sets, and note, to sit right after the
      superset's last member. Nothing is duplicated and positions stay 1 to
      n.
- [ ] Picking the card's own movement changes no row.
- [ ] Creating a custom movement from the superset picker links it the same
      way, and a duplicate name still shows the duplicate message and adds
      nothing.
- [ ] The plain Add movement button still appends at the end with no group.
- [ ] The menu reads Add note (or Edit note), Add superset movement, Remove
      from superset, Remove movement on a member, and the same without
      Remove from superset on any other card.
- [ ] Remove from superset clears the member's group and moves it to sit
      right after the last remaining member, with positions 1 to n. On a
      two-member superset both cards then draw as normal cards.
- [ ] Remove movement on a member followed by Undo restores the superset as
      it was: same members, same order.
- [ ] Logging a set on a member that is not last starts no rest, ends a
      rest that was running for this workout so that no rest bar shows and
      no rest-over alert fires later, and opens the next member with its
      fields filled as a tap on it would fill them. Log as drop does the
      same.
- [ ] Logging a set on the last member starts the rest at the default
      length and opens the first member.
- [ ] With three members the order is first, second, third, rest, first.
- [ ] Logging on a movement outside a superset behaves as before this
      ticket: the rest starts and its card stays open.
- [ ] The active workout and history detail draw the label, rail, and
      spacing from the design's table. A movement whose group number no
      neighbor shares draws as a normal card.
- [ ] History detail offers Remove from superset on members and has no Add
      superset movement.
- [ ] The stop summary, the History list, and the movement page show no
      superset marks; their existing tests pass unchanged.
- [ ] Screenshots of the logging state, the open menu, and history detail,
      taken on the API 35 emulator, match frames `uieEspyywJ`, `raip-pYyKg`,
      and `NkuXj2X1uZ` in layout and copy.
- [ ] `nix develop -c ./gradlew check` passes, and one full
      `connectedCheck` passes on the API 35 emulator. Readable to a
      maintainer, one concern per commit.

## Validation plan

- `nix develop -c ./gradlew check` for the function, DAO, picker, and view
  model criteria.
- `nix develop -c scripts/emulator.sh start`, then
  `nix develop -c ./gradlew connectedCheck`, then
  `nix develop -c scripts/emulator.sh stop`. This is the feature's one full
  device run. The last one ran 165 tests in 1 h 7 min, so start it detached
  from any tool timeout and wait on its process. Count the tests from the
  result XML; `checkConnectedTestsRan` fails a run that found none.
- Three tests have timed out on a slow emulator before and passed on a
  rerun: `LogWorkoutTest.aSetWithoutRepsCannotBeLogged`,
  `LogWorkoutTest.movingFocusToRepsWithTheKeypadOpenBringsLogBackIntoView`,
  and `ScreenShiftTest.theBottomBarFadesOutWithTheScreenUnderIt`. A timeout
  in one of those gets one rerun of its class; report both runs. Any other
  failure is a failure.
- Screenshots as AGENTS.md describes, scaled against the 2x frame PNGs.

Only Alex's phone can check the feel of the card switching mid-round and the
upgrade of his real log. Both are reported as unverified.

## Results

Not started.
