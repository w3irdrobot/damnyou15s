package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.data.MovementUsage
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val ROW_MIN_HEIGHT = 52.dp

/** One movement in a list: its name, and the date it was last done when it has one. */
@Composable
fun MovementRow(
    usage: MovementUsage,
    date: String?,
    onClick: (movementId: Long) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick(usage.movement.id) }
                .heightIn(min = ROW_MIN_HEIGHT)
                .padding(horizontal = Spacing.s6, vertical = Spacing.s2),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = usage.movement.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        if (date != null) {
            Text(date, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
        }
    }
}
