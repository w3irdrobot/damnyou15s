package io.github.w3irdrobot.damnyou15s.ui.summary

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val ROW = "record row"
private const val LONG_NAME = "Bulgarian Split Squat (Bodyweight)"

// Narrow enough that the long name wraps to three lines beside its value.
private val NARROW_WIDTH = 240.dp

/** How a line of the stop summary's Records block sizes itself around the movement's name. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
// Text only measures with real fonts under native graphics.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecordRowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun showRow(name: String) {
        compose.setContent {
            Box(Modifier.width(NARROW_WIDTH).testTag(ROW)) {
                RecordRow(SummaryRecord(name = name, value = "45 lb × 12"))
            }
        }
    }

    private fun nameLayout(name: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(name).fetchSemanticsNode()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    @Test
    fun aOneLineRecordIsTheFramesHeight() {
        showRow("Squat")

        compose.onNodeWithTag(ROW).assertHeightIsEqualTo(48.dp)
    }

    @Test
    fun aLongNameWrapsAndTheRowGrowsToHoldIt() {
        showRow(LONG_NAME)

        val layout = nameLayout(LONG_NAME)
        assertTrue("lines: ${layout.lineCount}", layout.lineCount >= 3)
        assertFalse("the name is clipped", layout.didOverflowHeight)
    }
}
