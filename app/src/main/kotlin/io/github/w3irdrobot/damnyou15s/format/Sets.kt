package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.SetEntry

private const val SET_SEPARATOR = " · "

/** "225 × 5", or "8 reps" for a bodyweight set. */
fun setSummary(set: SetEntry): String {
    val reps = set.reps ?: 0
    val weightGrams = set.weightGrams ?: return "$reps ${repsUnit(reps)}"
    return "${gramsToPoundsText(weightGrams)} × $reps"
}

/** A movement's sets on one line: "315 × 5 · 315 × 5 · 315 × 4". */
fun setsSummary(sets: List<SetEntry>): String = sets.joinToString(SET_SEPARATOR, transform = ::setSummary)

/** "rep" for one, "reps" otherwise. */
fun repsUnit(count: Int): String = if (count == 1) "rep" else "reps"

fun setCount(count: Int): String = if (count == 1) "1 set" else "$count sets"

fun movementCount(count: Int): String = if (count == 1) "1 movement" else "$count movements"
