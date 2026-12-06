package io.github.w3irdrobot.damnyou15s.data

/** What [WorkoutRepository.deleteSet] took out, kept so the delete can be undone. */
data class DeletedSet(
    val set: SetEntry,
)

/** What [WorkoutRepository.removeMovement] took out, kept so the removal can be undone. */
data class RemovedMovement(
    val workoutMovement: WorkoutMovement,
    val sets: List<SetEntry>,
)

/** What [WorkoutRepository.removeWorkout] took out, kept so the delete can be undone. */
data class DeletedWorkout(
    val workout: Workout,
    val movements: List<RemovedMovement>,
)
