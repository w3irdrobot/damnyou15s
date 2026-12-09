package io.github.w3irdrobot.damnyou15s.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatMonth
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.records.Records
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.YearMonth

data class HistoryItem(
    val workoutId: Long,
    val date: String,
    val duration: String,
    val movements: String,
    val sets: String,
    /** The workout's record sets; the card shows a PR badge when there are any. */
    val prCount: Int,
)

data class HistoryMonth(
    val label: String,
    val workouts: List<HistoryItem>,
)

sealed interface HistoryUiState {
    data object Loading : HistoryUiState

    data object Empty : HistoryUiState

    /** Finished workouts, newest first, grouped by month. */
    data class Workouts(
        val months: List<HistoryMonth>,
    ) : HistoryUiState
}

private const val STOP_TIMEOUT_MILLIS = 5_000L

class HistoryViewModel(
    private val repository: WorkoutRepository,
    private val pendingRestores: PendingRestores,
    private val clock: Clock,
) : ViewModel() {
    val uiState: StateFlow<HistoryUiState> =
        repository.allWorkouts
            .map { allWorkouts ->
                val finished = allWorkouts.filter { it.workout.endedAt != null }
                if (finished.isEmpty()) {
                    HistoryUiState.Empty
                } else {
                    HistoryUiState.Workouts(groupByMonth(finished, allWorkouts))
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HistoryUiState.Loading)

    /** The pending undo for the last delete; the screen shows it as a snackbar. */
    val undo = UndoTracker(viewModelScope, clock, pendingRestores)

    /** Deletes a workout with its movements and sets; the snackbar offers Undo. */
    fun deleteWorkout(workoutId: Long) {
        viewModelScope.launch {
            val registration = pendingRestores.cover(repository.movementIdsWithSetsIn(workoutId))
            val deleted = repository.removeWorkout(workoutId)
            if (deleted == null) {
                registration.release()
                return@launch
            }
            undo.track("Workout deleted", onGone = registration::release) {
                repository.restoreWorkout(deleted)
            }
        }
    }

    override fun onCleared() {
        undo.clear()
    }

    private fun groupByMonth(
        finished: List<WorkoutWithMovements>,
        allWorkouts: List<WorkoutWithMovements>,
    ): List<HistoryMonth> {
        // Records are judged over every set of the movement, the active
        // workout's included: an import can be logged later than a set logged
        // in the active workout. One pass per movement over data in hand.
        val recordIds = Records.recordSetIds(allWorkouts)
        return finished
            .groupBy { YearMonth.from(it.workout.startedAt.atZone(clock.zone)) }
            .map { (month, monthWorkouts) ->
                HistoryMonth(formatMonth(month), monthWorkouts.map { toItem(it, recordIds) })
            }
    }

    private fun toItem(
        workout: WorkoutWithMovements,
        recordIds: Map<Long, Set<Long>>,
    ): HistoryItem {
        val startedAt = workout.workout.startedAt
        val endedAt = workout.workout.endedAt ?: startedAt
        return HistoryItem(
            workoutId = workout.workout.id,
            date = formatDay(startedAt, clock.instant(), clock.zone),
            duration = formatDuration(Duration.between(startedAt, endedAt)),
            movements = workout.movements.joinToString(", ") { it.movement.name },
            sets = setCount(workout.setCount),
            prCount =
                workout.movements.sumOf { entry ->
                    entry.sets.count { it.id in recordIds[entry.movement.id].orEmpty() }
                },
        )
    }
}
