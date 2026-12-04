package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The frame's rest bar: a 3 dp line over a 68 dp row inset 16 dp on the
// left and 8 dp on the right, REST on the clock's baseline 10 dp before it.
private val PROGRESS_HEIGHT = 3.dp
private val ROW_HEIGHT = 68.dp
private val LABEL_GAP = 10.dp

/**
 * The compact rest bar from frame NUQeDEufEq. The line is the fraction of the
 * rest still left; the caller removes the whole bar at zero and while the
 * keypad is open.
 */
@Composable
fun RestTimerBar(
    remaining: String,
    remainingFraction: Float,
    onMinus30: () -> Unit,
    onPlus30: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().background(Palette.surface)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(PROGRESS_HEIGHT)
                .background(Palette.surfaceHighest),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(remainingFraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(Palette.ink),
            )
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(ROW_HEIGHT)
                    .padding(start = Spacing.s4, end = Spacing.s2),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(LABEL_GAP)) {
                Text(
                    text = "REST",
                    modifier = Modifier.alignByBaseline(),
                    style = CapsLabel,
                    color = Palette.inkMuted,
                )
                Text(
                    text = remaining,
                    modifier = Modifier.alignByBaseline().semantics { contentDescription = "Rest remaining" },
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
            Spacer(Modifier.weight(1f))
            AppButton(
                text = "−30",
                onClick = onMinus30,
                tone = ButtonTone.Tonal,
                size = ButtonSize.Small,
            )
            AppButton(
                text = "+30",
                onClick = onPlus30,
                tone = ButtonTone.Tonal,
                size = ButtonSize.Small,
            )
            AppButton(
                text = "Skip",
                onClick = onSkip,
                tone = ButtonTone.Text,
                size = ButtonSize.Small,
            )
        }
    }
}
