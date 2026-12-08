package io.github.w3irdrobot.damnyou15s.ui.history

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
private const val BICYCLING = "Bicycling"
private const val MM_2_MI = 3_218_688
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
    private lateinit var pendingRestores: PendingRestores

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        context.deleteDatabase(DATABASE)
        database =
            Room
                .databaseBuilder(context, AppDatabase::class.java, DATABASE)
                .allowMainThreadQueries()
                .build()
        pendingRestores = PendingRestores()
        repository =
            WorkoutRepository(database, Clock.fixed(START, ZoneOffset.UTC), pendingRestores) {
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
            val viewModel = HistoryViewModel(repository, pendingRestores, Clock.fixed(START, ZoneOffset.UTC))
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

    @Test
    fun aPendingWorkoutUndoLocksItsMovementsKindsUntilUndone() =
        runBlocking {
            // An earlier bench session, so the workout's 225 x 6 is its record (D-020).
            val baseline = benchWorkout(daysAgo = 7, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            // The workout holds the bench's only later set, so the delete would leave it empty.
            val workoutId = benchWorkout(daysAgo = 1, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val bench = seededId(BENCH_PRESS)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = HistoryViewModel(repository, pendingRestores, Clock.fixed(START, ZoneOffset.UTC))
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                viewModel.deleteWorkout(workoutId)
                awaitUndo(viewModel.undo)
                assertTrue(pendingRestores.covers(bench))
                // Empty or not, its kind stays locked while the Undo could bring the set back.
                assertFalse(repository.setMovementKind(bench, MovementKind.TIME))

                viewModel.undo.undo()
                awaitRestored(workoutId)
                awaitBadges(viewModel, mapOf(baseline to 0, workoutId to 1))

                // The set and the workout came back exactly, and the kind never moved.
                awaitReleased(bench)
                assertEquals(MovementKind.WEIGHT_REPS, repository.movement(bench).first()?.kind)
                // The baseline's set and the restored one.
                assertEquals(2, repository.movementHistory(bench).first().size)
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun aDismissedWorkoutUndoReleasesItsCoverage() =
        runBlocking {
            val workoutId = benchWorkout(daysAgo = 1, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val bench = seededId(BENCH_PRESS)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = HistoryViewModel(repository, pendingRestores, Clock.fixed(START, ZoneOffset.UTC))
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                viewModel.deleteWorkout(workoutId)
                awaitUndo(viewModel.undo)
                assertFalse(repository.setMovementKind(bench, MovementKind.TIME))

                // The snackbar expired or was dismissed; the delete is final now.
                viewModel.undo.clear()

                assertFalse(pendingRestores.covers(bench))
                assertTrue(repository.setMovementKind(bench, MovementKind.TIME))
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun clearingTheViewModelEndsItsOffer() =
        runBlocking {
            val workoutId = benchWorkout(daysAgo = 1, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val bench = seededId(BENCH_PRESS)
            val scope = CoroutineScope(Dispatchers.Default)
            val store = ViewModelStore()
            val viewModel =
                ViewModelProvider(
                    store,
                    object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                            HistoryViewModel(repository, pendingRestores, Clock.fixed(START, ZoneOffset.UTC)) as T
                    },
                )[HistoryViewModel::class.java]
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                viewModel.deleteWorkout(workoutId)
                awaitUndo(viewModel.undo)
                assertTrue(pendingRestores.covers(bench))

                // Leaving History for good ends the offer, so the lock goes with it.
                store.clear()
                assertFalse(pendingRestores.covers(bench))
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun aNewerDeleteReleasesTheOlderOffersCoverage() =
        runBlocking {
            val benchWorkoutId = benchWorkout(daysAgo = 2, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val plankWorkoutId = finishedWorkout(daysAgo = 1, PLANK, SetValues.Time(durationSeconds = 105))
            val bench = seededId(BENCH_PRESS)
            val plank = seededId(PLANK)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = HistoryViewModel(repository, pendingRestores, Clock.fixed(START, ZoneOffset.UTC))
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                viewModel.deleteWorkout(benchWorkoutId)
                val benchOffer = awaitUndo(viewModel.undo)
                assertTrue(pendingRestores.covers(bench))

                viewModel.deleteWorkout(plankWorkoutId)
                awaitReplaced(viewModel.undo, benchOffer)
                // The newer delete replaced the older offer, so only the plank stays covered.
                assertFalse(pendingRestores.covers(bench))
                assertTrue(pendingRestores.covers(plank))

                viewModel.undo.undo()
                // The plank workout comes back; the replaced bench delete stays final.
                awaitRestored(plankWorkoutId)
                assertNull(repository.workout(benchWorkoutId).first())
                awaitReleased(plank)
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun aDistanceScaleChangeWhileAWorkoutUndoIsPendingDoesNotBlockIt() =
        runBlocking {
            val workoutId = finishedWorkout(daysAgo = 1, BICYCLING, SetValues.Distance(MM_2_MI, durationSeconds = 900))
            val bicycling = seededId(BICYCLING)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = HistoryViewModel(repository, pendingRestores, Clock.fixed(START, ZoneOffset.UTC))
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                viewModel.deleteWorkout(workoutId)
                awaitUndo(viewModel.undo)
                assertTrue(pendingRestores.covers(bicycling))

                // The scale is display-only (D-023): switching it never blocks the Undo.
                repository.setDistanceScale(bicycling, DistanceScale.SHORT)
                assertEquals(DistanceScale.SHORT, repository.movement(bicycling).first()?.distanceScale)

                viewModel.undo.undo()
                awaitRestored(workoutId)

                assertEquals(MovementKind.DISTANCE, repository.movement(bicycling).first()?.kind)
                assertEquals(DistanceScale.SHORT, repository.movement(bicycling).first()?.distanceScale)
                assertEquals(1, repository.movementHistory(bicycling).first().size)
                awaitReleased(bicycling)
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    /** A finished workout [daysAgo] days back with one bench set of [values]; returns its id. */
    private suspend fun benchWorkout(
        daysAgo: Long,
        values: SetValues.WeightReps,
    ): Long = finishedWorkout(daysAgo, BENCH_PRESS, values)

    /** A finished workout [daysAgo] days back with one set of [values] on the named movement; returns its id. */
    private suspend fun finishedWorkout(
        daysAgo: Long,
        name: String,
        values: SetValues,
    ): Long {
        val then =
            WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(daysAgo)), ZoneOffset.UTC)) {
                readBundledMovements(context.assets)
            }
        val workoutId = then.startWorkout()
        then.logSet(then.addMovement(workoutId, seededId(name)), values)
        then.finishWorkout(workoutId)
        return workoutId
    }

    /** Waits until the Undo's coverage of [movementId] lifts, which lands just after the restore. */
    private fun awaitReleased(movementId: Long) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (!pendingRestores.covers(movementId)) {
                return
            }
            Thread.sleep(10)
        }
        error("the coverage never lifted")
    }

    /** Waits until a newer delete has replaced [previous] as the pending offer. */
    private fun awaitReplaced(
        undo: UndoTracker,
        previous: PendingUndo,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (undo.pending.value !== previous) {
                return
            }
            Thread.sleep(10)
        }
        error("the newer delete never replaced the offer")
    }

    /** Waits until the workout is back in the database, as an Undo puts it. */
    private suspend fun awaitRestored(workoutId: Long) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (repository.workout(workoutId).first() != null) {
                return
            }
            Thread.sleep(10)
        }
        error("the workout never came back")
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
                pendingRestores = pendingRestores,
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
        val viewModel = HistoryViewModel(repository, pendingRestores, Clock.fixed(START, ZoneOffset.UTC))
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
