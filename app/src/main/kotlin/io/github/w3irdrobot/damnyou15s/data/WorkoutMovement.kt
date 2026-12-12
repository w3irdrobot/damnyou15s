package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One movement's place in a workout. */
@Entity(
    foreignKeys = [
        ForeignKey(
            entity = Workout::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Movement::class,
            parentColumns = ["id"],
            childColumns = ["movementId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("workoutId"), Index("movementId")],
)
data class WorkoutMovement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val movementId: Long,
    /** Order within the workout, starting at 1. */
    val position: Int,
    val note: String? = null,
    /** Shared by neighboring movements in a superset within one workout (D-037). */
    val supersetGroup: Int? = null,
)
