package io.github.w3irdrobot.damnyou15s.ui.workout

import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VALID_REPS = "5"
private const val VALID_WEIGHT = "225"

/** What a weight × reps movement's fields hold, typed in lb unless [unit] says otherwise. */
private fun weightReps(
    weight: String = "",
    reps: String = "",
    unit: WeightUnit = WeightUnit.LB,
) = SetInput(weight = weight, reps = reps, weightUnit = unit)

class SetInputTest {
    @Test
    fun zeroPaddingReportsTheDigitLimitForEachField() {
        assertEquals("Up to 4 digits", weightReps(weight = "00005").weightError)
        assertEquals("Up to 3 digits", weightReps(reps = "0005").repsError)
    }

    @Test
    fun weightAndRepsCanBeLogged() {
        assertTrue(weightReps(weight = VALID_WEIGHT, reps = VALID_REPS).isLoggable)
    }

    @Test
    fun aBlankWeightIsABodyweightSet() {
        val input = weightReps(weight = "", reps = VALID_REPS)

        assertFalse(input.isWeightInvalid)
        assertTrue(input.isLoggable)
    }

    @Test
    fun blankRepsAreNotAnErrorButCannotBeLogged() {
        val input = weightReps(weight = VALID_WEIGHT, reps = "")

        assertFalse(input.areRepsInvalid)
        assertFalse(input.isLoggable)
    }

    // Which texts are valid is covered by TypedNumbersTest; these check how
    // SetInput uses those rules.
    @Test
    fun anInvalidWeightIsFlaggedAndBlocksLogging() {
        val input = weightReps(weight = "1e3", reps = VALID_REPS)

        assertTrue(input.isWeightInvalid)
        assertFalse(input.isLoggable)
    }

    @Test
    fun invalidRepsAreFlaggedAndBlockLogging() {
        val input = weightReps(weight = VALID_WEIGHT, reps = "+5")

        assertTrue(input.areRepsInvalid)
        assertFalse(input.isLoggable)
    }

    @Test
    fun aWeightWithTooManyDecimalsSaysSo() {
        assertEquals("Up to 2 decimals", weightReps(weight = "22.125").weightError)
        // A comma typed for grouping arrives as a point.
        assertEquals("Up to 2 decimals", weightReps(weight = "1.200").weightError)
    }

    @Test
    fun aWeightOverTheLimitSaysSo() {
        assertEquals("Up to 2000 lb", weightReps(weight = "2000.01").weightError)
        assertEquals("Up to 2000 lb", weightReps(weight = "12345").weightError)
    }

    @Test
    fun aZeroWeightSaysSo() {
        assertEquals("More than 0", weightReps(weight = "0").weightError)
        assertEquals("More than 0", weightReps(weight = "0.00").weightError)
    }

    @Test
    fun aWeightEndingInAPointSaysSo() {
        assertEquals("Add a digit after the point", weightReps(weight = "5.").weightError)
    }

    @Test
    fun aWeightWithOtherCharactersSaysSo() {
        assertEquals("Numbers only", weightReps(weight = "-5").weightError)
        assertEquals("Numbers only", weightReps(weight = "1e3").weightError)
        assertEquals("Numbers only", weightReps(weight = "1.2.3").weightError)
    }

    @Test
    fun repsThatAreNotAWholeNumberSaySo() {
        assertEquals("Whole number", weightReps(reps = "+5").repsError)
        assertEquals("Whole number", weightReps(reps = "1.5").repsError)
    }

    @Test
    fun zeroRepsSaySo() {
        assertEquals("At least 1", weightReps(reps = "0").repsError)
    }

    @Test
    fun repsOverTheLimitSaySo() {
        assertEquals("Up to 999", weightReps(reps = "1000").repsError)
    }

    @Test
    fun validOrBlankFieldsHaveNoMessage() {
        val blank = weightReps()
        val valid = weightReps(weight = VALID_WEIGHT, reps = VALID_REPS)

        assertNull(blank.weightError)
        assertNull(blank.repsError)
        assertNull(valid.weightError)
        assertNull(valid.repsError)
    }

    @Test
    fun aLoggableSetCarriesItsGramsAndReps() {
        val input = weightReps(weight = VALID_WEIGHT, reps = VALID_REPS)

        assertEquals(102_058, input.weightGrams)
        assertEquals(5, input.repsCount)
    }

    @Test
    fun aWeightTypedInKilogramsIsStoredAsKilograms() {
        val input = weightReps(weight = "100", reps = VALID_REPS, unit = WeightUnit.KG)

        assertEquals(100_000, input.weightGrams)
    }

    @Test
    fun theKilogramLimitIsNamedInKilograms() {
        assertEquals("Up to 1000 kg", weightReps(weight = "1500", unit = WeightUnit.KG).weightError)
    }
}
