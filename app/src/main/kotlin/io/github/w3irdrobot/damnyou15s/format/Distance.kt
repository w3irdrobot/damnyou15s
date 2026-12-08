package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

// Distances are stored in millimeters (D-023). A long distance shows up to two
// decimals and always at least one ("1.0 mi"); a short one shows whole feet or
// meters ("40 ft") (D-025). Both survive the round trip through millimeters.
private const val LONG_DECIMALS = 2
private const val LONG_MIN_DECIMALS = 1
private const val SHORT_DECIMALS = 0

/** Millimeters for an amount in [unit], to the nearest millimeter. */
fun distanceToMm(
    amount: BigDecimal,
    unit: DistanceUnit,
): Int = amount.multiply(unit.mmPerUnit).setScale(0, RoundingMode.HALF_UP).intValueExact()

/** A distance in [unit] without the unit: "1.0", "0.5", "1.25", "40". */
fun mmToDistanceText(
    mm: Int,
    unit: DistanceUnit,
): String {
    val isLong = unit.scale == DistanceScale.LONG
    val decimals = if (isLong) LONG_DECIMALS else SHORT_DECIMALS
    val amount =
        BigDecimal(mm)
            .divide(unit.mmPerUnit, decimals, RoundingMode.HALF_UP)
            .stripTrailingZeros()
    val needsDecimal = isLong && amount.scale() < LONG_MIN_DECIMALS
    val shown = if (needsDecimal) amount.setScale(LONG_MIN_DECIMALS) else amount
    return shown.toPlainString()
}

/** Millimeters as an amount in [unit], for chart geometry. */
fun mmToDistance(
    mm: Int,
    unit: DistanceUnit,
): Double = BigDecimal(mm).divide(unit.mmPerUnit, MathContext.DECIMAL64).toDouble()

/**
 * A distance axis label in [unit], read the way [mmToDistanceText] writes a
 * stored distance: the gridline amount rounded to whole millimeters first,
 * so a label names exactly where its line is.
 */
fun distanceAxisText(
    amount: Double,
    unit: DistanceUnit,
): String {
    val mm = BigDecimal.valueOf(amount).multiply(unit.mmPerUnit).setScale(0, RoundingMode.HALF_UP)
    return mmToDistanceText(mm.intValueExact(), unit)
}
