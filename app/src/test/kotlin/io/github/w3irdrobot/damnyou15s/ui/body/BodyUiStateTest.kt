package io.github.w3irdrobot.damnyou15s.ui.body

import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.gramsToWeight
import io.github.w3irdrobot.damnyou15s.ui.components.ChartPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

private val NOW = Instant.parse("2026-12-01T18:00:00Z")
private val CHICAGO: ZoneId = ZoneId.of("America/Chicago")

/** What the Body tab shows for stored entries. */
class BodyUiStateTest {
    private val entries =
        listOf(
            BodyWeight(id = 1, measuredAt = Instant.parse("2025-12-30T14:00:00Z"), weightGrams = 85_230),
            BodyWeight(id = 2, measuredAt = Instant.parse("2026-11-30T13:05:00Z"), weightGrams = 84_731),
            BodyWeight(id = 3, measuredAt = Instant.parse("2026-12-01T13:05:00Z"), weightGrams = 90_718),
        )

    @Test
    fun noEntriesIsTheEmptyState() {
        assertEquals(BodyUiState.Empty(WeightUnit.LB), bodyUiState(emptyList(), WeightUnit.LB, NOW, CHICAGO))
    }

    @Test
    fun theLatestEntryIsTheNewestByTime() {
        val state = bodyUiState(entries, WeightUnit.LB, NOW, CHICAGO) as BodyUiState.Content

        assertEquals("Tue, Dec 1", state.latestDateLabel)
        assertEquals("200", state.latestWeight)
    }

    @Test
    fun entriesAreListedNewestFirstWithTheirLabels() {
        val state = bodyUiState(entries, WeightUnit.LB, NOW, CHICAGO) as BodyUiState.Content

        assertEquals(listOf(3L, 2L, 1L), state.entries.map { it.id })
        assertEquals(listOf("Tue, Dec 1", "Mon, Nov 30", "Tue, Dec 30, 2025"), state.entries.map { it.dateLabel })
        assertEquals(listOf("200 lb", "186.8 lb", "187.9 lb"), state.entries.map { it.weightLabel })
        assertEquals(listOf(90_718, 84_731, 85_230), state.entries.map { it.weightGrams })
    }

    @Test
    fun theChartPlotsEveryEntryOldestFirstInPounds() {
        val state = bodyUiState(entries, WeightUnit.LB, NOW, CHICAGO) as BodyUiState.Content

        assertEquals(
            entries.map { ChartPoint(it.measuredAt, gramsToWeight(it.weightGrams, WeightUnit.LB)) },
            state.chartPoints,
        )
    }

    @Test
    fun daysAreReadInTheGivenZone() {
        // 03:30 UTC on Dec 1 is still Nov 30 in Chicago.
        val late = listOf(BodyWeight(id = 1, measuredAt = Instant.parse("2026-12-01T03:30:00Z"), weightGrams = 83_733))

        val state = bodyUiState(late, WeightUnit.LB, NOW, CHICAGO) as BodyUiState.Content

        assertEquals("Mon, Nov 30", state.latestDateLabel)
    }

    @Test
    fun wholeWeightsReadWithoutADecimal() {
        val grams = listOf(90_718, 83_733, 83_461, 45)
        val rows =
            grams.mapIndexed { index, weight ->
                BodyWeight(
                    id = index + 1L,
                    measuredAt = NOW.minusSeconds(60L * (grams.size - index)),
                    weightGrams = weight,
                )
            }

        val state = bodyUiState(rows, WeightUnit.LB, NOW, CHICAGO) as BodyUiState.Content

        // 200, 184.6, 184.0, and 0.1 lb as stored grams, newest first.
        assertEquals(listOf("0.1 lb", "184 lb", "184.6 lb", "200 lb"), state.entries.map { it.weightLabel })
        assertEquals("0.1", state.latestWeight)
    }

    @Test
    fun kilogramsChangeTheLabelsAndTheChartButNotTheGrams() {
        val state = bodyUiState(entries, WeightUnit.KG, NOW, CHICAGO) as BodyUiState.Content

        assertEquals(WeightUnit.KG, state.unit)
        assertEquals("90.7", state.latestWeight)
        assertEquals(listOf("90.7 kg", "84.7 kg", "85.2 kg"), state.entries.map { it.weightLabel })
        assertEquals(listOf(90_718, 84_731, 85_230), state.entries.map { it.weightGrams })
        assertEquals(listOf(85.23, 84.731, 90.718), state.chartPoints.map { it.value })
    }

    @Test
    fun aWholeKilogramReadsWithoutADecimal() {
        val rows = listOf(BodyWeight(id = 1, measuredAt = NOW.minusSeconds(60), weightGrams = 90_000))

        val state = bodyUiState(rows, WeightUnit.KG, NOW, CHICAGO) as BodyUiState.Content

        assertEquals("90", state.latestWeight)
        assertEquals(listOf("90 kg"), state.entries.map { it.weightLabel })
    }
}
