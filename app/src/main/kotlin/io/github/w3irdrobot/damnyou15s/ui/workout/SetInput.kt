package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.InputTransformation
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.MAX_REPS_DIGITS
import io.github.w3irdrobot.damnyou15s.format.MAX_WEIGHT_DIGITS
import io.github.w3irdrobot.damnyou15s.format.gramsToPoundsText
import io.github.w3irdrobot.damnyou15s.format.typedPoundsToGrams
import io.github.w3irdrobot.damnyou15s.format.typedReps
import java.math.BigDecimal
import java.math.BigInteger

private const val COMMA = ','
private const val DECIMAL_POINT = "."

// Digits with at most one point: the shape a weight has before its rules apply.
private val DECIMAL_TEXT = Regex("[0-9]*(\\.[0-9]*)?")
private val DIGITS = Regex("[0-9]+")
private const val MAX_DECIMALS = 2
private val MAX_POUNDS = BigDecimal(2000)
private val MAX_REPS = BigInteger.valueOf(999)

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

/** The weight and reps typed for the next set, as text. */
data class SetInput(
    val weight: String = "",
    val reps: String = "",
) {
    /** A blank weight is a bodyweight set, so only a typed weight can be wrong. */
    val isWeightInvalid: Boolean
        get() = weight.isNotEmpty() && typedPoundsToGrams(weight) == null

    val areRepsInvalid: Boolean
        get() = reps.isNotEmpty() && typedReps(reps) == null

    /** Why the typed weight is not accepted, shown under the field; null when it is. */
    val weightError: String?
        get() = if (isWeightInvalid) weightProblem(weight) else null

    /** Why the typed reps are not accepted, shown under the field; null when they are. */
    val repsError: String?
        get() = if (areRepsInvalid) repsProblem(reps) else null

    /** Reps are always required. */
    val isLoggable: Boolean
        get() = reps.isNotEmpty() && !areRepsInvalid && !isWeightInvalid

    val weightGrams: Int?
        get() = if (weight.isEmpty()) null else typedPoundsToGrams(weight)

    val repsCount: Int?
        get() = typedReps(reps)

    companion object {
        /** The fields prefilled from a set, so the next one starts the same. */
        fun from(set: SetEntry?): SetInput {
            if (set == null) {
                return SetInput()
            }
            val weight = set.weightGrams?.let(::gramsToPoundsText).orEmpty()
            return SetInput(weight = weight, reps = set.reps?.toString().orEmpty())
        }
    }
}

/*
 * The rules themselves are in TypedNumbers.kt; these only name the one a
 * rejected value broke, so each ends in a catch-all.
 */
private fun weightProblem(text: String): String {
    if (!DECIMAL_TEXT.matches(text)) {
        return "Numbers only"
    }
    val decimals = text.substringAfter(DECIMAL_POINT, missingDelimiterValue = "")
    val pounds = text.toBigDecimalOrNull()
    return when {
        decimals.length > MAX_DECIMALS -> "Up to 2 decimals"
        text.endsWith(DECIMAL_POINT) -> "Add a digit after the point"
        pounds == null -> "Not a weight"
        pounds.signum() == 0 -> "More than 0"
        pounds > MAX_POUNDS -> "Up to 2000 lb"
        text.substringBefore(DECIMAL_POINT).length > MAX_WEIGHT_DIGITS -> "Up to $MAX_WEIGHT_DIGITS digits"
        else -> "Not a weight"
    }
}

private fun repsProblem(text: String): String {
    if (!DIGITS.matches(text)) {
        return "Whole number"
    }
    val count = text.toBigInteger()
    return when {
        count.signum() == 0 -> "At least 1"
        count > MAX_REPS -> "Up to 999"
        text.length > MAX_REPS_DIGITS -> "Up to $MAX_REPS_DIGITS digits"
        else -> "1 to 999"
    }
}
