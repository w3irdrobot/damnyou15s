package io.github.w3irdrobot.damnyou15s.data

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
