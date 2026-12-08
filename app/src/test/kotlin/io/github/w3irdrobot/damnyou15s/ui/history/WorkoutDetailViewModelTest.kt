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
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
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
private const val GRAMS_135_LB = 61_235
private const val GRAMS_225_LB = 102_058
private val START = Instant.parse("2026-12-01T23:32:00Z")

/**
 * The workout detail marks its record sets and counts them in its totals
 * line, as the active workout and the stop summary do.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WorkoutDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var pendingRestores: PendingRestores
    private lateinit var settingsFile: File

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
        settingsFile = File.createTempFile("settings", ".preferences_pb")
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(DATABASE)
        settingsFile.delete()
        Dispatchers.resetMain()
    }

    @Test
    fun recordSetsAreMarkedAndCounted() =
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

            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            val record = repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val plank = repository.addMovement(workoutId, seededId(PLANK))
            repository.logSet(plank, SetValues.Time(105))
            repository.finishWorkout(workoutId)

            val state = awaitDetail(workoutId)

            assertEquals(setOf(record), state.movements.single { it.name == BENCH_PRESS }.records)
            assertEquals(emptySet<Long>(), state.movements.single { it.name == PLANK }.records)
            assertEquals("2 movements · 3 sets · 1 PR", state.counts)
        }

    @Test
    fun recordsSetInEarlierWorkoutsDoNotCountHere() =
        runBlocking {
            // The first-ever session carries no markers (D-020)...
            val first =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(14)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val firstWorkout = first.startWorkout()
            val firstBench = first.addMovement(firstWorkout, seededId(BENCH_PRESS))
            first.logSet(firstBench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            first.finishWorkout(firstWorkout)

            // ...but the next session's 225 x 6 is a record, and it is not this workout's.
            val second =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val secondWorkout = second.startWorkout()
            val secondBench = second.addMovement(secondWorkout, seededId(BENCH_PRESS))
            second.logSet(secondBench, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            second.finishWorkout(secondWorkout)

            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            repository.finishWorkout(workoutId)

            val state = awaitDetail(workoutId)

            // The movement's records all live in the earlier workout, so no set
            // here carries the marker and the totals line counts no PRs.
            val movement = state.movements.single { it.name == BENCH_PRESS }
            assertTrue(movement.sets.none { it.id in movement.records })
            assertEquals("1 movement · 2 sets", state.counts)
        }

    @Test
    fun aPendingSetUndoLocksTheMovementsKindUntilUndone() =
        runBlocking {
            val workoutId = seededBenchWorkout()
            val benchId = seededId(BENCH_PRESS)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = viewModel(workoutId, scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                val set = awaitSets(viewModel, BENCH_PRESS, count = 1).single()
                viewModel.deleteSet(set)
                awaitPending(viewModel.undo)
                assertTrue(pendingRestores.covers(benchId))
                // Empty or not, its kind stays locked while the Undo could bring the set back.
                assertFalse(repository.setMovementKind(benchId, MovementKind.TIME))

                viewModel.undo.undo()
                val restored = awaitSets(viewModel, BENCH_PRESS, count = 1).single()
                assertEquals(set.position, restored.position)
                assertEquals(set.weightGrams, restored.weightGrams)
                assertEquals(set.reps, restored.reps)
                awaitReleased(benchId)
                assertEquals(MovementKind.WEIGHT_REPS, repository.movement(benchId).first()?.kind)
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun aPendingMovementUndoLocksTheMovementsKindUntilUndone() =
        runBlocking {
            val workoutId = seededBenchWorkout()
            val benchId = seededId(BENCH_PRESS)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = viewModel(workoutId, scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                val entryId = awaitEntryId(viewModel, BENCH_PRESS)
                viewModel.removeMovement(entryId, BENCH_PRESS)
                awaitPending(viewModel.undo)
                assertTrue(pendingRestores.covers(benchId))
                assertFalse(repository.setMovementKind(benchId, MovementKind.TIME))

                viewModel.undo.undo()
                val restored = awaitSets(viewModel, BENCH_PRESS, count = 1).single()
                assertEquals(GRAMS_225_LB, restored.weightGrams)
                awaitReleased(benchId)
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun aPendingSetUndoReleasesWhenTheScreenIsLeft() =
        runBlocking {
            val workoutId = seededBenchWorkout()
            val benchId = seededId(BENCH_PRESS)
            val scope = CoroutineScope(Dispatchers.Default)
            val store = ViewModelStore()
            val viewModel =
                ViewModelProvider(
                    store,
                    object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T = viewModel(workoutId, scope) as T
                    },
                )[WorkoutDetailViewModel::class.java]
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                val set = awaitSets(viewModel, BENCH_PRESS, count = 1).single()
                viewModel.deleteSet(set)
                awaitPending(viewModel.undo)
                assertTrue(pendingRestores.covers(benchId))

                // Leaving the screen clears the view model, which ends the offer.
                store.clear()

                assertFalse(pendingRestores.covers(benchId))
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun deletingASetThatIsAlreadyGoneReleasesItsCoverage() =
        runBlocking {
            val workoutId = seededBenchWorkout()
            val benchId = seededId(BENCH_PRESS)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = viewModel(workoutId, scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                val set = awaitSets(viewModel, BENCH_PRESS, count = 1).single()
                repository.deleteSet(set.id)

                viewModel.deleteSet(set)

                assertFalse(pendingRestores.covers(benchId))
                assertNull(viewModel.undo.pending.value)
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    @Test
    fun aDistanceScaleChangeWhileASetUndoIsPendingDoesNotBlockIt() =
        runBlocking {
            val workoutId = repository.startWorkout()
            repository.logSet(
                repository.addMovement(workoutId, seededId(BICYCLING)),
                SetValues.Distance(MM_2_MI, durationSeconds = 900),
            )
            repository.finishWorkout(workoutId)
            val bicyclingId = seededId(BICYCLING)
            val scope = CoroutineScope(Dispatchers.Default)
            val viewModel = viewModel(workoutId, scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                val set = awaitSets(viewModel, BICYCLING, count = 1).single()
                viewModel.deleteSet(set)
                awaitPending(viewModel.undo)
                assertTrue(pendingRestores.covers(bicyclingId))

                // The scale is display-only (D-023): switching it never blocks the Undo.
                repository.setDistanceScale(bicyclingId, DistanceScale.SHORT)
                assertEquals(DistanceScale.SHORT, repository.movement(bicyclingId).first()?.distanceScale)

                viewModel.undo.undo()
                val restored = awaitSets(viewModel, BICYCLING, count = 1).single()
                assertEquals(MM_2_MI, restored.distanceMm)
                assertEquals(MovementKind.DISTANCE, repository.movement(bicyclingId).first()?.kind)
                assertEquals(DistanceScale.SHORT, repository.movement(bicyclingId).first()?.distanceScale)
                awaitReleased(bicyclingId)
            } finally {
                collector.cancel()
                scope.cancel()
            }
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

    /** Waits for a delete's Undo offer to be tracked. */
    private fun awaitPending(undo: UndoTracker) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (undo.pending.value != null) return
            Thread.sleep(10)
        }
        error("the undo offer never appeared")
    }

    /** A finished workout holding the bench's only set, one 225 x 6. */
    private suspend fun seededBenchWorkout(): Long {
        val workoutId = repository.startWorkout()
        val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
        repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
        repository.finishWorkout(workoutId)
        return workoutId
    }

    /** Waits until the detail lists [count] sets for the named movement, then returns them. */
    private fun awaitSets(
        viewModel: WorkoutDetailViewModel,
        name: String,
        count: Int,
    ): List<SetEntry> {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            val sets =
                viewModel.uiState.value
                    ?.movements
                    ?.singleOrNull { it.name == name }
                    ?.sets
            if (sets != null && sets.size == count) {
                return sets
            }
            Thread.sleep(10)
        }
        error("the sets never reached $count")
    }

    /** The named movement's entry id in the loaded detail. */
    private fun awaitEntryId(
        viewModel: WorkoutDetailViewModel,
        name: String,
    ): Long {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            viewModel.uiState.value
                ?.movements
                ?.singleOrNull { it.name == name }
                ?.let { return it.workoutMovementId }
            Thread.sleep(10)
        }
        error("the detail never loaded")
    }

    /** Waits for the detail of [workoutId], which is null until the workout is loaded. */
    private suspend fun awaitDetail(workoutId: Long): WorkoutDetailUiState {
        val scope = CoroutineScope(Dispatchers.Default)
        val viewModel = viewModel(workoutId, scope)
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
        }
    }

    private fun viewModel(
        workoutId: Long,
        scope: CoroutineScope,
    ): WorkoutDetailViewModel =
        WorkoutDetailViewModel(
            workoutId = workoutId,
            repository = repository,
            pendingRestores = pendingRestores,
            unitSettings = UnitSettings.open(settingsFile, scope),
            clock = Clock.fixed(START, ZoneOffset.UTC),
        )

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    companion object {
        private const val DATABASE = "workout-detail-vm-test.db"
    }
}
