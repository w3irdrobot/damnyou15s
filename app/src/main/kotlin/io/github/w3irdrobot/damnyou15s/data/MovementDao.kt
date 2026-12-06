package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class MovementUsage(
    @Embedded val movement: Movement,
    val lastUsed: Instant?,
    val workoutCount: Int,
    val lastUnloggedEntryId: Long?,
)

@Dao
interface MovementDao {
    @Query("SELECT * FROM Movement ORDER BY id")
    suspend fun all(): List<Movement>

    @Query("SELECT name FROM Movement")
    suspend fun names(): List<String>

    // For entries without sets, schema v1 records insertion order through the generated entry ID.
    @Query(
        """
        SELECT Movement.*, MAX(COALESCE(SetEntry.loggedAt, Workout.startedAt)) AS lastUsed,
               COUNT(DISTINCT WorkoutMovement.workoutId) AS workoutCount,
               CASE
                   WHEN MAX(SetEntry.loggedAt) IS NULL OR
                        MAX(CASE WHEN SetEntry.id IS NULL THEN Workout.startedAt END) > MAX(SetEntry.loggedAt)
                   THEN MAX(CASE WHEN SetEntry.id IS NULL THEN WorkoutMovement.id END)
               END AS lastUnloggedEntryId
        FROM Movement
        LEFT JOIN WorkoutMovement ON WorkoutMovement.movementId = Movement.id
        LEFT JOIN Workout ON Workout.id = WorkoutMovement.workoutId
        LEFT JOIN SetEntry ON SetEntry.workoutMovementId = WorkoutMovement.id
        GROUP BY Movement.id
        """,
    )
    fun observeUsage(): Flow<List<MovementUsage>>

    @Insert
    suspend fun insert(movement: Movement): Long

    @Query("UPDATE Movement SET distanceScale = :scale WHERE id = :movementId AND kind = 'DISTANCE'")
    suspend fun setDistanceScale(
        movementId: Long,
        scale: DistanceScale,
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBuiltins(movements: List<Movement>)
}
