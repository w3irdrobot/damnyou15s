package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import io.github.w3irdrobot.damnyou15s.data.HoldTimerMath
import io.github.w3irdrobot.damnyou15s.data.HoldTimerState
import io.github.w3irdrobot.damnyou15s.data.LastSession
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerMath
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovementWithSets
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.data.supersets
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.durationToDigits
import io.github.w3irdrobot.damnyou15s.format.formatClockTime
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.formatRecentDay
import io.github.w3irdrobot.damnyou15s.format.formatSetDuration
import io.github.w3irdrobot.damnyou15s.format.movementCount
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.format.setsSummary
import io.github.w3irdrobot.damnyou15s.notify.HoldTimerController
import io.github.w3irdrobot.damnyou15s.notify.RestTimerController
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import io.github.w3irdrobot.damnyou15s.ui.ticker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
    /** The movement's record set ids from its whole history; this workout's sets among them carry the marker. */
    val records: Set<Long>,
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

/**
 * A timed set's countdown as its card draws it (frames AC9VW3BUo4, KjG623pjb9):
 * "1:12" left of the "1:45" target, and the bar's remaining fraction.
 */
data class HoldTimerUi(
    val workoutMovementId: Long,
    val phase: HoldPhase,
    val remaining: String,
    val target: String,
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
        /** The supersets among [movements], as index ranges (D-037). */
        val supersets: List<IntRange>,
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
        /** The timed set's countdown while it counts, is paused, or rings; null otherwise (D-036). */
        val hold: HoldTimerUi?,
        /**
         * The set just logged as a record, whose tag pops (D-018). It is set in
         * the first state that shows the set, so the row never draws its tag
         * full size first, and clears once the screen reports the pop shown
         * ([ActiveWorkoutViewModel.popShown]), so the pop is never shown twice.
         */
        val poppingSetId: Long?,
    ) : ActiveWorkoutUiState {
        val openMovement: MovementUi?
            get() = movements.firstOrNull { it.workoutMovementId == openMovementId }

        /** Whether [workoutMovementId] is in a superset. */
        fun isSupersetMember(workoutMovementId: Long): Boolean {
            val index = movements.indexOfFirst { it.workoutMovementId == workoutMovementId }
            return supersets.any { index in it }
        }

        /** The members of the superset [workoutMovementId] is in, in order; null outside a superset. */
        fun supersetOf(workoutMovementId: Long): List<MovementUi>? {
            val index = movements.indexOfFirst { it.workoutMovementId == workoutMovementId }
            val superset = supersets.firstOrNull { index in it } ?: return null
            return movements.slice(superset)
        }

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
internal const val LOG_COOLDOWN_MILLIS = 1_000L

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModel(
    private val repository: WorkoutRepository,
    private val unitSettings: UnitSettings,
    private val restTimer: RestTimerController,
    private val holdTimer: HoldTimerController,
    private val pendingRestores: PendingRestores,
    private val clock: Clock,
) : ViewModel() {
    private val restMath = RestTimerMath(clock)
    private val holdMath = HoldTimerMath(clock)

    /** The pending undo for the last delete; the screen shows it as a snackbar. */
    val undo = UndoTracker(viewModelScope, clock, pendingRestores)

    private val workout =
        repository.activeWorkout.flatMapLatest { active ->
            if (active == null) flowOf(null) else repository.workout(active.id)
        }

    /** The last Log tap, noted before its write so the reads of the workout after it can find its set. */
    @Volatile
    private var lastLog: LastLog? = null

    /** The workout with each movement's last session and records, read again as the workout changes. */
    private val workoutWithHistory =
        workout.mapLatest { current ->
            current?.let { workout ->
                val records = repository.recordSetIds(workout)
                WorkoutWithHistory(workout, lastSessionsBefore(workout), records, poppingRecord(workout, records))
            }
        }

    /** The popping set the screen has already shown, so the pop is not shown again. */
    private val shownPop = MutableStateFlow<Long?>(null)

    /** The last Log tap's write; further taps are ignored while it runs. */
    private var logging: Job? = null

    /** The Log write in flight, for tests that must let it finish before teardown. */
    internal val loggingJob: Job?
        get() = logging

    /** The last distance scale switch; further taps, and Log, wait until it shows. */
    private var scaleSwitch: Job? = null

    private val openMovementFields = OpenMovementFields()

    val fields: SetFields = openMovementFields.fields

    val uiState: StateFlow<ActiveWorkoutUiState> =
        combine(
            workoutWithHistory,
            openMovementFields.text,
            combine(restTimer.state, holdTimer.state, ::Timers),
            ticker(clock),
            shownPop,
        ) { log, text, timers, now, shown ->
            when {
                log == null -> ActiveWorkoutUiState.NoActiveWorkout
                text.units == null -> ActiveWorkoutUiState.Loading
                else -> activeState(log, text, text.units, timers, now, shown)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ActiveWorkoutUiState.Loading)

    init {
        viewModelScope.launch { unitSettings.units.collect(openMovementFields::showIn) }
        // Coming back to a running workout prefills from the last movement's last set.
        viewModelScope.launch {
            val current = workout.filterNotNull().first()
            current.movements.lastOrNull()?.let { openMovementFields.fill(it) }
        }
        viewModelScope.launch { holdTimer.state.collect { it?.let(::takeStoppedHold) } }
    }

    /**
     * Done before zero, from the card or the notification, leaves the hold
     * stopped with the time held. That time goes into the Time field, if its
     * movement is still the open one, and the hold is cleared.
     */
    private fun takeStoppedHold(hold: HoldTimerState) {
        if (hold.phase != HoldPhase.STOPPED) return
        val held = holdMath.heldSeconds(hold)
        if (held > 0 && openMovementFields.draftMovementId == hold.workoutMovementId) {
            fields.time.setTextAndPlaceCursorAtEnd(durationToDigits(held))
        }
        holdTimer.clear(hold.workoutId)
    }

    /** Counts the open timed movement's Time field down (D-036); nothing happens while it is blank. */
    fun startHold() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val seconds = state.input?.holdSeconds ?: return
        holdTimer.start(state.workoutId, state.input.draft.workoutMovementId, seconds)
    }

    fun pauseHold() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        holdTimer.pause(state.workoutId)
    }

    fun resumeHold() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        holdTimer.resume(state.workoutId)
    }

    /** Done before zero: the Time field takes the time held once the service has stopped the hold. */
    fun finishHoldEarly() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        holdTimer.stop(state.workoutId)
    }

    fun silenceHold() {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        holdTimer.clear(state.workoutId)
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

    /** Logs the typed set to the open movement. See [log]. */
    fun logSet() = log(SetType.NORMAL)

    /**
     * Logs the typed set as a drop (D-037): the same write as [logSet], for a
     * weight × reps movement only. The fields keep their values, the guard and
     * timer behave as they do for [logSet].
     */
    fun logDrop() = log(SetType.DROP)

    /**
     * Logs the typed set to the open movement. The fields keep their values for
     * the next set. A tap is ignored until the last set shows on screen and for
     * a second after, so a double tap does not log a set twice. A set that
     * lands as a record arrives popping; see [ActiveWorkoutUiState.Active.poppingSetId].
     * In a superset the next card opens; see [moveOnAfterLog].
     */
    private fun log(type: SetType) {
        val isBusy = logging?.isActive == true || scaleSwitch?.isActive == true
        if (isBusy) {
            return
        }
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val input = state.input ?: return
        if (type == SetType.DROP && input.kind != MovementKind.WEIGHT_REPS) {
            return
        }
        val values = input.values() ?: return
        // Noted before the write, so the workout read that brings the new set
        // waits for its id and marks it in the same state.
        val log = LastLog()
        lastLog = log
        val write =
            viewModelScope.launch {
                val setId = repository.logSet(input.draft.workoutMovementId, values, type)
                log.setId.complete(setId)
                moveOnAfterLog(state, input.draft.workoutMovementId)
                uiState.first { it !is ActiveWorkoutUiState.Active || it.shows(setId) }
                delay(LOG_COOLDOWN_MILLIS)
            }
        // A write that fails or is cancelled adds no set, and leaves no read waiting on it.
        write.invokeOnCompletion { log.setId.complete(null) }
        logging = write
    }

    /**
     * What follows a logged set. Outside a superset the rest starts and the
     * card stays open. In a superset (D-037), any member but the last ends a
     * running rest the way Skip does and opens the next member; the last
     * member starts the rest and opens the first, for the next round. Either
     * way the set ends the workout's countdown, ringing or not: starting a
     * rest does that in the service, and a member that starts none clears it here.
     */
    private suspend fun moveOnAfterLog(
        state: ActiveWorkoutUiState.Active,
        workoutMovementId: Long,
    ) {
        val workoutId = state.workoutId
        val superset = state.supersetOf(workoutMovementId)
        if (superset == null) {
            restTimer.start(workoutId)
            return
        }
        val index = superset.indexOfFirst { it.workoutMovementId == workoutMovementId }
        val isLastMember = index == superset.lastIndex
        if (isLastMember) {
            restTimer.start(workoutId)
            openMovement(superset.first().workoutMovementId)
        } else {
            endRunningRest(workoutId)
            endHold(workoutId)
            openMovement(superset[index + 1].workoutMovementId)
        }
    }

    private suspend fun endHold(workoutId: Long) {
        val hold = holdTimer.state.first()
        if (hold?.workoutId == workoutId) {
            holdTimer.clear(workoutId)
        }
    }

    private suspend fun endRunningRest(workoutId: Long) {
        val rest = restTimer.state.first()
        if (rest?.workoutId == workoutId) {
            restTimer.skip(workoutId)
        }
    }

    /** The screen has drawn [setId]'s pop, so later states leave it still. */
    fun popShown(setId: Long) {
        shownPop.value = setId
    }

    /**
     * The set the last Log tap added to [workout], if it landed as a record.
     * A read during the write waits for the set's id. Whether it pops is
     * decided once, by the first read that shows the set: a set that becomes
     * a record later, by an edit or a delete, never pops.
     */
    private suspend fun poppingRecord(
        workout: WorkoutWithMovements,
        records: Map<Long, Set<Long>>,
    ): Long? {
        val log = lastLog ?: return null
        log.outcome?.let { return it.recordSetId }
        val setId = log.setId.await() ?: return null
        val entry = workout.movements.firstOrNull { entry -> entry.sets.any { it.id == setId } } ?: return null
        val isRecord = setId in records[entry.movement.id].orEmpty()
        val outcome = LogOutcome(recordSetId = setId.takeIf { isRecord })
        log.outcome = outcome
        return outcome.recordSetId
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

    /** Rewrites a set's values and type in place. */
    fun updateSet(
        setId: Long,
        values: SetValues,
        type: SetType,
    ) {
        viewModelScope.launch { repository.updateSet(setId, values, type) }
    }

    /** Deletes a set; the snackbar offers Undo. */
    fun deleteSet(set: SetEntry) {
        viewModelScope.launch {
            val movementId = repository.movementIdOfEntry(set.workoutMovementId) ?: return@launch
            val registration = pendingRestores.cover(listOf(movementId))
            val deleted = repository.deleteSet(set.id)
            if (deleted == null) {
                registration.release()
                return@launch
            }
            undo.track("Set ${deleted.set.position} deleted", onGone = registration::release) {
                repository.restoreSet(deleted)
            }
        }
    }

    /** Removes a movement with its sets; the snackbar offers Undo. */
    fun removeMovement(movement: MovementUi) {
        val wasOpen = openMovementFields.draftMovementId == movement.workoutMovementId
        viewModelScope.launch {
            val movementId = repository.movementIdOfEntry(movement.workoutMovementId) ?: return@launch
            val registration = pendingRestores.cover(listOf(movementId))
            val removed = repository.removeMovement(movement.workoutMovementId)
            if (removed == null) {
                registration.release()
                return@launch
            }
            undo.track("${movement.name} removed", onGone = registration::release) {
                repository.restoreMovement(removed)
            }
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

    /** Unlinks a movement from its superset; it moves after the remaining members (D-037). */
    fun removeFromSuperset(workoutMovementId: Long) {
        viewModelScope.launch { repository.removeFromSuperset(workoutMovementId) }
    }

    override fun onCleared() {
        undo.clear()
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
        timers: Timers,
        now: Instant,
        shownPop: Long?,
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
                    records = log.records[entry.movement.id] ?: emptySet(),
                    lastTime = lastSession?.let { lastTime(it, kind, movementUnits, now) },
                    note = entry.workoutMovement.note,
                )
            }
        val open =
            movements.firstOrNull { it.workoutMovementId == text.draft?.workoutMovementId } ?: movements.lastOrNull()
        val stopSummary =
            "${formatDuration(elapsed)}, ${movementCount(movements.size)}, ${setCount(workout.setCount)}. " +
                "You can still edit it afterward from History."
        val runningRest = timers.rest?.takeIf { it.isRunningAt(workout.workout.id, now) }
        val shownHold = timers.hold?.takeIf { it.workoutId == workout.workout.id && it.phase != HoldPhase.STOPPED }
        return ActiveWorkoutUiState.Active(
            workoutId = workout.workout.id,
            elapsed = formatElapsed(elapsed),
            since = "since ${formatClockTime(startedAt, clock.zone)}",
            movements = movements,
            supersets = supersets(workout.movements.map { it.workoutMovement.supersetGroup }),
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
            hold =
                shownHold?.let { hold ->
                    HoldTimerUi(
                        workoutMovementId = hold.workoutMovementId,
                        phase = hold.phase,
                        remaining = formatElapsed(Duration.ofSeconds(holdMath.remainingSeconds(hold, now))),
                        target = formatSetDuration(hold.durationSeconds),
                        remainingFraction = holdMath.remainingFraction(hold, now),
                    )
                },
            poppingSetId = log.poppingSetId?.takeIf { it != shownPop },
        )
    }
}

/** Both timers, read together so the screen's state takes one value for them. */
private data class Timers(
    val rest: RestTimerState?,
    val hold: HoldTimerState?,
)

private data class WorkoutWithHistory(
    val workout: WorkoutWithMovements,
    /** By movement id; a movement never logged before has none. */
    val lastSessions: Map<Long, LastSession>,
    /** Each movement's record set ids, by movement id (D-018). */
    val records: Map<Long, Set<Long>>,
    /** The set the last Log tap added, if it landed as a record. */
    val poppingSetId: Long?,
)

/** A Log tap and the set it adds. */
private class LastLog {
    /** The logged set's id once the write returns; null if the write failed or was cancelled. */
    val setId = CompletableDeferred<Long?>()

    /** Null until a read of the workout first shows the logged set. */
    @Volatile
    var outcome: LogOutcome? = null
}

/** How a logged set landed: [recordSetId] is its id when it was a record, else null. */
private class LogOutcome(
    val recordSetId: Long?,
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
