package io.github.w3irdrobot.damnyou15s.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.data.supersets
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatTimeRange
import io.github.w3irdrobot.damnyou15s.format.workoutCounts
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

data class DetailMovement(
    val workoutMovementId: Long,
    val name: String,
    val kind: MovementKind,
    val sets: List<SetEntry>,
    /** The movement's units, its distance scale applied. */
    val units: DisplayUnits,
    /** The movement's note, shown under its name. */
    val note: String?,
    /** The movement's record set ids from its whole history; this workout's sets among them carry the marker. */
    val records: Set<Long>,
)

data class WorkoutDetailUiState(
    /** "Tue, Dec 1" */
    val title: String,
    /** "5:32 to 6:35 PM · 1 hr 3 min" */
    val times: String,
    /** "4 movements · 13 sets · 2 PRs"; the PR count appears only when there are records. */
    val counts: String,
    /** The raw bounds, for the start and end editor. */
    val startedAt: Instant,
    val endedAt: Instant,
    /** The workout's note, shown under the counts, when it has one. */
    val note: String?,
    val movements: List<DetailMovement>,
    /** The supersets among [movements], as index ranges (D-037). */
    val supersets: List<IntRange>,
) {
    fun isSupersetMember(workoutMovementId: Long): Boolean {
        val index = movements.indexOfFirst { it.workoutMovementId == workoutMovementId }
        return supersets.any { index in it }
    }
}

private const val STOP_TIMEOUT_MILLIS = 5_000L

class WorkoutDetailViewModel(
    private val workoutId: Long,
    private val repository: WorkoutRepository,
    private val pendingRestores: PendingRestores,
    unitSettings: UnitSettings,
    private val clock: Clock,
) : ViewModel() {
    /** The pending undo for the last delete; the screen shows it as a snackbar. */
    val undo = UndoTracker(viewModelScope, clock, pendingRestores)

    /** The current time, for the time sheet's future check. */
    fun now(): Instant = clock.instant()

    /** The zone the app shows times in. */
    val zone: ZoneId get() = clock.zone

    /** Null while loading. */
    val uiState: StateFlow<WorkoutDetailUiState?> =
        combine(
            repository.workout(workoutId),
            unitSettings.units,
        ) { workout, units -> workout?.let { toDetail(it, units) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private suspend fun toDetail(
        workout: WorkoutWithMovements,
        units: DisplayUnits,
    ): WorkoutDetailUiState? {
        val startedAt = workout.workout.startedAt
        val endedAt = workout.workout.endedAt ?: return null
        val range = formatTimeRange(startedAt, endedAt, clock.zone)
        val duration = formatDuration(Duration.between(startedAt, endedAt))
        val recordIds = repository.recordSetIds(workout)
        val movements =
            workout.movements.map { entry ->
                DetailMovement(
                    workoutMovementId = entry.workoutMovement.id,
                    name = entry.movement.name,
                    kind = entry.movement.kind,
                    sets = entry.sets,
                    units = units.forScale(entry.movement.distanceScale),
                    note = entry.workoutMovement.note,
                    records = recordIds[entry.movement.id].orEmpty(),
                )
            }
        // records holds the movement's whole-history record ids, so the count
        // is this workout's sets among them, not the size of the map's sets.
        val recordTotal = movements.sumOf { movement -> movement.sets.count { it.id in movement.records } }
        return WorkoutDetailUiState(
            title = formatDay(startedAt, clock.instant(), clock.zone),
            times = "$range · $duration",
            counts = workoutCounts(movements.size, workout.setCount, recordTotal),
            startedAt = startedAt,
            endedAt = endedAt,
            note = workout.workout.note,
            movements = movements,
            supersets = supersets(workout.movements.map { it.workoutMovement.supersetGroup }),
        )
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
    fun removeMovement(
        workoutMovementId: Long,
        name: String,
    ) {
        viewModelScope.launch {
            val movementId = repository.movementIdOfEntry(workoutMovementId) ?: return@launch
            val registration = pendingRestores.cover(listOf(movementId))
            val removed = repository.removeMovement(workoutMovementId)
            if (removed == null) {
                registration.release()
                return@launch
            }
            undo.track("$name removed", onGone = registration::release) {
                repository.restoreMovement(removed)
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
        viewModelScope.launch { repository.updateWorkoutNote(workoutId, note) }
    }

    /** Sets a movement's note within this workout; a blank note clears it. */
    fun setMovementNote(
        workoutMovementId: Long,
        note: String,
    ) {
        viewModelScope.launch { repository.updateMovementNote(workoutMovementId, note) }
    }

    /** Writes new bounds for the workout; the sheet validates them before calling this. */
    fun updateTimes(
        startedAt: Instant,
        endedAt: Instant,
    ) {
        viewModelScope.launch { repository.updateWorkoutTimes(workoutId, startedAt, endedAt) }
    }

    /** Deletes the workout, its movements, and its sets; there is no undo. [onDone] runs on the main thread once it is gone. */
    fun deleteWorkout(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.removeWorkout(workoutId)
            onDone()
        }
    }
}
