package io.github.w3irdrobot.damnyou15s.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.movementCount
import io.github.w3irdrobot.damnyou15s.format.setCount
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.MarksRowChanges
import io.github.w3irdrobot.damnyou15s.ui.components.MovementCard
import io.github.w3irdrobot.damnyou15s.ui.components.MovementMenu
import io.github.w3irdrobot.damnyou15s.ui.components.SupersetBlock
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeRevealProvider
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeSetRow
import io.github.w3irdrobot.damnyou15s.ui.components.UndoSnackbarHost
import io.github.w3irdrobot.damnyou15s.ui.components.WorkoutMenu
import io.github.w3irdrobot.damnyou15s.ui.components.movementBlocks
import io.github.w3irdrobot.damnyou15s.ui.sheets.EditSetSheet
import io.github.w3irdrobot.damnyou15s.ui.sheets.NoteSheet
import io.github.w3irdrobot.damnyou15s.ui.sheets.NoteTarget
import io.github.w3irdrobot.damnyou15s.ui.sheets.TimeEditSheet
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

/** A finished workout, with the same edit and delete actions as the active workout (D-008). */
@Composable
fun WorkoutDetailScreen(
    viewModel: WorkoutDetailViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = uiState
    var editingSetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var noteTarget by remember { mutableStateOf<NoteTarget?>(null) }
    var editingTimes by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val editing = state?.findSet(editingSetId)

    SwipeRevealProvider {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            AppTopBar(
                title = state?.title.orEmpty(),
                onBack = onBack,
                actions = {
                    WorkoutMenu(
                        onEditTimes = { editingTimes = true },
                        onEditNote = {
                            noteTarget = NoteTarget.WorkoutNote(state?.note.orEmpty())
                        },
                        onDelete = { confirmingDelete = true },
                    )
                },
            )
            if (state == null) {
                return@Column
            }
            MarksRowChanges(state.movements.map { it.workoutMovementId to it.sets.map { set -> set.id } })
            // History has no picker, so a card offers Remove from superset but not Add superset movement.
            val movementCard: @Composable (DetailMovement) -> Unit = { movement ->
                MovementCard(
                    name = movement.name,
                    note = movement.note,
                    trailing = {
                        MovementMenu(
                            noteLabel = if (movement.note == null) "Add note" else "Edit note",
                            onAddNote = {
                                noteTarget =
                                    NoteTarget.MovementNote(
                                        movement.workoutMovementId,
                                        movement.name,
                                        movement.note.orEmpty(),
                                    )
                            },
                            onRemove = { viewModel.removeMovement(movement.workoutMovementId, movement.name) },
                            onRemoveFromSuperset =
                                if (state.isSupersetMember(movement.workoutMovementId)) {
                                    { viewModel.removeFromSuperset(movement.workoutMovementId) }
                                } else {
                                    null
                                },
                        )
                    },
                ) {
                    movement.sets.forEach { set ->
                        key(set.id) {
                            SwipeSetRow(
                                set = set,
                                kind = movement.kind,
                                units = movement.units,
                                isRecord = set.id in movement.records,
                                selected = set.id == editingSetId,
                                onClick = { editingSetId = set.id },
                                onDelete = { viewModel.deleteSet(set) },
                            )
                        }
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s4),
                verticalArrangement = Arrangement.spacedBy(Spacing.s3),
            ) {
                item {
                    Column(
                        modifier = Modifier.padding(start = Spacing.s2, end = Spacing.s2, bottom = Spacing.s1),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s1),
                    ) {
                        Text(state.times, style = MaterialTheme.typography.bodyLarge)
                        Text(state.counts, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
                        state.note?.let { note ->
                            Text(
                                text = note,
                                modifier = Modifier.padding(top = Spacing.s1),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
                // Keyed by the first card, so a card keeps its place as a superset forms after it.
                items(
                    movementBlocks(state.movements, state.supersets),
                    key = { it.members.first().workoutMovementId },
                ) { block ->
                    if (block.isSuperset) {
                        SupersetBlock {
                            block.members.forEach { movement ->
                                key(movement.workoutMovementId) { movementCard(movement) }
                            }
                        }
                    } else {
                        movementCard(block.members.single())
                    }
                }
            }
        }
        UndoSnackbarHost(viewModel.undo)
    }

    editing?.let { (movement, set) ->
        EditSetSheet(
            set = set,
            movementName = movement.name,
            kind = movement.kind,
            units = movement.units,
            onDismiss = { editingSetId = null },
            onDelete = {
                viewModel.deleteSet(set)
                editingSetId = null
            },
            onSave = { values, type ->
                viewModel.updateSet(set.id, values, type)
                editingSetId = null
            },
        )
    }
    noteTarget?.let { target ->
        NoteSheet(
            target = target,
            onDismiss = { noteTarget = null },
            onSave = { text ->
                when (target) {
                    is NoteTarget.WorkoutNote -> viewModel.setWorkoutNote(text)
                    is NoteTarget.MovementNote -> viewModel.setMovementNote(target.workoutMovementId, text)
                }
                noteTarget = null
            },
        )
    }
    if (editingTimes && state != null) {
        TimeEditSheet(
            startedAt = state.startedAt,
            endedAt = state.endedAt,
            now = viewModel.now(),
            zone = viewModel.zone,
            onDismiss = { editingTimes = false },
            onSave = { start, end ->
                viewModel.updateTimes(start, end)
                editingTimes = false
            },
        )
    }
    if (confirmingDelete && state != null) {
        DeleteWorkoutDialog(
            summary = deleteSummary(state),
            onCancel = { confirmingDelete = false },
            onDelete = {
                confirmingDelete = false
                viewModel.deleteWorkout(onDone = onBack)
            },
        )
    }
}

/** The set being edited and its movement, found by id; null when the sheet is closed or the set is gone. */
private fun WorkoutDetailUiState.findSet(setId: Long?): Pair<DetailMovement, SetEntry>? {
    if (setId == null) {
        return null
    }
    for (movement in movements) {
        val set = movement.sets.firstOrNull { it.id == setId }
        if (set != null) {
            return movement to set
        }
    }
    return null
}

private fun deleteSummary(state: WorkoutDetailUiState): String {
    val sets = state.movements.sumOf { it.sets.size }
    return "${state.title}, with ${movementCount(state.movements.size)} and ${setCount(sets)}. " +
        "Any records it set go back to the earlier best. This can't be undone."
}
