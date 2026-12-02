package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.formatClockTime
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.movementCount
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.format.setsSummary
import io.github.w3irdrobot.damnyou15s.ui.ticker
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant

data class MovementUi(
    val workoutMovementId: Long,
    val name: String,
    val kind: MovementKind,
    val sets: List<SetEntry>,
    val summary: String,
    val count: String,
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
        val input: SetInput,
        /** "1 hr 3 min, 4 movements, 13 sets." for the Stop dialog. */
        val stopSummary: String,
    ) : ActiveWorkoutUiState {
        val openMovement: MovementUi?
            get() = movements.firstOrNull { it.workoutMovementId == openMovementId }

        fun shows(setId: Long): Boolean = movements.any { movement -> movement.sets.any { it.id == setId } }
    }
}

private const val STOP_TIMEOUT_MILLIS = 5_000L

// A second tap on Log this soon after a set is logged is taken as a double tap.
private const val LOG_COOLDOWN_MILLIS = 1_000L

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModel(
    private val repository: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    private val workout =
        repository.activeWorkout.flatMapLatest { active ->
            if (active == null) flowOf(null) else repository.workout(active.id)
        }

    /** The movement chosen by adding or tapping it; null means the last one. */
    private val chosenMovementId = MutableStateFlow<Long?>(null)

    /** The last Log tap's write; further taps are ignored while it runs. */
    private var logging: Job? = null

    val weightField = TextFieldState()
    val repsField = TextFieldState()
    private val input =
        snapshotFlow { SetInput(weight = weightField.text.toString(), reps = repsField.text.toString()) }

    val uiState: StateFlow<ActiveWorkoutUiState> =
        combine(workout, chosenMovementId, input, ticker(clock)) { workout, chosenId, input, now ->
            if (workout == null) {
                ActiveWorkoutUiState.NoActiveWorkout
            } else {
                activeState(workout, chosenId, input, now)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ActiveWorkoutUiState.Loading)

    init {
        // Coming back to a running workout prefills from the last movement's last set.
        viewModelScope.launch {
            val current = workout.filterNotNull().first()
            val lastSet =
                current.movements
                    .lastOrNull()
                    ?.sets
                    ?.lastOrNull()
            prefill(SetInput.from(lastSet))
        }
    }

    /** Opens a movement for logging and prefills from its last set (D-026). */
    fun openMovement(workoutMovementId: Long) {
        chosenMovementId.value = workoutMovementId
        viewModelScope.launch {
            val current = workout.filterNotNull().first()
            val movement = current.movements.firstOrNull { it.workoutMovement.id == workoutMovementId }
            prefill(SetInput.from(movement?.sets?.lastOrNull()))
        }
    }

    /**
     * Logs the typed set to the open movement. The fields keep their values for
     * the next set. A tap is ignored until the last set shows on screen and for
     * a second after, so a double tap does not log a set twice.
     */
    fun logSet() {
        if (logging?.isActive == true) {
            return
        }
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val movement = state.openMovement ?: return
        if (movement.kind != MovementKind.WEIGHT_REPS) return
        val movementId = movement.workoutMovementId
        val typed = state.input
        val reps = typed.repsCount
        if (!typed.isLoggable || reps == null) {
            return
        }
        logging =
            viewModelScope.launch {
                val setId = repository.logSet(movementId, weightGrams = typed.weightGrams, reps = reps)
                uiState.first { it !is ActiveWorkoutUiState.Active || it.shows(setId) }
                delay(LOG_COOLDOWN_MILLIS)
            }
    }

    fun finish(onFinished: (workoutId: Long) -> Unit) {
        val state = uiState.value as? ActiveWorkoutUiState.Active ?: return
        viewModelScope.launch {
            repository.finishWorkout(state.workoutId)
            onFinished(state.workoutId)
        }
    }

    private fun prefill(input: SetInput) {
        weightField.setTextAndPlaceCursorAtEnd(input.weight)
        repsField.setTextAndPlaceCursorAtEnd(input.reps)
    }

    private fun activeState(
        workout: WorkoutWithMovements,
        chosenId: Long?,
        input: SetInput,
        now: Instant,
    ): ActiveWorkoutUiState.Active {
        val startedAt = workout.workout.startedAt
        val elapsed = Duration.between(startedAt, now)
        val movements =
            workout.movements.map { entry ->
                MovementUi(
                    workoutMovementId = entry.workoutMovement.id,
                    name = entry.movement.name,
                    kind = entry.movement.kind,
                    sets = entry.sets,
                    summary = setsSummary(entry.sets),
                    count = setCount(entry.sets.size),
                )
            }
        val chosenIsInWorkout = movements.any { it.workoutMovementId == chosenId }
        val openId = if (chosenIsInWorkout) chosenId else movements.lastOrNull()?.workoutMovementId
        val stopSummary = "${formatDuration(elapsed)}, ${movementCount(movements.size)}, ${setCount(workout.setCount)}."
        return ActiveWorkoutUiState.Active(
            workoutId = workout.workout.id,
            elapsed = formatElapsed(elapsed),
            since = "since ${formatClockTime(startedAt, clock.zone)}",
            movements = movements,
            openMovementId = openId,
            input = input,
            stopSummary = stopSummary,
        )
    }
}
