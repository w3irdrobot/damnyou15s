package io.github.w3irdrobot.damnyou15s.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** The canvas's spacing tokens, `--spacing-1` to `--spacing-8`. */
object Spacing {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s8 = 32.dp
}

/** The canvas's radius tokens. */
object Radius {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 28.dp
}

// Each token's description on the canvas names its Material 3 role.
private val AppColorScheme =
    darkColorScheme(
        primary = Palette.accent,
        onPrimary = Palette.onAccent,
        primaryContainer = Palette.accentDim,
        onPrimaryContainer = Palette.ink,
        secondary = Palette.outlineStrong,
        onSecondary = Palette.ground,
        secondaryContainer = Palette.surfaceHighest,
        onSecondaryContainer = Palette.ink,
        tertiary = Palette.pr,
        onTertiary = Palette.onPr,
        tertiaryContainer = Palette.prDim,
        onTertiaryContainer = Palette.pr,
        error = Palette.danger,
        onError = Palette.ground,
        errorContainer = Palette.dangerDim,
        onErrorContainer = Palette.danger,
        background = Palette.ground,
        onBackground = Palette.ink,
        surface = Palette.ground,
        onSurface = Palette.ink,
        surfaceVariant = Palette.surfaceHigh,
        onSurfaceVariant = Palette.inkMuted,
        surfaceContainerLowest = Palette.ground,
        surfaceContainerLow = Palette.surface,
        surfaceContainer = Palette.surface,
        surfaceContainerHigh = Palette.surfaceHigh,
        surfaceContainerHighest = Palette.surfaceHighest,
        outline = Palette.outlineStrong,
        outlineVariant = Palette.outline,
        scrim = Palette.scrim,
    )

private val AppShapes =
    Shapes(
        small = RoundedCornerShape(Radius.sm),
        medium = RoundedCornerShape(Radius.md),
        large = RoundedCornerShape(Radius.lg),
        extraLarge = RoundedCornerShape(Radius.xl),
    )

@Composable
fun DamnYouTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
    ) {
        Surface(color = Palette.ground, contentColor = Palette.ink, content = content)
    }
}
