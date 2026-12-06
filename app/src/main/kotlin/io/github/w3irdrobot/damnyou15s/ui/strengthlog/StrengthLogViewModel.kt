package io.github.w3irdrobot.damnyou15s.ui.strengthlog

import android.content.ContentResolver
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.strengthlog.ImportPlan
import io.github.w3irdrobot.damnyou15s.data.strengthlog.ImportResult
import io.github.w3irdrobot.damnyou15s.data.strengthlog.StrengthLogFile
import io.github.w3irdrobot.damnyou15s.data.strengthlog.StrengthLogRepository
import io.github.w3irdrobot.damnyou15s.data.strengthlog.readStrengthLog
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStreamReader

internal sealed interface ImportScreenState {
    data object Intro : ImportScreenState

    data object Reading : ImportScreenState

    data class Preview(
        val name: String,
        val plan: ImportPlan,
    ) : ImportScreenState

    data class Importing(
        val plan: ImportPlan,
        val completed: Int = 0,
    ) : ImportScreenState

    data class Done(
        val plan: ImportPlan,
    ) : ImportScreenState

    data class Unreadable(
        val name: String,
        /** The parser's reason, with the row it refused; null when the file could not be opened. */
        val reason: String? = null,
    ) : ImportScreenState

    data object SaveFailed : ImportScreenState
}

internal class StrengthLogViewModel(
    private val repository: StrengthLogRepository,
    private val units: UnitSettings,
    private val files: ContentResolver,
) : ViewModel() {
    private val state = MutableStateFlow<ImportScreenState>(ImportScreenState.Intro)
    val uiState = state.asStateFlow()

    private var selected: StrengthLogFile? = null

    fun open(uri: Uri) {
        if (state.value is ImportScreenState.Importing || state.value == ImportScreenState.Reading) {
            return
        }
        state.value = ImportScreenState.Reading
        selected = null
        viewModelScope.launch {
            var name = "That file"
            try {
                val file =
                    withContext(Dispatchers.IO) {
                        name = displayName(uri)
                        val input = files.openInputStream(uri) ?: throw IOException("No document stream")
                        InputStreamReader(input, Charsets.UTF_8.newDecoder()).use(::readStrengthLog)
                    }
                val unit = units.units.first().weight
                val plan = repository.preview(file, unit)
                selected = file
                state.value = ImportScreenState.Preview(name, plan)
            } catch (error: IllegalArgumentException) {
                // A refused row says why and where, on screen and in logcat: nobody
                // else can run Alex's files, so this is the only report he can give.
                Log.w(TAG, "refused $name: ${error.message}")
                state.value = ImportScreenState.Unreadable(name, reason = error.message)
            } catch (error: IOException) {
                Log.w(TAG, "could not read $name", error)
                state.value = ImportScreenState.Unreadable(name)
            } catch (error: SecurityException) {
                Log.w(TAG, "could not open $name", error)
                state.value = ImportScreenState.Unreadable(name)
            } catch (error: ArithmeticException) {
                Log.w(TAG, "could not read $name", error)
                state.value = ImportScreenState.Unreadable(name)
            } catch (error: SQLiteException) {
                Log.w(TAG, "could not save $name", error)
                state.value = ImportScreenState.SaveFailed
            }
        }
    }

    fun selectUnit(unit: WeightUnit) {
        val preview = state.value as? ImportScreenState.Preview ?: return
        val plan = preview.plan as? ImportPlan.Workouts ?: return
        state.value = preview.copy(plan = plan.copy(unit = unit))
    }

    fun confirm() {
        val preview = state.value as? ImportScreenState.Preview ?: return
        val file = selected ?: return
        if (preview.plan.count == 0) {
            return
        }

        val importing = ImportScreenState.Importing(preview.plan)
        state.value = importing
        viewModelScope.launch {
            try {
                when (
                    val result =
                        repository.confirm(
                            file,
                            preview.plan,
                        ) { state.value = importing.copy(completed = it) }
                ) {
                    ImportResult.Finished -> {
                        selected = null
                        state.value = ImportScreenState.Done(preview.plan)
                    }

                    is ImportResult.UpdatedPreview -> {
                        state.value = preview.copy(plan = result.plan)
                    }
                }
            } catch (_: SQLiteException) {
                state.value = ImportScreenState.SaveFailed
            } catch (_: IllegalArgumentException) {
                state.value = ImportScreenState.SaveFailed
            }
        }
    }

    private fun displayName(uri: Uri): String {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME)
        return files.query(uri, columns, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        } ?: uri.lastPathSegment ?: "That file"
    }

    private companion object {
        const val TAG = "StrengthLogImport"
    }
}
