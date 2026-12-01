package io.github.w3irdrobot.damnyou15s.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatMonth
import io.github.w3irdrobot.damnyou15s.format.setCount
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Duration
import java.time.YearMonth

data class HistoryItem(
    val workoutId: Long,
    val date: String,
    val duration: String,
    val movements: String,
    val sets: String,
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
    repository: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    val uiState: StateFlow<HistoryUiState> =
        repository.finishedWorkouts
            .map { workouts ->
                if (workouts.isEmpty()) HistoryUiState.Empty else HistoryUiState.Workouts(groupByMonth(workouts))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HistoryUiState.Loading)

    private fun groupByMonth(workouts: List<WorkoutWithMovements>): List<HistoryMonth> =
        workouts
            .groupBy { YearMonth.from(it.workout.startedAt.atZone(clock.zone)) }
            .map { (month, monthWorkouts) -> HistoryMonth(formatMonth(month), monthWorkouts.map(::toItem)) }

    private fun toItem(workout: WorkoutWithMovements): HistoryItem {
        val startedAt = workout.workout.startedAt
        val endedAt = workout.workout.endedAt ?: startedAt
        return HistoryItem(
            workoutId = workout.workout.id,
            date = formatDay(startedAt, clock.instant(), clock.zone),
            duration = formatDuration(Duration.between(startedAt, endedAt)),
            movements = workout.movements.joinToString(", ") { it.movement.name },
            sets = setCount(workout.setCount),
        )
    }
}
