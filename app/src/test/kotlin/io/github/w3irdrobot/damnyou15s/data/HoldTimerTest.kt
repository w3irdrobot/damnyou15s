package io.github.w3irdrobot.damnyou15s.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private val START: Instant = Instant.parse("2026-12-10T18:00:00Z")
private const val WORKOUT_ID = 7L
private const val ENTRY_ID = 3L

private class SteppedClock(
    var now: Instant,
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this
}

/** A timed set's countdown (D-036): its arithmetic and the store the service writes it to. */
class HoldTimerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = SteppedClock(START)
    private val math = HoldTimerMath(clock)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun closeDataStore() {
        scope.cancel()
    }

    private fun store() = HoldTimerStore.open(folder.newFile("timers.preferences_pb"), scope)

    @Test
    fun aNewHoldReadsItsWholeTargetAndCountsDownInWholeSeconds() {
        val hold = math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 105)

        assertEquals(105, math.remainingSeconds(hold))
        clock.now = START.plusMillis(32_400)
        assertEquals(73, math.remainingSeconds(hold))
        assertFalse(math.isDue(hold))
        clock.now = START.plusSeconds(105)
        assertEquals(0, math.remainingSeconds(hold))
        assertTrue(math.isDue(hold))
    }

    @Test
    fun timeHeldAndTimeLeftAlwaysAddUpToTheTarget() {
        val hold = math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 105)
        clock.now = START.plusMillis(72_600)

        // 32.4 s left shows as 0:33, so 1:12 counts as held.
        assertEquals(33, math.remainingSeconds(hold))
        assertEquals(72, math.heldSeconds(hold))
    }

    @Test
    fun pausingFreezesTheTimeLeftAndResumingPushesTheEndBack() =
        runBlocking {
            val store = store()
            store.replace(math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 60))

            val paused = requireNotNull(store.pause(WORKOUT_ID, START.plusSeconds(20)))
            clock.now = START.plusSeconds(500)
            assertEquals(HoldPhase.PAUSED, paused.phase)
            assertEquals(40, math.remainingSeconds(paused))
            assertFalse(math.isDue(paused))

            val resumed = requireNotNull(store.resume(WORKOUT_ID, clock.now))
            assertEquals(HoldPhase.RUNNING, resumed.phase)
            assertEquals(START.plusSeconds(540), resumed.endsAt)
            assertEquals(resumed, store.state.first())
        }

    @Test
    fun onlyOneCallerMakesADueHoldRing() =
        runBlocking {
            val store = store()
            store.replace(math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 60))

            assertNull("rang before zero", store.markRingingIfDue(WORKOUT_ID, START.plusSeconds(59)))
            val ringing = store.markRingingIfDue(WORKOUT_ID, START.plusSeconds(60))
            assertEquals(HoldPhase.RINGING, ringing?.phase)
            assertNull("rang twice", store.markRingingIfDue(WORKOUT_ID, START.plusSeconds(61)))
        }

    @Test
    fun doneKeepsTheTimeHeldAndNeverMoreThanTheTarget() =
        runBlocking {
            val store = store()
            val hold = math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 60)
            store.replace(hold)

            val early = requireNotNull(store.stop(WORKOUT_ID, START.plusSeconds(25)))
            assertEquals(HoldPhase.STOPPED, early.phase)
            assertEquals(25, math.heldSeconds(early, START.plusSeconds(999)))

            store.replace(hold)
            val late = requireNotNull(store.stop(WORKOUT_ID, START.plusSeconds(90)))
            assertEquals(60, math.heldSeconds(late, START.plusSeconds(999)))
        }

    @Test
    fun aHoldIsOnlyChangedForItsOwnWorkout() =
        runBlocking {
            val store = store()
            val newer = math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 60)
            store.replace(newer)

            store.replace(math.start(WORKOUT_ID - 1, ENTRY_ID, durationSeconds = 30))
            assertNull(store.pause(WORKOUT_ID - 1, START.plusSeconds(5)))
            store.clearWorkout(WORKOUT_ID - 1)
            assertEquals(newer, store.state.first())

            store.clearWorkout(WORKOUT_ID)
            assertNull(store.state.first())
        }

    @Test
    fun aTimedOutRingClearsOnlyTheHoldItRangFor() =
        runBlocking {
            val store = store()
            store.replace(math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 60))
            val ringing = requireNotNull(store.markRingingIfDue(WORKOUT_ID, START.plusSeconds(60)))
            val next = math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 45)
            store.replace(next)

            store.clearIfStill(ringing)

            assertEquals(next, store.state.first())
        }

    @Test
    fun theHoldAndTheRestShareTheirFileWithoutTouchingEachOther() =
        runBlocking {
            val data = openTimerDataStore(folder.newFile("shared.preferences_pb"), scope)
            val rests = RestTimerStore(data)
            val holds = HoldTimerStore(data)
            val rest = RestTimerMath(clock).start(WORKOUT_ID, durationSeconds = 90)
            rests.replace(rest)

            holds.replace(math.start(WORKOUT_ID, ENTRY_ID, durationSeconds = 60))
            holds.clearWorkout(WORKOUT_ID)

            assertEquals(rest, rests.state.first())
        }
}
