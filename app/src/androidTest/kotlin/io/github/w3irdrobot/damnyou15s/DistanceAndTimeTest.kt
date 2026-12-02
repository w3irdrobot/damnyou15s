package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val ROWING = "Rowing, Stationary"
private const val PLANK = "Plank"
private const val WALKING_LUNGE = "Bodyweight Walking Lunge"
private const val MM_HALF_MILE = 804_672
private const val MM_PER_MILE = 1_609_344
private const val MM_40_FT = 12_192
private const val MM_10_FT = 3_048
private const val MM_HUNDREDTH_MILE = 16_093

/** Logging distance and timed movements through the real app, including sets logged as done (D-020). */
@RunWith(AndroidJUnit4::class)
class DistanceAndTimeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container

    private val repository: WorkoutRepository
        get() = container.workoutRepository

    @Test
    fun aDistanceSetIsLoggedWithDistanceOnlyBothTimeOnlyOrNeither() {
        compose.startWorkout()
        compose.addMovement(ROWING)

        compose.replaceText("Distance", "0.5")
        compose.logSet(1)
        compose.typeKeys("Time", "758")
        compose.logSet(2)
        compose.replaceText("Distance", "")
        compose.logSet(3)
        compose.replaceText("Time", "")
        compose.logSetAsDone(4)

        val sets = runBlocking { repository.activeSets() }
        assertEquals(listOf(MM_HALF_MILE, MM_HALF_MILE, null, null), sets.map { it.distanceMm })
        assertEquals(listOf(null, 478, 478, null), sets.map { it.durationSeconds })
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onAllNodesWithText("7:58").assertCountEquals(2)
    }

    @Test
    fun aDistanceUnitChangeThatLandsAfterTheFieldIsFilledRewritesTheField() {
        compose.startWorkout()
        compose.addMovement(ROWING)
        compose.replaceText("Distance", "0.5")
        compose.logSet(1)

        // As a write from Settings that finishes after the workout has opened.
        runBlocking { container.unitSettings.setDistanceUnit(DistanceUnit.KM) }

        compose.waitForText("0.8")
        compose.onNodeWithContentDescription("Distance").assertTextEquals("0.8")
        compose.onAllNodesWithText("mi").assertCountEquals(0)
        compose.logSet(2)
        val sets = runBlocking { repository.activeSets() }
        assertEquals(listOf(MM_HALF_MILE, MM_HALF_MILE), sets.map { it.distanceMm })
    }

    @Test
    fun tappingTheUnitSwitchesToFeetWithoutChangingTheStoredDistance() {
        compose.startWorkout()
        compose.addMovement(ROWING)
        compose.replaceText("Distance", "1")
        compose.logSet(1)
        compose.onNodeWithText("1.0").assertIsDisplayed()

        compose.onNodeWithContentDescription("Distance in miles").performClick()

        compose.waitForText("5280")
        compose.onNodeWithContentDescription("Distance").assertTextEquals("5280")
        compose.onNodeWithContentDescription("Distance in feet").assertIsDisplayed()
        assertEquals(MM_PER_MILE, runBlocking { repository.activeSets() }.single().distanceMm)
    }

    @Test
    fun switchingBackShowsTheOriginalDistance() {
        compose.startWorkout()
        compose.addMovement(ROWING)
        compose.replaceText("Distance", "1.25")
        compose.logSet(1)

        compose.onNodeWithContentDescription("Distance in miles").performClick()
        compose.waitForText("6600")
        compose.onNodeWithContentDescription("Distance in feet").performClick()

        compose.waitForText("1.25")
        compose.onNodeWithContentDescription("Distance").assertTextEquals("1.25")
    }

    @Test
    fun fortyFeetIsLoggedAndReadsFortyFeet() {
        compose.startWorkout()
        compose.addMovement(WALKING_LUNGE)

        compose.replaceText("Distance", "40")
        compose.logSet(1)

        compose.onNodeWithContentDescription("Distance in feet").assertIsDisplayed()
        compose.onAllNodesWithText("40").assertCountEquals(2)
        assertEquals(MM_40_FT, runBlocking { repository.activeSets() }.single().distanceMm)
    }

    @Test
    fun aPrefilledFortyFeetKeepsItsLengthThroughMilesAndBack() {
        compose.startWorkout()
        compose.addMovement(WALKING_LUNGE)
        compose.replaceText("Distance", "40")
        compose.logSet(1)

        compose.onNodeWithContentDescription("Distance in feet").performClick()
        compose.waitForText("0.01")
        compose.logSet(2)
        compose.onNodeWithContentDescription("Distance in miles").performClick()

        compose.waitUntil(WAIT_MILLIS) { compose.fieldText("Distance") == "40" }
        val stored = runBlocking { repository.activeSets() }.map { it.distanceMm }
        assertEquals(listOf(MM_40_FT, MM_40_FT), stored)
    }

    @Test
    fun milesTypedBackOverASwitchedDistanceAreLoggedAsTyped() {
        compose.startWorkout()
        compose.addMovement(WALKING_LUNGE)
        compose.replaceText("Distance", "40")
        compose.logSet(1)
        compose.onNodeWithContentDescription("Distance in feet").performClick()
        compose.waitForText("0.01")

        compose.replaceText("Distance", "")
        compose.typeKeys("Distance", "0.01")
        compose.logSet(2)

        val stored = runBlocking { repository.activeSets() }.map { it.distanceMm }
        assertEquals(listOf(MM_40_FT, MM_HUNDREDTH_MILE), stored)
    }

    @Test
    fun zeroMilesTypedBackOverASwitchedDistanceIsRejected() {
        compose.startWorkout()
        compose.addMovement(WALKING_LUNGE)
        compose.replaceText("Distance", "10")
        compose.logSet(1)
        compose.onNodeWithContentDescription("Distance in feet").performClick()
        compose.waitForText("0.0")

        compose.replaceText("Distance", "")
        compose.typeKeys("Distance", "0.0")

        compose.waitForText("More than 0")
        compose.onNodeWithText("Log set 2").assertIsNotEnabled()
        assertEquals(listOf(MM_10_FT), runBlocking { repository.activeSets() }.map { it.distanceMm })
    }

    @Test
    fun theScaleChoiceIsRememberedInTheNextWorkout() {
        compose.startWorkout()
        compose.addMovement(ROWING)
        compose.onNodeWithContentDescription("Distance in miles").performClick()
        compose.waitForText("ft")
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForText("Done")
        compose.onNodeWithText("Done").performClick()

        compose.startWorkout()
        compose.addMovement(ROWING)

        compose.onNodeWithContentDescription("Distance in feet").assertIsDisplayed()
    }

    @Test
    fun aTimeTypedOneFourFiveReads145AndStores105Seconds() {
        compose.startWorkout()
        compose.addMovement(PLANK)

        compose.typeKeys("Time", "145")

        compose.onNodeWithContentDescription("Time").assertTextEquals("1:45")
        compose.logSet(1)
        val set = runBlocking { repository.activeSets().single() }
        assertEquals(105, set.durationSeconds)
    }

    @Test
    fun blankSetsAreLoggedAsDoneAndCountedAsSets() {
        compose.startWorkout()
        compose.addMovement(WALKING_LUNGE)

        compose.logSetAsDone(1)
        compose.logSetAsDone(2)
        compose.onNodeWithText("Add movement").performClick()
        compose.addMovement(PLANK)

        compose.waitForText("2 sets done")
        compose.onNodeWithText("2 sets").assertIsDisplayed()
        val sets = runBlocking { repository.activeSets() }
        assertEquals(2, sets.size)
    }
}
