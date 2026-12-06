package io.github.w3irdrobot.damnyou15s.format

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

// Weights are stored in grams (D-004). Two decimals of a pound or a kilogram
// survive the round trip through grams, so a weight reads back as typed.
private const val WEIGHT_DECIMALS = 2
private const val BODY_WEIGHT_DECIMALS = 1

/** Grams for an amount in [unit], to the nearest gram. */
fun weightToGrams(
    amount: BigDecimal,
    unit: WeightUnit,
): Int = roundedGrams(amount, unit).intValueExact()

internal fun requireFitsInGrams(
    amount: BigDecimal,
    unit: WeightUnit,
) {
    val grams = roundedGrams(amount, unit)
    require(grams in BigDecimal(Int.MIN_VALUE)..BigDecimal(Int.MAX_VALUE)) { "Weight exceeds the stored gram range" }
}

private fun roundedGrams(
    amount: BigDecimal,
    unit: WeightUnit,
): BigDecimal = amount.multiply(unit.gramsPerUnit).setScale(0, RoundingMode.HALF_UP)

/** A weight in [unit] without the unit: "225", "184.6", "22.25" (D-025). */
fun gramsToWeightText(
    grams: Int,
    unit: WeightUnit,
): String = gramsToAmountText(grams, unit, WEIGHT_DECIMALS)

/**
 * A body weight in [unit] to one decimal, a whole weight without it (D-025):
 * "184.6", "200". Two typed decimals round to one; 199.96 lb reads "200".
 */
fun gramsToBodyWeightText(
    grams: Int,
    unit: WeightUnit,
): String = gramsToAmountText(grams, unit, BODY_WEIGHT_DECIMALS)

private fun gramsToAmountText(
    grams: Int,
    unit: WeightUnit,
    decimals: Int,
): String = withoutTrailingZeros(BigDecimal(grams).divide(unit.gramsPerUnit, decimals, RoundingMode.HALF_UP))

/** Grams as an amount in [unit], for chart geometry. */
fun gramsToWeight(
    grams: Int,
    unit: WeightUnit,
): Double = BigDecimal(grams).divide(unit.gramsPerUnit, MathContext.DECIMAL64).toDouble()

/** The finest gridline step [weightAxisText] names exactly: one decimal. */
const val WEIGHT_AXIS_STEP = 0.1

/**
 * A weight axis label in any unit: one decimal, trailing zeros dropped ("183",
 * "183.5"). The chart puts gridlines on multiples of [WEIGHT_AXIS_STEP], so
 * rounding only drops floating-point noise such as 184.60000000000002.
 */
fun weightAxisText(amount: Double): String =
    withoutTrailingZeros(BigDecimal.valueOf(amount).setScale(1, RoundingMode.HALF_UP))

/** "200" for 200.0, "184.6" for 184.6, never scientific notation. */
private fun withoutTrailingZeros(value: BigDecimal): String = value.stripTrailingZeros().toPlainString()
