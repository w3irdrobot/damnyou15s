package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.ui.components.DigitsAsClock
import io.github.w3irdrobot.damnyou15s.ui.components.NumberField
import io.github.w3irdrobot.damnyou15s.ui.components.UnitAction

/** The weight and reps fields for a weight × reps set, drawn as in the entry screens. */
@Composable
fun RowScope.WeightRepsFields(
    fields: SetFields,
    input: SetInput,
    onFocus: (TextFieldState) -> Unit,
) {
    NumberField(
        label = "Weight",
        state = fields.weight,
        modifier = Modifier.weight(1f),
        unit = input.units.weight.label,
        keyboardType = KeyboardType.Decimal,
        error = input.weightError,
        onFocus = { onFocus(fields.weight) },
        inputTransformation = fields.weightInput,
    )
    NumberField(
        label = "Reps",
        state = fields.reps,
        modifier = Modifier.weight(1f),
        error = input.repsError,
        onFocus = { onFocus(fields.reps) },
    )
}

/** The distance and time fields for a distance set, with the tappable unit (D-023). The unit is not switchable when [onSwitchScale] is null. */
@Composable
fun RowScope.DistanceFields(
    fields: SetFields,
    input: SetInput,
    onFocus: (TextFieldState) -> Unit,
    onSwitchScale: (() -> Unit)?,
) {
    val unit = input.units.distance
    val isLongScale = unit.scale == DistanceScale.LONG
    val switchScale =
        onSwitchScale?.let {
            val otherUnit = unit.atScale(if (isLongScale) DistanceScale.SHORT else DistanceScale.LONG)
            UnitAction(
                description = "Distance in ${unit.spokenName}",
                clickLabel = "Switch to ${otherUnit.spokenName}",
                onClick = it,
            )
        }
    NumberField(
        label = "Distance",
        state = fields.distance,
        modifier = Modifier.weight(1f),
        unit = unit.label,
        // Feet and meters are whole numbers (D-025), so their keypad has no point.
        keyboardType = if (isLongScale) KeyboardType.Decimal else KeyboardType.Number,
        error = input.distanceError,
        onFocus = { onFocus(fields.distance) },
        inputTransformation = fields.distanceInput,
        unitAction = switchScale,
    )
    TimeField(fields.time, input.timeError, onFocus)
}

/** The single time field for a timed set. */
@Composable
fun RowScope.TimeField(
    state: TextFieldState,
    error: String?,
    onFocus: (TextFieldState) -> Unit,
) {
    NumberField(
        label = "Time",
        state = state,
        modifier = Modifier.weight(1f),
        error = error,
        onFocus = { onFocus(state) },
        outputTransformation = DigitsAsClock,
    )
}
