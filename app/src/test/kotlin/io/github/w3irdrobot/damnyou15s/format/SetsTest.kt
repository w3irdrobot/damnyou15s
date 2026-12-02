package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.SetEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

private const val GRAMS_225_LB = 102_058
private val POUNDS = DisplayUnits(weight = WeightUnit.LB)
private val KILOGRAMS = DisplayUnits(weight = WeightUnit.KG)

private fun set(
    weightGrams: Int?,
    reps: Int,
) = SetEntry(workoutMovementId = 1, position = 1, loggedAt = Instant.EPOCH, weightGrams = weightGrams, reps = reps)

class SetsTest {
    @Test
    fun weightedSetReadsWeightTimesReps() {
        assertEquals("225 × 5", setSummary(set(GRAMS_225_LB, 5), POUNDS))
    }

    @Test
    fun weightedSetReadsInTheWeightSetting() {
        assertEquals("102.06 × 5", setSummary(set(GRAMS_225_LB, 5), KILOGRAMS))
    }

    @Test
    fun bodyweightSetReadsAsReps() {
        assertEquals("8 reps", setSummary(set(weightGrams = null, reps = 8), POUNDS))
    }

    @Test
    fun aBodyweightSetOfOneRepSaysRep() {
        assertEquals("1 rep", setSummary(set(weightGrams = null, reps = 1), POUNDS))
    }

    @Test
    fun setsJoinWithMiddleDots() {
        val sets = listOf(set(GRAMS_225_LB, 5), set(GRAMS_225_LB, 5), set(GRAMS_225_LB, 4))

        assertEquals("225 × 5 · 225 × 5 · 225 × 4", setsSummary(sets, POUNDS))
    }

    @Test
    fun countsUseSingularForOne() {
        assertEquals("1 set", setCount(1))
        assertEquals("13 sets", setCount(13))
        assertEquals("1 movement", movementCount(1))
        assertEquals("4 movements", movementCount(4))
    }
}
