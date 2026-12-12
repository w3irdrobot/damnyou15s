package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.BackButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.MarksRowChanges
import io.github.w3irdrobot.damnyou15s.ui.components.MovementCard
import io.github.w3irdrobot.damnyou15s.ui.components.MovementMenu
import io.github.w3irdrobot.damnyou15s.ui.components.MovementSummary
import io.github.w3irdrobot.damnyou15s.ui.components.RestTimerBar
import io.github.w3irdrobot.damnyou15s.ui.components.SupersetBlock
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeRevealProvider
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeSetRow
import io.github.w3irdrobot.damnyou15s.ui.components.UndoSnackbarHost
import io.github.w3irdrobot.damnyou15s.ui.components.movementBlocks
import io.github.w3irdrobot.damnyou15s.ui.sheets.EditSetSheet
import io.github.w3irdrobot.damnyou15s.ui.sheets.NoteSheet
import io.github.w3irdrobot.damnyou15s.ui.sheets.NoteTarget
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import kotlinx.coroutines.flow.StateFlow

private val TOP_BAR_HEIGHT = 64.dp
private val CLOCK_GAP = 10.dp

// Frame Co5BqqvqPe: the 56 dp Start button centered on the Time field's 72 dp box.
private val START_BOTTOM_PADDING = 8.dp

// The empty state sits above center, as drawn.
private val EMPTY_STATE_BOTTOM_PADDING = 160.dp

@Composable
fun ActiveWorkoutScreen(
    viewModel: ActiveWorkoutViewModel,
    pickedMovement: StateFlow<Long?>,
    onPickedMovementHandled: () -> Unit,
    onBack: () -> Unit,
    onAddMovement: (workoutId: Long) -> Unit,
    onAddSupersetMovement: (workoutId: Long, anchorId: Long) -> Unit,
    onFinished: (workoutId: Long) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val picked by pickedMovement.collectAsStateWithLifecycle()
    var isStopDialogOpen by rememberSaveable { mutableStateOf(false) }
    var editingSet by remember { mutableStateOf<EditTarget?>(null) }
    var noteTarget by remember { mutableStateOf<NoteTarget?>(null) }

    // A set logged as a record arrives with its tag popping (D-018). Once the
    // next frame has run, buzz once and tell the view model, so the pop is
    // never shown twice.
    val haptics = LocalHapticFeedback.current
    val poppingSetId = (uiState as? ActiveWorkoutUiState.Active)?.poppingSetId
    LaunchedEffect(poppingSetId) {
        if (poppingSetId != null) {
            withFrameNanos { }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.popShown(poppingSetId)
        }
    }

    LaunchedEffect(picked) {
        val pickedId = picked ?: return@LaunchedEffect
        viewModel.openMovement(pickedId)
        onPickedMovementHandled()
    }

    SwipeRevealProvider {
        when (val state = uiState) {
            ActiveWorkoutUiState.Loading -> {
                // Nothing to draw until the database answers.
            }

            ActiveWorkoutUiState.NoActiveWorkout -> {
                LaunchedEffect(Unit) { onBack() }
            }

            is ActiveWorkoutUiState.Active -> {
                BackHandler(onBack = onBack)
                val density = LocalDensity.current
                val isKeypadOpen = WindowInsets.ime.getBottom(density) > 0
                val visibleRest = state.rest?.takeUnless { isKeypadOpen }
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .imePadding(),
                ) {
                    WorkoutTopBar(
                        elapsed = state.elapsed,
                        since = state.since,
                        hasNote = state.note != null,
                        onBack = onBack,
                        onOpenNote = {
                            noteTarget = NoteTarget.WorkoutNote(state.note.orEmpty())
                        },
                        onStop = { isStopDialogOpen = true },
                    )
                    // The rest bar pads itself for the navigation bar, so the
                    // content above it, the Undo snackbar included, doesn't.
                    val contentInsets =
                        if (visibleRest == null) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier.consumeWindowInsets(WindowInsets.navigationBars)
                        }
                    Box(
                        Modifier
                            .weight(1f)
                            .then(contentInsets),
                    ) {
                        if (state.movements.isEmpty()) {
                            EmptyWorkout(onAddMovement = { onAddMovement(state.workoutId) })
                        } else {
                            WorkoutLog(
                                state = state,
                                viewModel = viewModel,
                                editingSetId = editingSet?.set?.id,
                                onEditSet = { movement, set -> editingSet = EditTarget(movement, set) },
                                onDeleteSet = viewModel::deleteSet,
                                onAddNote = { movement ->
                                    noteTarget =
                                        NoteTarget.MovementNote(
                                            movement.workoutMovementId,
                                            movement.name,
                                            movement.note.orEmpty(),
                                        )
                                },
                                onRemoveMovement = viewModel::removeMovement,
                                onAddSupersetMovement = { movement ->
                                    onAddSupersetMovement(state.workoutId, movement.workoutMovementId)
                                },
                                onRemoveFromSuperset = { movement ->
                                    viewModel.removeFromSuperset(movement.workoutMovementId)
                                },
                                onAddMovement = { onAddMovement(state.workoutId) },
                            )
                        }
                        // Above the rest bar, as drawn.
                        UndoSnackbarHost(viewModel.undo)
                    }
                    if (visibleRest != null) {
                        RestTimerBar(
                            remaining = visibleRest.remaining,
                            remainingFraction = visibleRest.remainingFraction,
                            onMinus30 = viewModel::minus30,
                            onPlus30 = viewModel::plus30,
                            onSkip = viewModel::skipRest,
                        )
                    }
                }
                if (isStopDialogOpen) {
                    StopDialog(
                        summary = state.stopSummary,
                        onKeepGoing = { isStopDialogOpen = false },
                        onFinish = {
                            isStopDialogOpen = false
                            viewModel.finish(onFinished)
                        },
                    )
                }
            }
        }
    }

    editingSet?.let { target ->
        EditSetSheet(
            set = target.set,
            movementName = target.movement.name,
            kind = target.movement.kind,
            units = target.movement.units,
            onDismiss = { editingSet = null },
            onDelete = {
                viewModel.deleteSet(target.set)
                editingSet = null
            },
            onSave = { values, type ->
                viewModel.updateSet(target.set.id, values, type)
                editingSet = null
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
}

/** The set being edited; its movement gives the kind and units for the sheet. */
private data class EditTarget(
    val movement: MovementUi,
    val set: SetEntry,
)

/** The canvas's WorkoutTopBar: back, the running clock, the workout note, and Stop. */
@Composable
private fun WorkoutTopBar(
    elapsed: String,
    since: String,
    hasNote: Boolean,
    onBack: () -> Unit,
    onOpenNote: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(TOP_BAR_HEIGHT)
                .padding(start = Spacing.s1, end = Spacing.s4),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(CLOCK_GAP),
        ) {
            Text(elapsed, modifier = Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge)
            Text(
                text = since,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkMuted,
            )
        }
        IconButton(onClick = onOpenNote) {
            Icon(
                painter = painterResource(R.drawable.ic_note),
                contentDescription = if (hasNote) "Edit workout note" else "Add workout note",
                tint = if (hasNote) Palette.ink else Palette.inkMuted,
            )
        }
        AppButton(text = "Stop", onClick = onStop, tone = ButtonTone.Outlined, size = ButtonSize.Small)
    }
}

@Composable
private fun EmptyWorkout(onAddMovement: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(start = Spacing.s6, end = Spacing.s6, bottom = EMPTY_STATE_BOTTOM_PADDING),
        verticalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.CenterVertically),
    ) {
        Text("Nothing logged yet", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Pick a movement to start logging sets.",
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.inkMuted,
        )
        // The frame puts 24 dp under the text on top of the 8 dp gap.
        Spacer(Modifier.height(Spacing.s6 - Spacing.s2))
        AppButton(
            text = "Add movement",
            onClick = onAddMovement,
            modifier = Modifier.fillMaxWidth(),
            size = ButtonSize.Large,
            icon = R.drawable.ic_add,
        )
    }
}

@Composable
private fun WorkoutLog(
    state: ActiveWorkoutUiState.Active,
    viewModel: ActiveWorkoutViewModel,
    editingSetId: Long?,
    onEditSet: (MovementUi, SetEntry) -> Unit,
    onDeleteSet: (SetEntry) -> Unit,
    onAddNote: (MovementUi) -> Unit,
    onRemoveMovement: (MovementUi) -> Unit,
    onAddSupersetMovement: (MovementUi) -> Unit,
    onRemoveFromSuperset: (MovementUi) -> Unit,
    onAddMovement: () -> Unit,
) {
    // Opening another movement reflows the list as much as a row coming or going.
    MarksRowChanges(
        state.openMovementId to state.movements.map { it.workoutMovementId to it.sets.map { set -> set.id } },
    )
    // One card, open or collapsed; a superset draws its members' cards inside its block.
    val movementCard: @Composable (MovementUi) -> Unit = { movement ->
        val input = state.input
        val isSupersetMember = state.isSupersetMember(movement.workoutMovementId)
        val isOpen = movement.workoutMovementId == state.openMovementId
        if (isOpen && input != null) {
            OpenMovement(
                movement = movement,
                fields = viewModel.fields,
                input = input,
                hold = state.hold?.takeIf { it.workoutMovementId == movement.workoutMovementId },
                holdControls =
                    HoldControls(
                        onStart = viewModel::startHold,
                        onPause = viewModel::pauseHold,
                        onResume = viewModel::resumeHold,
                        onDone = viewModel::finishHoldEarly,
                        onSilence = viewModel::silenceHold,
                    ),
                editingSetId = editingSetId,
                poppingSetId = state.poppingSetId,
                onLogSet = viewModel::logSet,
                onLogDrop = viewModel::logDrop,
                onSwitchDistanceScale = viewModel::switchDistanceScale,
                onEditSet = onEditSet,
                onDeleteSet = onDeleteSet,
                onAddNote = onAddNote,
                onRemoveMovement = onRemoveMovement,
                onAddSupersetMovement = onAddSupersetMovement,
                onRemoveFromSuperset = onRemoveFromSuperset.takeIf { isSupersetMember },
            )
        } else {
            MovementSummary(
                name = movement.name,
                summary = movement.summary,
                count = movement.count,
                onClick = { viewModel.openMovement(movement.workoutMovementId) },
            )
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.s4, top = Spacing.s2, end = Spacing.s4, bottom = Spacing.s3),
        verticalArrangement = Arrangement.spacedBy(Spacing.s3),
    ) {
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
        item {
            AppButton(
                text = "Add movement",
                onClick = onAddMovement,
                modifier = Modifier.fillMaxWidth(),
                tone = ButtonTone.Text,
                icon = R.drawable.ic_add,
            )
        }
    }
}

/** What the timed set's countdown buttons do (D-036). */
private class HoldControls(
    val onStart: () -> Unit,
    val onPause: () -> Unit,
    val onResume: () -> Unit,
    val onDone: () -> Unit,
    val onSilence: () -> Unit,
)

@Composable
private fun OpenMovement(
    movement: MovementUi,
    fields: SetFields,
    input: SetInput,
    hold: HoldTimerUi?,
    holdControls: HoldControls,
    editingSetId: Long?,
    poppingSetId: Long?,
    onLogSet: () -> Unit,
    onLogDrop: () -> Unit,
    onSwitchDistanceScale: () -> Unit,
    onEditSet: (MovementUi, SetEntry) -> Unit,
    onDeleteSet: (SetEntry) -> Unit,
    onAddNote: (MovementUi) -> Unit,
    onRemoveMovement: (MovementUi) -> Unit,
    onAddSupersetMovement: (MovementUi) -> Unit,
    onRemoveFromSuperset: ((MovementUi) -> Unit)?,
) {
    val focusManager = LocalFocusManager.current
    val logButton = remember { BringIntoViewRequester() }
    val keypadHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    var focusedField by remember { mutableStateOf<TextFieldState?>(null) }
    val errors = listOf(input.weightError, input.repsError, input.distanceError, input.timeError)
    val hasErrorLine = errors.any { it != null }
    val setNumber = movement.sets.size + 1
    val logLabel = if (input.isDone) "Log set $setNumber as done" else "Log set $setNumber"
    // A drop is offered once there is a set to drop from, and only for weight × reps (D-037).
    val showsLogDrop = movement.kind == MovementKind.WEIGHT_REPS && movement.sets.isNotEmpty()

    // Keeps the Log button in view as the keypad opens (frame CLVgI3-NLv), as
    // an error line pushes it down, and as each logged set adds a row above it.
    // A long card scrolls to the button rather than to its top.
    LaunchedEffect(keypadHeight, focusedField, hasErrorLine, movement.sets.size) {
        // Let the newly focused text field start its own relocation first.
        withFrameNanos { }
        logButton.bringIntoView()
    }

    MovementCard(
        name = movement.name,
        contentPadding =
            PaddingValues(
                start = Spacing.s2,
                top = Spacing.s2,
                end = Spacing.s2,
                bottom = if (showsLogDrop) Spacing.s2 else Spacing.s4,
            ),
        note = movement.note,
        trailing = {
            MovementMenu(
                noteLabel = if (movement.note == null) "Add note" else "Edit note",
                onAddNote = { onAddNote(movement) },
                onRemove = { onRemoveMovement(movement) },
                onAddSupersetMovement = { onAddSupersetMovement(movement) },
                onRemoveFromSuperset = onRemoveFromSuperset?.let { remove -> { remove(movement) } },
            )
        },
    ) {
        movement.lastTime?.let { LastTimeLine(it) }
        movement.sets.forEach { set ->
            key(set.id) {
                SwipeSetRow(
                    set = set,
                    kind = movement.kind,
                    units = movement.units,
                    selected = set.id == editingSetId,
                    isRecord = set.id in movement.records,
                    popRecord = set.id == poppingSetId,
                    onClick = { onEditSet(movement, set) },
                    onDelete = { onDeleteSet(set) },
                )
            }
        }
        val logAndCloseKeypad: (log: () -> Unit) -> Unit = { log ->
            // Logging closes the keypad; the fields keep the values for the next set.
            focusManager.clearFocus()
            log()
        }
        if (hold != null) {
            HoldTimerPanel(
                hold = hold,
                logLabel = logLabel,
                canLog = input.isLoggable,
                onPause = holdControls.onPause,
                onResume = holdControls.onResume,
                onDone = holdControls.onDone,
                onSilence = holdControls.onSilence,
                onLog = { logAndCloseKeypad(onLogSet) },
            )
        } else {
            Row(
                modifier =
                    Modifier.padding(
                        start = Spacing.s2,
                        top = Spacing.s4,
                        end = Spacing.s2,
                        bottom = Spacing.s3,
                    ),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
            ) {
                val onFocus = { field: TextFieldState -> focusedField = field }
                when (movement.kind) {
                    MovementKind.WEIGHT_REPS -> {
                        WeightRepsFields(fields, input, onFocus)
                    }

                    MovementKind.DISTANCE -> {
                        DistanceFields(fields, input, onFocus, onSwitchDistanceScale)
                    }

                    MovementKind.TIME -> {
                        TimeField(fields.time, input.timeError, onFocus)
                        // Frame Co5BqqvqPe: Start sits beside the field, centered on its box.
                        AppButton(
                            text = "Start",
                            onClick = {
                                focusManager.clearFocus()
                                holdControls.onStart()
                            },
                            modifier = Modifier.align(Alignment.Bottom).padding(bottom = START_BOTTOM_PADDING),
                            tone = ButtonTone.Tonal,
                            size = ButtonSize.Large,
                            enabled = input.holdSeconds?.let { it > 0 } == true,
                            icon = R.drawable.ic_play,
                        )
                    }
                }
            }
            AppButton(
                text = logLabel,
                onClick = { logAndCloseKeypad(onLogSet) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.s2)
                        .bringIntoViewRequester(logButton),
                size = ButtonSize.Large,
                enabled = input.isLoggable,
            )
            if (showsLogDrop) {
                AppButton(
                    text = "Log as drop",
                    onClick = { logAndCloseKeypad(onLogDrop) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.s2).padding(top = Spacing.s1),
                    tone = ButtonTone.Text,
                    enabled = input.isLoggable,
                )
            }
        }
    }
}

/** "Last time, Nov 24: 225 × 5 · 225 × 5 · 225 × 4", the sets in the brighter ink, as drawn. */
@Composable
private fun LastTimeLine(lastTime: LastTime) {
    val text =
        buildAnnotatedString {
            append("${lastTime.label} ")
            withStyle(SpanStyle(color = Palette.ink)) { append(lastTime.sets) }
        }
    Text(
        text = text,
        modifier = Modifier.padding(start = Spacing.s2, end = Spacing.s2, bottom = Spacing.s2),
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.inkMuted,
    )
}
