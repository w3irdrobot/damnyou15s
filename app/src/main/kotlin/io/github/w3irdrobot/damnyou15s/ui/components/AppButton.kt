package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette

/** The canvas's Button tones. Filled (orange) is only for a screen's one main action. */
enum class ButtonTone {
    Filled,
    Tonal,
    Outlined,
    Text,

    /** Outlined in the danger color, for a destructive action like Delete. */
    Danger,
}

/** Heights are 40, 48, and 56 dp, taller than stock Material 3 (ui-handoff). */
enum class ButtonSize(
    val height: Dp,
    val horizontalPadding: Dp,
) {
    Small(height = 40.dp, horizontalPadding = 16.dp),
    Medium(height = 48.dp, horizontalPadding = 24.dp),
    Large(height = 56.dp, horizontalPadding = 24.dp),
}

private val TEXT_TONE_PADDING = 12.dp

// Material's Button is at least 58 dp wide unless the caller sets a minimum of
// its own. The canvas's small buttons hug their label (−30, +30, and Skip in
// frame NUQeDEufEq are 57, 57, and 54 dp), so they set a negligible one.
private val SMALL_MIN_WIDTH = 1.dp
private val ICON_SIZE = 20.dp
private val ICON_GAP = 8.dp

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: ButtonTone = ButtonTone.Filled,
    size: ButtonSize = ButtonSize.Medium,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val containerColor =
        when (tone) {
            ButtonTone.Filled -> Palette.accent
            ButtonTone.Tonal -> Palette.surfaceHigh
            ButtonTone.Outlined, ButtonTone.Text, ButtonTone.Danger -> Color.Transparent
        }
    val contentColor =
        when (tone) {
            ButtonTone.Filled -> Palette.onAccent
            ButtonTone.Danger -> Palette.danger
            else -> Palette.ink
        }
    val border =
        when (tone) {
            ButtonTone.Outlined -> BorderStroke(1.dp, Palette.outlineStrong)
            ButtonTone.Danger -> BorderStroke(1.dp, Palette.danger)
            else -> null
        }
    val horizontalPadding = if (tone == ButtonTone.Text) TEXT_TONE_PADDING else size.horizontalPadding
    val isSmall = size == ButtonSize.Small
    val textStyle = if (isSmall) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge

    Button(
        onClick = onClick,
        modifier =
            modifier
                .height(size.height)
                .then(if (isSmall) Modifier.widthIn(min = SMALL_MIN_WIDTH) else Modifier),
        enabled = enabled,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor = if (tone == ButtonTone.Filled) Palette.surfaceHigh else containerColor,
                disabledContentColor = Palette.inkFaint,
            ),
        border = border,
        contentPadding = PaddingValues(horizontal = horizontalPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(ICON_SIZE))
                Spacer(Modifier.width(ICON_GAP))
            }
            Text(text, style = textStyle)
        }
    }
}
