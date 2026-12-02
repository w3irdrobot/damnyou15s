package io.github.w3irdrobot.damnyou15s.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock

private val NAME_WHITESPACE = Regex("[\\p{javaWhitespace}\\p{Zs}]+")

private fun String.normalizedMovementName(): String = trim().replace(NAME_WHITESPACE, " ")

/** The workout log as the screens use it. */
class WorkoutRepository(
    private val database: AppDatabase,
    private val clock: Clock,
    private val bundledMovements: suspend () -> List<Movement>,
) {
    private val movementDao = database.movementDao()
    private val workoutDao = database.workoutDao()
    private val seedLock = Mutex()
    private var seeded = false

    val activeWorkout: Flow<Workout?> = workoutDao.observeActive()

    val finishedWorkouts: Flow<List<WorkoutWithMovements>> = workoutDao.observeFinished()

    val latestFinishedWorkout: Flow<Workout?> = workoutDao.observeLatestFinished()

    val movements: Flow<List<MovementUsage>> = movementDao.observeUsage().onStart { seedMovements() }

    fun workout(id: Long): Flow<WorkoutWithMovements?> = workoutDao.observeWorkout(id)

    /** Starts a workout unless one is running; returns the running one's id either way. */
    suspend fun startWorkout(): Long = workoutDao.startWorkout(clock.instant())

    suspend fun finishWorkout(workoutId: Long): Boolean = workoutDao.finishWorkout(workoutId, clock.instant())

    private suspend fun seedMovements() {
        seedLock.withLock {
            if (!seeded) {
                movementDao.insertBuiltins(bundledMovements())
                seeded = true
            }
        }
    }

    suspend fun addMovement(
        workoutId: Long,
        movementId: Long,
    ): Long = workoutDao.addMovement(workoutId, movementId)

    /** Returns null for a duplicate. The name check and both inserts share a transaction. */
    suspend fun createMovement(
        workoutId: Long,
        name: String,
        kind: MovementKind,
    ): Long? {
        require(name.isNotBlank())
        seedMovements()
        return database.withTransaction {
            val normalizedName = name.normalizedMovementName()
            // Compare in Kotlin to use the same whitespace and Unicode case rules for all names.
            if (movementDao.names().any { it.normalizedMovementName().equals(normalizedName, ignoreCase = true) }) {
                return@withTransaction null
            }
            val distanceScale = if (kind == MovementKind.DISTANCE) DistanceScale.LONG else null
            val movement = Movement(name = normalizedName, kind = kind, distanceScale = distanceScale, isCustom = true)
            val movementId = movementDao.insert(movement)
            workoutDao.addMovement(workoutId, movementId)
        }
    }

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
