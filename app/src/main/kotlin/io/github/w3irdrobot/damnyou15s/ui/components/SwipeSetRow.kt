package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius

private val DELETE_ICON_SIZE = 22.dp
private val DELETE_TEXT_GAP = 6.dp

/**
 * A set row that swipes left to delete, as drawn: the delete affordance
 * slides in from the end edge on a danger-tinted background. Deleting is
 * confirmed by the caller via [onDelete]; there is no confirmation dialog.
 * Tapping the row opens the set editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeSetRow(
    set: SetEntry,
    kind: MovementKind,
    units: DisplayUnits,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.clip(RoundedCornerShape(Radius.md)),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        onDismiss = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
            }
        },
        backgroundContent = { SwipeDeleteBackground() },
    ) {
        SetRow(
            set = set,
            kind = kind,
            units = units,
            selected = selected,
            onClick = onClick,
            // Opaque, rounded to the row track so the foreground stays inside it while swiping.
            modifier = Modifier.background(Palette.surface, RoundedCornerShape(Radius.md)),
        )
    }
}

@Composable
private fun SwipeDeleteBackground() {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Palette.dangerDim, RoundedCornerShape(Radius.md))
                .padding(end = 16.dp),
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
