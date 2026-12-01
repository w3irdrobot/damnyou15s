# UI handoff

The designer agent's handoff, received 2026-12-01 after Alex reviewed every
screen and had all frames marked ready for dev. The planning agent confirmed on
the canvas that all 42 frames carry `ready_for_dev` with Alex as approver.

The frames are the spec. This file is the index to them and the record of what
was decided while they were drawn.

## Canvas

A snapshot of every approved frame, as the canvas's 2x PNG render, is in
[frames/](frames/README.md) (D-027). The canvas stays the source of truth.

"Damn You, 15s": <https://doop.design/c/TxQxAqXa8c> (canvas id `TxQxAqXa8c`).
Screens are on "Page 1"; component mains are on the "Components" page. Read
frames with the Doop MCP: `get_canvas` with `approval_status="ready_for_dev"`,
then `get_frame` per id. Export tokens with `get_tokens` (json, css, or
markdown). Every frame is 390×844.

If a frame's markup looks stale, re-read it with `get_frame`; the designer hit
one case where a component update reported success and later rolled back.

## Frames

Active workout (a focused screen with no bottom nav):

- `NUQeDEufEq`: mid-session, weight × reps, PR row, rest bar running
- `Ylg9bON49E`: empty, just started
- `kphmOL4KHn`: distance movement, blank fields, "Log set N as done", logged
  "Done" sets, movement note shown (D-020)
- `KQoJUnfpZA`: distance movement with numbers, time left blank, PR on longest
  distance
- `y4V5giP_aN`: timed movement, single Time field
- `CLVgI3-NLv`: number field focused, system number keypad open (rest bar
  hidden while the keypad is open)
- `xEG77Hb2Lh`: tap a set: edit sheet with Delete set and Save
- `1DXizrjwPU`: movement overflow menu: Add note, Remove movement
- `dDYnifVdow`: note sheet (same design for movement note and workout note)
- `44mVv0Hn71`: Stop confirmation dialog (Keep going / Finish)
- `9U-_WaC0og`: swipe left on a set to delete, mid-swipe
- `FEnQTQUdP-`: after swipe delete: sets renumber, Undo snackbar

Movement picker (full screen, from Add movement):

- `Razdark644`: opens with recents first, keyboard closed
- `36YyvqoEu9`: searching, used movements ranked first
- `ZrezHVGpEt`: no match, Create "<name>" button
- `_wFZaMT19P`: create custom movement sheet (name and kind), "Create and add"

Stop summary:

- `xIJj8ZLQrO`: duration, counts, Records block, per-movement recap, Add note,
  Done

Home (Workout tab):

- `FWX0o6_2la`: no active workout: Start workout, last-workout line, settings
  gear
- `suyObbMWuv`: workout in progress: elapsed time, Back to workout (no card
  background)

History:

- `Gwd_YV7Lh5`: list grouped by month, PR badge with count
- `1MwzoVkWNU`: empty, with Import from StrengthLog button

Workout detail:

- `t3RR_iqdpV`: past workout: times, totals, note, movements with sets, PR
  tags, Done sets
- `I2QveDfYRI`: workout menu: Edit start and end time, Edit note, Delete
  workout
- `OunOCGvR9A`: edit start and end time sheet (fields open stock Material 3
  date and time pickers)
- `i_tsWs7avN`: delete workout confirmation

Movements:

- `TlNuC-mmiO`: list: search, Logged (with last-done), All movements, "+" for
  custom
- `ZZ6JoBCM8U`: detail, weight × reps: top-set chart, single "Heaviest" record,
  sessions
- `3Ven16kzNT`: detail, timed: longest-hold chart, record, sessions
- `Y4A8Aq7Z4u`: detail, distance movement with only "done" sets:
  nothing-to-chart note and sessions
- `GtrMMGZ3Uu`: detail, never logged: empty text and kind selector (changeable
  until the first set)

Body weight:

- `AeMm78h9Yk`: latest value, line chart, Log weight, entries
- `sR34NjrsZn`: empty
- `CGpDS8MX6d`: add or edit entry sheet (weight, date, Delete, Save) with
  keypad

Settings:

- `RQ34pIKr8v`: lb/kg, mi/km, default rest, import, export, restore, version
- `4jbKxip6Do`: restore-from-file "Replace everything?" confirmation

StrengthLog import:

- `ByPQv7hvIK`: intro and Choose a file (one screen for either CSV; the app
  detects which)
- `v0qWkeHiT6`: preview, workouts file: counts, already-imported skipped, lb/kg
  question (D-021), names that become custom movements with inferred kind
- `SyOeThxHxi`: preview, body measurements file
- `q0AOfLOU6r`: in progress
- `pJnUfnsmxe`: done, with Import another file
- `EXh4fHzZEb`: file can't be read

Notification:

- `toAWRHGvVU`: notification text in four states: running ("Workout 42:18" /
  "Bench Press, 3 sets"), rest counting down ("Rest 1:42", actions −30 s,
  +30 s, Skip), rest over, nothing added yet

## Tokens

The palette is Alex's Kestrel theme. Each token's description on the canvas
names its Material 3 color role: accent is primary, pr is tertiary, danger is
error, and the surfaces are the surfaceContainer levels.

| Token | Value |
| --- | --- |
| `--color-ground` | `#1A2028` |
| `--color-surface` | `#202834` |
| `--color-surface-high` | `#263241` |
| `--color-surface-highest` | `#384454` |
| `--color-outline` | `#384454` |
| `--color-outline-strong` | `#6F8EAD` |
| `--color-ink` | `#F8F4EC` |
| `--color-ink-muted` | `#B3AEA4` |
| `--color-ink-faint` | `#9C968A` |
| `--color-accent` | `#C86B34` |
| `--color-on-accent` | `#111821` |
| `--color-accent-dim` | `#2B1E1A` |
| `--color-pr` | `#E5BF8D` |
| `--color-on-pr` | `#1A2028` |
| `--color-pr-dim` | `#39362F` |
| `--color-danger` | `#E78A50` |
| `--color-danger-dim` | `#2B1E1A` |
| `--color-chart` | `#93B1CC` |
| `--color-scrim` | `rgba(9,13,18,0.62)` |

Type: `--font-sans` Barlow, `--font-numeral` Barlow Condensed; weights 400,
500, 600. Sizes: label 12, body-sm 14, body 16, title 20, numeral-sm 24,
numeral 32, numeral-lg 44, display 64.

Spacing: `--spacing-1/2/3/4/6/8` are 4, 8, 12, 16, 24, 32. Radius: sm 8, md 12,
lg 16, xl 28, full 999.

These values are a snapshot. `get_tokens` on the canvas is the source.

## Components

Each has a description and a code hint on the canvas.

Button (tone filled, tonal, outlined, text, danger; size sm, md, lg; width hug
or fill; icon slot), IconButton, PrBadge, SetRow (kind reps, distance, time,
done; pr), NumberField (focus), RestTimerBar, BottomNav, MovementSummary,
WorkoutTopBar, BottomSheet, Dialog, MenuItem, NoteField, Snackbar, SearchField
(state, icon), ListRow, SectionLabel, TextField, SegmentedChoice (count 2 or
3), AppBar (nav none or back, actions slot), HistoryCard, PrLine.

StatusBar, NumberKeypad, SystemKeyboard, and NotificationCard on the canvas are
stand-ins for Android system UI. The app does not build them.

## Departures from stock Material 3

- Barlow and Barlow Condensed are bundled in the APK instead of Roboto. Both
  are under the OFL.
- The color scheme is one fixed custom dark scheme with no dynamic color.
  Orange (primary) is reserved for the one main action per screen; sand
  (tertiary) is only for PR markers. On-primary is dark (`#111821`) because
  cream on the orange fails AA.
- Button heights are 48 dp (md) and 56 dp (lg) instead of 40 dp.
- NumberField looks like a Material 3 filled TextField, with a 44 sp condensed
  numeral, the label above, and the unit inside the field. It is built on
  `BasicTextField` because the stock filled TextField pins the unit to the right
  edge and cannot center "225 lb" as the frames draw it (found in slice 001;
  the frame wins). Every tap selects all, so typing replaces the value. Empty
  shows a dash. There are no steppers.
- Time entry fills digits from the right (1, 4, 5 gives 1:45). The designer
  assumed this; Alex did not object.
- RestTimerBar is a custom bar docked at the bottom of the active workout with
  a draining progress line and −30, +30, and Skip. It is hidden while the
  keypad is open.
- SetRow, PrBadge, MovementSummary, HistoryCard, PrLine, and the WorkoutTopBar
  title area are custom composables.
- PR treatment is a sand "PR" tag and a faint sand row tint; on logging, a
  short haptic and a small pop on the tag.
- Swipe to delete uses stock `SwipeToDismissBox`, end-to-start (left) only.
  There is no confirmation; a snackbar offers Undo.
- Charts are hand-drawn line charts on a Compose Canvas with three gridlines, a
  few axis labels, and the last point marked.
- The bottom nav's active pill uses a neutral surface fill, not
  secondaryContainer.

Everything else is stock: NavigationBar, TopAppBar, ModalBottomSheet,
AlertDialog, DropdownMenu, SearchBar, ListItem, SingleChoiceSegmentedButtonRow,
Snackbar, DatePicker, and TimePicker.

## Decisions Alex made during design

Recorded in the decision log as D-022.

1. The palette is his Kestrel theme. The first black-and-yellow direction was
   rejected as generic.
2. The PR moment stays subtle (tag and tint), and the rest timer stays a
   compact bar.
3. The active workout screen has no bottom nav; a back arrow leaves it while
   the workout keeps running. The bottom nav (Workout, History, Movements,
   Body) is on the four top-level tabs only. Settings is a gear on Home.
4. Set entry has no plus and minus steppers, only tap-to-type fields.
5. Add movement is a quiet text link under the current movement card. It is
   the main button only on the empty workout.
6. Swiping left on a set deletes it, with Undo. Tapping a set still opens the
   edit sheet.
7. The movement picker opens with the keyboard closed and recents showing.
8. Movement detail shows only the heaviest record (longest for distance and
   time), not a list of rep records. PR markers on sets still follow D-018.
9. Adding a set to a past workout is out, consistent with D-008.
10. Home with a workout running shows the information directly on the page,
    with no card.

## Proposed by the designer, approved only as part of the whole set

Alex said the screens all looked good; he did not discuss these one by one.

- Notification action buttons (−30 s, +30 s, Skip) during rest. The brief asked
  only for the text.
- The "Log set N as done" label when a distance or time set has both fields
  blank.
- The History empty state links straight to the StrengthLog import.
- Restore from file asks "Replace everything?" and names the file and its
  counts.
- Import is one screen for both CSVs with type detection, a per-file preview,
  and an "Already imported, skipped" count.
- Short distances: Alex did not answer whether mi/km (D-004) is enough for
  things like sled pushes. The design assumes mi/km only, with blank "done"
  sets for the rest. Superseded after approval by D-023, which adds a short
  ft/m scale per movement.

## Not drawn

D-024, D-025, and D-026 record what the frames left open or contradicted and
how each was settled after approval.

- Editing "Default rest" in Settings. Intended as a small sheet with one
  NumberField in time format.
- The kg and km variants of each screen. Frames show lb and mi.
- The short distance scale (ft or m) and the tappable unit that switches to it
  (D-023), decided after the frames were approved.
- Android's own date and time pickers, file picker, and full text keyboard.
