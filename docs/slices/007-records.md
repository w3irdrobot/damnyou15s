---
id: "007"
status: in_progress
depends_on: ["003", "006"]
blockers: []
---

# 007 — PR markers

## Outcome

When Alex logs a set that beats his history, the row gets a PR tag with a small
pop and a short buzz. PRs are listed in the stop summary and marked in history.

## Scope

The record rules, markers on set rows wherever sets are shown, the Records block
in the stop summary, the "· N PRs" count in the stop summary and workout detail
totals lines, and the PR count badge in the history list. The movement
page's record display is slice 008.

## Dependencies and decisions

Depends on 003 for all set shapes and on 006 because edits and deletes change
what counts as a record. Decision D-018 (supersedes D-006) and D-020. Records
are computed from set history, never stored. A weight × reps set is a PR when no
earlier set of that movement matched or beat it on both weight and reps.
Distance: longest distance. Time: longest duration. Blank "done" sets and sets
in a movement's first-ever session get no marker. "Earlier" means earlier by
logged time, including earlier sets in the same workout.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `NUQeDEufEq`: PR row: sand tag and faint tint
- `KQoJUnfpZA`: PR on longest distance
- `xIJj8ZLQrO`: Stop summary Records block
- `Gwd_YV7Lh5`: History list PR badge with count
- `t3RR_iqdpV`: Workout detail PR tags

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. A pure records module: given a movement's ordered set history, return which
   sets are PRs. No Android dependencies.
1. Queries that feed it per movement, and a per-workout PR summary for the stop
   summary and history list.
1. PrBadge and the row tint on SetRow; on logging a PR, a short haptic and a
   scale animation on the tag.
1. Records block in the stop summary and badge counts in history.

## Acceptance criteria

- [ ] Table-driven unit tests for the rule: heavier weight is a PR; more reps at
      the same or a heavier weight is a PR; a lighter weight never used before
      is not; an equal set is not; the first session yields none; blank sets
      yield none; distance and time movements use longest.
- [ ] Editing a set so it no longer beats history removes its marker, and a
      later set that now qualifies gains one.
- [ ] The stop summary lists exactly the workout's PR sets; the history badge
      shows the same count.
- [ ] Logging a PR on the emulator shows the tag and animation.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames. The haptic is Alex's to feel on
a real phone; unverified until then.

## Results

Not started.
