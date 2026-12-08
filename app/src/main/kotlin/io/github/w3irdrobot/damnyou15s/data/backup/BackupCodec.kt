package io.github.w3irdrobot.damnyou15s.data.backup

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.DateTimeException
import java.time.Instant

/** Why a file was refused, so the screen can say something true about it. */
internal enum class BackupRefusal {
    NOT_A_BACKUP,
    UNSUPPORTED_VERSION,
    MALFORMED,
}

internal class BackupFormatException(
    val refusal: BackupRefusal,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Strict JSON: every field the format defines must be there, no unknown ones
 * are waved through, and nulls are written out. A file that is cut short or
 * edited into something else is refused before the database is touched.
 */
internal val backupJson =
    Json {
        prettyPrint = true
        explicitNulls = true
        encodeDefaults = true
        ignoreUnknownKeys = false
        isLenient = false
    }

internal fun encodeBackup(backup: BackupFile): String = backupJson.encodeToString(BackupFile.serializer(), backup)

/**
 * Reads [text] as a backup and checks every row and reference. Nothing is
 * written here; the caller can show the counts and ask before [BackupRepository.restore].
 */
internal fun decodeBackup(text: String): BackupFile {
    val root = parse(text)
    val format = root["format"]?.jsonPrimitive?.contentOrNull
    if (format != BACKUP_FORMAT) {
        throw BackupFormatException(BackupRefusal.NOT_A_BACKUP, "Not a $BACKUP_FORMAT file")
    }
    val version = root["version"]?.jsonPrimitive?.intOrNull
    if (version == null) {
        throw BackupFormatException(BackupRefusal.MALFORMED, "Missing format version")
    }
    if (version != BACKUP_VERSION) {
        throw BackupFormatException(
            BackupRefusal.UNSUPPORTED_VERSION,
            "Format version $version is not $BACKUP_VERSION",
        )
    }
    val backup =
        try {
            backupJson.decodeFromJsonElement(BackupFile.serializer(), root)
        } catch (error: SerializationException) {
            throw BackupFormatException(BackupRefusal.MALFORMED, "Unreadable backup", error)
        } catch (error: IllegalArgumentException) {
            throw BackupFormatException(BackupRefusal.MALFORMED, "Unreadable backup", error)
        }
    validateBackup(backup)
    return backup
}

private fun parse(text: String): JsonObject {
    val element =
        try {
            backupJson.parseToJsonElement(text)
        } catch (error: SerializationException) {
            throw BackupFormatException(BackupRefusal.MALFORMED, "Not readable JSON", error)
        } catch (error: IllegalArgumentException) {
            throw BackupFormatException(BackupRefusal.MALFORMED, "Not readable JSON", error)
        }
    return element as? JsonObject
        ?: throw BackupFormatException(BackupRefusal.MALFORMED, "The backup is not a JSON object")
}

/** Checks the rules a restore depends on, all before anything is written. */
internal fun validateBackup(backup: BackupFile) {
    requireValid(backup.format == BACKUP_FORMAT) { "Wrong format marker" }
    requireValid(backup.version == BACKUP_VERSION) { "Wrong format version" }
    requireValid(isEpochMilli(backup.exportedAt)) { "Export time is out of range" }
    validateSettings(backup.settings)

    val movementIds = mutableSetOf<Long>()
    val builtinIds = mutableSetOf<String>()
    for (movement in backup.movements) {
        requireValid(movement.id > 0) { "Movement id must be positive" }
        requireValid(movementIds.add(movement.id)) { "Two movements have id ${movement.id}" }
        requireValid(movement.name.isNotBlank()) { "Movement ${movement.id} has no name" }
        if (movement.isCustom) {
            requireValid(movement.builtinId == null) { "Custom movement ${movement.id} has a builtinId" }
        } else {
            val builtinId = movement.builtinId
            if (builtinId == null) {
                throw BackupFormatException(
                    BackupRefusal.MALFORMED,
                    "Bundled movement ${movement.id} has no builtinId",
                )
            }
            requireValid(builtinIds.add(builtinId)) { "Two movements have builtinId $builtinId" }
        }
        when (movement.kind) {
            MovementKind.DISTANCE -> {
                requireValid(movement.distanceScale != null) { "Distance movement ${movement.id} has no scale" }
            }

            MovementKind.WEIGHT_REPS, MovementKind.TIME -> {
                requireValid(movement.distanceScale == null) { "Movement ${movement.id} has a distance scale" }
            }
        }
    }

    val workoutIds = mutableSetOf<Long>()
    var activeWorkouts = 0
    for (workout in backup.workouts) {
        requireValid(workout.id > 0) { "Workout id must be positive" }
        requireValid(workoutIds.add(workout.id)) { "Two workouts have id ${workout.id}" }
        requireValid(isEpochMilli(workout.startedAt)) { "Workout ${workout.id} start is out of range" }
        if (workout.endedAt == null) {
            activeWorkouts++
        } else {
            requireValid(isEpochMilli(workout.endedAt)) { "Workout ${workout.id} end is out of range" }
            requireValid(!Instant.ofEpochMilli(workout.endedAt).isBefore(Instant.ofEpochMilli(workout.startedAt))) {
                "Workout ${workout.id} ends before it starts"
            }
        }
    }
    requireValid(activeWorkouts <= 1) { "More than one workout has no end time" }

    val entryIds = mutableSetOf<Long>()
    val movementEntries = mutableSetOf<Pair<Long, Long>>()
    for (entry in backup.workoutMovements) {
        requireValid(entry.id > 0) { "Workout movement id must be positive" }
        requireValid(entryIds.add(entry.id)) { "Two workout movements have id ${entry.id}" }
        requireValid(entry.workoutId in workoutIds) { "Workout movement ${entry.id} names a missing workout" }
        requireValid(entry.movementId in movementIds) { "Workout movement ${entry.id} names a missing movement" }
        requireValid(entry.position >= 1) { "Workout movement ${entry.id} has position ${entry.position}" }
        requireValid(movementEntries.add(entry.workoutId to entry.movementId)) {
            "Workout ${entry.workoutId} holds movement ${entry.movementId} twice"
        }
    }

    val setIds = mutableSetOf<Long>()
    for (set in backup.sets) {
        requireValid(set.id > 0) { "Set id must be positive" }
        requireValid(setIds.add(set.id)) { "Two sets have id ${set.id}" }
        requireValid(set.workoutMovementId in entryIds) { "Set ${set.id} names a missing workout movement" }
        requireValid(set.position >= 1) { "Set ${set.id} has position ${set.position}" }
        requireValid(isEpochMilli(set.loggedAt)) { "Set ${set.id} time is out of range" }
        requireValid(set.weightGrams == null || set.weightGrams >= 0) { "Set ${set.id} has negative weight" }
        requireValid(set.reps == null || set.reps >= 0) { "Set ${set.id} has negative reps" }
        requireValid(set.distanceMm == null || set.distanceMm >= 0) { "Set ${set.id} has negative distance" }
        requireValid(set.durationSeconds == null || set.durationSeconds >= 0) {
            "Set ${set.id} has negative duration"
        }
    }

    val bodyWeightIds = mutableSetOf<Long>()
    for (entry in backup.bodyWeights) {
        requireValid(entry.id > 0) { "Body weight id must be positive" }
        requireValid(bodyWeightIds.add(entry.id)) { "Two body weight entries have id ${entry.id}" }
        requireValid(isEpochMilli(entry.measuredAt)) { "Body weight ${entry.id} time is out of range" }
        requireValid(entry.weightGrams > 0) { "Body weight ${entry.id} is not positive" }
    }
}

private fun validateSettings(settings: BackupSettings) {
    // The enum types are checked by the JSON decoder itself.
    requireValid(settings.distanceUnit == DistanceUnit.MI || settings.distanceUnit == DistanceUnit.KM) {
        "The distance setting is mi or km"
    }
    requireValid(settings.defaultRestSeconds in UnitSettings.VALID_REST_SECONDS) {
        "Default rest is out of range"
    }
}

private fun isEpochMilli(value: Long): Boolean =
    try {
        Instant.ofEpochMilli(value)
        true
    } catch (_: DateTimeException) {
        false
    }

private inline fun requireValid(
    condition: Boolean,
    message: () -> String,
) {
    if (!condition) {
        throw BackupFormatException(BackupRefusal.MALFORMED, message())
    }
}
