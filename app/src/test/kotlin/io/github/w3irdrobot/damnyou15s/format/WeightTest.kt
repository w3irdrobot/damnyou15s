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
    fun axisLabelsDropTrailingZeros() {
        assertEquals("183", weightAxisText(183.0))
        assertEquals("183.5", weightAxisText(183.5))
        // A gridline at 1846 steps of 0.1 is 184.60000000000002 as a Double.
        assertEquals("184.6", weightAxisText(1846 * WEIGHT_AXIS_STEP))
    }

    @Test
    fun gramsReadAsAnAmountInEitherUnitForTheChart() {
        assertEquals(184.6, gramsToWeight(weightToGrams(BigDecimal("184.6"), WeightUnit.LB), WeightUnit.LB), 0.0011)
        assertEquals(83.733, gramsToWeight(83_733, WeightUnit.KG), 1e-9)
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

    @Test
    fun bodyWeightShowsOneDecimalAndWholeWeightsWithout() {
        val lb = WeightUnit.LB
        assertEquals("184.6", gramsToBodyWeightText(weightToGrams(BigDecimal("184.6"), lb), lb))
        assertEquals("153.8", gramsToBodyWeightText(weightToGrams(BigDecimal("153.8"), lb), lb))
        assertEquals("200", gramsToBodyWeightText(weightToGrams(BigDecimal("200"), lb), lb))
        assertEquals("184", gramsToBodyWeightText(weightToGrams(BigDecimal("184.0"), lb), lb))
        assertEquals("0.1", gramsToBodyWeightText(weightToGrams(BigDecimal("0.1"), lb), lb))
        // Two typed decimals round to one; 199.96 lb reads as the whole 200.
        assertEquals("200", gramsToBodyWeightText(weightToGrams(BigDecimal("199.96"), lb), lb))
    }

    @Test
    fun bodyWeightInKilogramsFollowsTheSameRule() {
        assertEquals("90", gramsToBodyWeightText(90_000, WeightUnit.KG))
        assertEquals("83.7", gramsToBodyWeightText(83_733, WeightUnit.KG))
        assertEquals("0.1", gramsToBodyWeightText(100, WeightUnit.KG))
    }
}
