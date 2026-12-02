package io.github.w3irdrobot.damnyou15s.format

import java.math.BigDecimal
import java.math.BigInteger

/*
 * What the set fields accept, checked on the text before any conversion:
 * plain ASCII digits, and for weight an optional point followed by one or
 * two digits, which may also stand alone (".5"). No sign, exponent, grouping,
 * spaces, other scripts' digits, trailing point, or second point, so typed
 * text can never be read as a different amount.
 *
 * Each field's read function returns the value, or the rule a rejected text
 * broke for the line under the field, from one pass over the text.
 */
private const val MAX_WEIGHT_DIGITS = 4
private const val MAX_REPS_DIGITS = 3
private const val MAX_DECIMALS = 2

private val WEIGHT_TEXT = Regex("([0-9]{1,$MAX_WEIGHT_DIGITS}(\\.[0-9]{1,2})?|\\.[0-9]{1,2})")
private val REPS_TEXT = Regex("[0-9]{1,$MAX_REPS_DIGITS}")

// Digits with at most one point: the shape a decimal has before its rules apply.
private val DECIMAL_TEXT = Regex("[0-9]*(\\.[0-9]*)?")
private val DIGITS = Regex("[0-9]+")
private const val DECIMAL_POINT = "."

private val REPS_RANGE = 1..999
private val MAX_REPS = BigInteger.valueOf(REPS_RANGE.last.toLong())

/** A field's text read once: left blank, a value, or why it is not one. */
sealed interface Typed<out T> {
    data object Blank : Typed<Nothing>

    data class Value<T>(
        val value: T,
    ) : Typed<T>

    data class Invalid(
        val problem: String,
    ) : Typed<Nothing>
}

fun readWeight(
    text: String,
    unit: WeightUnit,
): Typed<Int> = read(text, typedWeightToGrams(text, unit)) { weightProblem(it, unit) }

fun readReps(text: String): Typed<Int> = read(text, typedReps(text), ::repsProblem)

/** The grams for a weight typed in [unit], or null unless it is plain text for more than 0 and at most its maximum. */
fun typedWeightToGrams(
    text: String,
    unit: WeightUnit,
): Int? {
    if (!WEIGHT_TEXT.matches(text)) {
        return null
    }
    val amount = BigDecimal(text)
    val isInRange = amount.signum() > 0 && amount <= unit.maxAmount
    return if (isInRange) weightToGrams(amount, unit) else null
}

/** Why [typedWeightToGrams] rejected [text]. */
private fun weightProblem(
    text: String,
    unit: WeightUnit,
): String =
    decimalProblem(text, maxDigits = MAX_WEIGHT_DIGITS, maxAmount = unit.maxAmount, unit = unit.label)
        ?: "Not a weight"

/** The reps for typed text, or null unless it is plain text for 1 to 999. */
fun typedReps(text: String): Int? {
    if (!REPS_TEXT.matches(text)) {
        return null
    }
    val reps = text.toInt()
    return reps.takeIf { it in REPS_RANGE }
}

/** Why [typedReps] rejected [text]. */
private fun repsProblem(text: String): String {
    if (!DIGITS.matches(text)) {
        return "Whole number"
    }
    val count = text.toBigInteger()
    return when {
        count.signum() == 0 -> "At least 1"
        count > MAX_REPS -> "Up to ${REPS_RANGE.last}"
        text.length > MAX_REPS_DIGITS -> "Up to $MAX_REPS_DIGITS digits"
        else -> "1 to ${REPS_RANGE.last}"
    }
}

private fun <T> read(
    text: String,
    accepted: T?,
    problem: (String) -> String,
): Typed<T> =
    when {
        text.isEmpty() -> Typed.Blank
        accepted != null -> Typed.Value(accepted)
        else -> Typed.Invalid(problem(text))
    }

/** The broken rule for a decimal amount, or null when none of these explain the rejection. */
private fun decimalProblem(
    text: String,
    maxDigits: Int,
    maxAmount: BigDecimal,
    unit: String,
): String? {
    if (!DECIMAL_TEXT.matches(text)) {
        return "Numbers only"
    }
    val decimals = text.substringAfter(DECIMAL_POINT, missingDelimiterValue = "")
    val amount = text.toBigDecimalOrNull()
    val isOverMax = amount != null && amount > maxAmount
    return when {
        decimals.length > MAX_DECIMALS -> "Up to 2 decimals"
        text.endsWith(DECIMAL_POINT) -> "Add a digit after the point"
        amount == null -> null
        amount.signum() == 0 -> "More than 0"
        isOverMax -> "Up to ${maxAmount.toPlainString()} $unit"
        text.substringBefore(DECIMAL_POINT).length > maxDigits -> "Up to $maxDigits digits"
        else -> null
    }
}
