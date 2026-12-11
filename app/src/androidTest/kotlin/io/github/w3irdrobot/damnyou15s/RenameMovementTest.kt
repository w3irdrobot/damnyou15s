package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val CUSTOM_NAME = "Backyard Sled Drag"
private const val NEW_NAME = "Backyard Sled Push"
private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

/** A movement Alex created is renamed from its page; a built-in one offers no Rename (D-036). */
@RunWith(AndroidJUnit4::class)
class RenameMovementTest {
    @get:Rule
    val compose = createAppRule()

    private val repository: WorkoutRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    @Test
    fun aCustomMovementIsRenamedButNotOntoAnotherMovementsName() {
        val movementId = runBlocking { logOneCustomWorkout() }
        openMovementsTab()
        compose.onNodeWithText(CUSTOM_NAME).performClick()
        compose.waitForText("SESSIONS")

        compose.onNodeWithContentDescription("Movement actions").performClick()
        compose.onNodeWithText("Rename").performClick()
        compose.waitForText("Rename movement")
        val nameField = compose.onNode(hasSetTextAction())
        nameField.performTextClearance()
        nameField.performTextInput(BENCH_PRESS)
        compose.clickWhenStill(compose.onNodeWithText("Save"))
        compose.waitForText("A movement with that name already exists.")

        nameField.performTextClearance()
        nameField.performTextInput(NEW_NAME)
        compose.clickWhenStill(compose.onNodeWithText("Save"))
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodes(hasText("Rename movement")).fetchSemanticsNodes().isEmpty()
        }

        compose.waitForText(NEW_NAME)
        assertEquals(NEW_NAME, runBlocking { repository.movement(movementId).first()?.name })
    }

    @Test
    fun aBuiltInMovementsPageHasNoRename() {
        runBlocking { logOneBenchWorkout() }
        openMovementsTab()
        compose.onNodeWithText(BENCH_PRESS).performClick()
        compose.waitForText("SESSIONS")

        compose.onAllNodesWithContentDescription("Movement actions").assertCountEquals(0)
    }

    private fun openMovementsTab() {
        // The bottom bar's tab, not the top bar's title of the same name.
        compose.onAllNodes(isTab and hasText("Movements")).onFirst().performClick()
        compose.waitForText("LOGGED")
    }

    /** A finished workout with one set of a custom movement; returns the movement's id. */
    private suspend fun logOneCustomWorkout(): Long {
        val workoutId = repository.startWorkout()
        val entryId = requireNotNull(repository.createMovement(workoutId, CUSTOM_NAME, MovementKind.WEIGHT_REPS))
        repository.logSet(entryId, SetValues.WeightReps(weightGrams = null, reps = 10))
        repository.finishWorkout(workoutId)
        return requireNotNull(repository.movementIdOfEntry(entryId))
    }

    private suspend fun logOneBenchWorkout() {
        val benchId =
            repository.movements
                .first()
                .single { it.movement.name == BENCH_PRESS }
                .movement.id
        val workoutId = repository.startWorkout()
        val entryId = repository.addMovement(workoutId, benchId)
        repository.logSet(entryId, SetValues.WeightReps(weightGrams = null, reps = 5))
        repository.finishWorkout(workoutId)
    }
}
