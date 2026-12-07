---
id: "013"
status: done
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

Done 2026-12-07, merged to `master` as eight signed commits, "Fade pushed
screens in and out; switch tabs at once" through "Double tap History cards,
Body rows, and the import screen on a device" (`da87b28`). Implementer Maple
DeepSeek v4.1 Flash, then Claude Opus 5.5 for the fix pass; reviewer Codex
gpt-6.2-sol (three rounds plus the fix pass); independent final review by
Claude Fable 5.2 (PASS). Evidence is in the PM's git-ignored
`.pm/evidence/013/`.

Acceptance criteria, all met:

- Tab switches have no animation in all six directions (frame captures, and a
  test that fails without the fix); pushed screens fade in 150 ms and settle
  about 176 ms after the tap on the test clock.
- Swiping a History card deletes the workout, its movements, sets, and notes;
  Undo restores every row exactly, ids and positions included, read from the
  database file. Body entries likewise.
- Double taps still never skip a screen or write twice with the shorter
  timings.
- `check` passes at all eight commits; one full `connectedCheck` passed 129 of
  129 in a single run.

Also here: slice 006's device-test debt (tests wait for controls to settle and
scroll to their targets), the StrengthLog import failure screen naming the row
and reason (and logging it), and `scripts/emulator.sh stop` removing the
Android scratch its own shell created, never anything shared.

Notes: History's Undo offer has no time limit while you are away from the tab
(Body's does); nothing is ever deleted that you didn't delete. The emulator
script's cleanup doesn't run in the two-shell flow `AGENTS.md` describes
(tooling only), and a path containing a newline would confuse it (never
produced by Nix, adb, or the emulator).

Not checked: the feel of the transitions on Alex's phone.
