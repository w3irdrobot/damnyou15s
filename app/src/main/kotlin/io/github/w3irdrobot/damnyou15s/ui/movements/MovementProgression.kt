package io.github.w3irdrobot.damnyou15s.ui.movements

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementHistorySet
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WEIGHT_AXIS_STEP
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.distanceAxisText
import io.github.w3irdrobot.damnyou15s.format.formatSetDuration
import io.github.w3irdrobot.damnyou15s.format.gramsToWeight
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.mmToDistance
import io.github.w3irdrobot.damnyou15s.format.mmToDistanceText
import io.github.w3irdrobot.damnyou15s.format.repsUnit
import io.github.w3irdrobot.damnyou15s.format.weightAxisText
import io.github.w3irdrobot.damnyou15s.records.Records
import io.github.w3irdrobot.damnyou15s.ui.components.ChartPoint
import java.time.Instant

// The finest gridline steps the axis labels name exactly (D-025): a long
// distance shows two decimals, a short one whole units, and reps, like whole
// seconds, are whole numbers.
private const val LONG_DISTANCE_AXIS_STEP = 0.01
private const val SHORT_DISTANCE_AXIS_STEP = 1.0
private const val REPS_AXIS_STEP = 1.0
private const val SECONDS_AXIS_STEP = 1.0

/** One session of a movement: a finished workout that logged at least one of its sets. */
internal data class MovementSession(
    val workoutId: Long,
    val startedAt: Instant,
    val sets: List<SetEntry>,
)

/** A session and the top set its chart point plots. */
internal data class SessionTopSet(
    val session: MovementSession,
    val top: SetEntry,
)

/** How a movement's chart is drawn: its points and how its axis reads them. */
data class MovementChart(
    /** The card's left header: "Top set per session", "Longest hold per session", ... */
    val label: String,
    /** The latest session's top set as the card's header reads it: "225", "9", "1:45", "1.0". */
    val value: String,
    /** The unit the header's value carries, drawn smaller: "lb", "reps", "mi"; null for a clock like "1:45". */
    val unit: String?,
    val points: List<ChartPoint>,
    val axisLabel: (Double) -> String,
    val minStep: Double,
)

/**
 * The movement's finished sessions, newest first, from its history rows. A
 * workout the movement was added to without logging a set is not a session,
 * and neither is the active workout, which is not a past session yet.
 */
internal fun movementSessions(history: List<MovementHistorySet>): List<MovementSession> =
    history
        .filter { it.workoutEndedAt != null }
        .groupBy { it.set.workoutMovementId }
        .map { (_, rows) ->
            MovementSession(
                workoutId = rows.first().workoutId,
                startedAt = rows.first().workoutStartedAt,
                sets = rows.map { it.set }.sortedBy { it.position },
            )
        }.sortedByDescending { it.startedAt }

/**
 * The movement's chart (D-022): one point per session that logged a set with
 * the number its kind records, the session's top set picked by the record
 * rule ([Records.bestSet], D-020). [sessions] must be newest first, the order
 * [movementSessions] returns. A weight × reps movement charts the added
 * weight of each session's top set, with a bodyweight set counting as none
 * the same way records compare them; a movement with no weighted set among
 * its finished sessions charts its reps instead, since its weights would all
 * read zero. A distance movement charts in its own unit (D-023) and a timed
 * one seconds. Null when no session has a point, the state frame Y4A8Aq7Z4u
 * draws its note for.
 */
internal fun movementChart(
    sessions: List<MovementSession>,
    kind: MovementKind,
    units: DisplayUnits,
): MovementChart? {
    val topSets =
        sessions.mapNotNull { session ->
            Records.bestSet(session.sets, kind)?.let { SessionTopSet(session, it) }
        }
    if (topSets.isEmpty()) {
        return null
    }
    return when (kind) {
        MovementKind.WEIGHT_REPS -> weightChart(topSets, units.weight)
        MovementKind.DISTANCE -> distanceChart(topSets, units.distance)
        MovementKind.TIME -> timeChart(topSets)
    }
}

private fun weightChart(
    topSets: List<SessionTopSet>,
    unit: WeightUnit,
): MovementChart {
    val hasWeightedSet = topSets.any { it.top.weightGrams != null }
    // The latest session's top set names the card's value; the sessions arrive
    // newest first, so the latest is the first entry.
    val latest = topSets.first().top
    val weightGrams = latest.weightGrams ?: 0
    return if (hasWeightedSet) {
        MovementChart(
            label = "Top set per session",
            value = gramsToWeightText(weightGrams, unit),
            unit = unit.label,
            points =
                topSets.map { (session, top) ->
                    ChartPoint(session.startedAt, gramsToWeight(top.weightGrams ?: 0, unit))
                },
            axisLabel = ::weightAxisText,
            minStep = WEIGHT_AXIS_STEP,
        )
    } else {
        val reps = latest.reps ?: 0
        MovementChart(
            label = "Top set per session",
            value = reps.toString(),
            unit = repsUnit(reps),
            points = topSets.map { (session, top) -> ChartPoint(session.startedAt, (top.reps ?: 0).toDouble()) },
            axisLabel = { amount -> amount.toInt().toString() },
            minStep = REPS_AXIS_STEP,
        )
    }
}

private fun distanceChart(
    topSets: List<SessionTopSet>,
    unit: DistanceUnit,
): MovementChart {
    val latest = topSets.first().top
    val millimeters = latest.distanceMm ?: 0
    return MovementChart(
        label = "Longest distance per session",
        value = mmToDistanceText(millimeters, unit),
        unit = unit.label,
        points =
            topSets.map { (session, top) ->
                ChartPoint(session.startedAt, mmToDistance(top.distanceMm ?: 0, unit))
            },
        axisLabel = { amount -> distanceAxisText(amount, unit) },
        minStep = if (unit.scale == DistanceScale.LONG) LONG_DISTANCE_AXIS_STEP else SHORT_DISTANCE_AXIS_STEP,
    )
}

private fun timeChart(topSets: List<SessionTopSet>): MovementChart {
    val latest = topSets.first().top
    val seconds = latest.durationSeconds ?: 0
    return MovementChart(
        label = "Longest hold per session",
        value = formatSetDuration(seconds),
        unit = null,
        points = topSets.map { (session, top) -> ChartPoint(session.startedAt, (top.durationSeconds ?: 0).toDouble()) },
        axisLabel = { amount -> formatSetDuration(amount.toInt()) },
        minStep = SECONDS_AXIS_STEP,
    )
}
