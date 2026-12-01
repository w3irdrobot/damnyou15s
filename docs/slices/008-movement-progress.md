---
id: "008"
status: planned
depends_on: ["002", "007"]
blockers: []
---

# 008 — See a movement's progression and what was done last time

## Outcome

The Movements tab lists every movement, with the ones Alex has logged first.
Opening one shows a chart of his top set per session, his record, and every past
session. While logging, each movement shows what he did last time.

## Scope

Adds the Movements tab, movement detail for all three kinds and its empty and
nothing-to-chart states, the kind selector for a movement with no sets, the line
chart, and the "Last time" line in the active workout.

## Dependencies and decisions

Depends on 002 for the list and 007 for records. Decision D-003. During design
Alex chose to show only the single heaviest record on a movement's page (longest
for distance and time), not a list of rep records; PR markers on sets still
follow D-018. The chart is drawn on a Compose Canvas: three gridlines, a few
axis labels, the last point marked.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building. The frame is the spec for layout and copy.

- `TlNuC-mmiO`: Movements list: search, Logged with last-done date, All
  movements, + for custom
- `ZZ6JoBCM8U`: Detail, weight × reps: top-set chart, Heaviest record, sessions
- `3Ven16kzNT`: Detail, timed: longest-hold chart, record, sessions
- `Y4A8Aq7Z4u`: Detail, distance with only done sets: nothing-to-chart note and
  sessions
- `GtrMMGZ3Uu`: Detail, never logged: empty text and kind selector
- `NUQeDEufEq`: "Last time" line on the current movement

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. Movements tab in the bottom nav with search, Logged and All sections, and the
   custom movement sheet from 002.
1. A reusable LineChart composable taking dated values; also used by slice 009.
1. Movement detail: chart of the top set per session (heaviest weight; longest
   distance or time), the record line, and the session list with PR tags.
1. Kind selector shown only while the movement has no sets.
1. "Last time, <date>: <sets>" on the open movement card in the active workout,
   from the most recent earlier workout containing it.

## Acceptance criteria

- [ ] The chart plots one point per session and matches the session list beneath
      it.
- [ ] A movement with one session shows a single point without crashing; one
      with only done sets shows the nothing-to-chart note.
- [ ] The kind can be changed before the first set and not after.
- [ ] "Last time" shows the previous session's sets, and nothing for a movement
      never logged before.
- [ ] The session list opens the corresponding workout detail.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames.

## Results

Not started.
