package io.github.w3irdrobot.damnyou15s.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

private val NOW: Instant = Instant.parse("2026-12-04T18:00:00Z")

class RestTimerStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun closeDataStore() {
        scope.cancel()
    }

    private fun store() = RestTimerStore.open(folder.newFile("rest.preferences_pb"), scope)

    private fun runningRest(workoutId: Long = 1) =
        RestTimerState(
            workoutId = workoutId,
            endsAt = NOW.plusSeconds(120),
            durationSeconds = 120,
            phase = RestPhase.RUNNING,
        )

    @Test
    fun theEndTimestampSurvivesInTheStore() =
        runBlocking {
            val store = store()
            val rest = runningRest()
            store.replace(rest)

            assertEquals(rest, store.state.first())
        }

    @Test
    fun aDelayedStartFromAnOlderWorkoutDoesNotReplaceANewerRest() =
        runBlocking {
            val store = store()
            val newer = runningRest(workoutId = 20)
            store.replace(newer)

            store.replace(runningRest(workoutId = 10).copy(endsAt = NOW.plusSeconds(30)))

            assertEquals(newer, store.state.first())
        }

    @Test
    fun aNewSetInTheSameWorkoutReplacesTheOldRest() =
        runBlocking {
            val store = store()
            store.replace(runningRest(workoutId = 20))
            val restarted = runningRest(workoutId = 20).copy(endsAt = NOW.plusSeconds(180))

            store.replace(restarted)

            assertEquals(restarted, store.state.first())
        }

    @Test
    fun adjustChangesOnlyTheNamedRunningRest() =
        runBlocking {
            val store = store()
            store.replace(runningRest(workoutId = 1))

            val adjusted = store.adjust(workoutId = 1, deltaSeconds = 30)

            assertEquals(NOW.plusSeconds(150), adjusted?.endsAt)
            assertEquals(150, adjusted?.durationSeconds)
            assertEquals(adjusted, store.state.first())
            assertNull(store.adjust(workoutId = 2, deltaSeconds = 30))
            assertEquals(adjusted, store.state.first())
        }

    @Test
    fun aDueRestMovesToOverExactlyOnce() =
        runBlocking {
            val store = store()
            store.replace(runningRest())

            assertNull(store.markOverIfDue(workoutId = 1, now = NOW.plusSeconds(119)))
            val ended = store.markOverIfDue(workoutId = 1, now = NOW.plusSeconds(120))
            val second = store.markOverIfDue(workoutId = 1, now = NOW.plusSeconds(121))

            assertEquals(RestPhase.OVER, ended?.phase)
            assertNull(second)
            assertEquals(RestPhase.OVER, store.state.first()?.phase)
            assertEquals(NOW.plusSeconds(120), store.state.first()?.endsAt)
        }

    @Test
    fun skipClearsOnlyTheRestItNames() =
        runBlocking {
            val store = store()
            val rest = runningRest(workoutId = 1)
            store.replace(rest)

            store.clearWorkout(workoutId = 2)
            assertEquals(rest, store.state.first())

            store.clearWorkout(workoutId = 1)
            assertNull(store.state.first())
        }

    @Test
    fun anUnfinishedRestCanStillBeReadAfterItsEnd() =
        runBlocking {
            val store = store()
            val rest = runningRest().copy(endsAt = NOW.minusSeconds(5))
            store.replace(rest)

            val readBack = store.state.first()
            assertEquals(rest, readBack)
            assertTrue(readBack != null && !NOW.isBefore(readBack.endsAt))
        }
}
