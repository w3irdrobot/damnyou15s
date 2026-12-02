package io.github.w3irdrobot.damnyou15s.ui.workout

import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VALID_REPS = "5"
private const val VALID_WEIGHT = "225"
private const val GRAMS_225_LB = 102_058
private const val MM_40_FT = 12_192
private const val MM_10_FT = 3_048
private const val WORKOUT_MOVEMENT_ID = 1L

/** What a weight × reps movement's fields hold, typed in lb unless [unit] says otherwise. */
private fun weightReps(
    weight: String = "",
    reps: String = "",
    unit: WeightUnit = WeightUnit.LB,
) = SetInput(
    draft = Draft(WORKOUT_MOVEMENT_ID, MovementKind.WEIGHT_REPS, DisplayUnits(weight = unit)),
    weight = weight,
    reps = reps,
    distance = "",
    time = "",
)

/** What a distance movement's fields hold, typed in mi unless [unit] says otherwise. */
private fun distance(
    distance: String = "",
    time: String = "",
    unit: DistanceUnit = DistanceUnit.MI,
) = SetInput(
    draft = Draft(WORKOUT_MOVEMENT_ID, MovementKind.DISTANCE, DisplayUnits(distance = unit)),
    weight = "",
    reps = "",
    distance = distance,
    time = time,
)

private fun timed(time: String = "") =
    SetInput(
        draft = Draft(WORKOUT_MOVEMENT_ID, MovementKind.TIME, DisplayUnits()),
        weight = "",
        reps = "",
        distance = "",
        time = time,
    )

/** A distance field filled with [filledMm] in [unit], holding [text]: as filled unless the test types over it. */
private fun filledDistance(
    filledMm: Int,
    unit: DistanceUnit,
    text: String? = null,
): SetInput {
    val draft =
        Draft(WORKOUT_MOVEMENT_ID, MovementKind.DISTANCE, DisplayUnits(distance = unit), filledDistanceMm = filledMm)
    return SetInput(draft = draft, weight = "", reps = "", distance = text ?: draft.distanceText, time = "")
}

class SetInputTest {
    // Which texts are valid is covered by TypedNumbersTest; these check how
    // SetInput uses those rules for each kind.

    @Test
    fun weightAndRepsAreLoggedAsTheirGramsAndReps() {
        val input = weightReps(weight = VALID_WEIGHT, reps = VALID_REPS)

        assertEquals(SetValues.WeightReps(weightGrams = GRAMS_225_LB, reps = 5), input.values())
    }

    @Test
    fun aBlankWeightIsABodyweightSet() {
        val input = weightReps(weight = "", reps = VALID_REPS)

        assertNull(input.weightError)
        assertEquals(SetValues.WeightReps(weightGrams = null, reps = 5), input.values())
    }

    @Test
    fun blankRepsAreNotAnErrorButCannotBeLogged() {
        val input = weightReps(weight = VALID_WEIGHT, reps = "")

        assertNull(input.repsError)
        assertFalse(input.isLoggable)
    }

    @Test
    fun aWeightSetIsNeverLoggedAsDone() {
        assertFalse(weightReps().isDone)
    }

    @Test
    fun anInvalidWeightSaysWhyAndBlocksLogging() {
        val input = weightReps(weight = "1e3", reps = VALID_REPS)

        assertEquals("Numbers only", input.weightError)
        assertFalse(input.isLoggable)
    }

    @Test
    fun invalidRepsSayWhyAndBlockLogging() {
        val input = weightReps(weight = VALID_WEIGHT, reps = "+5")

        assertEquals("Whole number", input.repsError)
        assertFalse(input.isLoggable)
    }

    @Test
    fun zeroPaddingReportsTheDigitLimitForEachField() {
        assertEquals("Up to 4 digits", weightReps(weight = "00005").weightError)
        assertEquals("Up to 3 digits", weightReps(reps = "0005").repsError)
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
        assertEquals("Numbers only", weightReps(weight = "1.2.3").weightError)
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
    fun aWeightTypedInKilogramsIsStoredAsKilograms() {
        val input = weightReps(weight = "100", reps = VALID_REPS, unit = WeightUnit.KG)

        assertEquals(SetValues.WeightReps(weightGrams = 100_000, reps = 5), input.values())
    }

    @Test
    fun theKilogramLimitIsNamedInKilograms() {
        assertEquals("Up to 1000 kg", weightReps(weight = "1500", unit = WeightUnit.KG).weightError)
    }

    @Test
    fun aDistanceAloneIsLogged() {
        assertEquals(SetValues.Distance(distanceMm = 804_672, durationSeconds = null), distance("0.5").values())
    }

    @Test
    fun aDistanceWithATimeIsLogged() {
        val input = distance(distance = "1", time = "758")

        assertEquals(SetValues.Distance(distanceMm = 1_609_344, durationSeconds = 478), input.values())
    }

    @Test
    fun aTimeAloneIsLoggedForADistanceMovement() {
        assertEquals(SetValues.Distance(distanceMm = null, durationSeconds = 478), distance(time = "758").values())
    }

    @Test
    fun aBlankDistanceSetIsLoggedAsDone() {
        val input = distance()

        assertTrue(input.isDone)
        assertEquals(SetValues.Distance(distanceMm = null, durationSeconds = null), input.values())
    }

    @Test
    fun aDistanceWithAValueIsNotDone() {
        assertFalse(distance("0.5").isDone)
        assertFalse(distance(time = "758").isDone)
    }

    @Test
    fun fortyFeetIsStoredAsFortyFeet() {
        val input = distance(distance = "40", unit = DistanceUnit.FT)

        assertEquals(SetValues.Distance(distanceMm = MM_40_FT, durationSeconds = null), input.values())
    }

    @Test
    fun anInvalidDistanceOrTimeBlocksLogging() {
        assertEquals("Whole number", distance(distance = "40.5", unit = DistanceUnit.FT).distanceError)
        assertFalse(distance(distance = "40.5", unit = DistanceUnit.FT).isLoggable)
        assertEquals("Up to 59 seconds", distance(distance = "1", time = "190").timeError)
        assertFalse(distance(distance = "1", time = "190").isLoggable)
    }

    @Test
    fun aTimeTypedOneFourFiveIsStoredAs105Seconds() {
        assertEquals(SetValues.Time(durationSeconds = 105), timed("145").values())
    }

    @Test
    fun aBlankTimedSetIsLoggedAsDone() {
        val input = timed()

        assertTrue(input.isDone)
        assertEquals(SetValues.Time(durationSeconds = null), input.values())
    }

    @Test
    fun aZeroTimeSaysSoAndBlocksLogging() {
        assertEquals("More than 0", timed("000").timeError)
        assertFalse(timed("000").isLoggable)
    }

    @Test
    fun validOrBlankFieldsHaveNoMessage() {
        val blank = weightReps()
        val valid = weightReps(weight = VALID_WEIGHT, reps = VALID_REPS)

        assertNull(blank.weightError)
        assertNull(blank.repsError)
        assertNull(valid.weightError)
        assertNull(valid.repsError)
        assertNull(distance().distanceError)
        assertNull(distance().timeError)
    }

    @Test
    fun aDraftWritesItsFilledValuesInItsUnits() {
        val units = DisplayUnits(weight = WeightUnit.KG, distance = DistanceUnit.FT)
        val draft = Draft(WORKOUT_MOVEMENT_ID, MovementKind.DISTANCE, units, GRAMS_225_LB, MM_40_FT)

        assertEquals("102.06", draft.weightText)
        assertEquals("40", draft.distanceText)
    }

    @Test
    fun aFilledDistanceKeepsItsMillimetersWhileItsTextIsRounded() {
        val input = filledDistance(MM_40_FT, DistanceUnit.MI)

        assertEquals("0.01", input.distance)
        assertEquals(SetValues.Distance(distanceMm = MM_40_FT, durationSeconds = null), input.values())
    }

    @Test
    fun aFilledDistanceThatRoundsToZeroIsStillAccepted() {
        val input = filledDistance(MM_10_FT, DistanceUnit.MI)

        assertEquals("0.0", input.distance)
        assertNull(input.distanceError)
        assertEquals(MM_10_FT, input.distanceMm)
    }

    @Test
    fun anEditedDistanceIsReadAsTyped() {
        val input = filledDistance(MM_40_FT, DistanceUnit.MI, text = "0.5")

        assertEquals(804_672, input.distanceMm)
    }

    @Test
    fun clearingAFilledZeroMilesAndTypingItBackIsRejected() {
        // As the field reads after the switch, then after the user clears it
        // and types the same text: the edit has dropped the filled value.
        val asFilled = filledDistance(MM_10_FT, DistanceUnit.MI)
        val retyped = asFilled.copy(draft = asFilled.draft.copy(filledDistanceMm = null))

        assertEquals("0.0", retyped.distance)
        assertEquals("More than 0", retyped.distanceError)
        assertFalse(retyped.isLoggable)
    }

    @Test
    fun clearingAFilledDistanceAndTypingItBackLogsTheTypedAmount() {
        val asFilled = filledDistance(MM_40_FT, DistanceUnit.MI)
        val retyped = asFilled.copy(draft = asFilled.draft.copy(filledDistanceMm = null))

        assertEquals("0.01", retyped.distance)
        assertEquals(SetValues.Distance(distanceMm = 16_093, durationSeconds = null), retyped.values())
    }

    @Test
    fun aFilledWeightOverTheTypingLimitIsStillAccepted() {
        val draft =
            Draft(WORKOUT_MOVEMENT_ID, MovementKind.WEIGHT_REPS, DisplayUnits(weight = WeightUnit.LB), 1_000_000)
        val input = SetInput(draft = draft, weight = draft.weightText, reps = VALID_REPS, distance = "", time = "")

        assertEquals("2204.62", input.weight)
        assertEquals(SetValues.WeightReps(weightGrams = 1_000_000, reps = 5), input.values())
    }
}
