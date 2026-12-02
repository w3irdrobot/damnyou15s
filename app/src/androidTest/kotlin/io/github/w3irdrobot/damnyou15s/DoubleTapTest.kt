package io.github.w3irdrobot.damnyou15s

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

private const val DIPS = "Bench Dips"

// Matches a screenful of movements but names none of them, so Create is offered below them.
private const val PARTIAL_NAME = "bench press"

// A quick double tap; the final review saw both bugs at 0.08 to 0.6 s.
private const val DOUBLE_TAP_GAP_MILLIS = 150L

/**
 * Second taps that land while the first one's work is still under way: a
 * screen change still running, with the system animations on as on a phone,
 * or a set still being written.
 */
@RunWith(AndroidJUnit4::class)
class DoubleTapTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(AnimationsOnRule()).around(compose)

    private val repository: WorkoutRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    @Test
    fun doubleTapOnBackFromTheWorkoutLandsOnHome() {
        compose.startWorkout()

        compose.tapTwice(compose.onNodeWithContentDescription("Back"))

        compose.waitForText("Back to workout")
        compose.onNodeWithText("Back to workout").assertIsDisplayed()
    }

    @Test
    fun doubleTapOnBackFromAWorkoutInHistoryLandsOnHistory() {
        compose.startWorkoutWithOneSet()
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForText("Done")
        compose.onNodeWithText("Done").performClick()
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText("1 set")
        compose.onNodeWithText("1 set").performClick()
        compose.waitForText("1 movement · 1 set")

        compose.tapTwice(compose.onNodeWithContentDescription("Back"))

        compose.waitUntil(
            WAIT_MILLIS,
        ) { compose.onAllNodes(hasText("1 movement · 1 set")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("1 set").assertIsDisplayed()
        compose.onNodeWithText("Start workout").assertDoesNotExist()
    }

    @Test
    fun doubleTapOnThePickerBackArrowStaysInTheWorkout() {
        compose.startWorkout()
        compose.waitForIdle()
        compose.tapTwice(compose.onNodeWithText("Add movement"))
        compose.waitForText("ALL MOVEMENTS")

        compose.tapTwice(compose.onNodeWithContentDescription("Back"))

        compose.waitForText("Nothing logged yet")
        compose.onNodeWithText("Nothing logged yet").assertIsDisplayed()
    }

    @Test
    fun twoSystemBackPressesFromDetailStayOnHistory() {
        compose.startWorkoutWithOneSet()
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForText("Done")
        compose.onNodeWithText("Done").performClick()
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText("1 set")
        compose.onNodeWithText("1 set").performClick()
        compose.waitForText("1 movement · 1 set")

        pressBackTwice()

        compose.waitUntil(
            WAIT_MILLIS,
        ) { compose.onAllNodes(hasText("1 movement · 1 set")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("1 set").assertIsDisplayed()
    }

    @Test
    fun twoSystemBackPressesFromPickerStayInTheWorkout() {
        compose.startWorkout()
        compose.onNodeWithText("Add movement").performClick()
        compose.waitForText("ALL MOVEMENTS")

        pressBackTwice()

        compose.waitForText("Nothing logged yet")
        compose.onNodeWithText("Nothing logged yet").assertIsDisplayed()
    }

    @Test
    fun doubleTapOnCreateAndAddStoresOneCustomMovement() {
        compose.startWorkout()
        compose.onNodeWithText("Add movement").performClick()
        compose.waitForText("ALL MOVEMENTS")
        compose.onNodeWithContentDescription("Search movements").performTextInput("Landmine Twist")
        compose.waitForText("Create “Landmine Twist”")
        compose.tapTwice(compose.onNodeWithText("Create “Landmine Twist”"))
        compose.waitForText("Create and add")

        compose.tapTwice(compose.onNodeWithText("Create and add"))

        compose.waitForText("Log set 1")
        assertEquals(mapOf("Landmine Twist" to 0), runBlocking { repository.activeWorkoutMovements() })
    }

    @Test
    fun doubleTapOnCreateBelowTheResultsOpensTheSheetAndAddsNothingElse() {
        compose.startWorkout()
        compose.onNodeWithText("Add movement").performClick()
        compose.waitForText("ALL MOVEMENTS")
        compose.searchMovements(PARTIAL_NAME)
        compose.waitForText(BENCH_PRESS)
        val createRow = hasText("Create “$PARTIAL_NAME”")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(createRow)
        // The keypad is up, so the first tap closing it moves the list under the second.
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }

        compose.tapTwice(compose.onNode(createRow))

        compose.waitForText("Create and add")
        compose.onAllNodes(hasText("New movement")).assertCountEquals(1)
        compose.onNodeWithText("Create and add").performClick()
        compose.waitForText("Log set 1")
        assertEquals(mapOf(PARTIAL_NAME to 0), runBlocking { repository.activeWorkoutMovements() })
    }

    @Test
    fun doubleTapOnAMovementAddsItOnceAndStaysInTheWorkout() {
        compose.startWorkout()
        compose.onNodeWithText("Add movement").performClick()
        compose.searchMovements("dips")
        compose.waitForText(DIPS)

        compose.tapTwice(compose.onNodeWithText(DIPS))

        compose.waitForText("Log set 1")
        compose.onNodeWithText("Log set 1").assertIsDisplayed()
        assertEquals(mapOf(DIPS to 0), runBlocking { repository.activeWorkoutMovements() })
    }

    @Test
    fun doubleTapOnLogStoresOneSet() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")

        compose.tapTwice(compose.onNodeWithText("Log set 1"))

        compose.waitForText("Log set 2")
        Thread.sleep(LOG_COOLDOWN_MILLIS)
        assertEquals(1, runBlocking { repository.activeSets() }.size)
        compose.onNodeWithText("Log set 2").assertIsDisplayed()
    }

    @Test
    fun aTapOnLogASecondAfterTheLastSetIsLogged() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")

        compose.logSet(1)
        compose.logSet(2)

        assertEquals(2, runBlocking { repository.activeSets() }.size)
    }
}

/** Queue both presses before waiting for the emulator to draw the transition. */
private fun pressBackTwice() {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    repeat(2) {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val event = KeyEvent(time, time, action, KeyEvent.KEYCODE_BACK, 0)
            check(automation.injectInputEvent(event, false))
        }
    }
}

/**
 * Two real taps on the node's center, [gapMillis] apart, injected the way the
 * touchscreen sends them. A second tap from the test framework would wait for
 * the app to go idle first, which is exactly what a quick thumb does not do.
 */
private fun AppRule.tapTwice(
    node: SemanticsNodeInteraction,
    gapMillis: Long = DOUBLE_TAP_GAP_MILLIS,
) {
    val center = node.fetchSemanticsNode().boundsInWindow.center
    val window = IntArray(2).also { activity.window.decorView.getLocationOnScreen(it) }
    val x = window[0] + center.x
    val y = window[1] + center.y
    tap(x, y)
    Thread.sleep(gapMillis)
    tap(x, y)
}

private fun tap(
    x: Float,
    y: Float,
) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val downTime = SystemClock.uptimeMillis()
    listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        automation.injectInputEvent(event, true)
        event.recycle()
    }
}
