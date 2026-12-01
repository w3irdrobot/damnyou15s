package io.github.w3irdrobot.damnyou15s.ui.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VALID_REPS = "5"
private const val VALID_WEIGHT = "225"

class SetInputTest {
    @Test
    fun zeroPaddingReportsTheDigitLimitForEachField() {
        assertEquals("Up to 4 digits", SetInput(weight = "00005").weightError)
        assertEquals("Up to 3 digits", SetInput(reps = "0005").repsError)
    }

    @Test
    fun weightAndRepsCanBeLogged() {
        assertTrue(SetInput(weight = VALID_WEIGHT, reps = VALID_REPS).isLoggable)
    }

    @Test
    fun aBlankWeightIsABodyweightSet() {
        val input = SetInput(weight = "", reps = VALID_REPS)

        assertFalse(input.isWeightInvalid)
        assertTrue(input.isLoggable)
    }

    @Test
    fun blankRepsAreNotAnErrorButCannotBeLogged() {
        val input = SetInput(weight = VALID_WEIGHT, reps = "")

        assertFalse(input.areRepsInvalid)
        assertFalse(input.isLoggable)
    }

    // Which texts are valid is covered by TypedNumbersTest; these check how
    // SetInput uses those rules.
    @Test
    fun anInvalidWeightIsFlaggedAndBlocksLogging() {
        val input = SetInput(weight = "1e3", reps = VALID_REPS)

        assertTrue(input.isWeightInvalid)
        assertFalse(input.isLoggable)
    }

    @Test
    fun invalidRepsAreFlaggedAndBlockLogging() {
        val input = SetInput(weight = VALID_WEIGHT, reps = "+5")

        assertTrue(input.areRepsInvalid)
        assertFalse(input.isLoggable)
    }

    @Test
    fun aWeightWithTooManyDecimalsSaysSo() {
        assertEquals("Up to 2 decimals", SetInput(weight = "22.125").weightError)
        // A comma typed for grouping arrives as a point.
        assertEquals("Up to 2 decimals", SetInput(weight = "1.200").weightError)
    }

    @Test
    fun aWeightOverTheLimitSaysSo() {
        assertEquals("Up to 2000 lb", SetInput(weight = "2000.01").weightError)
        assertEquals("Up to 2000 lb", SetInput(weight = "12345").weightError)
    }

    @Test
    fun aZeroWeightSaysSo() {
        assertEquals("More than 0", SetInput(weight = "0").weightError)
        assertEquals("More than 0", SetInput(weight = "0.00").weightError)
    }

    @Test
    fun aWeightEndingInAPointSaysSo() {
        assertEquals("Add a digit after the point", SetInput(weight = "5.").weightError)
    }

    @Test
    fun aWeightWithOtherCharactersSaysSo() {
        assertEquals("Numbers only", SetInput(weight = "-5").weightError)
        assertEquals("Numbers only", SetInput(weight = "1e3").weightError)
        assertEquals("Numbers only", SetInput(weight = "1.2.3").weightError)
    }

    @Test
    fun repsThatAreNotAWholeNumberSaySo() {
        assertEquals("Whole number", SetInput(reps = "+5").repsError)
        assertEquals("Whole number", SetInput(reps = "1.5").repsError)
    }

    @Test
    fun zeroRepsSaySo() {
        assertEquals("At least 1", SetInput(reps = "0").repsError)
    }

    @Test
    fun repsOverTheLimitSaySo() {
        assertEquals("Up to 999", SetInput(reps = "1000").repsError)
    }

    @Test
    fun validOrBlankFieldsHaveNoMessage() {
        val blank = SetInput()
        val valid = SetInput(weight = VALID_WEIGHT, reps = VALID_REPS)

        assertNull(blank.weightError)
        assertNull(blank.repsError)
        assertNull(valid.weightError)
        assertNull(valid.repsError)
    }

    @Test
    fun aLoggableSetCarriesItsGramsAndReps() {
        val input = SetInput(weight = VALID_WEIGHT, reps = VALID_REPS)

        assertEquals(102_058, input.weightGrams)
        assertEquals(5, input.repsCount)
    }
}
