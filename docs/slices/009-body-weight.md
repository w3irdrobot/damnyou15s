---
id: "009"
status: done
depends_on: ["001"]
blockers: []
---

# 009 — Track body weight

## Outcome

A Body tab where Alex logs his weight, sees it charted over time, and can fix or
delete an entry.

## Scope

The Body tab, the entry sheet, and the chart. The BodyWeight table already
exists in schema version 1 (D-027). Uses the
LineChart from slice 008 if that has landed, otherwise creates it here for 008
to reuse.

## Dependencies and decisions

Depends on 001. Decisions D-011, D-026. Stored in integer grams and shown in the weight
unit setting once slice 003 exists; lb until then. More than one entry per day
is allowed. Entries keep a timestamp: a new one takes the current time and an
edit keeps the original time of day; Delete shows only when editing (D-026).

## Frames

Approved frames on the [Doop canvas](https://doop.design/c/TxQxAqXa8c); read each with `get_frame` before
building, or use the snapshot in [../specs/frames/](../specs/frames/README.md).
The frame is the spec for layout and copy. Build only this slice's scope; parts
of a frame that belong to later slices are left out (see the
[index](README.md)).

- `AeMm78h9Yk`: Latest value, line chart, Log weight, entries
- `sR34NjrsZn`: Empty
- `CGpDS8MX6d`: Add or edit sheet: weight, date, Delete, Save

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. BodyWeight DAO over the existing table.
1. Body tab in the bottom nav with the latest value, chart, and entry list
   newest first.
1. Entry sheet for add and edit, defaulting to now, with delete.

## Acceptance criteria

- [ ] Adding an entry updates the latest value, chart, and list.
- [ ] Editing and deleting work and survive an app restart.
- [ ] One decimal place is accepted and displayed (153.8).
- [ ] No schema change is needed; if one turns out to be, it has a migration
      test.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. `nix develop -c ./gradlew check` for unit and Robolectric
tests and lint; `nix develop -c ./gradlew connectedCheck` against the dev
shell's emulator for instrumented tests. Take emulator screenshots of each
frame's screen and compare them with the frames.

## Results

Done 2026-12-03, merged to `master` as five signed commits, `9ffc351` ("Add a
body weight store") through `4e1d668` ("Add the Body tab with the weight log
and chart"). Implementer Maple inkling-2-small for three rounds, then Claude
Opus 5.5 for the fix passes; reviewer Codex gpt-6.2-sol; independent final
review and re-check by Claude Fable 5.2 (split across the agent restarts).
Evidence is in the PM's git-ignored `.pm/evidence/009/`.

Acceptance criteria, all met, checked by the final reviewer with grams read
from the database file:

- Adding an entry updates the latest value, chart, and list.
- Editing and deleting work and survive an app restart; the restart tests fail
  when persistence is broken.
- One decimal is accepted and displayed (153.8); whole weights read without a
  decimal ("200 lb", D-026).
- No schema change was needed (D-027).
- Format, lint, maintainability, history: `check` passes at all five commits;
  one full `connectedCheck` passed 83 of 83 in a single run; readability
  passed.

Also here: the reusable `LineChart` for slice 008 (gridline labels sit on
their lines), the Body screens following the lb/kg setting without changing
stored grams, Undo after deleting an entry, no entry dated or timed after now,
new entries stamped when saved, and DST-safe date edits (D-026 addendum).

Notes: in the final reviewer's runs 3 of 56 `BodyWeightTest` executions failed
under load with no wrong data stored and no app ANR; cause unproven. Slice
002's `doubleTapOnCreateBelow…` test also failed twice in three runs. Both are
test reliability items for the next slice to look at.

Not checked: CI (fails on runner disk space until slice 012), API 26, and the
phone items in the [index](README.md).
