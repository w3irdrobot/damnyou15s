package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Embedded
import androidx.room.Relation

/** A workout with its movements and sets, as Room loads it in one query. */
data class WorkoutWithMovements(
    @Embedded val workout: Workout,
    @Relation(entity = WorkoutMovement::class, parentColumn = "id", entityColumn = "workoutId")
    private val unorderedMovements: List<WorkoutMovementWithSets>,
) {
    /** Room does not order relations, so this puts them back in position order. */
    val movements: List<WorkoutMovementWithSets>
        get() = unorderedMovements.sortedBy { it.workoutMovement.position }

    val setCount: Int
        get() = unorderedMovements.sumOf { it.sets.size }
}

data class WorkoutMovementWithSets(
    @Embedded val workoutMovement: WorkoutMovement,
    @Relation(parentColumn = "movementId", entityColumn = "id")
    val movement: Movement,
    @Relation(parentColumn = "id", entityColumn = "workoutMovementId")
    private val unorderedSets: List<SetEntry>,
) {
    val sets: List<SetEntry>
        get() = unorderedSets.sortedBy { it.position }
}
