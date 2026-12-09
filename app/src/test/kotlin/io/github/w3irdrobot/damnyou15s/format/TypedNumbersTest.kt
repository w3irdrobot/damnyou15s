package io.github.w3irdrobot.damnyou15s.format

import org.junit.Assert.assertEquals
import org.junit.Test

/** The text the set fields accept, and what is stored for it. */
class TypedNumbersTest {
    private val acceptedWeights =
        mapOf(
            "225" to 102_058,
            "0225" to 102_058,
            "184.6" to 83_733,
            "135.5" to 61_462,
            "22.25" to 10_092,
            "1.2" to 544,
            ".5" to 227,
            "0.01" to 5,
            "1999.99" to 907_180,
            "2000" to 907_185,
        )

    private val rejectedWeights =
        listOf(
            // Not a positive amount, or above 2000 lb.
            "0",
            "0.00",
            "2000.01",
            "9999",
            // Signs and scientific notation.
            "+5",
            "-5",
            "1e3",
            "1E3",
            "1e-2",
            // Grouping, which the comma key turns into a third decimal.
            "1,200",
            "1.200",
            "1 200",
            "1_200",
            // More than two decimals, even zeros.
            "22.120",
            "22.125",
            // Too many digits.
            "12345",
            "02000",
            // A point with no digits after it, or more than one point.
            "5.",
            "1.2.3",
            ".",
            // Spaces and other scripts' digits.
            " 5",
            "5 ",
            "٥",
            "５",
            // Words BigDecimal or the JVM would read.
            "NaN",
            "Infinity",
            "0x10",
            "",
        )

    private val acceptedReps =
        mapOf(
            "1" to 1,
            "5" to 5,
            "007" to 7,
            "999" to 999,
        )

    private val rejectedReps =
        listOf("0", "000", "1000", "+5", "-3", "1.5", "1e2", "1,0", " 5", "5 ", "٥", "５", "")

    private val acceptedKilograms =
        mapOf(
            "100" to 100_000,
            "102.06" to 102_060,
            ".5" to 500,
            "0.01" to 10,
            "1000" to 1_000_000,
        )

    private val rejectedKilograms = listOf("0", "1000.01", "1001", "2000", "1.234", "5.", "")

    private val acceptedLongDistances =
        mapOf(
            "1" to 1_609_344,
            "0.5" to 804_672,
            "1.25" to 2_011_680,
            ".5" to 804_672,
            "999.99" to 1_609_327_907,
        )

    private val rejectedLongDistances =
        listOf("0", "0.00", "1000", "1.255", "5.", ".", "+1", "-1", "1e2", "1,5", " 1", "١", "")

    private val acceptedShortDistances =
        mapOf(
            "40" to 12_192,
            "1" to 305,
            "99999" to 30_479_695,
        )

    private val rejectedShortDistances = listOf("0", "00", "40.5", "40.", ".5", "100000", "+40", "-40", "4e1", "")

    private val acceptedDurations =
        mapOf(
            "1" to 1,
            "45" to 45,
            "145" to 105,
            "0145" to 105,
            "959" to 599,
            "1000" to 600,
            // Ninety minutes may be typed as minutes alone.
            "9000" to 5_400,
            "13000" to 5_400,
            "995959" to 359_999,
        )

    private val rejectedDurations =
        listOf("0", "0000", "60", "190", "16000", "1000000", "1:45", "1.5", "+5", "-5", " 5", "٥", "")

    private val acceptedRestDurations =
        acceptedDurations +
            mapOf(
                "60" to 60,
                "060" to 60,
                "0060" to 60,
                "90" to 90,
                "99" to 99,
            )

    private val rejectedRestDurations =
        listOf("0", "0000", "160", "190", "10060", "16000", "1000000", "1:45", "1.5", "+5", "-5", " 5", "٥", "")

    @Test
    fun plainWeightsAreStoredAsTheirGrams() {
        val stored = acceptedWeights.keys.associateWith { typedWeightToGrams(it, WeightUnit.LB) }

        assertEquals(acceptedWeights, stored)
    }

    @Test
    fun anyOtherWeightTextIsRejected() {
        val accepted = rejectedWeights.filter { typedWeightToGrams(it, WeightUnit.LB) != null }

        assertEquals(emptyList<String>(), accepted)
    }

    @Test
    fun plainRepsAreReadAsTheirCount() {
        val read = acceptedReps.keys.associateWith(::typedReps)

        assertEquals(acceptedReps, read)
    }

    @Test
    fun anyOtherRepsTextIsRejected() {
        val accepted = rejectedReps.filter { typedReps(it) != null }

        assertEquals(emptyList<String>(), accepted)
    }

    @Test
    fun plainKilogramsAreStoredAsTheirGrams() {
        val stored = acceptedKilograms.keys.associateWith { typedWeightToGrams(it, WeightUnit.KG) }

        assertEquals(acceptedKilograms, stored)
    }

    @Test
    fun kilogramsOverOneThousandOrOtherwiseMalformedAreRejected() {
        val accepted = rejectedKilograms.filter { typedWeightToGrams(it, WeightUnit.KG) != null }

        assertEquals(emptyList<String>(), accepted)
    }

    @Test
    fun milesWithUpToTwoDecimalsAreStoredAsTheirMillimeters() {
        val stored = acceptedLongDistances.keys.associateWith { typedDistanceToMm(it, DistanceUnit.MI) }

        assertEquals(acceptedLongDistances, stored)
    }

    @Test
    fun anyOtherMilesTextIsRejected() {
        val accepted = rejectedLongDistances.filter { typedDistanceToMm(it, DistanceUnit.MI) != null }

        assertEquals(emptyList<String>(), accepted)
    }

    @Test
    fun wholeFeetAreStoredAsTheirMillimeters() {
        val stored = acceptedShortDistances.keys.associateWith { typedDistanceToMm(it, DistanceUnit.FT) }

        assertEquals(acceptedShortDistances, stored)
    }

    @Test
    fun feetWithDecimalsOrOtherwiseMalformedAreRejected() {
        val accepted = rejectedShortDistances.filter { typedDistanceToMm(it, DistanceUnit.FT) != null }

        assertEquals(emptyList<String>(), accepted)
    }

    @Test
    fun timeDigitsFillFromTheRight() {
        val read = acceptedDurations.keys.associateWith(::typedDurationSeconds)

        assertEquals(acceptedDurations, read)
    }

    @Test
    fun timesWithSixtySecondsOrOtherwiseMalformedAreRejected() {
        val accepted = rejectedDurations.filter { typedDurationSeconds(it) != null }

        assertEquals(emptyList<String>(), accepted)
    }

    @Test
    fun restDurationsAcceptSixtyThroughNinetyNineBareSeconds() {
        val read = acceptedRestDurations.keys.associateWith(::typedRestDurationSeconds)

        assertEquals(acceptedRestDurations, read)
    }

    @Test
    fun restDurationsStillRejectSixtySecondsWithMinutesOrHours() {
        val accepted = rejectedRestDurations.filter { typedRestDurationSeconds(it) != null }

        assertEquals(emptyList<String>(), accepted)
        assertEquals(Typed.Invalid("Up to 59 seconds"), readRestDuration("160"))
        assertEquals(Typed.Invalid("Up to 59 seconds"), readRestDuration("10060"))
        assertEquals(Typed.Value(60), readRestDuration("60"))
        assertEquals(Typed.Value(90), readRestDuration("90"))
    }

    @Test
    fun aStoredTimeIsPrefilledAsTheDigitsThatTypeIt() {
        assertEquals("145", durationToDigits(105))
        assertEquals("13000", durationToDigits(5_400))
        assertEquals(105, typedDurationSeconds(durationToDigits(105)))
    }

    @Test
    fun theLimitMessageNamesTheUnitInUse() {
        assertEquals(Typed.Invalid("Up to 2000 lb"), readWeight("2001", WeightUnit.LB))
        assertEquals(Typed.Invalid("Up to 1000 kg"), readWeight("1001", WeightUnit.KG))
    }

    @Test
    fun aShortDistanceWithDecimalsSaysWholeNumber() {
        assertEquals(Typed.Invalid("Whole number"), readDistance("40.5", DistanceUnit.FT))
    }

    @Test
    fun aTimeSaysWhichPartIsTooLarge() {
        assertEquals(Typed.Invalid("Up to 59 seconds"), readDuration("190"))
        assertEquals(Typed.Invalid("Up to 59 minutes"), readDuration("16000"))
        assertEquals(Typed.Invalid("More than 0"), readDuration("0000"))
    }

    @Test
    fun aBlankFieldReadsAsBlankAndAnAcceptedOneAsItsValue() {
        assertEquals(Typed.Blank, readWeight("", WeightUnit.LB))
        assertEquals(Typed.Value(102_058), readWeight("225", WeightUnit.LB))
        assertEquals(Typed.Value(5), readReps("5"))
        assertEquals(Typed.Value(12_192), readDistance("40", DistanceUnit.FT))
        assertEquals(Typed.Value(105), readDuration("145"))
    }

    @Test
    fun timeDigitsSplitFromTheRight() {
        val clock = ClockDigits.of("13000")

        assertEquals(listOf("1", "30", "00"), listOf(clock.hours, clock.minutes, clock.seconds))
        assertEquals(listOf("", "", "5"), ClockDigits.of("5").let { listOf(it.hours, it.minutes, it.seconds) })
        assertEquals("0", ClockDigits.of("5").secondsPadding)
    }
}
