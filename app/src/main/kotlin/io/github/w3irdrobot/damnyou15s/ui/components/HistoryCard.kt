package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.em
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius

private val FOOTER_MIN_HEIGHT = 22.dp
private val MOVEMENTS_LINE_HEIGHT = 1.4.em

/** One finished workout in the History list. */
@Composable
fun HistoryCard(
    date: String,
    duration: String,
    movements: String,
    sets: String,
    prCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Radius.lg)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Palette.surface)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = date,
                modifier = Modifier.weight(1f).alignByBaseline(),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = duration,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkMuted,
            )
        }
        Text(
            text = movements,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = MOVEMENTS_LINE_HEIGHT),
            color = Palette.inkMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = FOOTER_MIN_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                sets,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkMuted,
            )
            if (prCount > 0) {
                // The canvas's badge: the PR pill with the count beside it in sand.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrBadge()
                    Text("$prCount", style = CapsLabel, color = Palette.pr)
                }
            }
        }
    }
}
