package io.github.w3irdrobot.damnyou15s.ui.body

import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.readWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

// 184.6 lb as stored; 83.733 kg, which the sheet shows rounded to 83.73.
private const val GRAMS_184_6_LB = 83_733

/** What the entry sheet saves for its weight field, in either unit. */
class SheetWeightGramsTest {
    private val stored =
        BodyEntryRow(
            id = 1,
            measuredAt = Instant.parse("2026-11-30T13:05:00Z"),
            weightGrams = GRAMS_184_6_LB,
            dateLabel = "Mon, Nov 30",
            weightLabel = "184.6 lb",
        )

    private fun saved(
        text: String,
        unit: WeightUnit,
        initial: BodyEntryRow? = stored,
    ): Int? {
        val initialText = initial?.let { gramsToWeightText(it.weightGrams, unit) } ?: ""
        return sheetWeightGrams(readWeight(text, unit), text, initial, initialText)
    }

    @Test
    fun anUntouchedWeightKeepsTheStoredGramsInEitherUnit() {
        for (unit in WeightUnit.entries) {
            val shown = gramsToWeightText(GRAMS_184_6_LB, unit)
            assertEquals("$unit shows $shown", GRAMS_184_6_LB, saved(shown, unit))
        }
    }

    @Test
    fun theShownKilogramsAloneWouldNotHaveRoundTripped() {
        // Why an untouched field must not be re-read: 83.73 kg is 83,730 g, not 83,733.
        assertEquals("83.73", gramsToWeightText(GRAMS_184_6_LB, WeightUnit.KG))
        assertEquals(83_730, saved("83.73", WeightUnit.KG, initial = null))
    }

    @Test
    fun aWeightTypedInKilogramsIsStoredAsKilograms() {
        assertEquals(90_000, saved("90", WeightUnit.KG))
        assertEquals(90_500, saved("90.5", WeightUnit.KG, initial = null))
    }

    @Test
    fun eachUnitHasItsOwnLimit() {
        assertEquals(907_185, saved("2000", WeightUnit.LB, initial = null))
        assertNull(saved("2000", WeightUnit.KG, initial = null))
        assertEquals(1_000_000, saved("1000", WeightUnit.KG, initial = null))
    }
}
