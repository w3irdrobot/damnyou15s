package io.github.w3irdrobot.damnyou15s.ui.components

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private val NOW = Instant.parse("2026-12-01T18:00:00Z")

/** A clock the test moves by hand. */
private class TestClock(
    var now: Instant,
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this
}

@OptIn(ExperimentalCoroutinesApi::class)
class UndoTrackerTest {
    private val clock = TestClock(NOW)
    private lateinit var scope: CoroutineScope
    private lateinit var undo: UndoTracker

    @Before
    fun setUp() {
        scope = CoroutineScope(UnconfinedTestDispatcher())
        undo = UndoTracker(scope, clock)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun anOfferCountsDownByTheClockNotByTheScreen() {
        undo.track("Workout deleted") {}
        val pending = undo.pending.value!!

        clock.now = NOW.plusSeconds(2)
        assertEquals(UNDO_WINDOW.minusSeconds(2), undo.timeLeft(pending))

        // The window ran while the screen was away; a return after it shows nothing.
        clock.now = NOW.plus(UNDO_WINDOW).plusSeconds(60)
        assertEquals(Duration.ZERO, undo.timeLeft(pending))
    }

    @Test
    fun aNewDeleteMakesTheOlderOfferFinal() {
        undo.track("Workout deleted") {}
        undo.track("Set 1 deleted") {}
        assertEquals("Set 1 deleted", undo.pending.value!!.message)
    }

    @Test
    fun anExpiredOfferRestoresNothing() {
        var restored = 0
        undo.track("Workout deleted") { restored++ }
        clock.now = NOW.plus(UNDO_WINDOW).plusMillis(1)

        undo.undo()

        assertEquals(0, restored)
        assertNull(undo.pending.value)
    }

    @Test
    fun undoRunsTheRestoreOnce() {
        var restored = 0
        undo.track("Workout deleted") { restored++ }

        undo.undo()
        undo.undo()

        assertEquals(1, restored)
        assertNull(undo.pending.value)
    }

    @Test
    fun clearEndsTheOfferWithoutRestoring() {
        var restored = 0
        undo.track("Workout deleted") { restored++ }

        undo.clear()
        undo.undo()

        assertEquals(0, restored)
    }

    @Test
    fun aReleaseNeverRunsAheadOfTheRestore() {
        val scope = TestScope(UnconfinedTestDispatcher())
        val gated = UndoTracker(scope, clock)
        val gate = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        gated.track("Set 1 deleted", onGone = { order.add("gone") }) {
            gate.await()
            order.add("restored")
        }

        gated.undo()
        // The restore is still mid-flight, so the offer still holds what it deleted.
        assertEquals(emptyList<String>(), order)

        gate.complete(Unit)
        scope.advanceUntilIdle()
        assertEquals(listOf("restored", "gone"), order)
    }

    @Test
    fun theWindowEndingReleasesWhatTheOfferHeld() {
        val scope = TestScope(UnconfinedTestDispatcher())
        val expiring = UndoTracker(scope, clock)
        var gone = 0
        expiring.track("Workout deleted", onGone = { gone++ }) {}

        // The window passes with no screen up to dismiss the snackbar.
        scope.advanceTimeBy(UNDO_WINDOW.toMillis() + 1)

        assertNull(expiring.pending.value)
        assertEquals(1, gone)
    }

    @Test
    fun anUndoTappedPastTheWindowReleasesWithoutRestoring() {
        var gone = 0
        var restored = 0
        undo.track("Workout deleted", onGone = { gone++ }) { restored++ }
        clock.now = NOW.plus(UNDO_WINDOW).plusMillis(1)

        undo.undo()

        assertEquals(0, restored)
        assertEquals(1, gone)
    }
}
