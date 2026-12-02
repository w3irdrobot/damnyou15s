package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette

private val CHOICE_HEIGHT = 48.dp
private val BORDER_WIDTH = 1.dp

/**
 * The canvas's SegmentedChoice: stock M3 segmented buttons drawn as one pill
 * with a filled selection and no check mark.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The canvas sets the choices at 14 sp medium, lighter than a button label.
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                // Each button carries the height; on the row they would stay 40 dp inside it.
                modifier = Modifier.height(CHOICE_HEIGHT),
                shape = SegmentedButtonDefaults.itemShape(index, options.size, RoundedCornerShape(percent = 50)),
                colors =
                    SegmentedButtonDefaults.colors(
                        activeContainerColor = Palette.surfaceHighest,
                        activeContentColor = Palette.ink,
                        activeBorderColor = Palette.outlineStrong,
                        inactiveContainerColor = Palette.ground,
                        inactiveContentColor = Palette.inkMuted,
                        inactiveBorderColor = Palette.outlineStrong,
                    ),
                border = BorderStroke(BORDER_WIDTH, Palette.outlineStrong),
                icon = {},
                label = { Text(label(option), style = labelStyle) },
            )
        }
    }
}
