package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksSheetLanding
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val KIND_CHOICE_HEIGHT = 48.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMovementSheet(
    initialName: String,
    duplicate: Boolean,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    onCreate: (String, MovementKind) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var kind by rememberSaveable { mutableStateOf(MovementKind.WEIGHT_REPS) }
    val duplicateMessage: (@Composable () -> Unit)? =
        if (duplicate) {
            { Text("A movement with that name already exists.") }
        } else {
            null
        }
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
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s3),
            verticalArrangement = Arrangement.spacedBy(Spacing.s3),
        ) {
            Text("New movement", Modifier.padding(start = Spacing.s1), style = MaterialTheme.typography.titleLarge)
            TextField(
                value = name,
                onValueChange = {
                    name = it
                    onEdit()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                shape = RoundedCornerShape(topStart = Radius.md, topEnd = Radius.md),
                singleLine = true,
                isError = duplicate,
                supportingText = duplicateMessage,
                colors =
                    TextFieldDefaults.colors(
                        focusedContainerColor = Palette.surfaceHigh,
                        unfocusedContainerColor = Palette.surfaceHigh,
                        errorContainerColor = Palette.surfaceHigh,
                        unfocusedIndicatorColor = Palette.outlineStrong,
                    ),
            )
            KindChoice(kind, onChoice = { kind = it })
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.End),
            ) {
                AppButton("Cancel", onClick = onDismiss, tone = ButtonTone.Text)
                AppButton(
                    "Create and add",
                    onClick = { onCreate(name, kind) },
                    enabled = name.isNotBlank() && !duplicate,
                )
            }
        }
    }
}

@Composable
private fun KindChoice(
    selected: MovementKind,
    onChoice: (MovementKind) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s2)) {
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
                    label = {
                        val label =
                            when (kind) {
                                MovementKind.WEIGHT_REPS -> "Weight × reps"
                                MovementKind.DISTANCE -> "Distance"
                                MovementKind.TIME -> "Time"
                            }
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    },
                )
            }
        }
    }
}
