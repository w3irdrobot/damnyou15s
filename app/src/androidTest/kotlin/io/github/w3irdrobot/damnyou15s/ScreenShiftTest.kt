package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

// Longer than the 150 ms fade, at 16 ms a frame.
private const val FRAMES_TO_WATCH = 30

// The fade is over by about frame 10; the first frames are the slow part of the easing.
private const val FADE_FRAMES = 10

// A pixel well inside the bar's background, far from any icon or label.
private const val BAR_PROBE_X = 4

// Long enough for the push fade to be over before the pop begins.
private const val SETTLE_MILLIS = 1_000L

private val BAR_COLOR = Palette.surface.toArgb()
private val GROUND_COLOR = Palette.ground.toArgb()

/**
 * A pushed or popped screen fades over the old one (D-031), and the old
 * screen paints once: its content never moves while the fade runs, not even
 * when the bottom bar leaves with a push or returns with a pop (D-034). The
 * bar fades with the screens, so mid-fade it is a blend of its color and
 * what is under it; a bar that jumps in or out shows up as a pixel that is
 * fully one or the other before the fade could have got there. The system
 * animations are on, as on a phone, and the test clock steps the fade one
 * frame at a time, reading where the old screen's content sits.
 */
@RunWith(AndroidJUnit4::class)
class ScreenShiftTest {
    private val compose = createAppRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(AnimationsOnRule()).around(compose)

    @Before
    fun grantTheNotification() {
        // The first Start workout would otherwise open the permission rationale,
        // a dialog window of its own over Home, instead of the workout screen.
        grantNotificationPermission()
        // Home draws nothing until its first database read returns; don't sample it before it does.
        compose.waitForText("Start workout")
    }

    @Test
    fun homeHoldsStillWhileSettingsFadesIn() =
        theOldScreenHoldsStill(whatIsThere = { homeContent() }) {
            compose.onNodeWithContentDescription("Settings").performClick()
        }

    @Test
    fun homeHoldsStillWhileTheWorkoutFadesIn() =
        theOldScreenHoldsStill(whatIsThere = { homeContent() }) {
            compose.onNodeWithText("Start workout").performClick()
        }

    @Test
    fun settingsHoldsStillWhileItFadesOutOverHome() {
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("Default rest")

        theOldScreenHoldsStill(whatIsThere = { settingsContent() }) {
            compose.onNodeWithContentDescription("Back").performClick()
        }
    }

    @Test
    fun theWorkoutHoldsStillWhileItFadesOutOverHome() {
        compose.onNodeWithText("Start workout").performClick()
        compose.waitForText("Stop")

        theOldScreenHoldsStill(whatIsThere = { workoutContent() }) {
            compose.onNodeWithContentDescription("Back").performClick()
        }
    }

    @Test
    fun theBottomBarFadesOutWithTheScreenUnderIt() {
        val barY = barSampleY()
        assertEquals(BAR_COLOR, barPixel(barY))

        compose.mainClock.autoAdvance = false
        waitsOutIgnoredTaps = false
        try {
            compose.onNodeWithContentDescription("Settings").performClick()
            val midFade = barBlendedWhileFading(barY)
            assertTrue("the bar jumped instead of fading out with Home", midFade)
            assertEquals(GROUND_COLOR, barPixel(barY))
        } finally {
            waitsOutIgnoredTaps = true
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun theBottomBarFadesInWithTheScreenReturning() {
        val barY = barSampleY()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("Default rest")
        compose.waitForIdle()
        Thread.sleep(SETTLE_MILLIS)
        assertEquals(GROUND_COLOR, barPixel(barY))

        compose.mainClock.autoAdvance = false
        waitsOutIgnoredTaps = false
        try {
            compose.onNodeWithContentDescription("Back").performClick()
            val midFade = barBlendedWhileFading(barY)
            assertTrue("the bar jumped instead of fading in with Home", midFade)
            assertEquals(BAR_COLOR, barPixel(barY))
        } finally {
            waitsOutIgnoredTaps = true
            compose.mainClock.autoAdvance = true
        }
    }

    /**
     * Steps the fade [FRAMES_TO_WATCH] frames and reports whether the bar's
     * probe pixel ever showed a blend of its own color and what is under it,
     * which is what a fade looks like and all a jump lacks.
     */
    private fun barBlendedWhileFading(barY: Int): Boolean {
        var sawBlend = false
        repeat(FRAMES_TO_WATCH) { frame ->
            compose.mainClock.advanceTimeByFrame()
            if (frame < FADE_FRAMES) {
                val pixel = barPixel(barY)
                if (pixel != BAR_COLOR && pixel != GROUND_COLOR) {
                    sawBlend = true
                }
            }
        }
        return sawBlend
    }

    /** Where the bar's background sits: the height of its "Workout" label, well above any icon or gesture area. */
    private fun barSampleY(): Int =
        compose
            .onNodeWithText("Workout")
            .fetchSemanticsNode()
            .boundsInWindow
            .let { ((it.top + it.bottom) / 2f).toInt() }

    private fun barPixel(y: Int): Int =
        compose
            .onRoot()
            .captureToImage()
            .asAndroidBitmap()
            .getPixel(BAR_PROBE_X, y)

    /**
     * Steps [pushOrPop] frame by frame through the fade it starts, and holds
     * the old screen's content where it was: the bar's slot never resizes the
     * screen being left, so its controls sit in the same place in every frame
     * until the fade ends and the old screen leaves the tree.
     */
    private fun theOldScreenHoldsStill(
        whatIsThere: () -> List<Rect>,
        pushOrPop: () -> Unit,
    ) {
        val before = whatIsThere()
        compose.mainClock.autoAdvance = false
        waitsOutIgnoredTaps = false
        try {
            pushOrPop()
            var frame = 0
            var watched = 0
            while (frame < FRAMES_TO_WATCH) {
                compose.mainClock.advanceTimeByFrame()
                frame++
                val now =
                    try {
                        whatIsThere()
                    } catch (error: AssertionError) {
                        break
                    }
                watched++
                assertEquals("frame $frame moved the old screen", before, now)
            }
            assertTrue("the old screen left after only $watched frames, before the fade could run", watched >= 5)
        } finally {
            waitsOutIgnoredTaps = true
            compose.mainClock.autoAdvance = true
        }
    }

    /** Where the Home screen's controls sit, above the bottom bar. */
    private fun homeContent(): List<Rect> =
        listOf(
            compose.onNodeWithText("Start workout").fetchSemanticsNode().boundsInWindow,
            compose.onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInWindow,
        )

    /** Where the Settings screen's controls sit, full-bleed to the bottom. */
    private fun settingsContent(): List<Rect> =
        listOf(
            compose.onNodeWithText("Settings").fetchSemanticsNode().boundsInWindow,
            compose.onNodeWithText("Default rest").fetchSemanticsNode().boundsInWindow,
        )

    /** Where the active workout's controls sit, full-bleed to the bottom. */
    private fun workoutContent(): List<Rect> =
        listOf(
            compose.onNodeWithText("Stop").fetchSemanticsNode().boundsInWindow,
            compose.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInWindow,
        )
}
