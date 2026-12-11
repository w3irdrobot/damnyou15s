---
id: "016"
status: in-progress
depends_on: ["005", "008"]
blockers: []
---

# 016 — Rename custom movements, and a countdown for timed sets

## Outcome

Alex can fix the name of a movement he created, and can time a plank or a
hang in the app: Start counts down from the Time field, and at zero the phone
rings like the Clock app's timer until he silences it or logs the set.

## Scope

D-036. Rename lives on the movement page's top bar menu, for custom
movements only. The countdown follows frames `Co5BqqvqPe`, `AC9VW3BUo4`,
`KjG623pjb9`, and `jWtAwaU-kM`; the paused state, which no frame draws,
reuses the counting frame with "Paused" and Resume. No schema change.

## Dependencies and decisions

Builds on the rest timer's service, store, and exact alarm (005, D-033,
D-035) and the movement page (008). Decisions D-020, D-023, D-033, D-035,
D-036.

## Implementation plan

1. `MovementDao.renameCustom` and `WorkoutRepository.renameMovement`, with the
   create path's duplicate check against every other movement.
1. `MovementPageMenu` and `RenameMovementSheet` on the movement page, sharing
   the create sheet's name field.
1. `HoldTimerState`, `HoldTimerMath`, and `HoldTimerStore` in the rest timer's
   file; `HoldTimerController` for the screen's commands.
1. `TimerAlarmScheduler` and `TimerAlarmReceiver` generalized from the rest
   alarm, with a hold alarm and receiver beside the rest's.
1. The service starts, pauses, resumes, stops, and clears holds, rings
   through `HoldRinger` at zero, and posts the `hold_over` alert; the
   notification shows the countdown's states.
1. The open timed card shows Start beside the Time field, then
   `HoldTimerPanel` while a hold counts, is paused, or rings.

## Acceptance criteria

- [ ] Renaming a custom movement changes its name everywhere; another
      movement's name is refused with the duplicate message; built-in
      movements have no Rename.
- [ ] Start counts down from the Time field; it is disabled while the field
      is blank; starting ends a running rest.
- [ ] Pause freezes the countdown and Resume continues it; Done before zero
      puts the time held in the Time field.
- [ ] At zero the phone plays the alarm sound and vibrates until Silence,
      Log set, swiping the alert away, or a minute; with the screen off the
      exact alarm wakes it.
- [ ] The notification shows the frame's text and actions in each state.
- [ ] `check` clean; one `connectedCheck` passing in one run; one concern per
      commit.

## Validation plan

`nix develop -c ./gradlew check`; `connectedCheck` on API 35 counted from the
result XML; the timer and rename screens compared against the frames on the
emulator. The alarm sound, the screen-off alarm, and the vibration need
Alex's phone.

## Results

In progress, 2026-12-11. Released as v0.6.0 so Alex can check the alarm on
his phone; the slice is done once that check passes.

- `check` passes: ktlint, lint, and the unit tests, including the new rename,
  hold store, notification, service, and view model tests.
- `connectedCheck` on API 35 ran all 165 tests in 1 h 7 min. 162 passed,
  including the four new ones (`HoldTimerTest`, `RenameMovementTest`). Three
  timed out: `LogWorkoutTest.aSetWithoutRepsCannotBeLogged`,
  `LogWorkoutTest.movingFocusToRepsWithTheKeypadOpenBringsLogBackIntoView`,
  and `ScreenShiftTest.theBottomBarFadesOutWithTheScreenUnderIt`. A rerun of
  both classes on the final code passed 28 of 28, so the "one run" criterion
  is not met yet.
- Not done: the emulator comparison against the frames, and the alarm sound,
  screen-off alarm, and vibration on Alex's phone.
