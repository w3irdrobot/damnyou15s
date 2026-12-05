package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.LastSession
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerMath
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovementWithSets
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.formatClockTime
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.formatRecentDay
import io.github.w3irdrobot.damnyou15s.format.movementCount
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.format.setsSummary
import io.github.w3irdrobot.damnyou15s.notify.RestTimerController
import io.github.w3irdrobot.damnyou15s.ui.components.PendingUndo
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import io.github.w3irdrobot.damnyou15s.ui.ticker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant

data class MovementUi(
    val workoutMovementId: Long,
    val movementId: Long,
    val name: String,
    val kind: MovementKind,
    val sets: List<SetEntry>,
    val units: DisplayUnits,
    val summary: String,
    val count: String,
    /** The sets from the last earlier workout with this movement; null if it was never logged. */
    val lastTime: LastTime?,
    /** The movement's note, shown on its open card. */
    val note: String?,
)

/** "Last time, Nov 24:" then "225 × 5 · 225 × 5 · 225 × 4", drawn in two colors. */
data class LastTime(
    val label: String,
    val sets: String,
)

/** The visible rest bar: "1:42" and the line's remaining fraction. */
data class RestTimerUi(
    val remaining: String,
    val remainingFraction: Float,
)

sealed interface ActiveWorkoutUiState {
    data object Loading : ActiveWorkoutUiState

    /** Nothing is running, so the screen has nothing to show. */
    data object NoActiveWorkout : ActiveWorkoutUiState

    data class Active(
        val workoutId: Long,
        val elapsed: String,
        val since: String,
        val movements: List<MovementUi>,
        /** The workout's note, when it has one; the top bar's note button shows it. */
        val note: String?,
        /** The open movement takes sets; the others show collapsed. */
        val openMovementId: Long?,
        /** What the open movement's fields hold; null with no movement open. */
        val input: SetInput?,
        /** "1 hr 3 min, 4 movements, 13 sets." for the Stop dialog. */
        val stopSummary: String,
        /** Null when no rest is running, including after it reached zero. */
        val rest: RestTimerUi?,
    ) : ActiveWorkoutUiState {
        val openMovement: MovementUi?
            get() = movements.firstOrNull { it.workoutMovementId == openMovementId }

        fun shows(setId: Long): Boolean = movements.any { movement -> movement.sets.any { it.id == setId } }

        /** Whether every entry of the movement shows the distance [scale], as after a switch is written. */
        fun showsScale(
            movementId: Long,
            scale: DistanceScale,
        ): Boolean =
            movements
                .filter { it.movementId == movementId }
                .all { it.units.distance.scale == scale }
    }
}

private const val STOP_TIMEOUT_MILLIS = 5_000L

// A second tap on Log this soon after a set is logged is taken as a double tap.
private const val LOG_COOLDOWN_MILLIS = 1_000L

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModel(
    private val repository: WorkoutRepository,
    private val unitSettings: UnitSettings,
    private val restTimer: RestTimerController,
    private val clock: Clock,
) : ViewModel() {
    private val restMath = RestTimerMath(clock)

    /** The pending undo for the last delete; the screen shows it as a snackbar. */
    val undo = UndoTracker(viewModelScope)

    private val workout =
        repository.activeWorkout.flatMapLatest { active ->
            if (active == null) flowOf(null) else repository.workout(active.id)
        }

    /** The workout with each movement's last session before it, read again as the workout changes. */
    private val workoutWithHistory =
        workout.mapLatest { current ->
            current?.let { WorkoutWithHistory(it, lastSessionsBefore(it)) }
        }

    /** The last Log tap's write; further taps are ignored while it runs. */
    private var logging: Job? = null

    /** The last distance scale switch; further taps, and Log, wait until it shows. */
    private var scaleSwitch: Job? = null

    private val openMovementFields = OpenMovementFields()

    val fields: SetFields = openMovementFields.fields

    val uiState: StateFlow<ActiveWorkoutUiState> =
        combine(
            workoutWithHistory,
            openMovementFields.text,
            restTimer.state,
            ticker(clock),
        ) { log, text, rest, now ->
            when {
                log == null -> ActiveWorkoutUiState.NoActiveWorkout
                text.units == null -> ActiveWorkoutUiState.Loading
                else -> activeState(log, text, text.units, rest, now)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ActiveWorkoutUiState.Loading)

    init {
        viewModelScope.launch { unitSettings.units.collect(openMovementFields::showIn) }
        // Coming back to a running workout prefills from the last movement's last set.
        viewModelScope.launch {
            val current = workout.filterNotNull().first()
            current.movements.lastOrNull()?.let { openMovementFields.fill(it) }
        }
    }

    /**
     * Opens a movement for logging and prefills from its last set (D-026). The
     * card it replaces stays open until the movement is read, so its fields
     * are never read as the new movement's.
     */
    fun openMovement(workoutMovementId: Long) {
        viewModelScope.launch {
            val movement = workout.mapNotNull { it?.entry(workoutMovementId) }.first()
            openMovementFields.fill(movement)
        }
    }

    /**
     * Logs the typed set to the open movement. The fields keep their values for
     * the next set. A tap is ignored until the last set shows on screen and for
     * a second after, so a double tap does not log a set twice.
     */
    fun logSet() {
        val isBusy = logging?.isActive == true || scaleSwitch?.isActive == true
        if (isBusy) {
            return
        }
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val input = state.input ?: return
        val values = input.values() ?: return
        logging =
            viewModelScope.launch {
                val setId = repository.logSet(input.draft.workoutMovementId, values)
                restTimer.start(state.workoutId)
                uiState.first { it !is ActiveWorkoutUiState.Active || it.shows(setId) }
                delay(LOG_COOLDOWN_MILLIS)
            }
    }

    fun minus30() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        restTimer.subtractThirtySeconds(state.workoutId)
    }

    fun plus30() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        restTimer.addThirtySeconds(state.workoutId)
    }

    fun skipRest() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        restTimer.skip(state.workoutId)
    }

    /**
     * Switches the open distance movement between its long and short unit
     * (D-023). The distance in the field keeps its length: the field is
     * rewritten from the millimeters it holds, and keeps those millimeters
     * until it is edited, so switching back and forth or logging after a
     * switch never compounds rounding. A distance that is not valid is cleared
     * rather than read in the other unit. Taps are ignored until the movement
     * shows the new scale, so a double tap cannot switch twice.
     */
    fun switchDistanceScale() {
        if (scaleSwitch?.isActive == true) {
            return
        }
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val movement = state.openMovement ?: return
        val input = state.input ?: return
        if (input.kind != MovementKind.DISTANCE) {
            return
        }
        val isLong = input.units.distance.scale == DistanceScale.LONG
        val newScale = if (isLong) DistanceScale.SHORT else DistanceScale.LONG
        val switchedUnits = input.units.forScale(newScale)
        openMovementFields.switchUnits(input.draft, switchedUnits)
        val movementId = movement.movementId
        scaleSwitch =
            viewModelScope.launch {
                repository.setDistanceScale(movementId, newScale)
                uiState.first { it !is ActiveWorkoutUiState.Active || it.showsScale(movementId, newScale) }
            }
    }

    fun finish(onFinished: (workoutId: Long) -> Unit) {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        viewModelScope.launch {
            repository.finishWorkout(state.workoutId)
            onFinished(state.workoutId)
        }
    }

    /** Rewrites a set in place. */
    fun updateSet(
        setId: Long,
        values: SetValues,
    ) {
        viewModelScope.launch { repository.updateSet(setId, values) }
    }

    /** Deletes a set; the snackbar offers Undo. */
    fun deleteSet(set: SetEntry) {
        viewModelScope.launch {
            repository.deleteSet(set.id)?.let { deleted ->
                undo.track(
                    PendingUndo("Set ${deleted.set.position} deleted") {
                        repository.restoreSet(deleted)
                    },
                )
            }
        }
    }

    /** Removes a movement with its sets; the snackbar offers Undo. */
    fun removeMovement(movement: MovementUi) {
        val wasOpen = openMovementFields.draftMovementId == movement.workoutMovementId
        viewModelScope.launch {
            repository.removeMovement(movement.workoutMovementId)?.let { removed ->
                undo.track(
                    PendingUndo("${movement.name} removed") {
                        repository.restoreMovement(removed)
                    },
                )
                if (wasOpen) {
                    // The fields still hold the removed movement's text; fill them
                    // from the survivor's last set instead of leaking it across.
                    val survivor =
                        workout
                            .first { state ->
                                state == null ||
                                    state.movements.none { it.workoutMovement.id == removed.workoutMovement.id }
                            }?.movements
                            ?.lastOrNull()
                    if (survivor != null) {
                        openMovementFields.fill(survivor)
                    } else {
                        openMovementFields.clearFields()
                    }
                }
            }
        }
    }

    /** Sets the workout's note; a blank note clears it. */
    fun setWorkoutNote(note: String) {
        val workoutId = (uiState.value as? ActiveWorkoutUiState.Active)?.workoutId ?: return
        viewModelScope.launch { repository.updateWorkoutNote(workoutId, note) }
    }

    /** Sets a movement's note within this workout; a blank note clears it. */
    fun setMovementNote(
        workoutMovementId: Long,
        note: String,
    ) {
        viewModelScope.launch { repository.updateMovementNote(workoutMovementId, note) }
    }

    private suspend fun lastSessionsBefore(workout: WorkoutWithMovements): Map<Long, LastSession> =
        workout.movements
            .mapNotNull { entry ->
                val movementId = entry.movement.id
                val session = repository.lastSession(movementId, before = workout.workout.startedAt)
                session?.let { movementId to it }
            }.toMap()

    private fun lastTime(
        session: LastSession,
        kind: MovementKind,
        units: DisplayUnits,
        now: Instant,
    ): LastTime {
        val day = formatRecentDay(session.startedAt, now, clock.zone)
        return LastTime(label = "Last time, $day:", sets = setsSummary(session.sets, kind, units))
    }

    private fun activeState(
        log: WorkoutWithHistory,
        text: FieldText,
        units: DisplayUnits,
        rest: RestTimerState?,
        now: Instant,
    ): ActiveWorkoutUiState.Active {
        val workout = log.workout
        val startedAt = workout.workout.startedAt
        val elapsed = Duration.between(startedAt, now)
        val movements =
            workout.movements.map { entry ->
                val kind = entry.movement.kind
                val movementUnits = units.forScale(entry.movement.distanceScale)
                val lastSession = log.lastSessions[entry.movement.id]
                MovementUi(
                    workoutMovementId = entry.workoutMovement.id,
                    movementId = entry.movement.id,
                    name = entry.movement.name,
                    kind = kind,
                    sets = entry.sets,
                    units = movementUnits,
                    summary = setsSummary(entry.sets, kind, movementUnits),
                    count = setCount(entry.sets.size),
                    lastTime = lastSession?.let { lastTime(it, kind, movementUnits, now) },
                    note = entry.workoutMovement.note,
                )
            }
        val open =
            movements.firstOrNull { it.workoutMovementId == text.draft?.workoutMovementId } ?: movements.lastOrNull()
        val stopSummary =
            "${formatDuration(elapsed)}, ${movementCount(movements.size)}, ${setCount(workout.setCount)}. " +
                "You can still edit it afterward from History."
        val runningRest = rest?.takeIf { it.isRunningAt(workout.workout.id, now) }
        return ActiveWorkoutUiState.Active(
            workoutId = workout.workout.id,
            elapsed = formatElapsed(elapsed),
            since = "since ${formatClockTime(startedAt, clock.zone)}",
            movements = movements,
            note = workout.workout.note,
            openMovementId = open?.workoutMovementId,
            input = open?.let { text.asInput(it) },
            stopSummary = stopSummary,
            rest =
                runningRest?.let { restState ->
                    RestTimerUi(
                        remaining = formatElapsed(Duration.ofSeconds(restMath.remainingSeconds(restState, now))),
                        remainingFraction = restMath.remainingFraction(restState, now),
                    )
                },
        )
    }
}

private data class WorkoutWithHistory(
    val workout: WorkoutWithMovements,
    /** By movement id; a movement never logged before has none. */
    val lastSessions: Map<Long, LastSession>,
)

private fun RestTimerState.isRunningAt(
    workoutId: Long,
    now: Instant,
): Boolean =
    this.workoutId == workoutId &&
        phase == RestPhase.RUNNING &&
        now.isBefore(endsAt)

private fun WorkoutWithMovements.entry(workoutMovementId: Long): WorkoutMovementWithSets? =
    movements.firstOrNull { it.workoutMovement.id == workoutMovementId }
