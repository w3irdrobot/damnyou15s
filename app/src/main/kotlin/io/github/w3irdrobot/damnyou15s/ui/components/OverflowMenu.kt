package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.ui.theme.Barlow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val BUTTON_SIZE = 48.dp

/** The "⋮" button the frames draw beside a movement and in the detail's top bar. */
@Composable
private fun OverflowButton(
    label: String,
    expanded: Boolean,
    onExpanded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Bare glyph while closed; the frame draws a filled chip behind it while open.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides BUTTON_SIZE) {
        IconButton(
            onClick = onExpanded,
            modifier =
                modifier
                    .size(BUTTON_SIZE)
                    .let { if (expanded) it.clip(CircleShape).background(Palette.surfaceHigh) else it },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = label,
                tint = Palette.ink,
            )
        }
    }
}

// The frames draw both panels with 8 dp corners, 16 sp text, a 16 dp side
// inset, and 48 dp items inside the stock 8 dp top and bottom padding; the
// movement panel is 200 dp wide, the workout panel 220 dp. Each hangs from the
// bottom of its open chip, right-aligned with it, except that the workout
// panel keeps 8 dp from the screen edge, 4 dp in from its chip.
private val MENU_TEXT =
    TextStyle(
        fontFamily = Barlow,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    )
private val MENU_SHAPE = RoundedCornerShape(Radius.sm)
private val MOVEMENT_MENU_WIDTH = 200.dp
private val WORKOUT_MENU_WIDTH = 220.dp
private val WORKOUT_MENU_OFFSET = DpOffset(x = (-4).dp, y = 0.dp)

@Composable
private fun OverflowItem(
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val color = if (danger) Palette.danger else Palette.ink
    DropdownMenuItem(
        text = { Text(label, color = color, style = MENU_TEXT) },
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = Spacing.s4),
    )
}

/** The movement menu from the frames: Add/Edit note, and Remove movement in the danger color. */
@Composable
fun MovementMenu(
    noteLabel: String,
    onAddNote: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OverflowButton(label = "Movement actions", expanded = expanded, onExpanded = { expanded = true })
        OverflowMenu(expanded = expanded, onDismissRequest = { expanded = false }, width = MOVEMENT_MENU_WIDTH) {
            OverflowItem(
                label = noteLabel,
                onClick = {
                    expanded = false
                    onAddNote()
                },
            )
            OverflowItem(
                label = "Remove movement",
                danger = true,
                onClick = {
                    expanded = false
                    onRemove()
                },
            )
        }
    }
}

/** The movement page's menu for a movement the user created: Rename (D-036). */
@Composable
fun MovementPageMenu(
    onRename: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OverflowButton(label = "Movement actions", expanded = expanded, onExpanded = { expanded = true })
        OverflowMenu(expanded = expanded, onDismissRequest = { expanded = false }, width = MOVEMENT_MENU_WIDTH) {
            OverflowItem(
                label = "Rename",
                onClick = {
                    expanded = false
                    onRename()
                },
            )
        }
    }
}

/** The workout detail menu from the frames: edit times, edit note, delete the workout. */
@Composable
fun WorkoutMenu(
    onEditTimes: () -> Unit,
    onEditNote: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OverflowButton(label = "Workout actions", expanded = expanded, onExpanded = { expanded = true })
        OverflowMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            width = WORKOUT_MENU_WIDTH,
            offset = WORKOUT_MENU_OFFSET,
        ) {
            OverflowItem(
                label = "Edit start and end time",
                onClick = {
                    expanded = false
                    onEditTimes()
                },
            )
            OverflowItem(
                label = "Edit note",
                onClick = {
                    expanded = false
                    onEditNote()
                },
            )
            OverflowItem(
                label = "Delete workout",
                danger = true,
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun OverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    width: Dp,
    offset: DpOffset = DpOffset.Zero,
    items: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        containerColor = Palette.surfaceHighest,
        shape = MENU_SHAPE,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        content = { Column(Modifier.width(width).tapGuardedWindow(LocalTapGuard.current)) { items() } },
    )
}
