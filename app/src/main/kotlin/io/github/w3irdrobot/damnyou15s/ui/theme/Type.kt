package io.github.w3irdrobot.damnyou15s.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.w3irdrobot.damnyou15s.R

val Barlow =
    FontFamily(
        Font(R.font.barlow_regular, FontWeight.Normal),
        Font(R.font.barlow_medium, FontWeight.Medium),
        Font(R.font.barlow_semibold, FontWeight.SemiBold),
    )

val BarlowCondensed =
    FontFamily(
        Font(R.font.barlow_condensed_medium, FontWeight.Medium),
        Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    )

// The frames set body copy at 1.3 line height and large numerals tighter.
private const val BODY_LINE_HEIGHT = 1.3f
private const val DISPLAY_LINE_HEIGHT = 1.1f

private fun sans(
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    letterSpacing: Float = 0f,
) = TextStyle(
    fontFamily = Barlow,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * BODY_LINE_HEIGHT).sp,
    letterSpacing = letterSpacing.em,
)

private fun numeral(
    size: Int,
    lineHeight: Float = 1f,
) = TextStyle(
    fontFamily = BarlowCondensed,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    lineHeight = (size * lineHeight).sp,
    fontFeatureSettings = "tnum",
)

/**
 * The canvas's type tokens mapped onto Material 3 slots:
 *
 * - display 64 → displayLarge; numeral-lg 44 → displayMedium;
 *   numeral 32 → headlineLarge; numeral-sm 24 → headlineSmall
 * - title 20 → titleLarge; body 16 → bodyLarge; body-sm 14 → bodyMedium
 * - label 12 → bodySmall (filled text-field label), labelSmall (the nav),
 *   and [CapsLabel] for uppercase labels
 * - Button text: 16 → labelLarge, 14 → labelMedium
 */
val AppTypography =
    Typography(
        displayLarge = numeral(size = 64, lineHeight = DISPLAY_LINE_HEIGHT),
        displayMedium = numeral(size = 44),
        headlineLarge = numeral(size = 32),
        headlineSmall = numeral(size = 24, lineHeight = BODY_LINE_HEIGHT),
        titleLarge = sans(size = 20, weight = FontWeight.SemiBold),
        titleMedium = sans(size = 16, weight = FontWeight.SemiBold),
        bodyLarge = sans(size = 16),
        bodyMedium = sans(size = 14),
        bodySmall = sans(size = 12),
        labelLarge = sans(size = 16, weight = FontWeight.SemiBold, letterSpacing = 0.01f),
        labelMedium = sans(size = 14, weight = FontWeight.SemiBold, letterSpacing = 0.01f),
        labelSmall = sans(size = 12, weight = FontWeight.Medium),
    )

/** The uppercase 12 sp label over sections and fields, tracked out a little. */
val CapsLabel = sans(size = 12, weight = FontWeight.Medium, letterSpacing = 0.06f)
