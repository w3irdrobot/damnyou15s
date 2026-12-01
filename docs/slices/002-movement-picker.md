---
id: "002"
status: in_progress
depends_on: ["001"]
blockers: []
---

# 002 — Pick movements from the bundled list, and add custom ones

## Outcome

Adding a movement opens a search over the full bundled exercise list with
recently and frequently used movements first. If nothing matches, Alex creates a
custom movement in two taps.

## Scope

Replaces slice 001's hardcoded list. Includes the bundled seed data, the picker,
ranking, and custom movement creation. The Movements tab and movement detail are
slice 008. Kinds other than weight × reps are stored on movements here but only
become loggable in 003.

## Dependencies and decisions

Depends on 001. Decisions D-003, D-005, D-014. The dataset is [free-exercise-
db](https://github.com/yuhonas/free-exercise-db) under the Unlicense; its
`dist/exercises.json` has `id`, `name`, and `category`, and no field for how an
exercise is measured. Kind is inferred: `category: cardio` is distance, a short
override list (planks and other holds) is time, everything else is weight ×
reps.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `Razdark644`: Picker opens with recents first, keyboard closed
- `36YyvqoEu9`: Searching, used movements ranked first
- `ZrezHVGpEt`: No match, Create "<name>" button
- `_wFZaMT19P`: Create custom movement sheet (name and kind)

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. Vendor `dist/exercises.json` at a pinned upstream commit with its SHA-256
   recorded, and a small script or Gradle task that reduces it to a seed asset
   of id, name, and kind, applying the override list. Check in the override list
   and the generated asset.
1. Seed the Movement table from the asset on first run, keyed by `builtinId` so
   a later app version can add movements without duplicating.
1. Picker screen: SearchField, recents section ordered by recency then
   frequency, results with previously used movements ranked above unused ones.
   Search is case-insensitive and matches word prefixes anywhere in the name.
1. Custom movement sheet with name and a three-way kind choice; "Create and add"
   adds it to the workout.
1. Remove the hardcoded list from slice 001.

## Acceptance criteria

- [ ] The picker lists every movement in the vendored dataset; a test asserts
      the seeded count equals the dataset's count.
- [ ] Typing "bench" finds Bench Press variants; a movement logged before ranks
      above ones never used.
- [ ] With no query, the most recently used movements are on top.
- [ ] Creating a custom movement adds it to the current workout, and it appears
      in later searches and recents.
- [ ] Creating a custom movement whose name matches an existing one, ignoring
      case, is refused with a message.
- [ ] Seeding is idempotent across app restarts.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames. Record the dataset's real
exercise count and the number assigned to each kind in Results; the design doc
only knows "800+".

## Results

Not started.
