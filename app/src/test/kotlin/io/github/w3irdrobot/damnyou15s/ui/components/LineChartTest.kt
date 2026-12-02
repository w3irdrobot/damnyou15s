package io.github.w3irdrobot.damnyou15s.ui.components

import io.github.w3irdrobot.damnyou15s.format.WEIGHT_AXIS_STEP
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.gramsToWeight
import io.github.w3irdrobot.damnyou15s.format.typedWeightToGrams
import io.github.w3irdrobot.damnyou15s.format.weightAxisText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

private const val HALF_A_GRAM_IN_POUNDS = 0.0011

class LineChartTest {
    /** The gridline labels a person reads for a series from [low] to [high], typed and shown in [unit]. */
    private fun labelsFor(
        low: String,
        high: String,
        unit: WeightUnit = WeightUnit.LB,
    ): List<String> = weightScale(low, high, unit).gridlines.map(::weightAxisText)

    /** The scale for weights typed in [unit], stored as grams, and read back in [unit]. */
    private fun weightScale(
        low: String,
        high: String,
        unit: WeightUnit = WeightUnit.LB,
    ): ChartScale {
        val amounts = listOf(low, high).map { gramsToWeight(typedWeightToGrams(it, unit)!!, unit) }
        return chartScale(amounts.min(), amounts.max(), WEIGHT_AXIS_STEP)
    }

    @Test
    fun theFramesDataReads183To189() {
        // AeMm78h9Yk: entries from 184.6 to 188.3 lb under gridlines 183, 186, 189.
        assertEquals(listOf("183", "186", "189"), labelsFor("184.6", "188.3"))
    }

    @Test
    fun gridlineLabelsNameWhereTheLinesAre() {
        val series =
            listOf(
                "184.6" to "188.3",
                "184.6" to "184.7",
                "184.64" to "184.65",
                "183" to "189",
                "153.8" to "200",
                "120" to "260",
                "0.1" to "2000",
                "1999.9" to "2000",
                "0.5" to "0.5",
            )
        for ((low, high) in series) {
            val scale = weightScale(low, high)
            for (line in scale.gridlines) {
                val label = weightAxisText(line)
                assertEquals("$low..$high: label $label for a line at $line", label.toDouble(), line, 1e-9)
            }
        }
    }

    @Test
    fun gridlinesHoldEverySeriesAndNeverRepeatALabel() {
        val series =
            listOf("184.6" to "184.6", "184.6" to "184.7", "184.64" to "184.65", "0.1" to "0.1", "2000" to "2000")
        for ((low, high) in series) {
            val scale = weightScale(low, high)
            val labels = scale.gridlines.map(::weightAxisText)
            assertEquals("$low..$high: $labels", 3, labels.distinct().size)
            // Stored grams read back up to half a gram (0.0011 lb) off; that close counts as on the line.
            assertTrue("$low..$high: bottom ${scale.bottom}", scale.bottom <= low.toDouble() + HALF_A_GRAM_IN_POUNDS)
            assertTrue("$low..$high: top ${scale.top}", scale.top >= high.toDouble() - HALF_A_GRAM_IN_POUNDS)
        }
    }

    @Test
    fun kilogramLabelsNameWhereTheLinesAreToo() {
        // The frame's 184.6 to 188.3 lb is about 83.7 to 85.4 kg.
        assertEquals(listOf("82", "84", "86"), labelsFor("83.7", "85.4", WeightUnit.KG))
        for ((low, high) in listOf("83.7" to "85.4", "83.75" to "83.76", "90" to "90", "0.1" to "1000")) {
            for (line in weightScale(low, high, WeightUnit.KG).gridlines) {
                assertEquals("$low..$high kg: line at $line", weightAxisText(line).toDouble(), line, 1e-9)
            }
        }
    }

    @Test
    fun aLightFlatSeriesGetsNoNegativeGridline() {
        assertEquals(listOf("0.4", "0.5", "0.6"), labelsFor("0.5", "0.5"))
        assertEquals(listOf("0", "0.1", "0.2"), labelsFor("0.1", "0.1"))
    }

    @Test
    fun aSingleValueSitsOnTheMiddleLine() {
        val scale = weightScale("184.6", "184.6")

        assertEquals(listOf("184.5", "184.6", "184.7"), scale.gridlines.map(::weightAxisText))
    }

    @Test
    fun stepsAreNiceNumbers() {
        assertEquals(listOf("184", "186", "188"), labelsFor("184.6", "187.9"))
        assertEquals(listOf("150", "175", "200"), labelsFor("153.8", "200"))
        assertEquals(listOf("100", "200", "300"), labelsFor("120", "260"))
        assertEquals(listOf("0", "1000", "2000"), labelsFor("0.1", "2000"))
    }

    @Test
    fun xAxisLabelsCollapseToOneWhenEverythingLandsOnOneDay() {
        val ticks =
            xAxisTicks(Instant.parse("2026-10-26T07:00:00Z"), Instant.parse("2026-10-26T19:00:00Z"), ZoneOffset.UTC)

        assertEquals(listOf(XTick("Oct 26", 0.5f)), ticks)
    }

    @Test
    fun xAxisLabelsSpellDaysWhenMonthsRepeat() {
        val ticks =
            xAxisTicks(Instant.parse("2026-10-26T00:00:00Z"), Instant.parse("2026-11-06T00:00:00Z"), ZoneOffset.UTC)

        assertEquals(listOf("Oct 26", "Oct 31", "Nov 6"), ticks.map { it.text })
    }

    @Test
    fun xAxisLabelsDropTheMiddleTickWhenItRepeatsAnEdge() {
        val ticks =
            xAxisTicks(Instant.parse("2026-12-02T00:00:00Z"), Instant.parse("2026-12-03T00:00:00Z"), ZoneOffset.UTC)

        assertEquals(listOf("Dec 2", "Dec 3"), ticks.map { it.text })
        assertEquals(listOf(0f, 1f), ticks.map { it.fraction })
    }

    @Test
    fun xAxisLabelsDropTheMiddleTickWhenItRepeatsAcrossMidnight() {
        val ticks =
            xAxisTicks(Instant.parse("2026-10-26T23:00:00Z"), Instant.parse("2026-10-27T01:00:00Z"), ZoneOffset.UTC)

        assertEquals(listOf("Oct 26", "Oct 27"), ticks.map { it.text })
    }

    @Test
    fun xAxisLabelsUseMonthsWhenSpanningMonths() {
        val ticks =
            xAxisTicks(Instant.parse("2026-10-26T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC)

        assertEquals(listOf("Oct", "Nov", "Dec"), ticks.map { it.text })
        assertEquals(listOf(0f, 0.5f, 1f), ticks.map { it.fraction })
    }

    @Test
    fun xAxisLabelsNameTheYearWhenTheRangeCrossesOne() {
        val months =
            xAxisTicks(Instant.parse("2024-09-15T00:00:00Z"), Instant.parse("2026-12-02T00:00:00Z"), ZoneOffset.UTC)
        val days =
            xAxisTicks(Instant.parse("2024-12-02T00:00:00Z"), Instant.parse("2026-12-02T00:00:00Z"), ZoneOffset.UTC)
        val newYear =
            xAxisTicks(Instant.parse("2025-12-20T00:00:00Z"), Instant.parse("2026-01-10T00:00:00Z"), ZoneOffset.UTC)

        assertEquals(listOf("Sep 2024", "Oct 2025", "Dec 2026"), months.map { it.text })
        assertEquals(listOf("Dec 2, 2024", "Dec 2, 2025", "Dec 2, 2026"), days.map { it.text })
        assertEquals(listOf("Dec 20, 2025", "Dec 30, 2025", "Jan 10, 2026"), newYear.map { it.text })
    }
}
