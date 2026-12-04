package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.BackButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.DigitsAsClock
import io.github.w3irdrobot.damnyou15s.ui.components.MovementCard
import io.github.w3irdrobot.damnyou15s.ui.components.MovementSummary
import io.github.w3irdrobot.damnyou15s.ui.components.NumberField
import io.github.w3irdrobot.damnyou15s.ui.components.RestTimerBar
import io.github.w3irdrobot.damnyou15s.ui.components.SetRow
import io.github.w3irdrobot.damnyou15s.ui.components.UnitAction
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import kotlinx.coroutines.flow.StateFlow

private val TOP_BAR_HEIGHT = 64.dp
private val CLOCK_GAP = 10.dp

// The empty state sits above center, as drawn.
private val EMPTY_STATE_BOTTOM_PADDING = 160.dp

@Composable
fun ActiveWorkoutScreen(
    viewModel: ActiveWorkoutViewModel,
    pickedMovement: StateFlow<Long?>,
    onPickedMovementHandled: () -> Unit,
    onBack: () -> Unit,
    onAddMovement: (workoutId: Long) -> Unit,
    onFinished: (workoutId: Long) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val picked by pickedMovement.collectAsStateWithLifecycle()
    var isStopDialogOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(picked) {
        val pickedId = picked ?: return@LaunchedEffect
        viewModel.openMovement(pickedId)
        onPickedMovementHandled()
    }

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
                    onBack = onBack,
                    onStop = { isStopDialogOpen = true },
                )
                val contentInsets =
                    if (visibleRest == null) {
                        Modifier.navigationBarsPadding()
                    } else {
                        Modifier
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
                            onAddMovement = { onAddMovement(state.workoutId) },
                        )
                    }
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

/** The canvas's WorkoutTopBar: back, the running clock, and Stop. */
@Composable
private fun WorkoutTopBar(
    elapsed: String,
    since: String,
    onBack: () -> Unit,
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
    onAddMovement: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.s4, top = Spacing.s2, end = Spacing.s4, bottom = Spacing.s3),
        verticalArrangement = Arrangement.spacedBy(Spacing.s3),
    ) {
        items(state.movements, key = { it.workoutMovementId }) { movement ->
            val input = state.input
            val isOpen = movement.workoutMovementId == state.openMovementId
            if (isOpen && input != null) {
                OpenMovement(
                    movement = movement,
                    fields = viewModel.fields,
                    input = input,
                    onLogSet = viewModel::logSet,
                    onSwitchDistanceScale = viewModel::switchDistanceScale,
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

@Composable
private fun OpenMovement(
    movement: MovementUi,
    fields: SetFields,
    input: SetInput,
    onLogSet: () -> Unit,
    onSwitchDistanceScale: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val logButton = remember { BringIntoViewRequester() }
    val keypadHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    var focusedField by remember { mutableStateOf<TextFieldState?>(null) }
    val errors = listOf(input.weightError, input.repsError, input.distanceError, input.timeError)
    val hasErrorLine = errors.any { it != null }
    val setNumber = movement.sets.size + 1
    val logLabel = if (input.isDone) "Log set $setNumber as done" else "Log set $setNumber"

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
        contentPadding = PaddingValues(start = Spacing.s2, top = Spacing.s2, end = Spacing.s2, bottom = Spacing.s4),
    ) {
        movement.lastTime?.let { LastTimeLine(it) }
        movement.sets.forEach { set -> SetRow(set, movement.kind, movement.units) }
        Row(
            modifier = Modifier.padding(start = Spacing.s2, top = Spacing.s4, end = Spacing.s2, bottom = Spacing.s3),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
        ) {
            val onFocus = { field: TextFieldState -> focusedField = field }
            when (movement.kind) {
                MovementKind.WEIGHT_REPS -> WeightRepsFields(fields, input, onFocus)
                MovementKind.DISTANCE -> DistanceFields(fields, input, onFocus, onSwitchDistanceScale)
                MovementKind.TIME -> TimeField(fields.time, input.timeError, onFocus)
            }
        }
        AppButton(
            text = logLabel,
            onClick = {
                // Logging closes the keypad; the fields keep the values for the next set.
                focusManager.clearFocus()
                onLogSet()
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.s2)
                    .bringIntoViewRequester(logButton),
            size = ButtonSize.Large,
            enabled = input.isLoggable,
        )
    }
}

@Composable
private fun RowScope.WeightRepsFields(
    fields: SetFields,
    input: SetInput,
    onFocus: (TextFieldState) -> Unit,
) {
    NumberField(
        label = "Weight",
        state = fields.weight,
        modifier = Modifier.weight(1f),
        unit = input.units.weight.label,
        keyboardType = KeyboardType.Decimal,
        error = input.weightError,
        onFocus = { onFocus(fields.weight) },
        inputTransformation = fields.weightInput,
    )
    NumberField(
        label = "Reps",
        state = fields.reps,
        modifier = Modifier.weight(1f),
        error = input.repsError,
        onFocus = { onFocus(fields.reps) },
    )
}

@Composable
private fun RowScope.DistanceFields(
    fields: SetFields,
    input: SetInput,
    onFocus: (TextFieldState) -> Unit,
    onSwitchScale: () -> Unit,
) {
    val unit = input.units.distance
    val isLongScale = unit.scale == DistanceScale.LONG
    val otherUnit = unit.atScale(if (isLongScale) DistanceScale.SHORT else DistanceScale.LONG)
    val switchScale =
        UnitAction(
            description = "Distance in ${unit.spokenName}",
            clickLabel = "Switch to ${otherUnit.spokenName}",
            onClick = onSwitchScale,
        )
    NumberField(
        label = "Distance",
        state = fields.distance,
        modifier = Modifier.weight(1f),
        unit = unit.label,
        // Feet and meters are whole numbers (D-025), so their keypad has no point.
        keyboardType = if (isLongScale) KeyboardType.Decimal else KeyboardType.Number,
        error = input.distanceError,
        onFocus = { onFocus(fields.distance) },
        inputTransformation = fields.distanceInput,
        unitAction = switchScale,
    )
    TimeField(fields.time, input.timeError, onFocus)
}

@Composable
private fun RowScope.TimeField(
    state: TextFieldState,
    error: String?,
    onFocus: (TextFieldState) -> Unit,
) {
    NumberField(
        label = "Time",
        state = state,
        modifier = Modifier.weight(1f),
        error = error,
        onFocus = { onFocus(state) },
        outputTransformation = DigitsAsClock,
    )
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
