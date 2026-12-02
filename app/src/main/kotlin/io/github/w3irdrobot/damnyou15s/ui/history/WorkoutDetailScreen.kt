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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.MovementCard
import io.github.w3irdrobot.damnyou15s.ui.components.SetRow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

/** A finished workout, read-only. */
@Composable
fun WorkoutDetailScreen(
    viewModel: WorkoutDetailViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = uiState
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(title = state?.title.orEmpty(), onBack = onBack)
        if (state == null) {
            return@Column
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
                }
            }
            items(state.movements, key = { it.workoutMovementId }) { movement ->
                MovementCard(name = movement.name) {
                    movement.sets.forEach { set -> SetRow(set, movement.kind, movement.units) }
                }
            }
        }
    }
}
