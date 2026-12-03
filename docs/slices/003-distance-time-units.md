---
id: "003"
status: done
depends_on: ["002"]
blockers: []
---

# 003 — Log distance and timed movements, and choose units

## Outcome

Alex can log a run or sled push by distance with an optional time, a plank by
time, and a "down and back" set with nothing filled in. Settings let him switch
lb/kg and mi/km. While logging, each movement shows what he did last time.

## Scope

Adds the distance and time set shapes, blank "done" sets, the Settings screen
with the two unit choices, unit conversion everywhere weights and distances
are shown or entered, and the "Last time" line on the open movement card
(moved here from 008 by D-027). The distance scale column already exists in
schema version 1, so this slice adds no migration. The other Settings rows arrive with their slices (rest
005, export and restore 010, import 011).

## Dependencies and decisions

Depends on 002. Decisions D-003, D-004, D-020, D-023, D-025, D-027, D-030.
Added on 2026-12-02 (D-030): the picker's `Create "<name>"` row whenever no
movement has exactly the typed name; it lands with this slice's fix pass. Canonical units are integer
grams, millimeters, and seconds. Each distance movement has a long or short scale
(mi/km or ft/m); the frames draw only mi, so the tappable unit in the distance
field is not drawn: keep the field as designed and make its unit label the
tap target, with a ripple and a content description. Time entry fills digits from the right (typing 1, 4,
5 gives 1:45); the handoff notes Alex did not object to this but did not
explicitly choose it.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `kphmOL4KHn`: Distance movement, blank fields, "Log set N as done", logged
  Done sets
- `KQoJUnfpZA`: Distance movement with numbers, time blank
- `y4V5giP_aN`: Timed movement, single Time field
- `RQ34pIKr8v`: Settings (unit rows and version only in this slice)
- `FWX0o6_2la`: Home, now with the settings gear
- `NUQeDEufEq`, `kphmOL4KHn`, `KQoJUnfpZA`: "Last time" line for each kind

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. A units module converting between canonical and display units, with rounding
   rules covered by tests (225 lb survives a round trip; identical entries store
   identical grams).
1. DataStore-backed settings for weight unit and distance unit; every screen
   that exists when this slice lands reads them, including body weight if
   slice 009 is already in.
1. Set entry variants chosen by the movement's kind: distance with optional
   time, and time only. Both fields may be blank, in which case the button reads
   "Log set N as done" and the row shows Done.
1. SetRow variants for distance, time, and done, in the active workout, summary,
   history, and workout detail.
1. Settings screen reached from the gear on Home, with SegmentedChoice for each
   unit.
1. "Last time, <date>: <sets>" on the open movement card in the active workout,
   from the most recent earlier workout containing that movement, in each
   kind's format as drawn.

## Acceptance criteria

- [ ] A distance set can be logged with distance only, distance and time, time
      only, or neither; each displays as in the frames.
- [ ] Tapping the unit on a distance field switches the movement between long
      and short; the choice persists, and the movement's existing sets
      redisplay in the new unit without changing stored values.
- [ ] 40 ft entered and redisplayed reads 40 ft, and 1 mi reads 1.0 mi
      (D-025).
- [ ] A timed set accepts 1:45 typed as 1, 4, 5 and stores 105 seconds.
- [ ] Switching lb to kg changes every displayed weight and the entry unit
      without changing stored values; switching back shows the original numbers
      exactly.
- [ ] A weight × reps set still requires reps; weight may be blank (D-003).
- [ ] Unit conversion and time parsing have unit tests including boundary
      values.
- [ ] "Last time" shows the previous session's sets, and nothing for a movement
      never logged before.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames.

## Results

Done 2026-12-03, merged to `master` as nine signed commits, `62e3234` ("Keep
lint independent of new upstream releases") through `9198318` ("Keep the open
movement's fields out of the workout view model"). Implementer Claude Opus 5.5
(several agents, across the 2026-12-02 agent drop), reviewer Codex
gpt-6.2-sol, three review rounds plus two authorized fix passes; independent
final review and re-check by Claude Fable 5.2. Evidence is in the PM's
git-ignored `.pm/evidence/003/`.

Acceptance criteria, all met, checked by the final reviewer with values read
back from the database:

- Distance sets with distance only, distance and time, time only, or neither
  ("Log set N as done", shown Done, counted), displayed as in the frames.
- Tapping the distance unit switches the movement between long and short; it
  persists and redisplays history without changing stored values. The unit
  sits beside a blank field's dash so there is something to tap (D-023 note).
- 40 ft reads 40 ft and 1 mi reads 1.0 mi (D-025).
- A timed set typed 1, 4, 5 reads 1:45 and stores 105 seconds.
- Switching lb/kg and mi/km changes every displayed value and the entry unit
  without changing stored values; switching back shows the original numbers.
  The entry field and the rows always read the same setting, including when
  Settings is left before the setting is written.
- Weight × reps still requires reps; weight may be blank.
- Unit conversion and time parsing are unit tested with boundary values.
- Format, lint, maintainability, history: every commit passes `check` (up to
  159 JVM tests); one full `connectedCheck` at the head passed 62 of 62 in a
  single run; the final reviewer passed readability.

Also here: the "Last time" line (moved from 008), Settings behind the Home gear
with the two unit rows and Version, the picker's `Create "<name>"` row (D-030),
a guard against a corrupt settings file, lint checks that look up versions
online disabled (Kotlin 2.5.0's release had broken `check`), and device tests
that wait on conditions with room for a slow emulator.

Notes: a movement named with no letters or digits is found by exact name; a
long distance switched to feet can exceed the feet field's five digits (logging
it untouched stores the right value; retyping is refused). One device test,
`twoSystemBackPressesFromPickerStayInTheWorkout`, failed once and could not be
reproduced in 15 forced orderings; watch it. Emulator runs hide system error
dialogs; a crash still fails its test, so grep logcat for `ANR in` on device
runs.

Not checked: CI (fails on runner disk space until slice 012), API 26, and the
phone items in the [index](README.md).
