---
id: "008"
status: done
depends_on: ["002", "007"]
blockers: []
---

# 008 — See a movement's progression

## Outcome

The Movements tab lists every movement, with the ones Alex has logged first.
Opening one shows a chart of his top set per session, his record, and every past
session.

## Scope

Adds the Movements tab, movement detail for all three kinds and its empty and
nothing-to-chart states, the kind selector for a movement with no sets, and the
line chart. The "Last time" line moved to slice 003 (D-027).

## Dependencies and decisions

Depends on 002 for the list and 007 for records. Decision D-003. During design
Alex chose to show only the single heaviest record on a movement's page (longest
for distance and time), not a list of rep records; PR markers on sets still
follow D-018, and the session list carries no PR tags (D-026). The chart is drawn on a Compose Canvas: three gridlines, a few
axis labels, the last point marked.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `TlNuC-mmiO`: Movements list: search, Logged with last-done date, All
  movements, + for custom
- `ZZ6JoBCM8U`: Detail, weight × reps: top-set chart, Heaviest record, sessions
- `3Ven16kzNT`: Detail, timed: longest-hold chart, record, sessions
- `Y4A8Aq7Z4u`: Detail, distance with only done sets: nothing-to-chart note and
  sessions
- `GtrMMGZ3Uu`: Detail, never logged: empty text and kind selector
- `_wFZaMT19P`: Create custom movement sheet. Slice 002 left out its hint "You
  can change this until the first set is logged."; add it back here.

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. Movements tab in the bottom nav with search, Logged and All sections, and the
   custom movement sheet from 002.
1. A reusable LineChart composable taking dated values; also used by slice 009.
1. Movement detail: chart of the top set per session (heaviest weight; longest
   distance or time), the record line, and the session list.
1. Kind selector shown only while the movement has no sets.

## Acceptance criteria

- [ ] The chart plots one point per session and matches the session list beneath
      it.
- [ ] A movement with one session shows a single point without crashing; one
      with only done sets shows the nothing-to-chart note.
- [ ] The kind can be changed before the first set and not after.
- [ ] The session list opens the corresponding workout detail.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames.

## Results

Done 2026-12-09, merged to `master` as ten signed commits, "Read a movement's
whole history with its workout dates" through "Date a Logged row by the last
workout that logged a set" (`c62868d`). Implementer Maple GLM 5.3, reviewer
Claude Opus 5.5 (three rounds), then a rebase onto slice 015 with a read-only
integration review. Final review by Codex gpt-6.2-sol: FAIL on one bug, fixed
and re-checked, PASS at `c62868d`. Evidence is in the PM's git-ignored
`.pm/evidence/008/`.

- The Movements tab (search, Logged with its last-done date, All movements,
  "+" to create) and a page per movement for all three kinds: top-set chart
  (one point per session), the single best-set record from slice 007, and a
  session list that opens the workout. The header, the record, and the
  sessions were compared with Room in lb/mi and kg/km.
- The kind selector works only before a movement's first set (Room
  transaction check), and the create sheet's "You can change this until the
  first set is logged." line is back.
- A movement's kind is locked while a pending Undo covers its sets. The lock
  ends with every way an offer ends (Undo after the restore, the ~4 s window,
  a newer offer, `onCleared`). On the emulator, Undo restored `Workout` and
  `SetEntry` rows exactly, and the selector came back after the window.
- Final review bug: a workout where a movement was added with no sets moved
  that movement's Logged date. It now counts only workouts with a set
  (`MovementsViewModelTest.aLaterAddWithoutSetsDoesNotChangeALoggedRowDay`).
- `check` at head: 427 unit tests, 0 failures. API 35 instrumented: no single
  run passed all 157 tests on the loaded machine. In the final reviewer's full
  run, 151 passed, 2 timed out, and 4 lost their test process after the host's
  adb connection closed (no app crash in logcat). All six passed when run
  alone, and every test passed at least once at head.
- `DoubleTapTest.doubleTapOnCreateBelowTheResultsOpensTheSheetAndAddsNothingElse`
  is flaky in the test, not the app: the taps can land on the keyboard's space
  bar. It passed 5/5 at head and 4/5 on `master` in the same session.

Notes, not fixed: a movement whose only sets are in the active workout shows
under Logged with no date until the workout ends; the kind selector is about
2 dp shorter than the frame; long histories get wide y-axis steps from slice
009's chart; Gradle exits 0 when the device run reports fewer tests than
expected, so device counts come from the XML. Not checked: API 26, large
font, the feel on the phone.
