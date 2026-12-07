package io.github.w3irdrobot.damnyou15s.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.HistoryCard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksRowChanges
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeRevealProvider
import io.github.w3irdrobot.damnyou15s.ui.components.SwipeToDelete
import io.github.w3irdrobot.damnyou15s.ui.components.UndoSnackbarHost
import io.github.w3irdrobot.damnyou15s.ui.strengthlog.IMPORT_TITLE
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The first month's label tucks up under the app bar, as drawn.
private val FIRST_LABEL_TOP_PADDING = 8.dp
private val EMPTY_STATE_BOTTOM_PADDING = 48.dp

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenImport: () -> Unit,
    onOpenWorkout: (workoutId: Long) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SwipeRevealProvider {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            AppTopBar(title = "History")
            when (val state = uiState) {
                HistoryUiState.Loading -> {
                    // Nothing to draw until the database answers.
                }

                HistoryUiState.Empty -> {
                    EmptyHistory(onOpenImport)
                }

                is HistoryUiState.Workouts -> {
                    WorkoutList(state.months, onOpenWorkout, viewModel::deleteWorkout)
                }
            }
        }
        UndoSnackbarHost(viewModel.undo)
    }
}

@Composable
private fun EmptyHistory(onOpenImport: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(start = Spacing.s6, end = Spacing.s6, bottom = EMPTY_STATE_BOTTOM_PADDING),
        verticalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.CenterVertically),
    ) {
        Text("No workouts yet", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Finished workouts show up here. If you have a StrengthLog export, you can bring your old ones in.",
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.inkMuted,
        )
        AppButton(
            IMPORT_TITLE,
            onOpenImport,
            modifier = Modifier.padding(top = Spacing.s4),
            tone = ButtonTone.Outlined,
        )
    }
}

@Composable
private fun WorkoutList(
    months: List<HistoryMonth>,
    onOpenWorkout: (workoutId: Long) -> Unit,
    onDeleteWorkout: (workoutId: Long) -> Unit,
) {
    MarksRowChanges(months.map { month -> month.workouts.map { it.workoutId } })
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s4),
    ) {
        months.forEachIndexed { index, month ->
            item(key = month.label) {
                if (index == 0) {
                    SectionLabel(month.label, topPadding = FIRST_LABEL_TOP_PADDING)
                } else {
                    SectionLabel(month.label)
                }
            }
            items(month.workouts, key = { it.workoutId }) { workout ->
                SwipeToDelete(
                    shape = RoundedCornerShape(Radius.lg),
                    onDelete = { onDeleteWorkout(workout.workoutId) },
                    rowId = workout.workoutId,
                    modifier = Modifier.padding(bottom = Spacing.s2),
                ) {
                    HistoryCard(
                        date = workout.date,
                        duration = workout.duration,
                        movements = workout.movements,
                        sets = workout.sets,
                        prCount = workout.prCount,
                        onClick = { onOpenWorkout(workout.workoutId) },
                    )
                }
            }
        }
    }
}
