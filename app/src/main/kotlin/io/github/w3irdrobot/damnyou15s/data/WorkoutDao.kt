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

    /** Every workout, the active one included, newest started first. */
    @Transaction
    @Query("SELECT * FROM Workout ORDER BY startedAt DESC")
    abstract fun observeAll(): Flow<List<WorkoutWithMovements>>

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

    /**
     * Ends the workout if it is still active. Returns whether it was. The end
     * is never before the start: a clock moved back while the workout ran
     * would otherwise write a negative duration that no screen can show and
     * the backup format would have to carry.
     */
    @Transaction
    open suspend fun finishWorkout(
        id: Long,
        endedAt: Instant,
    ): Boolean {
        val workout = workoutById(id) ?: return false
        if (workout.endedAt != null) return false
        val end = if (endedAt.isBefore(workout.startedAt)) workout.startedAt else endedAt
        return setEndedAtIfActive(id, end) == 1
    }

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
        type: SetType = SetType.NORMAL,
    ): Long {
        val position = lastSetPosition(workoutMovementId) + 1
        return insertSet(values.toEntry(workoutMovementId, position, loggedAt, type))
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

    /** Every set of the movement, from every workout, in any order. */
    @Query(
        """
        SELECT SetEntry.* FROM SetEntry
        JOIN WorkoutMovement ON WorkoutMovement.id = SetEntry.workoutMovementId
        WHERE WorkoutMovement.movementId = :movementId
        """,
    )
    abstract suspend fun setsOfMovement(movementId: Long): List<SetEntry>

    /** The distinct movements with sets in [workoutId], for the Undo a workout delete offers. */
    @Query(
        """
        SELECT DISTINCT WorkoutMovement.movementId FROM SetEntry
        JOIN WorkoutMovement ON WorkoutMovement.id = SetEntry.workoutMovementId
        WHERE WorkoutMovement.workoutId = :workoutId
        """,
    )
    abstract suspend fun movementIdsWithSetsIn(workoutId: Long): List<Long>

    @Query("SELECT EXISTS(SELECT 1 FROM Workout WHERE startedAt = :start AND endedAt = :end)")
    abstract suspend fun hasWorkoutAt(
        start: Instant,
        end: Instant,
    ): Boolean

    @Insert
    abstract suspend fun insertSets(sets: List<SetEntry>)

    @Insert
    abstract suspend fun insertWorkout(workout: Workout): Long

    @Insert
    abstract suspend fun insertWorkoutMovement(workoutMovement: WorkoutMovement): Long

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

    @Query("SELECT * FROM WorkoutMovement WHERE workoutId = :workoutId ORDER BY position")
    protected abstract suspend fun workoutMovementsOf(workoutId: Long): List<WorkoutMovement>

    @Query("UPDATE WorkoutMovement SET position = :position WHERE id = :id")
    protected abstract suspend fun updateMovementPosition(
        id: Long,
        position: Int,
    )

    @Query("UPDATE SetEntry SET position = position + :by WHERE workoutMovementId = :workoutMovementId")
    protected abstract suspend fun shiftSetsUpBy(
        workoutMovementId: Long,
        `by`: Int,
    )

    @Query("SELECT * FROM SetEntry WHERE id = :setId")
    abstract suspend fun setById(setId: Long): SetEntry?

    @Query(
        "UPDATE SetEntry SET weightGrams = :weightGrams, reps = :reps," +
            " distanceMm = :distanceMm, durationSeconds = :durationSeconds, type = :type WHERE id = :setId",
    )
    protected abstract suspend fun updateSetValues(
        setId: Long,
        weightGrams: Int?,
        reps: Int?,
        distanceMm: Int?,
        durationSeconds: Int?,
        type: SetType,
    )

    @Query("DELETE FROM SetEntry WHERE id = :setId")
    protected abstract suspend fun deleteSetById(setId: Long)

    @Query(
        "UPDATE SetEntry SET position = position - 1 WHERE workoutMovementId = :workoutMovementId AND position > :position",
    )
    protected abstract suspend fun shiftSetsDown(
        workoutMovementId: Long,
        position: Int,
    )

    @Query(
        "UPDATE SetEntry SET position = position + 1 WHERE workoutMovementId = :workoutMovementId AND position >= :position",
    )
    protected abstract suspend fun shiftSetsUp(
        workoutMovementId: Long,
        position: Int,
    )

    /**
     * Writes [values] into the set, clearing the values its kind does not use.
     * The [type] is written with them, so a caller that wants to keep the set's
     * type passes the one it read.
     */
    @Transaction
    open suspend fun updateSet(
        setId: Long,
        values: SetValues,
        type: SetType,
    ) {
        val weightGrams: Int?
        val reps: Int?
        val distanceMm: Int?
        val durationSeconds: Int?
        when (values) {
            is SetValues.WeightReps -> {
                weightGrams = values.weightGrams
                reps = values.reps
                distanceMm = null
                durationSeconds = null
            }

            is SetValues.Distance -> {
                weightGrams = null
                reps = null
                distanceMm = values.distanceMm
                durationSeconds = values.durationSeconds
            }

            is SetValues.Time -> {
                weightGrams = null
                reps = null
                distanceMm = null
                durationSeconds = values.durationSeconds
            }
        }
        updateSetValues(setId, weightGrams, reps, distanceMm, durationSeconds, type)
    }

    /**
     * Deletes a set and closes the gap it leaves. Returns the set as it was,
     * or null if there was no such set.
     */
    @Transaction
    open suspend fun deleteSet(setId: Long): SetEntry? {
        val set = setById(setId) ?: return null
        deleteSetById(setId)
        shiftSetsDown(set.workoutMovementId, set.position)
        return set
    }

    /** Puts a deleted set back at its old position, moving the sets logged after it down one. */
    @Transaction
    open suspend fun restoreSet(set: SetEntry) {
        shiftSetsUp(set.workoutMovementId, set.position)
        insertSet(set)
    }

    @Query("SELECT * FROM WorkoutMovement WHERE id = :id")
    abstract suspend fun workoutMovementById(id: Long): WorkoutMovement?

    @Query("SELECT * FROM SetEntry WHERE workoutMovementId = :workoutMovementId ORDER BY position")
    protected abstract suspend fun setsForEntry(workoutMovementId: Long): List<SetEntry>

    @Query("DELETE FROM WorkoutMovement WHERE id = :id")
    protected abstract suspend fun deleteWorkoutMovementById(id: Long)

    @Query("UPDATE WorkoutMovement SET position = position - 1 WHERE workoutId = :workoutId AND position > :position")
    protected abstract suspend fun shiftMovementsDown(
        workoutId: Long,
        position: Int,
    )

    @Query("UPDATE WorkoutMovement SET position = position + 1 WHERE workoutId = :workoutId AND position >= :position")
    protected abstract suspend fun shiftMovementsUp(
        workoutId: Long,
        position: Int,
    )

    /** Takes a movement and its sets out of a workout and closes the gap in the movement order. */
    @Transaction
    open suspend fun removeMovement(workoutMovementId: Long): RemovedMovement? {
        val movement = workoutMovementById(workoutMovementId) ?: return null
        val sets = setsForEntry(workoutMovementId)
        // The foreign key on SetEntry cascades the sets away with the entry.
        deleteWorkoutMovementById(workoutMovementId)
        shiftMovementsDown(movement.workoutId, movement.position)
        return RemovedMovement(workoutMovement = movement, sets = sets)
    }

    /**
     * Puts a removed movement, its sets, and its place in the order back. If the
     * movement was re-added to the workout in the meantime, the two become one
     * entry: the restored sets are numbered first, the sets logged on the
     * re-added entry after them, and the entry takes the place the removed one
     * had. The merged entry keeps both notes, removed first, newline between;
     * if only one entry had a note, that one is kept as is.
     */
    @Transaction
    open suspend fun restoreMovement(removed: RemovedMovement) {
        val removedMovement = removed.workoutMovement
        val survivor = findWorkoutMovement(removedMovement.workoutId, removedMovement.movementId)
        if (survivor == null) {
            shiftMovementsUp(removedMovement.workoutId, removedMovement.position)
            insertWorkoutMovement(removedMovement)
            removed.sets.forEach { insertSet(it) }
            return
        }
        // The re-added entry keeps being the entry; the restored sets come first.
        shiftSetsUpBy(survivor.id, removed.sets.size)
        removed.sets.forEachIndexed { index, set ->
            insertSet(set.copy(workoutMovementId = survivor.id, position = index + 1))
        }
        // The merged entry takes the place the removed one had.
        val entries = workoutMovementsOf(removedMovement.workoutId)
        val rest = entries.filterNot { it.id == survivor.id }.toMutableList()
        val index = (removedMovement.position - 1).coerceIn(0, rest.size)
        rest.add(index, survivor)
        rest.forEachIndexed { position, entry ->
            if (entry.position != position + 1) {
                updateMovementPosition(entry.id, position + 1)
            }
        }
        // Both notes survive, the removed one first; a blank note is treated as none.
        val mergedNote =
            listOfNotNull(removedMovement.note, survivor.note)
                .filterNot { it.isBlank() }
                .joinToString("\n")
                .ifEmpty { null }
        if (mergedNote != survivor.note) {
            updateMovementNote(survivor.id, mergedNote)
        }
    }

    /** Deletes a workout and everything in it; the foreign keys cascade. Null when it does not exist. */
    @Transaction
    open suspend fun removeWorkout(workoutId: Long): DeletedWorkout? {
        val workout = workoutById(workoutId) ?: return null
        val movements = workoutMovementsOf(workoutId)
        val removedMovements = movements.map { RemovedMovement(it, setsForEntry(it.id)) }
        deleteWorkoutById(workoutId)
        return DeletedWorkout(workout = workout, movements = removedMovements)
    }

    /** Puts a deleted workout back with its movements, sets, and notes, in their old places. */
    @Transaction
    open suspend fun restoreWorkout(deleted: DeletedWorkout) {
        insertWorkout(deleted.workout)
        deleted.movements.forEach { removed ->
            insertWorkoutMovement(removed.workoutMovement)
            removed.sets.forEach { insertSet(it) }
        }
    }

    @Query("SELECT * FROM Workout WHERE id = :workoutId")
    protected abstract suspend fun workoutById(workoutId: Long): Workout?

    @Query("DELETE FROM Workout WHERE id = :workoutId")
    protected abstract suspend fun deleteWorkoutById(workoutId: Long): Int

    @Query("UPDATE Workout SET note = :note WHERE id = :workoutId")
    abstract suspend fun updateWorkoutNote(
        workoutId: Long,
        note: String?,
    )

    @Query("UPDATE WorkoutMovement SET note = :note WHERE id = :workoutMovementId")
    abstract suspend fun updateMovementNote(
        workoutMovementId: Long,
        note: String?,
    )

    @Query("UPDATE Workout SET startedAt = :startedAt, endedAt = :endedAt WHERE id = :workoutId")
    abstract suspend fun updateWorkoutTimes(
        workoutId: Long,
        startedAt: Instant,
        endedAt: Instant,
    ): Int
}
