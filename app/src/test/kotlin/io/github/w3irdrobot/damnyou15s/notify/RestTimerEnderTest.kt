package io.github.w3irdrobot.damnyou15s.notify

import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.RestTimerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private val START: Instant = Instant.parse("2026-12-04T18:00:00Z")

private class TestClock(
    var now: Instant,
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this
}

/** The alarm and the ticker can both reach zero; only one may vibrate. */
class RestTimerEnderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val clock = TestClock(START)

    @After
    fun closeDataStore() {
        scope.cancel()
    }

    @Test
    fun onlyTheCallThatEndsTheRestVibrates() =
        runBlocking {
            val store = RestTimerStore.open(folder.newFile("rest.preferences_pb"), scope)
            store.replace(
                RestTimerState(
                    workoutId = 1,
                    endsAt = START.plusSeconds(120),
                    durationSeconds = 120,
                    phase = RestPhase.RUNNING,
                ),
            )
            val endedWorkouts = mutableListOf<Long>()
            val ender =
                RestTimerEnder(store, clock) { workoutId ->
                    endedWorkouts += workoutId
                }

            clock.now = START.plusSeconds(119)
            assertFalse(ender.endIfDue(workoutId = 1))
            assertEquals(emptyList<Long>(), endedWorkouts)

            clock.now = START.plusSeconds(120)
            assertTrue(ender.endIfDue(workoutId = 1))
            assertFalse(ender.endIfDue(workoutId = 1))

            assertEquals(listOf(1L), endedWorkouts)
            assertEquals(RestPhase.OVER, store.state.first()?.phase)
        }
}
