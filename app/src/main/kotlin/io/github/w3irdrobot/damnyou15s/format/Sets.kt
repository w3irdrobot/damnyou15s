package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.isBlank

private const val SET_SEPARATOR = " · "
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
 * A movement's sets on one line: "315 × 5 · 315 × 5 · 315 × 4". A movement
 * whose sets were all logged blank reads "3 sets done", as drawn.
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
    return sets.joinToString(SET_SEPARATOR) { setSummary(it, kind, units) }
}

/** "rep" for one, "reps" otherwise. */
fun repsUnit(count: Int): String = if (count == 1) "rep" else "reps"

fun setCount(count: Int): String = if (count == 1) "1 set" else "$count sets"

fun movementCount(count: Int): String = if (count == 1) "1 movement" else "$count movements"

private fun weightRepsSummary(
    set: SetEntry,
    unit: WeightUnit,
): String {
    val reps = set.reps ?: 0
    val weightGrams = set.weightGrams ?: return "$reps ${repsUnit(reps)}"
    return "${gramsToWeightText(weightGrams, unit)} × $reps"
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
