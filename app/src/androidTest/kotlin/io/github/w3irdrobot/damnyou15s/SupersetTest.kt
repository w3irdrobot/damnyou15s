package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val CURL = "Barbell Curl"

/** A two-way superset built through the card menu and the picker, then logged a round (D-037). */
@RunWith(AndroidJUnit4::class)
class SupersetTest {
    @get:Rule
    val compose = createAppRule()

    private val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container

    @Test
    fun aRoundSwitchesCardsAndRestsOnlyAfterTheSecondMovement() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)

        // A card outside a superset offers linking but not unlinking.
        compose.onNodeWithContentDescription("Movement actions").performClick()
        compose.waitForText("Add superset movement")
        compose.onAllNodesWithText("Remove from superset").assertCountEquals(0)
        compose.onNodeWithText("Add superset movement").performClick()
        pickMovement(CURL)
        compose.waitForText("SUPERSET")

        // Start the round on the bench, above the curl.
        compose.onNodeWithText(BENCH_PRESS).performClick()
        compose.replaceText("Weight", "135")
        compose.replaceText("Reps", "10")
        compose.clickWhenStill(compose.onNodeWithText("Log set 1"))

        // The curl opens with no rest: the bench card would read Log set 2.
        compose.waitUntil(WAIT_MILLIS) { activeSetCount() == 1 }
        compose.waitForText("Log set 1")
        compose.onAllNodesWithText("Log set 2").assertCountEquals(0)
        compose.onAllNodesWithText("REST").assertCountEquals(0)
        assertNull(currentRest())
        Thread.sleep(LOG_COOLDOWN_MILLIS)

        compose.replaceText("Weight", "30")
        compose.replaceText("Reps", "12")
        compose.clickWhenStill(compose.onNodeWithText("Log set 1"))

        // The last member starts the rest and opens the bench for the next round.
        compose.waitForText("Log set 2")
        compose.waitForText("REST")
        compose.waitUntil(WAIT_MILLIS) { currentRest() != null }
    }

    @Test
    fun removingAMemberFromATwoWaySupersetLeavesTwoPlainCards() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.onNodeWithContentDescription("Movement actions").performClick()
        compose.clickWhenStill(compose.onNodeWithText("Add superset movement"))
        pickMovement(CURL)
        compose.waitForText("SUPERSET")

        compose.onNodeWithContentDescription("Movement actions").performClick()
        compose.clickWhenStill(compose.onNodeWithText("Remove from superset"))

        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodes(hasText("SUPERSET")).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun pickMovement(name: String) {
        compose.searchMovements(name)
        val result = hasText(name) and !hasSetTextAction()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(result).performClick()
        compose.waitForText("Log set", substring = true)
    }

    private fun activeSetCount(): Int = runBlocking { container.workoutRepository.activeSets().size }

    private fun currentRest(): RestTimerState? = runBlocking { container.restTimerStore.state.first() }
}
