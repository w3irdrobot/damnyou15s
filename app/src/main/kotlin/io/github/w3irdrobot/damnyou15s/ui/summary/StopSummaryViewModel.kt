package io.github.w3irdrobot.damnyou15s.ui.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.formatTimeRange
import io.github.w3irdrobot.damnyou15s.format.recordValue
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.format.setsSummary
import io.github.w3irdrobot.damnyou15s.format.workoutCounts
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration

data class SummaryMovement(
    val name: String,
    val summary: String,
    val count: String,
)

data class SummaryRecord(
    val name: String,
    val value: String,
)

data class StopSummaryUiState(
    /** "Tue, Dec 1 · 5:32 to 6:35 PM" */
    val dateAndTimes: String,
    /** "1:02:44" */
    val duration: String,
    /** "4 movements · 13 sets · 2 PRs"; the PR count appears only when there are records. */
    val counts: String,
    /** The workout's note, shown when it has one; the button below edits it. */
    val note: String?,
    /** The workout's record sets in movement then set order; empty when it set none. */
    val records: List<SummaryRecord>,
    val movements: List<SummaryMovement>,
)

private const val STOP_TIMEOUT_MILLIS = 5_000L

class StopSummaryViewModel(
    private val workoutId: Long,
    private val repository: WorkoutRepository,
    unitSettings: UnitSettings,
    private val clock: Clock,
) : ViewModel() {
    /** Null while loading. */
    val uiState: StateFlow<StopSummaryUiState?> =
        combine(
            repository.workout(workoutId),
            unitSettings.units,
        ) { workout, units -> workout?.let { summarize(it, units) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Sets the workout's note; a blank note clears it. */
    fun setNote(note: String) {
        viewModelScope.launch { repository.updateWorkoutNote(workoutId, note) }
    }

    private suspend fun summarize(
        workout: WorkoutWithMovements,
        units: DisplayUnits,
    ): StopSummaryUiState? {
        val startedAt = workout.workout.startedAt
        val endedAt = workout.workout.endedAt ?: return null
        val day = formatDay(startedAt, clock.instant(), clock.zone)
        val range = formatTimeRange(startedAt, endedAt, clock.zone)
        val recordIds = repository.recordSetIds(workout)
        val records =
            workout.movements.flatMap { entry ->
                val movementUnits = units.forScale(entry.movement.distanceScale)
                entry.sets
                    .filter { it.id in recordIds[entry.movement.id].orEmpty() }
                    .map { set ->
                        SummaryRecord(
                            name = entry.movement.name,
                            value = recordValue(set, entry.movement.kind, movementUnits),
                        )
                    }
            }
        val movements =
            workout.movements.map { entry ->
                val movementUnits = units.forScale(entry.movement.distanceScale)
                SummaryMovement(
                    name = entry.movement.name,
                    summary = setsSummary(entry.sets, entry.movement.kind, movementUnits),
                    count = setCount(entry.sets.size),
                )
            }
        return StopSummaryUiState(
            dateAndTimes = "$day · $range",
            duration = formatElapsed(Duration.between(startedAt, endedAt)),
            counts = workoutCounts(movements.size, workout.setCount, records.size),
            note = workout.workout.note,
            records = records,
            movements = movements,
        )
    }
}
