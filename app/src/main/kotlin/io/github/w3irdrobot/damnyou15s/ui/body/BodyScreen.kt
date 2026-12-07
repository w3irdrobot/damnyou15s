package io.github.w3irdrobot.damnyou15s.ui.body

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.format.WEIGHT_AXIS_STEP
import io.github.w3irdrobot.damnyou15s.format.weightAxisText
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.AppSnackbarHost
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.LineChart
import io.github.w3irdrobot.damnyou15s.ui.components.MarksRowChanges
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeRevealProvider
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeToDelete
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

// The empty state sits slightly below center, as drawn.
private val EMPTY_STATE_BOTTOM_PADDING = 40.dp
private val ENTRY_ROW_MIN_HEIGHT = 52.dp

// An entry row and the delete background it slides away from share this corner.
private val ENTRY_SHAPE = RoundedCornerShape(Radius.md)

@Composable
fun BodyScreen(
    viewModel: BodyViewModel,
    zone: ZoneId,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    // Saved, so the sheet is still open after a rotation.
    var sheetTarget by rememberSaveable(stateSaver = SheetTargetSaver) { mutableStateOf<SheetTarget?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    OfferUndo(deleted, snackbarHostState, viewModel)

    SwipeRevealProvider {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            AppTopBar(title = "Body weight")
            when (val state = uiState) {
                BodyUiState.Loading -> {
                    // Nothing to draw until the database answers.
                }

                is BodyUiState.Empty -> {
                    EmptyState(onLog = { sheetTarget = SheetTarget.Add })
                }

                is BodyUiState.Content -> {
                    BodyContent(
                        state = state,
                        zone = zone,
                        onLog = { sheetTarget = SheetTarget.Add },
                        onEdit = { row -> sheetTarget = SheetTarget.Edit(row.id) },
                        onDelete = viewModel::delete,
                    )
                }
            }
        }
        AppSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }

    sheetTarget?.let { target ->
        EntrySheetFor(target, uiState, zone, viewModel, onClose = { sheetTarget = null })
    }
}

/** The entry sheet for [target], once the entry it edits is loaded. */
@Composable
private fun EntrySheetFor(
    target: SheetTarget,
    uiState: BodyUiState,
    zone: ZoneId,
    viewModel: BodyViewModel,
    onClose: () -> Unit,
) {
    // After a rotation the entries and the unit are still loading; wait for them.
    val loaded = uiState as? BodyUiState.Loaded ?: return
    val editing = (target as? SheetTarget.Edit)?.let { edit -> (loaded as? BodyUiState.Content)?.find(edit.id) }
    if (target is SheetTarget.Edit && editing == null) {
        // The entry is gone; close the sheet.
        LaunchedEffect(target) { onClose() }
        return
    }
    key(target) {
        BodyEntrySheet(
            initial = editing,
            unit = loaded.unit,
            zone = zone,
            currentTime = viewModel::now,
            onDismiss = onClose,
            onSave = { weightGrams, measuredAt ->
                if (editing == null) {
                    viewModel.add(weightGrams, measuredAt)
                } else {
                    viewModel.update(editing.id, weightGrams, measuredAt)
                }
                onClose()
            },
            onDelete =
                editing?.let { row ->
                    {
                        viewModel.delete(row)
                        onClose()
                    }
                },
        )
    }
}

private fun BodyUiState.Content.find(id: Long): BodyEntryRow? = entries.find { it.id == id }

/** What the entry sheet is open for. An entry is named by id, so the target survives a rotation. */
private sealed interface SheetTarget {
    data object Add : SheetTarget

    data class Edit(
        val id: Long,
    ) : SheetTarget
}

// Room numbers rows from 1, so 0 never names a stored entry.
private const val ADD_SHEET = 0L

private val SheetTargetSaver =
    Saver<SheetTarget?, Long>(
        save = { target ->
            when (target) {
                SheetTarget.Add -> ADD_SHEET
                is SheetTarget.Edit -> target.id
                null -> null
            }
        },
        restore = { saved -> if (saved == ADD_SHEET) SheetTarget.Add else SheetTarget.Edit(saved) },
    )

/**
 * Shows "Entry deleted" with Undo for each delete, for whatever is left of
 * its offer by the clock, so a return to the tab after it has passed shows
 * nothing. A new delete replaces the offer.
 */
@Composable
private fun OfferUndo(
    deleted: DeletedEntry?,
    hostState: SnackbarHostState,
    viewModel: BodyViewModel,
) {
    LaunchedEffect(deleted) {
        val offer = deleted ?: return@LaunchedEffect
        val result =
            withTimeoutOrNull(viewModel.undoTimeLeft(offer).toMillis()) {
                hostState.showSnackbar("Entry deleted", actionLabel = "Undo", duration = SnackbarDuration.Indefinite)
            }
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete() else viewModel.forgetDeleted(offer)
    }
}

@Composable
private fun EmptyState(onLog: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(start = Spacing.s6, end = Spacing.s6, bottom = EMPTY_STATE_BOTTOM_PADDING),
        verticalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.CenterVertically),
    ) {
        Text("No entries yet", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Log your weight and a chart builds up here.",
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.inkMuted,
        )
        AppButton(
            text = "Log weight",
            onClick = onLog,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s2),
            size = ButtonSize.Large,
        )
    }
}

@Composable
private fun BodyContent(
    state: BodyUiState.Content,
    zone: ZoneId,
    onLog: () -> Unit,
    onEdit: (BodyEntryRow) -> Unit,
    onDelete: (BodyEntryRow) -> Unit,
) {
    MarksRowChanges(state.entries.map { it.id })
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.s4, end = Spacing.s4, top = Spacing.s2, bottom = Spacing.s4),
    ) {
        item {
            ChartCard(state, zone)
        }
        item {
            AppButton(
                text = "Log weight",
                onClick = onLog,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.s3),
                size = ButtonSize.Large,
            )
        }
        item {
            SectionLabel("Entries")
        }
        items(state.entries, key = { it.id }) { entry ->
            SwipeToDelete(
                shape = ENTRY_SHAPE,
                onDelete = { onDelete(entry) },
                rowId = entry.id,
            ) {
                EntryRow(entry, onClick = { onEdit(entry) })
            }
        }
    }
}

@Composable
private fun ChartCard(
    state: BodyUiState.Content,
    zone: ZoneId,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.lg))
                .background(Palette.surface)
                .padding(start = Spacing.s5, top = Spacing.s5, end = Spacing.s5, bottom = Spacing.s4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.s4),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                state.latestDateLabel,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkMuted,
            )
            Row(modifier = Modifier.alignByBaseline(), verticalAlignment = Alignment.Bottom) {
                Text(
                    state.latestWeight,
                    modifier = Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Palette.ink,
                )
                Text(
                    " ${state.unit.label}",
                    modifier = Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Palette.inkMuted,
                )
            }
        }
        LineChart(
            points = state.chartPoints,
            axisLabel = ::weightAxisText,
            minStep = WEIGHT_AXIS_STEP,
            zone = zone,
        )
    }
}

@Composable
private fun EntryRow(
    entry: BodyEntryRow,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(ENTRY_SHAPE)
                // Opaque, so only the part that has slid away shows the delete background.
                .background(Palette.ground)
                .clickable(onClick = onClick)
                .heightIn(min = ENTRY_ROW_MIN_HEIGHT)
                .padding(horizontal = Spacing.s2),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(entry.dateLabel, style = MaterialTheme.typography.bodyLarge, color = Palette.ink)
        Text(entry.weightLabel, style = MaterialTheme.typography.bodyLarge, color = Palette.inkMuted)
    }
}
