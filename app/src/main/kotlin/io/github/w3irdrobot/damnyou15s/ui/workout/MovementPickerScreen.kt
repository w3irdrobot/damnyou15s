package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.MovementUsage
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.SearchField
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.ifResumed
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private const val MAX_CREATE_LABEL_NAME_LENGTH = 28
private val ROW_MIN_HEIGHT = 52.dp

@Composable
fun MovementPickerScreen(
    viewModel: MovementPickerViewModel,
    onBack: () -> Unit,
    onPicked: (workoutMovementId: Long) -> Unit,
) {
    val query = viewModel.queryField.text.toString()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val duplicate by viewModel.duplicateName.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    var customName by rememberSaveable { mutableStateOf<String?>(null) }

    // Once Create is tapped, taps on the list are ignored until the sheet is
    // dismissed: the keypad closing slides the list down, and a second tap
    // meant for Create would land on whichever movement moved under it.
    val startCreating: () -> Unit = {
        val isCreating = customName != null
        if (!isCreating) {
            lifecycleOwner.ifResumed {
                focusManager.clearFocus()
                viewModel.clearDuplicateName()
                customName = query.trim()
            }
        }
    }
    val pick: (Long) -> Unit = { movementId ->
        val isCreating = customName != null
        if (!isCreating) {
            lifecycleOwner.ifResumed {
                focusManager.clearFocus()
                viewModel.pick(movementId, onPicked)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        SearchField(
            state = viewModel.queryField,
            onBack = onBack,
            placeholder = "Search movements",
        )
        val current = results
        if (current != null && current.query == query) {
            val isNoMatch = current.movements.isEmpty() && current.offersCreate
            if (isNoMatch) {
                NoMovement(query, sheetOpen = customName != null, onCreate = startCreating)
            } else {
                key(query) {
                    MovementResults(current, query, viewModel::recentDay, onCreate = startCreating, onPick = pick)
                }
            }
        }
    }
    customName?.let { initialName ->
        NewMovementSheet(
            initialName = initialName,
            duplicate = duplicate,
            onEdit = viewModel::clearDuplicateName,
            onDismiss = { customName = null },
            onCreate = { name, kind ->
                lifecycleOwner.ifResumed {
                    viewModel.create(name, kind, onPicked)
                }
            },
        )
    }
}

@Composable
private fun MovementResults(
    results: PickerResults,
    query: String,
    recentDay: (MovementUsage) -> String?,
    onCreate: () -> Unit,
    onPick: (Long) -> Unit,
) {
    val topPadding = if (query.isBlank()) Spacing.s1 else 0.dp
    LazyColumn(Modifier.fillMaxSize().padding(top = topPadding)) {
        if (query.isBlank()) {
            if (results.recent.isNotEmpty()) {
                item { SectionLabel("Recent", Modifier.padding(horizontal = Spacing.s4), topPadding = Spacing.s2) }
                items(results.recent, key = { it.movement.id }) {
                    MovementRow(it, recentDay(it), onPick)
                }
            }
            item { SectionLabel("All movements", Modifier.padding(horizontal = Spacing.s4)) }
        }
        items(results.movements, key = { it.movement.id }) {
            MovementRow(it, if (query.isBlank()) null else recentDay(it), onPick)
        }
        if (results.offersCreate) {
            item {
                AppButton(
                    text = createLabel(query),
                    onClick = onCreate,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.s4, vertical = Spacing.s2),
                    tone = ButtonTone.Text,
                    icon = R.drawable.ic_add,
                )
            }
        }
    }
}

@Composable
private fun MovementRow(
    usage: MovementUsage,
    date: String?,
    onPick: (Long) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onPick(usage.movement.id) }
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

@Composable
private fun NoMovement(
    query: String,
    sheetOpen: Boolean,
    onCreate: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.s6),
        verticalArrangement = Arrangement.spacedBy(Spacing.s2),
    ) {
        item {
            Text(
                text = "No movement by that name",
                modifier = Modifier.padding(top = Spacing.s6),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (!sheetOpen) {
            item {
                Text(
                    "Add it as your own and it will show up here from now on.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Palette.inkMuted,
                )
            }
            item {
                AppButton(
                    text = createLabel(query),
                    onClick = onCreate,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.s5),
                    size = ButtonSize.Large,
                    icon = R.drawable.ic_add,
                )
            }
        }
    }
}

/** "Create “Bench Press”", the name shortened to fit one line. */
private fun createLabel(query: String): String {
    val name = query.trim()
    val isTooLong = name.length > MAX_CREATE_LABEL_NAME_LENGTH
    val shown = if (isTooLong) "${name.take(MAX_CREATE_LABEL_NAME_LENGTH - 1)}…" else name
    return "Create “$shown”"
}
