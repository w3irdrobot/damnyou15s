package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

private const val BACK_SQUAT = "Barbell Squat"
private const val GRAMS_225_LB = 102_058
private const val GRAMS_184_6_LB = 83_733
private const val GRAMS_190_4_LB = 86_364
private val ENTRY_TIME = Instant.parse("2026-11-30T13:05:00Z")
private val OTHER_TIME = Instant.parse("2026-11-29T13:05:00Z")

/**
 * A revealed Delete never outlives the moment the user moves on (D-034): a
 * tap anywhere else closes it, and revealing another row closes the first,
 * so at most one Delete is up per screen. Taps that close the reveal are raw
 * touches, like a thumb, because semantics clicks never reach the window's
 * pointer stream.
 */
@RunWith(AndroidJUnit4::class)
class SwipeRevealTest {
    @get:Rule
    val compose = createAppRule()

    private val workouts: WorkoutRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    private val bodyWeights: BodyWeightRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.bodyWeightRepository

    @Test
    fun revealingASecondSetClosesTheFirstsDeleteInTheWorkout() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(2)

        compose.swipeLeft("Set 1")
        waitForDeleteButtons(1)

        compose.swipeLeft("Set 2")

        waitForDeleteButtons(1)
        val delete = deleteBounds()
        val first = compose.onNodeWithContentDescription("Set 1").fetchSemanticsNode().boundsInWindow
        val second = compose.onNodeWithContentDescription("Set 2").fetchSemanticsNode().boundsInWindow
        assertTrue(
            "the Delete belongs to the revealed row",
            delete.top >= second.top && delete.bottom <= second.bottom && first.top != second.top,
        )
    }

    @Test
    fun tappingTheScreenElsewhereClosesTheSetsDelete() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)

        compose.swipeLeft("Set 1")
        waitForDeleteButtons(1)

        tapOn(center(compose.onNodeWithText("Barbell Bench Press - Medium Grip").fetchSemanticsNode().boundsInWindow))

        waitForDeleteButtons(0)
    }

    @Test
    fun revealingASecondSetClosesTheFirstsDeleteInTheDetail() {
        writeTwoSetWorkout()
        openWorkoutDetail()

        compose.swipeLeft("Set 1")
        waitForDeleteButtons(1)

        compose.swipeLeft("Set 2")

        waitForDeleteButtons(1)
        val delete = deleteBounds()
        val second = compose.onNodeWithContentDescription("Set 2").fetchSemanticsNode().boundsInWindow
        assertTrue("the Delete belongs to the revealed row", delete.top >= second.top && delete.bottom <= second.bottom)
    }

    @Test
    fun tappingTheScreenElsewhereClosesTheDetailDelete() {
        writeTwoSetWorkout()
        openWorkoutDetail()

        compose.swipeLeft("Set 1")
        waitForDeleteButtons(1)

        tapOn(center(compose.onNodeWithText("1 movement · 2 sets").fetchSemanticsNode().boundsInWindow))

        waitForDeleteButtons(0)
    }

    @Test
    fun revealingAnotherWorkoutClosesTheFirstsDelete() {
        writeTwoWorkouts()
        openHistory()

        compose.swipeLeft(compose.onNodeWithText("2 sets"))
        waitForDeleteButtons(1)

        compose.swipeLeft(compose.onNodeWithText("1 set"))

        waitForDeleteButtons(1)
        val delete = deleteBounds()
        val single = compose.onNodeWithText("1 set").fetchSemanticsNode().boundsInWindow
        assertTrue(
            "the Delete belongs to the revealed card",
            delete.top >= single.top && delete.bottom <= single.bottom,
        )
    }

    @Test
    fun tappingTheScreenElsewhereClosesTheHistoryDelete() {
        writeTwoWorkouts()
        openHistory()

        compose.swipeLeft(compose.onNodeWithText("2 sets"))
        waitForDeleteButtons(1)

        // The tab is also labelled "History"; the top-bar title sits highest and is inert.
        val title = compose.onAllNodesWithText("History").fetchSemanticsNodes().minBy { it.boundsInWindow.top }
        tapOn(center(title.boundsInWindow))

        waitForDeleteButtons(0)
    }

    @Test
    fun revealingAnotherEntryClosesTheFirstsDelete() {
        writeTwoEntries()
        openBody()

        compose.swipeLeft(compose.onNodeWithText("184.6 lb"))
        waitForDeleteButtons(1)

        compose.swipeLeft(compose.onNodeWithText("190.4 lb"))

        waitForDeleteButtons(1)
        val delete = deleteBounds()
        val other = compose.onNodeWithText("190.4 lb").fetchSemanticsNode().boundsInWindow
        assertTrue("the Delete belongs to the revealed row", delete.top >= other.top && delete.bottom <= other.bottom)
    }

    @Test
    fun tappingTheScreenElsewhereClosesTheBodyDelete() {
        writeTwoEntries()
        openBody()

        compose.swipeLeft(compose.onNodeWithText("184.6 lb"))
        waitForDeleteButtons(1)

        tapOn(center(compose.onNodeWithText("Body weight").fetchSemanticsNode().boundsInWindow))

        waitForDeleteButtons(0)
    }

    private fun center(bounds: Rect) = Offset((bounds.left + bounds.right) / 2f, (bounds.top + bounds.bottom) / 2f)

    private fun waitForDeleteButtons(count: Int) {
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Delete").fetchSemanticsNodes().size == count
        }
    }

    private fun deleteBounds() = compose.onNodeWithText("Delete").fetchSemanticsNode().boundsInWindow

    private fun openHistory() {
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText("2 sets")
    }

    private fun openBody() {
        compose.waitForText("Body")
        compose.onNodeWithText("Body").performClick()
        compose.waitForText("184.6 lb")
    }

    private fun openWorkoutDetail() {
        compose.waitForText("History")
        compose.onNodeWithText("History").performClick()
        compose.waitForText("2 sets")
        compose.onNodeWithText("2 sets").performClick()
        compose.waitForText("1 movement · 2 sets")
    }

    /** Two finished workouts: one with two sets, one with one, so their cards read differently. */
    private fun writeTwoWorkouts() =
        runBlocking {
            val ids = workouts.movements.first().associate { it.movement.name to it.movement.id }
            val first = workouts.startWorkout()
            val bench = workouts.addMovement(first, ids.getValue(BENCH_PRESS))
            repeat(2) { workouts.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 5)) }
            workouts.finishWorkout(first)
            val second = workouts.startWorkout()
            val squat = workouts.addMovement(second, ids.getValue(BACK_SQUAT))
            workouts.logSet(squat, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
            workouts.finishWorkout(second)
        }

    /** One finished workout with two sets of bench, for the detail screen. */
    private fun writeTwoSetWorkout() =
        runBlocking {
            val ids = workouts.movements.first().associate { it.movement.name to it.movement.id }
            val workout = workouts.startWorkout()
            val bench = workouts.addMovement(workout, ids.getValue(BENCH_PRESS))
            repeat(2) { workouts.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 5)) }
            workouts.finishWorkout(workout)
        }

    private fun writeTwoEntries() =
        runBlocking {
            bodyWeights.add(GRAMS_184_6_LB, ENTRY_TIME)
            bodyWeights.add(GRAMS_190_4_LB, OTHER_TIME)
        }
}
