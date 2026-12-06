package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val CUSTOM_NAME = "Landmine Twist"
private const val BENCH_VARIANT = "Bench Dips"
private const val LATER_BENCH = "Dumbbell Bench Press"

// The bundled list has variants of it but no movement by this name (D-030).
private const val PLAIN_BENCH = "Bench Press"

// A name the create sheet accepts that has no letters or digits to search by.
private const val SYMBOLS_ONLY = "!!!"

@RunWith(AndroidJUnit4::class)
class MovementPickerTest {
    @get:Rule
    val compose = createAppRule()

    @Test
    fun pickerOpensWithRecentFirstAndRanksUsedBenchVariantAboveUnusedMatches() {
        compose.startWorkoutWithOneSet()
        openPicker()
        compose.addMovement(LATER_BENCH)
        compose.typeSet(weight = "45", reps = "8")
        compose.logSet(1)

        openPicker()
        compose.waitForText("RECENT")
        compose.waitUntil(WAIT_MILLIS) { !compose.isKeypadShowing() }
        assertAbove(LATER_BENCH, BENCH_PRESS)
        assertAbove(BENCH_PRESS, "ALL MOVEMENTS")

        compose.searchMovements("bEnCh")
        compose.waitForText(BENCH_VARIANT)

        assertAbove(LATER_BENCH, BENCH_PRESS)
        // The earlier assertion on LATER_BENCH distinguishes usage ranking from alphabetical order.
        assertAbove(BENCH_PRESS, BENCH_VARIANT)
    }

    @Test
    fun newTimedMovementAppearsInTheWorkoutRecentsAndSearch() {
        compose.startWorkout()
        openPicker()
        openCustomSheet()
        val time = compose.onNodeWithText("Time")
        time.performClick()
        time.assertIsSelected()
        compose.onNodeWithText("Create and add").performClick()

        compose.waitForText("Log set 1 as done")
        compose.onNodeWithContentDescription("Time").assertIsDisplayed()

        openPicker()
        compose.waitForText("RECENT")
        assertAbove(CUSTOM_NAME, "ALL MOVEMENTS")
        compose.searchMovements("TwIs")
        compose.waitForText(CUSTOM_NAME)
        compose.onNodeWithText(CUSTOM_NAME).assertIsDisplayed()
    }

    @Test
    fun nameMatchingAnExistingMovementIsRefusedAfterEditingTheSheet() {
        compose.startWorkout()
        openPicker()
        openCustomSheet()
        val nameField = hasSetTextAction() and !hasContentDescription("Search movements")
        compose.onNode(nameField).performTextReplacement("  ${BENCH_PRESS.lowercase()}  ")
        compose.clickWhenStill(compose.onNodeWithText("Create and add"), withTheKeypad = true)

        compose.waitForText("A movement with that name already exists.")
        compose.onNodeWithText("A movement with that name already exists.").assertIsDisplayed()
    }

    @Test
    fun aNameWithOnlyPartialMatchesCanBeCreatedFromBelowTheResults() {
        compose.startWorkout()
        openPicker()
        compose.searchMovements(PLAIN_BENCH)
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }

        // The keypad leaves about nine matches on screen, and this name has more
        // than that, so the results are scrolled to rather than waited for.
        val results = compose.onNode(hasScrollToIndexAction())
        results.performScrollToNode(hasText(LATER_BENCH))
        compose.onNodeWithText(LATER_BENCH).assertIsDisplayed()

        val createRow = hasText("Create “$PLAIN_BENCH”")
        results.performScrollToNode(createRow)
        compose.onNode(createRow).performClick()
        compose.waitForText("New movement")
        // The search's keypad goes down as the sheet opens, and moves its buttons.
        compose.clickWhenStill(compose.onNodeWithText("Create and add"))

        compose.waitForText("Log set 1")
        compose.onNodeWithText(PLAIN_BENCH).assertIsDisplayed()
    }

    @Test
    fun anExactNameInOtherCaseOffersNoCreateRow() {
        compose.startWorkout()
        openPicker()

        compose.searchMovements(BENCH_PRESS.uppercase())
        compose.waitForText(BENCH_PRESS)

        compose.onAllNodesWithText("Create “", substring = true).assertCountEquals(0)
    }

    @Test
    fun aNameOfOnlySymbolsIsFoundAgainWithoutACreateOffer() {
        compose.startWorkout()
        openPicker()
        compose.searchMovements(SYMBOLS_ONLY)
        compose.waitForText("Create “$SYMBOLS_ONLY”")
        compose.onNodeWithText("Create “$SYMBOLS_ONLY”").performClick()
        compose.waitForText("Create and add")
        // The search's keypad goes down as the sheet opens, and moves its buttons.
        compose.clickWhenStill(compose.onNodeWithText("Create and add"))
        compose.waitForText("Log set 1")

        compose.onNodeWithText("Add movement").performClick()
        compose.searchMovements(SYMBOLS_ONLY)

        val result = hasText(SYMBOLS_ONLY) and !hasSetTextAction()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("No movement by that name").assertCountEquals(0)
        compose.onAllNodesWithText("Create “", substring = true).assertCountEquals(0)
    }

    private fun openPicker() {
        compose.onNodeWithText("Add movement").performClick()
        compose.waitForText("ALL MOVEMENTS")
    }

    private fun openCustomSheet() {
        compose.searchMovements(CUSTOM_NAME)
        compose.waitForText("Create “$CUSTOM_NAME”")
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }
        compose.onNodeWithText("Create “$CUSTOM_NAME”").performClick()
        compose.waitForText("New movement")
        compose.waitUntil(WAIT_MILLIS) { !compose.isKeypadShowing() }
    }

    private fun assertAbove(
        upper: String,
        lower: String,
    ) {
        val upperY =
            compose
                .onNodeWithText(upper)
                .fetchSemanticsNode()
                .boundsInWindow.top
        val lowerY =
            compose
                .onNodeWithText(lower)
                .fetchSemanticsNode()
                .boundsInWindow.top
        assertTrue("$upper should appear above $lower", upperY < lowerY)
    }
}
