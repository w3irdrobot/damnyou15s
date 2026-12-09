package io.github.w3irdrobot.damnyou15s.ui.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.formatSetDuration
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.components.SegmentedChoice
import io.github.w3irdrobot.damnyou15s.ui.ifResumed
import io.github.w3irdrobot.damnyou15s.ui.strengthlog.IMPORT_TITLE
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The first label tucks up under the app bar, as drawn.
private val FIRST_LABEL_TOP_PADDING = 8.dp
private val LIST_ROW_HEIGHT = 52.dp
private val DISTANCE_SETTINGS = listOf(DistanceUnit.MI, DistanceUnit.KM)
private const val EXPORT_TITLE = "Export to a file"
private const val RESTORE_TITLE = "Restore from a file"
private const val DATA_EXPLANATION =
    "Everything stays on this phone. Export writes all of it to one JSON file you can keep anywhere."

/** The unit choices, default rest, export/restore, StrengthLog import, and version (frame RQ34pIKr8v). */
@Composable
internal fun SettingsScreen(
    viewModel: SettingsViewModel,
    version: String,
    onOpenImport: () -> Unit,
    onBack: () -> Unit,
) {
    val units by viewModel.units.collectAsStateWithLifecycle()
    val defaultRestSeconds by viewModel.defaultRestSeconds.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    var showDefaultRest by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val exportPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            pickerOpen = false
            if (uri != null) {
                viewModel.exportTo(uri)
            }
        }
    val restorePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            pickerOpen = false
            if (uri != null) {
                viewModel.readBackup(uri)
            }
        }
    val chooseExportFile = {
        lifecycle.ifResumed {
            if (!pickerOpen) {
                pickerOpen = true
                exportPicker.launch(viewModel.exportFileName())
            }
        }
    }
    val chooseRestoreFile = {
        lifecycle.ifResumed {
            if (!pickerOpen) {
                pickerOpen = true
                // Providers disagree about JSON's MIME type; the parser decides.
                restorePicker.launch(arrayOf("*/*"))
            }
        }
    }
    val busy =
        backupState is BackupState.Exporting ||
            backupState is BackupState.Reading ||
            backupState is BackupState.Restoring
    BackHandler(enabled = busy) {}
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(title = "Settings", onBack = onBack)
        val current = units ?: return@Column
        val restSeconds = defaultRestSeconds ?: return@Column
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.s4),
        ) {
            SectionLabel("Weight unit", topPadding = FIRST_LABEL_TOP_PADDING)
            SegmentedChoice(
                options = WeightUnit.entries,
                selected = current.weight,
                label = WeightUnit::label,
                onSelect = viewModel::setWeightUnit,
            )
            SectionLabel("Distance unit")
            SegmentedChoice(
                options = DISTANCE_SETTINGS,
                selected = current.distance,
                label = DistanceUnit::label,
                onSelect = viewModel::setDistanceUnit,
            )
            SectionLabel("Rest timer")
            ListRow(
                title = "Default rest",
                meta = formatSetDuration(restSeconds),
                onClick = { showDefaultRest = true },
            )
            SectionLabel("Your data")
            ListRow(title = IMPORT_TITLE, onClick = onOpenImport)
            ListRow(title = EXPORT_TITLE, onClick = chooseExportFile)
            ListRow(title = RESTORE_TITLE, onClick = chooseRestoreFile)
            Text(
                text = DATA_EXPLANATION,
                modifier = Modifier.padding(horizontal = Spacing.s2, vertical = Spacing.s2),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkMuted,
            )
            SectionLabel("About")
            ListRow(title = "Version", meta = version)
        }
        when (val state = backupState) {
            BackupState.Idle -> {
            }

            BackupState.Exporting -> {
                BackupProgressDialog("Writing the file…")
            }

            BackupState.Reading -> {
                BackupProgressDialog("Reading the file…")
            }

            is BackupState.ConfirmRestore -> {
                RestoreConfirmDialog(
                    fileName = state.fileName,
                    workouts = state.counts.workouts,
                    bodyWeightEntries = state.counts.bodyWeightEntries,
                    onCancel = viewModel::cancelRestore,
                    onReplace = viewModel::confirmRestore,
                )
            }

            BackupState.Restoring -> {
                BackupProgressDialog("Restoring…")
            }

            is BackupState.Notice -> {
                BackupNoticeDialog(
                    title = state.title,
                    message = state.message,
                    onDismiss = viewModel::dismissNotice,
                )
            }
        }
        if (showDefaultRest) {
            DefaultRestSheet(
                initialSeconds = restSeconds,
                onDismiss = { showDefaultRest = false },
                onSave = { seconds ->
                    viewModel.setDefaultRestSeconds(seconds)
                    showDefaultRest = false
                },
            )
        }
    }
}

/** The canvas's ListRow: a title with a quiet value at the end. */
@Composable
private fun ListRow(
    title: String,
    meta: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val rowModifier =
        Modifier
            .fillMaxWidth()
            .height(LIST_ROW_HEIGHT)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = Spacing.s2)
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        )
        if (meta != null) {
            Text(meta, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
        }
    }
}
