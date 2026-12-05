package io.github.w3irdrobot.damnyou15s.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.ConfirmScrim
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val DIALOG_WIDTH = 312.dp
private val BODY_LINE_HEIGHT = 1.45.em

/** "Delete this workout?" with Cancel and Delete, as drawn in frame i_tsWs7avN. */
@Composable
fun DeleteWorkoutDialog(
    summary: String,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    // The scrim covers the whole window and dismisses on a tap itself.
    val properties =
        DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        )
    Dialog(onDismissRequest = onCancel, properties = properties) {
        val dialogWindow = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect { dialogWindow.setDimAmount(0f) }

        ConfirmScrim(onScrimTap = onCancel) {
            DeleteWorkoutCard(summary = summary, onCancel = onCancel, onDelete = onDelete)
        }
    }
}

@Composable
private fun DeleteWorkoutCard(
    summary: String,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.width(DIALOG_WIDTH),
        shape = RoundedCornerShape(Radius.xl),
        color = Palette.surfaceHigh,
        contentColor = Palette.ink,
    ) {
        Column(Modifier.padding(Spacing.s6)) {
            Text(
                text = "Delete this workout?",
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
                AppButton(text = "Cancel", onClick = onCancel, tone = ButtonTone.Text)
                AppButton(text = "Delete", onClick = onDelete, tone = ButtonTone.Danger)
            }
        }
    }
}
