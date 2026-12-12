# Damn You, 15s

A small Android app for logging lifting sessions as they happen: start a workout,
add movements from a big built-in list, punch in sets, stop. Everything else in
the app exists to look back at that log.

Status: design direction accepted through the 2026-12-01 interview and design
review; the choices are in [decisions.md](decisions.md). Alex approved the
slice plan on 2026-12-01 with the changes in D-024 to D-027, and
implementation is under way; [slices/README.md](slices/README.md) has the
current state.

## The problem

StrengthLog does the job but carries programs, demonstrations, social features,
and upsells that get in the way of the one thing Alex uses it for. He doesn't
plan workouts ahead of time. He walks in, picks a movement, lifts, writes down
what happened, and picks the next one.

## What using it looks like

Alex opens the app and hits **Start**. A workout begins and a notification
appears with a running clock.

He taps **Add movement** and types "bench". His recent movements are listed
first, so Bench Press is the top hit. The movement card shows what he did last
time (225 × 5, 225 × 5, 225 × 4). He enters 225 and 5 and logs the set. A rest
countdown starts at his default of 2:00. He logs two more sets; the third is
225 × 6, which beats his best at that weight, and the set gets a PR marker.

He adds a 400 m sled push (distance), then a plank (time), each with the input
that fits it. He jots a note on the workout, hits **Stop**, and gets a short
summary with the PRs he hit.

Later he opens History, scrolls to last month, and fixes a set he fat-fingered.
He opens Bench Press from the movement list and sees a chart of his top set over
time, his current records, and every past session. On Monday mornings he adds
his body weight and glances at that chart too.

Day one, he imports his StrengthLog export so none of that history starts empty.

## Goals and boundaries

The app is a logbook: fast entry during a workout, honest history afterward. It
is dark mode only, works entirely offline, has no account, and makes no network
requests. Its notifications are posted locally by the app, so they need neither
Play services nor a push relay such as ntfy.

It leaves out programs and planned workouts, templates, exercise instructions
and images, warm-up flags, RPE, body measurements other than weight, and
logging a forgotten workout after the fact. These were each considered in the
interview and cut; they can come back as later slices if the gap hurts.
Supersets were cut then too and came back, with drop sets, in D-037.

## The approach

### Stack

Native Kotlin with Jetpack Compose (Material 3, one dark theme) and Room over
SQLite, in a single-activity app with Navigation Compose. Settings live in
DataStore. JSON handling uses kotlinx.serialization. Dependencies are wired by
hand through a small app container; the app is too small to earn Hilt. Charts
are two simple line charts, which I'd draw on a Compose `Canvas` rather than
pull in a charting library.

The package ID is `io.github.w3irdrobot.damnyou15s` (D-019). `minSdk` 26
(Android 8.0), compiled and targeted at the current stable SDK.

The repo pins its toolchain with a Nix flake dev shell (JDK and Android SDK) and
the Gradle wrapper with distribution checksum verification, so the build server
and CI use the same versions.

### Data model

```text
Movement         id, name, kind, distanceScale?, builtinId?, isCustom
Workout          id, startedAt, endedAt?, note?
WorkoutMovement  id, workoutId, movementId, position, note?, supersetGroup?
SetEntry         id, workoutMovementId, position, loggedAt,
                 weightGrams?, reps?, distanceMm?, durationSeconds?, type
BodyWeight       id, measuredAt, weightGrams
```

Slice 001 creates all five tables as Room schema version 1 (D-027). Version 2
adds `supersetGroup` and `type` (D-037), with a migration from version 1.

A workout with a null `endedAt` is the active one, and there is at most one.
Every set is written to the database the moment it is logged, so killing the
app loses nothing; reopening it lands back in the active workout.

Each movement has a `kind` that decides which inputs a set shows:

| Kind | Inputs | Examples |
| --- | --- | --- |
| weight × reps | weight (optional), reps | bench press; pull-ups with weight left blank |
| distance | distance, optional time | run, row, sled push |
| time | duration | plank, dead hang |

A set with no weight is a bodyweight set. There is no separate bodyweight kind.

A set also has a type, normal or drop (D-037). A drop is a weight × reps set
done right after the one before it at a lighter weight. It is its own numbered
set, counts in totals, and competes for records like any other; set lines
write it after an arrow, as in `225 × 8 → 185 × 6 → 135 × 9`.

Movements in a workout can be linked into a superset (D-037). Members share a
`supersetGroup` number and sit next to each other; two or more neighbors with
the same number are a superset, and that is worked out when needed, not
stored.

Distance and time are optional on a set. Alex does walking lunges "down the
floor and back" and neither knows nor cares what the distance is; he still
wants the set counted. A distance or timed set logged with nothing filled in is
shown as done, counts as a set in the workout and in history, and stays out of
records and the progression chart. What "one length" means can go in the
movement's note (D-020).

Values are stored in canonical integer units (grams, millimeters, seconds) and
converted for display using one global lb/kg setting and one mi/km setting.
Each distance movement also has a scale, long or short: long shows mi or km,
short shows ft or m, following the same setting. Tapping the unit in the
distance field switches it, and the movement remembers the choice, so a run
stays in miles and a sled push stays in feet (D-023).
Integer grams round-trip cleanly to 0.01 lb, and identical entries produce
identical stored values, which the rep-record comparison relies on. Numbers,
durations, and dates are formatted as the frames show them (D-025).

### Movement list

The APK bundles the exercise list from
[free-exercise-db](https://github.com/yuhonas/free-exercise-db), which is
released under the Unlicense. The README advertises "800+ exercises"; the exact
count is unverified. Only the id, name, and category are used. Images and
instructions are not shipped.

The dataset has no field saying how an exercise is measured. The import into the
app's seed data maps `category: cardio` to the distance kind and everything else
to weight × reps, with a short hand-maintained override list for holds such as
planks. A movement's kind can be changed by the user until it has logged sets.
Custom movements can be added with a name and a kind; the StrengthLog import
uses the same path for names it cannot match. A custom movement can be renamed
from its page; built-in names stay fixed (D-036).

The picker is a search box over the list with recently and frequently used
movements first.

### Records

Records are computed from the set history when needed, not stored, so editing
or deleting a set can never leave a stale record behind.

A weight × reps set is a PR when no earlier set of that movement matched or
beat it on both weight and reps. A new heaviest weight always qualifies, and so
does more reps than ever before at that weight or anything heavier. A light
weight Alex has simply never loaded before does not (D-018). For distance
movements the record is the longest distance; for timed movements, the longest
duration.

Markers stay hidden during a movement's first-ever session, where every set
would otherwise be a record.

PR markers appear on the set as it is logged, in the stop-workout summary, and
in history. The movement's page shows only its single heaviest or longest
record, with no markers in its session list (D-022, D-026).

### Active workout, notification, and rest timer

While a workout is active the app runs a foreground service that owns an
ongoing notification showing elapsed time in its title, rewritten once a second
while the screen is on (D-024); tapping it returns to the workout.
The workout stays open until Stop is pressed, and its end time can be edited
afterward for the days Stop gets forgotten.

Logging a set starts a rest countdown from one default duration in settings,
with +30 s, −30 s, and skip. When it reaches zero the phone vibrates, the
ongoing notification updates, and a local high-importance heads-up alert fires
once (D-035), including with the screen off. While the app is open and the phone
is unlocked, the screen stays awake (D-035).

In a superset the rest waits for the round (D-037). Logging a set on any
member but the last starts no rest, ends one that is running, and opens the
next member's card. Logging the last member starts the rest and opens the
first.

A timed set has a countdown beside its Time field, like the Clock app's timer
(D-036). It counts down from the field's value, can be paused, and Done before
zero fills in the time held. At zero the phone plays its alarm sound and
vibrates until Silence, logging the set, or a minute passes, with the screen off
too. Starting it ends any running rest.

### History, progression, and body weight

History is a reverse-chronological list of workouts. A workout opens to its
movements, sets, notes, and PR markers. Any set, movement, or workout can be
edited or deleted, from the active workout or from history.

A movement's page shows a line chart of the top set per session, the current
records, and the list of past sessions with their sets.

Body weight is a list of dated entries with a line chart, with add, edit, and
delete.

### Import, export, and backup

**StrengthLog import.** StrengthLog produces two CSV files, one for workouts
and one for body measurements; their format is documented in
[specs/strengthlog-export.md](specs/strengthlog-export.md). A settings screen
opens the system file picker for either file, parses it, and shows a preview:
workouts and sets found, body weight entries found, and movement names it could not match to the built-in list. Confirming creates
custom movements for unmatched names and writes the data.

The workouts file has one row per set and no IDs, so the importer rebuilds the
structure. The mapping, agreed 2026-12-01:

- A workout is a distinct `(workout, start, end)` tuple. Re-running an import
  skips workouts whose start and end already exist.
- Within a workout, all sets of one exercise become one movement entry, ordered
  by first appearance, with sets in file order. Superset, round, and EMOM
  markers are dropped, so interleaved exercises are regrouped.
- The row's populated fields decide the set: `weight` and `reps` is a weighted
  set; `bodyweight` and `reps` is a bodyweight set whose weight is
  `extraWeight` when that is above zero; `time` alone is a timed set;
  `distanceFT` or `distanceMI` is a distance set with `time` as its duration.
  A weight of zero imports as no weight. The `bodyweight` snapshot on a set is
  ignored.
- A zero distance or zero time imports as a blank value, so the set is kept.
  The real export has 16 sets that end up with no numbers at all (D-020), and
  `Walking` rows that have a time and no distance.
- A custom movement's kind comes from the shape of its sets.
- Warm-up sets import as ordinary sets (D-002). The workout title goes into the
  workout note, since workouts here have no name. `form`, `sleep`, `stress`,
  both `calories` columns, `max`, `fail`, and comments are dropped.
- The workouts file states no weight unit, so the import screen asks, defaulting
  to the app's setting.

From the measurements file only `bodyweight` rows are imported, using each
row's own unit; a timestamp that already exists is skipped.

The parser is tested against the synthetic samples in the spec. Alex's real
files have not been through it, so the first real import is the actual test.

**JSON export and restore.** One button writes the whole database to a single
versioned JSON file through the system file picker; another restores from it.
Files from earlier format versions still restore (D-037).

**System backup.** The manifest opts in to Android backup and device transfer
for the database and settings. GrapheneOS's Seedvault uses the same mechanism,
so this should cover Alex's phone the way it covers Aegis. This is unverified
until a real backup and restore is tried on his device; the JSON export is the
fallback that is known to work.

### Build, verification, and releases

Unit tests cover the record rules, unit conversion, the importers, and the
export round trip. Room and Compose UI tests run on the JVM through
Robolectric. The build server can also run an accelerated Android emulator:
on 2026-12-01 an API 35 image from nixpkgs' `androidenv` booted headless in
27 seconds and answered `adb`. The dev shell provides that emulator, and slices
use it for instrumented tests, screenshots, and checking notifications and the
rest timer. Vibration, the rest timer on real hardware with the screen off, and
system backup are checked by Alex sideloading the APK and are reported as
unverified until he does.

The repo is `w3irdrobot/damnyou15s` on GitHub under the MIT license. Alex
created it on 2026-12-01, and it stays private until the app is in good shape
(D-019). CI builds, lints, and tests
every push. Pushing a `v*` tag builds a release APK signed with a keystore held
in repository secrets and attaches it, with a SHA-256 checksum, to a GitHub
Release that Obtainium can track. Alex generates the keystore and sets the
secrets himself.

### UI design

The UI was designed in Doop by a separate agent working with Alex from
[design-brief.md](design-brief.md). Alex approved all 42 frames on 2026-12-01.
[specs/ui-handoff.md](specs/ui-handoff.md) indexes them and lists the tokens,
components, and departures from stock Material 3; the frames themselves are the
spec for layout and copy.

The shape of it: four top-level tabs (Workout, History, Movements, Body) with
Settings behind a gear on Home. The active workout is a focused screen without
the tab bar; leaving it keeps the workout running. Colors are Alex's Kestrel
palette, with orange reserved for the one main action on a screen and sand for
PR markers. Numbers are set large in Barlow Condensed (D-022).

## Tradeoffs

Native Kotlin rules out an iOS version without a rewrite. Alex has no iOS plans
and wanted to avoid cross-platform frameworks (D-001).

Computing records on demand costs a query per movement instead of a lookup.
At the scale of one person's training log that is negligible, and it removes a
whole class of stale-record bugs.

A hand-drawn chart means no pinch-zoom or tooltips for free. Two line charts
don't need them yet.

Guessing a movement's kind from the dataset's category will be wrong for some
entries. Letting the user change the kind before the first set is logged is the
escape hatch.

## Open questions

- **Log as drop can sit under the number keypad (D-037).** With the keypad
  open, only Log set is scrolled into view, so Log as drop is clipped or
  hidden once the card has a few sets or a Last time line. Alex dismisses the
  keypad first. The fix is to bring both buttons into view together, with an
  emulator test that Log as drop is fully visible with the keypad open.
  Recorded as a known gap at the 2026-12-12 final review.
- **Undo after a re-add leaves plain cards (D-037).** Removing a superset
  member, re-adding it with Add movement, and then tapping Undo brings back
  its sets and position but not its superset group. Undo right after the
  removal does restore the superset. Add superset movement relinks it in
  one step.
- **An unused repository overload.** `WorkoutRepository.createMovement(workoutId,
  name, kind)` has no caller in the app now that the picker creates a
  movement and then adds it; only tests use it.
- **A flaky superset unit test.**
  `ActiveWorkoutViewModelTest.loggingADropOnAMemberThatIsNotLastStartsNoRestAndOpensTheNextMember`
  timed out once in CI on a commit that passed on another run. A sibling
  test raced the view model's startup fill of the last card the same way and
  was fixed by waiting for that fill first.

## Supporting documents

- [decisions.md](decisions.md)
- [design-brief.md](design-brief.md), the brief for the Doop designer
- [specs/ui-handoff.md](specs/ui-handoff.md), the approved UI and its tokens
- [specs/strengthlog-export.md](specs/strengthlog-export.md), the import format
- [slices/README.md](slices/README.md), the slice sequence
