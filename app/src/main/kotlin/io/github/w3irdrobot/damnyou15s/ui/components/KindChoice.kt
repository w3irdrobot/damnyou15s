package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.format.movementKindLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The frames' selector (GtrMMGZ3Uu, _wFZaMT19P): a 46 dp row, its colored
// core 44 dp inside rounded corners.
private val KIND_CHOICE_HEIGHT = 46.dp

/**
 * The hint under the selector, the frame's sentence: the create sheet
 * (_wFZaMT19P) and a never-logged movement's page (GtrMMGZ3Uu) both draw it,
 * so the one string lives with the selector they share.
 */
internal const val KIND_CHANGE_HINT = "You can change this until the first set is logged."

/**
 * The canvas's kind selector: the LOGGED AS label over one segmented row of
 * the three movement kinds (D-003), as the create sheet and a movement's
 * empty page draw it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KindChoice(
    selected: MovementKind,
    onChoice: (MovementKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s2)) {
        Text(
            "LOGGED AS",
            Modifier.padding(start = Spacing.s1),
            style = CapsLabel,
            color = Palette.inkMuted,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val kinds = MovementKind.entries
            kinds.forEachIndexed { index, kind ->
                SegmentedButton(
                    selected = selected == kind,
                    onClick = { onChoice(kind) },
                    modifier = Modifier.heightIn(min = KIND_CHOICE_HEIGHT),
                    shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                    border = BorderStroke(1.dp, Palette.outlineStrong),
                    colors =
                        SegmentedButtonDefaults.colors(
                            activeContainerColor = Palette.surfaceHighest,
                            activeContentColor = Palette.ink,
                            inactiveContainerColor = Palette.surface,
                            inactiveContentColor = Palette.inkMuted,
                        ),
                    icon = {},
                    label = { Text(movementKindLabel(kind), style = MaterialTheme.typography.bodyMedium) },
                )
            }
        }
    }
}
