package io.github.w3irdrobot.damnyou15s.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/** Whether a set was logged normally or as a drop set (D-037). */
enum class SetType {
    NORMAL,
    DROP,
}

/**
 * One logged set, in canonical integer units (D-004, D-023). Which values are
 * set depends on the movement's kind; a weight × reps set with no weight is a
 * bodyweight set.
 */
@Entity(
    foreignKeys = [
        ForeignKey(
            entity = WorkoutMovement::class,
            parentColumns = ["id"],
            childColumns = ["workoutMovementId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("workoutMovementId")],
)
data class SetEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutMovementId: Long,
    /** Order within the movement, starting at 1. */
    val position: Int,
    val loggedAt: Instant,
    val weightGrams: Int? = null,
    val reps: Int? = null,
    val distanceMm: Int? = null,
    val durationSeconds: Int? = null,
    @ColumnInfo(defaultValue = "NORMAL") val type: SetType = SetType.NORMAL,
)

/** Logged with nothing filled in, which only distance and timed sets can be (D-020). It shows as Done. */
val SetEntry.isBlank: Boolean
    get() = weightGrams == null && reps == null && distanceMm == null && durationSeconds == null
