package io.github.w3irdrobot.damnyou15s.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksSheetLanding
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private const val MIN_LINES = 4
private const val MAX_LINES = 6

/** The note sheet, shared by movement notes and workout notes (frame dDYnifVdow). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteSheet(
    target: NoteTarget,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    // The cursor starts after an existing note, so typing adds to it.
    var text by remember(target) {
        mutableStateOf(TextFieldValue(target.initialText, selection = TextRange(target.initialText.length)))
    }
    val focusRequester = remember { FocusRequester() }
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
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            // The frame's title sits 4 dp in from the field.
            Text(
                target.title,
                modifier = Modifier.padding(start = Spacing.s1),
                style = MaterialTheme.typography.titleLarge,
            )
            TextField(
                value = text,
                onValueChange = { text = it },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                minLines = MIN_LINES,
                maxLines = MAX_LINES,
                placeholder = { Text("Add a note", color = Palette.inkFaint) },
                shape = RoundedCornerShape(topStart = Radius.md, topEnd = Radius.md),
                colors =
                    TextFieldDefaults.colors(
                        focusedContainerColor = Palette.surfaceHigh,
                        unfocusedContainerColor = Palette.surfaceHigh,
                        focusedIndicatorColor = Palette.accent,
                        unfocusedIndicatorColor = Palette.outlineStrong,
                        focusedTextColor = Palette.ink,
                        unfocusedTextColor = Palette.ink,
                        cursorColor = Palette.accent,
                    ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s3, Alignment.End),
            ) {
                AppButton(text = "Cancel", onClick = onDismiss, tone = ButtonTone.Text)
                AppButton(text = "Save", onClick = { onSave(text.text) })
            }
        }
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}
