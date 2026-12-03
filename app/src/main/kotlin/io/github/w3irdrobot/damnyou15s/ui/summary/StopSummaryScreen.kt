package io.github.w3irdrobot.damnyou15s.ui.summary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.MovementSummary
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.sheets.NoteSheet
import io.github.w3irdrobot.damnyou15s.ui.sheets.NoteTarget
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

@Composable
fun StopSummaryScreen(
    viewModel: StopSummaryViewModel,
    onDone: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showNoteSheet by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onDone)
    val state = uiState ?: return
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = Spacing.s4, top = Spacing.s6, end = Spacing.s4),
        ) {
            item {
                Column(Modifier.padding(horizontal = Spacing.s2)) {
                    Text(state.dateAndTimes, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
                    Text(state.duration, style = MaterialTheme.typography.displayLarge)
                    Text(state.counts, style = MaterialTheme.typography.bodyLarge, color = Palette.inkMuted)
                    state.note?.let { note ->
                        Text(
                            text = note,
                            modifier = Modifier.padding(top = Spacing.s2),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            item { SectionLabel("Movements") }
            items(state.movements) { movement ->
                MovementSummary(
                    name = movement.name,
                    summary = movement.summary,
                    count = movement.count,
                    modifier = Modifier.padding(bottom = Spacing.s2),
                )
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.s4, top = Spacing.s3, end = Spacing.s4, bottom = Spacing.s6),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
        ) {
            AppButton(
                text = if (state.note == null) "Add note" else "Edit note",
                onClick = { showNoteSheet = true },
                tone = ButtonTone.Outlined,
                size = ButtonSize.Large,
            )
            AppButton(
                text = "Done",
                onClick = onDone,
                modifier = Modifier.weight(1f),
                size = ButtonSize.Large,
            )
        }
    }
    if (showNoteSheet) {
        NoteSheet(
            target = NoteTarget.WorkoutNote(initialText = state.note.orEmpty()),
            onDismiss = { showNoteSheet = false },
            onSave = { text ->
                viewModel.setNote(text)
                showNoteSheet = false
            },
        )
    }
}
