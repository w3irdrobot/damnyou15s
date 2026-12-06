---
id: "013"
status: in_progress
depends_on: ["006", "009"]
blockers: []
---

# 013 — Faster screen changes and swipe to delete everywhere

## Outcome

Moving between screens feels instant, and Alex can swipe left to delete a
workout in History or a body weight entry, with Undo.

## Scope

Navigation transitions app-wide; swipe-to-delete with Undo on History list
rows and Body entries. Slice 006 adds deleting workouts from their detail
menu; this slice adds the swipe. From Alex's feedback on v0.1.0 (D-031).

## Dependencies and decisions

Depends on 006 (workout delete and the shared undo snackbar and swipe
component) and 009 (Body entries). Decisions D-022, D-026, D-031. Reuse the
swipe and Undo components from 006; deleting a workout removes its movements
and sets in one transaction, and Undo restores all of them exactly.

## Frames

No new frames. Swipe uses the treatment in `9U-_WaC0og` and `FEnQTQUdP-`
(set rows) applied to History cards (`Gwd_YV7Lh5`) and Body entries
(`AeMm78h9Yk`).

## Implementation plan

1. Replace the NavHost's default enter/exit transitions: none for tab
   switches, a fade of at most 150 ms for pushed screens.
1. Swipe left with Undo on History workout cards.
1. Swipe left with Undo on Body entries.
1. Check the double-tap guards still hold with the shorter transitions.
1. Test debt from slice 006: device tests that tap Log (shared fixtures and
   `RestTimerTest`), the body-weight Date field, or "Create and add" before the
   control has settled must wait for it to settle and for the double-tap
   window to close (see `.pm/evidence/006/review-pass-5.md`).
1. From slice 011's final review: the import failure screen adds one short
   line with the parser's reason and row number ("Row 412: wrong number of
   columns"), and logs it; and
   `MovementPickerTest.aNameWithOnlyPartialMatchesCanBeCreatedFromBelowTheResults`
   must scroll to its target instead of waiting for a row the keypad hides.
1. Tooling: `scripts/emulator.sh stop` also removes the Android scratch the
   emulator and adb leave in the shell's `$TMPDIR` (`android-$USER`,
   `netsim.ini*`, `adb.*.log`); 84 such leftovers were found in `/tmp` on
   2026-12-06.

## Acceptance criteria

- [ ] Tab switches show no animation; pushed screens appear within 150 ms.
- [ ] Swiping a History card deletes the workout, its movements, and its sets;
      Undo restores them exactly, verified by reading the database.
- [ ] Swiping a Body entry deletes it; Undo restores it exactly.
- [ ] Double taps on back arrows, rows, and buttons still never skip a screen
      or write twice, with animations on.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

`nix develop -c ./gradlew check`; `connectedCheck` on the API 35 emulator,
counted from the result XML; screenshots of History and Body mid-swipe.

## Results

Not started.
