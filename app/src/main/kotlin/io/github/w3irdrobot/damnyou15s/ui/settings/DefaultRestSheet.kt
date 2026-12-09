package io.github.w3irdrobot.damnyou15s.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.w3irdrobot.damnyou15s.format.Typed
import io.github.w3irdrobot.damnyou15s.format.durationToDigits
import io.github.w3irdrobot.damnyou15s.format.readRestDuration
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.DigitsAsClock
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksSheetLanding
import io.github.w3irdrobot.damnyou15s.ui.components.NumberField
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

/** The undrawn Settings sheet: one time-format NumberField, filled from the right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DefaultRestSheet(
    initialSeconds: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    val time = rememberTextFieldState(durationToDigits(initialSeconds))
    val typed = readRestDuration(time.text.toString())
    val seconds = (typed as? Typed.Value)?.value
    val problem = (typed as? Typed.Invalid)?.problem
    var actionTaken by remember { mutableStateOf(false) }
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties =
            ModalBottomSheetProperties(
                shouldDismissOnClickOutside = sheetState.currentValue == SheetValue.Expanded,
            ),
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s3),
            verticalArrangement = Arrangement.spacedBy(Spacing.s3),
        ) {
            Text("Default rest", style = MaterialTheme.typography.titleLarge)
            NumberField(
                label = "Time",
                state = time,
                error = problem,
                outputTransformation = DigitsAsClock,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.End),
            ) {
                AppButton(
                    text = "Save",
                    onClick = {
                        if (!actionTaken && seconds != null) {
                            actionTaken = true
                            onSave(seconds)
                        }
                    },
                    enabled = seconds != null && !actionTaken,
                )
            }
        }
    }
}
