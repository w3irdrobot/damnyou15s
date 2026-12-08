package io.github.w3irdrobot.damnyou15s

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import kotlin.math.roundToInt

// Longer than any screen change, the 150 ms fades included, at 16 ms a frame.
private const val FRAMES_TO_WATCH = 30

/** A bottom-bar tab, and the text its screen shows once it has read the empty database. */
private enum class Tab(
    val label: String,
    val settledText: String,
) {
    WORKOUT("Workout", "Start workout"),
    HISTORY("History", "No workouts yet"),
    MOVEMENTS("Movements", "ALL MOVEMENTS"),
    BODY("Body", "No entries yet"),
}

private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

/**
 * Switching tabs has no animation (D-031): every frame drawn while the app
 * moves from one tab to another shows the tab it leaves or the tab it opens,
 * never the two over each other. The system animations are on, as on a
 * phone, and the test clock steps the switch one frame at a time.
 */
@RunWith(AndroidJUnit4::class)
class TabSwitchTest {
    private val compose = createAppRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(AnimationsOnRule()).around(compose)

    @Test
    fun workoutToHistoryShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.WORKOUT, Tab.HISTORY)

    @Test
    fun workoutToMovementsShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.WORKOUT, Tab.MOVEMENTS)

    @Test
    fun workoutToBodyShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.WORKOUT, Tab.BODY)

    @Test
    fun historyToWorkoutShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.HISTORY, Tab.WORKOUT)

    @Test
    fun historyToMovementsShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.HISTORY, Tab.MOVEMENTS)

    @Test
    fun historyToBodyShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.HISTORY, Tab.BODY)

    @Test
    fun movementsToWorkoutShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.MOVEMENTS, Tab.WORKOUT)

    @Test
    fun movementsToHistoryShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.MOVEMENTS, Tab.HISTORY)

    @Test
    fun movementsToBodyShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.MOVEMENTS, Tab.BODY)

    @Test
    fun bodyToWorkoutShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.BODY, Tab.WORKOUT)

    @Test
    fun bodyToHistoryShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.BODY, Tab.HISTORY)

    @Test
    fun bodyToMovementsShowsOneTabInEveryFrame() = assertEveryFrameShowsOneTab(Tab.BODY, Tab.MOVEMENTS)

    /**
     * Shows [to] and then [from] settled, so both have read the database and
     * come back drawn as they were, then switches from one to the other a
     * frame at a time.
     */
    private fun assertEveryFrameShowsOneTab(
        from: Tab,
        to: Tab,
    ) {
        openSettled(to)
        val toScreen = captureScreen()
        openSettled(from)
        val fromScreen = captureScreen()

        compose.mainClock.autoAdvance = false
        waitsOutIgnoredTaps = false
        try {
            tabNode(to).performClick()
            repeat(FRAMES_TO_WATCH) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val screen = captureScreen()
                val showsOneTab = screen.sameAs(fromScreen) || screen.sameAs(toScreen)
                assertTrue("frame ${frame + 1} of ${from.label} to ${to.label} shows neither tab alone", showsOneTab)
            }
        } finally {
            waitsOutIgnoredTaps = true
            compose.mainClock.autoAdvance = true
        }
    }

    private fun openSettled(tab: Tab) {
        tabNode(tab).performClick()
        compose.waitForText(tab.settledText)
        compose.waitForIdle()
    }

    private fun tabNode(tab: Tab) = compose.onAllNodes(isTab and hasText(tab.label)).onFirst()

    /** The app above the bottom bar, whose selected-tab marker animates on its own. */
    private fun captureScreen(): Bitmap {
        val app = compose.onRoot().captureToImage().asAndroidBitmap()
        val barTop =
            compose
                .onAllNodes(isTab)
                .onFirst()
                .fetchSemanticsNode()
                .boundsInRoot.top
                .roundToInt()
        return Bitmap.createBitmap(app, 0, 0, app.width, barTop)
    }
}
