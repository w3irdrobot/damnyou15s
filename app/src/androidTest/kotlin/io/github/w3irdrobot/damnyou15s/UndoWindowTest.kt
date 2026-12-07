package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.ui.components.UNDO_WINDOW
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val GRAMS_225_LB = 102_058
private const val DELETED = "Workout deleted"

/**
 * The undo snackbar's window is one short clock-counted span everywhere: it
 * leaves on its own while the screen shows, and a screen that was away past
 * the window shows nothing on return, not a fresh window (D-034).
 */
@RunWith(AndroidJUnit4::class)
class UndoWindowTest {
    @get:Rule
    val compose = createAppRule()

    private val repository: WorkoutRepository
        get() =
            ApplicationProvider
                .getApplicationContext<DamnYouApplication>()
                .container.workoutRepository

    @Test
    fun theUndoSnackbarLeavesOnItsOwnWhileHistoryShows() {
        runBlocking { writeAWorkout() }
        openHistory()

        compose.swipeLeft(compose.onNodeWithText("3 sets"))
        compose.tapRevealedDelete()
        compose.waitForText(DELETED)

        // The window is a few seconds, not the old ten; the snackbar must be
        // gone well before those ten are up.
        compose.waitUntil(8_000) { snackbarIsGone() }
    }

    @Test
    fun historyAwayPastTheWindowShowsNoUndoSnackbarOnReturn() {
        runBlocking { writeAWorkout() }
        openHistory()

        compose.swipeLeft(compose.onNodeWithText("3 sets"))
        compose.tapRevealedDelete()
        compose.waitForText(DELETED)

        // Away long enough that the window ran without this screen.
        compose.onNodeWithText("Body").performClick()
        compose.waitForText("No entries yet")
        Thread.sleep(UNDO_WINDOW.toMillis() + 1_000)
        compose.onNodeWithText("History").performClick()
        compose.waitForText("No workouts yet")

        compose.onAllNodes(hasText(DELETED)).assertCountEquals(0)
    }

    private fun snackbarIsGone() = compose.onAllNodes(hasText(DELETED)).fetchSemanticsNodes().isEmpty()

    private fun openHistory() {
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText("3 sets")
    }

    /** One finished workout with three sets, so History has a row to delete. */
    private suspend fun writeAWorkout() {
        val bench =
            repository.movements
                .first()
                .single { it.movement.name == BENCH_PRESS }
                .movement.id
        val workout = repository.startWorkout()
        val movement = repository.addMovement(workout, bench)
        repeat(3) { repository.logSet(movement, SetValues.WeightReps(GRAMS_225_LB, reps = 5)) }
        repository.finishWorkout(workout)
    }
}
