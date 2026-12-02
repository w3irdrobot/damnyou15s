package io.github.w3irdrobot.damnyou15s.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

private const val GRAMS_225_LB = 102_058

class WeightTest {
    @Test
    fun poundsConvertToTheNearestGram() {
        assertEquals(GRAMS_225_LB, weightToGrams(BigDecimal("225"), WeightUnit.LB))
        assertEquals(5, weightToGrams(BigDecimal("0.01"), WeightUnit.LB))
    }

    @Test
    fun kilogramsConvertToExactGrams() {
        assertEquals(100_000, weightToGrams(BigDecimal("100"), WeightUnit.KG))
        assertEquals(10, weightToGrams(BigDecimal("0.01"), WeightUnit.KG))
    }

    @Test
    fun wholePoundsDisplayWithoutDecimals() {
        assertEquals("225", gramsToWeightText(GRAMS_225_LB, WeightUnit.LB))
    }

    @Test
    fun fractionalPoundsDisplayAsTyped() {
        assertEquals("184.6", roundTrip("184.6", WeightUnit.LB))
        assertEquals("22.25", roundTrip("22.25", WeightUnit.LB))
    }

    @Test
    fun aPoundWeightShowsInKilogramsToTwoDecimals() {
        assertEquals("102.06", gramsToWeightText(GRAMS_225_LB, WeightUnit.KG))
    }

    @Test
    fun everyHundredthOfAPoundSurvivesTheRoundTrip() {
        assertEquals(emptyList<Int>(), roundTripMismatches(WeightUnit.LB, maxHundredths = 200_000))
    }

    @Test
    fun everyHundredthOfAKilogramSurvivesTheRoundTrip() {
        assertEquals(emptyList<Int>(), roundTripMismatches(WeightUnit.KG, maxHundredths = 100_000))
    }

    private fun roundTrip(
        typed: String,
        unit: WeightUnit,
    ): String = gramsToWeightText(weightToGrams(BigDecimal(typed), unit), unit)

    /** The hundredths of [unit], up to [maxHundredths], that do not read back as entered. */
    private fun roundTripMismatches(
        unit: WeightUnit,
        maxHundredths: Int,
    ): List<Int> =
        (1..maxHundredths).filter { hundredth ->
            val amount = BigDecimal.valueOf(hundredth.toLong(), 2)
            val shown = gramsToWeightText(weightToGrams(amount, unit), unit)
            shown.toBigDecimal().compareTo(amount) != 0
        }
}
