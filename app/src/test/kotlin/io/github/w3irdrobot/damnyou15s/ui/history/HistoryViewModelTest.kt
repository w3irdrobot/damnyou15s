package io.github.w3irdrobot.damnyou15s.ui.history

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.ui.components.PendingUndo
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import io.github.w3irdrobot.damnyou15s.ui.summary.StopSummaryUiState
import io.github.w3irdrobot.damnyou15s.ui.summary.StopSummaryViewModel
import io.github.w3irdrobot.damnyou15s.ui.summary.SummaryRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
private const val GRAMS_100_LB = 45_359
private const val GRAMS_110_LB = 49_895
private const val GRAMS_135_LB = 61_235
private const val GRAMS_150_LB = 68_039
private const val GRAMS_200_LB = 90_718
private const val GRAMS_225_LB = 102_058
private val START = Instant.parse("2026-12-01T23:32:00Z")

/**
 * The History list counts each workout's record sets for its PR badge, from
 * the same rule the stop summary lists them with.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class HistoryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository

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
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(DATABASE)
        Dispatchers.resetMain()
    }

    @Test
    fun theBadgeCountsEachWorkoutsRecordSets() =
        runBlocking {
            // A past workout whose 135 x 10 bench is the history.
            val past =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val pastWorkout = past.startWorkout()
            val pastBench = past.addMovement(pastWorkout, seededId(BENCH_PRESS))
            past.logSet(pastBench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            past.finishWorkout(pastWorkout)

            // A workout with one record bench and one that matches history.
            val november =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(4)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val novemberWorkout = november.startWorkout()
            val novemberBench = november.addMovement(novemberWorkout, seededId(BENCH_PRESS))
            november.logSet(novemberBench, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            november.logSet(novemberBench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            november.finishWorkout(novemberWorkout)

            // And one whose plank is logged for the first time.
            val workoutId = repository.startWorkout()
            val plank = repository.addMovement(workoutId, seededId(PLANK))
            repository.logSet(plank, SetValues.Time(105))
            repository.finishWorkout(workoutId)

            val items = awaitHistory().months.flatMap { it.workouts }

            assertEquals(1, items.single { it.workoutId == novemberWorkout }.prCount)
            assertEquals(0, items.single { it.workoutId == workoutId }.prCount)
        }

    @Test
    fun theActiveWorkoutsSetsAreHistoryForFinishedBadges() =
        runBlocking {
            // The active workout logs the movement's first-ever set.
            val activeWorkout = repository.startWorkout()
            val activeBench = repository.addMovement(activeWorkout, seededId(BENCH_PRESS))
            repository.logSet(activeBench, SetValues.WeightReps(GRAMS_100_LB, reps = 5))

            // An import lands a newer finished workout that beats it.
            val imported = importBench(at = START.plus(Duration.ofDays(1)), weightGrams = GRAMS_110_LB, reps = 5)

            val items = awaitHistory().months.flatMap { it.workouts }

            assertEquals(1, items.single { it.workoutId == imported.workoutId }.prCount)

            // The detail and the stop summary judge the same history.
            val detail = awaitDetail(imported.workoutId)
            assertEquals(setOf(imported.setId), detail.movements.single().records)
            assertEquals("1 movement · 1 set · 1 PR", detail.counts)
            val summary = awaitSummary(imported.workoutId)
            assertEquals(listOf(SummaryRecord(BENCH_PRESS, "110 lb × 5")), summary.records)
            assertEquals("1 movement · 1 set · 1 PR", summary.counts)
        }

    @Test
    fun anActiveSetDominatesALaterImportedWorkout() =
        runBlocking {
            val past =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val pastWorkout = past.startWorkout()
            val pastBench = past.addMovement(pastWorkout, seededId(BENCH_PRESS))
            past.logSet(pastBench, SetValues.WeightReps(GRAMS_100_LB, reps = 5))
            past.finishWorkout(pastWorkout)

            // The active workout beats the finished baseline.
            val activeWorkout = repository.startWorkout()
            val activeBench = repository.addMovement(activeWorkout, seededId(BENCH_PRESS))
            repository.logSet(activeBench, SetValues.WeightReps(GRAMS_200_LB, reps = 5))

            // The newer import beats the finished baseline but not the active set.
            val imported = importBench(at = START.plus(Duration.ofDays(1)), weightGrams = GRAMS_150_LB, reps = 5)

            val items = awaitHistory().months.flatMap { it.workouts }

            assertEquals(0, items.single { it.workoutId == imported.workoutId }.prCount)

            val detail = awaitDetail(imported.workoutId)
            val detailMovement = detail.movements.single()
            assertTrue(detailMovement.sets.none { it.id in detailMovement.records })
            assertEquals("1 movement · 1 set", detail.counts)
            val summary = awaitSummary(imported.workoutId)
            assertEquals(emptyList<SummaryRecord>(), summary.records)
            assertEquals("1 movement · 1 set", summary.counts)
        }

    @Test
    fun deletingAWorkoutAndUndoingItMoveTheBadges() =
        runBlocking {
            // 135 x 10 is the baseline; 225 x 6 beats it, and the later 225 x 5 only beats it without the 225 x 6.
            val baseline = benchWorkout(daysAgo = 7, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val beater = benchWorkout(daysAgo = 4, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val later = benchWorkout(daysAgo = 1, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = HistoryViewModel(repository, Clock.fixed(START, ZoneOffset.UTC))
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                awaitBadges(viewModel, mapOf(baseline to 0, beater to 1, later to 0))

                viewModel.deleteWorkout(beater)
                awaitBadges(viewModel, mapOf(baseline to 0, later to 1))
                val restore = awaitUndo(viewModel.undo)

                // The restore Undo launches, run here so it is done before the test ends.
                viewModel.undo.clear()
                restore.undo()
                awaitBadges(viewModel, mapOf(baseline to 0, beater to 1, later to 0))
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    /** A finished workout [daysAgo] days back with one bench set of [values]; returns its id. */
    private suspend fun benchWorkout(
        daysAgo: Long,
        values: SetValues.WeightReps,
    ): Long {
        val then =
            WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(daysAgo)), ZoneOffset.UTC)) {
                readBundledMovements(context.assets)
            }
        val workoutId = then.startWorkout()
        then.logSet(then.addMovement(workoutId, seededId(BENCH_PRESS)), values)
        then.finishWorkout(workoutId)
        return workoutId
    }

    /** Waits until History lists exactly [expected]'s workouts, each with its PR count. */
    private fun awaitBadges(
        viewModel: HistoryViewModel,
        expected: Map<Long, Int>,
    ) {
        var badges: Map<Long, Int>? = null
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            val workouts = viewModel.uiState.value as? HistoryUiState.Workouts
            badges = workouts?.months?.flatMap { it.workouts }?.associate { it.workoutId to it.prCount }
            if (badges == expected) return
            Thread.sleep(10)
        }
        error("History showed badges $badges, not $expected")
    }

    /** Waits for the deletion to offer Undo, and returns it. */
    private fun awaitUndo(undo: UndoTracker): PendingUndo {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            undo.pending.value?.let { return it }
            Thread.sleep(10)
        }
        error("the deletion never offered Undo")
    }

    /** A finished workout and set written the way an import writes them, with their own logged time. */
    private suspend fun importBench(
        at: Instant,
        weightGrams: Int,
        reps: Int,
    ): ImportedSet {
        val dao = database.workoutDao()
        val workoutId = dao.insertWorkout(Workout(startedAt = at, endedAt = at.plusSeconds(3_600)))
        val entryId = dao.addMovement(workoutId, seededId(BENCH_PRESS))
        dao.insertSets(
            listOf(
                SetEntry(
                    workoutMovementId = entryId,
                    position = 1,
                    loggedAt = at,
                    weightGrams = weightGrams,
                    reps = reps,
                ),
            ),
        )
        val setId =
            repository
                .workout(workoutId)
                .first { it != null }!!
                .movements
                .single()
                .sets
                .single()
                .id
        return ImportedSet(workoutId, setId)
    }

    private suspend fun awaitDetail(workoutId: Long): WorkoutDetailUiState {
        val scope = CoroutineScope(Dispatchers.Default)
        val settingsFile = File.createTempFile("detail-settings", ".preferences_pb")
        val viewModel =
            WorkoutDetailViewModel(
                workoutId = workoutId,
                repository = repository,
                unitSettings = UnitSettings.open(settingsFile, scope),
                clock = Clock.fixed(START, ZoneOffset.UTC),
            )
        val collector = scope.launch { viewModel.uiState.collect {} }
        try {
            val deadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < deadline) {
                viewModel.uiState.value?.let { return it }
                Thread.sleep(10)
            }
            error("the detail never loaded")
        } finally {
            collector.cancel()
            scope.cancel()
            settingsFile.delete()
        }
    }

    private suspend fun awaitSummary(workoutId: Long): StopSummaryUiState {
        val scope = CoroutineScope(Dispatchers.Default)
        val settingsFile = File.createTempFile("summary-settings", ".preferences_pb")
        val viewModel =
            StopSummaryViewModel(
                workoutId = workoutId,
                repository = repository,
                unitSettings = UnitSettings.open(settingsFile, scope),
                clock = Clock.fixed(START, ZoneOffset.UTC),
            )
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
            scope.cancel()
            settingsFile.delete()
        }
    }

    /** Waits for the history to load, which is Loading until the list is read. */
    private suspend fun awaitHistory(): HistoryUiState.Workouts {
        val scope = CoroutineScope(Dispatchers.Default)
        val viewModel = HistoryViewModel(repository, Clock.fixed(START, ZoneOffset.UTC))
        val collector = scope.launch { viewModel.uiState.collect {} }
        try {
            val deadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < deadline) {
                (viewModel.uiState.value as? HistoryUiState.Workouts)?.let { return it }
                Thread.sleep(10)
            }
            error("the history never loaded")
        } finally {
            collector.cancel()
        }
    }

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    private data class ImportedSet(
        val workoutId: Long,
        val setId: Long,
    )

    companion object {
        private const val DATABASE = "history-vm-test.db"
    }
}
