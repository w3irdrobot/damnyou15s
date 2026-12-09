# Backup format

The manual export (D-013) is one UTF-8 JSON document. It holds every table in
the Room database and the three settings. Android's system backup is separate:
the manifest's `data_extraction_rules` and `fullBackupContent` include the
SQLite file and both DataStore files, for cloud backup and device transfer.

## Envelope

```json
{
  "format": "damnyou15s",
  "version": 1,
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
- `version` is the format version. This build writes and reads version `1`.
  Any other version is refused before the contents are decoded.
- `exportedAt` is the export time in epoch milliseconds. It is informational.
- Every field shown above is required, including empty arrays. Unknown fields
  are refused, so a file from a different shape cannot be mistaken for this
  one.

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

### `workouts` — `Workout`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `startedAt` | epoch milliseconds | When the workout began. |
| `endedAt` | epoch milliseconds or null | Null for the one active workout. |
| `note` | string or null | The workout's note. |

### `workoutMovements` — `WorkoutMovement`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `workoutId` | integer | References `workouts.id`. |
| `movementId` | integer | References `movements.id`. |
| `position` | integer, 1-based | Order within the workout. |
| `note` | string or null | The movement's note within this workout. |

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

Which fields are set follows the movement's `kind`; a distance or timed set
may have all of them null, which the app shows as done (D-020).

### `bodyWeights` — `BodyWeight`

| Field | Type | Meaning |
| --- | --- | --- |
| `id` | integer | Primary key. |
| `measuredAt` | epoch milliseconds | When the weight was measured. |
| `weightGrams` | integer | Body weight in grams. |

## What a restore accepts

The whole file is parsed and validated before anything is written:

- the envelope's `format` and `version`;
- every required field, enum value, and timestamp;
- settings in their valid ranges;
- positive, unique ids in every table;
- one `builtinId` per bundled movement, and `builtinId` present exactly when
  `isCustom` is false;
- a distance scale exactly for distance movements;
- references: every `workoutId`, `movementId`, and `workoutMovementId` names
  a row in the file;
- at most one workout with a null `endedAt`;
- nonnegative set values, positive body weights, positions of at least 1,
  and no movement twice in one workout.

A truncated file, a wrong version, malformed JSON, a missing field, or any
failed check is refused with a message and leaves the database and settings
as they were.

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