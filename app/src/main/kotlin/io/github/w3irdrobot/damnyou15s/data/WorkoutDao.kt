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

    /**
     * The movement's sets from the latest workout started before [before]
     * that logged any, or null if none did. A workout where it was added but
     * nothing was logged is skipped.
     */
    @Transaction
    open suspend fun lastSession(
        movementId: Long,
        before: Instant,
    ): LastSession? {
        val workout = latestWorkoutLogging(movementId, before) ?: return null
        return LastSession(startedAt = workout.startedAt, sets = setsOf(workout.id, movementId))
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

    @Query(
        """
        SELECT Workout.* FROM Workout
        JOIN WorkoutMovement ON WorkoutMovement.workoutId = Workout.id
        WHERE WorkoutMovement.movementId = :movementId
          AND Workout.startedAt < :before
          AND EXISTS (SELECT 1 FROM SetEntry WHERE SetEntry.workoutMovementId = WorkoutMovement.id)
        ORDER BY Workout.startedAt DESC
        LIMIT 1
        """,
    )
    protected abstract suspend fun latestWorkoutLogging(
        movementId: Long,
        before: Instant,
    ): Workout?

    @Query(
        """
        SELECT SetEntry.* FROM SetEntry
        JOIN WorkoutMovement ON WorkoutMovement.id = SetEntry.workoutMovementId
        WHERE WorkoutMovement.workoutId = :workoutId AND WorkoutMovement.movementId = :movementId
        ORDER BY SetEntry.position
        """,
    )
    protected abstract suspend fun setsOf(
        workoutId: Long,
        movementId: Long,
    ): List<SetEntry>

    @Query("SELECT COALESCE(MAX(position), 0) FROM SetEntry WHERE workoutMovementId = :workoutMovementId")
    protected abstract suspend fun lastSetPosition(workoutMovementId: Long): Int
}
