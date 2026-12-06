package io.github.w3irdrobot.damnyou15s.ui.strengthlog

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.data.strengthlog.ImportPlan
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.formatCount
import io.github.w3irdrobot.damnyou15s.format.formatCounted
import io.github.w3irdrobot.damnyou15s.format.movementKindLabel
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.MarksScreenChanges
import io.github.w3irdrobot.damnyou15s.ui.components.SectionLabel
import io.github.w3irdrobot.damnyou15s.ui.components.SegmentedChoice
import io.github.w3irdrobot.damnyou15s.ui.ifResumed
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

internal const val IMPORT_TITLE = "Import from StrengthLog"
private val ROW_HEIGHT = 52.dp
private val PROGRESS_ALIGNMENT = BiasAlignment(horizontalBias = 0f, verticalBias = -0.14f)

@Composable
internal fun StrengthLogScreen(
    viewModel: StrengthLogViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            pickerOpen = false
            if (uri != null) {
                viewModel.open(uri)
            }
        }
    val chooseFile = {
        lifecycle.ifResumed {
            if (!pickerOpen) {
                pickerOpen = true
                // Some providers report CSV as plain text or binary. The header identifies the export.
                picker.launch(arrayOf("*/*"))
            }
        }
    }

    val importing = state is ImportScreenState.Importing
    val showBack = !importing && state !is ImportScreenState.Done
    BackHandler(enabled = importing) {}
    // Each step replaces the screen's content in place, with new buttons
    // under the finger, so moving to another step is a screen change for the
    // app's double-tap rule. A unit switch on the preview stays one step.
    key(state::class) { MarksScreenChanges() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(title = IMPORT_TITLE, onBack = onBack.takeIf { showBack })
        when (val current = state) {
            ImportScreenState.Intro -> {
                Intro(chooseFile)
            }

            ImportScreenState.Reading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is ImportScreenState.Preview -> {
                Preview(
                    current,
                    onSelectUnit = { lifecycle.ifResumed { viewModel.selectUnit(it) } },
                    onCancel = onBack,
                    onConfirm = { lifecycle.ifResumed { viewModel.confirm() } },
                )
            }

            is ImportScreenState.Importing -> {
                Progress(current)
            }

            is ImportScreenState.Done -> {
                Done(current.plan, chooseFile, onBack)
            }

            is ImportScreenState.Unreadable -> {
                Failure(
                    title = "That file couldn't be read",
                    message = "${current.name} doesn't look like a StrengthLog export. Nothing was imported.",
                    reason = current.reason,
                    hint = "Pick the workouts or body measurements CSV that StrengthLog saved.",
                    onChooseFile = chooseFile,
                )
            }

            ImportScreenState.SaveFailed -> {
                Failure(
                    title = "Import couldn't be saved",
                    message = "Nothing was imported.",
                    hint = "Choose the file again to retry.",
                    onChooseFile = chooseFile,
                )
            }
        }
    }
}

@Composable
private fun Intro(onChooseFile: () -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.s6),
        verticalArrangement = Arrangement.spacedBy(Spacing.s6),
    ) {
        ImportParagraph(
            "StrengthLog exports two CSV files: one with your workouts and one with body measurements. " +
                "Import them one at a time, in either order.",
        )
        ImportParagraph(
            "You'll see what was found before anything is saved, and importing the same file twice adds nothing new.",
        )
        AppButton("Choose a file", onChooseFile, Modifier.fillMaxWidth(), size = ButtonSize.Large)
    }
}

@Composable
private fun Failure(
    title: String,
    message: String,
    hint: String,
    onChooseFile: () -> Unit,
    reason: String? = null,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.s6),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Palette.danger)
        ImportParagraph(message)
        reason?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted) }
        ImportParagraph(hint)
        AppButton(
            "Choose another file",
            onChooseFile,
            Modifier.fillMaxWidth().padding(top = Spacing.s1),
            size = ButtonSize.Large,
        )
    }
}

@Composable
private fun Preview(
    preview: ImportScreenState.Preview,
    onSelectUnit: (WeightUnit) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val plan = preview.plan
    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.s4)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = Spacing.s3, bottom = Spacing.s4),
        ) {
            item {
                ImportCaption(preview.name, Modifier.padding(start = Spacing.s2, bottom = Spacing.s3))
                val counts =
                    when (plan) {
                        is ImportPlan.Workouts -> listOf("Workouts" to plan.count, "Sets" to plan.setCount)
                        is ImportPlan.Measurements -> listOf("Body weight entries" to plan.count)
                    }
                CountCard(counts + ("Already imported, skipped" to plan.skipped))
            }
            when (plan) {
                is ImportPlan.Workouts -> {
                    item {
                        SectionLabel("Weights in this file are in")
                        SegmentedChoice(WeightUnit.entries, plan.unit, WeightUnit::label, onSelectUnit)
                    }
                    if (plan.newMovements.isNotEmpty()) {
                        item {
                            val names = formatCounted(plan.newMovements.size, "name")
                            val verb =
                                if (plan.newMovements.size == 1) {
                                    "will be added as your own movement"
                                } else {
                                    "will be added as your own movements"
                                }
                            SectionLabel("$names $verb")
                        }
                        items(plan.newMovements) { movement ->
                            ImportRow(movement.name, movementKindLabel(movement.kind))
                        }
                    }
                }

                is ImportPlan.Measurements -> {
                    item {
                        ImportCaption(
                            "Only body weight is brought in. Other measurements in the file are left out.",
                            Modifier.padding(horizontal = Spacing.s2, vertical = Spacing.s4),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
        ) {
            AppButton("Cancel", onCancel, tone = ButtonTone.Outlined, size = ButtonSize.Large)
            AppButton(
                text = "Import ${itemCount(plan, plan.count)}",
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                size = ButtonSize.Large,
                enabled = plan.count > 0,
            )
        }
    }
}

@Composable
private fun Progress(state: ImportScreenState.Importing) {
    Box(Modifier.fillMaxSize().padding(horizontal = Spacing.s6), contentAlignment = PROGRESS_ALIGNMENT) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s3)) {
            Text("Importing", style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(
                progress = { state.completed.toFloat() / state.plan.count },
                modifier = Modifier.fillMaxWidth(),
                color = Palette.accent,
                trackColor = Palette.outline,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            ImportParagraph("${formatCount(state.completed)} of ${itemCount(state.plan, state.plan.count)}")
            ImportCaption("Keep the app open until this finishes.")
        }
    }
}

@Composable
private fun Done(
    plan: ImportPlan,
    onChooseFile: () -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.s4)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = Spacing.s6),
            verticalArrangement = Arrangement.spacedBy(Spacing.s3),
        ) {
            Text(
                "Import finished",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = Spacing.s2),
            )
            when (plan) {
                is ImportPlan.Workouts -> {
                    val counts =
                        listOf(
                            "Workouts added" to plan.count,
                            "Sets added" to plan.setCount,
                            "Movements created" to plan.newMovements.size,
                        )
                    CountCard(counts)
                    ImportCaption(
                        "Have the body measurements file too? Import it next.",
                        Modifier.padding(horizontal = Spacing.s2, vertical = Spacing.s1),
                    )
                }

                is ImportPlan.Measurements -> {
                    CountCard(listOf("Body weight entries added" to plan.count))
                    ImportCaption(
                        "Have the workouts file too? Import it next.",
                        Modifier.padding(horizontal = Spacing.s2, vertical = Spacing.s1),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
        ) {
            AppButton(
                "Import another file",
                onChooseFile,
                tone = ButtonTone.Outlined,
                size = ButtonSize.Large,
            )
            AppButton("Done", onDone, Modifier.weight(1f), size = ButtonSize.Large)
        }
    }
}

@Composable
private fun CountCard(counts: List<Pair<String, Int>>) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Palette.surface, RoundedCornerShape(Radius.lg))
            .padding(horizontal = Spacing.s2, vertical = Spacing.s1),
    ) {
        for ((label, value) in counts) {
            ImportRow(label, formatCount(value))
        }
    }
}

@Composable
private fun ImportRow(
    label: String,
    value: String,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT).padding(horizontal = Spacing.s2, vertical = Spacing.s2),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f),
        )
        ImportCaption(value)
    }
}

@Composable
private fun ImportParagraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Palette.inkMuted)
}

@Composable
private fun ImportCaption(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
}

private fun itemCount(
    plan: ImportPlan,
    value: Int,
): String =
    when (plan) {
        is ImportPlan.Workouts -> formatCounted(value, "workout")
        is ImportPlan.Measurements -> formatCounted(value, "entry", plural = "entries")
    }
