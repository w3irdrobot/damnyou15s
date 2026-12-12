package io.github.w3irdrobot.damnyou15s.ui.summary

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val PLANK = "Plank"
private const val GRAMS_135_LB = 61_235
private const val GRAMS_225_LB = 102_058
private val START = Instant.parse("2026-12-01T23:32:00Z")

/**
 * The stop summary lists exactly the workout's record sets, in movement then
 * set order, and counts them in its totals line only when there are any.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class StopSummaryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var settingsFile: File
    private val viewModels = TestViewModels()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        context.deleteDatabase(DATABASE)
        database =
            Room
                .databaseBuilder(context, AppDatabase::class.java, DATABASE)
                .allowMainThreadQueries()
                .build()
        repository =
            WorkoutRepository(database, Clock.fixed(START, ZoneOffset.UTC)) {
                readBundledMovements(context.assets)
            }
        settingsFile = File.createTempFile("settings", ".preferences_pb")
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
        context.deleteDatabase(DATABASE)
        settingsFile.delete()
        Dispatchers.resetMain()
    }

    @Test
    fun theSummaryListsTheWorkoutsRecordSets() =
        runBlocking {
            // A past workout, whose 135 x 10 bench and 1:30 plank are the history.
            val past =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val pastWorkout = past.startWorkout()
            val pastBench = past.addMovement(pastWorkout, seededId(BENCH_PRESS))
            past.logSet(pastBench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val pastPlank = past.addMovement(pastWorkout, seededId(PLANK))
            past.logSet(pastPlank, SetValues.Time(90))
            past.finishWorkout(pastWorkout)

            // This workout: a record bench, a dud bench, and a record plank.
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val plank = repository.addMovement(workoutId, seededId(PLANK))
            repository.logSet(plank, SetValues.Time(105))
            repository.finishWorkout(workoutId)

            val state = awaitSummary(workoutId)
            assertEquals(
                listOf(
                    SummaryRecord(BENCH_PRESS, "225 lb × 6"),
                    SummaryRecord(PLANK, "1:45"),
                ),
                state.records,
            )
            assertEquals("2 movements · 3 sets · 2 PRs", state.counts)
        }

    @Test
    fun aDropReadsWithAnArrowInTheRecap() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 6), SetType.DROP)
            repository.finishWorkout(workoutId)

            val state = awaitSummary(workoutId)
            assertEquals("225 × 8 → 135 × 6", state.movements.single().summary)
        }

    @Test
    fun aFirstSessionHasNoRecords() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            repository.finishWorkout(workoutId)

            val state = awaitSummary(workoutId)
            assertEquals(emptyList<SummaryRecord>(), state.records)
            assertEquals("1 movement · 1 set", state.counts)
        }

    /** Waits for the summary of [workoutId], which is null until the workout is loaded. */
    private suspend fun awaitSummary(workoutId: Long): StopSummaryUiState {
        val scope = CoroutineScope(Dispatchers.Default)
        val viewModel = viewModel(workoutId, scope)
        val collector = scope.launch { viewModel.uiState.collect {} }
        try {
            val deadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < deadline) {
                viewModel.uiState.value?.let { return it }
                Thread.sleep(10)
            }
            error("the summary never loaded")
        } finally {
            collector.cancel()
        }
    }

    private fun viewModel(
        workoutId: Long,
        scope: CoroutineScope,
    ): StopSummaryViewModel =
        viewModels.add(
            StopSummaryViewModel(
                workoutId = workoutId,
                repository = repository,
                unitSettings = UnitSettings.open(settingsFile, scope),
                clock = Clock.fixed(START, ZoneOffset.UTC),
            ),
        )

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    companion object {
        private const val DATABASE = "stop-summary-vm-test.db"
    }
}
