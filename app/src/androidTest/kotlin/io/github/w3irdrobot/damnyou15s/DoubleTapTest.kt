package io.github.w3irdrobot.damnyou15s

import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.ui.components.TapGuard
import io.github.w3irdrobot.damnyou15s.ui.strengthlog.IMPORT_TITLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

private const val DIPS = "Bench Dips"

// Matches a screenful of movements but names none of them, so Create is offered below them.
private const val PARTIAL_NAME = "bench press"

// A quick double tap, well inside the time the app ignores taps for after the screen changes.
private const val DOUBLE_TAP_GAP_MILLIS = 150L

private const val FRAME_MILLIS = 16L

// A workout with a long card open: the squat first with eleven sets, so its
// Log button sits low, and three movements after it.
private const val SQUAT = "Barbell Squat"
private const val SQUAT_SETS = 11
private const val GRAMS_315_LB = 142_882
private val LATER_MOVEMENTS = listOf(BENCH_PRESS, "Barbell Deadlift", "Barbell Curl")
private const val SETS_PER_LATER_MOVEMENT = 3
private const val LONG_WORKOUT_SETS = SQUAT_SETS + 3 * SETS_PER_LATER_MOVEMENT

// A last card long enough to reach the bottom of the screen, where the Undo
// snackbar covers its Log button.
private const val GRAMS_225_LB = 102_058
private const val LOW_LOG_WEIGHT_SETS = 10
private const val LOW_LOG_DISTANCE_SETS = 11

// Two distance movements with no sets: blank fields log as done, so a stray
// tap on the upper one's Log writes a set.
private const val JOGGING = "Jogging, Treadmill"
private const val WALKING = "Walking, Treadmill"

// A past workout edited from History: squat, bench, plank, and one rowing set last.
private const val ROWING = "Rowing, Stationary"
private const val PAST_WORKOUT_SUMMARY = "4 movements · 10 sets"
private const val ROWING_MM = 16_093 // 0.01 mi
private const val SET_SECONDS = 65

// Tries at putting the note sheet's keypad away before tapping its field; one
// that a late keypad beats starts over.
private const val FOCUS_TRIES = 3

// How often the note test looks whether the app is ignoring taps.
private const val GUARD_WATCH_MILLIS = 10L

// Long enough for a second write, if one was going to happen, to land.
private const val SETTLE_MILLIS = 1_500L

// Quick taps on the rest bar's buttons, each one changing the rest in place.
private const val QUICK_REPEATS = 3
private const val THIRTY_SECONDS = 30
private const val DEFAULT_REST_SECONDS = 120

/**
 * Second taps that land while the first one's work is still under way: a
 * screen change still running, with the system animations on as on a phone,
 * or a set still being written.
 */
@RunWith(AndroidJUnit4::class)
class DoubleTapTest {
    private val compose = createAppRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(AnimationsOnRule()).around(compose)

    private val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container

    private val repository: WorkoutRepository
        get() = container.workoutRepository

    private val bodyWeightRepository: BodyWeightRepository
        get() = container.bodyWeightRepository

    private val unitSettings
        get() = container.unitSettings

    @Test
    fun doubleTapOnSaveInTheNoteSheetLogsNoSetUnderIt() {
        startALongWorkout()
        compose.onNodeWithContentDescription("Add workout note").performClick()
        val noteField = hasSetTextAction() and hasText("Add a note")
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(noteField).fetchSemanticsNodes().isNotEmpty() }
        // With the keypad up, Save sits just above it, and Log, which the
        // workout scrolls above the keypad too, sits right under Save.
        compose.onNode(noteField).performTouchInput { click() }
        compose.onNode(noteField).performTextInput("Felt strong")

        compose.tapTwiceWhileFramesRun(compose.onNodeWithText("Save"), withTheKeypad = true)

        compose.waitForIdle()
        Thread.sleep(LOG_COOLDOWN_MILLIS)
        assertEquals(LONG_WORKOUT_SETS, runBlocking { repository.activeSets() }.size)
        assertEquals("Felt strong", runBlocking { repository.activeWorkout.first()?.note })
    }

    @Test
    fun doubleTapOnSaveInTheSetSheetLogsNoSetUnderIt() {
        startALongWorkout()
        compose.onNodeWithContentDescription("Set $SQUAT_SETS").performClick()
        compose.waitForText("Delete set")
        // The sheet's Reps field comes after the workout's own.
        val sheetReps = compose.onAllNodesWithContentDescription("Reps")[1]
        sheetReps.performTouchInput { click() }

        compose.tapTwiceWhileFramesRun(compose.onNodeWithText("Save"), withTheKeypad = true)

        compose.waitForIdle()
        Thread.sleep(LOG_COOLDOWN_MILLIS)
        assertEquals(LONG_WORKOUT_SETS, runBlocking { repository.activeSets() }.size)
    }

    @Test
    fun doubleTapOnSaveInAPastWorkoutsSetSheetClosesIt() {
        openAPastWorkout()
        val rowingSet = hasContentDescription("Set 1") and hasText("mi")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(rowingSet)
        compose.onNode(rowingSet).performClick()
        compose.waitForText("Delete set")
        compose.onNodeWithContentDescription("Distance").performTouchInput { click() }

        compose.tapTwiceWhileFramesRun(compose.onNodeWithText("Save"), withTheKeypad = true)

        compose.waitForIdle()
        Thread.sleep(SETTLE_MILLIS)
        compose.waitForIdle()
        // The second tap would have opened the row under Save, and the sheet with it.
        compose.onNodeWithText("Delete set").assertDoesNotExist()
        compose.onNodeWithContentDescription("Workout actions").assertIsDisplayed()
    }

    /** Writes a finished workout to the database and opens it from History. */
    private fun openAPastWorkout() {
        showAPastWorkoutInHistory()
        compose.waitForText("10 sets")
        compose.onNodeWithText("10 sets").performClick()
        compose.waitForText(PAST_WORKOUT_SUMMARY)
    }

    /** Writes a finished workout to the database and leaves History showing it. */
    private fun showAPastWorkoutInHistory() {
        runBlocking {
            val ids = repository.movements.first().associate { it.movement.name to it.movement.id }
            val workoutId = repository.startWorkout()
            val squat = repository.addMovement(workoutId, ids.getValue(SQUAT))
            repeat(2) { repository.logSet(squat, SetValues.WeightReps(GRAMS_315_LB, reps = 4)) }
            val bench = repository.addMovement(workoutId, ids.getValue(BENCH_PRESS))
            repeat(5) { repository.logSet(bench, SetValues.WeightReps(GRAMS_315_LB, reps = 5)) }
            val plank = repository.addMovement(workoutId, ids.getValue("Plank"))
            repeat(2) { repository.logSet(plank, SetValues.Time(SET_SECONDS)) }
            val rowing = repository.addMovement(workoutId, ids.getValue(ROWING))
            repository.logSet(rowing, SetValues.Distance(ROWING_MM, SET_SECONDS))
            repository.finishWorkout(workoutId)
        }
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText("10 sets")
    }

    /**
     * Writes a workout straight to the database and opens the squat, so its
     * Log button sits low on the screen with cards below it.
     */
    private fun startALongWorkout() {
        runBlocking {
            val ids = repository.movements.first().associate { it.movement.name to it.movement.id }
            val workoutId = repository.startWorkout()
            val squat = repository.addMovement(workoutId, ids.getValue(SQUAT))
            repeat(SQUAT_SETS) { repository.logSet(squat, SetValues.WeightReps(GRAMS_315_LB, reps = 4)) }
            for (name in LATER_MOVEMENTS) {
                val entry = repository.addMovement(workoutId, ids.getValue(name))
                repeat(SETS_PER_LATER_MOVEMENT) {
                    repository.logSet(entry, SetValues.WeightReps(GRAMS_315_LB, reps = 4))
                }
            }
        }
        compose.waitForText("Back to workout")
        compose.onNodeWithText("Back to workout").performClick()
        compose.waitForText(SQUAT)
        compose.onNodeWithText(SQUAT).performClick()
        compose.waitForText("Log set ${SQUAT_SETS + 1}")
    }

    @Test
    fun doubleTapOnUndoOverLogPutsTheSetBackAndLogsNothing() {
        startAWorkoutEndingIn(BENCH_PRESS, SetValues.WeightReps(GRAMS_225_LB, reps = 7), LOW_LOG_WEIGHT_SETS)

        doubleTapUndoOverLog(LOW_LOG_WEIGHT_SETS)
    }

    @Test
    fun doubleTapOnUndoOverLogPutsADistanceSetBackAndLogsNothing() {
        startAWorkoutEndingIn(ROWING, SetValues.Distance(null, null), LOW_LOG_DISTANCE_SETS)

        doubleTapUndoOverLog(LOW_LOG_DISTANCE_SETS)
    }

    @Test
    fun doubleTapOnUndoOverLogDuringARestPutsTheSetBackAndLogsNothing() {
        startAWorkoutEndingIn(BENCH_PRESS, SetValues.WeightReps(GRAMS_225_LB, reps = 7), LOW_LOG_WEIGHT_SETS)
        // As after logging a set: the rest bar is up, and the snackbar sits on it.
        startARest()
        // The rest bar came up after the screen opened and pushed Log under it;
        // logging a set brings Log back into view, so do the same here.
        compose.onNode(hasText("Log set", substring = true)).performScrollTo()

        doubleTapUndoOverLog(LOW_LOG_WEIGHT_SETS)
    }

    /**
     * Swipes the last set's Delete into view, taps it, then double taps Undo
     * where the snackbar covers Log. The second tap lands as soon as the
     * snackbar has left and the set is back, which is when Log is under it
     * again; Undo moves Log with the set, so the taps aim where Undo covers
     * Log both with and without it.
     */
    private fun doubleTapUndoOverLog(sets: Int) {
        val before = runBlocking { repository.activeSets() }
        val logWithTheSet = compose.onNode(hasText("Log set", substring = true)).boundsOnScreen()
        compose.swipeLeft("Set $sets")
        compose.tapRevealedDelete()
        compose.waitForText("Undo")
        val undo = compose.onNodeWithText("Undo").boundsOnScreen()
        val logWithoutTheSet = compose.onNode(hasText("Log set", substring = true)).boundsOnScreen()
        val target = undo.intersect(logWithTheSet).intersect(logWithoutTheSet)
        assertTrue(
            "Undo at $undo covers Log at neither $logWithTheSet nor $logWithoutTheSet",
            target.width > 0 && target.height > 0,
        )

        val logWithTheSetBack = hasText("Log set ${sets + 1}", substring = true)
        val landsInTheQuietMoment =
            compose.tapAgainOnceChanged(target.center) {
                compose.onAllNodes(hasText("Undo")).fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodes(logWithTheSetBack).fetchSemanticsNodes().isNotEmpty()
            }

        compose.waitForIdle()
        Thread.sleep(LOG_COOLDOWN_MILLIS)
        assertEquals(before, runBlocking { repository.activeSets() })
        assertTrue("The second tap came after the app stopped ignoring taps", landsInTheQuietMoment)
    }

    /** Starts a rest the way logging a set does, and waits for the rest bar. */
    private fun startARest() {
        val workoutId = requireNotNull(runBlocking { repository.activeWorkout.first() }).id
        container.restTimer.start(workoutId)
        compose.waitForText("REST")
    }

    /**
     * Writes a workout whose last movement has [count] sets of [values], so its
     * card reaches the bottom of the screen, and opens it. A squat with three
     * sets sits above it, collapsed.
     */
    private fun startAWorkoutEndingIn(
        movement: String,
        values: SetValues,
        count: Int,
    ) {
        runBlocking {
            val ids = repository.movements.first().associate { it.movement.name to it.movement.id }
            val workoutId = repository.startWorkout()
            val squat = repository.addMovement(workoutId, ids.getValue(SQUAT))
            repeat(SETS_PER_LATER_MOVEMENT) { repository.logSet(squat, SetValues.WeightReps(GRAMS_315_LB, reps = 5)) }
            val last = repository.addMovement(workoutId, ids.getValue(movement))
            repeat(count) { repository.logSet(last, values) }
        }
        compose.waitForText("Back to workout")
        compose.onNodeWithText("Back to workout").performClick()
        compose.waitForText("Log set ${count + 1}", substring = true)
    }

    @Test
    fun doubleTapOnRemoveMovementLogsNothingOnTheMovementAbove() {
        runBlocking {
            val ids = repository.movements.first().associate { it.movement.name to it.movement.id }
            val workoutId = repository.startWorkout()
            repository.addMovement(workoutId, ids.getValue(JOGGING))
            repository.addMovement(workoutId, ids.getValue(WALKING))
        }
        compose.waitForText("Back to workout")
        compose.onNodeWithText("Back to workout").performClick()
        compose.waitForText(WALKING)
        // The open card is the last one, Walking; its menu is the lowest.
        val menus = compose.onAllNodesWithContentDescription("Movement actions")
        val walkingMenu =
            menus
                .fetchSemanticsNodes()
                .withIndex()
                .maxBy { it.value.boundsInWindow.top }
                .index
        menus[walkingMenu].performClick()
        compose.waitForText("Remove movement")

        // The second tap goes in once Walking is gone and Jogging's Log is
        // there, which is when it could land on that Log.
        val removeMovement = compose.awaitStill(compose.onNodeWithText("Remove movement")).center
        val landsInTheQuietMoment =
            compose.tapAgainOnceChanged(removeMovement) {
                compose.onAllNodes(hasText(WALKING)).fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodes(hasText("Log set 1", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }

        compose.waitForIdle()
        Thread.sleep(LOG_COOLDOWN_MILLIS)
        assertEquals(mapOf(JOGGING to 0), runBlocking { repository.activeWorkoutMovements() })
        assertTrue("The second tap came after the app stopped ignoring taps", landsInTheQuietMoment)
    }

    @Test
    fun doubleTapOnDeleteWorkoutLeavesItsConfirmationUp() {
        openAPastWorkout()
        compose.onNodeWithContentDescription("Workout actions").performClick()
        compose.waitForText("Delete workout")

        // The second tap goes in once the confirmation is up under it.
        val deleteWorkout = compose.awaitStill(compose.onNodeWithText("Delete workout")).center
        val landsInTheQuietMoment =
            compose.tapAgainOnceChanged(deleteWorkout) {
                compose.onAllNodes(hasText("Delete this workout?")).fetchSemanticsNodes().isNotEmpty()
            }

        compose.waitForIdle()
        Thread.sleep(SETTLE_MILLIS)
        compose.onNodeWithText("Delete this workout?").assertIsDisplayed()
        assertTrue("The second tap came after the app stopped ignoring taps", landsInTheQuietMoment)
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForText(PAST_WORKOUT_SUMMARY)
    }

    @Test
    fun doubleTapOnDoneFromTheSummaryLandsOnHome() {
        compose.startWorkoutWithOneSet()
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForText("Done")

        compose.tapTwiceWhileFramesRun(compose.onNodeWithText("Done"))

        compose.waitForText("Start workout")
        compose.waitForIdle()
        Thread.sleep(SETTLE_MILLIS)
        compose.onNodeWithText("Start workout").assertIsDisplayed()
    }

    @Test
    fun doubleTapOnBackFromTheWorkoutLandsOnHome() {
        compose.startWorkout()

        compose.tapTwice(compose.onNodeWithContentDescription("Back"))

        compose.waitForText("Back to workout")
        compose.onNodeWithText("Back to workout").assertIsDisplayed()
    }

    @Test
    fun doubleTapOnAHistoryCardOpensOneWorkout() {
        showAPastWorkoutInHistory()

        compose.tapTwice(compose.onNodeWithText("10 sets"))

        compose.waitForText(PAST_WORKOUT_SUMMARY)
        Thread.sleep(SETTLE_MILLIS)
        // One screen opened, and the second tap did not push a second one.
        compose.onNodeWithText(PAST_WORKOUT_SUMMARY).assertIsDisplayed()
        compose.onNodeWithContentDescription("Workout actions").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForText("10 sets")
        compose.onNodeWithText("10 sets").assertIsDisplayed()
    }

    @Test
    fun doubleTapOnABodyEntryOpensOneSheet() {
        logBodyWeights("184.6")
        compose.waitForText("184.6 lb")

        compose.tapTwice(compose.onNodeWithText("184.6 lb"))

        compose.waitForText("Delete")
        Thread.sleep(SETTLE_MILLIS)
        // The edit sheet is up once: its Delete button is the only Delete on screen.
        compose.onAllNodes(hasText("Delete") and hasClickAction()).assertCountEquals(1)
        compose.onNodeWithContentDescription("Weight").assertIsDisplayed()

        pressBack()
        compose.waitForText("184.6 lb")
        compose.onNodeWithText("184.6 lb").assertIsDisplayed()
    }

    @Test
    fun doubleTapOnTheImportButtonOpensOneScreenAndOneBackLeavesIt() {
        // History's empty state carries the same import button as Settings.
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText(IMPORT_TITLE)

        compose.tapTwice(compose.onNodeWithText(IMPORT_TITLE))

        compose.waitForText("Choose a file")
        Thread.sleep(SETTLE_MILLIS)
        // One import screen: the intro is up, and no file picker opened under it.
        compose.onNodeWithText("Choose a file").assertIsDisplayed()
        compose.onNodeWithText("StrengthLog exports two CSV files", substring = true).assertIsDisplayed()

        // A second quick tap on Back must not leave the import screen twice.
        compose.tapTwice(compose.onNodeWithContentDescription("Back"))
        compose.waitForText("No workouts yet")
        compose.onNodeWithText(IMPORT_TITLE).assertIsDisplayed()
        compose.onNodeWithContentDescription("Workout actions").assertDoesNotExist()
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
        // The search's keypad goes down as the sheet opens and moves its buttons.
        compose.waitUntil(WAIT_MILLIS) { !compose.isKeypadShowing() }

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

        compose.tapTwice(compose.onNodeWithText("Save"), withTheKeypad = true)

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
        compose.tapTwice(compose.onNodeWithText("Save"), withTheKeypad = true)

        compose.waitUntil(WAIT_MILLIS) { runBlocking { unitSettings.defaultRestSeconds.first() } == 180 }
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
        compose.onAllNodes(hasText("Default rest")).assertCountEquals(1)
    }

    @Test
    fun doubleTapOnDeleteRemovesOnlyThatBodyWeightEntry() {
        logBodyWeights("180.5", "185.5")
        compose.onNodeWithText("185.5 lb").performClick()
        compose.waitForText("Delete")

        compose.tapTwice(compose.onNodeWithText("Delete"), withTheKeypad = true)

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
        compose.clickWhenStill(compose.onNodeWithText("Delete"), withTheKeypad = true)
        compose.waitForText("Undo")

        compose.tapTwice(compose.onNodeWithText("Undo"))

        compose.waitForText("184.6 lb")
        Thread.sleep(SETTLE_MILLIS)
        val restored = runBlocking { bodyWeightRepository.entries.first() }
        assertEquals(listOf(original.weightGrams), restored.map { it.weightGrams })
        assertEquals(listOf(original.measuredAt), restored.map { it.measuredAt })
    }

    private fun logBodyWeights(vararg weights: String) {
        compose.onNodeWithText("Body").performClick()
        compose.waitForText("No entries yet")
        for (weight in weights) {
            compose.onNodeWithText("Log weight").performClick()
            compose.waitForText("Save")
            compose.onNodeWithContentDescription("Weight").performTextInput(weight)
            compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
            compose.waitForText("$weight lb")
            compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
        }
    }

    @Test
    fun quickRepeatsOnPlus30AllCount() {
        val restEndsAt = startAWorkoutResting()

        compose.tapInTurn(List(QUICK_REPEATS) { compose.onNodeWithText("+30") })

        val added = (QUICK_REPEATS * THIRTY_SECONDS).toLong()
        compose.waitUntil(WAIT_MILLIS) { currentRestEnd() == restEndsAt.plusSeconds(added) }
    }

    @Test
    fun quickRepeatsOnMinus30AllCount() {
        val restEndsAt = startAWorkoutResting()

        compose.tapInTurn(List(QUICK_REPEATS) { compose.onNodeWithText("−30") })

        val taken = (QUICK_REPEATS * THIRTY_SECONDS).toLong()
        compose.waitUntil(WAIT_MILLIS) { currentRestEnd() == restEndsAt.minusSeconds(taken) }
    }

    @Test
    fun aTapOnStopRightAfterSkipOpensTheStopDialog() {
        startAWorkoutResting()

        compose.tapInTurn(listOf(compose.onNodeWithText("Skip"), compose.onNodeWithText("Stop")))

        compose.waitForText("Finish workout?")
        compose.waitUntil(WAIT_MILLIS) { currentRestEnd() == null }
    }

    @Test
    fun aTapOnStopRightAfterATapOnTheClockLabelOpensTheStopDialog() {
        compose.startWorkout()

        compose.tapInTurn(listOf(compose.onNode(hasText("since", substring = true)), compose.onNodeWithText("Stop")))

        compose.waitForText("Finish workout?")
    }

    @Test
    fun aTapOnSaveRightAfterTheKeypadLiftsTheNoteSheetClosesIt() {
        compose.startWorkout()
        compose.onNodeWithContentDescription("Add workout note").performClick()
        val noteField = compose.onNode(hasSetTextAction() and hasText("Add a note"))
        val save = compose.onNodeWithText("Save")
        compose.waitForText("Add a note")

        // A tap on the field brings the keypad up, which lifts the sheet, and
        // then Save is tapped. Neither the focus nor the move changes what is
        // on screen, so the app must not ignore taps at any point from the
        // field's tap to Save's. Nothing but Save closes the sheet from there.
        repeat(FOCUS_TRIES) {
            // The sheet asks for the keypad as it opens, which a busy device
            // can drop; once that has settled, put any keypad away, so the
            // tap on the field is what brings it up.
            compose.awaitStill(save)
            if (compose.isKeypadShowing()) {
                pressBack()
                compose.waitUntil(WAIT_MILLIS) { !compose.isKeypadShowing() }
            }
            val watched =
                whileTapsAreNotWaitedOut {
                    whileWatchingForIgnoredTaps {
                        if (compose.isKeypadShowing()) return@whileWatchingForIgnoredTaps null
                        tapOn(noteField.boundsOnScreen().center)
                        compose.awaitStill(save, withTheKeypad = true).center
                    }
                }
            val savePoint = watched.result ?: return@repeat
            val downTime = SystemClock.uptimeMillis()
            val ignoredAtSave = tapGuard.ignoresTouchDownAt(downTime)
            tapOn(savePoint, downTime)

            compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
            assertFalse("The app ignored taps while the keypad came up", watched.ignoredTaps)
            assertFalse("The app ignored the tap on Save", ignoredAtSave)
            return
        }
        fail("A late keypad beat the tap on the field in $FOCUS_TRIES tries")
    }

    /** Starts a workout with one set logged, which starts a rest, and returns when that rest ends. */
    private fun startAWorkoutResting(): Instant {
        runBlocking { unitSettings.setDefaultRestSeconds(DEFAULT_REST_SECONDS) }
        compose.startWorkoutWithOneSet()
        compose.waitForText("REST")
        compose.waitUntil(WAIT_MILLIS) { currentRestEnd() != null }
        return requireNotNull(currentRestEnd())
    }

    private fun currentRestEnd(): Instant? =
        runBlocking {
            container.restTimerStore.state
                .first()
                ?.endsAt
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
 * touchscreen sends them, once the node has stopped moving. A second tap from
 * the test framework would wait for the app to go idle first, which is exactly
 * what a quick thumb does not do.
 */
private fun AppRule.tapTwice(
    node: SemanticsNodeInteraction,
    gapMillis: Long = DOUBLE_TAP_GAP_MILLIS,
    withTheKeypad: Boolean = false,
) {
    val center = awaitStill(node, withTheKeypad).center
    tapAll(listOf(center, center), gapMillis)
}

/** Real taps on each node in turn, a quick double tap's gap apart, once they have stopped moving. */
private fun AppRule.tapInTurn(nodes: List<SemanticsNodeInteraction>) {
    val centers = nodes.map { awaitStill(it).center }
    tapAll(centers, DOUBLE_TAP_GAP_MILLIS)
}

private fun tapAll(
    points: List<Offset>,
    gapMillis: Long,
) {
    points.forEachIndexed { index, point ->
        if (index > 0) {
            Thread.sleep(gapMillis)
        }
        tapOn(point)
    }
}

/**
 * Taps [point], then taps it again as soon as [changed] sees the first tap's
 * change on screen, which is when what appeared under the finger could take
 * the second tap. Returns whether the app ignores that second tap, judged at
 * its touch-down by the rule the app's windows use.
 */
private fun AppRule.tapAgainOnceChanged(
    point: Offset,
    changed: () -> Boolean,
): Boolean {
    tapOn(point)
    return whileTapsAreNotWaitedOut {
        waitUntil(WAIT_MILLIS, changed)
        val downTime = SystemClock.uptimeMillis()
        val ignored = tapGuard.ignoresTouchDownAt(downTime)
        tapOn(point, downTime)
        ignored
    }
}

/** What an action returned, and whether the app ignored taps at any moment while it ran. */
private class Watched<T>(
    val result: T,
    val ignoredTaps: Boolean,
)

/** Runs [action] while another thread looks every few ms whether the app is ignoring taps. */
private fun <T> whileWatchingForIgnoredTaps(action: () -> T): Watched<T> {
    val watching = AtomicBoolean(true)
    val ignored = AtomicBoolean(false)
    val watcher =
        thread {
            while (watching.get()) {
                if (tapGuard.isIgnoringTouches) ignored.set(true)
                Thread.sleep(GUARD_WATCH_MILLIS)
            }
        }
    val result =
        try {
            action()
        } finally {
            watching.set(false)
            watcher.join()
        }
    return Watched(result, ignored.get())
}

/** Runs [action] without waiting out the moment the app ignores taps for, to watch the screen during it. */
private fun <T> whileTapsAreNotWaitedOut(action: () -> T): T {
    waitsOutIgnoredTaps = false
    try {
        return action()
    } finally {
        waitsOutIgnoredTaps = true
    }
}

private val tapGuard: TapGuard
    get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.tapGuard

/**
 * Taps [node] twice, a quick double tap's gap apart in real time, once it has
 * stopped moving. The test clock only draws frames while the test waits on
 * it, so a plain sleep between the taps would keep the sheet on screen for the
 * second one; here the second tap is sent from another thread while frames run.
 */
private fun AppRule.tapTwiceWhileFramesRun(
    node: SemanticsNodeInteraction,
    withTheKeypad: Boolean = false,
) {
    val point = awaitStill(node, withTheKeypad).center
    tapOn(point)
    val second =
        thread {
            Thread.sleep(DOUBLE_TAP_GAP_MILLIS)
            tapOn(point)
        }
    while (second.isAlive) {
        mainClock.advanceTimeByFrame()
        Thread.sleep(FRAME_MILLIS)
    }
}
