package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.SetType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A long time for a second write, if one was going to happen, to land. */
private const val SETTLE_MILLIS = 2_000L

/** The drop flow end to end: log a set, log a drop, and flip the tag in the edit sheet. */
@RunWith(AndroidJUnit4::class)
class DropSetTest {
    @get:Rule
    val compose = createAppRule()

    private val repository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    @Test
    fun loggingADropTagsTheRowAndTheSheetTurnsItOffAgain() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)

        // No sets yet, so no Log as drop.
        compose.onAllNodesWithText("Log as drop").assertCountEquals(0)

        compose.typeSet(weight = "225", reps = "8")
        compose.logSet(1)
        compose.waitForText("Log as drop")

        compose.replaceText("Weight", "185")
        compose.replaceText("Reps", "6")
        compose.onNodeWithText("Log as drop").performClick()
        compose.waitForText("Log set 3")
        compose.waitForText("DROP")

        // The drop is stored as a drop, and counts as its own numbered set.
        Thread.sleep(SETTLE_MILLIS)
        val sets = runBlocking { repository.activeSets() }
        assertEquals(listOf(SetType.NORMAL, SetType.DROP), sets.map { it.type })
        assertEquals(listOf(1, 2), sets.map { it.position })

        // A third set shows the next number, drops counted.
        compose.replaceText("Weight", "135")
        compose.replaceText("Reps", "9")
        compose.onNodeWithText("Log as drop").performClick()
        compose.waitForText("Log set 4")

        // Turn the tag off from the edit sheet. The row's description carries the marks ("Set 2, drop").
        compose.onNodeWithContentDescription("Set 2", substring = true).performClick()
        compose.waitForText("Drop set")
        compose.onNodeWithContentDescription("Drop set").performClick()
        // The keypad went down when the sheet took focus, so Save holds still without it.
        compose.clickWhenStill(compose.onNodeWithText("Save"))
        compose.waitUntil(WAIT_MILLIS) {
            runBlocking { repository.activeSets() }.single { it.position == 2 }.type == SetType.NORMAL
        }
        compose.onAllNodesWithText("DROP").assertCountEquals(1)
        assertEquals(
            listOf(SetType.NORMAL, SetType.NORMAL, SetType.DROP),
            runBlocking { repository.activeSets() }.map { it.type },
        )
    }

    @Test
    fun droppingWithRepsEmptyIsDisabledAndStoresNothing() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "8")
        compose.logSet(1)

        // Empty the reps field: both Log buttons sit disabled, like Log set.
        compose.onNodeWithContentDescription("Reps").performTextClearance()
        compose.onNodeWithText("Log set 2").assertIsNotEnabled()
        compose.onNodeWithText("Log as drop").assertIsNotEnabled()

        assertEquals(1, runBlocking { repository.activeSets() }.size)
    }

    @Test
    fun aDistanceMovementOffersNoDrop() {
        compose.startWorkout()
        compose.addMovement("Rowing, Stationary")
        compose.logSetAsDone(1)
        compose.onAllNodesWithText("Log as drop").assertCountEquals(0)
    }

    @Test
    fun aTimedMovementOffersNoDrop() {
        compose.startWorkout()
        compose.addMovement("Plank")
        compose.logSetAsDone(1)
        compose.onAllNodesWithText("Log as drop").assertCountEquals(0)
    }
}
