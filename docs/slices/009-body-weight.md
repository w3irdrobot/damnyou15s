---
id: "009"
status: planned
depends_on: ["001"]
blockers: []
---

# 009 — Track body weight

## Outcome

A Body tab where Alex logs his weight, sees it charted over time, and can fix or
delete an entry.

## Scope

The BodyWeight table, the Body tab, the entry sheet, and the chart. Uses the
LineChart from slice 008 if that has landed, otherwise creates it here for 008
to reuse.

## Dependencies and decisions

Depends on 001. Decision D-011. Stored in integer grams and shown in the weight
unit setting once slice 003 exists; lb until then. More than one entry per day
is allowed.

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building. The frame is the spec for layout and copy.

- `AeMm78h9Yk`: Latest value, line chart, Log weight, entries
- `sR34NjrsZn`: Empty
- `CGpDS8MX6d`: Add or edit sheet: weight, date, Delete, Save

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. BodyWeight entity, DAO, and migration with exported schema.
1. Body tab in the bottom nav with the latest value, chart, and entry list
   newest first.
1. Entry sheet for add and edit, defaulting to now, with delete.

## Acceptance criteria

- [ ] Adding an entry updates the latest value, chart, and list.
- [ ] Editing and deleting work and survive an app restart.
- [ ] One decimal place is accepted and displayed (153.8).
- [ ] The migration from the previous schema version is covered by a migration
      test.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames.

## Results

Not started.
