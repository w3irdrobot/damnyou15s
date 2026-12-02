package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.repsUnit
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette

private val ROW_HEIGHT = 44.dp
private val INDEX_WIDTH = 28.dp

// The frames' weight column. Weights wider than it, such as "1999.99 lb",
// push the rest of their row over rather than wrap the unit.
private val WEIGHT_MIN_WIDTH = 74.dp
private val TIMES_WIDTH = 28.dp
private val UNIT_GAP = 4.dp

/** One logged weight × reps set: "1   225 lb   ×   5 reps". */
@Composable
fun SetRow(
    set: SetEntry,
    units: DisplayUnits,
    modifier: Modifier = Modifier,
) {
    val weightGrams = set.weightGrams
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(ROW_HEIGHT)
                .padding(start = 12.dp, top = 8.dp, end = 12.dp),
    ) {
        Text(
            text = set.position.toString(),
            modifier = Modifier.width(INDEX_WIDTH).alignByBaseline(),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.inkFaint,
        )
        // A bodyweight set leaves the weight column empty.
        Row(Modifier.widthIn(min = WEIGHT_MIN_WIDTH).alignByBaseline()) {
            if (weightGrams != null) {
                NumberWithUnit(number = gramsToWeightText(weightGrams, units.weight), unit = units.weight.label)
            }
        }
        Text(
            text = if (weightGrams != null) "×" else "",
            modifier = Modifier.width(TIMES_WIDTH).alignByBaseline(),
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.inkFaint,
            textAlign = TextAlign.Center,
        )
        Row(Modifier.weight(1f).alignByBaseline()) {
            val reps = set.reps ?: 0
            NumberWithUnit(number = reps.toString(), unit = repsUnit(reps))
        }
    }
}

@Composable
private fun RowScope.NumberWithUnit(
    number: String,
    unit: String,
) {
    Text(number, modifier = Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
    Text(
        text = unit,
        modifier = Modifier.padding(start = UNIT_GAP).alignByBaseline(),
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.inkMuted,
        maxLines = 1,
    )
}
