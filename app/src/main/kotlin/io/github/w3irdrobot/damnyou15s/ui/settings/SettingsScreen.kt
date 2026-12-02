package io.github.w3irdrobot.damnyou15s.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.components.SegmentedChoice
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The first label tucks up under the app bar, as drawn.
private val FIRST_LABEL_TOP_PADDING = 8.dp
private val LIST_ROW_HEIGHT = 52.dp
private val DISTANCE_SETTINGS = listOf(DistanceUnit.MI, DistanceUnit.KM)

/**
 * The unit choices and the version (frame RQ34pIKr8v). The rest timer, import,
 * export, and restore rows arrive with their slices.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    version: String,
    onBack: () -> Unit,
) {
    val units by viewModel.units.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(title = "Settings", onBack = onBack)
        val current = units ?: return@Column
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.s4),
        ) {
            SectionLabel("Weight unit", topPadding = FIRST_LABEL_TOP_PADDING)
            SegmentedChoice(
                options = WeightUnit.entries,
                selected = current.weight,
                label = WeightUnit::label,
                onSelect = viewModel::setWeightUnit,
            )
            SectionLabel("Distance unit")
            SegmentedChoice(
                options = DISTANCE_SETTINGS,
                selected = current.distance,
                label = DistanceUnit::label,
                onSelect = viewModel::setDistanceUnit,
            )
            SectionLabel("About")
            ListRow(title = "Version", meta = version)
        }
    }
}

/** The canvas's ListRow: a title with a quiet value at the end. */
@Composable
private fun ListRow(
    title: String,
    meta: String,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(LIST_ROW_HEIGHT)
                .padding(horizontal = Spacing.s2),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        )
        Text(meta, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
    }
}
