package io.github.w3irdrobot.damnyou15s.ui.movements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.MovementHistorySet
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.RenameResult
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatRecentDay
import io.github.w3irdrobot.damnyou15s.format.recordValue
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.format.setsSummary
import io.github.w3irdrobot.damnyou15s.records.Records
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** One past session as the list under the chart draws it. */
data class SessionRow(
    val workoutId: Long,
    /** "Tue, Dec 1" */
    val date: String,
    /** "225 × 5 · 225 × 5 · 225 × 6 · 225 × 5", or "3 sets done" for a session of blank sets. */
    val sets: String,
    /** "4 sets" */
    val count: String,
)

/** The movement's record line: its single best set and the day it was set (D-022). */
data class RecordLine(
    /** "225 lb × 6", spelled the way the stop summary's records read. */
    val value: String,
    /** "Today", "Mon", "Nov 26" */
    val day: String,
)

/** The card that shows in the chart's place when there is nothing to chart. */
data class NothingToChart(
    val title: String,
    val reason: String,
)

data class MovementDetailUiState(
    val name: String,
    val kind: MovementKind,
    val chart: MovementChart?,
    val nothingToChart: NothingToChart?,
    val record: RecordLine?,
    val sessions: List<SessionRow>,
    /** Whether the LOGGED AS selector shows: the movement has no sets yet. */
    val canChangeKind: Boolean,
    /** Whether the page offers Rename: only movements the user created (D-036). */
    val canRename: Boolean,
)

private const val STOP_TIMEOUT_MILLIS = 5_000L

private const val NOTHING_TO_CHART_TITLE = "Nothing to chart yet"

// The done-sets note (frame Y4A8Aq7Z4u) names the fields its kind's sets can
// lack. A weight × reps set always carries its reps, so that kind has no
// sentence: its sessions always chart.
private const val DONE_DISTANCE_REASON =
    "Sets logged without a distance or time count as done but don't make a chart or records."

private const val DONE_TIME_REASON =
    "Sets logged without a time count as done but don't make a chart or records."

/** The section label over the movement's single record, as the two drawn frames write it. */
internal fun recordLabel(kind: MovementKind): String =
    when (kind) {
        MovementKind.WEIGHT_REPS -> "Heaviest"
        MovementKind.DISTANCE -> "Longest"
        MovementKind.TIME -> "Record"
    }

class MovementDetailViewModel(
    private val movementId: Long,
    private val repository: WorkoutRepository,
    private val pendingRestores: PendingRestores,
    unitSettings: UnitSettings,
    private val clock: Clock,
) : ViewModel() {
    /** Null while loading. */
    val uiState: StateFlow<MovementDetailUiState?> =
        combine(
            repository.movement(movementId),
            repository.movementHistory(movementId),
            unitSettings.units,
            pendingRestores.covered,
        ) { movement, history, units, covered ->
            movement?.let {
                toDetail(it, history, units, clock.instant(), clock.zone, movementId in covered)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /**
     * Changes the movement's kind. The selector only shows while the
     * movement has no sets, so a refusal, from a set logged in the meantime,
     * just lets the page refresh with the selector gone.
     */
    fun setKind(kind: MovementKind) {
        viewModelScope.launch { repository.setMovementKind(movementId, kind) }
    }

    private var renameJob: Job? = null
    private val mutableDuplicateName = MutableStateFlow(false)

    /** Whether the last rename was refused because another movement has the name. */
    val duplicateName: StateFlow<Boolean> = mutableDuplicateName.asStateFlow()

    fun clearDuplicateName() {
        mutableDuplicateName.value = false
    }

    /** Renames the movement, calling [onDone] unless another movement has the name. */
    fun rename(
        name: String,
        onDone: () -> Unit,
    ) {
        if (renameJob?.isActive == true || name.isBlank()) return
        renameJob =
            viewModelScope.launch {
                when (repository.renameMovement(movementId, name)) {
                    RenameResult.DUPLICATE -> mutableDuplicateName.value = true
                    RenameResult.RENAMED, RenameResult.NOT_RENAMED -> onDone()
                }
            }
    }
}

/**
 * The movement's page from its whole history: the chart of each finished
 * session's top set, the single record over every set, active workout
 * included, and the past sessions (D-022). [kindLocked] is true while a
 * pending Undo could bring the movement's sets back: the movement counts
 * as having sets then, so its kind stays locked.
 */
internal fun toDetail(
    movement: Movement,
    history: List<MovementHistorySet>,
    units: DisplayUnits,
    now: Instant,
    zone: ZoneId,
    kindLocked: Boolean,
): MovementDetailUiState {
    val kind = movement.kind
    val movementUnits = units.forScale(movement.distanceScale)
    val sessions = movementSessions(history)
    val allSets = history.map { it.set }
    val chart = movementChart(sessions, kind, movementUnits)
    val record =
        Records.bestSet(allSets, kind)?.let { best ->
            val setAt = history.first { it.set.id == best.id }.workoutStartedAt
            RecordLine(recordValue(best, kind, movementUnits), formatRecentDay(setAt, now, zone))
        }
    return MovementDetailUiState(
        name = movement.name,
        kind = kind,
        chart = chart,
        nothingToChart = nothingToChart(kind, history, sessions, chart),
        record = record,
        sessions =
            sessions.map { session ->
                SessionRow(
                    workoutId = session.workoutId,
                    date = formatDay(session.startedAt, now, zone),
                    sets = setsSummary(session.sets, kind, movementUnits),
                    count = setCount(session.sets.size),
                )
            },
        canChangeKind = history.isEmpty() && !kindLocked,
        canRename = movement.isCustom,
    )
}

/**
 * The note that replaces the chart when no session has a point: the done sets
 * frame Y4A8Aq7Z4u explains, or, when the movement's only sets are in the
 * workout still running, that past sessions are what chart. A weight × reps
 * movement never needs the note: its sets always carry reps, so its sessions
 * always chart, and it answers null.
 */
private fun nothingToChart(
    kind: MovementKind,
    history: List<MovementHistorySet>,
    sessions: List<MovementSession>,
    chart: MovementChart?,
): NothingToChart? {
    if (chart != null || history.isEmpty()) {
        return null
    }
    if (sessions.isEmpty()) {
        return NothingToChart(NOTHING_TO_CHART_TITLE, "Finish a workout and its sessions will show up here.")
    }
    val reason =
        when (kind) {
            MovementKind.DISTANCE -> DONE_DISTANCE_REASON
            MovementKind.TIME -> DONE_TIME_REASON
            MovementKind.WEIGHT_REPS -> null
        }
    return reason?.let { NothingToChart(NOTHING_TO_CHART_TITLE, it) }
}
