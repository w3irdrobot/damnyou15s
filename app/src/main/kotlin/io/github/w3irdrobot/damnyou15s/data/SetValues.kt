package io.github.w3irdrobot.damnyou15s.data

import java.time.Instant

/** What a set about to be logged measured, in the shape its movement's kind takes (D-003). */
sealed interface SetValues {
    /** A blank weight is a bodyweight set; reps are always required. */
    data class WeightReps(
        val weightGrams: Int?,
        val reps: Int,
    ) : SetValues

    /** Either may be blank; both blank is a set logged as done (D-020). */
    data class Distance(
        val distanceMm: Int?,
        val durationSeconds: Int?,
    ) : SetValues

    /** A blank time is a set logged as done (D-020). */
    data class Time(
        val durationSeconds: Int?,
    ) : SetValues
}

internal fun SetValues.toEntry(
    workoutMovementId: Long,
    position: Int,
    loggedAt: Instant,
    type: SetType = SetType.NORMAL,
): SetEntry {
    val entry = SetEntry(workoutMovementId = workoutMovementId, position = position, loggedAt = loggedAt, type = type)
    return when (this) {
        is SetValues.WeightReps -> entry.copy(weightGrams = weightGrams, reps = reps)
        is SetValues.Distance -> entry.copy(distanceMm = distanceMm, durationSeconds = durationSeconds)
        is SetValues.Time -> entry.copy(durationSeconds = durationSeconds)
    }
}
