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

    @Test
    fun plainWeightsAreStoredAsTheirGrams() {
        val stored = acceptedWeights.keys.associateWith(::typedPoundsToGrams)

        assertEquals(acceptedWeights, stored)
    }

    @Test
    fun anyOtherWeightTextIsRejected() {
        val accepted = rejectedWeights.filter { typedPoundsToGrams(it) != null }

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
}
