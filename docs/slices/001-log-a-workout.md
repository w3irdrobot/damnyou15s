---
id: "001"
status: in_progress
depends_on: []
blockers: []
---

# 001 — Start a workout, log sets, stop, and see it in history

## Outcome

Alex can install the app, hit Start, add a movement from a short hardcoded list,
log weight × reps sets, stop the workout, and find it in History. This is the
walking skeleton: every later slice extends something that already runs.

## Scope

Includes the project scaffold: Nix dev shell, Gradle build with dependency
verification, Room database with the design's whole data model as schema
version 1 (D-027), the theme, the two-tab shell, and CI. Tapping a collapsed
movement card reopens that movement so another set can be logged to it
(D-026).
The movement list is about ten hardcoded movements behind a plain list; the real
picker is slice 002. Sets are weight × reps only. Left for later slices:
surviving process death and the notification (004), the rest timer (005),
editing (006), PR markers (007), the "last time" line (003), the Movements and
Body tabs, and Settings. The bottom nav shows Workout and History; later slices
add their tabs.

## Dependencies and decisions

No dependencies. Design: [DESIGN.md](../DESIGN.md). UI: [specs/ui-
handoff.md](../specs/ui-handoff.md), which lists tokens, components, and the
departures from stock Material 3. Decisions D-001, D-002, D-004, D-007, D-019,
D-025, D-026, D-027.
The package ID is `io.github.w3irdrobot.damnyou15s`. Weights are stored as
integer grams from the start (D-004), displayed in lb until slice 003 adds the
setting. Alex created the private GitHub repo on 2026-12-01 and it is the
`origin` remote, but nothing has been pushed; the CI workflow stays unverified
until Alex approves a push.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `FWX0o6_2la`: Home, no active workout (omit the settings gear until 003)
- `suyObbMWuv`: Home, workout in progress
- `Ylg9bON49E`: Active workout, empty
- `NUQeDEufEq`: Active workout mid-session (without the PR row, "last time"
  line, note button, or rest bar)
- `CLVgI3-NLv`: Number field focused, keypad open
- `44mVv0Hn71`: Stop confirmation
- `xIJj8ZLQrO`: Stop summary (without the Records block and Add note)
- `Gwd_YV7Lh5`: History list (without PR badges)
- `1MwzoVkWNU`: History empty (without the import button)
- `t3RR_iqdpV`: Workout detail, read-only (without notes, PR tags, or the menu)

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. The PM ran `git init` on `master` and committed the docs (26012df). Add
   `flake.nix` with a dev shell providing a JDK and
   nixpkgs `androidenv` SDK (platform, build tools, emulator, an x86_64 system
   image) with the SDK license accepted in the flake; commit `flake.lock`.
1. Generate the Gradle wrapper with `distributionSha256Sum` set from the value
   Gradle publishes, and turn on Gradle's dependency verification
   (`gradle/verification-metadata.xml`, SHA-256 for every artifact plus PGP
   where the publisher signs). Create a single `app` module: Kotlin, Compose with Material
   3, Navigation Compose, Room, kotlinx.serialization, DataStore. Pin versions
   in a version catalog. `minSdk` 26.
1. Theme: a fixed dark color scheme from the handoff's tokens mapped to Material
   3 roles, the type scale, spacing, and shapes. Bundle Barlow and Barlow
   Condensed (OFL) as font resources, fetched from their upstream source with
   checksums recorded.
1. Room entities for all five tables in the design's data model (Movement with
   `distanceScale`, Workout and WorkoutMovement with notes, SetEntry with
   `distanceMm`, and BodyWeight) as schema version 1, with the exported schema
   JSON checked in. DAOs only for what this slice uses.
1. A hand-wired app container exposing repositories; view models per screen.
1. Screens and components from the frames: Home, Active workout, NumberField,
   SetRow, Button variants, WorkoutTopBar, BottomNav, Stop dialog, Stop summary,
   History list, Workout detail.
1. `.github/workflows/ci.yml` running build, lint, and unit tests on push.
1. Add `LICENSE` (MIT), a short `README.md`, and a `CLAUDE.md`/`AGENTS.md`
   recording the dev shell and check commands this slice establishes.

## Acceptance criteria

- [ ] From a fresh install on the emulator: Start, add a movement, log three
      sets, Stop, confirm; the workout appears in History with the right date,
      duration, and sets.
- [ ] Logging a set prefills the next entry with the same weight and reps;
      focusing a field selects its contents so typing replaces the value.
- [ ] Only one workout can be active; Home shows "Back to workout" while one is
      running.
- [ ] Tapping a collapsed movement card reopens it, and a set logged there is
      added to that movement.
- [ ] The exported Room schema version 1 contains all five tables and their
      columns from the design's data model.
- [ ] Sets are written to the database when logged, verified by a DAO test, not
      only held in memory.
- [ ] Screens match their frames in layout, color, and type at 390×844 dp,
      within what the listed omissions allow.
- [ ] A clean checkout builds a debug APK with only `nix develop` as a
      prerequisite, with Gradle dependency verification on.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. The emulator profile matches the
frames: 390×844 dp, which is 1170×2532 px at 480 dpi, on the API 35 image. Take
emulator screenshots of each frame's screen and compare them with the frames.
This slice establishes those
commands, so confirm them and record the real ones in the repo's agent
instructions. CI cannot be verified until Alex creates the GitHub repo and a
push is authorized; say so in Results if that is still the case.

## Results

Not started.
