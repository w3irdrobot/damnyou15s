package io.github.w3irdrobot.damnyou15s.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.formatClockTime
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.movementCount
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.ui.ticker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant

sealed interface HomeUiState {
    data object Loading : HomeUiState

    /** No workout running. [lastWorkout] is null until one has been finished. */
    data class Idle(
        val lastWorkout: String?,
    ) : HomeUiState

    data class InProgress(
        val elapsed: String,
        val details: String,
    ) : HomeUiState
}

private const val STOP_TIMEOUT_MILLIS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    private val activeWorkout =
        repository.activeWorkout.flatMapLatest { active ->
            if (active == null) flowOf(null) else repository.workout(active.id)
        }

    val uiState: StateFlow<HomeUiState> =
        combine(activeWorkout, repository.latestFinishedWorkout, ticker(clock)) { active, latest, now ->
            if (active == null) {
                HomeUiState.Idle(lastWorkout = latest?.let { lastWorkoutLine(it, now) })
            } else {
                inProgress(active, now)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HomeUiState.Loading)

    /** Starts a workout, or keeps the running one, then calls [onStarted]. */
    fun startWorkout(onStarted: () -> Unit) {
        viewModelScope.launch {
            repository.startWorkout()
            onStarted()
        }
    }

    private fun lastWorkoutLine(
        workout: Workout,
        now: Instant,
    ): String {
        val day = formatDay(workout.startedAt, now, clock.zone)
        val duration = formatDuration(Duration.between(workout.startedAt, workout.endedAt))
        return "Last workout: $day · $duration"
    }

    private fun inProgress(
        active: WorkoutWithMovements,
        now: Instant,
    ): HomeUiState.InProgress {
        val startedAt = active.workout.startedAt
        val started = formatClockTime(startedAt, clock.zone)
        val movements = movementCount(active.movements.size)
        val sets = setCount(active.setCount)
        return HomeUiState.InProgress(
            elapsed = formatElapsed(Duration.between(startedAt, now)),
            details = "Started $started · $movements · $sets",
        )
    }
}
