package io.github.w3irdrobot.damnyou15s.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.durationToDigits
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.mmToDistanceText
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksSheetLanding
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import io.github.w3irdrobot.damnyou15s.ui.workout.DistanceFields
import io.github.w3irdrobot.damnyou15s.ui.workout.Draft
import io.github.w3irdrobot.damnyou15s.ui.workout.SetFields
import io.github.w3irdrobot.damnyou15s.ui.workout.SetInput
import io.github.w3irdrobot.damnyou15s.ui.workout.TimeField
import io.github.w3irdrobot.damnyou15s.ui.workout.WeightRepsFields

/**
 * The edit sheet for one set, as drawn: the movement and set number as title,
 * the fields for the movement's kind filled with the set, Delete set on the
 * left and Save on the right. Deleting is immediate; the Undo snackbar takes
 * care of mistakes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSetSheet(
    set: SetEntry,
    movementName: String,
    kind: MovementKind,
    units: DisplayUnits,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (SetValues) -> Unit,
) {
    // The fields hold the set's current values; until the user edits a field its
    // stored value is kept verbatim, so the sheet never rounds what it saves.
    // An edit drops that link, even one that ends on the same text.
    val filled =
        remember(set.id) {
            mutableStateOf(FilledValues(weightGrams = set.weightGrams, distanceMm = set.distanceMm))
        }
    val fields =
        remember(set.id) {
            SetFields(
                onWeightEdited = { filled.value = filled.value.copy(weightGrams = null) },
                onDistanceEdited = { filled.value = filled.value.copy(distanceMm = null) },
            ).apply {
                weight.setTextAndPlaceCursorAtEnd(
                    set.weightGrams?.let { gramsToWeightText(it, units.weight) }.orEmpty(),
                )
                reps.setTextAndPlaceCursorAtEnd(set.reps?.toString().orEmpty())
                distance.setTextAndPlaceCursorAtEnd(
                    set.distanceMm?.let { mmToDistanceText(it, units.distance) }.orEmpty(),
                )
                time.setTextAndPlaceCursorAtEnd(set.durationSeconds?.let(::durationToDigits).orEmpty())
            }
        }
    val draft =
        Draft(
            workoutMovementId = set.workoutMovementId,
            kind = kind,
            units = units,
            filledWeightGrams = filled.value.weightGrams,
            filledDistanceMm = filled.value.distanceMm,
        )
    val input =
        SetInput(
            draft = draft,
            weight = fields.weight.text.toString(),
            reps = fields.reps.text.toString(),
            distance = fields.distance.text.toString(),
            time = fields.time.text.toString(),
        )
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val ignoreFocus: (TextFieldState) -> Unit = {}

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
                .padding(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s4),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            Text(
                text = "$movementName, set ${set.position}",
                modifier = Modifier.padding(start = Spacing.s1),
                style = MaterialTheme.typography.titleLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s2)) {
                when (kind) {
                    MovementKind.WEIGHT_REPS -> {
                        WeightRepsFields(fields, input, ignoreFocus)
                    }

                    MovementKind.DISTANCE -> {
                        DistanceFields(
                            fields,
                            input,
                            ignoreFocus,
                            onSwitchScale = null,
                        )
                    }

                    MovementKind.TIME -> {
                        TimeField(fields.time, input.timeError, ignoreFocus)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppButton(
                    text = "Delete set",
                    onClick = onDelete,
                    tone = ButtonTone.Danger,
                )
                Spacer(Modifier.weight(1f))
                AppButton(
                    text = "Save",
                    onClick = { input.values()?.let(onSave) },
                    enabled = input.isLoggable,
                )
            }
        }
    }
}

private data class FilledValues(
    val weightGrams: Int?,
    val distanceMm: Int?,
)
