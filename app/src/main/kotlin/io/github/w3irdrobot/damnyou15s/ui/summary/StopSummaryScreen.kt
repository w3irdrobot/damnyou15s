package io.github.w3irdrobot.damnyou15s.ui.summary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.MovementSummary
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

@Composable
fun StopSummaryScreen(
    viewModel: StopSummaryViewModel,
    onDone: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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
        AppButton(
            text = "Done",
            onClick = onDone,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.s4, top = Spacing.s3, end = Spacing.s4, bottom = Spacing.s6),
            size = ButtonSize.Large,
        )
    }
}
