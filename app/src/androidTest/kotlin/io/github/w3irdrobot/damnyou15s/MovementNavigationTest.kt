package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

/**
 * The Movements tab's pages navigate where they promise: a movement row opens
 * its progression page, and a session row there opens the workout its sets
 * were logged in.
 */
@RunWith(AndroidJUnit4::class)
class MovementNavigationTest {
    @get:Rule
    val compose = createAppRule()

    private val repository: WorkoutRepository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    @Test
    fun aSessionRowOpensTheWorkoutItWasLoggedIn() {
        runBlocking { logOneBenchWorkout() }

        openMovementsTab()
        compose.onNodeWithText(BENCH_PRESS).performClick()
        compose.waitForText("SESSIONS")
        // The session row's sets, the row's own text: the record card's day
        // is also "Today", but no other node reads "225 × 5".
        compose.onNodeWithText("225 × 5").performClick()

        compose.waitForText("1 movement · 1 set", substring = true)
    }

    private fun openMovementsTab() {
        // The bottom bar's tab, not the top bar's title of the same name.
        compose.onAllNodes(isTab and hasText("Movements")).onFirst().performClick()
        compose.waitForText("LOGGED")
    }

    /** A finished workout, started now, with one 225 lb × 5 bench press set. */
    private suspend fun logOneBenchWorkout() {
        val benchId =
            repository.movements
                .first()
                .single { it.movement.name == BENCH_PRESS }
                .movement.id
        val workoutId = repository.startWorkout()
        val entryId = repository.addMovement(workoutId, benchId)
        repository.logSet(entryId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
        repository.finishWorkout(workoutId)
    }

    private companion object {
        private const val GRAMS_225_LB = 102_058
    }
}
