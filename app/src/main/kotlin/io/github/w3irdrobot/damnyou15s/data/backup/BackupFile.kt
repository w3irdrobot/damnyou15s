package io.github.w3irdrobot.damnyou15s.data.backup

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.serialization.Serializable

/** The value of [BackupFile.format]; a file without it is not one of ours. */
internal const val BACKUP_FORMAT = "damnyou15s"

/** The format version this build writes; [BACKUP_VERSION_V1] is also read on restore (D-037). */
internal const val BACKUP_VERSION = 2

internal const val BACKUP_VERSION_V1 = 1

/**
 * The whole log in one JSON document (D-013). Every table's rows are here,
 * with their database ids, so a restore puts back exactly what was exported
 * and the workout/movement/set references keep pointing at the same rows.
 *
 * Timestamps are epoch milliseconds, the same values Room stores. Weights,
 * distances, and durations are the canonical grams, millimeters, and seconds
 * (D-004, D-023); nothing is converted for the file.
 */
@Serializable
internal data class BackupFile(
    val format: String,
    val version: Int,
    val exportedAt: Long,
    val settings: BackupSettings,
    val movements: List<BackupMovement>,
    val workouts: List<BackupWorkout>,
    val workoutMovements: List<BackupWorkoutMovement>,
    val sets: List<BackupSet>,
    val bodyWeights: List<BackupBodyWeight>,
)

@Serializable
internal data class BackupSettings(
    val weightUnit: WeightUnit,
    val distanceUnit: DistanceUnit,
    val defaultRestSeconds: Int,
)

/**
 * A movement row. A bundled movement is identified by [builtinId], not by its
 * name; a custom movement has a null [builtinId] and is complete on its own.
 * The name, kind, and scale are written for both, so a change made to a
 * bundled movement survives the restore too.
 */
@Serializable
internal data class BackupMovement(
    val id: Long,
    val name: String,
    val kind: MovementKind,
    val distanceScale: DistanceScale?,
    val builtinId: String?,
    val isCustom: Boolean,
)

@Serializable
internal data class BackupWorkout(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long?,
    val note: String?,
)

@Serializable
internal data class BackupWorkoutMovement(
    val id: Long,
    val workoutId: Long,
    val movementId: Long,
    val position: Int,
    val note: String?,
    val supersetGroup: Int?,
)

@Serializable
internal data class BackupSet(
    val id: Long,
    val workoutMovementId: Long,
    val position: Int,
    val loggedAt: Long,
    val weightGrams: Int?,
    val reps: Int?,
    val distanceMm: Int?,
    val durationSeconds: Int?,
    val type: SetType,
)

@Serializable
internal data class BackupBodyWeight(
    val id: Long,
    val measuredAt: Long,
    val weightGrams: Int,
)

/** Version 1 wire shape: no `supersetGroup` on workout movements and no `type` on sets. */
@Serializable
internal data class BackupFileV1(
    val format: String,
    val version: Int,
    val exportedAt: Long,
    val settings: BackupSettings,
    val movements: List<BackupMovement>,
    val workouts: List<BackupWorkout>,
    val workoutMovements: List<BackupWorkoutMovementV1>,
    val sets: List<BackupSetV1>,
    val bodyWeights: List<BackupBodyWeight>,
) {
    fun toCurrent(): BackupFile =
        BackupFile(
            format = format,
            // The file stays version 1; the converted backup is the current shape.
            version = BACKUP_VERSION,
            exportedAt = exportedAt,
            settings = settings,
            movements = movements,
            workouts = workouts,
            workoutMovements = workoutMovements.map(BackupWorkoutMovementV1::toCurrent),
            sets = sets.map(BackupSetV1::toCurrent),
            bodyWeights = bodyWeights,
        )
}

@Serializable
internal data class BackupWorkoutMovementV1(
    val id: Long,
    val workoutId: Long,
    val movementId: Long,
    val position: Int,
    val note: String?,
) {
    fun toCurrent(): BackupWorkoutMovement =
        BackupWorkoutMovement(
            id = id,
            workoutId = workoutId,
            movementId = movementId,
            position = position,
            note = note,
            supersetGroup = null,
        )
}

@Serializable
internal data class BackupSetV1(
    val id: Long,
    val workoutMovementId: Long,
    val position: Int,
    val loggedAt: Long,
    val weightGrams: Int?,
    val reps: Int?,
    val distanceMm: Int?,
    val durationSeconds: Int?,
) {
    fun toCurrent(): BackupSet =
        BackupSet(
            id = id,
            workoutMovementId = workoutMovementId,
            position = position,
            loggedAt = loggedAt,
            weightGrams = weightGrams,
            reps = reps,
            distanceMm = distanceMm,
            durationSeconds = durationSeconds,
            type = SetType.NORMAL,
        )
}

/** What the restore confirmation says the file holds. */
internal data class BackupCounts(
    val workouts: Int,
    val bodyWeightEntries: Int,
) {
    constructor(file: BackupFile) : this(file.workouts.size, file.bodyWeights.size)
}
