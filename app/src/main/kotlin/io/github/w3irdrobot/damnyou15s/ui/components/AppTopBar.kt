package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette

private val TOP_BAR_HEIGHT = 64.dp
private val TITLE_START = 24.dp
private val BACK_START = 4.dp

/** The canvas's AppBar: a title, an optional back arrow, and optional actions. */
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val startPadding = if (onBack == null) TITLE_START else BACK_START
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(TOP_BAR_HEIGHT)
                .padding(start = startPadding, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            BackButton(onBack)
        }
        Text(
            text = title,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = if (onBack == null) 0.dp else 4.dp),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = "Back",
            tint = Palette.inkMuted,
        )
    }
}
