package io.github.w3irdrobot.damnyou15s.ui.settings

import android.content.ContentResolver
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.backup.BackupCounts
import io.github.w3irdrobot.damnyou15s.data.backup.BackupFile
import io.github.w3irdrobot.damnyou15s.data.backup.BackupFormatException
import io.github.w3irdrobot.damnyou15s.data.backup.BackupRefusal
import io.github.w3irdrobot.damnyou15s.data.backup.BackupRepository
import io.github.w3irdrobot.damnyou15s.data.backup.decodeBackup
import io.github.w3irdrobot.damnyou15s.data.backup.encodeBackup
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.formatCounted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.CodingErrorAction
import java.time.Clock
import java.time.format.DateTimeFormatter

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** What the export/restore half of Settings is doing. */
internal sealed interface BackupState {
    data object Idle : BackupState

    data object Exporting : BackupState

    data object Reading : BackupState

    data class ConfirmRestore(
        val fileName: String,
        val counts: BackupCounts,
    ) : BackupState

    data object Restoring : BackupState

    /** A finished export or restore, or a refusal; [title] is the dialog's heading. */
    data class Notice(
        val title: String,
        val message: String,
    ) : BackupState
}

/**
 * The unit and rest choices, plus export and restore. Writes run in
 * [writeScope], which outlives the screen, so leaving Settings right after a
 * tap cannot cancel them.
 */
internal class SettingsViewModel constructor(
    private val unitSettings: UnitSettings,
    private val backupRepository: BackupRepository,
    private val files: ContentResolver,
    private val clock: Clock,
    private val writeScope: CoroutineScope,
) : ViewModel() {
    /** Null until the settings are read, so the choices never flash a default. */
    val units: StateFlow<DisplayUnits?> =
        unitSettings.units.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Null until the setting is read, so the row never flashes 2:00. */
    val defaultRestSeconds: StateFlow<Int?> =
        unitSettings.defaultRestSeconds.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            null,
        )

    private val backup = MutableStateFlow<BackupState>(BackupState.Idle)
    val backupState: StateFlow<BackupState> = backup.asStateFlow()

    private var pendingRestore: BackupFile? = null

    fun setWeightUnit(unit: WeightUnit) {
        writeScope.launch { unitSettings.setWeightUnit(unit) }
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        writeScope.launch { unitSettings.setDistanceUnit(unit) }
    }

    fun setDefaultRestSeconds(seconds: Int) {
        writeScope.launch { unitSettings.setDefaultRestSeconds(seconds) }
    }

    /** The name the system file picker suggests for a new export. */
    fun exportFileName(): String {
        val date = DateTimeFormatter.ISO_LOCAL_DATE.withZone(clock.zone).format(clock.instant())
        return "damnyou15s-$date.json"
    }

    fun exportTo(uri: Uri) {
        if (backup.value !is BackupState.Idle) return
        backup.value = BackupState.Exporting
        writeScope.launch {
            backup.value =
                try {
                    val file = backupRepository.export()
                    val bytes = encodeBackup(file).toByteArray(Charsets.UTF_8)
                    withContext(Dispatchers.IO) {
                        val output = files.openOutputStream(uri, "wt") ?: throw IOException("No document stream")
                        output.use { it.write(bytes) }
                    }
                    val name = displayName(uri)
                    BackupState.Notice("Export finished", "${summary(file)} Saved as $name.")
                } catch (error: IOException) {
                    Log.w(TAG, "could not write the export", error)
                    BackupState.Notice(
                        "Export couldn't be saved",
                        "The file couldn't be written. Nothing in the app was changed.",
                    )
                } catch (error: SecurityException) {
                    Log.w(TAG, "could not open the export destination", error)
                    BackupState.Notice(
                        "Export couldn't be saved",
                        "The file couldn't be written. Nothing in the app was changed.",
                    )
                }
        }
    }

    fun readBackup(uri: Uri) {
        if (backup.value !is BackupState.Idle) return
        backup.value = BackupState.Reading
        pendingRestore = null
        writeScope.launch {
            var name = "That file"
            backup.value =
                try {
                    name = displayName(uri)
                    val text = withContext(Dispatchers.IO) { readUtf8(uri) }
                    val file = decodeBackup(text)
                    pendingRestore = file
                    BackupState.ConfirmRestore(name, BackupCounts(file))
                } catch (error: BackupFormatException) {
                    Log.w(TAG, "refused $name: ${error.message}")
                    BackupState.Notice("That file couldn't be restored", refusalMessage(error))
                } catch (error: IOException) {
                    Log.w(TAG, "could not read $name", error)
                    BackupState.Notice("That file couldn't be restored", UNREADABLE_MESSAGE)
                } catch (error: SecurityException) {
                    Log.w(TAG, "could not open $name", error)
                    BackupState.Notice("That file couldn't be restored", UNREADABLE_MESSAGE)
                }
        }
    }

    fun confirmRestore() {
        val file = pendingRestore ?: return
        if (backup.value !is BackupState.ConfirmRestore) return
        backup.value = BackupState.Restoring
        writeScope.launch {
            backup.value =
                try {
                    backupRepository.restore(file)
                    pendingRestore = null
                    BackupState.Notice("Restore finished", "${summary(file)} Put back on this phone.")
                } catch (error: SQLiteException) {
                    Log.w(TAG, "could not restore the backup", error)
                    BackupState.Notice(RESTORE_FAILED, RESTORE_FAILED_MESSAGE)
                } catch (error: IllegalArgumentException) {
                    Log.w(TAG, "could not restore the backup", error)
                    BackupState.Notice(RESTORE_FAILED, RESTORE_FAILED_MESSAGE)
                } catch (error: IOException) {
                    Log.w(TAG, "could not restore the settings", error)
                    BackupState.Notice(RESTORE_FAILED, RESTORE_FAILED_MESSAGE)
                } catch (error: Exception) {
                    Log.w(TAG, "could not restore the backup", error)
                    BackupState.Notice(RESTORE_FAILED, RESTORE_FAILED_MESSAGE)
                }
        }
    }

    fun cancelRestore() {
        pendingRestore = null
        backup.value = BackupState.Idle
    }

    fun dismissNotice() {
        backup.value = BackupState.Idle
    }

    private fun readUtf8(uri: Uri): String {
        val input = files.openInputStream(uri) ?: throw IOException("No document stream")
        // Strict decoding: malformed bytes must not turn into replacement
        // characters inside a name and be stored as if they were the backup.
        val decoder =
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
        return InputStreamReader(input, decoder).use { it.readText() }
    }

    private fun displayName(uri: Uri): String {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME)
        val queried =
            files.query(uri, columns, null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            }
        return queried ?: uri.lastPathSegment ?: "That file"
    }

    private fun summary(file: BackupFile): String {
        val counts = BackupCounts(file)
        val workouts = formatCounted(counts.workouts, "workout")
        val bodyWeights = formatCounted(counts.bodyWeightEntries, "body weight entry", "body weight entries")
        return "It holds $workouts and $bodyWeights."
    }

    private fun refusalMessage(error: BackupFormatException): String =
        when (error.refusal) {
            BackupRefusal.NOT_A_BACKUP -> {
                "It isn't a Damn You, 15s backup. Nothing was changed."
            }

            BackupRefusal.UNSUPPORTED_VERSION -> {
                "It was written by a different version of the app. Nothing was changed."
            }

            BackupRefusal.MALFORMED -> {
                "It's damaged or incomplete. Nothing was changed."
            }
        }

    private companion object {
        const val TAG = "Backup"
        const val UNREADABLE_MESSAGE = "The file couldn't be opened. Nothing was changed."
        const val RESTORE_FAILED = "Restore failed"
        const val RESTORE_FAILED_MESSAGE = "The backup couldn't be restored. Nothing was changed."
    }
}

/** The restore dialog's sentence, which names body weight too (D-026). */
internal fun restoreConfirmationText(
    fileName: String,
    counts: BackupCounts,
): String {
    val workouts = formatCounted(counts.workouts, "workout")
    val bodyWeights = formatCounted(counts.bodyWeightEntries, "body weight entry", "body weight entries")
    return "$fileName holds $workouts and $bodyWeights. " +
        "Restoring replaces all workouts, movements, body weight and settings on this phone " +
        "with what is in the file."
}
