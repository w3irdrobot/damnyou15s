package io.github.w3irdrobot.damnyou15s.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class WeightTest {
    @Test
    fun poundsConvertToTheNearestGram() {
        assertEquals(102_058, poundsToGrams(BigDecimal("225")))
        assertEquals(5, poundsToGrams(BigDecimal("0.01")))
    }

    @Test
    fun wholePoundsDisplayWithoutDecimals() {
        assertEquals("225", gramsToPoundsText(102_058))
    }

    @Test
    fun fractionalPoundsDisplayAsTyped() {
        assertEquals("184.6", gramsToPoundsText(poundsToGrams(BigDecimal("184.6"))))
        assertEquals("22.25", gramsToPoundsText(poundsToGrams(BigDecimal("22.25"))))
    }

    @Test
    fun everyHundredthOfAPoundSurvivesTheRoundTrip() {
        val hundredths = 1..200_000
        val mismatches =
            hundredths.filter { hundredth ->
                val pounds = BigDecimal.valueOf(hundredth.toLong(), 2)
                val shown = gramsToPoundsText(poundsToGrams(pounds))
                shown.toBigDecimal().compareTo(pounds) != 0
            }

        assertEquals(emptyList<Int>(), mismatches)
    }
}
