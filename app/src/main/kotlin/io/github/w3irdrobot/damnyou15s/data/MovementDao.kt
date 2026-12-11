package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class MovementUsage(
    @Embedded val movement: Movement,
    val lastUsed: Instant?,
    /**
     * The start of the latest finished workout that logged a set — the same
     * sessions the progression page counts (D-022) — the day a Logged row
     * shows. [lastUsed] also counts a movement only added, as the picker's
     * recents rank by it.
     */
    val lastDoneAt: Instant?,
    val workoutCount: Int,
    val lastUnloggedEntryId: Long?,
    /** How many sets the movement has; the tab's Logged section is the ones with some. */
    val setCount: Int,
)

/** One set of a movement with the bounds of the workout it was logged in. */
data class MovementHistorySet(
    @Embedded val set: SetEntry,
    val workoutId: Long,
    val workoutStartedAt: Instant,
    val workoutEndedAt: Instant?,
)

@Dao
abstract class MovementDao {
    @Query("SELECT * FROM Movement ORDER BY id")
    abstract suspend fun all(): List<Movement>

    @Query("SELECT name FROM Movement")
    abstract suspend fun names(): List<String>

    // For entries without sets, schema v1 records insertion order through the generated entry ID.
    @Query(
        """
        SELECT Movement.*, MAX(COALESCE(SetEntry.loggedAt, Workout.startedAt)) AS lastUsed,
               MAX(CASE WHEN Workout.endedAt IS NOT NULL AND SetEntry.id IS NOT NULL THEN Workout.startedAt END) AS lastDoneAt,
               COUNT(DISTINCT WorkoutMovement.workoutId) AS workoutCount,
               COUNT(SetEntry.id) AS setCount,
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
    abstract fun observeUsage(): Flow<List<MovementUsage>>

    @Insert
    abstract suspend fun insert(movement: Movement): Long

    @Query("SELECT * FROM Movement WHERE id = :id")
    abstract fun observe(id: Long): Flow<Movement?>

    @Query("SELECT * FROM Movement WHERE id = :id")
    abstract suspend fun byId(id: Long): Movement?

    /**
     * Every set of the movement, from finished and active workouts alike,
     * newest workout first and sets in their logged order, each with its
     * workout's bounds. A movement's progression page reads its whole history
     * from this (D-022): the chart and sessions come from the finished
     * workouts, the record from every set.
     */
    @Query(
        """
        SELECT SetEntry.*, WorkoutMovement.workoutId AS workoutId,
               Workout.startedAt AS workoutStartedAt, Workout.endedAt AS workoutEndedAt
        FROM SetEntry
        JOIN WorkoutMovement ON WorkoutMovement.id = SetEntry.workoutMovementId
        JOIN Workout ON Workout.id = WorkoutMovement.workoutId
        WHERE WorkoutMovement.movementId = :movementId
        ORDER BY Workout.startedAt DESC, SetEntry.position
        """,
    )
    abstract fun observeHistory(movementId: Long): Flow<List<MovementHistorySet>>

    @Query("UPDATE Movement SET distanceScale = :scale WHERE id = :movementId AND kind = 'DISTANCE'")
    abstract suspend fun setDistanceScale(
        movementId: Long,
        scale: DistanceScale,
    )

    @Query("SELECT name FROM Movement WHERE id != :movementId")
    abstract suspend fun namesOtherThan(movementId: Long): List<String>

    /** Renames a custom movement; built-in names stay fixed. Returns the rows changed. */
    @Query("UPDATE Movement SET name = :name WHERE id = :movementId AND isCustom = 1")
    abstract suspend fun renameCustom(
        movementId: Long,
        name: String,
    ): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertBuiltins(movements: List<Movement>)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM SetEntry" +
            " JOIN WorkoutMovement ON WorkoutMovement.id = SetEntry.workoutMovementId" +
            " WHERE WorkoutMovement.movementId = :movementId)",
    )
    protected abstract suspend fun hasSets(movementId: Long): Boolean

    @Query("UPDATE Movement SET kind = :kind, distanceScale = :distanceScale WHERE id = :movementId")
    protected abstract suspend fun updateKind(
        movementId: Long,
        kind: MovementKind,
        distanceScale: DistanceScale?,
    ): Int

    /**
     * Changes the kind while the movement has no sets, returning whether it
     * did; the check and the update share a transaction, so a set logged
     * while the change runs still fixes the kind.
     */
    @Transaction
    open suspend fun setKind(
        movementId: Long,
        kind: MovementKind,
        distanceScale: DistanceScale?,
    ): Boolean {
        if (hasSets(movementId)) {
            return false
        }
        return updateKind(movementId, kind, distanceScale) == 1
    }
}
