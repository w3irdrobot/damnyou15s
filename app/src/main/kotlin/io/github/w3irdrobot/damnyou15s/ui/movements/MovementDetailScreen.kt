package io.github.w3irdrobot.damnyou15s.ui.movements

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.KIND_CHANGE_HINT
import io.github.w3irdrobot.damnyou15s.ui.components.KindChoice
import io.github.w3irdrobot.damnyou15s.ui.components.LineChart
import io.github.w3irdrobot.damnyou15s.ui.components.MovementPageMenu
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import java.time.ZoneId

// The frames' card paddings, as HistoryCard draws them.
private val CARD_PADDING = 16.dp
private val CARD_ROW_GAP = 6.dp
private val CARD_VERTICAL_PADDING = 14.dp

// The frames' record card (ZZ6JoBCM8U, 3Ven16kzNT) is a taller row than a
// session card's, with the value set in body copy, not a headline.
private val RECORD_ROW_MIN_HEIGHT = 60.dp

// The frames' gap between session cards (ZZ6JoBCM8U): the cards sit apart,
// unlike the chart and record cards, which the section labels space.
private val SESSION_CARD_GAP = 8.dp

/** A movement's progression (D-022): its top-set chart, its one record, and its past sessions. */
@Composable
fun MovementDetailScreen(
    viewModel: MovementDetailViewModel,
    zone: ZoneId,
    onBack: () -> Unit,
    onOpenWorkout: (workoutId: Long) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val duplicateName by viewModel.duplicateName.collectAsStateWithLifecycle()
    var renaming by rememberSaveable { mutableStateOf(false) }
    val state = uiState
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(title = state?.name.orEmpty(), onBack = onBack) {
            if (state?.canRename == true) {
                MovementPageMenu(onRename = {
                    viewModel.clearDuplicateName()
                    renaming = true
                })
            }
        }
        when {
            state == null -> {
                // Nothing to draw until the database answers.
            }

            state.canChangeKind -> {
                EmptyState(state, viewModel)
            }

            else -> {
                ProgressList(state, zone, onOpenWorkout)
            }
        }
    }
    if (renaming && state != null) {
        RenameMovementSheet(
            currentName = state.name,
            duplicate = duplicateName,
            onEdit = viewModel::clearDuplicateName,
            onDismiss = { renaming = false },
            onSave = { name -> viewModel.rename(name, onDone = { renaming = false }) },
        )
    }
}

/** The never-logged page (frame GtrMMGZ3Uu), with the kind selector D-003 leaves open. */
@Composable
private fun EmptyState(
    state: MovementDetailUiState,
    viewModel: MovementDetailViewModel,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(top = Spacing.s6),
        verticalArrangement = Arrangement.spacedBy(Spacing.s2),
    ) {
        // The frame keeps the text at the page margin while the selector runs
        // wider than it, nearly edge to edge.
        Text(
            "No sets logged yet",
            Modifier.padding(horizontal = Spacing.s6),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = "Add it to a workout and its chart, records and sessions will show up here.",
            modifier = Modifier.padding(horizontal = Spacing.s6),
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.inkMuted,
        )
        KindChoice(
            selected = state.kind,
            onChoice = viewModel::setKind,
            // The frame (GtrMMGZ3Uu) airs this page out more than the create
            // sheet does: the selector clears the sentence above it further.
            modifier = Modifier.padding(start = Spacing.s4, end = Spacing.s4, top = Spacing.s6),
        )
        Text(
            text = KIND_CHANGE_HINT,
            modifier = Modifier.padding(start = Spacing.s6, end = Spacing.s6, top = Spacing.s1),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.inkMuted,
        )
    }
}

@Composable
private fun ProgressList(
    state: MovementDetailUiState,
    zone: ZoneId,
    onOpenWorkout: (workoutId: Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s4),
    ) {
        val chart = state.chart
        if (chart != null) {
            item { ChartCard(chart, zone) }
        } else {
            state.nothingToChart?.let { note ->
                item { NothingToChartCard(note) }
            }
        }
        state.record?.let { record ->
            item { SectionLabel(recordLabel(state.kind)) }
            item { RecordCard(record) }
        }
        if (state.sessions.isNotEmpty()) {
            item { SectionLabel("Sessions") }
            itemsIndexed(state.sessions, key = { _, row -> row.workoutId }) { index, row ->
                SessionCard(
                    row,
                    onOpenWorkout,
                    // The first card clears the label; the rest sit a frame's
                    // gap below the one before them.
                    modifier = if (index > 0) Modifier.padding(top = SESSION_CARD_GAP) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun ChartCard(
    chart: MovementChart,
    zone: ZoneId,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.lg))
                .background(Palette.surface)
                .padding(start = Spacing.s5, top = Spacing.s5, end = Spacing.s5, bottom = Spacing.s4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.s4),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                chart.label,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkMuted,
            )
            Row(modifier = Modifier.alignByBaseline(), verticalAlignment = Alignment.Bottom) {
                Text(
                    chart.value,
                    modifier = Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Palette.ink,
                )
                chart.unit?.let { unit ->
                    Text(
                        " $unit",
                        modifier = Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Palette.inkMuted,
                    )
                }
            }
        }
        LineChart(
            points = chart.points,
            axisLabel = chart.axisLabel,
            minStep = chart.minStep,
            zone = zone,
        )
    }
}

/** The card that stands in for the chart (frame Y4A8Aq7Z4u). */
@Composable
private fun NothingToChartCard(note: NothingToChart) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.lg))
                .background(Palette.surface)
                .padding(horizontal = CARD_PADDING, vertical = CARD_VERTICAL_PADDING),
        verticalArrangement = Arrangement.spacedBy(CARD_ROW_GAP),
    ) {
        Text(note.title, style = MaterialTheme.typography.titleMedium)
        Text(note.reason, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
    }
}

/**
 * The single record, in the sand the PR markers use (frames ZZ6JoBCM8U,
 * 3Ven16kzNT): a taller row than a session card, its value in body copy.
 */
@Composable
private fun RecordCard(record: RecordLine) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.lg))
                .background(Palette.prDim)
                .heightIn(min = RECORD_ROW_MIN_HEIGHT)
                .padding(horizontal = Spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = record.value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(record.day, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
    }
}

/** One past session; it opens the workout it was logged in. */
@Composable
private fun SessionCard(
    row: SessionRow,
    onOpenWorkout: (workoutId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.lg))
                .background(Palette.surface)
                .clickable { onOpenWorkout(row.workoutId) }
                .padding(horizontal = CARD_PADDING, vertical = CARD_VERTICAL_PADDING),
        verticalArrangement = Arrangement.spacedBy(CARD_ROW_GAP),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CARD_ROW_GAP)) {
                Text(text = row.date, style = MaterialTheme.typography.titleMedium)
                Text(text = row.sets, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
            }
            // The frame centers the set count on the card, beside its session.
            Text(
                text = row.count,
                modifier = Modifier.align(Alignment.CenterVertically),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.inkMuted,
            )
        }
    }
}
