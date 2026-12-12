package io.github.w3irdrobot.damnyou15s.data.backup

import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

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
    val backup =
        when (version) {
            BACKUP_VERSION -> {
                decodeElement(BackupFile.serializer(), root)
            }

            BACKUP_VERSION_V1 -> {
                decodeElement(BackupFileV1.serializer(), root).toCurrent()
            }

            else -> {
                throw BackupFormatException(
                    BackupRefusal.UNSUPPORTED_VERSION,
                    "Format version $version is not supported",
                )
            }
        }
    validateBackup(backup)
    return backup
}

private fun <T> decodeElement(
    deserializer: DeserializationStrategy<T>,
    root: JsonObject,
): T =
    try {
        backupJson.decodeFromJsonElement(deserializer, root)
    } catch (error: SerializationException) {
        throw BackupFormatException(BackupRefusal.MALFORMED, "Unreadable backup", error)
    } catch (error: IllegalArgumentException) {
        throw BackupFormatException(BackupRefusal.MALFORMED, "Unreadable backup", error)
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

/**
 * Checks only what a restore needs in order to store the file: the envelope,
 * the settings, unique primary keys, the one unique index, and the foreign
 * keys. Everything else is stored exactly as the file has it.
 *
 * The app's own history is not limited to what today's screens would write.
 * Early versions stored movements with no `builtinId`, and a Stop with the
 * clock behind the workout's start stored an end before the start. Refusing
 * those rows would make a real backup impossible to restore, so semantic
 * rules about names, kinds, scales, positions, values, and workout bounds are
 * deliberately not checked here. Ids must be nonzero because Room writes 0
 * as NULL into an AUTOINCREMENT key, which would give the row a new id.
 */
internal fun validateBackup(backup: BackupFile) {
    requireValid(backup.format == BACKUP_FORMAT) { "Wrong format marker" }
    requireValid(backup.version == BACKUP_VERSION) { "Wrong format version" }
    validateSettings(backup.settings)

    val movementIds = mutableSetOf<Long>()
    val builtinIds = mutableSetOf<String>()
    for (movement in backup.movements) {
        requireValid(movement.id != 0L) { "Movement id 0 would be replaced by a generated id" }
        requireValid(movementIds.add(movement.id)) { "Two movements have id ${movement.id}" }
        // SQLite's unique index allows any number of nulls but only one of
        // each non-null builtinId.
        movement.builtinId?.let { builtinId ->
            requireValid(builtinIds.add(builtinId)) { "Two movements have builtinId $builtinId" }
        }
    }

    val workoutIds = mutableSetOf<Long>()
    for (workout in backup.workouts) {
        requireValid(workout.id != 0L) { "Workout id 0 would be replaced by a generated id" }
        requireValid(workoutIds.add(workout.id)) { "Two workouts have id ${workout.id}" }
    }

    val entryIds = mutableSetOf<Long>()
    for (entry in backup.workoutMovements) {
        requireValid(entry.id != 0L) { "Workout movement id 0 would be replaced by a generated id" }
        requireValid(entryIds.add(entry.id)) { "Two workout movements have id ${entry.id}" }
        requireValid(entry.workoutId in workoutIds) { "Workout movement ${entry.id} names a missing workout" }
        requireValid(entry.movementId in movementIds) { "Workout movement ${entry.id} names a missing movement" }
    }

    val setIds = mutableSetOf<Long>()
    for (set in backup.sets) {
        requireValid(set.id != 0L) { "Set id 0 would be replaced by a generated id" }
        requireValid(setIds.add(set.id)) { "Two sets have id ${set.id}" }
        requireValid(set.workoutMovementId in entryIds) { "Set ${set.id} names a missing workout movement" }
    }

    val bodyWeightIds = mutableSetOf<Long>()
    for (entry in backup.bodyWeights) {
        requireValid(entry.id != 0L) { "Body weight id 0 would be replaced by a generated id" }
        requireValid(bodyWeightIds.add(entry.id)) { "Two body weight entries have id ${entry.id}" }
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

private inline fun requireValid(
    condition: Boolean,
    message: () -> String,
) {
    if (!condition) {
        throw BackupFormatException(BackupRefusal.MALFORMED, message())
    }
}
