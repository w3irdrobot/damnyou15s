package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.isBlank
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.formatSetDuration
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.mmToDistanceText
import io.github.w3irdrobot.damnyou15s.format.repsUnit
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius

private val ROW_HEIGHT = 44.dp
private val INDEX_WIDTH = 28.dp

// The frames' first value column: weight, or distance with no × after it.
// Values wider than it, such as "1999.99 lb", push the rest of their row over
// rather than wrap the unit.
private val WEIGHT_MIN_WIDTH = 74.dp
private val DISTANCE_MIN_WIDTH = 92.dp
private val TIMES_WIDTH = 28.dp
private val UNIT_GAP = 4.dp

/**
 * One logged set, laid out by its movement's kind as the canvas's SetRow:
 * "1   225 lb   ×   5 reps", "1   1.25 mi   9:41", "1   1:30", or "1   Done"
 * for a distance or timed set logged blank (D-020). [onClick] makes the row
 * open the set's editor; [selected] highlights the row being edited.
 *
 * A set that is one of the movement's records (D-018) tints the row and
 * carries the PR pill; the marker outlasts a tap, so a record being edited
 * keeps its tint. [popRecord] pops the pill once, as when the set was just
 * logged. A drop set (D-037) carries the DROP tag; with a PR pill, the tag
 * sits to the pill's left.
 */
@Composable
fun SetRow(
    set: SetEntry,
    kind: MovementKind,
    units: DisplayUnits,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    isRecord: Boolean = false,
    popRecord: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val isDrop = set.type == SetType.DROP
    var row =
        modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .clip(RoundedCornerShape(Radius.md))
    if (isRecord) {
        row = row.background(Palette.prDim)
    } else if (selected) {
        row = row.background(Palette.surfaceHigh)
    }
    if (onClick != null) {
        row =
            row.clickable(onClick = onClick).semantics {
                contentDescription =
                    buildString {
                        append("Set ${set.position}")
                        if (isDrop) append(", drop")
                        if (isRecord) append(", PR")
                    }
            }
    }
    Box(row) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, end = 12.dp),
        ) {
            Text(
                text = set.position.toString(),
                modifier = Modifier.width(INDEX_WIDTH).alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkFaint,
            )
            if (set.isBlank) {
                DoneValues()
                return@Row
            }
            when (kind) {
                MovementKind.WEIGHT_REPS -> WeightRepsValues(set, units)
                MovementKind.DISTANCE -> DistanceValues(set, units)
                MovementKind.TIME -> TimeValue(set.durationSeconds)
            }
        }
        if (isDrop || isRecord) {
            Row(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isDrop) {
                    DropTag()
                }
                if (isRecord) {
                    PrBadge(pop = popRecord)
                }
            }
        }
    }
}

@Composable
private fun RowScope.WeightRepsValues(
    set: SetEntry,
    units: DisplayUnits,
) {
    val weightGrams = set.weightGrams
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

/** A blank distance leaves its column empty, as a bodyweight set leaves the weight's. */
@Composable
private fun RowScope.DistanceValues(
    set: SetEntry,
    units: DisplayUnits,
) {
    val distanceMm = set.distanceMm
    Row(Modifier.widthIn(min = DISTANCE_MIN_WIDTH).alignByBaseline()) {
        if (distanceMm != null) {
            NumberWithUnit(number = mmToDistanceText(distanceMm, units.distance), unit = units.distance.label)
        }
    }
    TimeValue(set.durationSeconds)
}

@Composable
private fun RowScope.TimeValue(durationSeconds: Int?) {
    Row(Modifier.weight(1f).alignByBaseline()) {
        if (durationSeconds != null) {
            Number(formatSetDuration(durationSeconds))
        }
    }
}

@Composable
private fun RowScope.DoneValues() {
    Text(
        text = "Done",
        modifier = Modifier.weight(1f).alignByBaseline(),
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        color = Palette.inkMuted,
    )
}

@Composable
private fun RowScope.NumberWithUnit(
    number: String,
    unit: String,
) {
    Number(number)
    Text(
        text = unit,
        modifier = Modifier.padding(start = UNIT_GAP).alignByBaseline(),
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.inkMuted,
        maxLines = 1,
    )
}

@Composable
private fun RowScope.Number(text: String) {
    Text(text, modifier = Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
}

/** The drop marker, as the design draws it: an outlined tag in the muted ink. */
@Composable
private fun DropTag() {
    Text(
        text = "DROP",
        modifier =
            Modifier
                .border(1.dp, Palette.outlineStrong, RoundedCornerShape(Radius.sm))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        style = CapsLabel.copy(fontWeight = FontWeight.SemiBold),
        color = Palette.inkMuted,
    )
}
