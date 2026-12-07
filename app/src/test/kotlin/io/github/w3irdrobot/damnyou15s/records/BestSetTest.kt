package io.github.w3irdrobot.damnyou15s.records

import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

// Canonical units (D-004, D-023): grams, millimeters, seconds.
private const val LB_10 = 4_536
private const val LB_225 = 102_058
private const val LB_235 = 106_594
private const val LB_245 = 111_130
private const val MI_1_0 = 1_609_344
private const val MI_2_0 = 3_218_688

// Workouts in the order they happened; A is the movement's first-ever session.
private const val WORKOUT_A = 1L
private const val WORKOUT_B = 2L
private const val WORKOUT_C = 3L

private val BASE = Instant.parse("2026-12-01T17:00:00Z")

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

/**
 * The single record a movement's page shows (D-022): the heaviest or longest
 * set, never a list of rep records, and never a set the blank-set rule leaves
 * out (D-020).
 */
class BestSetTest {
    @Test
    fun theHeaviestWeightWinsWithRepsBreakingATie() {
        val history =
            listOf(
                set(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 6),
                set(2, WORKOUT_B, 60, weightGrams = LB_245, reps = 3),
                set(3, WORKOUT_C, 120, weightGrams = LB_235, reps = 8),
            )

        assertEquals(2L, Records.bestSet(history, MovementKind.WEIGHT_REPS)?.id)
    }

    @Test
    fun moreRepsAtTheHeaviestWeightWinWhenNoSetIsHeavier() {
        val history =
            listOf(
                set(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 5),
                set(2, WORKOUT_B, 60, weightGrams = LB_225, reps = 6),
                set(3, WORKOUT_C, 120, weightGrams = LB_225, reps = 6),
            )

        // The second set set the record; the third only matched it (D-018).
        assertEquals(2L, Records.bestSet(history, MovementKind.WEIGHT_REPS)?.id)
    }

    @Test
    fun aBodyweightSetCompetesAsNoAddedWeight() {
        val history =
            listOf(
                set(1, WORKOUT_A, 0, weightGrams = LB_10, reps = 8),
                set(2, WORKOUT_B, 60, reps = 9),
            )

        assertEquals(1L, Records.bestSet(history, MovementKind.WEIGHT_REPS)?.id)
    }

    @Test
    fun theLongestDistanceOrDurationWins() {
        val distances =
            listOf(
                set(1, WORKOUT_A, 0, distanceMm = MI_1_0),
                set(2, WORKOUT_B, 60, distanceMm = MI_2_0),
            )
        val holds =
            listOf(
                set(1, WORKOUT_A, 0, durationSeconds = 90),
                set(2, WORKOUT_B, 60, durationSeconds = 105),
            )

        assertEquals(2L, Records.bestSet(distances, MovementKind.DISTANCE)?.id)
        assertEquals(2L, Records.bestSet(holds, MovementKind.TIME)?.id)
    }

    @Test
    fun aBlankSetNeverHoldsTheRecord() {
        val history =
            listOf(
                set(1, WORKOUT_A, 0, distanceMm = MI_1_0),
                set(2, WORKOUT_B, 60),
            )

        assertEquals(1L, Records.bestSet(history, MovementKind.DISTANCE)?.id)
    }

    @Test
    fun aHistoryOfOnlyBlankSetsHasNoRecord() {
        val history = listOf(set(1, WORKOUT_A, 0), set(2, WORKOUT_B, 60))

        assertNull(Records.bestSet(history, MovementKind.DISTANCE))
        assertNull(Records.bestSet(history, MovementKind.TIME))
    }

    @Test
    fun aDistanceSetWithOnlyATimeDoesNotCompeteOnDistance() {
        val history =
            listOf(
                set(1, WORKOUT_A, 0, durationSeconds = 600),
                set(2, WORKOUT_B, 60, distanceMm = MI_1_0),
            )

        assertEquals(2L, Records.bestSet(history, MovementKind.DISTANCE)?.id)
    }

    @Test
    fun anUnorderedHistoryStillPicksTheFirstSetToHoldTheBestValue() {
        val history =
            listOf(
                set(2, WORKOUT_B, 60, weightGrams = LB_225, reps = 6),
                set(3, WORKOUT_C, 120, weightGrams = LB_225, reps = 6),
                set(1, WORKOUT_A, 0, weightGrams = LB_225, reps = 6),
            )

        assertEquals(1L, Records.bestSet(history, MovementKind.WEIGHT_REPS)?.id)
    }
}
