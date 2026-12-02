---
id: "004"
status: done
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

Done 2026-12-02, merged to `master` as six signed commits, `853ab48` ("Add an
API 26 emulator to the dev shell") through `0be4081` ("Fail the instrumented
test run when it executes no tests"). Implementer Maple inkling-2-small for
three rounds, then Claude Opus 5.5 for the fix pass, the rebase onto slice 002,
and the tooling fix; reviewer Codex gpt-6.2-sol; independent final review and
re-check by Claude Fable 5.2. Evidence is in the PM's git-ignored
`.pm/evidence/004/`.

Foreground service type: `specialUse`, recorded as D-029.

Acceptance criteria, all met:

- Force-stop and relaunch keep the workout, its sets, and its start time:
  checked by hand on API 35 and API 26 by the final reviewer (force-stop, a
  real SIGKILL with a new PID, and a reboot), with the database rows unchanged.
- The notification shows elapsed time and the current movement as in D-024,
  updates only while the screen is on, and a tap opens the workout without
  stacking a second activity: `dumpsys notification`, shade screenshots,
  `WorkoutNotificationTest`, `NotificationTapTest`.
- Logging and stopping work with the permission denied: instrumented denial
  and no-repeat tests; the system "Don't allow" path walked by hand in the
  earlier rounds.
- Stop removes the notification: by hand on both images.
- Service type declared; no crash at service start on API 26 and API 35; boot
  start works on API 35.
- Format, lint, maintainability, history: every commit passes `check`; 38
  instrumented tests pass on API 35 (counted from the result XML); the final
  reviewer passed readability.

Tooling changed here: slice 002's private adb server port made Gradle's test
worker miss the emulator, so `connectedCheck` could pass while running nothing.
The dev shell is back on the shared adb server, the emulator keeps its fixed
console port 5556, `scripts/emulator.sh stop` stops only our emulator, and the
new `checkConnectedTestsRan` task fails a device run that executed no tests.

Carried to slice 005: a delayed Stop of one workout can consume the next
workout's service start (narrow timing; the notification can go missing, no
data is lost), and a `NotificationGateTest` that ignores its latch results.
Noted for slice 006: a double tap on Stop on API 26 dismisses the dialog.

Not checked: CI, the full instrumented suite on API 26 after the rebase, and
the phone items in the [index](README.md).
