package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetValues
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// 104100 g is "229.5" lb; typed back it reads as 104099 g, so a save can only
// land there if the field reparsed what was typed instead of reusing the stored grams.
private const val ROUNDED_GRAMS = 104_100
private const val REPARSED_GRAMS = 104_099

// Long enough for a second deletion to land, if one was coming.
private const val SETTLE_MILLIS = 3_000L

@RunWith(AndroidJUnit4::class)
class EditSetTest {
    @get:Rule
    val compose = createAppRule()

    @Test
    fun tappingASetOpensTheSheetAndSaveChangesTheSet() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        val before = runBlocking { repository.activeSets() }

        compose.onNodeWithContentDescription("Set 1").performClick()
        compose.waitForText("Medium Grip, set 1", substring = true)
        // The log form behind the sheet has a "Reps" field too; the sheet's is the lower one.
        val reps =
            compose
                .onAllNodesWithContentDescription("Reps")
                .fetchSemanticsNodes()
                .withIndex()
                .maxByOrNull { it.value.boundsInWindow.top }!!
        compose
            .onAllNodesWithContentDescription("Reps")[reps.index]
            .performTextClearance()
        compose
            .onAllNodesWithContentDescription("Reps")[reps.index]
            .performTextInput("6")
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)

        assertEquals(listOf(6), activeSetsOnceChanged(before).map { it.reps })
    }

    @Test
    fun retypingTheDisplayedRoundedWeightSavesTheTypedValue() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        val entryId =
            runBlocking {
                val workoutId = repository.activeWorkout.first()!!.id
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements
                    .single()
                    .workoutMovement.id
            }
        runBlocking { repository.logSet(entryId, SetValues.WeightReps(ROUNDED_GRAMS, reps = 5)) }
        compose.waitForText("Log set 2")
        val before = runBlocking { repository.activeSets() }

        compose.onNodeWithContentDescription("Set 1").performClick()
        compose.waitForText("Medium Grip, set 1", substring = true)
        // The log form behind the sheet has a "Weight" field too; the sheet's is the lower one.
        val weights = compose.onAllNodesWithContentDescription("Weight")
        val sheetIndex =
            weights
                .fetchSemanticsNodes()
                .withIndex()
                .maxByOrNull { it.value.boundsInWindow.top }!!
                .index
        assertEquals(
            "229.5",
            weights[sheetIndex]
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.EditableText)
                ?.text,
        )
        weights[sheetIndex].performTextClearance()
        weights[sheetIndex].performTextInput("229.5")
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)

        val after = activeSetsOnceChanged(before)
        assertEquals(listOf(REPARSED_GRAMS), after.map { it.weightGrams })
        assertEquals(listOf(5), after.map { it.reps })
    }

    @Test
    fun deleteSetFromTheSheetAndUndoBringsItBack() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)

        compose.onNodeWithContentDescription("Set 1").performClick()
        compose.waitForText("Medium Grip, set 1", substring = true)
        // The keypad left up by logging goes down as the sheet opens, and moves Delete set.
        compose.clickWhenStill(compose.onNodeWithText("Delete set"))

        compose.waitForText("Set 1 deleted")
        assertEquals(0, runBlocking { repository.activeSets().size })

        compose.onNodeWithText("Undo").performClick()
        compose.waitForText("Log set 2")
        assertEquals(listOf(1), runBlocking { repository.activeSets().map { it.position } })
    }

    @Test
    fun swipingRevealsDeleteAndTappingItDeletesTheSetAndUndoRestoresIt() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)

        compose.swipeLeft("Set 1")

        // The swipe only revealed: the set is still there, behind Delete.
        compose.onNodeWithText("Delete").assertExists()
        assertEquals(1, runBlocking { repository.activeSets().size })

        compose.tapRevealedDelete()

        compose.waitForText("Set 1 deleted")
        assertEquals(0, runBlocking { repository.activeSets().size })

        compose.onNodeWithText("Undo").performClick()
        compose.waitForText("Log set 2")
        assertEquals(listOf(1), runBlocking { repository.activeSets().map { it.position } })
    }

    @Test
    fun aSwipeAloneRevealsDeleteWithoutDeleting() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)

        compose.swipeLeft("Set 1")

        // The swipe revealed the Delete button but deleted nothing: the set is
        // still in the workout, and no snackbar is up.
        compose.onNodeWithText("Delete").assertExists()
        compose.waitForText("Log set 2")
        assertEquals(1, runBlocking { repository.activeSets().size })
        compose.onAllNodes(hasText("deleted", substring = true)).assertCountEquals(0)

        // Tapping the row closes the reveal, and still deletes nothing.
        tapOn(
            compose
                .onNodeWithContentDescription("Set 1")
                .fetchSemanticsNode()
                .boundsInWindow.center,
        )
        Thread.sleep(SETTLE_MILLIS)
        compose.onAllNodesWithText("Delete").assertCountEquals(0)
        assertEquals(1, runBlocking { repository.activeSets().size })
    }

    @Test
    fun aSwipedSetUndoneStaysAfterTheSettleAndDeletesNothingElse() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        compose.typeSet(weight = "225", reps = "6")
        compose.logSet(2)

        compose.swipeLeft("Set 2")

        compose.tapRevealedDelete()

        compose.waitForText("Set 2 deleted")
        compose.onNodeWithText("Undo").performClick()
        compose.waitForText("Log set 3")

        // The restored row keeps the id it was deleted with, so its swipe state
        // must not come back revealed and delete it again.
        Thread.sleep(SETTLE_MILLIS)
        assertEquals(
            listOf(5, 6),
            runBlocking { repository.activeSets().sortedBy { it.position }.map { it.reps } },
        )
        compose.onAllNodesWithContentDescription("Set 2").assertCountEquals(1)
        compose.onAllNodes(hasText("Set 2 deleted")).assertCountEquals(0)
        compose.onAllNodesWithText("Delete").assertCountEquals(0)
    }

    @Test
    fun swipingOneOfThreeSetsLeavesTheOtherSetsAlone() {
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(2)
        compose.typeSet(weight = "225", reps = "6")
        compose.logSet(3)

        compose.swipeLeft("Set 1")

        compose.tapRevealedDelete()

        // One swipe reveals, one tap deletes; the two sets below survive and close up.
        compose.waitForText("Set 1 deleted")
        assertEquals(
            listOf(5, 6),
            runBlocking { repository.activeSets().sortedBy { it.position }.map { it.reps } },
        )
    }

    private val repository
        get() =
            androidx.test.core.app.ApplicationProvider
                .getApplicationContext<DamnYouApplication>()
                .container.workoutRepository

    /**
     * The workout's sets once they differ from [before]. The sheet closes
     * before its write lands, so a read right after Save can still see the old
     * row; an edit that stores nothing new times out here.
     */
    private fun activeSetsOnceChanged(before: List<SetEntry>): List<SetEntry> {
        compose.waitUntil(WAIT_MILLIS) { runBlocking { repository.activeSets() } != before }
        return runBlocking { repository.activeSets() }
    }
}
