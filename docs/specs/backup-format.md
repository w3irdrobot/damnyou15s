# Backup format

The manual export (D-013) is one UTF-8 JSON document. It holds every table in
the Room database and the three settings. Android's system backup is separate:
the manifest's `data_extraction_rules` and `fullBackupContent` include the
SQLite file and both DataStore files, for cloud backup and device transfer.

## Envelope

```json
{
  "format": "damnyou15s",
  "version": 2,
  "exportedAt": 1767225600000,
  "settings": { "weightUnit": "LB", "distanceUnit": "MI", "defaultRestSeconds": 120 },
  "movements": [],
  "workouts": [],
  "workoutMovements": [],
  "sets": [],
  "bodyWeights": []
}
```

- `format` is always `damnyou15s`. A JSON file without it is not a backup.
- `version` is the format version. This build writes version `2` and reads
  versions `1` and `2` (D-037). Any other version is refused before the
  contents are decoded.
- `exportedAt` is the export time in epoch milliseconds. It is informational.
- Every field defined by the file's version is required, including empty
  arrays. Unknown fields are refused, so a file from a different shape cannot
  be mistaken for this one — including version 2 fields inside a version 1
  file.

### Versions

Version `2` adds `supersetGroup` to `workoutMovements` and `type` to `sets`.
Both fields are required in a version `2` file.

Version `1` files omit both fields. When a version `1` file is restored, every
workout movement gets a null `supersetGroup` and every set gets type `NORMAL`.
Every other table and setting has the same shape in both versions.

Timestamps are epoch milliseconds and the numeric values are the canonical
stored units: grams, millimeters, and seconds (D-004, D-023). The file is not
a display format; unit settings do not convert anything in it.

## Settings

| Field | Values | Meaning |
| --- | --- | --- |
| `weightUnit` | `LB`, `KG` | Weight display and entry unit. |
| `distanceUnit` | `MI`, `KM` | Long-distance unit. A movement's `distanceScale` picks ft or m for the short scale. |
| `defaultRestSeconds` | 1–359999 | Rest a newly logged set starts from. |

A missing setting on the phone means the default, and an export writes the
effective value, so restoring writes these keys explicitly.

## Tables

Each array is the named Room table ordered by `id`. Ids are the database's
ids. They are preserved on restore so the references below keep pointing at
the same rows, which is what makes an export/restore row-for-row identical.

### `movements` — `Movement`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `name` | string | Display name; custom names keep their case. |
| `kind` | `WEIGHT_REPS`, `DISTANCE`, `TIME` | Which values a set records. |
| `distanceScale` | `LONG`, `SHORT`, or null | Set for distance movements, null otherwise. |
| `builtinId` | string or null | The bundled catalog's id for a bundled movement; null for a custom one. |
| `isCustom` | boolean | True for a movement the user or the StrengthLog import created. |

Every movement row is written. Bundled movements are identified by
`builtinId`, not by name: that is the stable reference to the catalog entry,
and the unique index is on it. Custom movements have a null `builtinId` and
carry their own name, kind, and scale. The name, kind, and scale are written
for bundled rows too, so a kind or scale the user changed is restored as it
was rather than reset to the catalog's value. A later catalog seed inserts
only `builtinId`s that are not already present, so it does not overwrite the
restored rows.

Restore does not enforce those conventions. Early versions wrote every picked
movement as `isCustom: false` with no `builtinId`, and updated installs still
hold those rows; they are restored as they are. A row may likewise carry a
`builtinId` on a custom movement, or a `distanceScale` that does not match its
`kind`. The only `builtinId` rule is the database's unique index: two rows may
not share a non-null value.

### `workouts` — `Workout`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `startedAt` | epoch milliseconds | When the workout began. |
| `endedAt` | epoch milliseconds or null | Null for an active workout. |
| `note` | string or null | The workout's note. |

A Stop with the device clock set back before the workout began wrote an end
before the start. Restore keeps both timestamps exactly as the file has them,
so those rows round-trip too.

### `workoutMovements` — `WorkoutMovement`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `workoutId` | integer | References `workouts.id`. |
| `movementId` | integer | References `movements.id`. |
| `position` | integer, 1-based | Order within the workout. |
| `note` | string or null | The movement's note within this workout. |
| `supersetGroup` | integer or null | Group number shared by neighboring movements in a superset within this workout (D-037); null outside a superset. Version 2 only; version 1 restores as null. |

### `sets` — `SetEntry`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `workoutMovementId` | integer | References `workoutMovements.id`. |
| `position` | integer, 1-based | Order within the movement. |
| `loggedAt` | epoch milliseconds | When the set was logged. |
| `weightGrams` | integer or null | Added weight; null is a bodyweight set. |
| `reps` | integer or null | Repetitions. |
| `distanceMm` | integer or null | Distance in millimeters. |
| `durationSeconds` | integer or null | Duration in seconds. |
| `type` | `NORMAL`, `DROP` | Set type (D-037). Version 2 only; version 1 restores as `NORMAL`. |

Which fields are set follows the movement's `kind`; a distance or timed set
may have all of them null, which the app shows as done (D-020).

### `bodyWeights` — `BodyWeight`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `measuredAt` | epoch milliseconds | When the weight was measured. |
| `weightGrams` | integer | Body weight in grams. |

## What a restore accepts

The whole file is parsed and checked before anything is written. The checks
are the ones the database itself needs, so a file is refused only when it is
not a backup, is damaged, or cannot be stored:

- the envelope's `format` and `version`;
- every required field and enum value (unknown fields are refused too);
- settings in the ranges `UnitSettings` can store;
- nonzero, unique ids in every table (Room reads id 0 as "generate a new
  id", so such a row could not be restored as itself), and at most one row
  for each non-null `builtinId`, which is the table's unique index;
- references: every `workoutId`, `movementId`, and `workoutMovementId` names
  a row in the file, so the foreign keys hold.

Everything else is stored exactly as written, even when today's screens would
not produce it: an end before its start, several active workouts, blank names,
negative ids, any integer position, any combination of `isCustom`, `builtinId`,
`kind` and `distanceScale`, a movement twice in one workout, zero or negative
set and body-weight values, a `DROP` set on a distance or timed movement, and
any integer `supersetGroup` (negative, scattered, or unshared). This is
deliberate. The app's own history contains rows the current UI no longer
writes — early picker movements have no `builtinId`, and a Stop with the clock
set back wrote an end before the start — and refusing those rows would make the
whole backup unrecoverable.

A truncated file, a wrong version, malformed JSON, a missing field, a zero or
duplicate id, a duplicate `builtinId`, a broken reference, or an
out-of-range setting is refused with a message and leaves the database and
settings as they were.

## What a restore does

After the confirmation, one Room transaction deletes every row in all five
tables and inserts the file's rows with their ids. Foreign keys are enforced,
so the inserts run movements and workouts first, then workout movements, then
sets. The settings are then replaced in one DataStore edit. If the database
transaction fails, it rolls back and the settings are not touched; if the
settings edit fails after the database was replaced, the previous rows and
settings are put back before the error is reported.

Pending Undo offers and the movement kind lock are in memory only and are
not part of the file. A restore advances an in-memory generation, so an
Undo offer made before the restore cannot write its captured rows back into
the restored log.