package io.github.w3irdrobot.damnyou15s.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import io.github.w3irdrobot.damnyou15s.data.backup.BackupCounts
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.ConfirmScrim
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val DIALOG_WIDTH = 312.dp
private val BODY_LINE_HEIGHT = 1.45.em

/** "Replace everything?" (frame 4jbKxip6Do). The copy names body weight (D-026). */
@Composable
fun RestoreConfirmDialog(
    fileName: String,
    workouts: Int,
    bodyWeightEntries: Int,
    onCancel: () -> Unit,
    onReplace: () -> Unit,
) {
    BackupDialogFrame(onDismiss = onCancel, dismissOnScrimTap = true) {
        Text(
            text = "Replace everything?",
            modifier = Modifier.padding(bottom = Spacing.s3),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = restoreConfirmationText(fileName, BackupCounts(workouts, bodyWeightEntries)),
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = BODY_LINE_HEIGHT),
            color = Palette.inkMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s6),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.End),
        ) {
            AppButton(text = "Cancel", onClick = onCancel, tone = ButtonTone.Text)
            AppButton(text = "Replace", onClick = onReplace, tone = ButtonTone.Danger)
        }
    }
}

/** A finished export or restore, or a refusal. */
@Composable
internal fun BackupNoticeDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
) {
    BackupDialogFrame(onDismiss = onDismiss, dismissOnScrimTap = true) {
        Text(
            text = title,
            modifier = Modifier.padding(bottom = Spacing.s3),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = BODY_LINE_HEIGHT),
            color = Palette.inkMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s6),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.End),
        ) {
            AppButton(text = "OK", onClick = onDismiss)
        }
    }
}

/** Shown while the file is read, written, or restored; Back cannot interrupt it. */
@Composable
internal fun BackupProgressDialog(text: String) {
    BackupDialogFrame(onDismiss = {}, dismissOnScrimTap = false) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(color = Palette.accent)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun BackupDialogFrame(
    onDismiss: () -> Unit,
    dismissOnScrimTap: Boolean,
    content: @Composable () -> Unit,
) {
    val properties =
        DialogProperties(
            dismissOnClickOutside = false,
            dismissOnBackPress = dismissOnScrimTap,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        )
    Dialog(onDismissRequest = onDismiss, properties = properties) {
        val dialogWindow = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect { dialogWindow.setDimAmount(0f) }
        ConfirmScrim(onScrimTap = onDismiss.takeIf { dismissOnScrimTap }) { BackupCard(content) }
    }
}

@Composable
private fun BackupCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.width(DIALOG_WIDTH),
        shape = RoundedCornerShape(Radius.xl),
        color = Palette.surfaceHigh,
        contentColor = Palette.ink,
    ) {
        Column(Modifier.padding(Spacing.s6)) {
            content()
        }
    }
}
