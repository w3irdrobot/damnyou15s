package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import java.math.BigDecimal
import java.math.BigInteger

/*
 * What the set fields accept, checked on the text before any conversion:
 * plain ASCII digits, and for weight and long distances an optional point
 * followed by one or two digits, which may also stand alone (".5"). No sign,
 * exponent, grouping, spaces, other scripts' digits, trailing point, or second
 * point, so typed text can never be read as a different amount.
 *
 * Each field's read function returns the value, or the rule a rejected text
 * broke for the line under the field, from one pass over the text.
 */
private const val MAX_WEIGHT_DIGITS = 4
private const val MAX_REPS_DIGITS = 3
private const val MAX_LONG_DISTANCE_DIGITS = 3
private const val MAX_SHORT_DISTANCE_DIGITS = 5
private const val MAX_DURATION_DIGITS = 6
private const val MAX_DECIMALS = 2

private val WEIGHT_TEXT = Regex("([0-9]{1,$MAX_WEIGHT_DIGITS}(\\.[0-9]{1,2})?|\\.[0-9]{1,2})")
private val REPS_TEXT = Regex("[0-9]{1,$MAX_REPS_DIGITS}")
private val LONG_DISTANCE_TEXT = Regex("([0-9]{1,$MAX_LONG_DISTANCE_DIGITS}(\\.[0-9]{1,2})?|\\.[0-9]{1,2})")
private val SHORT_DISTANCE_TEXT = Regex("[0-9]{1,$MAX_SHORT_DISTANCE_DIGITS}")
private val DURATION_TEXT = Regex("[0-9]{1,$MAX_DURATION_DIGITS}")

// Digits with at most one point: the shape a decimal has before its rules apply.
private val DECIMAL_TEXT = Regex("[0-9]*(\\.[0-9]*)?")
private val DIGITS = Regex("[0-9]+")
internal const val DECIMAL_POINT = "."

private val REPS_RANGE = 1..999
private val MAX_REPS = BigInteger.valueOf(REPS_RANGE.last.toLong())

// A typed time fills from the right: the last two digits are seconds, the two
// before them minutes, and any before those hours.
private const val SECONDS_DIGITS = 2
private const val MINUTES_DIGITS = 2
private const val MAX_SECONDS_OR_MINUTES = 59
private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600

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

fun readDistance(
    text: String,
    unit: DistanceUnit,
): Typed<Int> = read(text, typedDistanceToMm(text, unit)) { distanceProblem(it, unit) }

fun readDuration(digits: String): Typed<Int> = read(digits, typedDurationSeconds(digits), ::durationProblem)

fun readRestDuration(digits: String): Typed<Int> = read(digits, typedRestDurationSeconds(digits), ::durationProblem)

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

/**
 * The millimeters for a distance typed in [unit], or null unless it is plain
 * text for more than 0: up to 999.99 for mi or km, and whole numbers up to
 * 99999 for ft or m, which show no decimals (D-025).
 */
fun typedDistanceToMm(
    text: String,
    unit: DistanceUnit,
): Int? {
    val shape = if (unit.scale == DistanceScale.LONG) LONG_DISTANCE_TEXT else SHORT_DISTANCE_TEXT
    if (!shape.matches(text)) {
        return null
    }
    val amount = BigDecimal(text)
    return if (amount.signum() > 0) distanceToMm(amount, unit) else null
}

/** Why [typedDistanceToMm] rejected [text]. */
private fun distanceProblem(
    text: String,
    unit: DistanceUnit,
): String {
    if (unit.scale == DistanceScale.SHORT) {
        return wholeNumberProblem(text, maxDigits = MAX_SHORT_DISTANCE_DIGITS) ?: "Not a distance"
    }
    return decimalProblem(text, maxDigits = MAX_LONG_DISTANCE_DIGITS, maxAmount = null, unit = unit.label)
        ?: "Not a distance"
}

/**
 * The seconds for a time typed as digits that fill from the right ("145" is
 * 1:45, "13000" is 1:30:00), or null unless it is more than 0 with at most 59
 * seconds, and at most 59 minutes when hours are typed.
 */
fun typedDurationSeconds(digits: String): Int? = parseDurationSeconds(digits, allowBareSecondsOverMinute = false)

/**
 * The seconds for a default rest time typed as digits that fill from the right.
 * Like [typedDurationSeconds], except 60 to 99 seconds ("60" as 1:00, "90" as
 * 1:30) are accepted when no hours or minutes are entered.
 */
fun typedRestDurationSeconds(digits: String): Int? = parseDurationSeconds(digits, allowBareSecondsOverMinute = true)

private fun parseDurationSeconds(
    digits: String,
    allowBareSecondsOverMinute: Boolean,
): Int? {
    if (!DURATION_TEXT.matches(digits)) {
        return null
    }
    val clock = ClockDigits.of(digits)
    val hours = clock.hours.toIntOrNull() ?: 0
    val minutes = clock.minutes.toIntOrNull() ?: 0
    val seconds = clock.seconds.toInt()
    val hasNoHoursOrMinutes = hours == 0 && minutes == 0
    val areSecondsValid =
        seconds <= MAX_SECONDS_OR_MINUTES || (allowBareSecondsOverMinute && hasNoHoursOrMinutes)
    val areMinutesValid = hours == 0 || minutes <= MAX_SECONDS_OR_MINUTES
    if (!areSecondsValid || !areMinutesValid) {
        return null
    }
    val totalSeconds = hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE + seconds
    return totalSeconds.takeIf { it > 0 }
}

/** Why [typedDurationSeconds] rejected [digits]. */
private fun durationProblem(digits: String): String {
    val shapeProblem = wholeNumberProblem(digits, maxDigits = MAX_DURATION_DIGITS)
    if (shapeProblem != null) {
        return shapeProblem
    }
    val clock = ClockDigits.of(digits)
    val minutes = clock.minutes.toIntOrNull() ?: 0
    return when {
        clock.seconds.toInt() > MAX_SECONDS_OR_MINUTES -> "Up to 59 seconds"
        minutes > MAX_SECONDS_OR_MINUTES -> "Up to 59 minutes"
        else -> "Not a time"
    }
}

/** The digits a stored time is typed as, so a prefilled field reads like the set: 105 seconds is "145". */
fun durationToDigits(seconds: Int): String = formatSetDuration(seconds).filter { it != ':' }

/**
 * Typed time digits split from the right: the last two are seconds, the two
 * before them minutes, and any before those hours. Hours and minutes are empty
 * when too few digits are typed to reach them. The time field shows the same
 * split as a clock.
 */
class ClockDigits private constructor(
    val hours: String,
    val minutes: String,
    val seconds: String,
) {
    /** The zeros a clock puts before seconds typed as one digit or none: "0" for "0:05". */
    val secondsPadding: String
        get() = "0".repeat(SECONDS_DIGITS - seconds.length)

    companion object {
        fun of(digits: String): ClockDigits =
            ClockDigits(
                hours = digits.dropLast(SECONDS_DIGITS + MINUTES_DIGITS),
                minutes = digits.dropLast(SECONDS_DIGITS).takeLast(MINUTES_DIGITS),
                seconds = digits.takeLast(SECONDS_DIGITS),
            )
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
    maxAmount: BigDecimal?,
    unit: String,
): String? {
    if (!DECIMAL_TEXT.matches(text)) {
        return "Numbers only"
    }
    val decimals = text.substringAfter(DECIMAL_POINT, missingDelimiterValue = "")
    val amount = text.toBigDecimalOrNull()
    val isOverMax = amount != null && maxAmount != null && amount > maxAmount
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

/** The broken rule for a whole number, or null when none of these explain the rejection. */
private fun wholeNumberProblem(
    text: String,
    maxDigits: Int,
): String? {
    if (!DIGITS.matches(text)) {
        return "Whole number"
    }
    return when {
        text.length > maxDigits -> "Up to $maxDigits digits"
        text.toBigInteger().signum() == 0 -> "More than 0"
        else -> null
    }
}
