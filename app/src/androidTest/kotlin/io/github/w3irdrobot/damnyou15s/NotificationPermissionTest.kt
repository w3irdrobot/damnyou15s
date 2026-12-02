package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The first Start workout asks for the notification permission; declining it
 * starts the workout anyway and is remembered, so the next workout asks
 * nothing. The system permission dialog itself is platform UI and is not
 * driven here; the rationale flow around it is.
 */
@RunWith(AndroidJUnit4::class)
class NotificationPermissionTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val rationale = "Keeps the workout clock on screen while you train."

    @Test
    fun theFirstStartAsksAndNotNowStartsTheWorkout() {
        compose.waitForText("Start workout")
        compose.onNodeWithText("Start workout").performClick()
        compose.onNodeWithText(rationale).assertIsDisplayed()

        compose.onNodeWithText("Not now").performClick()

        compose.waitForText("Stop")
    }

    @Test
    fun aDenialIsRememberedAcrossWorkouts() {
        compose.waitForText("Start workout")
        compose.onNodeWithText("Start workout").performClick()
        compose.onNodeWithText("Not now").performClick()
        compose.waitForText("Stop")

        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.onNodeWithText("Done").performClick()

        compose.waitForText("Start workout")
        compose.onNodeWithText("Start workout").performClick()

        compose.waitForText("Stop")
        assertTrue(
            "the rationale must not reappear after a single denial",
            compose.onAllNodesWithText(rationale).fetchSemanticsNodes().isEmpty(),
        )
    }
}
