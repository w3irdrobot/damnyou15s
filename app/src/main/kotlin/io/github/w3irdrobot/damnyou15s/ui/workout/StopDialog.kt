package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val DIALOG_WIDTH = 312.dp
private val BODY_LINE_HEIGHT = 1.45.em

/** "Finish workout?" with Keep going and Finish, as drawn in 44mVv0Hn71. */
@Composable
fun StopDialog(
    summary: String,
    onKeepGoing: () -> Unit,
    onFinish: () -> Unit,
) {
    // A full-screen dialog draws the canvas's scrim token itself, in place of
    // the platform's darker window dim.
    val properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    Dialog(onDismissRequest = onKeepGoing, properties = properties) {
        val dialogWindow = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect { dialogWindow.setDimAmount(0f) }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Palette.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onKeepGoing,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            StopDialogCard(summary = summary, onKeepGoing = onKeepGoing, onFinish = onFinish)
        }
    }
}

@Composable
private fun StopDialogCard(
    summary: String,
    onKeepGoing: () -> Unit,
    onFinish: () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .width(DIALOG_WIDTH)
                // The scrim behind dismisses on tap; taps on the card itself stop
                // here. The buttons inside take their own taps first.
                .pointerInput(Unit) { detectTapGestures() },
        shape = RoundedCornerShape(Radius.xl),
        color = Palette.surfaceHigh,
        contentColor = Palette.ink,
    ) {
        Column(Modifier.padding(Spacing.s6)) {
            Text(
                text = "Finish workout?",
                modifier = Modifier.padding(bottom = Spacing.s3),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = BODY_LINE_HEIGHT),
                color = Palette.inkMuted,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.s6),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.End),
            ) {
                AppButton(text = "Keep going", onClick = onKeepGoing, tone = ButtonTone.Text)
                AppButton(text = "Finish", onClick = onFinish)
            }
        }
    }
}
