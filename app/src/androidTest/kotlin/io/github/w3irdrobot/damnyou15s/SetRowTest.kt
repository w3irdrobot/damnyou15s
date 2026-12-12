package io.github.w3irdrobot.damnyou15s

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.typedWeightToGrams
import io.github.w3irdrobot.damnyou15s.ui.components.SetRow
import io.github.w3irdrobot.damnyou15s.ui.theme.DamnYouTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

// The open movement card's inner width on the frames' 390 dp screen.
private val CARD_CONTENT_WIDTH = 342.dp

@RunWith(AndroidJUnit4::class)
class SetRowTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theLongestWeightKeepsItsUnitOnOneLine() {
        showSet(weight = "1999.99")

        val unitHeight = compose.onNodeWithText("lb").getBoundsInRoot().height
        val repsUnitHeight = compose.onNodeWithText("reps").getBoundsInRoot().height
        assertEquals(repsUnitHeight, unitHeight)
    }

    @Test
    fun oneRepIsLabelledRep() {
        showSet(weight = "225", reps = 1)

        compose.onNodeWithText("rep").assertIsDisplayed()
        compose.onNodeWithText("reps").assertDoesNotExist()
    }

    @Test
    fun aRecordDropShowsDropLeftOfThePrBadge() {
        showSet(weight = "225", reps = 5, type = SetType.DROP, isRecord = true)

        val drop = compose.onNodeWithText("DROP").getBoundsInRoot()
        val badge = compose.onNodeWithText("PR").getBoundsInRoot()
        assertTrue("DROP ($drop) should sit left of PR ($badge)", drop.right <= badge.left)
    }

    @Test
    fun aNonRecordDropShowsTheDropTag() {
        showSet(weight = "225", reps = 5, type = SetType.DROP)

        compose.onNodeWithText("DROP").assertIsDisplayed()
    }

    private fun showSet(
        weight: String,
        reps: Int = 5,
        type: SetType = SetType.NORMAL,
        isRecord: Boolean = false,
    ) {
        val set =
            SetEntry(
                workoutMovementId = 1,
                position = 1,
                loggedAt = Instant.EPOCH,
                weightGrams = typedWeightToGrams(weight, WeightUnit.LB),
                reps = reps,
                type = type,
            )
        compose.setContent {
            DamnYouTheme {
                SetRow(
                    set,
                    MovementKind.WEIGHT_REPS,
                    DisplayUnits(),
                    modifier = Modifier.width(CARD_CONTENT_WIDTH),
                    isRecord = isRecord,
                )
            }
        }
    }
}
