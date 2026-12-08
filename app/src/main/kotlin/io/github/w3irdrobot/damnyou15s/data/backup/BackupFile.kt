package io.github.w3irdrobot.damnyou15s.data.backup

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.serialization.Serializable

/** The value of [BackupFile.format]; a file without it is not one of ours. */
internal const val BACKUP_FORMAT = "damnyou15s"

/** The only version this build writes and reads. */
internal const val BACKUP_VERSION = 1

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
)

@Serializable
internal data class BackupBodyWeight(
    val id: Long,
    val measuredAt: Long,
    val weightGrams: Int,
)

/** What the restore confirmation says the file holds. */
internal data class BackupCounts(
    val workouts: Int,
    val bodyWeightEntries: Int,
) {
    constructor(file: BackupFile) : this(file.workouts.size, file.bodyWeights.size)
}
