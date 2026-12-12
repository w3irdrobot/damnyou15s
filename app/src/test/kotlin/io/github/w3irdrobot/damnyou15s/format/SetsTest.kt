package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

private const val GRAMS_135_LB = 61_235
private const val GRAMS_185_LB = 83_915
private const val GRAMS_225_LB = 102_058
private const val MM_PER_MILE = 1_609_344
private const val MM_HALF_MILE = 804_672
private const val MM_40_FT = 12_192
private val POUNDS = DisplayUnits(weight = WeightUnit.LB)
private val KILOGRAMS = DisplayUnits(weight = WeightUnit.KG)
private val MILES = DisplayUnits(distance = DistanceUnit.MI)
private val FEET = DisplayUnits(distance = DistanceUnit.FT)

private fun set(
    weightGrams: Int? = null,
    reps: Int? = null,
    distanceMm: Int? = null,
    durationSeconds: Int? = null,
    type: SetType = SetType.NORMAL,
) = SetEntry(
    workoutMovementId = 1,
    position = 1,
    loggedAt = Instant.EPOCH,
    weightGrams = weightGrams,
    reps = reps,
    distanceMm = distanceMm,
    durationSeconds = durationSeconds,
    type = type,
)

private fun weightSet(
    weightGrams: Int?,
    reps: Int,
    type: SetType = SetType.NORMAL,
) = set(weightGrams = weightGrams, reps = reps, type = type)

class SetsTest {
    @Test
    fun weightedSetReadsWeightTimesReps() {
        assertEquals("225 × 5", setSummary(weightSet(GRAMS_225_LB, 5), MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun weightedSetReadsInTheWeightSetting() {
        assertEquals("102.06 × 5", setSummary(weightSet(GRAMS_225_LB, 5), MovementKind.WEIGHT_REPS, KILOGRAMS))
    }

    @Test
    fun bodyweightSetReadsAsReps() {
        assertEquals("8 reps", setSummary(weightSet(weightGrams = null, reps = 8), MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun aBodyweightSetOfOneRepSaysRep() {
        assertEquals("1 rep", setSummary(weightSet(weightGrams = null, reps = 1), MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun aDropFollowsItsSetWithAnArrow() {
        val sets =
            listOf(
                weightSet(GRAMS_225_LB, 8),
                weightSet(GRAMS_185_LB, 6, SetType.DROP),
                weightSet(GRAMS_135_LB, 9, SetType.DROP),
                weightSet(GRAMS_225_LB, 5),
            )

        assertEquals("225 × 8 → 185 × 6 → 135 × 9 · 225 × 5", setsSummary(sets, MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun aLineOpeningWithADropHasNoLeadingArrow() {
        val sets = listOf(weightSet(GRAMS_185_LB, 6, SetType.DROP), weightSet(GRAMS_135_LB, 9, SetType.DROP))

        assertEquals("185 × 6 → 135 × 9", setsSummary(sets, MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun bodyweightDropsJoinWithArrows() {
        val sets = listOf(weightSet(null, 8), weightSet(null, 6, SetType.DROP))

        assertEquals("8 reps → 6 reps", setsSummary(sets, MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun setsJoinWithMiddleDots() {
        val sets = listOf(weightSet(GRAMS_225_LB, 5), weightSet(GRAMS_225_LB, 5), weightSet(GRAMS_225_LB, 4))

        assertEquals("225 × 5 · 225 × 5 · 225 × 4", setsSummary(sets, MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun aDistanceWithATimeReadsDistanceInTime() {
        val set = set(distanceMm = MM_PER_MILE, durationSeconds = 478)

        assertEquals("1.0 mi in 7:58", setSummary(set, MovementKind.DISTANCE, MILES))
    }

    @Test
    fun aDistanceAloneReadsWithItsUnit() {
        assertEquals("0.5 mi", setSummary(set(distanceMm = MM_HALF_MILE), MovementKind.DISTANCE, MILES))
    }

    @Test
    fun aShortDistanceReadsInWholeFeet() {
        assertEquals("40 ft", setSummary(set(distanceMm = MM_40_FT), MovementKind.DISTANCE, FEET))
    }

    @Test
    fun aDistanceMovementsTimeAloneReadsAsATime() {
        assertEquals("7:58", setSummary(set(durationSeconds = 478), MovementKind.DISTANCE, MILES))
    }

    @Test
    fun timedSetsJoinAsClocks() {
        val sets = listOf(set(durationSeconds = 90), set(durationSeconds = 75))

        assertEquals("1:30 · 1:15", setsSummary(sets, MovementKind.TIME, POUNDS))
    }

    @Test
    fun aMovementOfBlankSetsReadsAsSetsDone() {
        val sets = listOf(set(), set(), set())

        assertEquals("3 sets done", setsSummary(sets, MovementKind.DISTANCE, MILES))
    }

    @Test
    fun aBlankSetAmongOthersReadsDone() {
        val sets = listOf(set(distanceMm = MM_HALF_MILE), set())

        assertEquals("0.5 mi · Done", setsSummary(sets, MovementKind.DISTANCE, MILES))
    }

    @Test
    fun aMovementWithNoSetsHasNoSummary() {
        assertEquals("", setsSummary(emptyList(), MovementKind.DISTANCE, MILES))
    }

    @Test
    fun countsUseSingularForOne() {
        assertEquals("1 set", setCount(1))
        assertEquals("13 sets", setCount(13))
        assertEquals("1 movement", movementCount(1))
        assertEquals("4 movements", movementCount(4))
    }

    @Test
    fun aWeightedRecordSpellsOutItsUnit() {
        assertEquals("225 lb × 6", recordValue(weightSet(GRAMS_225_LB, 6), MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun aBodyweightRecordReadsAsReps() {
        assertEquals("8 reps", recordValue(weightSet(null, 8), MovementKind.WEIGHT_REPS, POUNDS))
    }

    @Test
    fun distanceAndTimedRecordsReadAsOnASetRow() {
        assertEquals(
            "1.0 mi in 7:58",
            recordValue(set(distanceMm = MM_PER_MILE, durationSeconds = 478), MovementKind.DISTANCE, MILES),
        )
        assertEquals("1:45", recordValue(set(durationSeconds = 105), MovementKind.TIME, POUNDS))
    }

    @Test
    fun workoutCountsAddPrsOnlyWhenThereAreAny() {
        assertEquals("4 movements · 13 sets · 2 PRs", workoutCounts(movements = 4, sets = 13, records = 2))
        assertEquals("1 movement · 1 set · 1 PR", workoutCounts(movements = 1, sets = 1, records = 1))
        assertEquals("1 movement · 1 set", workoutCounts(movements = 1, sets = 1, records = 0))
    }
}
