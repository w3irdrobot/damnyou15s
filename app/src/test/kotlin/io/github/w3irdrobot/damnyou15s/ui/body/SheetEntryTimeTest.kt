package io.github.w3irdrobot.damnyou15s.ui.body

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val CHICAGO: ZoneId = ZoneId.of("America/Chicago")

private fun chicago(localDateTime: String): Instant = LocalDateTime.parse(localDateTime).atZone(CHICAGO).toInstant()

/** When the entry sheet dates what it saves (D-026), with the clock read at Save. */
class SheetEntryTimeTest {
    // The sheet opens at T0 and Save is tapped at T1, a few minutes later.
    private val opened = chicago("2026-12-01T07:30")
    private val saved = chicago("2026-12-01T07:34:12")

    @Test
    fun aNewEntryTakesTheTimeItIsSaved() {
        assertEquals(saved, sheetEntryTime(original = null, pickedDay = null, zone = CHICAGO, now = saved))
    }

    @Test
    fun aNewEntryOnAPickedDayTakesThatDayAtTheSaveTimeOfDay() {
        val moved = sheetEntryTime(null, LocalDate.of(2026, 11, 28), CHICAGO, now = saved)

        assertEquals(chicago("2026-11-28T07:34:12"), moved)
    }

    @Test
    fun aNewEntryWithTodayPickedTakesTheSaveTime() {
        assertEquals(saved, sheetEntryTime(null, LocalDate.of(2026, 12, 1), CHICAGO, now = saved))
    }

    @Test
    fun anEditKeepsItsTimeWhateverTheClockSays() {
        val original = chicago("2026-11-30T06:05:09")

        assertEquals(original, sheetEntryTime(original, pickedDay = null, zone = CHICAGO, now = saved))
        assertEquals(original, sheetEntryTime(original, pickedDay = null, zone = CHICAGO, now = opened))
    }

    @Test
    fun anEditMovedToAnotherDayKeepsItsTimeOfDay() {
        val original = chicago("2026-11-30T06:05:09")

        val moved = sheetEntryTime(original, LocalDate.of(2026, 11, 20), CHICAGO, now = saved)

        assertEquals(chicago("2026-11-20T06:05:09"), moved)
    }

    @Test
    fun anEveningEditMovedToThisMorningIsStampedAtSave() {
        val original = chicago("2026-11-30T23:00")

        assertEquals(saved, sheetEntryTime(original, LocalDate.of(2026, 12, 1), CHICAGO, now = saved))
    }
}
