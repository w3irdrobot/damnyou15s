package io.github.w3irdrobot.damnyou15s.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
abstract class WorkoutDao {
    @Query("SELECT * FROM Workout WHERE endedAt IS NULL LIMIT 1")
    abstract fun observeActive(): Flow<Workout?>

    @Query("SELECT * FROM Workout WHERE endedAt IS NULL LIMIT 1")
    abstract suspend fun active(): Workout?

    @Transaction
    @Query("SELECT * FROM Workout WHERE id = :id")
    abstract fun observeWorkout(id: Long): Flow<WorkoutWithMovements?>

    @Transaction
    @Query("SELECT * FROM Workout WHERE endedAt IS NOT NULL ORDER BY startedAt DESC")
    abstract fun observeFinished(): Flow<List<WorkoutWithMovements>>

    @Query("SELECT * FROM Workout WHERE endedAt IS NOT NULL ORDER BY startedAt DESC LIMIT 1")
    abstract fun observeLatestFinished(): Flow<Workout?>

    /** Starts a workout, or returns the active one if there is one already. */
    @Transaction
    open suspend fun startWorkout(startedAt: Instant): Long {
        val active = active()
        if (active != null) {
            return active.id
        }
        return insertWorkout(Workout(startedAt = startedAt))
    }

    /** Ends the workout if it is still active. Returns whether it was. */
    suspend fun finishWorkout(
        id: Long,
        endedAt: Instant,
    ): Boolean = setEndedAtIfActive(id, endedAt) == 1

    /**
     * Adds a movement to the workout and returns its WorkoutMovement id. A
     * movement already in the workout is not added twice; its id is returned.
     */
    @Transaction
    open suspend fun addMovement(
        workoutId: Long,
        movementId: Long,
    ): Long {
        val existing = findWorkoutMovement(workoutId, movementId)
        if (existing != null) {
            return existing.id
        }
        val position = lastMovementPosition(workoutId) + 1
        return insertWorkoutMovement(
            WorkoutMovement(workoutId = workoutId, movementId = movementId, position = position),
        )
    }

    /** Adds a set after the movement's last one. The position read and the insert share a transaction. */
    @Transaction
    open suspend fun logSet(
        workoutMovementId: Long,
        values: SetValues,
        loggedAt: Instant,
    ): Long {
        val position = lastSetPosition(workoutMovementId) + 1
        val set = SetEntry(workoutMovementId = workoutMovementId, position = position, loggedAt = loggedAt)
        val withValues =
            when (values) {
                is SetValues.WeightReps -> {
                    set.copy(weightGrams = values.weightGrams, reps = values.reps)
                }

                is SetValues.Distance -> {
                    set.copy(
                        distanceMm = values.distanceMm,
                        durationSeconds = values.durationSeconds,
                    )
                }

                is SetValues.Time -> {
                    set.copy(durationSeconds = values.durationSeconds)
                }
            }
        return insertSet(withValues)
    }

    @Insert
    protected abstract suspend fun insertWorkout(workout: Workout): Long

    @Insert
    protected abstract suspend fun insertWorkoutMovement(workoutMovement: WorkoutMovement): Long

    @Insert
    protected abstract suspend fun insertSet(set: SetEntry): Long

    @Query("UPDATE Workout SET endedAt = :endedAt WHERE id = :id AND endedAt IS NULL")
    protected abstract suspend fun setEndedAtIfActive(
        id: Long,
        endedAt: Instant,
    ): Int

    @Query("SELECT * FROM WorkoutMovement WHERE workoutId = :workoutId AND movementId = :movementId LIMIT 1")
    protected abstract suspend fun findWorkoutMovement(
        workoutId: Long,
        movementId: Long,
    ): WorkoutMovement?

    @Query("SELECT COALESCE(MAX(position), 0) FROM WorkoutMovement WHERE workoutId = :workoutId")
    protected abstract suspend fun lastMovementPosition(workoutId: Long): Int

    @Query("SELECT COALESCE(MAX(position), 0) FROM SetEntry WHERE workoutMovementId = :workoutMovementId")
    protected abstract suspend fun lastSetPosition(workoutMovementId: Long): Int
}
