package io.github.w3irdrobot.damnyou15s.format

import java.math.BigDecimal
import java.math.RoundingMode

// Weights are stored in grams (D-004) and shown in lb until slice 003 adds the
// unit setting. Two decimals of a pound survive the round trip through grams.
private val GRAMS_PER_POUND = BigDecimal("453.59237")
private const val POUND_DECIMALS = 2

/** Grams for an amount in lb, to the nearest gram. */
fun poundsToGrams(pounds: BigDecimal): Int =
    pounds.multiply(GRAMS_PER_POUND).setScale(0, RoundingMode.HALF_UP).intValueExact()

/** A weight in lb without the unit: "225", "184.6", "22.25". */
fun gramsToPoundsText(grams: Int): String =
    BigDecimal(grams)
        .divide(GRAMS_PER_POUND, POUND_DECIMALS, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
