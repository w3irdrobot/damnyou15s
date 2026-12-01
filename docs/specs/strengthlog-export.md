# StrengthLog export format report

## Evidence labels and scope

- **[V]** means directly verified from the supplied files, including observed lexical forms, field positions, counts, and relationships between rows.
- **[I]** means inferred from field names, conventional notation, relationships between the two exports, or observed data patterns. These points are not guaranteed by the files alone.
- A label on a table or section applies to every statement in it unless a cell carries its own label. All blocks labeled **Synthetic** contain invented values by definition.
- **[V]** No real workout titles, timestamps, performance readings, body measurements, comments, or notes are reproduced below. Exercise names and measurement type names are retained because they are required for matching. Required schema vocabulary and aggregate counts are also retained. Every example timestamp and numeric reading is invented.
- **[V]** Both source files were read without modification. No parser or application code is included in this report.

# 1. `strengthlogexport.csv`

## 1.1 Container format

The following table is entirely **[V]**.

| Property | Observed format |
|---|---|
| File type | Comma-separated CSV text. |
| Encoding | 7-bit ASCII, and therefore also valid UTF-8. No byte-order mark. No non-ASCII bytes occur. |
| Header | Exactly one unquoted header record, given verbatim in the schema below. |
| Preamble | None. The header is the first record; there are no metadata or comment lines before it. |
| Delimiter | Comma (`,`). |
| Record separator | CRLF (`\r\n`) between records. |
| Final separator | None: the last data record is not followed by CR or LF. |
| Record counts | 1 header plus 1,339 set records. Those sets form 47 workout groups. |
| Blank records | None. |
| Fields per record | Exactly 23 in every record, including the header. |
| Quoting | Minimal RFC-4180-style double quoting: a field containing a comma is enclosed in `"`; other observed fields are not quoted. Empty fields are truly empty between delimiters, not `""`. Re-encoding the parsed records with minimal double quoting and CRLF reproduces the source bytes exactly. |
| Embedded newlines or quotes | None occur in any parsed value, so their source-specific escaping is not exercised. |
| Whitespace | No field has leading or trailing whitespace padding. Spaces inside names are meaningful. |

- **[I]** Use a normal CSV reader with comma delimiter and double-quote handling. For future exports, the conventional escape for an embedded double quote should be treated as two double quotes (`""`), but that behavior cannot be verified from these bytes because no value contains a quote.
- **[V]** The header contains the exact name `calories` twice, at positions 12 and 22. A dictionary keyed only by header name can overwrite or conflate one of them; positional handling is required.

## 1.2 Complete schema

Positions are 1-based. The observed types, emptiness, and repetition facts in this table are **[V]**; semantic interpretations carry separate labels where needed.

| # | Exact header | Observed type / lexical form | Can be empty? | Meaning and important behavior |
|---:|---|---|---|---|
| 1 | `workout` | String | No | **[I]** Workout title. **[V]** Repeated on every set of a workout and reused by different workouts, so it is not a unique ID. |
| 2 | `start` | 13-digit unsigned integer | No | **[I]** Workout start as Unix epoch milliseconds. **[V]** Repeated identically across a workout's rows. |
| 3 | `end` | 13-digit unsigned integer | No | **[I]** Workout end as Unix epoch milliseconds, not a duration. **[V]** Repeated identically across a workout's rows and always later than `start`. |
| 4 | `exercise` | String | No | Exercise name exactly as entered. Matching is case- and punctuation-sensitive if exact source spelling is required. |
| 5 | `specialset` | String token | Yes | Set-group marker. Observed nonempty tokens are exactly `emom`, `round`, and `superset`; empty means no such marker is recorded. |
| 6 | `weight` | Base-10 integer | Yes | **[I]** External weight/load for a set. It is populated for every weight × reps row and absent for all bodyweight, distance, and timed shapes. Unit is not stated in this file. |
| 7 | `bodyweight` | Base-10 integer or decimal | Yes | **[I]** Bodyweight snapshot associated with a bodyweight, feet-distance, or bodyweight-timed set. Decimal values use a dot and one fractional digit. Zero is sometimes present and is not the same as empty. |
| 8 | `extraWeight` | Base-10 integer | Yes | **[I]** Additional load beyond bodyweight. It may be positive, zero, or empty. A populated zero is common and normally denotes no added load; an empty value is a different observed representation. |
| 9 | `distanceFT` | Base-10 integer | Yes | Distance associated with the feet-based set shape. **[I]** `FT` means feet. **[V]** Every populated value in this export is zero. |
| 10 | `distanceMI` | Base-10 integer | Yes | Distance associated with the miles/duration/calories shape. **[I]** `MI` means miles. **[V]** Every populated value in this export is zero. |
| 11 | `reps` | Base-10 integer | Yes | Repetition count. All populated values are positive integers. It is empty for timed and distance-only shapes. |
| 12 | `calories` | Base-10 integer | Yes | **[I]** Per-set calorie value. **[V]** This is the first `calories` column. It is populated only in the `Walking` miles/duration/calories shape, and all three populated values are zero. |
| 13 | `time` | `HH:MM:SS` string | Yes | **[I]** Set/activity duration, not wall-clock time and not a dedicated rest field. **[V]** Exactly two digits occur in each component; all observed hour components are `00`. Zero duration (`00:00:00`) also occurs. |
| 14 | `warmup` | Lowercase `true` or `false` | No | Warm-up marker. Seventeen rows are `true`; all others are `false`. |
| 15 | `max` | Lowercase boolean form; only `false` observed | No | Per-set `max` marker. No `true` example exists, so the precise app-level meaning is not established by this file. |
| 16 | `fail` | Lowercase boolean form; only `false` observed | No | **[I]** Failure marker. **[V]** Every row is `false`. |
| 17 | `checked` | 13-digit unsigned integer or empty | Yes | **[I]** Set completion/check timestamp as Unix epoch milliseconds; despite the header, it is not a boolean. **[V]** Four rows are empty. Every populated value is unique and lies between that row's `start` and `end`, inclusive. |
| 18 | `setComment` | String | Yes | **[I]** Per-set comment/notes. **[V]** Empty on all 1,339 rows, so quoting and multiline-note behavior are not exercised. |
| 19 | `workoutComment` | String | Yes | **[I]** Workout-level comment/notes. **[V]** Empty on all 1,339 rows. |
| 20 | `form` | Base-10 integer | Yes | **[I]** Workout-level `form` metric; its scale and units are not stated and should not be assumed to be RPE. **[V]** Within any one workout it is either populated with the same value on every row or empty on every row. |
| 21 | `sleep` | Base-10 integer | Yes | **[I]** Workout-level sleep metric; scale and units are not stated. **[V]** Within any one workout it is either constant on every row or empty on every row. |
| 22 | `calories` | Base-10, one-digit integer in this export | Yes | This is the second `calories` column and is workout-level, repeated or empty consistently across a workout. **[V]** Its observed values are single-digit integers, unlike a plausible energy total. **[I]** Its precise meaning is ambiguous from the export; do not merge it with position 12 or assume it is kcal without external app documentation. |
| 23 | `stress` | Base-10 integer | Yes | **[I]** Workout-level stress metric; scale and units are not stated. **[V]** Within any one workout it is either constant on every row or empty on every row. |

## 1.3 Dates, times, numbers, and units

- **[V]** There are no human-readable calendar dates or local time strings. Every nonempty `start`, `end`, and `checked` value is exactly 13 ASCII digits. No separate timezone or numeric offset field exists.
- **[I]** These 13-digit values are Unix epoch milliseconds. An epoch timestamp identifies an absolute instant; the export itself supplies neither a display timezone nor a local offset. Workout duration can be derived as the difference between `end` and `start` in milliseconds.
- **[V]** `time` is zero-padded `HH:MM:SS`, with valid minute and second components. It is a separate duration representation, not an epoch timestamp.
- **[I]** Based on its use for timed exercises and `Walking`, `time` is an activity/set duration. There is no evidence that it represents rest time.
- **[V]** The decimal separator is a dot (`.`). Decimals have one fractional digit in this file. Integers contain only digits. No thousands separators, exponent notation, leading plus signs, `NaN`, or infinity tokens occur. Empty numeric fields have no characters; zero is written `0`.
- **[V]** `weight`, `extraWeight`, both distance fields, reps, both calorie fields, and the workout-level integer metrics are lexically integers in this export. This is an observation, not proof that future exports cannot contain decimal loads or distances.
- **[V]** No unit column accompanies workout set rows. The abbreviations `FT` and `MI` in the distance headers are the only explicit unit-like tokens in this file.
- **[I]** `bodyweight` is in pounds, consistent with the explicitly `lb` bodyweight records in the measurements export and the matching domain of values. `weight` and `extraWeight` are also very likely pounds in this export, but that unit is not stated in the workout bytes and should be treated as an import configuration or verified app setting rather than a guaranteed per-row fact.
- **[I]** Repetitions are unitless counts, `distanceFT` is feet, and `distanceMI` is miles. The first `calories` field probably represents kilocalories by convention, but its unit is not written and all populated examples are zero. No reliable unit can be assigned to the second, workout-level `calories` field from this data.

## 1.4 Workout, exercise, and set boundaries

- **[V]** One CSV data record is exactly one set. There is no separate workout table, exercise table, set number, exercise-instance ID, or set ID column.
- **[V]** A workout's `(workout, start, end)` tuple is repeated on each of its rows. The 47 unique tuples form 47 contiguous blocks; no tuple closes and later reopens. A change in this tuple therefore marks a workout boundary in this file.
- **[I]** Use the full repeated tuple, not `workout` alone, as the workout identity for this export. Reusing only the title will merge distinct sessions. The same `(start, end)` pair also uniquely identifies a workout here, but retaining the title in the key is safer and preserves all available identity information.
- **[V]** Workout-level `workoutComment`, `form`, `sleep`, position-22 `calories`, and `stress` repeat consistently within a workout. The comment is always empty here; the other fields may be populated or empty per workout.
- **[V]** Workouts appear in nonincreasing `start` order globally. Importers should preserve input order rather than require chronological input.
- **[V]** `exercise` on a set row names the exercise. A change in workout tuple or exercise name ends the current same-name exercise run. However, supersets and rounds interleave different exercise names, and the same exercise can occur in several separated runs within one workout. Thus a contiguous run is not necessarily an entire logical exercise session.
- **[I]** Preserve the exercise name on every set and retain row order plus `specialset`; do not merge all same-name sets in a workout unless the importer deliberately wants exercise-level aggregation. Exact reconstruction of logical exercise instances is impossible from a dedicated ID because none exists.
- **[V]** Every nonempty `specialset` token is written separately on each member row, including alternating superset/circuit rows. It is a category marker, not a unique group identifier.
- **[V]** File order is not universally `checked` order: 10 workout groups contain at least one inversion when consecutive nonempty `checked` timestamps are compared. Four rows have no `checked` value at all.
- **[I]** Input row order is the only universal ordering information for all rows. `checked` can supplement it as an observed completion instant when present, but missing values and inversions mean it is not a safe sole sort key or boundary marker.

## 1.5 Set kinds and exact field-presence shapes

The following table is entirely **[V]**. The eight metric fields are considered in this exact order: `weight`, `bodyweight`, `extraWeight`, `distanceFT`, `distanceMI`, `reps`, position-12 `calories`, `time`. Fields not listed as populated for a shape are empty on every row of that shape.

| Code | Sets | Kind | Exact populated fields among the eight metric fields | Notes |
|---|---:|---|---|---|
| `W` | 1,163 | External weight × reps | `weight`, `reps` | `bodyweight` and `extraWeight` are empty. Three `Calf Raise in Leg Press` rows have zero weight. |
| `BW-EW` | 145 | Bodyweight × reps with `extraWeight` field present | `bodyweight`, `extraWeight`, `reps` | `weight` is empty. `extraWeight` can be zero or positive; bodyweight can also be zero. |
| `BW` | 9 | Bodyweight × reps with `extraWeight` absent | `bodyweight`, `reps` | Both `weight` and `extraWeight` are empty. This is the other observed bodyweight-with-no-added-weight representation. |
| `DFT` | 12 | Bodyweight plus distance in feet; no reps or duration | `bodyweight`, `distanceFT` | All use `Walking Lunges (distance, not reps)`, all carry `superset`, and every recorded distance is zero. |
| `T` | 7 | Bodyweight timed set | `bodyweight`, `extraWeight`, `time` | Reps are empty. Three are `Plank`; four are `Flutter Kicks`. All four `Flutter Kicks` durations are zero. |
| `DMI-T-C` | 3 | Distance in miles + duration + per-set calories | `distanceMI`, position-12 `calories`, `time` | All use `Walking`; weight, bodyweight, extra weight, feet, and reps are empty. Every recorded distance and calorie value is zero. Two of the three `checked` fields are empty. |

- **[V]** These six patterns account for every one of the 1,339 set rows; no other combination of these eight fields occurs.
- **[I]** Classify sets by populated fields, not only by exercise name. Names are user-facing matching keys, while the shape determines which metrics exist. Keep `extraWeight` even when `weight` is empty, because it can represent added resistance on a bodyweight set.

### Invented full-row examples, one for each observed kind

These rows are **Synthetic**. They use the exact 23-column order above, with invented titles, timestamps, and readings and real exercise names. The header is omitted only to avoid repetition.

**`W` — external weight × reps; this one also demonstrates `warmup=true`:**

```csv
"Example Workout, A",1900000000000,1900003600000,Squat,,60,,,,,8,,,true,false,false,1900000001000,,,6,7,5,4
```

**`BW-EW` — bodyweight × reps with positive added weight:**

```csv
"Example Workout, A",1900000000000,1900003600000,Pull-Up,,,150.0,10,,,6,,,false,false,false,1900000002000,,,6,7,5,4
```

**`BW` — bodyweight × reps with `extraWeight` empty:**

```csv
"Example Workout, A",1900000000000,1900003600000,Air Squat,,,155.5,,,,20,,,false,false,false,1900000003000,,,6,7,5,4
```

**`DFT` — bodyweight plus distance in feet, with no reps or `time`:**

```csv
"Example Workout, A",1900000000000,1900003600000,"Walking Lunges (distance, not reps)",superset,,155.5,,40,,,,,false,false,false,1900000004000,,,6,7,5,4
```

**`T` — bodyweight timed set:**

```csv
"Example Workout, A",1900000000000,1900003600000,Plank,,,150.0,0,,,,,00:00:45,false,false,false,1900000005000,,,6,7,5,4
```

**`DMI-T-C` — miles + per-set calories + duration:**

```csv
"Example Workout, A",1900000000000,1900003600000,Walking,,,,,,1,,180,00:25:00,false,false,false,1900000006000,,,6,7,5,4
```

## 1.6 Warm-ups, special groups, RPE, rest, and notes

- **[V]** `warmup` is the explicit warm-up field and is present on every row as lowercase `true` or `false`; 17 rows are marked `true`.
- **[V]** `specialset` has exactly three nonempty values. Aggregate occurrences are `emom`: 15 rows, `round`: 48 rows, and `superset`: 218 rows. The remaining 1,058 rows are empty in this field.
- **[I]** `superset` marks superset membership, `round` marks circuit/round membership, and `emom` is the conventional “every minute on the minute” marker. No unique superset/circuit ID or EMOM interval seconds are supplied.
- **[V]** There is no column named `rpe`, `rir`, or any explicit rest-time column. `time` belongs to timed/distance set shapes and should not be reinterpreted as rest. No RPE values can be recovered from a dedicated field in this export.
- **[I]** The integer `form`, `sleep`, position-22 `calories`, and `stress` fields should remain distinct workout-level metrics rather than being silently mapped to RPE or rest.
- **[V]** `setComment` and `workoutComment` exist in every row but are entirely empty. The file provides no observed example of nonempty notes, escaped quotes in notes, or multiline notes.

## 1.7 Complete exercise inventory

All entries in this table are **[V]**. Names are exact, including capitalization, hyphens, parentheses, and commas. Set counts sum to 1,339 across 94 distinct names. Kind codes are defined in section 1.5. The last column records every nonempty `specialset` token observed for that exercise; “empty” means no nonempty marker occurs for that exercise.

| Exercise (exact spelling) | Set count | Set kind(s) | `specialset` observed |
|---|---:|---|---|
| Air Squat | 8 | BW | `superset` |
| Arnold Press | 4 | W | empty |
| Bar Dip | 29 | BW-EW | `superset` |
| Barbell Row | 23 | W | empty |
| Barbell Walking Lunges | 4 | W | empty |
| Belt Squat | 23 | W | empty |
| Bench Press | 15 | W | empty |
| Bicycle Crunch | 4 | BW-EW | empty |
| Bulgarian Split Squat | 8 | W | empty |
| Bulgarian Split Squat (Bodyweight) | 25 | BW-EW | `superset` |
| Cable Chest Press | 5 | W | empty |
| Cable Close-Grip Seated Row | 4 | W | empty |
| Cable Curl With Rope | 4 | W | `superset` |
| Cable Front Raise | 4 | W | `superset` |
| Cable Lateral Raise | 12 | W | `superset` |
| Cable Wide Grip Seated Row | 4 | W | empty |
| Calf Raise in Leg Press | 3 | W | empty |
| Chin-Up | 3 | BW-EW | empty |
| Crunch | 4 | BW-EW | empty |
| Deadlift | 10 | W | empty |
| Dumbbell Chest Press | 37 | W | empty |
| Dumbbell Curl | 19 | W | `superset` |
| Dumbbell Front Raise | 29 | W | `superset` |
| Dumbbell Lateral Raise | 54 | W | `round` |
| Dumbbell Lunge | 8 | W | empty |
| Dumbbell Rear Delt Row | 6 | W | empty |
| Dumbbell Romanian Deadlift | 8 | W | `superset` |
| Dumbbell Seated Triceps Extension | 12 | W | empty |
| Dumbbell Shoulder Press | 19 | W | `superset` |
| Dumbbell Shrug | 20 | W | `superset` |
| Dumbbell Upright Row | 4 | W | empty |
| EZ Curl | 9 | W | `superset` |
| Face Pull | 4 | W | `round` |
| Flutter Kicks | 4 | T | empty |
| Flywheel Bent Over Row | 4 | W | empty |
| Glute Ham Slider Curl | 10 | BW-EW | empty |
| Goblet Squat | 4 | W | empty |
| Hack Squat Machine | 4 | W | empty |
| Hammer Curl | 33 | W | `superset` |
| Hanging Knee Raise | 4 | BW-EW | `superset` |
| Hanging Leg Raise | 8 | BW-EW | `superset` |
| High Pull | 19 | W | `round`, `superset` |
| Incline Dumbbell Curl | 4 | W | empty |
| Incline Dumbbell Press | 10 | W | empty |
| Incline Machine Chest Press | 45 | W | `round` |
| Kettlebell Row | 12 | W | empty |
| Kneeling Ab Wheel | 4 | BW-EW | empty |
| Kneeling One-Arm Lat Pulldown | 4 | W | empty |
| Lat Pulldown | 59 | W | `round`, `superset` |
| Lat Pulldown With Supinated Grip | 22 | W | empty |
| Leg Extension | 46 | W | `superset` |
| Leg Press | 26 | W | empty |
| Lying Biceps Cable Curl on Bench | 4 | W | empty |
| Lying Leg Curl | 31 | W | `superset` |
| Lying Triceps Extension with EZ bar | 4 | W | `superset` |
| Machine Shoulder Press | 38 | W | `round` |
| One-Arm Cable Row | 9 | W | empty |
| One-Legged Leg Press | 3 | W | empty |
| Overhead Cable Triceps Extension | 4 | W | empty |
| Overhead Cable Triceps Extension from Upper Position | 4 | W | empty |
| Overhead Press | 26 | W | empty |
| Plank | 3 | T | empty |
| Pull-Up | 3 | BW-EW | empty |
| Pull-Up With a Neutral Grip | 10 | BW-EW | empty |
| Push-Up | 33 | BW-EW | `emom`, `round`, `superset` |
| Resistance Band Lateral Raise | 4 | W | empty |
| Reverse Crunch | 4 | BW-EW | empty |
| Reverse Dumbbell Flyes | 4 | W | `round` |
| Reverse Dumbbell Flyes on Incline Bench | 5 | W | empty |
| Reverse Hyperextension | 24 | W | `superset` |
| Romanian Deadlift | 42 | W | empty |
| Rope Lat Pulldown | 12 | W | empty |
| Safety Bar Squat | 15 | W | empty |
| Seated Cable Chest Fly | 4 | W | empty |
| Seated Dumbbell Shoulder Press | 14 | W | empty |
| Seated Machine Row | 10 | W | `round` |
| Seated Reverse Dumbbell Flyes | 4 | W | empty |
| Seated Smith Machine Shoulder Press | 27 | W | empty |
| Smith Machine Bench Press | 56 | W | empty |
| Smith Machine Bent Over Row | 8 | W | `superset` |
| Smith Machine Incline Bench Press | 15 | W | empty |
| Smith Machine One-Handed Row | 8 | W | empty |
| Smith Machine Shrug | 26 | W | `round`, `superset` |
| Squat | 38 | W | empty |
| Standing Cable Chest Fly (Middle Position) | 8 | W | `superset` |
| Standing Cable Chest Fly (Upper Position) | 29 | W | `round`, `superset` |
| Straight Arm Lat Pulldown | 4 | W | empty |
| T-Bar Row | 15 | W | empty |
| TRX Row | 4 | BW-EW | empty |
| Triceps Bodyweight Extension | 1 | BW | empty |
| Triceps Pushdown With Bar | 12 | W | `superset` |
| Triceps Pushdown With Rope | 12 | W | empty |
| Walking | 3 | DMI-T-C | empty |
| Walking Lunges (distance, not reps) | 12 | DFT | `superset` |

## 1.8 Irregularities and compatibility traps

The following findings are entirely **[V]**, except the final handling recommendations, which are marked **[I]**.

| Finding | Exact observation |
|---|---|
| Duplicate header | `calories` occurs at positions 12 and 22. Position 12 is per-set and appears in `DMI-T-C`; position 22 is workout-level and contains one-digit integers when populated. |
| Missing set timestamps | Four rows have empty `checked`: one `Glute Ham Slider Curl` (`BW-EW`), one `Dumbbell Seated Triceps Extension` (`W`), and two `Walking` (`DMI-T-C`). They occur in four different workouts. All other core workout fields and flags remain present. |
| Zero external weight | Three rows, all `Calf Raise in Leg Press`, have `weight=0` rather than an empty field. |
| Zero bodyweight | Twelve rows have `bodyweight=0`: four `Hanging Knee Raise`, four `Hanging Leg Raise`, and four `Flutter Kicks`. Zero must not be confused with an empty bodyweight. |
| Zero added weight | 136 of the 152 populated `extraWeight` fields are zero. The other 16 are positive. Nine bodyweight-reps rows instead leave `extraWeight` completely empty, so both populated-zero and empty representations occur. |
| Zero feet distance | All 12 populated `distanceFT` values are zero. The field still distinguishes the `DFT` shape even though it supplies no usable nonzero distance in this export. |
| Zero miles and set calories | In all three `DMI-T-C` rows, both `distanceMI` and position-12 `calories` are zero. Duration is populated, and two of these rows also lack `checked`. |
| Zero duration | Four rows have `time=00:00:00`, all `Flutter Kicks`. No other `time` value is zero. |
| Partial workout metadata | `form`, `sleep`, position-22 `calories`, and `stress` vary between fully populated, partially populated, and wholly empty workouts. For any one field within a workout, values are not mixed: it is either constant on every row or empty on every row. |
| Nonmonotonic set timestamps | Ten workout groups have at least one `checked` inversion relative to input order. This is a real ordering irregularity, not a malformed CSV record. |
| Duplicate rows | No exact duplicate data records exist when all 23 fields are compared. Repeated exercise/load/rep combinations occur with different `checked` values or at different row positions. |
| Blank or short records | No blank records, multiline records, records with fewer than 23 fields, or records with more than 23 fields exist. |
| Negative or otherwise invalid numbers | No negative numeric values occur. No populated reps value is zero, all `end` values are later than `start`, and every populated `checked` lies in its workout interval. |
| Old/new format drift | No alternative delimiter, header layout, timestamp width, decimal separator, or boolean spelling occurs between earlier and later portions of the file. Variation is in field emptiness and zero placeholders, not in the underlying CSV grammar. |

- **[I]** Preserve zero and empty as different states. A parser that treats every zero as missing will reject or alter real set shapes, while a parser that treats every empty metric as zero will invent readings. Given the zero-only distance/calorie fields, import those values literally and let later validation decide whether they are useful.
- **[I]** Do not require `checked`, workout readiness fields, comments, or `extraWeight` to be present. Do not discard rows merely because a distance or duration is zero; recognizing the row shape and retaining the source values are separate concerns.

# 2. `measurementsexport.csv`

## 2.1 Container format

The following table is entirely **[V]**.

| Property | Observed format |
|---|---|
| File type | Comma-separated CSV text. |
| Encoding | 7-bit ASCII, and therefore valid UTF-8. No byte-order mark or non-ASCII bytes. |
| Header | Exactly one unquoted header: `type,timestamp,value,unit`. |
| Preamble | None. The header is the first record. |
| Delimiter | Comma (`,`). |
| Record separator | CRLF (`\r\n`) between records. |
| Final separator | None: the last data record has no trailing CR or LF. |
| Record counts | One header plus 17 data records. |
| Fields per record | Exactly four in every record. |
| Quoting | No value requires quoting in this export. Minimal CSV re-encoding reproduces the source exactly. Empty fields would be empty between commas, but none occur here. |
| Blank / multiline records | None. Embedded quote characters also do not occur. |

- **[I]** As with the workout file, use ordinary comma-delimited CSV with double-quote support for compatibility, even though the current measurement values need no quotes. Embedded-quote and multiline behavior cannot be verified from this file.

## 2.2 Complete schema

Observed types and presence are **[V]**; interpretation of the timestamp is **[I]** as noted.

| # | Exact header | Observed type / lexical form | Can be empty? | Meaning |
|---:|---|---|---|---|
| 1 | `type` | Lowercase string token | No | Measurement type. Exactly `bodyweight`, `height`, or `waist` occurs. This field selects the measurement meaning. |
| 2 | `timestamp` | 13-digit unsigned integer | No | **[I]** Measurement instant as Unix epoch milliseconds. **[V]** Every row has exactly 13 digits and every timestamp is unique. |
| 3 | `value` | Base-10 integer or decimal | No | Measurement magnitude. Decimal values use a dot and one fractional digit; no thousands separator or exponent notation occurs. |
| 4 | `unit` | Lowercase string token | No | Explicit unit for `value`. `bodyweight` uses `lb`; both `height` and `waist` use `in`. |

- **[V]** No timezone or offset is present as a separate field or suffix. The numeric timestamp itself has no explicit zone notation.
- **[I]** Convert the epoch-millisecond instant directly, then apply a display timezone only if the importing application needs local presentation. The unit is per row and does not need to be inferred for measurements.

## 2.3 Measurement types and bodyweight selection

The following type counts and mappings are entirely **[V]**.

| Exact `type` value | Row count | Unit on those rows | Import handling requested |
|---|---:|---|---|
| `bodyweight` | 11 | `lb` | Import these rows. |
| `height` | 1 | `in` | Recognize and skip for the bodyweight-only importer. |
| `waist` | 5 | `in` | Recognize and skip for the bodyweight-only importer. |

- **[V]** A bodyweight row is identified by the first field, `type`, having the exact lowercase value `bodyweight`. Its timestamp is in field 2 (`timestamp`), its numeric magnitude in field 3 (`value`), and its explicit unit in field 4 (`unit`), which is `lb` on every such row here.
- **[I]** Match the type exactly rather than searching other fields or inferring from `lb`. Validate or preserve the per-row unit during import so a future differently unitized row is not silently interpreted as pounds.
- **[V]** Records occur in three contiguous type blocks: all `bodyweight`, then `height`, then `waist`. Timestamps ascend within each type block, but the file as a whole is not globally sorted by timestamp.
- **[I]** The bodyweight-only importer should filter by `type` independently of physical row position and should not assume global timestamp ordering.

## 2.4 Measurement irregularities

The following findings are all **[V]**.

- There are no blank records, duplicate records, short/long records, missing fields, multiline fields, zero values, or negative values among the 17 data rows.
- Every measurement type has one consistent explicit unit in this file, every value is numeric, and every timestamp has the same 13-digit form.
- There is no observed old-versus-new change in delimiter, header, timestamp format, decimal format, or unit spelling.
- The only ordering trap is that different measurement types share the file and make global timestamps nonmonotonic at type-block transitions; this does not make any individual record malformed.

# 3. Synthetic samples in the original formats

## 3.1 Structural fidelity note

- **[V]** The samples use the exact original headers, column order, comma delimiters, minimal quoting, empty-field representation, lowercase booleans, 13-digit timestamp shape, decimal notation, duration notation, real exercise-name spellings where applicable, and measurement type/unit tokens.
- **Synthetic:** Every workout title, timestamp, numeric reading, and workout metric in these blocks is invented. No notes from the source are reproduced. Exercise names are real only to make matching tests realistic.
- **[V]** The workout sample has three workout groups and covers all six set shapes; all three `specialset` tokens; both warm-up boolean states; positive, zero, and empty `extraWeight`; zero weight/bodyweight/distances/set calories/duration; missing `checked`; nonmonotonic `checked`; reused workout titles with different start/end tuples; and fully, partially, and wholly empty workout-level metrics. It intentionally adds no negative values, exact duplicate rows, blank records, or ragged rows because none occur in the source.
- **[I]** When materializing either fenced block as a standalone CSV test fixture, join its records with CRLF and put no line terminator after the final data record. The line break needed before a Markdown closing fence is framing, not an additional CSV record or required final CRLF. With that convention, the record bytes and file structure match the observed originals.

## 3.2 Synthetic `strengthlogexport.csv`

```csv
workout,start,end,exercise,specialset,weight,bodyweight,extraWeight,distanceFT,distanceMI,reps,calories,time,warmup,max,fail,checked,setComment,workoutComment,form,sleep,calories,stress
"Synthetic Workout, A",1900000000000,1900003600000,Squat,,45,,,,,5,,,true,false,false,1900000060000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Squat,,0,,,,,8,,,false,false,false,1900000120000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Bulgarian Split Squat (Bodyweight),superset,,155.5,0,,,8,,,false,false,false,1900000180000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Leg Extension,superset,70,,,,,12,,,false,false,false,1900000181000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Pull-Up,emom,,150.0,10,,,6,,,false,false,false,1900000240000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Air Squat,superset,,155.5,,,,20,,,false,false,false,1900000300000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Air Squat,superset,,0,,,,10,,,false,false,false,1900000250000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,"Walking Lunges (distance, not reps)",superset,,155.5,,0,,,,,false,false,false,1900000360000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Plank,,,155.5,0,,,,,00:00:45,false,false,false,1900000420000,,,6,7,5,4
"Synthetic Workout, A",1900000000000,1900003600000,Flutter Kicks,,,0,5,,,,,00:00:00,false,false,false,1900000480000,,,6,7,5,4
"Synthetic Workout, B",1899990000000,1899993600000,Push-Up,round,,150.0,0,,,12,,,false,false,false,1899990060000,,,,5,4,
"Synthetic Workout, B",1899990000000,1899993600000,Lat Pulldown,round,60,,,,,10,,,false,false,false,1899990061000,,,,5,4,
"Synthetic Workout, B",1899990000000,1899993600000,Glute Ham Slider Curl,,,150.0,0,,,8,,,false,false,false,,,,,5,4,
"Synthetic Workout, B",1899990000000,1899993600000,Dumbbell Seated Triceps Extension,,25,,,,,10,,,false,false,false,,,,,5,4,
"Synthetic Workout, A",1899980000000,1899983600000,Walking,,,,,,0,,0,00:20:00,false,false,false,,,,,,,
"Synthetic Workout, A",1899980000000,1899983600000,Walking,,,,,,1,,150,00:22:00,false,false,false,1899980060000,,,,,,
"Synthetic Workout, A",1899980000000,1899983600000,Calf Raise in Leg Press,,0,,,,,15,,,false,false,false,1899980120000,,,,,,
"Synthetic Workout, A",1899980000000,1899983600000,Triceps Bodyweight Extension,,,145.2,,,,8,,,false,false,false,1899980180000,,,,,,
```

## 3.3 Synthetic `measurementsexport.csv`

This six-row sample is **Synthetic**. It contains three bodyweight rows and two skip-worthy types, with both integer and decimal numeric forms.

```csv
type,timestamp,value,unit
bodyweight,1900000000000,154,lb
bodyweight,1900086400000,153.8,lb
bodyweight,1900172800000,153.4,lb
height,1900259200000,68,in
waist,1900345600000,34.5,in
waist,1900432000000,34,in
```
