package io.github.w3irdrobot.damnyou15s.ui.movements

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.MovementUsage
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.MovementRow
import io.github.w3irdrobot.damnyou15s.ui.components.SearchField
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.ifResumed
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import io.github.w3irdrobot.damnyou15s.ui.workout.NewMovementSheet

/** The Movements tab (frame TlNuC-mmiO): every movement, the logged ones first, and a + to create one. */
@Composable
fun MovementsScreen(
    viewModel: MovementsViewModel,
    onOpenMovement: (movementId: Long) -> Unit,
) {
    val query = viewModel.queryField.text.toString()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val duplicate by viewModel.duplicateName.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    var sheetName by rememberSaveable { mutableStateOf<String?>(null) }

    // While the create sheet is open, taps on the list are ignored, as the
    // picker ignores them: a tap meant for the sheet would land on the list.
    val startCreating: () -> Unit = {
        if (sheetName == null) {
            lifecycleOwner.ifResumed {
                focusManager.clearFocus()
                viewModel.clearDuplicateName()
                sheetName = query.trim()
            }
        }
    }
    val open: (Long) -> Unit = { movementId ->
        if (sheetName == null) {
            lifecycleOwner.ifResumed {
                focusManager.clearFocus()
                onOpenMovement(movementId)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        AppTopBar(title = "Movements") {
            IconButton(onClick = startCreating) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = "Create movement",
                    tint = Palette.ink,
                )
            }
        }
        // The frame (TlNuC-mmiO) starts the field at the bar's bottom edge.
        SearchField(state = viewModel.queryField, placeholder = "Search movements", topPadding = 0.dp)
        val current = results
        if (current != null) {
            MovementsList(current, viewModel::loggedDay, open)
        }
    }
    sheetName?.let { initialName ->
        NewMovementSheet(
            initialName = initialName,
            duplicate = duplicate,
            onEdit = viewModel::clearDuplicateName,
            onDismiss = { sheetName = null },
            onCreate = { name, kind ->
                lifecycleOwner.ifResumed {
                    viewModel.create(name, kind) { sheetName = null }
                }
            },
            confirmLabel = "Create",
        )
    }
}

@Composable
private fun MovementsList(
    results: MovementsListUiState,
    loggedDay: (MovementUsage) -> String?,
    onOpen: (movementId: Long) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().padding(top = Spacing.s1)) {
        if (results.logged.isNotEmpty()) {
            item {
                SectionLabel("Logged", Modifier.padding(horizontal = Spacing.s4), topPadding = Spacing.s2)
            }
            items(results.logged, key = { it.movement.id }) {
                MovementRow(it, loggedDay(it), onOpen)
            }
        }
        item { SectionLabel("All movements", Modifier.padding(horizontal = Spacing.s4)) }
        items(results.all, key = { it.movement.id }) {
            MovementRow(it, null, onOpen)
        }
    }
}
