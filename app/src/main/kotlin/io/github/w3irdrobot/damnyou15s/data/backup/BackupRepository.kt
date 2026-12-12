package io.github.w3irdrobot.damnyou15s.data.backup

import androidx.room.withTransaction
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SettingsSnapshot
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant

/**
 * Reads the whole log into a [BackupFile] and puts one back. Export and
 * restore both run off the main thread. The database half of a restore is one
 * Room transaction; the settings half is one DataStore edit.
 */
internal class BackupRepository(
    private val database: AppDatabase,
    private val unitSettings: UnitSettings,
    private val clock: Clock,
    private val pendingRestores: PendingRestores = PendingRestores(),
) {
    private val backupDao = database.backupDao()

    /** A consistent snapshot: the rows and the settings are read in one transaction. */
    suspend fun export(): BackupFile =
        withContext(Dispatchers.IO) {
            readSnapshot()
        }

    /**
     * Replaces every row and every setting with [backup]'s. The file has
     * already been validated by [decodeBackup]; validating again here keeps
     * this entry point safe on its own.
     *
     * A failure partway through the database work rolls that transaction back
     * and leaves the settings alone. If the settings write itself fails after
     * the database was replaced, the previous rows and settings are put back
     * before the failure is reported.
     */
    suspend fun restore(backup: BackupFile) {
        validateBackup(backup)
        withContext(Dispatchers.IO) {
            pendingRestores.withRestoreBarrier {
                val previous = readSnapshot()
                var databaseReplaced = false
                try {
                    replaceRows(backup)
                    databaseReplaced = true
                    // Any Undo offer made before this restore captured rows
                    // from the log that has just been replaced.
                    pendingRestores.advanceGeneration()
                    unitSettings.restore(backup.settings.toSnapshot())
                } catch (error: Throwable) {
                    if (databaseReplaced) {
                        runCatching {
                            replaceRows(previous)
                            unitSettings.restore(previous.settings.toSnapshot())
                        }
                    }
                    throw error
                }
            }
        }
    }

    private suspend fun readSnapshot(): BackupFile =
        database.withTransaction {
            BackupFile(
                format = BACKUP_FORMAT,
                version = BACKUP_VERSION,
                exportedAt = clock.instant().toEpochMilli(),
                settings = unitSettings.snapshot().toBackup(),
                movements = backupDao.movements().map(Movement::toBackup),
                workouts = backupDao.workouts().map(Workout::toBackup),
                workoutMovements = backupDao.workoutMovements().map(WorkoutMovement::toBackup),
                sets = backupDao.sets().map(SetEntry::toBackup),
                bodyWeights = backupDao.bodyWeights().map(BodyWeight::toBackup),
            )
        }

    private suspend fun replaceRows(backup: BackupFile) {
        database.withTransaction {
            // Children before parents; the foreign keys are enforced.
            backupDao.deleteSets()
            backupDao.deleteWorkoutMovements()
            backupDao.deleteWorkouts()
            backupDao.deleteBodyWeights()
            backupDao.deleteMovements()
            backupDao.insertMovements(backup.movements.map(BackupMovement::toEntity))
            backupDao.insertWorkouts(backup.workouts.map(BackupWorkout::toEntity))
            backupDao.insertWorkoutMovements(backup.workoutMovements.map(BackupWorkoutMovement::toEntity))
            backupDao.insertSets(backup.sets.map(BackupSet::toEntity))
            backupDao.insertBodyWeights(backup.bodyWeights.map(BackupBodyWeight::toEntity))
        }
    }
}

private fun SettingsSnapshot.toBackup() =
    BackupSettings(
        weightUnit = weight,
        distanceUnit = distance,
        defaultRestSeconds = defaultRestSeconds,
    )

private fun BackupSettings.toSnapshot() =
    SettingsSnapshot(
        weight = weightUnit,
        distance = distanceUnit,
        defaultRestSeconds = defaultRestSeconds,
    )

private fun Movement.toBackup() =
    BackupMovement(
        id = id,
        name = name,
        kind = kind,
        distanceScale = distanceScale,
        builtinId = builtinId,
        isCustom = isCustom,
    )

private fun BackupMovement.toEntity() =
    Movement(
        id = id,
        name = name,
        kind = kind,
        distanceScale = distanceScale,
        builtinId = builtinId,
        isCustom = isCustom,
    )

private fun Workout.toBackup() =
    BackupWorkout(
        id = id,
        startedAt = startedAt.toEpochMilli(),
        endedAt = endedAt?.toEpochMilli(),
        note = note,
    )

private fun BackupWorkout.toEntity() =
    Workout(
        id = id,
        startedAt = Instant.ofEpochMilli(startedAt),
        endedAt = endedAt?.let(Instant::ofEpochMilli),
        note = note,
    )

private fun WorkoutMovement.toBackup() =
    BackupWorkoutMovement(
        id = id,
        workoutId = workoutId,
        movementId = movementId,
        position = position,
        note = note,
        supersetGroup = supersetGroup,
    )

private fun BackupWorkoutMovement.toEntity() =
    WorkoutMovement(
        id = id,
        workoutId = workoutId,
        movementId = movementId,
        position = position,
        note = note,
        supersetGroup = supersetGroup,
    )

private fun SetEntry.toBackup() =
    BackupSet(
        id = id,
        workoutMovementId = workoutMovementId,
        position = position,
        loggedAt = loggedAt.toEpochMilli(),
        weightGrams = weightGrams,
        reps = reps,
        distanceMm = distanceMm,
        durationSeconds = durationSeconds,
        type = type,
    )

private fun BackupSet.toEntity() =
    SetEntry(
        id = id,
        workoutMovementId = workoutMovementId,
        position = position,
        loggedAt = Instant.ofEpochMilli(loggedAt),
        weightGrams = weightGrams,
        reps = reps,
        distanceMm = distanceMm,
        durationSeconds = durationSeconds,
        type = type,
    )

private fun BodyWeight.toBackup() =
    BackupBodyWeight(
        id = id,
        measuredAt = measuredAt.toEpochMilli(),
        weightGrams = weightGrams,
    )

private fun BackupBodyWeight.toEntity() =
    BodyWeight(
        id = id,
        measuredAt = Instant.ofEpochMilli(measuredAt),
        weightGrams = weightGrams,
    )
