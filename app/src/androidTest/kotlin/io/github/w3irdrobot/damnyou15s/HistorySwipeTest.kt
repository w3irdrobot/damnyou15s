package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val BACK_SQUAT = "Barbell Squat"
private const val GRAMS_225_LB = 102_058
private const val DELETED = "Workout deleted"

// Long enough for a second deletion to land, if one was coming.
private const val SETTLE_MILLIS = 3_000L

/**
 * Swiping a workout in History deletes it, and Undo puts it back as it was
 * (D-031). What the tests check is what the database holds, not what the list
 * draws.
 */
@RunWith(AndroidJUnit4::class)
class HistorySwipeTest {
    @get:Rule
    val compose = createAppRule()

    private val repository: WorkoutRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    @Test
    fun aRealTapOnUndoPutsTheWorkoutBack() {
        val (workoutId, otherId) = runBlocking { writeTwoWorkouts() }
        val before = runBlocking { repository.workout(workoutId).first() }!!
        openHistory()

        compose.swipeLeft(compose.onNodeWithText("3 sets"))

        // The swipe only revealed; the workout is still there, behind Delete.
        compose.onNodeWithText("Delete").assertExists()
        assertNotNull("the swipe alone deleted the workout", runBlocking { repository.workout(workoutId).first() })

        compose.tapRevealedDelete()

        compose.waitForText(DELETED)
        compose.waitUntil(WAIT_MILLIS) { runBlocking { repository.workout(workoutId).first() } == null }

        // A thumb, not the Undo semantics action: a real touch where Undo is drawn.
        tapOn(compose.onNodeWithText("Undo").boundsOnScreen().center)

        compose.waitUntil(WAIT_MILLIS) { runBlocking { repository.workout(workoutId).first() } != null }
        val after = runBlocking { repository.workout(workoutId).first() }!!
        assertEquals(before.workout, after.workout)
        assertEquals(
            before.movements.map { it.workoutMovement to it.sets },
            after.movements.map { it.workoutMovement to it.sets },
        )
        // The restored row keeps the id it was swiped with, so it must not come
        // back still dismissed and delete itself a second time.
        Thread.sleep(SETTLE_MILLIS)
        assertNotNull("the restored workout was deleted again", runBlocking { repository.workout(workoutId).first() })
        assertNotNull("the other workout went missing", runBlocking { repository.workout(otherId).first() })
        compose.onAllNodes(hasText("3 sets")).assertCountEquals(1)
        compose.onAllNodes(hasText(DELETED)).assertCountEquals(0)
    }

    @Test
    fun swipingAWorkoutDeletesAllOfItAndUndoPutsItAllBack() {
        val (workoutId, otherId) = runBlocking { writeTwoWorkouts() }
        val before = runBlocking { repository.workout(workoutId).first() }!!
        openHistory()
        val deletedSnapshot = runBlocking { summary(otherId) }

        compose.swipeLeft(compose.onNodeWithText("3 sets"))

        // The swipe only revealed; the tap on Delete does the deleting.
        compose.onNodeWithText("Delete").assertExists()
        compose.tapRevealedDelete()

        compose.waitForText(DELETED)
        compose.waitUntil(WAIT_MILLIS) { runBlocking { repository.workout(workoutId).first() } == null }

        compose.onNodeWithText("Undo").performClick()

        compose.waitUntil(WAIT_MILLIS) { runBlocking { repository.workout(workoutId).first() } != null }
        val after = runBlocking { repository.workout(workoutId).first() }!!
        assertEquals(before.workout, after.workout)
        assertEquals(
            before.movements.map { it.workoutMovement to it.sets },
            after.movements.map { it.workoutMovement to it.sets },
        )
        Thread.sleep(SETTLE_MILLIS)
        // Still there after the settle, and the row that stayed put is unchanged.
        assertEquals(before.workout, runBlocking { repository.workout(workoutId).first() }?.workout)
        assertEquals(deletedSnapshot, runBlocking { summary(otherId) })
        compose.waitForText("3 sets")
        compose.onNodeWithText("3 sets").assertIsDisplayed()
        compose.onAllNodes(hasText(DELETED)).assertCountEquals(0)
    }

    private fun openHistory() {
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText("3 sets")
    }

    /** Everything the database holds for one workout, so a restore can be compared whole. */
    private suspend fun summary(workoutId: Long) =
        repository
            .workout(workoutId)
            .first()
            ?.let { it.workout to it.movements.map { movement -> movement.workoutMovement to movement.sets } }

    /**
     * Two finished workouts: one with three sets and a note on it and on a
     * movement, and one with a single set, so the list keeps a row while the
     * other is swiped.
     */
    private suspend fun writeTwoWorkouts(): Pair<Long, Long> {
        val ids = repository.movements.first().associate { it.movement.name to it.movement.id }
        val noted = repository.startWorkout()
        val squat = repository.addMovement(noted, ids.getValue(BACK_SQUAT))
        repeat(2) { repository.logSet(squat, SetValues.WeightReps(GRAMS_225_LB, reps = 5)) }
        val bench = repository.addMovement(noted, ids.getValue(BENCH_PRESS))
        repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
        repository.updateWorkoutNote(noted, "felt strong")
        repository.updateMovementNote(bench, "pause at the chest")
        repository.finishWorkout(noted)

        val single = repository.startWorkout()
        val press = repository.addMovement(single, ids.getValue(BACK_SQUAT))
        repository.logSet(press, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
        repository.finishWorkout(single)
        return noted to single
    }
}
