package io.github.w3irdrobot.damnyou15s.data

import androidx.room.withTransaction
import io.github.w3irdrobot.damnyou15s.records.Records
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant

/** The workout log as the screens use it. */
class WorkoutRepository(
    private val database: AppDatabase,
    private val clock: Clock,
    private val pendingRestores: PendingRestores = PendingRestores(),
    private val bundledMovements: suspend () -> List<Movement>,
) {
    private val movementDao = database.movementDao()
    private val workoutDao = database.workoutDao()
    private val seedLock = Mutex()
    private var seeded = false

    val activeWorkout: Flow<Workout?> = workoutDao.observeActive()

    val finishedWorkouts: Flow<List<WorkoutWithMovements>> = workoutDao.observeFinished()

    /** Every workout, the active one included, for records judged over the whole history. */
    val allWorkouts: Flow<List<WorkoutWithMovements>> = workoutDao.observeAll()

    val latestFinishedWorkout: Flow<Workout?> = workoutDao.observeLatestFinished()

    val movements: Flow<List<MovementUsage>> = movementDao.observeUsage().onStart { seedMovements() }

    /** The movement itself, for its detail page. */
    fun movement(id: Long): Flow<Movement?> = movementDao.observe(id)

    /** Every set of the movement with its workout's bounds, for the progression page (D-022). */
    fun movementHistory(id: Long): Flow<List<MovementHistorySet>> = movementDao.observeHistory(id)

    /**
     * Changes a movement's kind, which only a movement with no sets allows:
     * the kind decides what a set's fields mean, so it is fixed once one is
     * logged (D-003's escape hatch). A movement a pending Undo could bring
     * sets back for counts as having sets too, so its kind stays locked
     * until the offer ends. A distance movement keeps the scale it had, or
     * takes the long one a new distance movement starts with.
     */
    suspend fun setMovementKind(
        movementId: Long,
        kind: MovementKind,
    ): Boolean {
        if (pendingRestores.covers(movementId)) {
            return false
        }
        val movement = movementDao.byId(movementId) ?: return false
        val scale = if (kind == MovementKind.DISTANCE) movement.distanceScale ?: DistanceScale.LONG else null
        return movementDao.setKind(movementId, kind, scale)
    }

    /**
     * Renames a movement the user created (D-036), checking the new name
     * against every other movement the way creating one does. Built-in
     * movements keep their names so the StrengthLog import keeps matching
     * them.
     */
    suspend fun renameMovement(
        movementId: Long,
        name: String,
    ): RenameResult {
        require(name.isNotBlank())
        return database.withTransaction {
            if (movementDao.namesOtherThan(movementId).any { isSameMovementName(it, name) }) {
                return@withTransaction RenameResult.DUPLICATE
            }
            if (movementDao.renameCustom(movementId, name.normalizedMovementName()) == 1) {
                RenameResult.RENAMED
            } else {
                RenameResult.NOT_RENAMED
            }
        }
    }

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

    /**
     * Links a movement into a superset with the [anchorId] entry and returns
     * its entry id; null when the anchor entry is gone. See [WorkoutDao.addToSuperset].
     */
    suspend fun addToSuperset(
        anchorId: Long,
        movementId: Long,
    ): Long? = workoutDao.addToSuperset(anchorId, movementId)

    /** Unlinks an entry from its superset and moves it after the remaining members. */
    suspend fun removeFromSuperset(workoutMovementId: Long) = workoutDao.removeFromSuperset(workoutMovementId)

    /** Adds a newly created movement to the workout; null for a duplicate name. */
    suspend fun createMovement(
        workoutId: Long,
        name: String,
        kind: MovementKind,
    ): Long? {
        val movementId = createMovement(name, kind) ?: return null
        return workoutDao.addMovement(workoutId, movementId)
    }

    /** Creates a custom movement without adding it to a workout; null for a duplicate. */
    suspend fun createMovement(
        name: String,
        kind: MovementKind,
    ): Long? {
        require(name.isNotBlank())
        seedMovements()
        return database.withTransaction {
            if (movementDao.names().any { isSameMovementName(it, name) }) {
                return@withTransaction null
            }
            val normalizedName = name.normalizedMovementName()
            val distanceScale = if (kind == MovementKind.DISTANCE) DistanceScale.LONG else null
            movementDao.insert(
                Movement(name = normalizedName, kind = kind, distanceScale = distanceScale, isCustom = true),
            )
        }
    }

    suspend fun lastSession(
        movementId: Long,
        before: Instant,
    ): LastSession? = workoutDao.lastSession(movementId, before)

    /** The movement's set ids that are records (D-018, D-020), from its whole history. */
    suspend fun recordSetIds(
        movementId: Long,
        kind: MovementKind,
    ): Set<Long> = Records.recordSetIds(workoutDao.setsOfMovement(movementId), kind)

    /** Each movement of [workout] mapped to its record set ids. */
    suspend fun recordSetIds(workout: WorkoutWithMovements): Map<Long, Set<Long>> =
        workout.movements.associate { entry ->
            entry.movement.id to recordSetIds(entry.movement.id, entry.movement.kind)
        }

    /** Switches a distance movement between mi/km and ft/m; its sets keep their stored millimeters (D-023). */
    suspend fun setDistanceScale(
        movementId: Long,
        scale: DistanceScale,
    ) = movementDao.setDistanceScale(movementId, scale)

    suspend fun logSet(
        workoutMovementId: Long,
        values: SetValues,
        type: SetType = SetType.NORMAL,
    ): Long = workoutDao.logSet(workoutMovementId, values, clock.instant(), type)

    suspend fun updateSet(
        setId: Long,
        values: SetValues,
        type: SetType,
    ) = workoutDao.updateSet(setId, values, type)

    /** The movements with sets in [workoutId]; a workout delete's Undo covers them. */
    suspend fun movementIdsWithSetsIn(workoutId: Long): List<Long> = workoutDao.movementIdsWithSetsIn(workoutId)

    /** The movement an entry belongs to; null when the entry is gone. */
    suspend fun movementIdOfEntry(workoutMovementId: Long): Long? =
        workoutDao.workoutMovementById(workoutMovementId)?.movementId

    /** Deletes a set and closes the gap; the returned capture restores it with [restoreSet]. */
    suspend fun deleteSet(setId: Long): DeletedSet? = workoutDao.deleteSet(setId)?.let(::DeletedSet)

    /** Puts a set deleted with [deleteSet] back, at its old position. */
    suspend fun restoreSet(deleted: DeletedSet) = workoutDao.restoreSet(deleted.set)

    /** Removes a movement and its sets; the returned capture restores them with [restoreMovement]. */
    suspend fun removeMovement(workoutMovementId: Long): RemovedMovement? = workoutDao.removeMovement(workoutMovementId)

    /** Puts a movement removed with [removeMovement] back, with its sets and its place in the order. */
    suspend fun restoreMovement(removed: RemovedMovement) = workoutDao.restoreMovement(removed)

    /** Deletes a workout with its movements and sets; the returned capture restores it with [restoreWorkout]. */
    suspend fun removeWorkout(workoutId: Long): DeletedWorkout? = workoutDao.removeWorkout(workoutId)

    /** Puts a workout deleted with [removeWorkout] back, with its movements, sets, notes, and places. */
    suspend fun restoreWorkout(deleted: DeletedWorkout) = workoutDao.restoreWorkout(deleted)

    /** A blank note clears it. */
    suspend fun updateWorkoutNote(
        workoutId: Long,
        note: String?,
    ) = workoutDao.updateWorkoutNote(workoutId, cleanNote(note))

    /** A blank note clears it. */
    suspend fun updateMovementNote(
        workoutMovementId: Long,
        note: String?,
    ) = workoutDao.updateMovementNote(workoutMovementId, cleanNote(note))

    /**
     * Sets a workout's start and end. Times must end after they start, and
     * neither may be later than now; anything else is refused and changes nothing.
     */
    suspend fun updateWorkoutTimes(
        workoutId: Long,
        startedAt: Instant,
        endedAt: Instant,
    ): WorkoutTimesResult =
        when (checkWorkoutTimes(startedAt, endedAt, clock.instant())) {
            TimesCheck.OK -> {
                if (workoutDao.updateWorkoutTimes(workoutId, startedAt, endedAt) > 0) {
                    WorkoutTimesResult.Updated
                } else {
                    WorkoutTimesResult.NotFound
                }
            }

            TimesCheck.END_NOT_AFTER_START -> {
                WorkoutTimesResult.EndNotAfterStart
            }

            TimesCheck.IN_THE_FUTURE -> {
                WorkoutTimesResult.InTheFuture
            }
        }
}

private fun cleanNote(note: String?): String? = note?.trim()?.ifEmpty { null }

sealed interface WorkoutTimesResult {
    data object Updated : WorkoutTimesResult

    /** The end is not after the start. */
    data object EndNotAfterStart : WorkoutTimesResult

    /** A time lands after now. */
    data object InTheFuture : WorkoutTimesResult

    /** The workout is gone; nothing was written. */
    data object NotFound : WorkoutTimesResult
}

/** Checks a workout's start and end against [now]; both must be past or now, and end after start. */
internal fun checkWorkoutTimes(
    startedAt: Instant,
    endedAt: Instant,
    now: Instant,
): TimesCheck =
    when {
        !endedAt.isAfter(startedAt) -> TimesCheck.END_NOT_AFTER_START
        startedAt.isAfter(now) || endedAt.isAfter(now) -> TimesCheck.IN_THE_FUTURE
        else -> TimesCheck.OK
    }

/** How a workout's start and end times can fail to make sense. */
enum class TimesCheck {
    OK,

    /** The end is not after the start. */
    END_NOT_AFTER_START,

    /** A time lands after now. */
    IN_THE_FUTURE,
}

/** What [WorkoutRepository.renameMovement] did. */
enum class RenameResult {
    RENAMED,

    /** Another movement already has the name. */
    DUPLICATE,

    /** The movement is gone or built in. */
    NOT_RENAMED,
}
