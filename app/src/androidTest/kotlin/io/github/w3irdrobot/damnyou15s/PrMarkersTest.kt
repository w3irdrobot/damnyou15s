package io.github.w3irdrobot.damnyou15s

import android.os.SystemClock
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

private const val CHIN_UP = "Chin-Up"

// The tag pops from 60% of its width; a pixel's rounding either way is fine.
private const val POP_FROM_SHARE = 0.6f
private const val SHARE_TOLERANCE = 0.05f

// Real time between the frames the test steps, about a frame at 60 Hz.
private const val FRAME_MILLIS = 16L

/**
 * Personal record markers through the real app: on a set as it is logged, in
 * the stop summary's Records block, and in History (D-018). Each test starts
 * from a fresh install, so it logs the history its records beat first.
 * Animations are on, as on a phone, so the tag's pop really runs.
 */
@RunWith(AndroidJUnit4::class)
class PrMarkersTest {
    private val compose = createAppRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(AnimationsOnRule()).around(compose)

    /** A finished first session of [movement] with one set, which carries no markers of its own. */
    private fun logFirstSession(
        movement: String,
        weight: String,
        reps: String,
    ) {
        compose.startWorkout()
        compose.addMovement(movement)
        compose.typeSet(weight = weight, reps = reps)
        compose.logSet(1)
        finishWorkout()
        compose.onNodeWithText("Done").performClick()
        compose.waitForText("Start workout")
    }

    private fun finishWorkout() {
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForText("Done")
    }

    /** After a 225 × 5 session, a new workout opens the bench with 235 × 5 typed, ready to log. */
    private fun typeABenchRecord() {
        logFirstSession(BENCH_PRESS, weight = "225", reps = "5")
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.replaceText("Weight", "235")
        compose.replaceText("Reps", "5")
    }

    /** After a 225 × 5 session, logs 235 × 5, 235 × 6, and 235 × 6 again in a new workout. */
    private fun logTwoBenchRecordsAndARepeat() {
        typeABenchRecord()
        compose.logSet(1)
        compose.replaceText("Reps", "6")
        compose.logSet(2)
        compose.logSet(3)
    }

    /**
     * The PR tag drawn inside the set row described as [row]. The row merges
     * its texts into one node for TalkBack, so the tag is looked for in the
     * unmerged tree, as its own text.
     */
    private fun prTagIn(row: String): SemanticsNodeInteraction =
        compose.onNode(hasText("PR") and hasAnyAncestor(hasContentDescription(row)), useUnmergedTree = true)

    private fun assertNoPrTagIn(row: String) {
        compose.onNodeWithContentDescription(row).assertIsDisplayed()
        compose
            .onAllNodes(hasText("PR") and hasAnyAncestor(hasContentDescription(row)), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    private fun SemanticsNodeInteraction.width(): Dp {
        val bounds = getBoundsInRoot()
        return bounds.right - bounds.left
    }

    @Test
    fun aSetThatBeatsHistoryIsTaggedPrAsItIsLogged() {
        logTwoBenchRecordsAndARepeat()

        prTagIn("Set 1, PR").assertIsDisplayed()
        prTagIn("Set 2, PR").assertIsDisplayed()
        // The repeat of 235 × 6 matched an earlier set, so it is no record.
        assertNoPrTagIn("Set 3")
    }

    @Test
    fun aBodyweightSetIsAPrOnlyWithMoreRepsThanTheWeightedSets() {
        logFirstSession(CHIN_UP, weight = "25", reps = "8")
        compose.startWorkout()
        compose.addMovement(CHIN_UP)
        compose.replaceText("Weight", "")
        compose.replaceText("Reps", "5")
        compose.logSet(1)
        compose.replaceText("Reps", "9")
        compose.logSet(2)

        assertNoPrTagIn("Set 1")
        prTagIn("Set 2, PR").assertIsDisplayed()
    }

    @Test
    fun aLoggedRecordsTagIsFirstDrawnSmallAndGrowsToFullSize() {
        typeABenchRecord()
        val logButton = compose.onNodeWithText("Log set 1")
        compose.awaitStill(logButton)

        // Frames run only when the test steps the clock, so the first frame
        // that draws the tag can be measured.
        compose.mainClock.autoAdvance = false
        logButton.performClick()
        val deadline = SystemClock.uptimeMillis() + WAIT_MILLIS
        while (compose.onAllNodes(hasContentDescription("Set 1, PR")).fetchSemanticsNodes().isEmpty()) {
            check(SystemClock.uptimeMillis() < deadline) { "The logged record never showed" }
            compose.mainClock.advanceTimeByFrame()
            Thread.sleep(FRAME_MILLIS)
        }
        val firstFrameWidth = prTagIn("Set 1, PR").width()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val settledWidth = prTagIn("Set 1, PR").width()

        assertEquals(POP_FROM_SHARE, firstFrameWidth / settledWidth, SHARE_TOLERANCE)
    }

    @Test
    fun theStopSummaryListsTheWorkoutsRecords() {
        logTwoBenchRecordsAndARepeat()

        finishWorkout()

        compose.onNodeWithText("1 movement · 3 sets · 2 PRs").assertIsDisplayed()
        compose.onNodeWithText("RECORDS").assertIsDisplayed()
        compose.onNodeWithText("235 lb × 5").assertIsDisplayed()
        compose.onNodeWithText("235 lb × 6").assertIsDisplayed()
        // Each record's line carries its own tag; nothing else on the summary does.
        compose.onAllNodesWithText("PR", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun historyCountsTheWorkoutsRecords() {
        logTwoBenchRecordsAndARepeat()
        finishWorkout()
        compose.onNodeWithText("Done").performClick()
        compose.waitForText("Start workout")

        compose.onNodeWithText("History").performClick()

        compose.waitForText("PR")
        // Only the second workout set records; its card shows the badge with their count.
        compose.onAllNodesWithText("PR").assertCountEquals(1)
        compose.onNode(hasText("PR") and hasText("2")).assertIsDisplayed()
        compose.onNode(hasText("PR") and hasText("2")).performClick()
        compose.waitForText("1 movement · 3 sets · 2 PRs")
    }
}
