package io.github.w3irdrobot.damnyou15s.records

import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.Instant

// Canonical units (D-004, D-023): grams, millimeters, seconds.
private const val LB_10 = 4_536
private const val LB_25 = 11_340
private const val LB_135 = 61_235
private const val LB_225 = 102_058
private const val LB_235 = 106_594
private const val LB_245 = 111_130
private const val MI_1_0 = 1_609_344
private const val MI_1_25 = 2_011_680
private const val MI_2_0 = 3_218_688

// Workouts in the order they happened; A is the movement's first-ever session.
private const val WORKOUT_A = 1L
private const val WORKOUT_B = 2L
private const val WORKOUT_C = 3L

private val BASE = Instant.parse("2026-12-01T17:00:00Z")

/** One case of the rule: a movement's whole history, and which of its sets are records. */
class RecordCase(
    private val name: String,
    val kind: MovementKind,
    val history: List<SetEntry>,
    val expected: Set<Long>,
) {
    /** The case's name, which JUnit shows as the test's. */
    override fun toString() = name
}

private fun recordCase(
    name: String,
    kind: MovementKind,
    vararg history: SetEntry,
    expected: Set<Long> = emptySet(),
) = RecordCase(name, kind, history.toList(), expected)

/** A set of [workout], logged [minutes] after the base time. */
private fun set(
    id: Long,
    workout: Long,
    minutes: Long,
    position: Int = 1,
    weightGrams: Int? = null,
    reps: Int? = null,
    distanceMm: Int? = null,
    durationSeconds: Int? = null,
): SetEntry =
    SetEntry(
        id = id,
        workoutMovementId = workout,
        position = position,
        loggedAt = BASE.plusSeconds(minutes * 60),
        weightGrams = weightGrams,
        reps = reps,
        distanceMm = distanceMm,
        durationSeconds = durationSeconds,
    )

private fun weightReps(
    id: Long,
    workout: Long,
    minutes: Long,
    position: Int = 1,
    weightGrams: Int?,
    reps: Int,
) = set(id, workout, minutes, position, weightGrams = weightGrams, reps = reps)

private fun bodyweight(
    id: Long,
    workout: Long,
    minutes: Long,
    position: Int = 1,
    reps: Int,
) = set(id, workout, minutes, position, reps = reps)

private fun distance(
    id: Long,
    workout: Long,
    minutes: Long,
    position: Int = 1,
    distanceMm: Int? = null,
    durationSeconds: Int? = null,
) = set(id, workout, minutes, position, distanceMm = distanceMm, durationSeconds = durationSeconds)

private fun timed(
    id: Long,
    workout: Long,
    minutes: Long,
    position: Int = 1,
    durationSeconds: Int,
) = set(id, workout, minutes, position, durationSeconds = durationSeconds)

@RunWith(Parameterized::class)
class RecordsTest(
    private val case: RecordCase,
) {
    @Test
    fun marksExactlyTheSetsThatBeatHistory() {
        assertEquals(case.expected, Records.recordSetIds(case.history, case.kind))
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<RecordCase> =
            listOf(
                recordCase(
                    "a heavier weight is a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_235, reps = 5),
                    expected = setOf(2L),
                ),
                recordCase(
                    "more reps at the same weight is a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_225, reps = 6),
                    expected = setOf(2L),
                ),
                recordCase(
                    "more reps than any earlier set at that weight or a heavier one is a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_A, 1, position = 2, weightGrams = LB_245, reps = 3),
                    weightReps(3, WORKOUT_B, 60, weightGrams = LB_225, reps = 6),
                    expected = setOf(3L),
                ),
                recordCase(
                    "a lighter weight never used before is not a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_135, reps = 5),
                ),
                recordCase(
                    "an equal set is not a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_225, reps = 5),
                ),
                recordCase(
                    "equal reps at a heavier weight is a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 8),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_245, reps = 8),
                    expected = setOf(2L),
                ),
                recordCase(
                    "fewer reps at a heavier weight is a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 8),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_245, reps = 3),
                    expected = setOf(2L),
                ),
                recordCase(
                    "the first-ever session yields none, however good its sets are",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_A, 1, position = 2, weightGrams = LB_245, reps = 3),
                    weightReps(3, WORKOUT_A, 2, position = 3, weightGrams = LB_225, reps = 6),
                ),
                recordCase(
                    "an earlier set in the same workout counts as history",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_225, reps = 6),
                    weightReps(3, WORKOUT_B, 61, position = 2, weightGrams = LB_225, reps = 6),
                    weightReps(4, WORKOUT_B, 62, position = 3, weightGrams = LB_235, reps = 2),
                    expected = setOf(2L, 4L),
                ),
                recordCase(
                    "bodyweight sets compare on reps against each other",
                    MovementKind.WEIGHT_REPS,
                    bodyweight(1, WORKOUT_A, 0, reps = 8),
                    bodyweight(2, WORKOUT_B, 60, reps = 10),
                    bodyweight(3, WORKOUT_B, 61, position = 2, reps = 10),
                    bodyweight(4, WORKOUT_B, 62, position = 3, reps = 8),
                    expected = setOf(2L),
                ),
                recordCase(
                    "added weight beats bodyweight history at fewer reps",
                    MovementKind.WEIGHT_REPS,
                    bodyweight(1, WORKOUT_A, 0, reps = 20),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_10, reps = 5),
                    expected = setOf(2L),
                ),
                recordCase(
                    "bodyweight with more reps than any weighted set is a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_25, reps = 8),
                    bodyweight(2, WORKOUT_B, 60, reps = 9),
                    expected = setOf(2L),
                ),
                recordCase(
                    "bodyweight with fewer reps than a weighted set is not a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_25, reps = 8),
                    bodyweight(2, WORKOUT_B, 60, reps = 5),
                ),
                recordCase(
                    "bodyweight with the reps of a weighted set is not a record",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_25, reps = 8),
                    bodyweight(2, WORKOUT_B, 60, reps = 8),
                ),
                recordCase(
                    "a weighted set with more reps beats a later bodyweight set",
                    MovementKind.WEIGHT_REPS,
                    bodyweight(1, WORKOUT_A, 0, reps = 6),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_10, reps = 12),
                    bodyweight(3, WORKOUT_C, 120, reps = 11),
                    expected = setOf(2L),
                ),
                recordCase(
                    "distance records the longest distance, and an equal or blank one is not a record",
                    MovementKind.DISTANCE,
                    distance(1, WORKOUT_A, 0, distanceMm = MI_1_0, durationSeconds = 478),
                    distance(2, WORKOUT_B, 60, distanceMm = MI_1_25, durationSeconds = 581),
                    distance(3, WORKOUT_B, 61, position = 2, distanceMm = MI_1_0),
                    distance(4, WORKOUT_B, 62, position = 3, durationSeconds = 300),
                    expected = setOf(2L),
                ),
                recordCase(
                    "an all-Done first session hides markers until the first session with a number",
                    MovementKind.DISTANCE,
                    distance(1, WORKOUT_A, 0),
                    distance(2, WORKOUT_A, 1, position = 2),
                    distance(3, WORKOUT_B, 60, distanceMm = MI_1_0),
                    distance(4, WORKOUT_B, 61, position = 2, distanceMm = MI_1_25),
                    distance(5, WORKOUT_C, 120, distanceMm = MI_1_25),
                    distance(6, WORKOUT_C, 121, position = 2, distanceMm = MI_2_0),
                    expected = setOf(6L),
                ),
                recordCase(
                    "a time-only session of a distance movement does not count as its first",
                    MovementKind.DISTANCE,
                    distance(1, WORKOUT_A, 0, durationSeconds = 300),
                    distance(2, WORKOUT_B, 60, distanceMm = MI_1_0, durationSeconds = 478),
                    distance(3, WORKOUT_C, 120, distanceMm = MI_1_25, durationSeconds = 581),
                    expected = setOf(3L),
                ),
                recordCase(
                    "an all-Done first session of a timed movement does not make the next time a record",
                    MovementKind.TIME,
                    set(1, WORKOUT_A, 0),
                    timed(2, WORKOUT_B, 60, durationSeconds = 60),
                    timed(3, WORKOUT_C, 120, durationSeconds = 90),
                    expected = setOf(3L),
                ),
                recordCase(
                    "time records the longest duration, and an equal one is not a record",
                    MovementKind.TIME,
                    timed(1, WORKOUT_A, 0, durationSeconds = 90),
                    timed(2, WORKOUT_B, 60, durationSeconds = 105),
                    timed(3, WORKOUT_B, 61, position = 2, durationSeconds = 105),
                    timed(4, WORKOUT_B, 62, position = 3, durationSeconds = 60),
                    expected = setOf(2L),
                ),
                recordCase(
                    "sets sharing a logged time, as an import writes, order by position",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(3, WORKOUT_B, 60, position = 1, weightGrams = LB_245, reps = 7),
                    weightReps(2, WORKOUT_B, 60, position = 2, weightGrams = LB_225, reps = 6),
                    expected = setOf(3L),
                ),
                recordCase(
                    "a workout after the first is judged against every earlier one",
                    MovementKind.WEIGHT_REPS,
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_235, reps = 3),
                    weightReps(3, WORKOUT_C, 120, weightGrams = LB_245, reps = 3),
                    expected = setOf(2L, 3L),
                ),
                recordCase(
                    "the history may arrive in any order",
                    MovementKind.WEIGHT_REPS,
                    weightReps(4, WORKOUT_B, 62, position = 3, weightGrams = LB_235, reps = 2),
                    weightReps(2, WORKOUT_B, 60, weightGrams = LB_225, reps = 6),
                    weightReps(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                    weightReps(3, WORKOUT_B, 61, position = 2, weightGrams = LB_225, reps = 6),
                    expected = setOf(2L, 4L),
                ),
                recordCase("a movement with no history has no records", MovementKind.WEIGHT_REPS),
            )
    }
}
