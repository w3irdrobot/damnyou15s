package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val BENCH_VARIANT = "Bench Dips"
private const val LATER_BENCH = "Dumbbell Bench Press"

@RunWith(AndroidJUnit4::class)
class MovementPickerTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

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

    private fun openPicker() {
        compose.onNodeWithText("Add movement").performClick()
        compose.waitForText("ALL MOVEMENTS")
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
