package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette

private val DEFAULT_TOP_PADDING = 20.dp

/** Small uppercase heading above a group of rows. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    topPadding: Dp = DEFAULT_TOP_PADDING,
) {
    Text(
        text = text.uppercase(),
        modifier = modifier.padding(start = 8.dp, top = topPadding, end = 8.dp, bottom = 6.dp),
        style = CapsLabel,
        color = Palette.inkMuted,
    )
}
