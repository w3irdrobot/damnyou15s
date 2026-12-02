package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.LastSession
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovementWithSets
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.durationToDigits
import io.github.w3irdrobot.damnyou15s.format.formatClockTime
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.formatRecentDay
import io.github.w3irdrobot.damnyou15s.format.movementCount
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.format.setsSummary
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
)

/** "Last time, Nov 24:" then "225 × 5 · 225 × 5 · 225 × 4", drawn in two colors. */
data class LastTime(
    val label: String,
    val sets: String,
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
        /** The open movement takes sets; the others show collapsed. */
        val openMovementId: Long?,
        /** What the open movement's fields hold; null with no movement open. */
        val input: SetInput?,
        /** "1 hr 3 min, 4 movements, 13 sets." for the Stop dialog. */
        val stopSummary: String,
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
    private val clock: Clock,
) : ViewModel() {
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

    val fields = SetFields(onWeightEdited = ::forgetFilledWeight, onDistanceEdited = ::forgetFilledDistance)

    /**
     * The unit settings the workout shows. They change in the same snapshot as
     * the open movement's fields are rewritten in them, so its fields and the
     * sets always show the same units. Null until the settings are read.
     */
    private var shownUnits by mutableStateOf<DisplayUnits?>(null)

    /**
     * The open movement and what its fields were filled with. It changes in the
     * same snapshot as the field text, so the text is never read for the wrong
     * movement or unit. Null until the first fill; the last movement is open.
     */
    private var draft by mutableStateOf<Draft?>(null)

    private val fieldText =
        snapshotFlow {
            FieldText(
                units = shownUnits,
                draft = draft,
                weight = fields.weight.text.toString(),
                reps = fields.reps.text.toString(),
                distance = fields.distance.text.toString(),
                time = fields.time.text.toString(),
            )
        }

    val uiState: StateFlow<ActiveWorkoutUiState> =
        combine(workoutWithHistory, fieldText, ticker(clock)) { log, text, now ->
            when {
                log == null -> ActiveWorkoutUiState.NoActiveWorkout
                text.units == null -> ActiveWorkoutUiState.Loading
                else -> activeState(log, text, text.units, now)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ActiveWorkoutUiState.Loading)

    init {
        viewModelScope.launch { unitSettings.units.collect(::showIn) }
        // Coming back to a running workout prefills from the last movement's last set.
        viewModelScope.launch {
            val current = workout.filterNotNull().first()
            current.movements.lastOrNull()?.let { fill(it) }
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
            fill(movement)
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
                uiState.first { it !is ActiveWorkoutUiState.Active || it.shows(setId) }
                delay(LOG_COOLDOWN_MILLIS)
            }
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
        Snapshot.withMutableSnapshot { rewriteFields(input.draft, switchedUnits) }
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

    /** The user changed the weight, so it is read as typed from now on. */
    private fun forgetFilledWeight() {
        val current = draft ?: return
        if (current.filledWeightGrams != null) {
            draft = current.copy(filledWeightGrams = null)
        }
    }

    /** The user changed the distance, so it is read as typed from now on. */
    private fun forgetFilledDistance() {
        val current = draft ?: return
        if (current.filledDistanceMm != null) {
            draft = current.copy(filledDistanceMm = null)
        }
    }

    /** Shows the workout in the unit settings [settings], the open movement's fields rewritten in them. */
    private fun showIn(settings: DisplayUnits) {
        val current = draft
        Snapshot.withMutableSnapshot {
            shownUnits = settings
            if (current != null) {
                rewriteFields(current, settings.forScale(current.units.distance.scale))
            }
        }
    }

    /**
     * Moves the open movement's fields to [units], inside the caller's mutable
     * snapshot. A weight or distance whose unit changes keeps its amount: it
     * is read in the unit the field showed and written out in the new one, and
     * kept as filled so switching back and forth never compounds rounding. One
     * that is not valid is cleared rather than read in the other unit.
     */
    private fun rewriteFields(
        current: Draft,
        units: DisplayUnits,
    ) {
        val held =
            SetInput(
                draft = current,
                weight = fields.weight.text.toString(),
                reps = "",
                distance = fields.distance.text.toString(),
                time = "",
            )
        val isWeightUnitChange = units.weight != current.units.weight
        val isDistanceUnitChange = units.distance != current.units.distance
        val rewritten =
            current.copy(
                units = units,
                filledWeightGrams = if (isWeightUnitChange) held.weightGrams else current.filledWeightGrams,
                filledDistanceMm = if (isDistanceUnitChange) held.distanceMm else current.filledDistanceMm,
            )
        draft = rewritten
        if (isWeightUnitChange) {
            fields.weight.setTextAndPlaceCursorAtEnd(rewritten.weightText)
        }
        if (isDistanceUnitChange) {
            fields.distance.setTextAndPlaceCursorAtEnd(rewritten.distanceText)
        }
    }

    /** Opens [movement] with its fields filled from its last set, in its units, all in one snapshot. */
    private suspend fun fill(movement: WorkoutMovementWithSets) {
        val settings = snapshotFlow { shownUnits }.filterNotNull().first()
        val units = settings.forScale(movement.movement.distanceScale)
        val lastSet = movement.sets.lastOrNull()
        val filled =
            Draft(
                workoutMovementId = movement.workoutMovement.id,
                kind = movement.movement.kind,
                units = units,
                filledWeightGrams = lastSet?.weightGrams,
                filledDistanceMm = lastSet?.distanceMm,
            )
        Snapshot.withMutableSnapshot {
            draft = filled
            fields.weight.setTextAndPlaceCursorAtEnd(filled.weightText)
            fields.reps.setTextAndPlaceCursorAtEnd(lastSet?.reps?.toString().orEmpty())
            fields.distance.setTextAndPlaceCursorAtEnd(filled.distanceText)
            fields.time.setTextAndPlaceCursorAtEnd(lastSet?.durationSeconds?.let(::durationToDigits).orEmpty())
        }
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
                )
            }
        val open =
            movements.firstOrNull { it.workoutMovementId == text.draft?.workoutMovementId } ?: movements.lastOrNull()
        val stopSummary = "${formatDuration(elapsed)}, ${movementCount(movements.size)}, ${setCount(workout.setCount)}."
        return ActiveWorkoutUiState.Active(
            workoutId = workout.workout.id,
            elapsed = formatElapsed(elapsed),
            since = "since ${formatClockTime(startedAt, clock.zone)}",
            movements = movements,
            openMovementId = open?.workoutMovementId,
            input = open?.let { text.asInput(it) },
            stopSummary = stopSummary,
        )
    }
}

private data class WorkoutWithHistory(
    val workout: WorkoutWithMovements,
    /** By movement id; a movement never logged before has none. */
    val lastSessions: Map<Long, LastSession>,
)

/**
 * The open movement's text fields; its kind decides which ones show. The
 * weight and distance fields report the user's edits, which end their filled
 * values (see [Draft]).
 */
class SetFields(
    onWeightEdited: () -> Unit,
    onDistanceEdited: () -> Unit,
) {
    val weight = TextFieldState()
    val reps = TextFieldState()
    val distance = TextFieldState()

    /** Digits only, shown as a clock. */
    val time = TextFieldState()

    val weightInput: InputTransformation = CommaAsDecimalPoint.then(userEdits(onWeightEdited))
    val distanceInput: InputTransformation = CommaAsDecimalPoint.then(userEdits(onDistanceEdited))
}

private fun WorkoutWithMovements.entry(workoutMovementId: Long): WorkoutMovementWithSets? =
    movements.firstOrNull { it.workoutMovement.id == workoutMovementId }

/** What the fields hold, the draft they were filled from, and the units shown, read in one snapshot. */
private data class FieldText(
    val units: DisplayUnits?,
    val draft: Draft?,
    val weight: String,
    val reps: String,
    val distance: String,
    val time: String,
) {
    /** The fields read for [open]; before its first fill they are read in its own units with nothing filled. */
    fun asInput(open: MovementUi): SetInput {
        val openDraft =
            draft?.takeIf { it.workoutMovementId == open.workoutMovementId }
                ?: Draft(workoutMovementId = open.workoutMovementId, kind = open.kind, units = open.units)
        return SetInput(draft = openDraft, weight = weight, reps = reps, distance = distance, time = time)
    }
}
