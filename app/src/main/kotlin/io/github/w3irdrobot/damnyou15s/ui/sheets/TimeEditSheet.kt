package io.github.w3irdrobot.damnyou15s.ui.sheets

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.data.TimesCheck
import io.github.w3irdrobot.damnyou15s.data.checkWorkoutTimes
import io.github.w3irdrobot.damnyou15s.format.formatDayAndTime
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonTone
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.MarksSheetLanding
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * The edit sheet for a workout's start and end (frame OunOCGvR9A). The two
 * fields open the stock date and time pickers; saving is refused with a
 * message while the end is not after the start or a time is in the future.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeEditSheet(
    startedAt: Instant,
    endedAt: Instant,
    now: Instant,
    zone: ZoneId,
    onDismiss: () -> Unit,
    onSave: (startedAt: Instant, endedAt: Instant) -> Unit,
) {
    var start by remember { mutableStateOf(startedAt) }
    var end by remember { mutableStateOf(endedAt) }
    var picking by remember { mutableStateOf<Which?>(null) }
    var pendingDate by remember { mutableStateOf<LocalDate?>(null) }
    val check = checkWorkoutTimes(start, end, now)
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.surface,
        contentColor = Palette.ink,
        scrimColor = Palette.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Palette.outlineStrong) },
    ) {
        MarksSheetLanding(sheetState)
        Column(
            Modifier
                .fillMaxWidth()
                .tapGuardedWindow(LocalTapGuard.current)
                .padding(start = Spacing.s4, end = Spacing.s4, bottom = Spacing.s4),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            // The frame's sheet titles and the Duration line sit 4 dp in from the fields.
            Text(
                "Start and end time",
                modifier = Modifier.padding(start = Spacing.s1),
                style = MaterialTheme.typography.titleLarge,
            )
            TimeField(label = "Started", value = formatDayAndTime(start, zone), onClick = { picking = Which.START })
            TimeField(label = "Ended", value = formatDayAndTime(end, zone), onClick = { picking = Which.END })
            when (check) {
                TimesCheck.OK -> {
                    Text(
                        "Duration: ${formatDuration(Duration.between(start, end))}",
                        modifier = Modifier.padding(start = Spacing.s1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.inkMuted,
                    )
                }

                TimesCheck.END_NOT_AFTER_START -> {
                    ProblemLine("End must be after start.")
                }

                TimesCheck.IN_THE_FUTURE -> {
                    ProblemLine("Times can't be in the future.")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s3, Alignment.End),
            ) {
                AppButton(text = "Cancel", onClick = onDismiss, tone = ButtonTone.Text)
                AppButton(
                    text = "Save",
                    onClick = { onSave(start, end) },
                    enabled = check == TimesCheck.OK,
                )
            }
        }
    }

    picking?.let { which ->
        DateTimePickers(
            which = which,
            initial = if (which == Which.START) start else end,
            zone = zone,
            pendingDate = pendingDate,
            onDatePicked = { date -> pendingDate = date },
            onCancel = {
                picking = null
                pendingDate = null
            },
            onConfirm = { instant ->
                if (which == Which.START) start = instant else end = instant
                picking = null
                pendingDate = null
            },
        )
    }
}

@Composable
private fun ProblemLine(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = Palette.danger)
}

/** One of the two timestamped fields; tapping it opens the stock date, then time, pickers. */
@Composable
private fun TimeField(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(Palette.surfaceHigh, RoundedCornerShape(topStart = Radius.md, topEnd = Radius.md))
                .drawBehind {
                    val y = size.height - 1.dp.toPx()
                    drawLine(Palette.outlineStrong, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                }.clickable(onClick = onClick)
                .padding(horizontal = Spacing.s4, vertical = Spacing.s2),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = Palette.inkMuted)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = Palette.ink)
    }
}

private enum class Which { START, END }

/**
 * The stock pickers, date first then time. The date picker speaks in UTC
 * milliseconds, so the civil date is converted at the zone's offset.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimePickers(
    which: Which,
    initial: Instant,
    zone: ZoneId,
    pendingDate: LocalDate?,
    onDatePicked: (LocalDate) -> Unit,
    onCancel: () -> Unit,
    onConfirm: (Instant) -> Unit,
) {
    if (pendingDate == null) {
        val initialDate = initial.atZone(zone).toLocalDate()
        val pickerState =
            rememberDatePickerState(
                initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
        DatePickerDialog(
            onDismissRequest = onCancel,
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onDatePicked(
                                Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(),
                            )
                        }
                            ?: onCancel()
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        ) {
            DatePicker(
                state = pickerState,
                modifier = Modifier.tapGuardedWindow(LocalTapGuard.current),
                showModeToggle = false,
            )
        }
    } else {
        val atTime = initial.atZone(zone)
        val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
        val pickerState =
            rememberTimePickerState(initialHour = atTime.hour, initialMinute = atTime.minute, is24Hour = is24Hour)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onCancel,
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = pendingDate.atTime(pickerState.hour, pickerState.minute)
                        // The dial has no seconds: re-picking the minute a time already has keeps it exact.
                        val isUnchanged = picked == atTime.toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
                        onConfirm(if (isUnchanged) initial else picked.atZone(zone).toInstant())
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = onCancel) { Text("Cancel") }
            },
            text = {
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxWidth().tapGuardedWindow(LocalTapGuard.current),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = pickerState)
                }
            },
        )
    }
}
