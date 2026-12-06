package io.github.w3irdrobot.damnyou15s.ui.components

import android.app.Application
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Longer than the pop's spring takes to settle.
private const val SETTLE_MILLIS = 2_000L

// The badge's width as a share of its full width, within a pixel's rounding.
private const val POP_FROM_SHARE = 0.6f
private const val SHARE_TOLERANCE = 0.05f

/** How the PR pill pops when a record is logged. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PrBadgeTest {
    @get:Rule
    val compose = createComposeRule()

    private fun badgeWidth(): Dp {
        val bounds = compose.onNodeWithText("PR").getBoundsInRoot()
        return bounds.right - bounds.left
    }

    @Test
    fun aPoppingBadgeIsFirstDrawnSmallAndGrowsToFullSize() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PrBadge(pop = true) }

        val firstFrameWidth = badgeWidth()
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        val settledWidth = badgeWidth()

        assertEquals(POP_FROM_SHARE, firstFrameWidth / settledWidth, SHARE_TOLERANCE)
    }

    @Test
    fun aBadgeThatDoesNotPopIsDrawnFullSize() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PrBadge() }

        val firstFrameWidth = badgeWidth()
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)

        assertEquals(badgeWidth(), firstFrameWidth)
    }
}
