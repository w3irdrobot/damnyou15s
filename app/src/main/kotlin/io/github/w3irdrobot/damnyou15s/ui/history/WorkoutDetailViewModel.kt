package io.github.w3irdrobot.damnyou15s.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatTimeRange
import io.github.w3irdrobot.damnyou15s.format.movementCount
import io.github.w3irdrobot.damnyou15s.format.setCount
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Duration

data class DetailMovement(
    val workoutMovementId: Long,
    val name: String,
    val kind: MovementKind,
    val sets: List<SetEntry>,
    /** The movement's units, its distance scale applied. */
    val units: DisplayUnits,
)

data class WorkoutDetailUiState(
    /** "Tue, Dec 1" */
    val title: String,
    /** "5:32 to 6:35 PM · 1 hr 3 min" */
    val times: String,
    /** "4 movements · 13 sets" */
    val counts: String,
    val movements: List<DetailMovement>,
)

private const val STOP_TIMEOUT_MILLIS = 5_000L

class WorkoutDetailViewModel(
    workoutId: Long,
    repository: WorkoutRepository,
    unitSettings: UnitSettings,
    private val clock: Clock,
) : ViewModel() {
    /** Null while loading. */
    val uiState: StateFlow<WorkoutDetailUiState?> =
        combine(
            repository.workout(workoutId),
            unitSettings.units,
        ) { workout, units -> workout?.let { toDetail(it, units) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private fun toDetail(
        workout: WorkoutWithMovements,
        units: DisplayUnits,
    ): WorkoutDetailUiState? {
        val startedAt = workout.workout.startedAt
        val endedAt = workout.workout.endedAt ?: return null
        val range = formatTimeRange(startedAt, endedAt, clock.zone)
        val duration = formatDuration(Duration.between(startedAt, endedAt))
        val movements =
            workout.movements.map { entry ->
                DetailMovement(
                    workoutMovementId = entry.workoutMovement.id,
                    name = entry.movement.name,
                    kind = entry.movement.kind,
                    sets = entry.sets,
                    units = units.forScale(entry.movement.distanceScale),
                )
            }
        return WorkoutDetailUiState(
            title = formatDay(startedAt, clock.instant(), clock.zone),
            times = "$range · $duration",
            counts = "${movementCount(movements.size)} · ${setCount(workout.setCount)}",
            movements = movements,
        )
    }
}
