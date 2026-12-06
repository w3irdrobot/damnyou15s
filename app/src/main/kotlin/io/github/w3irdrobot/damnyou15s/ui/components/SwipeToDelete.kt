package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette

private val DELETE_ICON_SIZE = 22.dp
private val DELETE_TEXT_GAP = 6.dp
private val DELETE_EDGE_PADDING = 16.dp

/**
 * A row that swipes left to delete, as drawn: the delete affordance slides in
 * from the end edge on a danger-tinted background. Deleting is confirmed by the
 * caller via [onDelete], which the screen backs with an Undo snackbar instead
 * of a confirmation dialog. [content] should be opaque and share [shape], so
 * only the part of it that has slid away shows the background.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDelete(
    shape: Shape,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Deliberately not rememberSwipeToDismissBoxState: that state is saveable,
    // and a lazy list keeps its items' saved state by key. Undo puts a deleted
    // row back under the id it was deleted with, so a saved "dismissed" state
    // would come back with it and call onDelete a second time. A plain remember
    // gives every row that appears a fresh state.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState =
        remember(threshold) {
            SwipeToDismissBoxState(
                initialValue = SwipeToDismissBoxValue.Settled,
                positionalThreshold = threshold,
            )
        }
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.clip(shape),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        onDismiss = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
            }
        },
        backgroundContent = { SwipeDeleteBackground(shape) },
        content = { content() },
    )
}

@Composable
private fun SwipeDeleteBackground(shape: Shape) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Palette.dangerDim, shape)
                .padding(end = DELETE_EDGE_PADDING)
                // Behind the row until it is swiped away, so a screen reader must
                // not read it from, or find it in, every row.
                .clearAndSetSemantics {},
        contentAlignment = Alignment.CenterEnd,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DELETE_TEXT_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = null,
                tint = Palette.danger,
                modifier = Modifier.size(DELETE_ICON_SIZE),
            )
            Text("Delete", color = Palette.danger, style = MaterialTheme.typography.labelLarge)
        }
    }
}
