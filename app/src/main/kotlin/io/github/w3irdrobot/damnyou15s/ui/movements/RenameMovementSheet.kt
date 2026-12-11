package io.github.w3irdrobot.damnyou15s.ui.movements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksSheetLanding
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import io.github.w3irdrobot.damnyou15s.ui.workout.MovementNameField

/** Renames a movement the user created (D-036), laid out like the create sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenameMovementSheet(
    currentName: String,
    duplicate: Boolean,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(currentName) }
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.surface,
        contentColor = Palette.ink,
        scrimColor = Palette.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Palette.outlineStrong) },
    ) {
        MarksSheetLanding(sheetState)
        Column(
            Modifier
                .fillMaxWidth()
                .tapGuardedWindow(LocalTapGuard.current)
                .padding(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s3),
            verticalArrangement = Arrangement.spacedBy(Spacing.s3),
        ) {
            Text("Rename movement", Modifier.padding(start = Spacing.s1), style = MaterialTheme.typography.titleLarge)
            MovementNameField(
                name = name,
                duplicate = duplicate,
                onValueChange = {
                    name = it
                    onEdit()
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.End),
            ) {
                AppButton("Cancel", onClick = onDismiss, tone = ButtonTone.Text)
                AppButton("Save", onClick = { onSave(name) }, enabled = name.isNotBlank() && !duplicate)
            }
        }
    }
}
