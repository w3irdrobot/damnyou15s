package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val TITLE_ROW_HEIGHT = 48.dp

/** An open movement: a surface card with the movement's name over its content. */
@Composable
fun MovementCard(
    name: String,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(Spacing.s2),
    /** The movement's note, shown under its name, if it has one. */
    note: String? = null,
    /** Drawn at the trailing edge of the title row, as the frames put the overflow menu there. */
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.lg))
                .background(Palette.surface, RoundedCornerShape(Radius.lg))
                .padding(contentPadding),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = TITLE_ROW_HEIGHT)
                    .padding(start = Spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            trailing?.invoke()
        }
        if (note != null) {
            Text(
                text = note,
                modifier =
                    Modifier.padding(
                        start = Spacing.s2,
                        end = Spacing.s2,
                        top = Spacing.s1,
                        bottom = Spacing.s2,
                    ),
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.ink,
            )
        }
        content()
    }
}
