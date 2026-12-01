---
id: "004"
status: in_progress
depends_on: ["001"]
blockers: []
---

# 004 — The active workout survives an app kill and shows a notification

## Outcome

A running workout shows an ongoing notification with the elapsed time. If
Android kills the app or the phone reboots, opening the app lands back in the
same workout with every set intact.

## Scope

Foreground service, the notification's running and nothing-added states, the
notification permission prompt, and restoring the active workout on launch. The
rest countdown in the notification is slice 005.

## Dependencies and decisions

Depends on 001. Decisions D-007, D-024. Sets are already persisted when logged (001);
this slice makes the workout visibly and durably "running". Android 14+ requires
a declared foreground service type; choosing the right one and its permission is
part of this slice, and the choice and reason go in the decision log. On Android
13+ the notification needs the `POST_NOTIFICATIONS` runtime permission; the
workout must still work if it is denied.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `toAWRHGvVU`: Notification text: running ("Workout 42:18" / "Bench Press, 3
  sets") and nothing added yet
- `suyObbMWuv`: Home with a workout in progress
- `NUQeDEufEq`: Back arrow leaves the workout screen while it keeps running

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. A foreground service started with the workout and stopped when it ends,
   owning the ongoing notification. Per D-024 the elapsed time is in the
   title text as drawn ("Workout 42:18"), rewritten once a second while the
   screen is on and refreshed when it comes back on; the system chronometer
   is not used.
1. Notification content from the frame; tapping it opens the active workout.
1. Ask for the notification permission the first time a workout starts, with a
   one-line rationale; denial is remembered and not re-asked every time.
1. On launch, if a workout has no end time, restore the service and route to
   Home in its in-progress state.
1. Restart the service after device reboot if a workout is still open.

## Acceptance criteria

- [ ] Start a workout, log sets, force-stop the process from the emulator shell,
      relaunch: the workout is still running with the same sets and the correct
      start time.
- [ ] The notification shows the elapsed time and current movement, and tapping
      it opens the workout.
- [ ] With the notification permission denied, logging and stopping still work.
- [ ] Stopping the workout removes the notification.
- [ ] The foreground service type is declared and the app runs on API 26 and on
      the newest emulator image without a crash at service start.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames. Process death is tested on the
emulator with `adb shell am kill` and `am force-stop`. Behavior on Alex's
GrapheneOS phone (battery restrictions, notification with the screen off) is his
to check and is reported as unverified until he does. The API 26 check
needs an API 26 system image in the dev shell; add it in this slice.

## Results

Not started.
