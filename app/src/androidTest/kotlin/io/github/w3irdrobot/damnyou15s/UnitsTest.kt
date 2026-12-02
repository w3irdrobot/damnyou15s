package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val GRAMS_225_LB = 102_058

// 100 kg reads 220.46 lb, which reads back as the same grams.
private const val GRAMS_100_KG = 100_000

/** The unit settings change what is shown and typed, never what is stored. */
@RunWith(AndroidJUnit4::class)
class UnitsTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container

    private val repository: WorkoutRepository
        get() = container.workoutRepository

    @Test
    fun switchingToKilogramsChangesWhatIsShownButNotWhatIsStored() {
        compose.startWorkoutWithOneSet()
        compose.chooseInSettings("kg")

        compose.onNodeWithText("Back to workout").performClick()

        compose.waitForText("102.06")
        compose.onNodeWithContentDescription("Weight").assertTextEquals("102.06")
        // The set's unit and the field's.
        compose.onAllNodesWithText("kg").assertCountEquals(2)
        assertEquals(listOf(GRAMS_225_LB), runBlocking { repository.activeSets() }.map { it.weightGrams })
    }

    @Test
    fun switchingBackToPoundsShowsTheOriginalNumbers() {
        compose.startWorkoutWithOneSet()
        compose.chooseInSettings("kg")
        compose.chooseInSettings("lb")

        compose.onNodeWithText("Back to workout").performClick()

        compose.waitForText("225")
        compose.onNodeWithContentDescription("Weight").assertTextEquals("225")
        assertEquals(listOf(GRAMS_225_LB), runBlocking { repository.activeSets() }.map { it.weightGrams })
    }

    @Test
    fun aWeightTypedInKilogramsIsStoredAsKilograms() {
        compose.grantAndOpenSettings()
        compose.onNodeWithText("kg").performClick()
        compose.waitUntilSelected("kg")
        pressBack()
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)

        compose.typeSet(weight = "100", reps = "5")
        compose.logSet(1)

        assertEquals(listOf(100_000), runBlocking { repository.activeSets() }.map { it.weightGrams })
    }

    @Test
    fun leavingSettingsRightAfterATapShowsTheFieldAndSetsInTheNewUnit() {
        compose.startWorkoutWithOneSet()
        compose.openSettingsFromTheWorkout()

        compose.onNodeWithText("kg").performClick()
        pressBack()
        compose.waitForText("Back to workout")
        compose.onNodeWithText("Back to workout").performClick()

        compose.waitForText("102.06")
        compose.onNodeWithContentDescription("Weight").assertTextEquals("102.06")
        compose.onAllNodesWithText("kg").assertCountEquals(2)
    }

    @Test
    fun aUnitChangeThatLandsAfterTheFieldIsFilledRewritesTheField() {
        compose.startWorkoutWithOneSet()
        compose.waitForText("225")

        changeSetting { setWeightUnit(WeightUnit.KG) }

        compose.waitForText("102.06")
        compose.onNodeWithContentDescription("Weight").assertTextEquals("102.06")
        compose.onAllNodesWithText("kg").assertCountEquals(2)
        compose.onAllNodesWithText("lb").assertCountEquals(0)
    }

    @Test
    fun aWeightTypedBeforeTheUnitChangesIsStoredAsTyped() {
        changeSetting { setWeightUnit(WeightUnit.KG) }
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "100", reps = "5")

        changeSetting { setWeightUnit(WeightUnit.LB) }
        compose.waitForText("220.46")
        compose.logSet(1)

        assertEquals(listOf(GRAMS_100_KG), runBlocking { repository.activeSets() }.map { it.weightGrams })
    }

    @Test
    fun theChoicesShowTheCurrentSettingsAndTheVersion() {
        compose.grantAndOpenSettings()

        compose.onNodeWithText("lb").assertIsSelected()
        compose.onNodeWithText("mi").assertIsSelected()
        compose.onNodeWithText(BuildConfig.VERSION_NAME).assertIsDisplayed()
    }

    /** From the workout screen, goes Home, picks [option] in Settings, and comes back to Home. */
    private fun AppRule.chooseInSettings(option: String) {
        openSettingsFromTheWorkout()
        onNodeWithText(option).performClick()
        waitUntilSelected(option)
        pressBack()
        waitForText("Back to workout")
    }

    private fun AppRule.openSettingsFromTheWorkout() {
        if (onAllNodes(hasText("Stop")).fetchSemanticsNodes().isNotEmpty()) {
            pressBack()
        }
        waitForText("Back to workout")
        onNodeWithContentDescription("Settings").performClick()
        waitForText("WEIGHT UNIT")
    }

    /** Writes a setting the way Settings does, landing whenever DataStore finishes it. */
    private fun changeSetting(write: suspend UnitSettings.() -> Unit) {
        runBlocking { container.unitSettings.write() }
    }

    /** The choice shows once DataStore has the write, which Compose's idling does not wait for. */
    private fun AppRule.waitUntilSelected(option: String) {
        waitUntil(WAIT_MILLIS) { runCatching { onNodeWithText(option).assertIsSelected() }.isSuccess }
    }

    private fun AppRule.grantAndOpenSettings() {
        grantNotificationPermission()
        waitForText("Start workout")
        onNodeWithContentDescription("Settings").performClick()
        waitForText("WEIGHT UNIT")
    }
}
