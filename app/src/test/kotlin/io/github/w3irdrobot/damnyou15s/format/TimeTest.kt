package io.github.w3irdrobot.damnyou15s.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

private val CHICAGO = ZoneId.of("America/Chicago")
private val NOW = Instant.parse("2026-12-01T23:40:00Z")

private fun chicago(localDateTime: String): Instant =
    LocalDateTime
        .parse(localDateTime)
        .atZone(CHICAGO)
        .toInstant()

class TimeTest {
    @Test
    fun elapsedUnderAnHourShowsMinutesAndSeconds() {
        assertEquals("0:07", formatElapsed(Duration.ofSeconds(7)))
        assertEquals("42:18", formatElapsed(Duration.ofMinutes(42).plusSeconds(18)))
    }

    @Test
    fun elapsedOverAnHourShowsHours() {
        assertEquals("1:02:44", formatElapsed(Duration.parse("PT1H2M44S")))
    }

    @Test
    fun durationRoundsToTheNearestMinute() {
        assertEquals("1 hr 3 min", formatDuration(Duration.parse("PT1H2M44S")))
        assertEquals("48 min", formatDuration(Duration.parse("PT48M29S")))
        assertEquals("49 min", formatDuration(Duration.parse("PT48M30S")))
    }

    @Test
    fun durationOfWholeHoursDropsTheMinutes() {
        assertEquals("1 hr", formatDuration(Duration.parse("PT1H0M10S")))
    }

    @Test
    fun timeRangeNamesASharedPeriodOnce() {
        val range = formatTimeRange(chicago("2026-12-01T17:32"), chicago("2026-12-01T18:35"), CHICAGO)

        assertEquals("5:32 to 6:35 PM", range)
    }

    @Test
    fun timeRangeNamesBothPeriodsWhenTheyDiffer() {
        val range = formatTimeRange(chicago("2026-12-01T11:40"), chicago("2026-12-01T12:35"), CHICAGO)

        assertEquals("11:40 AM to 12:35 PM", range)
    }

    @Test
    fun timeRangeEndingOnALaterDayNamesThatDay() {
        val overnight = formatTimeRange(chicago("2026-12-01T18:00"), chicago("2026-12-02T18:30"), CHICAGO)
        val pastMidnight = formatTimeRange(chicago("2026-12-01T23:50"), chicago("2026-12-02T00:10"), CHICAGO)

        assertEquals("6:00 PM to Wed, Dec 2, 6:30 PM", overnight)
        assertEquals("11:50 PM to Wed, Dec 2, 12:10 AM", pastMidnight)
    }

    @Test
    fun clockTimeHasItsPeriod() {
        assertEquals("5:32 PM", formatClockTime(chicago("2026-12-01T17:32"), CHICAGO))
    }

    @Test
    fun dayInTheCurrentYearHasNoYear() {
        assertEquals("Tue, Dec 1", formatDay(chicago("2026-12-01T17:32"), NOW, CHICAGO))
    }

    @Test
    fun dayInAnotherYearHasItsYear() {
        assertEquals("Sun, Nov 30, 2025", formatDay(chicago("2025-11-30T17:32"), NOW, CHICAGO))
    }

    @Test
    fun recentDayLabelsTheCurrentCalendarDayToday() {
        assertEquals("Today", formatRecentDay(chicago("2026-12-01T00:01"), NOW, CHICAGO))
    }

    @Test
    fun recentDayUsesTheWeekdayForYesterday() {
        assertEquals("Mon", formatRecentDay(chicago("2026-11-30T23:59"), NOW, CHICAGO))
    }

    @Test
    fun recentDayUsesTheWeekdaySixDaysAgo() {
        assertEquals("Wed", formatRecentDay(chicago("2026-11-25T09:00"), NOW, CHICAGO))
    }

    @Test
    fun recentDayUsesTheDateSevenDaysAgo() {
        assertEquals("Nov 24", formatRecentDay(chicago("2026-11-24T09:00"), NOW, CHICAGO))
    }

    @Test
    fun recentDayOmitsTheYearForOlderDatesThisYear() {
        assertEquals("Mar 8", formatRecentDay(chicago("2026-03-08T09:00"), NOW, CHICAGO))
    }

    @Test
    fun recentDayIncludesTheYearForDatesInOtherYears() {
        assertEquals("Dec 1, 2025", formatRecentDay(chicago("2025-12-01T09:00"), NOW, CHICAGO))
    }

    @Test
    fun aMovedEntryKeepsItsTimeOfDay() {
        val original = chicago("2026-10-26T07:30")

        val moved = movedToDay(LocalDate.of(2026, 11, 23), original, CHICAGO, NOW)

        assertEquals(chicago("2026-11-23T07:30"), moved)
    }

    @Test
    fun aMoveIntoTheSpringForwardGapLandsPastTheGap() {
        // 02:30 does not exist on 2026-03-08 in Chicago; java.time shifts forward by the gap.
        val original = chicago("2026-01-15T02:30")

        val moved = movedToDay(LocalDate.of(2026, 3, 8), original, CHICAGO, NOW)

        assertEquals(Instant.parse("2026-03-08T08:30:00Z"), moved)
    }

    @Test
    fun aMoveIntoTheFallBackOverlapTakesTheEarlierOffset() {
        // 01:30 exists twice on 2026-11-01 in Chicago; the earlier offset (CDT) wins.
        val original = chicago("2026-10-01T01:30")

        val moved = movedToDay(LocalDate.of(2026, 11, 1), original, CHICAGO, NOW)

        assertEquals(Instant.parse("2026-11-01T06:30:00Z"), moved)
    }

    @Test
    fun confirmingTheSameDayKeepsTheInstantInTheSecondFallBackHour() {
        // The second 01:30 on 2026-11-01 in Chicago (CST) is 07:30Z; rebuilding it from
        // the wall clock would give the first 01:30 (06:30Z), an hour earlier.
        val original = Instant.parse("2026-11-01T07:30:00Z")

        val moved = movedToDay(LocalDate.of(2026, 11, 1), original, CHICAGO, NOW)

        assertEquals(original, moved)
    }

    @Test
    fun anEveningEntryMovedToThisMorningIsStampedNow() {
        // Yesterday's 11 PM entry, moved to today at 9 AM, would land 14 hours ahead.
        val now = chicago("2026-12-01T09:00")
        val original = chicago("2026-11-30T23:00")

        val moved = movedToDay(LocalDate.of(2026, 12, 1), original, CHICAGO, now)

        assertEquals(now, moved)
    }

    @Test
    fun aSpringForwardGapTodayIsNotPushedPastNow() {
        // At 03:10 on 2026-03-08, moving a 02:30 entry to today resolves to 03:30, after now.
        val now = Instant.parse("2026-03-08T08:10:00Z")
        val original = chicago("2026-03-01T02:30")

        val moved = movedToDay(LocalDate.of(2026, 3, 8), original, CHICAGO, now)

        assertEquals(now, moved)
    }

    @Test
    fun monthHeadingSpellsTheMonth() {
        assertEquals("December 2026", formatMonth(YearMonth.of(2026, 12)))
    }

    @Test
    fun entryDaySaysTodayWithTheDate() {
        assertEquals("Today, Tue, Dec 1", formatEntryDay(chicago("2026-12-01T07:30"), NOW, CHICAGO))
    }

    @Test
    fun entryDaySaysYesterdayWithTheDate() {
        assertEquals("Yesterday, Mon, Nov 30", formatEntryDay(chicago("2026-11-30T07:30"), NOW, CHICAGO))
    }

    @Test
    fun entryDayNamesEarlierDaysWithoutAWord() {
        assertEquals("Mon, Nov 23", formatEntryDay(chicago("2026-11-23T07:30"), NOW, CHICAGO))
    }
}
