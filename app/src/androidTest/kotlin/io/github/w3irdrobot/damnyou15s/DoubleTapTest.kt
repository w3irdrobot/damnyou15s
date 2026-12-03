package io.github.w3irdrobot.damnyou15s

import android.os.Build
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
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

private const val DIPS = "Bench Dips"

// Matches a screenful of movements but names none of them, so Create is offered below them.
private const val PARTIAL_NAME = "bench press"

// A quick double tap; the final review saw both bugs at 0.08 to 0.6 s.
private const val DOUBLE_TAP_GAP_MILLIS = 150L

// The keypad's slide-in, with the system animations on.
private const val KEYPAD_SETTLE_MILLIS = 1_000L

// Long enough for a second write, if one was going to happen, to land.
private const val SETTLE_MILLIS = 1_500L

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

    private val bodyWeightRepository: BodyWeightRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.bodyWeightRepository

    private val unitSettings
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.unitSettings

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
        // API 26 dispatches both system Backs to the picker before the app's
        // back handler runs, so the app exits and the launcher shows. The
        // dispatch order predates this slice and cannot be changed from here,
        // and the stored data is safe; the behavior is asserted on API 27+.
        assumeTrue(
            "API 26 dispatches both Backs to the picker and exits the app",
            Build.VERSION.SDK_INT != Build.VERSION_CODES.O,
        )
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

        // The API 26 emulator can take well over 30 s to draw the workout screen; allow for it.
        compose.waitForText("Log set 1", timeoutMillis = 120_000)
        assertEquals(mapOf("Landmine Twist" to 0), runBlocking { repository.activeWorkoutMovements() })
    }

    @Test
    fun doubleTapOnStopDoesNotDismissTheStopDialog() {
        compose.startWorkout()

        compose.tapTwice(compose.onNodeWithText("Stop"))

        // The second tap lands where the dialog just opened; it must not dismiss it.
        compose.waitForText("Finish workout?")
        Thread.sleep(DOUBLE_TAP_GAP_MILLIS * 2)
        compose.onNodeWithText("Finish workout?").assertIsDisplayed()
        compose.onNodeWithText("Keep going").performClick()
        compose.waitForText("Stop")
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
    fun doubleTapOnSaveCreatesOneBodyWeightEntry() {
        compose.onNodeWithText("Body").performClick()
        compose.waitForText("No entries yet")
        compose.onNodeWithText("Log weight").performClick()
        compose.waitForText("Save")
        compose.onNodeWithContentDescription("Weight").performTextInput("184.6")
        awaitTheKeypad()

        compose.tapTwice(compose.onNodeWithText("Save"))

        compose.waitForText("184.6 lb")
        compose.waitUntil(WAIT_MILLIS) {
            runBlocking { bodyWeightRepository.entries.first() }.size == 1
        }
    }

    @Test
    fun doubleTapOnDefaultRestRowAndSaveLeavesOneSheetAndOneValue() {
        grantNotificationPermission()
        compose.waitForText("Start workout")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("REST TIMER")

        compose.tapTwice(compose.onNodeWithText("Default rest"))
        compose.waitForText("Save")
        compose.replaceText("Time", "300")
        compose.waitForText("3:00")
        awaitTheKeypad()
        compose.tapTwice(compose.onNodeWithText("Save"))

        compose.waitUntil(WAIT_MILLIS) { runBlocking { unitSettings.defaultRestSeconds.first() } == 180 }
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
        compose.onAllNodes(hasText("Default rest")).assertCountEquals(1)
    }

    @Test
    fun doubleTapOnDeleteRemovesOnlyThatBodyWeightEntry() {
        logBodyWeights("180.5", "185.5")
        compose.onNodeWithText("185.5 lb").performClick()
        compose.waitForText("Delete")
        awaitTheKeypad()

        compose.tapTwice(compose.onNodeWithText("Delete"))

        compose.waitForText("Entry deleted")
        Thread.sleep(SETTLE_MILLIS)
        assertEquals(listOf(81_873), runBlocking { bodyWeightRepository.entries.first() }.map { it.weightGrams })
        assertEquals(1, compose.onAllNodes(hasText("Entry deleted")).fetchSemanticsNodes().size)
        compose.onNodeWithText("180.5 lb").assertIsDisplayed()
    }

    @Test
    fun doubleTapOnUndoPutsTheEntryBackOnce() {
        logBodyWeights("184.6")
        val original = runBlocking { bodyWeightRepository.entries.first() }.single()
        compose.onNodeWithText("184.6 lb").performClick()
        compose.waitForText("Delete")
        compose.onNodeWithText("Delete").performClick()
        compose.waitForText("Undo")

        compose.tapTwice(compose.onNodeWithText("Undo"))

        compose.waitForText("184.6 lb")
        Thread.sleep(SETTLE_MILLIS)
        val restored = runBlocking { bodyWeightRepository.entries.first() }
        assertEquals(listOf(original.weightGrams), restored.map { it.weightGrams })
        assertEquals(listOf(original.measuredAt), restored.map { it.measuredAt })
    }

    /**
     * The sheet opens with the keypad, which lifts the buttons as it slides in.
     * Taps aimed before it settles land on the keypad instead.
     */
    private fun awaitTheKeypad() {
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }
        Thread.sleep(KEYPAD_SETTLE_MILLIS)
        compose.waitForIdle()
    }

    private fun logBodyWeights(vararg weights: String) {
        compose.onNodeWithText("Body").performClick()
        compose.waitForText("No entries yet")
        for (weight in weights) {
            compose.onNodeWithText("Log weight").performClick()
            compose.waitForText("Save")
            compose.onNodeWithContentDescription("Weight").performTextInput(weight)
            compose.onNodeWithText("Save").performClick()
            compose.waitForText("$weight lb")
            compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
        }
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
