package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.launch

class MovementPickerViewModel(
    private val workoutId: Long,
    private val repository: WorkoutRepository,
) : ViewModel() {
    val movements: List<String> = STARTER_MOVEMENTS

    /** Adds the movement to the workout, or finds it there, then hands back its entry. */
    fun pick(
        name: String,
        onPicked: (workoutMovementId: Long) -> Unit,
    ) {
        viewModelScope.launch {
            val workoutMovementId = repository.addMovement(workoutId, name)
            onPicked(workoutMovementId)
        }
    }
}
