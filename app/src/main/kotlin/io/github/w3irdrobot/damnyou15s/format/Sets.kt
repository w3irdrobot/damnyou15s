package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.isBlank

private const val SET_SEPARATOR = " · "
private const val DROP_SEPARATOR = " → "
private const val DONE = "Done"

/**
 * One set as the frames write it on a line, in [units]: "225 × 5", "8 reps"
 * for a bodyweight set, "1.0 mi in 7:58", "0.5 mi", "1:30", or "Done" for a
 * distance or timed set logged blank.
 */
fun setSummary(
    set: SetEntry,
    kind: MovementKind,
    units: DisplayUnits,
): String {
    if (set.isBlank) {
        return DONE
    }
    return when (kind) {
        MovementKind.WEIGHT_REPS -> weightRepsSummary(set, units.weight)
        MovementKind.DISTANCE -> distanceSummary(set, units.distance)
        MovementKind.TIME -> set.durationSeconds?.let(::formatSetDuration) ?: DONE
    }
}

/**
 * A movement's sets on one line: "315 × 5 · 315 × 5 · 315 × 4", with an arrow
 * before a drop: "225 × 8 → 185 × 6 → 135 × 9". A movement whose sets were
 * all logged blank reads "3 sets done", as drawn.
 */
fun setsSummary(
    sets: List<SetEntry>,
    kind: MovementKind,
    units: DisplayUnits,
): String {
    val allDone = sets.isNotEmpty() && sets.all { it.isBlank }
    if (allDone) {
        return "${setCount(sets.size)} done"
    }
    return buildString {
        sets.forEachIndexed { index, set ->
            if (index > 0) {
                val separator = if (set.type == SetType.DROP) DROP_SEPARATOR else SET_SEPARATOR
                append(separator)
            }
            append(setSummary(set, kind, units))
        }
    }
}

/**
 * A record's value as the Records block writes it: like [setSummary] with the
 * weight unit spelled out — "225 lb × 6" — because the row stands apart from
 * the movement's own line. Distance and time read as on a set row. A record
 * always has the number its kind competes on, never a blank "Done" (D-020).
 */
fun recordValue(
    set: SetEntry,
    kind: MovementKind,
    units: DisplayUnits,
): String =
    when (kind) {
        MovementKind.WEIGHT_REPS -> recordWeightRepsValue(set, units.weight)
        MovementKind.DISTANCE -> distanceSummary(set, units.distance)
        MovementKind.TIME -> formatSetDuration(checkNotNull(set.durationSeconds) { "a timed record has a duration" })
    }

/** "rep" for one, "reps" otherwise. */
fun repsUnit(count: Int): String = if (count == 1) "rep" else "reps"

fun setCount(count: Int): String = if (count == 1) "1 set" else "$count sets"

fun movementCount(count: Int): String = if (count == 1) "1 movement" else "$count movements"

/** "1 PR" for one, "N PRs" otherwise. */
private fun prCount(count: Int): String = if (count == 1) "1 PR" else "$count PRs"

/** A finished workout's totals line: "4 movements · 13 sets", then " · 2 PRs" when it set any records. */
fun workoutCounts(
    movements: Int,
    sets: Int,
    records: Int,
): String {
    val counts = "${movementCount(movements)} · ${setCount(sets)}"
    if (records == 0) {
        return counts
    }
    return "$counts · ${prCount(records)}"
}

private fun weightRepsSummary(
    set: SetEntry,
    unit: WeightUnit,
): String {
    val reps = set.reps ?: 0
    val weightGrams = set.weightGrams ?: return "$reps ${repsUnit(reps)}"
    return "${gramsToWeightText(weightGrams, unit)} × $reps"
}

private fun recordWeightRepsValue(
    set: SetEntry,
    unit: WeightUnit,
): String {
    val reps = set.reps ?: 0
    val weightGrams = set.weightGrams ?: return "$reps ${repsUnit(reps)}"
    return "${gramsToWeightText(weightGrams, unit)} ${unit.label} × $reps"
}

private fun distanceSummary(
    set: SetEntry,
    unit: DistanceUnit,
): String {
    val distance = set.distanceMm?.let { "${mmToDistanceText(it, unit)} ${unit.label}" }
    val time = set.durationSeconds?.let(::formatSetDuration)
    return when {
        distance != null && time != null -> "$distance in $time"
        distance != null -> distance
        time != null -> time
        else -> DONE
    }
}
