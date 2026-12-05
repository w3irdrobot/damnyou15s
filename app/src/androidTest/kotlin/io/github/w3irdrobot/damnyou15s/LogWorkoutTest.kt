package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.formatDuration
import io.github.w3irdrobot.damnyou15s.format.typedWeightToGrams
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private const val BACK_SQUAT = "Barbell Squat"

// Tap offsets in pixels: from a button into blank card space, and from the top
// of the dialog onto the scrim.
private const val NEAR_PX = 40f
private const val FAR_PX = 400f

// Long after a dialog opens, so a tap on it is a deliberate one.
private const val DELIBERATE_TAP_MILLIS = 1_000L

/**
 * The slice's acceptance flows, driven through the real app on a device. The
 * orchestrator clears app data between tests, so each starts from a fresh install.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class LogWorkoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val repository: WorkoutRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    @Test
    fun threeLoggedSetsShowUpInHistoryWithTheirDateDurationAndSets() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        compose.logSet(2)
        compose.logSet(3)

        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()

        compose.waitForText("1 movement · 3 sets")
        compose.onNodeWithText("225 × 5 · 225 × 5 · 225 × 5").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()

        compose.waitForText("Start workout")
        compose.onNodeWithText("Last workout:", substring = true).assertIsDisplayed()
        compose.onNodeWithText("History").performClick()

        val workout =
            runBlocking {
                repository.finishedWorkouts
                    .first()
                    .single()
                    .workout
            }
        val zone = ZoneId.systemDefault()
        val expectedDate = formatDay(workout.startedAt, Instant.now(), zone)
        val expectedDuration = formatDuration(Duration.between(workout.startedAt, workout.endedAt))
        compose.waitForText(expectedDate)
        compose.onNodeWithText(expectedDuration).assertIsDisplayed()
        compose.onNodeWithText(BENCH_PRESS).assertIsDisplayed()
        compose.onNodeWithText("3 sets").performClick()

        compose.waitForText("1 movement · 3 sets")
    }

    @Test
    fun loggingASetKeepsItsValuesForTheNextOne() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)

        compose.waitForText("Log set 2")
        compose.onNodeWithContentDescription("Weight").assertTextEquals("225")
        compose.onNodeWithContentDescription("Reps").assertTextEquals("5")
    }

    @Test
    fun tappingAFieldSelectsItsValueSoTypingReplacesIt() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)

        val weight = compose.onNodeWithContentDescription("Weight")
        weight.performTouchInput { click() }
        weight.performTextInput("235")

        weight.assertTextEquals("235")
    }

    @Test
    fun tappingAFieldAgainAfterBackClosedTheKeypadSelectsItsValue() {
        compose.startWorkoutWithOneSet()
        val reps = compose.onNodeWithContentDescription("Reps")
        reps.performTouchInput { click() }
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }
        pressBack()
        compose.waitUntil(WAIT_MILLIS) { !compose.isKeypadShowing() }

        // The left edge of the value, where a tap would place the cursor before it.
        reps.performTouchInput { click(centerLeft) }
        reps.performTextInput("8")

        reps.assertTextEquals("8")
    }

    @Test
    fun tapsInsideTheStopDialogDoNotDismissIt() {
        compose.startWorkoutWithOneSet()
        compose.onNodeWithText("Stop").performClick()
        compose.waitForText("Finish workout?")

        compose.onNodeWithText("Finish workout?").performTouchInput { click() }
        compose.onNodeWithText("1 set", substring = true).performTouchInput { click() }
        // Blank card space just left of the buttons.
        compose.onNodeWithText("Keep going").performTouchInput { click(Offset(-NEAR_PX, centerY)) }

        compose.onNodeWithText("Finish workout?").assertIsDisplayed()
    }

    @Test
    fun aTapOnTheScrimLeavesTheStopDialogOpen() {
        compose.startWorkoutWithOneSet()
        compose.onNodeWithText("Stop").performClick()
        compose.waitForText("Finish workout?")
        // A deliberate tap, not the tail of the one that opened the dialog.
        Thread.sleep(DELIBERATE_TAP_MILLIS)

        // Near the top of the full-screen dialog, on the scrim above the card.
        compose.onNode(isDialog()).performTouchInput { click(Offset(centerX, FAR_PX)) }

        compose.onNodeWithText("Finish workout?").assertIsDisplayed()
        compose.onNodeWithText("Keep going").performClick()
        compose.waitUntil(
            WAIT_MILLIS,
        ) { compose.onAllNodes(hasText("Finish workout?")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Log set 2").assertIsDisplayed()
    }

    @Test
    fun backFromTheStopDialogKeepsGoing() {
        compose.startWorkoutWithOneSet()
        compose.onNodeWithText("Stop").performClick()
        compose.waitForText("Finish workout?")

        pressBack()

        compose.waitUntil(
            WAIT_MILLIS,
        ) { compose.onAllNodes(hasText("Finish workout?")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Log set 2").assertIsDisplayed()
    }

    @Test
    fun aSetWithoutRepsCannotBeLogged() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "")

        compose.onNodeWithText("Log set 1").assertIsNotEnabled()
    }

    @Test
    fun theOpenMovementShowsWhatWasLoggedLastTime() {
        compose.startWorkoutWithOneSet()
        compose.logSet(2)
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForText("Done")
        compose.onNodeWithText("Done").performClick()

        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)

        compose.waitForText("Last time, Today: 225 × 5 · 225 × 5")
    }

    @Test
    fun aMovementNeverLoggedBeforeShowsNoLastTime() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)

        compose.onNodeWithText("Last time", substring = true).assertDoesNotExist()
    }

    @Test
    fun aSetWithoutWeightIsLoggedAsBodyweight() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "", reps = "8")

        compose.onNodeWithText("Log set 1").assertIsEnabled()
        compose.logSet(1)

        val set = runBlocking { repository.activeSets().single() }
        assertEquals(null, set.weightGrams)
        assertEquals(8, set.reps)
    }

    @Test
    fun aCommaTypedOnTheKeypadIsTakenAsTheDecimalPoint() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeKeys("Weight", "184,6")
        compose.typeKeys("Reps", "5")

        compose.onNodeWithContentDescription("Weight").assertTextEquals("184.6")
        compose.logSet(1)

        val set = runBlocking { repository.activeSets().single() }
        assertEquals(typedWeightToGrams("184.6", WeightUnit.LB), set.weightGrams)
    }

    @Test
    fun keysThatMakeAnInvalidWeightStayVisibleAndBlockLogging() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeKeys("Reps", "5")

        // Each typed sequence and what the field shows; the comma key reads as a point.
        val invalidEntries =
            mapOf(
                "-5" to "-5",
                "+5" to "+5",
                "1e3" to "1e3",
                "12345" to "12345",
                "22.125" to "22.125",
                "22.120" to "22.120",
                "1,200" to "1.200",
            )
        for ((keys, shown) in invalidEntries) {
            compose.onNodeWithContentDescription("Weight").performTextClearance()
            compose.typeKeys("Weight", keys)

            compose.onNodeWithContentDescription("Weight").assertTextEquals(shown)
            compose.onNodeWithText("Log set 1").assertIsNotEnabled()
        }
    }

    @Test
    fun anInvalidWeightSaysWhyUntilItIsFixed() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeKeys("Reps", "5")

        compose.typeKeys("Weight", "22.125")
        compose.waitForText("Up to 2 decimals")
        compose.onNodeWithText("Up to 2 decimals").assertIsDisplayed()

        compose.onNodeWithContentDescription("Weight").performTextClearance()
        compose.typeKeys("Weight", "22.5")
        compose.onNodeWithText("Up to 2 decimals").assertDoesNotExist()
        compose.onNodeWithText("Log set 1").assertIsEnabled()
    }

    @Test
    fun invalidRepsSayWhy() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)

        compose.typeKeys("Reps", "0")

        compose.waitForText("At least 1")
        compose.onNodeWithText("At least 1").assertIsDisplayed()
    }

    @Test
    fun logStaysAboveTheKeypadAfterSixSets() {
        logButtonStaysInViewAfter(sets = 6)
    }

    @Test
    fun logStaysAboveTheKeypadAfterSixteenSets() {
        logButtonStaysInViewAfter(sets = 16)
    }

    /**
     * Logs [sets] sets to one movement. The list follows the Log button as sets
     * are added, and opening the keypad, then an error line under a field,
     * keeps it in view.
     */
    private fun logButtonStaysInViewAfter(sets: Int) {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        for (number in 1..sets) {
            compose.logSet(number)
        }
        val logButton = "Log set ${sets + 1}"
        compose.waitUntil(WAIT_MILLIS) { compose.isFullyVisible(logButton) }

        compose.onNodeWithContentDescription("Weight").performTouchInput { click() }
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }
        compose.waitUntil(WAIT_MILLIS) { compose.isFullyVisible(logButton) }

        compose.typeKeys("Weight", "22.125")
        compose.waitForText("Up to 2 decimals")
        compose.waitUntil(WAIT_MILLIS) { compose.isFullyVisible(logButton) }
    }

    @Test
    fun movingFocusToRepsWithTheKeypadOpenBringsLogBackIntoView() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        val sets = 16
        for (number in 1..sets) {
            compose.logSet(number)
        }
        val log = "Log set ${sets + 1}"
        val weight = compose.onNodeWithContentDescription("Weight")
        val reps = compose.onNodeWithContentDescription("Reps")
        weight.performTouchInput { click() }
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() && compose.isFullyVisible(log) }

        // Scroll toward earlier sets by more than the Log button's height.
        val setList = compose.onNode(hasScrollToIndexAction())
        val scrollDistance = 350f
        val scroll = setList.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        val target = scroll.value() - scrollDistance
        setList.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
            scrollBy(0f, -scrollDistance)
        }
        compose.waitUntil(WAIT_MILLIS) { scroll.value() <= target + 1f && !compose.isFullyVisible(log) }
        compose.waitUntil(WAIT_MILLIS) { reps.fetchSemanticsNode().boundsInRoot.height > 0f }
        val initialInset = keypadBottomInset()
        assertTrue("The keypad must stay open during the scroll", initialInset > 0)

        reps.performTouchInput { click(Offset(centerX, centerY.coerceAtMost(NEAR_PX))) }

        reps.assertIsFocused()
        assertEquals(initialInset, keypadBottomInset())
        compose.waitUntil(WAIT_MILLIS) { compose.isFullyVisible(log) }
        assertEquals(initialInset, keypadBottomInset())
    }

    private fun keypadBottomInset(): Int {
        val insets = ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
        return insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
    }

    @Test
    fun keysThatMakeInvalidRepsStayVisibleAndBlockLogging() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeKeys("Weight", "225")
        compose.typeKeys("Reps", "1000")

        compose.onNodeWithContentDescription("Reps").assertTextEquals("1000")
        compose.onNodeWithText("Log set 1").assertIsNotEnabled()
    }

    @Test
    fun homeOffersBackToWorkoutWhileOneIsRunning() {
        compose.startWorkout()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.waitForText("Back to workout")
        compose.onNodeWithText("Start workout").assertDoesNotExist()
        compose.onNodeWithText("Back to workout").performClick()

        compose.waitForText("Stop")
    }

    @Test
    fun backClosesTheKeypadAndThenLeavesTheWorkout() {
        compose.startWorkoutWithOneSet()
        compose.onNodeWithContentDescription("Weight").performTouchInput { click() }

        compose.pressBackTwiceFromTheKeypad()

        compose.waitForText("Back to workout")
    }

    @Test
    fun aSetLoggedAfterReopeningAMovementIsAddedToThatMovement() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        compose.onNodeWithText("Add movement").performClick()
        compose.addMovement(BACK_SQUAT)
        compose.typeSet(weight = "315", reps = "5")
        compose.logSet(1)

        compose.onNodeWithText(BENCH_PRESS).performClick()
        compose.waitForText("Log set 2")
        compose.logSet(2)

        compose.waitUntil(WAIT_MILLIS) { runBlocking { repository.activeSets().size == 3 } }
        val movements = runBlocking { repository.activeWorkoutMovements() }
        assertEquals(mapOf(BENCH_PRESS to 2, BACK_SQUAT to 1), movements)
    }
}
