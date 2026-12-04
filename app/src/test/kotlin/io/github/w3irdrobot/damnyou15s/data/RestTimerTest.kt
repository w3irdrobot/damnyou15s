package io.github.w3irdrobot.damnyou15s.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private val START: Instant = Instant.parse("2026-12-04T18:00:00Z")

private class MutableClock(
    var now: Instant,
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this
}

/** The countdown arithmetic, with the clock the service uses injected. */
class RestTimerTest {
    private val clock = MutableClock(START)
    private val math = RestTimerMath(clock)

    @Test
    fun aNewRestEndsOneDefaultAfterNow() {
        val rest = math.start(workoutId = 7, durationSeconds = 120)

        assertEquals(START.plusSeconds(120), rest.endsAt)
        assertEquals(120, rest.durationSeconds)
        assertEquals(RestPhase.RUNNING, rest.phase)
        assertEquals(120, math.remainingSeconds(rest))
        assertEquals(1f, math.remainingFraction(rest))
    }

    @Test
    fun remainingRoundsUpUntilAWholeSecondHasPassed() {
        val rest = math.start(workoutId = 7, durationSeconds = 120)

        clock.now = START.plusMillis(1)
        assertEquals(120, math.remainingSeconds(rest))

        clock.now = START.plusSeconds(1)
        assertEquals(119, math.remainingSeconds(rest))
        assertEquals(START.plusSeconds(120), rest.endsAt)
    }

    @Test
    fun aTickFromJustBeforeTheStartNeverShowsMoreThanTheDuration() {
        val rest = math.start(workoutId = 7, durationSeconds = 120)
        clock.now = START.minusMillis(500)

        assertEquals(120, math.remainingSeconds(rest))
        assertEquals(1f, math.remainingFraction(rest))
    }

    @Test
    fun theFrameShowsOneFortyTwoAfterEighteenSeconds() {
        val rest = math.start(workoutId = 7, durationSeconds = 120)
        clock.now = START.plusSeconds(18)

        assertEquals(102, math.remainingSeconds(rest))
        assertEquals(0.85f, math.remainingFraction(rest), 0.0001f)
    }

    @Test
    fun plusAndMinusThirtyAdjustBothTheEndAndTheProgressTotal() {
        val rest = math.start(workoutId = 7, durationSeconds = 120)
        clock.now = START.plusSeconds(30)

        val longer = rest.withAdjustment(30)
        assertEquals(START.plusSeconds(150), longer.endsAt)
        assertEquals(150, longer.durationSeconds)
        assertEquals(120, math.remainingSeconds(longer))
        assertEquals(0.8f, math.remainingFraction(longer), 0.0001f)

        val shorter = longer.withAdjustment(-30)
        assertEquals(START.plusSeconds(120), shorter.endsAt)
        assertEquals(120, shorter.durationSeconds)
        assertEquals(90, math.remainingSeconds(shorter))
    }

    @Test
    fun subtractingPastZeroMakesTheRestDueRatherThanNegative() {
        val rest = math.start(workoutId = 7, durationSeconds = 20)
        clock.now = START

        val ended = rest.withAdjustment(-30)

        assertTrue(ended.endsAt.isBefore(START))
        assertEquals(0, math.remainingSeconds(ended))
        assertEquals(0f, math.remainingFraction(ended))
        assertTrue(math.isDue(ended))
        assertFalse(math.isDue(rest))
    }

    @Test
    fun restIsDueExactlyAtItsEnd() {
        val rest = math.start(workoutId = 7, durationSeconds = 120)

        clock.now = START.plusSeconds(119)
        assertFalse(math.isDue(rest))

        clock.now = START.plusSeconds(120)
        assertTrue(math.isDue(rest))
    }
}
