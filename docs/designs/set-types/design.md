# Drop sets and supersets

Two ways of lifting the log can't describe today: a drop set, where Alex strips
weight and keeps going with no rest, and a superset, where he alternates two or
more movements and rests only after the round. This adds both.

Status: direction accepted in the 2026-12-12 interview and recorded as
[D-037](../../decisions.md). Alex approved the five frames the same day.
Nothing is built yet.

This directory is the working design for the build and is retired with its
tickets when the feature merges. What lasts is [DESIGN.md](../../DESIGN.md),
D-037, [the backup format spec](../../specs/backup-format.md), and the frames
in [specs/frames](../../specs/frames/README.md).

## The problem

Alex supersets a lot: 218 of the 1,339 rows in his StrengthLog export carry
the superset marker. In this app a superset is two unrelated cards. He taps
back and forth between them, and the rest timer starts after every set, so it
buzzes "rest over" in the middle of a round. History shows two ordinary
movements with nothing to say they were done together.

A drop set is logged as ordinary sets too. Looking back, 225 × 8, 185 × 6,
135 × 9 reads like he got weaker across three sets with full rest, when it was
one continuous effort.

Supersets and per-set flags were left out of the first version (D-002, D-021).
This reverses that for these two cases.

## What using it looks like

**A drop set.** Alex benches 225 × 8 and logs it. He strips the bar to 185,
does 6, types 185 and 6, and taps **Log as drop**, a quiet button under the
orange Log set button. The row lands as set 2 with a Drop tag. He does the same
at 135 × 9. The collapsed card and next week's "Last time" line read
`225 × 8 → 185 × 6 → 135 × 9`. If he taps Log set by habit, he taps the row and
flips the **Drop set** switch in the edit sheet.

**A superset.** Alex adds Dumbbell Curl, opens its three-dot menu, and picks
**Add superset movement**. The picker opens; he picks Triceps Pushdown. It
lands right under the curl card, and the two are joined by a "Superset" label
and a rail down the left edge. He logs a set of curls: no rest starts, and the
pushdown card opens by itself. He logs pushdowns: the rest timer starts, and
the curl card opens for the next round. Adding a third movement from either
card's menu makes it a three-way round. In History the workout shows the same
label and rail around the two cards.

## Boundaries and trust

The app has one user, on his own phone, logging his own lifts. Nothing here
defends against him. A drop can be heavier than the set before it, the first
set of a movement can be tagged a drop from the edit sheet, and a superset can
hold one movement three times over if a restored file says so. The screens
show what is stored without correcting it.

The only outside input is a backup file, which Alex exported himself. Restore
keeps its existing checks, which are the ones the database needs, and applies
no new ones to the two new fields beyond their types: any integer or null for
a superset group, `NORMAL` or `DROP` for a set type. Data that the screens
would not write is stored as written, as the format spec already promises.

The one thing that has to hold is that upgrading loses nothing. Alex's phone
holds his real log in a version 1 database, and he has version 1 backup files.
The upgrade must carry every row over unchanged, and a version 1 backup must
still restore.

Left out on purpose:

- Warm-up and to-failure flags, rounds, and EMOM. Alex was offered them and
  picked drop sets and supersets only.
- Superset markers on history already imported from StrengthLog. The export
  marks rows as "superset" without saying which rows go together, and the
  importer is unchanged.
- Reordering movements, and linking two cards without going through the
  picker.
- A separate rest length for supersets or drops.
- Any change to records or the progression chart. A drop is a set like any
  other for both (D-018 applies unchanged).
- Superset marks on the History list, the stop summary, and the movement
  page. Those show the `→` in set lines and nothing else new.

## Current behavior

- `SetEntry` carries only its numbers; `WorkoutMovement` carries its position
  and note. The database is Room schema version 1, and no migration has ever
  run (D-027).
- `WorkoutDao.addMovement` appends at the end of the workout and returns the
  existing entry when the movement is already in the workout.
- `ActiveWorkoutViewModel.logSet` writes the set and then always calls
  `restTimer.start`. One movement card is open at a time; the rest are
  collapsed `MovementSummary` rows.
- `setsSummary` in `format/Sets.kt` joins a movement's sets with ` · `. The
  collapsed card, the "Last time" line, the stop summary, and the movement
  page's session list all use it.
- The backup file is format version 1. The codec refuses any other version
  and any unknown field.

## The approach

### Data

Two columns, in Room schema version 2:

```text
SetEntry         + type           NORMAL | DROP, not null, default NORMAL
WorkoutMovement  + supersetGroup  integer, nullable
```

`type` is an enum, `SetType`, stored by name the way `MovementKind` is. It is
a type and not a boolean because a set is one kind of thing at a time; a
later warm-up type would be a new value, not a new column.

`supersetGroup` is a number shared by the movements of one superset within one
workout. It means nothing across workouts.

A **superset** is a run of two or more movements that sit next to each other
in a workout and share a non-null `supersetGroup`. That one definition drives
both what the screens draw and how logging behaves. It is derived every time,
so nothing has to be cleaned up when a superset shrinks: remove one of two
members and the survivor is simply a normal movement again, and Undo makes
them a superset again without any extra work. A movement with a group number
and no neighbor sharing it is a normal movement.

The migration from version 1 adds the two columns and touches no existing
value. Every existing set becomes `NORMAL` and every existing movement has no
group. Workers can prove that on a test database but not on Alex's phone, so
he exports a backup from Settings before installing the build; that file is
the way back if the upgrade of his real log goes wrong.

### Backup file

The backup format goes to version 2. `sets[]` gains `type` and
`workoutMovements[]` gains `supersetGroup`; both are required in a version 2
file. The app writes version 2 and reads versions 1 and 2. A version 1 file
restores with every set `NORMAL` and no groups. Everything else about the
format, including refusing unknown fields and unknown versions, stays as the
[spec](../../specs/backup-format.md) says. An older build refuses a version 2
file with its existing "unsupported version" message, which is the right
answer.

### Drop sets

A drop is a `SetEntry` with `type = DROP`. It keeps its own set number, counts
in every set total, and competes for records under the usual rule. Only weight
× reps movements offer it.

**Log as drop** shows on the open card when its movement is weight × reps and
already has a set in this workout. It does what Log set does, with the same
validation and the same double-tap guard, and writes `DROP`. The rest timer
starts on a drop as on any set; logging the next drop restarts it, so the rest
that finally runs out is the one after the last drop.

The edit sheet gets a **Drop set** switch for weight × reps sets, in the
active workout and in history. Saving writes the type along with the numbers.

`setsSummary` puts ` → ` in front of a drop and ` · ` in front of anything
else, so every place that prints a set line shows drops without knowing about
them.

### Supersets

**Add superset movement** in a card's menu opens the picker for that card.
Picking or creating a movement there:

1. Gives the card a fresh group number (one more than the highest in the
   workout) when it is not already in a superset.
2. Adds the picked movement to the workout, or takes its existing entry, sets
   and note included, when it is already in the workout.
3. Gives that entry the group number and moves it to sit right after the last
   member of the superset, renumbering positions so they stay 1 to n.

All of that is one transaction. Picking the card's own movement changes
nothing. The picker then returns to the workout with the picked movement open,
as it does today.

**Remove from superset** shows on a member's menu. It clears the member's
group and moves it to sit right after the superset's last remaining member, so
a superset never has a stranger in the middle of it. It is one tap to put
back, so there is no Undo.

Logging a set (Log set or Log as drop) on a superset member:

- **Not the last member:** no rest starts, a rest that is running for this
  workout is ended the way Skip ends it, and the next member's card opens.
- **The last member:** the rest starts as usual and the first member's card
  opens.

Tapping any card still opens it, so a round can be done out of order or cut
short; the rule only looks at which member was just logged. A movement outside
a superset behaves exactly as today.

When a member's card collapses right after a record, the short buzz still
fires. Its PR tag is there when the card is reopened and in the stop summary.

The history detail screen draws supersets the same way and offers Remove from
superset. It has no picker, so it does not offer Add superset movement.

### What the screens draw

The frames are the spec for layout and copy. The values that the PNGs can't
give exactly:

| Element | Values |
| --- | --- |
| Drop tag on a set row | Text "DROP": 12sp, semibold, uppercase, letter spacing 0.06em, `Palette.inkMuted`. Border 1dp `Palette.outlineStrong`, radius 8dp, padding 3dp × 8dp. Sits where the PR badge sits; with a PR badge it is to the badge's left with an 8dp gap. |
| Log as drop | The existing text-tone button, full width, 4dp under Log set. The card's bottom padding is 8dp while it shows. |
| Drop set row in the edit sheet | Label "Drop set": 16sp, medium. Row at least 56dp tall, 8dp above and below, switch at the right. |
| Switch | Material 3 `Switch`. On: track `Palette.outlineStrong`, thumb `Palette.ink`. Off: track `Palette.surfaceHighest`, border `Palette.outlineStrong`, thumb `Palette.inkMuted`. Orange stays reserved for the main action. |
| Superset label | Text "SUPERSET": 12sp, semibold, uppercase, letter spacing 0.08em, `Palette.inkMuted`. 8dp horizontal padding, 4dp under it, above the first member. |
| Superset rail | 3dp wide, fully rounded, `Palette.outlineStrong`. Its left edge is 10dp left of the cards' left edge. It runs from 2dp below the top of the label to the bottom of the last member. |
| Superset spacing | 4dp between members. The usual 12dp between the superset and its neighbors. |
| Movement menu | Add note (or Edit note), Add superset movement, Remove from superset (members only), Remove movement. At least 236dp wide. |

Frames: `7jXyhY1BgM` (logging a drop), `e3WsR8juFS` (edit sheet),
`uieEspyywJ` (superset logging), `raip-pYyKg` (menu), `NkuXj2X1uZ` (history
detail).

## Tradeoffs

A drop is its own numbered set, not a child of the set it follows. The
alternative, one set holding several weight and reps pairs, would have changed
set numbering, counts, records, the edit sheet, and the backup shape. The cost
is that "3 sets" can mean one working set and two drops.

The rest timer can't know a drop is coming, so it starts after the first set
and restarts on each drop. A few seconds of rest bar between drops is the
price of not adding a mode.

Superset membership depends on members sitting next to each other. That keeps
one rule for drawing and behavior, and it is why the two operations that
change membership also move cards. A restored file that scatters a group shows
plain cards; nothing breaks.

Auto-switching hides a PR tag's pop on the card that just collapsed. The buzz
still tells him.

This is the first schema migration. From here on the app carries a migration
path and a second backup version to read.

## Open questions

None.

## Supporting documents

- [D-037](../../decisions.md), the accepted choices
- [DESIGN.md](../../DESIGN.md), the app's design
- [specs/backup-format.md](../../specs/backup-format.md), the backup contract
- [specs/frames/README.md](../../specs/frames/README.md), the frame snapshots
- [AGENTS.md](../../../AGENTS.md), the build, test, and emulator commands
