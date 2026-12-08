package io.github.w3irdrobot.damnyou15s.ui.movements

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

// Canonical units (D-004, D-023): grams, millimeters, seconds.
private const val LB_25 = 11_340
private const val LB_225 = 102_058
private const val FT_40 = 12_192
private const val MI_1_0 = 1_609_344

private val NOV_24 = Instant.parse("2026-11-24T17:00:00Z")
private val DEC_1 = Instant.parse("2026-12-01T17:00:00Z")

/** The top-set chart's rules: what a movement's finished sessions plot, and in what unit (D-022, D-023). */
class MovementProgressionTest {
    @Test
    fun aWeightedMovementChartsAddedWeightWithBodyweightCountingAsNone() {
        // Newest first, the order movementSessions hands the chart.
        val sessions =
            listOf(
                session(2, DEC_1, set(2, weightGrams = LB_25, reps = 8)),
                session(1, NOV_24, set(1, reps = 9)),
            )

        val chart = movementChart(sessions, MovementKind.WEIGHT_REPS, DisplayUnits())!!

        // A bodyweight session plots zero added weight; a weighted one its weight.
        assertEquals(25.0, chart.points[0].value, 1e-3)
        assertEquals(0.0, chart.points[1].value, 1e-9)
        assertEquals("25", chart.value)
        assertEquals("lb", chart.unit)
        assertEquals(listOf("0", "10", "20", "30", "40", "50"), (0..5).map { chart.axisLabel(it * 10.0) })
    }

    @Test
    fun aMovementWithNoWeightedSetChartsReps() {
        // Newest first, the order movementSessions hands the chart.
        val sessions =
            listOf(
                session(2, DEC_1, set(2, reps = 9)),
                session(1, NOV_24, set(1, reps = 8)),
            )

        val chart = movementChart(sessions, MovementKind.WEIGHT_REPS, DisplayUnits())!!

        assertEquals(listOf(9.0, 8.0), chart.points.map { it.value })
        assertEquals("9", chart.value)
        assertEquals("reps", chart.unit)
    }

    @Test
    fun aShortScaleDistanceChartsWholeFeet() {
        val sessions = listOf(session(1, DEC_1, set(1, distanceMm = FT_40)))
        val units = DisplayUnits().forScale(DistanceScale.SHORT)

        val chart = movementChart(sessions, MovementKind.DISTANCE, units)!!

        assertEquals(listOf(40.0), chart.points.map { it.value })
        assertEquals("40", chart.value)
        assertEquals("ft", chart.unit)
        assertEquals(listOf("30", "35", "40"), listOf(30.0, 35.0, 40.0).map(chart.axisLabel))
    }

    @Test
    fun aLongDistanceKeepsItsDecimals() {
        val sessions = listOf(session(1, DEC_1, set(1, distanceMm = MI_1_0)))

        val chart = movementChart(sessions, MovementKind.DISTANCE, DisplayUnits())!!

        assertEquals("1.0", chart.value)
        assertEquals("mi", chart.unit)
        assertEquals(listOf("0.8", "1.0", "1.2"), listOf(0.8, 1.0, 1.2).map(chart.axisLabel))
    }

    @Test
    fun aTimedMovementChartsSecondsReadLikeAClock() {
        val sessions = listOf(session(1, DEC_1, set(1, durationSeconds = 105)))

        val chart = movementChart(sessions, MovementKind.TIME, DisplayUnits())!!

        assertEquals(listOf(105.0), chart.points.map { it.value })
        assertEquals("1:45", chart.value)
        assertNull(chart.unit)
        assertEquals(listOf("0:40", "1:20", "2:00"), listOf(40.0, 80.0, 120.0).map(chart.axisLabel))
    }

    @Test
    fun aSessionOfOnlyBlankSetsLeavesNoChart() {
        val sessions = listOf(session(1, DEC_1, set(1)))

        assertNull(movementChart(sessions, MovementKind.DISTANCE, DisplayUnits()))
    }

    @Test
    fun kilogramsChartThroughTheSetting() {
        val sessions = listOf(session(1, DEC_1, set(1, weightGrams = LB_225, reps = 5)))
        val units = DisplayUnits(weight = WeightUnit.KG)

        val chart = movementChart(sessions, MovementKind.WEIGHT_REPS, units)!!

        assertEquals(102.058, chart.points.single().value, 1e-9)
        assertEquals("102.06", chart.value)
        assertEquals("kg", chart.unit)
    }

    private fun set(
        id: Long,
        workoutMovementId: Long = 1,
        position: Int = 1,
        weightGrams: Int? = null,
        reps: Int? = null,
        distanceMm: Int? = null,
        durationSeconds: Int? = null,
    ): SetEntry =
        SetEntry(
            id = id,
            workoutMovementId = workoutMovementId,
            position = position,
            loggedAt = DEC_1,
            weightGrams = weightGrams,
            reps = reps,
            distanceMm = distanceMm,
            durationSeconds = durationSeconds,
        )

    private fun session(
        workoutId: Long,
        startedAt: Instant,
        vararg sets: SetEntry,
    ): MovementSession = MovementSession(workoutId, startedAt, sets.toList())
}
