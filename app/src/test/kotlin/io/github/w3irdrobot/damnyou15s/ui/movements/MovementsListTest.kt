package io.github.w3irdrobot.damnyou15s.ui.movements

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.MovementUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

private val NOW = Instant.parse("2026-12-01T23:32:00Z")
private val YESTERDAY = Instant.parse("2026-11-30T23:32:00Z")

/**
 * The Movements tab's two sections (frame TlNuC-mmiO): the movements with
 * sets logged first in the order of their last-done days, then the rest by
 * name, and a typed query narrowing both the same way the picker searches. A
 * movement only added to a workout is not logged yet, so it lists with the
 * rest.
 */
class MovementsListTest {
    @Test
    fun loggedMovementsComeFirstInLastDoneOrder() {
        val bench = usage("Bench Press", lastUsed = NOW, lastDone = YESTERDAY, sets = 3)
        val squat = usage("Back Squat", lastUsed = NOW, lastDone = NOW, sets = 5)
        val lunge = usage("Walking Lunge", lastUsed = NOW, unloggedEntryId = 2)
        val plank = usage("Plank", lastUsed = YESTERDAY, lastDone = YESTERDAY, workouts = 9, sets = 1)
        val roller = usage("Ab Roller")

        val state = splitMovements(listOf(bench, squat, lunge, plank, roller), query = "")

        // The latest done first, then the one with more workouts behind it; a
        // later add without sets lifts no row past a later done one, and the
        // lunge has no sets yet, so it lists with the rest, by name.
        assertEquals(listOf(squat, plank, bench), state.logged)
        assertEquals(listOf(roller, lunge), state.all)
    }

    @Test
    fun aMovementOnlyAddedToAWorkoutIsNotLogged() {
        val added = usage("Bench Press", lastUsed = NOW, unloggedEntryId = 3)
        val logged = usage("Back Squat", lastUsed = NOW, lastDone = NOW, sets = 1)

        val state = splitMovements(listOf(added, logged), query = "")

        assertEquals(listOf(logged), state.logged)
        assertEquals(listOf(added), state.all)
    }

    @Test
    fun aQueryNarrowsBothSections() {
        val bench = usage("Barbell Bench Press", lastUsed = NOW, lastDone = NOW, sets = 1)
        val squat = usage("Back Squat", lastUsed = NOW, lastDone = NOW, sets = 1)
        val roller = usage("Ab Roller")

        val state = splitMovements(listOf(bench, squat, roller), query = "bench")

        assertEquals(listOf(bench), state.logged)
        assertTrue(state.all.isEmpty())
    }

    @Test
    fun aQueryOfOnlySymbolsMatchesJustTheExactName() {
        val symbols = usage("!!!")

        val state = splitMovements(listOf(symbols, usage("Ab Roller")), query = "!!!")

        assertEquals(listOf(symbols), state.all)
    }

    private fun usage(
        name: String,
        lastUsed: Instant? = null,
        lastDone: Instant? = null,
        workouts: Int = 1,
        unloggedEntryId: Long? = null,
        sets: Int = 0,
    ): MovementUsage =
        MovementUsage(
            movement =
                Movement(
                    name = name,
                    kind = MovementKind.WEIGHT_REPS,
                    distanceScale = if (name == "Walking Lunge") DistanceScale.SHORT else null,
                    isCustom = false,
                ),
            lastUsed = lastUsed,
            lastDoneAt = lastDone,
            workoutCount = workouts,
            lastUnloggedEntryId = unloggedEntryId,
            setCount = sets,
        )
}
