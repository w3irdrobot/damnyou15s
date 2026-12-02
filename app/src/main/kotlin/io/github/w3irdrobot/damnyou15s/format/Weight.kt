package io.github.w3irdrobot.damnyou15s.format

import java.math.BigDecimal
import java.math.RoundingMode

// Weights are stored in grams (D-004). Two decimals of a pound or a kilogram
// survive the round trip through grams, so a weight reads back as typed.
private const val WEIGHT_DECIMALS = 2

/** Grams for an amount in [unit], to the nearest gram. */
fun weightToGrams(
    amount: BigDecimal,
    unit: WeightUnit,
): Int = amount.multiply(unit.gramsPerUnit).setScale(0, RoundingMode.HALF_UP).intValueExact()

/** A weight in [unit] without the unit: "225", "184.6", "22.25" (D-025). */
fun gramsToWeightText(
    grams: Int,
    unit: WeightUnit,
): String =
    BigDecimal(grams)
        .divide(unit.gramsPerUnit, WEIGHT_DECIMALS, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
