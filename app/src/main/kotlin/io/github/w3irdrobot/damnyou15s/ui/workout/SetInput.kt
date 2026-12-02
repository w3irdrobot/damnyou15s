package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.InputTransformation
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.Typed
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.readReps
import io.github.w3irdrobot.damnyou15s.format.readWeight

private const val COMMA = ','
private const val DECIMAL_POINT = "."

/**
 * Keypads in many locales send a comma for the decimal separator; it means the
 * same as a point here. A comma used for grouping, as in "1,200", becomes
 * "1.200", which the weight rules in TypedNumbers.kt reject for its third
 * decimal. Nothing else is filtered: a key that makes the value invalid stays
 * visible and keeps the set from being logged, so a dropped keystroke can
 * never turn into a different weight.
 */
val CommaAsDecimalPoint =
    InputTransformation {
        for (index in 0 until length) {
            if (charAt(index) == COMMA) {
                replace(index, index + 1, DECIMAL_POINT)
            }
        }
    }

/** The weight and reps typed for the next set, as text, with the unit the weight is typed in; each read once. */
data class SetInput(
    val weight: String,
    val reps: String,
    val weightUnit: WeightUnit,
) {
    private val weightReading = readWeight(weight, weightUnit)
    private val repsReading = readReps(reps)

    /** Why the typed weight is not accepted, shown under the field; null when it is, or when blank. */
    val weightError: String? = (weightReading as? Typed.Invalid)?.problem

    /** Why the typed reps are not accepted, shown under the field; null when they are, or when blank. */
    val repsError: String? = (repsReading as? Typed.Invalid)?.problem

    /** A blank weight is a bodyweight set, so only a typed weight can be wrong. */
    val isWeightInvalid: Boolean
        get() = weightError != null

    val areRepsInvalid: Boolean
        get() = repsError != null

    val weightGrams: Int? = (weightReading as? Typed.Value)?.value

    val repsCount: Int? = (repsReading as? Typed.Value)?.value

    /** Reps are always required. */
    val isLoggable: Boolean
        get() = repsCount != null && !isWeightInvalid

    companion object {
        /** The fields prefilled from a set, so the next one starts the same. */
        fun from(
            set: SetEntry?,
            weightUnit: WeightUnit,
        ): SetInput {
            if (set == null) {
                return SetInput(weight = "", reps = "", weightUnit = weightUnit)
            }
            val weight = set.weightGrams?.let { gramsToWeightText(it, weightUnit) }.orEmpty()
            return SetInput(weight = weight, reps = set.reps?.toString().orEmpty(), weightUnit = weightUnit)
        }
    }
}
