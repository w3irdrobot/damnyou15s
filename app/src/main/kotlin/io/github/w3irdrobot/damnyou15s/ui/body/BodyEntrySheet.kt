package io.github.w3irdrobot.damnyou15s.ui.body

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.format.Typed
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.formatEntryDay
import io.github.w3irdrobot.damnyou15s.format.gramsToWeightText
import io.github.w3irdrobot.damnyou15s.format.movedToDay
import io.github.w3irdrobot.damnyou15s.format.readWeight
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.CommaAsDecimalPoint
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksSheetLanding
import io.github.w3irdrobot.damnyou15s.ui.components.NumberField
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * The add/edit sheet from frame CGpDS8MX6d: a weight field, focused with the
 * keypad up when the sheet opens, a date row that opens the stock date picker,
 * and Delete (only when editing) next to Save. A new entry takes the time it
 * is saved; an edit keeps its time of day, and the date picker moves only the
 * date (D-026, see [sheetEntryTime]). No entry is dated after [currentTime]:
 * later days cannot be picked, and a time later today is pulled back to now.
 * What is typed and picked survives a rotation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyEntrySheet(
    initial: BodyEntryRow?,
    unit: WeightUnit,
    zone: ZoneId,
    currentTime: () -> Instant,
    onDismiss: () -> Unit,
    onSave: (weightGrams: Int, measuredAt: Instant) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val initialText = initial?.let { gramsToWeightText(it.weightGrams, unit) } ?: ""
    val weightState = rememberTextFieldState(initialText)
    // Null until the date picker chooses a day.
    var pickedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    // One Save or Delete per opened sheet; a second tap in the same frame is ignored.
    var actionTaken by remember { mutableStateOf(false) }
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val weightText = weightState.text.toString()
    val typed = readWeight(weightText, unit)
    val problem = (typed as? Typed.Invalid)?.problem
    val weightGrams = sheetWeightGrams(typed, weightText, initial, initialText)
    val entryTime = { sheetEntryTime(initial?.measuredAt, pickedDay, zone, currentTime()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.surface,
        contentColor = Palette.ink,
        scrimColor = Palette.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Palette.outlineStrong) },
    ) {
        MarksSheetLanding(sheetState)
        EntryForm(
            weightState = weightState,
            unit = unit,
            weightProblem = problem,
            dateText = formatEntryDay(entryTime(), currentTime(), zone),
            onPickDate = { showDatePicker = true },
            onDelete =
                onDelete?.let { delete ->
                    {
                        if (!actionTaken) {
                            actionTaken = true
                            delete()
                        }
                    }
                },
            onSave = {
                if (!actionTaken && weightGrams != null) {
                    actionTaken = true
                    // Read the clock now, so a new entry takes the time it is saved.
                    onSave(weightGrams, entryTime())
                }
            },
            canSave = weightGrams != null && !actionTaken,
            modifier = Modifier.tapGuardedWindow(LocalTapGuard.current),
        )
    }

    if (showDatePicker) {
        // Read the clock when the picker opens, so a sheet left open past midnight can pick the new today.
        val now = remember { currentTime() }
        EntryDatePicker(
            day = entryTime().atZone(zone).toLocalDate(),
            lastDay = now.atZone(zone).toLocalDate(),
            onPick = { day -> pickedDay = day },
            onClose = { showDatePicker = false },
        )
    }
}

/**
 * When the sheet's entry is dated, read at [now]: a new entry ([original]
 * null) takes [now], or the [pickedDay] at now's time of day; an edit keeps
 * [original], or moves it to the [pickedDay] at its own time of day (D-026).
 * Never after [now] (see [movedToDay]).
 */
internal fun sheetEntryTime(
    original: Instant?,
    pickedDay: LocalDate?,
    zone: ZoneId,
    now: Instant,
): Instant {
    val base = original ?: now
    return if (pickedDay == null) base else movedToDay(pickedDay, base, zone, now)
}

/**
 * The grams to save, or null while the text is not a weight. An untouched
 * edit keeps the stored grams, so a date-only edit can never rewrite them
 * through the rounded display in either unit (D-026: the weight stays what
 * was stored); [typed] is [text] read in the unit the sheet shows.
 */
internal fun sheetWeightGrams(
    typed: Typed<Int>,
    text: String,
    initial: BodyEntryRow?,
    initialText: String,
): Int? =
    if (initial != null && text == initialText) {
        initial.weightGrams
    } else {
        (typed as? Typed.Value)?.value
    }

@Composable
private fun EntryForm(
    weightState: TextFieldState,
    unit: WeightUnit,
    weightProblem: String?,
    dateText: String,
    onPickDate: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: () -> Unit,
    canSave: Boolean,
    modifier: Modifier = Modifier,
) {
    val weightFocus = remember { FocusRequester() }
    val windowInfo = LocalWindowInfo.current
    val keyboard = LocalSoftwareKeyboardController.current
    // As drawn: the sheet opens with the weight selected and the keypad up. The sheet is its own
    // window; a keypad asked for before that window has focus is dropped on a slow device, so wait.
    LaunchedEffect(weightFocus) {
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        weightFocus.requestFocus()
        keyboard?.show()
    }
    Column(
        modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s3),
        verticalArrangement = Arrangement.spacedBy(Spacing.s3),
    ) {
        Text("Body weight", style = MaterialTheme.typography.titleLarge)
        NumberField(
            label = "Weight",
            state = weightState,
            unit = unit.label,
            keyboardType = KeyboardType.Decimal,
            error = weightProblem,
            inputTransformation = CommaAsDecimalPoint,
            focusRequester = weightFocus,
        )
        DateRow(value = dateText, onClick = onPickDate)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onDelete != null) {
                AppButton("Delete", onClick = onDelete, tone = ButtonTone.Danger)
            }
            Spacer(Modifier.weight(1f))
            AppButton("Save", onClick = onSave, enabled = canSave)
        }
    }
}

/** The stock date picker on [day]; days after [lastDay] cannot be picked, so no entry is dated in the future. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDatePicker(
    day: LocalDate,
    lastDay: LocalDate,
    onPick: (LocalDate) -> Unit,
    onClose: () -> Unit,
) {
    val pickerState =
        rememberDatePickerState(
            initialSelectedDateMillis = day.toPickerMillis(),
            selectableDates = UpTo(lastDay),
        )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    val picked = pickerState.selectedDateMillis?.let(::pickerMillisToDate)
                    if (picked != null && !picked.isAfter(lastDay)) {
                        onPick(picked)
                    }
                    onClose()
                },
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) {
                Text("Cancel")
            }
        },
    ) {
        DatePicker(state = pickerState, modifier = Modifier.tapGuardedWindow(LocalTapGuard.current))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private class UpTo(
    private val lastDay: LocalDate,
) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = !pickerMillisToDate(utcTimeMillis).isAfter(lastDay)

    override fun isSelectableYear(year: Int): Boolean = year <= lastDay.year
}

// The date picker speaks in UTC midnights, whatever the zone; these convert at the boundary.
private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun pickerMillisToDate(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

private val DATE_UNDERLINE_WIDTH = 2.dp

/** The date row: a label over the value, with the same shape as a NumberField, opening the date picker. */
@Composable
private fun DateRow(
    value: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .background(Palette.surfaceHigh, RoundedCornerShape(topStart = Radius.md, topEnd = Radius.md))
            .drawBehind {
                drawLine(
                    Palette.outlineStrong,
                    start = Offset(0f, size.height - DATE_UNDERLINE_WIDTH.toPx() / 2),
                    end = Offset(size.width, size.height - DATE_UNDERLINE_WIDTH.toPx() / 2),
                    strokeWidth = DATE_UNDERLINE_WIDTH.toPx(),
                )
            }.padding(start = Spacing.s4, end = Spacing.s4, top = Spacing.s2, bottom = Spacing.s3),
    ) {
        Text("Date", style = MaterialTheme.typography.bodyMedium, color = Palette.inkMuted)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = Palette.ink)
    }
}
