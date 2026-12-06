package io.github.w3irdrobot.damnyou15s.ui.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.formatSetDuration
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.components.SegmentedChoice
import io.github.w3irdrobot.damnyou15s.ui.strengthlog.IMPORT_TITLE
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The first label tucks up under the app bar, as drawn.
private val FIRST_LABEL_TOP_PADDING = 8.dp
private val LIST_ROW_HEIGHT = 52.dp
private val DISTANCE_SETTINGS = listOf(DistanceUnit.MI, DistanceUnit.KM)

/** The unit choices, default rest, StrengthLog import, and version (frame RQ34pIKr8v). */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    version: String,
    onOpenImport: () -> Unit,
    onBack: () -> Unit,
) {
    val units by viewModel.units.collectAsStateWithLifecycle()
    val defaultRestSeconds by viewModel.defaultRestSeconds.collectAsStateWithLifecycle()
    var showDefaultRest by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(title = "Settings", onBack = onBack)
        val current = units ?: return@Column
        val restSeconds = defaultRestSeconds ?: return@Column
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
            SectionLabel("Rest timer")
            ListRow(
                title = "Default rest",
                meta = formatSetDuration(restSeconds),
                onClick = { showDefaultRest = true },
            )
            SectionLabel("Your data")
            ListRow(title = IMPORT_TITLE, onClick = onOpenImport)
            SectionLabel("About")
            ListRow(title = "Version", meta = version)
        }
        if (showDefaultRest) {
            DefaultRestSheet(
                initialSeconds = restSeconds,
                onDismiss = { showDefaultRest = false },
                onSave = { seconds ->
                    viewModel.setDefaultRestSeconds(seconds)
                    showDefaultRest = false
                },
            )
        }
    }
}

/** The canvas's ListRow: a title with a quiet value at the end. */
@Composable
private fun ListRow(
    title: String,
    meta: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val rowModifier =
        Modifier
            .fillMaxWidth()
            .height(LIST_ROW_HEIGHT)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = Spacing.s2)
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        )
        if (meta != null) {
            Text(meta, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
        }
    }
}
