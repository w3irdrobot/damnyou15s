package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PLANK = "Plank"
private const val RING_WAIT_MILLIS = 15_000L

/** A timed set's countdown through the real app and service (D-036). */
@RunWith(AndroidJUnit4::class)
class HoldTimerTest {
    @get:Rule
    val compose = createAppRule()

    private val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container

    @Test
    fun theCountdownRingsAtZeroUntilSilenced() {
        compose.startWorkout()
        compose.addMovement(PLANK)
        compose.onNodeWithText("Start").assertIsNotEnabled()

        compose.typeKeys("Time", "3")
        compose.clickWhenStill(compose.onNodeWithText("Start"))
        compose.waitForText("TIMER")
        compose.waitForText("TIME'S UP", timeoutMillis = RING_WAIT_MILLIS)
        assertEquals(HoldPhase.RINGING, runBlocking { container.holdTimerStore.state.first() }?.phase)

        compose.clickWhenStill(compose.onNodeWithText("Silence"))

        compose.waitForText("Start")
        compose.waitUntil(WAIT_MILLIS) { runBlocking { container.holdTimerStore.state.first() } == null }
        assertNull(runBlocking { container.holdTimerStore.state.first() })
    }

    @Test
    fun doneBeforeZeroLogsTheTimeHeld() {
        compose.startWorkout()
        compose.addMovement(PLANK)
        compose.typeKeys("Time", "100")
        compose.clickWhenStill(compose.onNodeWithText("Start"))
        compose.waitForText("TIMER")
        Thread.sleep(HELD_MILLIS)

        compose.clickWhenStill(compose.onNodeWithText("Done"))
        compose.waitForText("Start")
        compose.waitUntil(WAIT_MILLIS) { compose.fieldText("Time") != "100" }
        compose.logSet(1)

        val held = runBlocking { container.workoutRepository.activeSets() }.single().durationSeconds
        assertTrue("logged $held s for about three held", held != null && held in 2..6)
    }

    private companion object {
        const val HELD_MILLIS = 3_000L
    }
}
