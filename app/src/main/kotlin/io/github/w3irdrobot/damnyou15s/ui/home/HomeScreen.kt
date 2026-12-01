package io.github.w3irdrobot.damnyou15s.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The frames center Home's content a little above the middle.
private val CONTENT_BOTTOM_PADDING = 40.dp

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenWorkout: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        AppTopBar(title = "Damn You, 15s")
        when (val state = uiState) {
            HomeUiState.Loading -> {
                // Nothing to draw until the database answers.
            }

            is HomeUiState.Idle -> {
                HomeContent(spacing = Spacing.s4) {
                    AppButton(
                        text = "Start workout",
                        onClick = { viewModel.startWorkout(onStarted = onOpenWorkout) },
                        modifier = Modifier.fillMaxWidth(),
                        size = ButtonSize.Large,
                    )
                    if (state.lastWorkout != null) {
                        Text(
                            text = state.lastWorkout,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.inkMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            is HomeUiState.InProgress -> {
                HomeContent(spacing = Spacing.s1) {
                    Text("Workout in progress".uppercase(), style = CapsLabel, color = Palette.inkMuted)
                    Text(state.elapsed, style = MaterialTheme.typography.displayLarge)
                    Text(state.details, style = MaterialTheme.typography.bodyLarge, color = Palette.inkMuted)
                    // The frame puts 24 dp under the details on top of the 4 dp gap.
                    Spacer(Modifier.height(Spacing.s6 - Spacing.s1))
                    AppButton(
                        text = "Back to workout",
                        onClick = onOpenWorkout,
                        modifier = Modifier.fillMaxWidth(),
                        size = ButtonSize.Large,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.HomeContent(
    spacing: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = Spacing.s6, end = Spacing.s6, bottom = CONTENT_BOTTOM_PADDING),
        verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
        content = content,
    )
}
