package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.insert
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.format.ClockDigits
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.Typed
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.mmToDistanceText
import io.github.w3irdrobot.damnyou15s.format.readDistance
import io.github.w3irdrobot.damnyou15s.format.readDuration
import io.github.w3irdrobot.damnyou15s.format.readReps
import io.github.w3irdrobot.damnyou15s.format.readWeight

private const val COMMA = ','
private const val DECIMAL_POINT = "."
private const val CLOCK_SEPARATOR = ":"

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

/**
 * Calls [onEdit] for every change the user makes to a field's text. Only input
 * passes through an input transformation; text the app sets does not, so this
 * tells the two apart even when the user types back the same text.
 */
fun userEdits(onEdit: () -> Unit): InputTransformation =
    InputTransformation {
        if (changes.changeCount > 0) {
            onEdit()
        }
    }

/**
 * Shows the time field's typed digits as a clock, filling from the right:
 * 1 reads 0:01, 1 4 reads 0:14, and 1 4 5 reads 1:45, split as [ClockDigits]
 * reads them. The field holds only the digits, so the colons can never be
 * typed over or deleted. Anything other than digits is left as typed, and the
 * field says why it is invalid.
 */
val DigitsAsClock =
    OutputTransformation {
        val digits = asCharSequence().toString()
        val isDigitsOnly = digits.all { it.isDigit() }
        if (digits.isEmpty() || !isDigitsOnly) {
            return@OutputTransformation
        }
        val clock = ClockDigits.of(digits)
        if (clock.hours.isNotEmpty()) {
            insert(clock.hours.length, CLOCK_SEPARATOR)
        }
        if (clock.minutes.isNotEmpty()) {
            insert(length - clock.seconds.length, CLOCK_SEPARATOR)
        } else {
            insert(0, "0$CLOCK_SEPARATOR${clock.secondsPadding}")
        }
    }

/**
 * Where the open movement's fields came from: the movement, the units they are
 * written in, and the stored values they were filled with. Until the user
 * edits a field, its stored value is used as it is, so a value the app wrote
 * out (a prefilled set, or a distance moved to the other scale) is never read
 * back through rounding or the typing limits. The first edit drops it for
 * good, even one that ends on the same text; only the app filling the field
 * again sets a new one. Time and reps need none: their text reads back exactly.
 */
data class Draft(
    val workoutMovementId: Long,
    val kind: MovementKind,
    /** The movement's units, its distance scale applied. */
    val units: DisplayUnits,
    val filledWeightGrams: Int? = null,
    val filledDistanceMm: Int? = null,
) {
    val weightText: String
        get() = filledWeightGrams?.let { gramsToWeightText(it, units.weight) }.orEmpty()

    val distanceText: String
        get() = filledDistanceMm?.let { mmToDistanceText(it, units.distance) }.orEmpty()
}

/**
 * What the open movement's fields hold for its next set, each read once. Only
 * the fields its kind shows count.
 */
data class SetInput(
    val draft: Draft,
    val weight: String,
    val reps: String,
    val distance: String,
    /** Digits only; [DigitsAsClock] shows them as a clock. */
    val time: String,
) {
    val kind: MovementKind
        get() = draft.kind

    val units: DisplayUnits
        get() = draft.units

    private val weightReading =
        filledOrTyped(weight, draft.weightText, draft.filledWeightGrams) {
            readWeight(it, units.weight)
        }
    private val repsReading = readReps(reps)
    private val distanceReading =
        filledOrTyped(distance, draft.distanceText, draft.filledDistanceMm) {
            readDistance(it, units.distance)
        }
    private val timeReading = readDuration(time)

    /** Why each typed value is not accepted, shown under its field; null when it is, or when blank. */
    val weightError: String? = weightReading.problem()
    val repsError: String? = repsReading.problem()
    val distanceError: String? = distanceReading.problem()
    val timeError: String? = timeReading.problem()

    /** The weight in the field, or null when it is blank or not valid. */
    val weightGrams: Int? = weightReading.valueOrNull()

    /** The distance in the field, or null when it is blank or not valid. */
    val distanceMm: Int? = distanceReading.valueOrNull()

    /** A distance or timed set with nothing filled in is logged as done (D-020). */
    val isDone: Boolean
        get() =
            when (kind) {
                MovementKind.WEIGHT_REPS -> false
                MovementKind.DISTANCE -> distanceReading == Typed.Blank && timeReading == Typed.Blank
                MovementKind.TIME -> timeReading == Typed.Blank
            }

    val isLoggable: Boolean
        get() = values() != null

    /** The set to log, or null while a shown field is invalid or reps are missing (D-003). */
    fun values(): SetValues? =
        when (kind) {
            MovementKind.WEIGHT_REPS -> weightRepsValues()
            MovementKind.DISTANCE -> distanceValues()
            MovementKind.TIME -> timeValues()
        }

    private fun weightRepsValues(): SetValues? {
        val reps = repsReading.valueOrNull()
        val isWeightInvalid = weightReading is Typed.Invalid
        if (reps == null || isWeightInvalid) {
            return null
        }
        return SetValues.WeightReps(weightGrams = weightReading.valueOrNull(), reps = reps)
    }

    private fun distanceValues(): SetValues? {
        val hasInvalidField = distanceReading is Typed.Invalid || timeReading is Typed.Invalid
        if (hasInvalidField) {
            return null
        }
        return SetValues.Distance(distanceMm = distanceMm, durationSeconds = timeReading.valueOrNull())
    }

    private fun timeValues(): SetValues? {
        if (timeReading is Typed.Invalid) {
            return null
        }
        return SetValues.Time(durationSeconds = timeReading.valueOrNull())
    }
}

/**
 * The stored value while the field has not been edited ([filledValue] is still
 * set) and reads as it was filled, otherwise the text as typed. The text check
 * is a second guard for any change that did not come through as an edit.
 */
private fun filledOrTyped(
    text: String,
    filledText: String,
    filledValue: Int?,
    read: (String) -> Typed<Int>,
): Typed<Int> {
    val isAsFilled = filledValue != null && text == filledText
    return if (isAsFilled) Typed.Value(filledValue) else read(text)
}

private fun Typed<Int>.valueOrNull(): Int? = (this as? Typed.Value)?.value

private fun Typed<Int>.problem(): String? = (this as? Typed.Invalid)?.problem
