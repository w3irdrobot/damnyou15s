package io.github.w3irdrobot.damnyou15s.format

import java.math.BigDecimal

/*
 * What the set fields accept, checked on the text before any conversion:
 * plain ASCII digits, and for weight an optional point followed by one or
 * two digits, which may also stand alone (".5"). No sign, exponent, grouping,
 * spaces, other scripts' digits, trailing point, or second point, so typed
 * text can never be read as a different amount.
 */
internal const val MAX_WEIGHT_DIGITS = 4
internal const val MAX_REPS_DIGITS = 3

private val WEIGHT_TEXT = Regex("([0-9]{1,$MAX_WEIGHT_DIGITS}(\\.[0-9]{1,2})?|\\.[0-9]{1,2})")
private val REPS_TEXT = Regex("[0-9]{1,$MAX_REPS_DIGITS}")

private val MAX_POUNDS = BigDecimal(2000)
private val REPS_RANGE = 1..999

/** The grams for a weight typed in lb, or null unless it is plain text for more than 0 and at most 2000 lb. */
fun typedPoundsToGrams(text: String): Int? {
    if (!WEIGHT_TEXT.matches(text)) {
        return null
    }
    val pounds = BigDecimal(text)
    val isInRange = pounds.signum() > 0 && pounds <= MAX_POUNDS
    return if (isInRange) poundsToGrams(pounds) else null
}

/** The reps for typed text, or null unless it is plain text for 1 to 999. */
fun typedReps(text: String): Int? {
    if (!REPS_TEXT.matches(text)) {
        return null
    }
    val reps = text.toInt()
    return reps.takeIf { it in REPS_RANGE }
}
