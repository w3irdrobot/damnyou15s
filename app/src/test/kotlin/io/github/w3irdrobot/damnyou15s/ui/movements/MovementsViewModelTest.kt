package io.github.w3irdrobot.damnyou15s.ui.movements

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.ui.TestViewModels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val DEADLIFT = "Barbell Deadlift"
private const val PLANK = "Plank"
private const val GRAMS_225_LB = 102_058
private val START = Instant.parse("2026-12-01T23:32:00Z")

/**
 * The Movements tab's own behavior: its sections and last-done days, and a
 * duplicate name keeping the create sheet open.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MovementsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val viewModels = TestViewModels()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = repositoryOn(START)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun loggedMovementsComeFirstWithTheirLastDoneDays() =
        runBlocking {
            logSet(START.minus(Duration.ofDays(7)), DEADLIFT)
            logSet(START, BENCH_PRESS)

            val viewModel = viewModel()
            val state = awaitResults(viewModel)

            // The latest use first, its day relative to today, then every
            // unlogged movement by name.
            assertEquals(listOf(BENCH_PRESS, DEADLIFT), state.logged.map { it.movement.name })
            assertEquals("Today", viewModel.loggedDay(state.logged.first()))
            assertEquals("Nov 24", viewModel.loggedDay(state.logged.last()))
            assertEquals(
                "3/4 Sit-Up",
                state.all
                    .first()
                    .movement.name,
            )
        }

    @Test
    fun aLaterAddWithoutSetsDoesNotChangeALoggedRowDay() =
        runBlocking {
            logSet(START.minus(Duration.ofDays(7)), BENCH_PRESS)
            val workoutId = repository.startWorkout()
            repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.finishWorkout(workoutId)

            val viewModel = viewModel()
            val state = awaitResults(viewModel)

            // The empty add is still the movement's latest use — the picker's
            // recents rank it — but the row's day is the workout that logged
            // its last set, the latest session its page counts.
            assertEquals("Nov 24", viewModel.loggedDay(state.logged.single { it.movement.name == BENCH_PRESS }))
        }

    @Test
    fun aMovementOnlyAddedToAWorkoutListsUnderAllNotLogged() =
        runBlocking {
            logSet(START, BENCH_PRESS)
            val workoutId = repository.startWorkout()
            repository.addMovement(workoutId, seededId(DEADLIFT))

            val viewModel = viewModel()
            val state = awaitResults(viewModel)

            // Added to the active workout but no set logged: not Logged yet.
            assertEquals(listOf(BENCH_PRESS), state.logged.map { it.movement.name })
            assertTrue(state.all.any { it.movement.name == DEADLIFT })
        }

    @Test
    fun aDuplicateNameKeepsTheCreateSheetOpen() =
        runBlocking {
            val viewModel = viewModel()
            var created = false

            viewModel.create(PLANK, MovementKind.TIME) { created = true }
            await { viewModel.duplicateName.value }
            assertFalse(created)

            viewModel.clearDuplicateName()
            viewModel.create("My Plank", MovementKind.TIME) { created = true }
            await { created }
            assertFalse(viewModel.duplicateName.value)
        }

    /** A finished workout started [at] with one 225 lb × 6 set of [name]. */
    private suspend fun logSet(
        at: Instant,
        name: String,
    ) {
        val past = repositoryOn(at)
        val workoutId = past.startWorkout()
        val entryId = past.addMovement(workoutId, seededId(name))
        past.logSet(entryId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
        past.finishWorkout(workoutId)
    }

    private fun viewModel() = viewModels.add(MovementsViewModel(repository, Clock.fixed(START, ZoneOffset.UTC)))

    /** Waits for the tab's sections, which are null until the movements load. */
    private suspend fun awaitResults(viewModel: MovementsViewModel): MovementsListUiState {
        val scope = CoroutineScope(Dispatchers.Default)
        val collector = scope.launch { viewModel.results.collect {} }
        try {
            val deadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < deadline) {
                viewModel.results.value?.let { return it }
                Thread.sleep(10)
            }
            error("the movements never loaded")
        } finally {
            collector.cancel()
        }
    }

    /** Waits for [condition], which a Room write on another dispatcher sets. */
    private fun await(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition()) {
            assertTrue("the condition never held", System.currentTimeMillis() < deadline)
            Thread.sleep(10)
        }
    }

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    private fun repositoryOn(now: Instant) =
        WorkoutRepository(database, Clock.fixed(now, ZoneOffset.UTC)) {
            readBundledMovements(context.assets)
        }
}
