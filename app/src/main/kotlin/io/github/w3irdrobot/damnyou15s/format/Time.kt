package io.github.w3irdrobot.damnyou15s.format

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale

// The frames are written in US English; formats follow them (D-025).
private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val CLOCK_WITHOUT_PERIOD = DateTimeFormatter.ofPattern("h:mm", Locale.US)
private val DAY = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val DAY_WITH_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L

/** A running clock: "0:07", "42:18", "1:02:44". */
fun formatElapsed(elapsed: Duration): String {
    val totalSeconds = elapsed.seconds.coerceAtLeast(0)
    val totalMinutes = totalSeconds / SECONDS_PER_MINUTE
    val hours = totalMinutes / MINUTES_PER_HOUR
    val minutes = totalMinutes % MINUTES_PER_HOUR
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    if (hours > 0) {
        return "%d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
    }
    return "%d:%02d".format(Locale.US, minutes, seconds)
}

/** A distance or timed set's time, like a clock: "1:45", "9:41", "1:02:44". */
fun formatSetDuration(seconds: Int): String = formatElapsed(Duration.ofSeconds(seconds.toLong()))

/** A finished workout's length to the nearest minute: "48 min", "1 hr 3 min". */
fun formatDuration(duration: Duration): String {
    val totalMinutes = duration.plusSeconds(SECONDS_PER_MINUTE / 2).toMinutes()
    val hours = totalMinutes / MINUTES_PER_HOUR
    val minutes = totalMinutes % MINUTES_PER_HOUR
    return when {
        hours == 0L -> "$minutes min"
        minutes == 0L -> "$hours hr"
        else -> "$hours hr $minutes min"
    }
}

/** "5:32 PM" */
fun formatClockTime(
    instant: Instant,
    zone: ZoneId,
): String = CLOCK.format(instant.atZone(zone))

/**
 * "5:32 to 6:35 PM", naming AM or PM once when both ends share it. An end on
 * a later day names that day, "6:00 PM to Wed, Dec 2, 6:30 PM", so a workout
 * left running overnight does not read as a short one.
 */
fun formatTimeRange(
    start: Instant,
    end: Instant,
    zone: ZoneId,
): String {
    val startTime = start.atZone(zone)
    val endTime = end.atZone(zone)
    if (startTime.toLocalDate() != endTime.toLocalDate()) {
        return "${CLOCK.format(startTime)} to ${DAY.format(endTime)}, ${CLOCK.format(endTime)}"
    }
    val sharesPeriod = startTime.get(ChronoField.AMPM_OF_DAY) == endTime.get(ChronoField.AMPM_OF_DAY)
    val startText = if (sharesPeriod) CLOCK_WITHOUT_PERIOD.format(startTime) else CLOCK.format(startTime)
    return "$startText to ${CLOCK.format(endTime)}"
}

/** "Tue, Dec 1, 5:32 PM", for the start and end fields of the time sheet. */
fun formatDayAndTime(
    instant: Instant,
    zone: ZoneId,
): String {
    val time = instant.atZone(zone)
    return "${DAY.format(time)}, ${CLOCK.format(time)}"
}

/** "Tue, Dec 1", with the year added when it is not the current one. */
fun formatDay(
    instant: Instant,
    now: Instant,
    zone: ZoneId,
): String {
    val day = instant.atZone(zone)
    val isThisYear = day.year == now.atZone(zone).year
    return if (isThisYear) DAY.format(day) else DAY_WITH_YEAR.format(day)
}

/** "December 2026" */
fun formatMonth(month: YearMonth): String = MONTH.format(month)

/**
 * When an entry made at [original] lands once the date picker chooses [day],
 * in [zone]. An unchanged day keeps the instant exactly, so confirming the
 * same date never moves an entry made in a fall-back hour to its other
 * offset. A new day takes the original wall-clock time (D-026); a time in
 * the spring-forward gap resolves to the instant after the gap, and one in
 * the fall-back overlap to the earlier offset, as java.time does. The result
 * is never after [now]: an 11 PM entry moved to today at 9 AM is stamped now
 * rather than in the future.
 */
fun movedToDay(
    day: LocalDate,
    original: Instant,
    zone: ZoneId,
    now: Instant,
): Instant {
    if (day == original.atZone(zone).toLocalDate()) {
        return original
    }
    val moved = day.atTime(original.atZone(zone).toLocalTime()).atZone(zone).toInstant()
    return minOf(moved, now)
}

/**
 * The date row in the body weight sheet: "Today, Tue, Dec 1", "Yesterday, ...",
 * or just "Mon, Nov 30" for anything earlier.
 */
fun formatEntryDay(
    instant: Instant,
    now: Instant,
    zone: ZoneId,
): String {
    val day = instant.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    val label = formatDay(instant, now, zone)
    return when (day) {
        today -> "Today, $label"
        today.minusDays(1) -> "Yesterday, $label"
        else -> label
    }
}

private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.US)
private val MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val MONTH_DAY_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/** The picker shows a weekday for the past few days, then a calendar date. */
fun formatRecentDay(
    instant: Instant,
    now: Instant,
    zone: ZoneId,
): String {
    val used = instant.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    return when {
        used == today -> "Today"
        !used.isBefore(today.minusDays(6)) && used.isBefore(today) -> WEEKDAY.format(used)
        used.year == today.year -> MONTH_DAY.format(used)
        else -> MONTH_DAY_YEAR.format(used)
    }
}
