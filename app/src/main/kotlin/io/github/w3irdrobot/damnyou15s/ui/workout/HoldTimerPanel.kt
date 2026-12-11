package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// Frames AC9VW3BUo4 and KjG623pjb9: a 4 dp bar under the clock, a 2 dp sand
// ring and a 32 dp bell while it rings, the bell 12 dp before the clock.
private val BAR_HEIGHT = 4.dp
private val RING_BORDER = 2.dp
private val BELL_SIZE = 32.dp
private val CLOCK_TOP_PADDING = 12.dp
private val CLOCK_BOTTOM_PADDING = 8.dp

/**
 * The timed set's countdown in place of the Time field (D-036): the time
 * left of its target with a draining bar, then Pause or Resume and Done
 * while it counts, or, once it rings, Silence and the Log button.
 */
@Composable
fun HoldTimerPanel(
    hold: HoldTimerUi,
    logLabel: String,
    canLog: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDone: () -> Unit,
    onSilence: () -> Unit,
    onLog: () -> Unit,
) {
    val isRinging = hold.phase == HoldPhase.RINGING
    Column(Modifier.padding(start = Spacing.s2, top = Spacing.s4, end = Spacing.s2, bottom = Spacing.s3)) {
        val accent = if (isRinging) Palette.pr else Palette.inkMuted
        Row(Modifier.fillMaxWidth().padding(bottom = Spacing.s1)) {
            val label =
                when (hold.phase) {
                    HoldPhase.RUNNING -> "Timer"
                    HoldPhase.PAUSED -> "Paused"
                    HoldPhase.RINGING, HoldPhase.STOPPED -> "Time's up"
                }
            val detail = if (isRinging) "${hold.target} held" else "of ${hold.target}"
            Text(label.uppercase(), Modifier.weight(1f), style = CapsLabel, color = accent)
            Text(detail.uppercase(), style = CapsLabel, color = accent)
        }
        Clock(hold, isRinging)
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.s2),
        verticalArrangement = Arrangement.spacedBy(Spacing.s2),
    ) {
        if (isRinging) {
            AppButton(
                text = "Silence",
                onClick = onSilence,
                modifier = Modifier.fillMaxWidth(),
                tone = ButtonTone.Tonal,
                size = ButtonSize.Large,
                icon = R.drawable.ic_bell_off,
            )
            AppButton(
                text = logLabel,
                onClick = onLog,
                modifier = Modifier.fillMaxWidth(),
                size = ButtonSize.Large,
                enabled = canLog,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s2)) {
                val isPaused = hold.phase == HoldPhase.PAUSED
                AppButton(
                    text = if (isPaused) "Resume" else "Pause",
                    onClick = if (isPaused) onResume else onPause,
                    modifier = Modifier.weight(1f),
                    tone = ButtonTone.Tonal,
                    size = ButtonSize.Large,
                    icon = if (isPaused) R.drawable.ic_play else R.drawable.ic_pause,
                )
                AppButton(
                    text = "Done",
                    onClick = onDone,
                    modifier = Modifier.weight(1f),
                    tone = ButtonTone.Outlined,
                    size = ButtonSize.Large,
                    icon = R.drawable.ic_check,
                )
            }
        }
    }
}

/** The big clock over its bar, in the field's box; sand and ringed while it rings. */
@Composable
private fun Clock(
    hold: HoldTimerUi,
    isRinging: Boolean,
) {
    val shape = RoundedCornerShape(topStart = Radius.md, topEnd = Radius.md)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isRinging) Palette.prDim else Palette.surfaceHigh)
            .then(if (isRinging) Modifier.border(RING_BORDER, Palette.pr, shape) else Modifier),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = CLOCK_TOP_PADDING, bottom = CLOCK_BOTTOM_PADDING)
                .semantics { contentDescription = "Time left ${hold.remaining}" },
            horizontalArrangement = Arrangement.spacedBy(Spacing.s3, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isRinging) {
                Icon(
                    painterResource(R.drawable.ic_bell),
                    contentDescription = null,
                    modifier = Modifier.size(BELL_SIZE),
                    tint = Palette.pr,
                )
            }
            Text(hold.remaining, style = MaterialTheme.typography.displayLarge, color = Palette.ink)
        }
        Bar(
            fraction = if (isRinging) 1f else hold.remainingFraction,
            track = Palette.surfaceHighest,
            fill = if (isRinging) Palette.pr else Palette.ink,
        )
    }
}

@Composable
private fun Bar(
    fraction: Float,
    track: Color,
    fill: Color,
) {
    Box(Modifier.fillMaxWidth().height(BAR_HEIGHT).background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(fill))
    }
}
