package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

private const val MM_PER_MILE = 1_609_344
private const val MM_40_FT = 12_192
private const val MAX_LONG_HUNDREDTHS = 99_999
private const val MAX_SHORT_AMOUNT = 99_999

class DistanceTest {
    @Test
    fun oneMileReadsWithItsTrailingZero() {
        assertEquals("1.0", mmToDistanceText(MM_PER_MILE, DistanceUnit.MI))
    }

    @Test
    fun longDistancesKeepUpToTwoDecimals() {
        assertEquals("0.5", roundTrip("0.5", DistanceUnit.MI))
        assertEquals("1.25", roundTrip("1.25", DistanceUnit.MI))
        assertEquals("5.0", roundTrip("5", DistanceUnit.KM))
    }

    @Test
    fun fortyFeetIsStoredExactlyAndReadsAsFortyFeet() {
        assertEquals(MM_40_FT, distanceToMm(BigDecimal("40"), DistanceUnit.FT))
        assertEquals("40", mmToDistanceText(MM_40_FT, DistanceUnit.FT))
    }

    @Test
    fun shortDistancesShowWholeNumbers() {
        assertEquals("12", mmToDistanceText(MM_40_FT, DistanceUnit.M))
    }

    @Test
    fun aMileShowsInFeetOnTheShortScale() {
        assertEquals("5280", mmToDistanceText(MM_PER_MILE, DistanceUnit.FT))
    }

    @Test
    fun everyHundredthOfAMileSurvivesTheRoundTrip() {
        assertEquals(emptyList<Int>(), longRoundTripMismatches(DistanceUnit.MI))
    }

    @Test
    fun everyHundredthOfAKilometerSurvivesTheRoundTrip() {
        assertEquals(emptyList<Int>(), longRoundTripMismatches(DistanceUnit.KM))
    }

    @Test
    fun everyWholeFootSurvivesTheRoundTrip() {
        assertEquals(emptyList<Int>(), shortRoundTripMismatches(DistanceUnit.FT))
    }

    @Test
    fun everyWholeMeterSurvivesTheRoundTrip() {
        assertEquals(emptyList<Int>(), shortRoundTripMismatches(DistanceUnit.M))
    }

    @Test
    fun eachSettingHasAShortUnitOfTheSameSystem() {
        assertEquals(DistanceUnit.FT, DistanceUnit.MI.atScale(DistanceScale.SHORT))
        assertEquals(DistanceUnit.M, DistanceUnit.KM.atScale(DistanceScale.SHORT))
        assertEquals(DistanceUnit.MI, DistanceUnit.FT.atScale(DistanceScale.LONG))
        assertEquals(DistanceUnit.KM, DistanceUnit.M.atScale(DistanceScale.LONG))
    }

    /** The hundredths of [unit] the field accepts, 0.01 to 999.99, that do not read back as entered. */
    private fun longRoundTripMismatches(unit: DistanceUnit): List<Int> =
        (1..MAX_LONG_HUNDREDTHS).filter { hundredth ->
            val amount = BigDecimal.valueOf(hundredth.toLong(), 2)
            val shown = mmToDistanceText(distanceToMm(amount, unit), unit)
            shown.toBigDecimal().compareTo(amount) != 0
        }

    /** The whole amounts of [unit] the field accepts, 1 to 99999, that do not read back as entered. */
    private fun shortRoundTripMismatches(unit: DistanceUnit): List<Int> =
        (1..MAX_SHORT_AMOUNT).filter { whole ->
            val shown = mmToDistanceText(distanceToMm(BigDecimal(whole), unit), unit)
            shown != whole.toString()
        }

    private fun roundTrip(
        typed: String,
        unit: DistanceUnit,
    ): String = mmToDistanceText(distanceToMm(BigDecimal(typed), unit), unit)
}
