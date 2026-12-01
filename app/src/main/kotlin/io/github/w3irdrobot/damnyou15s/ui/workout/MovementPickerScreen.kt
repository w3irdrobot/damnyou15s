package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val ROW_MIN_HEIGHT = 56.dp

/** A plain list of the starter movements; not drawn in the frames (D-026). */
@Composable
fun MovementPickerScreen(
    viewModel: MovementPickerViewModel,
    onBack: () -> Unit,
    onPicked: (workoutMovementId: Long) -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(title = "Add movement", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize()) {
            items(viewModel.movements) { name ->
                Text(
                    text = name,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.pick(name, onPicked) }
                            .heightIn(min = ROW_MIN_HEIGHT)
                            .padding(horizontal = Spacing.s6, vertical = Spacing.s4),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
