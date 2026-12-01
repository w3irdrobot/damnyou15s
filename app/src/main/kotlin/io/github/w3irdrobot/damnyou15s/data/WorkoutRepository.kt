package io.github.w3irdrobot.damnyou15s.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.time.Clock

/** The workout log as the screens use it. */
class WorkoutRepository(
    private val database: AppDatabase,
    private val clock: Clock,
) {
    private val movementDao = database.movementDao()
    private val workoutDao = database.workoutDao()

    val activeWorkout: Flow<Workout?> = workoutDao.observeActive()

    val finishedWorkouts: Flow<List<WorkoutWithMovements>> = workoutDao.observeFinished()

    val latestFinishedWorkout: Flow<Workout?> = workoutDao.observeLatestFinished()

    fun workout(id: Long): Flow<WorkoutWithMovements?> = workoutDao.observeWorkout(id)

    /** Starts a workout unless one is running; returns the running one's id either way. */
    suspend fun startWorkout(): Long = workoutDao.startWorkout(clock.instant())

    suspend fun finishWorkout(workoutId: Long): Boolean = workoutDao.finishWorkout(workoutId, clock.instant())

    /**
     * Adds a weight × reps movement to the workout by name, creating its row the
     * first time it is used, and returns its WorkoutMovement id. Picking one that
     * is already in the workout returns the existing entry. One transaction, so
     * a double tap in the picker cannot make two rows for one name.
     */
    suspend fun addMovement(
        workoutId: Long,
        movementName: String,
    ): Long =
        database.withTransaction {
            val existing = movementDao.findByName(movementName)
            val movementId =
                existing?.id ?: movementDao.insert(
                    Movement(name = movementName, kind = MovementKind.WEIGHT_REPS, isCustom = false),
                )
            workoutDao.addMovement(workoutId, movementId)
        }

    suspend fun logSet(
        workoutMovementId: Long,
        weightGrams: Int?,
        reps: Int,
    ): Long = workoutDao.logSet(workoutMovementId, weightGrams, reps, clock.instant())
}
