package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius

/**
 * A set row in a card that swipes left to reveal a Delete button (see
 * [SwipeToDelete]); tapping it opens the set editor. A set that is one of the
 * movement's records keeps its tint and PR pill while it swipes (D-018).
 */
@Composable
fun SwipeSetRow(
    set: SetEntry,
    kind: MovementKind,
    units: DisplayUnits,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    isRecord: Boolean = false,
    popRecord: Boolean = false,
) {
    val shape = RoundedCornerShape(Radius.md)
    SwipeToDelete(
        shape = shape,
        onDelete = onDelete,
        rowId = set.id,
        modifier = modifier,
        content = {
            SetRow(
                set = set,
                kind = kind,
                units = units,
                selected = selected,
                isRecord = isRecord,
                popRecord = popRecord,
                onClick = onClick,
                // Opaque, so only the part that has slid away shows the delete background.
                modifier = Modifier.background(Palette.surface, shape),
            )
        },
    )
}
