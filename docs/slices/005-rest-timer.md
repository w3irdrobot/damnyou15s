---
id: "005"
status: in_progress
depends_on: ["003", "004"]
blockers: []
---

# 005 — Rest timer

## Outcome

Logging a set starts a rest countdown in a bar at the bottom of the workout.
Alex can add or drop 30 seconds or skip it. The phone vibrates when rest is
over, including with the screen off.

## Scope

The rest bar, the countdown surviving the app going to the background, the rest
states and actions in the notification, vibration at zero, and the default rest
duration in Settings.

## Dependencies and decisions

Depends on 004 for the service and notification, and on 003 for the Settings
screen. Carried from slice 004's final review, fix here since this slice
reworks the service: a delayed Stop of one workout can consume the next
workout's foreground-service start (tie teardown to the start it ends, and test
that a new workout's start survives an old workout's late stop), and
`NotificationGateTest` ignores its latch results, so a timed-out handshake can
still pass (make missed deadlines fail). Decisions D-009, D-024. The mechanism that fires at zero with the screen off
(the service's own timer or an exact alarm) is decided here; record the choice.
The notification action buttons were the designer's proposal and were approved
only as part of the whole set; build them as drawn. The Settings sheet for
default rest was not drawn: the handoff describes it as a small bottom sheet
with one NumberField in time format.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `NUQeDEufEq`: Rest bar running: countdown, draining line, −30, +30, Skip
- `CLVgI3-NLv`: Rest bar hidden while the keypad is open
- `toAWRHGvVU`: Notification: rest counting down with actions, and rest over
- `RQ34pIKr8v`: Settings, default rest row

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. Rest state (end timestamp) held by the service and persisted, so it survives
   process death.
1. RestTimerBar composable driven by that state; hidden while the IME is
   visible.
1. Notification rest state with −30 s, +30 s, and Skip actions, and a rest-over
   state, with both clocks in the text as drawn (D-024).
1. At zero: one vibration and the notification update. Logging the next set, or
   Skip, clears the timer; logging a set while one is running restarts it.
1. Default rest setting with its sheet; default 2:00.

## Acceptance criteria

- [ ] Logging a set starts a countdown from the default; +30, −30, and Skip
      behave as labeled, in the app and from the notification.
- [ ] The countdown is correct after the app is backgrounded for longer than the
      rest period and reopened.
- [ ] The bar is hidden while a number field has focus and returns when the
      keypad closes.
- [ ] Changing the default in Settings applies to the next set.
- [ ] Timer arithmetic is unit tested with an injected clock.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames. Vibration and firing at zero
with a real screen off are Alex's to check on his phone; report them as
unverified until he does.

## Results

Not started.
