package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The design's superset values (D-037): a 3 dp rail whose left edge is 10 dp
// left of the cards, from 2 dp below the label's top to the last card's
// bottom, and 4 dp between the cards. The frames (uieEspyywJ, NkuXj2X1uZ)
// put the first card 21.5 dp below the rail's top, which takes more room
// under the label than the design table's 4 dp; the frames are the spec.
private val RAIL_WIDTH = 3.dp
private val RAIL_OUTSET = 10.dp
private val RAIL_TOP_INSET = 2.dp
private val MEMBER_GAP = Spacing.s1
private val LABEL_GAP = 9.dp
private val SUPERSET_LABEL = CapsLabel.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em)

/**
 * A workout's movements as the screens lay them out: each [members] list is
 * one movement on its own, or the members of a superset.
 */
data class MovementBlock<T>(
    val members: List<T>,
    val isSuperset: Boolean,
)

/** Groups [movements] into blocks, given the [supersets] among them as index ranges. */
fun <T> movementBlocks(
    movements: List<T>,
    supersets: List<IntRange>,
): List<MovementBlock<T>> {
    val blocks = mutableListOf<MovementBlock<T>>()
    var index = 0
    while (index < movements.size) {
        val superset = supersets.firstOrNull { it.first == index }
        if (superset != null) {
            blocks += MovementBlock(movements.slice(superset), isSuperset = true)
            index = superset.last + 1
        } else {
            blocks += MovementBlock(listOf(movements[index]), isSuperset = false)
            index++
        }
    }
    return blocks
}

/** The "Superset" label and the rail down the left edge, around the members' cards (frame uieEspyywJ). */
@Composable
fun SupersetBlock(
    modifier: Modifier = Modifier,
    members: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier.drawBehind {
                val top = RAIL_TOP_INSET.toPx()
                val width = RAIL_WIDTH.toPx()
                drawRoundRect(
                    color = Palette.outlineStrong,
                    topLeft = Offset(x = -RAIL_OUTSET.toPx(), y = top),
                    size = Size(width = width, height = size.height - top),
                    cornerRadius = CornerRadius(width / 2),
                )
            },
        verticalArrangement = Arrangement.spacedBy(MEMBER_GAP),
    ) {
        Text(
            text = "SUPERSET",
            // The column's member gap already adds 4 dp under the label.
            modifier = Modifier.padding(start = Spacing.s2, end = Spacing.s2, bottom = LABEL_GAP - MEMBER_GAP),
            style = SUPERSET_LABEL,
            color = Palette.inkMuted,
        )
        members()
    }
}
