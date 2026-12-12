package io.github.w3irdrobot.damnyou15s.ui.movements

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.ui.TestViewModels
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
private const val PULLUPS = "Pullups"
private const val WALKING_LUNGE = "Barbell Walking Lunge"
private const val PLANK = "Plank"
private const val GRAMS_185_LB = 83_915
private const val GRAMS_220_LB = 99_790
private const val GRAMS_225_LB = 102_058
private const val GRAMS_235_LB = 106_594
private const val GRAMS_25_LB = 11_340
private const val MM_40_FT = 12_192
private val START = Instant.parse("2026-12-01T23:32:00Z")

/**
 * The progression page (D-022): a chart of each finished session's top set,
 * the movement's single record over every set, and its past sessions, with
 * the kind selector open only until the first set is logged (D-003).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MovementDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var pendingRestores: PendingRestores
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
        repository = repositoryOn(database)
        pendingRestores = PendingRestores()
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
    fun theChartPlotsEachSessionsTopSetAndNamesTheLatest() =
        runBlocking {
            logBench(START.minus(Duration.ofDays(28)), listOf(GRAMS_220_LB to 5))
            logBench(
                START.minus(Duration.ofDays(7)),
                listOf(GRAMS_225_LB to 5, GRAMS_225_LB to 6, GRAMS_220_LB to 8),
            )
            logBench(START, listOf(GRAMS_225_LB to 5))

            val state = awaitDetail(seededId(BENCH_PRESS), openSettings())

            val chart = state.chart!!
            assertEquals("Top set per session", chart.label)
            assertEquals("225", chart.value)
            assertEquals("lb", chart.unit)
            // One point per session, in the order the chart draws them.
            // The values are chart geometry, so grams-to-pounds rounding shows.
            assertEquals(
                listOf(220.0, 225.0, 225.0),
                chart.points.sortedBy { it.at }.map { Math.round(it.value * 100) / 100.0 },
            )
            // The record is the single best set ever, not the latest.
            assertEquals("225 lb × 6", state.record?.value)
            assertEquals("Nov 24", state.record?.day)

            assertEquals(listOf("Tue, Dec 1", "Tue, Nov 24", "Tue, Nov 3"), state.sessions.map { it.date })
            assertEquals(listOf("1 set", "3 sets", "1 set"), state.sessions.map { it.count })
            assertEquals("225 × 5 · 225 × 6 · 220 × 8", state.sessions[1].sets)
            assertFalse(state.canChangeKind)
            assertNull(state.nothingToChart)
        }

    @Test
    fun aDropReadsWithAnArrowInTheSessionsList() =
        runBlocking {
            logBench(
                START.minus(Duration.ofDays(7)),
                listOf(GRAMS_225_LB to 8, GRAMS_185_LB to 6),
                drops = setOf(2),
            )

            val state = awaitDetail(seededId(BENCH_PRESS), openSettings())

            assertEquals(listOf("225 × 8 → 185 × 6"), state.sessions.map { it.sets })
        }

    @Test
    fun theActiveWorkoutHoldsTheRecordButNoSession() =
        runBlocking {
            logBench(START.minus(Duration.ofDays(7)), listOf(GRAMS_225_LB to 6))

            val workoutId = repository.startWorkout()
            val benchId = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_235_LB, reps = 3))

            val state = awaitDetail(seededId(BENCH_PRESS), openSettings())

            // The record reads every set ever logged, the chart only past sessions.
            assertEquals("235 lb × 3", state.record?.value)
            assertEquals("Today", state.record?.day)
            assertEquals(listOf(225.0), state.chart?.points?.map { Math.round(it.value * 100) / 100.0 })
            // The running workout is not a session yet.
            assertEquals(listOf("Tue, Nov 24"), state.sessions.map { it.date })
        }

    @Test
    fun doneSetsChartNothingAndCarryNoRecord() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val lungeId = repository.addMovement(workoutId, seededId(WALKING_LUNGE))
            repository.logSet(lungeId, SetValues.Distance(distanceMm = null, durationSeconds = null))
            repository.finishWorkout(workoutId)

            val state = awaitDetail(seededId(WALKING_LUNGE), openSettings())

            assertNull(state.chart)
            assertNull(state.record)
            assertEquals("Nothing to chart yet", state.nothingToChart?.title)
            assertEquals(
                "Sets logged without a distance or time count as done but don't make a chart or records.",
                state.nothingToChart?.reason,
            )
            assertEquals(listOf("1 set done"), state.sessions.map { it.sets })
            assertEquals(listOf("1 set"), state.sessions.map { it.count })
        }

    @Test
    fun aTimedMovementChartsItsLongestHold() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val plankId = repository.addMovement(workoutId, seededId(PLANK))
            repository.logSet(plankId, SetValues.Time(105))
            repository.finishWorkout(workoutId)

            val state = awaitDetail(seededId(PLANK), openSettings())

            assertEquals("Longest hold per session", state.chart?.label)
            assertEquals("1:45", state.chart?.value)
            assertNull(state.chart?.unit)
            assertEquals("1:45", state.record?.value)
            assertEquals("Record", recordLabel(state.kind))
        }

    @Test
    fun aShortDistanceChartsWholeFeet() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val lungeId = repository.addMovement(workoutId, seededId(WALKING_LUNGE))
            repository.logSet(lungeId, SetValues.Distance(MM_40_FT, null))
            repository.finishWorkout(workoutId)

            val state = awaitDetail(seededId(WALKING_LUNGE), openSettings())

            assertEquals("Longest distance per session", state.chart?.label)
            assertEquals("40", state.chart?.value)
            assertEquals("ft", state.chart?.unit)
            assertEquals("40 ft", state.record?.value)
            assertEquals("Longest", recordLabel(state.kind))
        }

    @Test
    fun aBodyweightMovementChartsRepsUntilAWeightedSetArrives() =
        runBlocking {
            val pullupId = seededId(PULLUPS)
            val bodyweight =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val firstWorkout = bodyweight.startWorkout()
            val firstPullups = bodyweight.addMovement(firstWorkout, pullupId)
            bodyweight.logSet(firstPullups, SetValues.WeightReps(null, reps = 9))
            bodyweight.finishWorkout(firstWorkout)

            val settings = openSettings()
            val byReps = awaitDetail(pullupId, settings)

            assertEquals("9", byReps.chart?.value)
            assertEquals("reps", byReps.chart?.unit)
            assertEquals(listOf(9.0), byReps.chart?.points?.map { it.value })
            assertEquals("9 reps", byReps.record?.value)

            val weighted = repository
            val secondWorkout = weighted.startWorkout()
            val secondPullups = weighted.addMovement(secondWorkout, pullupId)
            weighted.logSet(secondPullups, SetValues.WeightReps(GRAMS_25_LB, reps = 8))
            weighted.finishWorkout(secondWorkout)

            val byWeight = awaitDetail(pullupId, settings)

            // Once a weighted set exists, bodyweight sessions plot zero.
            assertEquals("25", byWeight.chart?.value)
            assertEquals("lb", byWeight.chart?.unit)
            assertEquals(
                listOf(0.0, 25.0),
                byWeight.chart
                    ?.points
                    ?.sortedBy { it.at }
                    ?.map { Math.round(it.value * 100) / 100.0 },
            )
            assertEquals("25 lb × 8", byWeight.record?.value)
        }

    @Test
    fun theActiveWorkoutSetsDoNotChangeWhatTheChartPlots() =
        runBlocking {
            val pullupId = seededId(PULLUPS)
            val past = repositoryOn(database, START.minus(Duration.ofDays(7)))
            val firstWorkout = past.startWorkout()
            val firstPullups = past.addMovement(firstWorkout, pullupId)
            past.logSet(firstPullups, SetValues.WeightReps(null, reps = 9))
            past.finishWorkout(firstWorkout)

            val activeWorkout = repository.startWorkout()
            val activePullups = repository.addMovement(activeWorkout, pullupId)
            repository.logSet(activePullups, SetValues.WeightReps(GRAMS_25_LB, reps = 8))

            val state = awaitDetail(pullupId, openSettings())

            // The finished bodyweight session charts reps; the weighted set in
            // the workout still running does not turn the chart into weights.
            assertEquals("9", state.chart?.value)
            assertEquals("reps", state.chart?.unit)
            assertEquals(listOf(9.0), state.chart?.points?.map { it.value })
        }

    @Test
    fun kilogramsChartThroughTheSetting() =
        runBlocking {
            logBench(START.minus(Duration.ofDays(7)), listOf(GRAMS_225_LB to 6))
            val settings = openSettings()
            settings.setWeightUnit(WeightUnit.KG)

            val state = awaitDetail(seededId(BENCH_PRESS), settings)

            assertEquals("102.06", state.chart?.value)
            assertEquals("kg", state.chart?.unit)
            assertEquals("102.06 kg × 6", state.record?.value)
        }

    @Test
    fun theKindChangesUntilTheFirstSetIsLogged() =
        runBlocking {
            val movementId = checkNotNull(repository.createMovement("Farmers Walk", MovementKind.DISTANCE))
            val settings = openSettings()
            val empty = awaitDetail(movementId, settings)

            assertTrue(empty.canChangeKind)
            assertNull(empty.chart)
            assertNull(empty.record)
            assertTrue(empty.sessions.isEmpty())
            assertNull(empty.nothingToChart)

            viewModel(movementId, settings).setKind(MovementKind.TIME)
            assertEquals(MovementKind.TIME, awaitDetail(movementId, settings) { it.kind == MovementKind.TIME }.kind)

            val workoutId = repository.startWorkout()
            val entryId = repository.addMovement(workoutId, movementId)
            repository.logSet(entryId, SetValues.Time(60))
            repository.finishWorkout(workoutId)

            val withSets = awaitDetail(movementId, settings)
            assertFalse(withSets.canChangeKind)

            viewModel(movementId, settings).setKind(MovementKind.DISTANCE)
            // The set already logged keeps the movement a timed one.
            assertEquals(MovementKind.TIME, awaitDetail(movementId, settings) { !it.canChangeKind }.kind)
        }

    @Test
    fun aMovementOnlyAddedToAWorkoutHasNoSessionsYet() =
        runBlocking {
            val workoutId = repository.startWorkout()
            repository.addMovement(workoutId, seededId(BENCH_PRESS))

            val state = awaitDetail(seededId(BENCH_PRESS), openSettings())

            // The running workout neither charts nor counts as a session, and
            // its unlogged entry does not close the kind selector either.
            assertTrue(state.sessions.isEmpty())
            assertNull(state.chart)
            assertNull(state.nothingToChart)
            assertTrue(state.canChangeKind)
        }

    /** The one settings store each test may open; DataStore allows one per file. */
    private fun openSettings(): UnitSettings = UnitSettings.open(settingsFile, CoroutineScope(Dispatchers.Default))

    /**
     * Waits for the movement's page, which is null until the history loads,
     * and only answers once a state matching [expect] arrives — a setKind
     * write can land after the page's first emission.
     */
    private suspend fun awaitDetail(
        movementId: Long,
        settings: UnitSettings,
        expect: (MovementDetailUiState) -> Boolean = { true },
    ): MovementDetailUiState {
        val scope = CoroutineScope(Dispatchers.Default)
        val viewModel = viewModel(movementId, settings)
        val collector = scope.launch { viewModel.uiState.collect {} }
        try {
            val deadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < deadline) {
                viewModel.uiState.value
                    ?.takeIf(expect)
                    ?.let { return it }
                Thread.sleep(10)
            }
            error("the detail never loaded")
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun theKindSelectorHidesWhileAnUndoCouldBringTheMovementsSetsBack() =
        runBlocking {
            val movementId = requireNotNull(repository.createMovement("Home Hold", MovementKind.TIME))
            val scope = CoroutineScope(Dispatchers.Default)
            val settings = UnitSettings.open(settingsFile, scope)
            val viewModel = viewModel(movementId, settings)
            val collector = scope.launch { viewModel.uiState.collect {} }
            try {
                // No sets, no offer: the selector is open.
                awaitState(viewModel) { it.canChangeKind }

                // An Undo that would bring this movement's sets back covers it.
                val registration = pendingRestores.cover(listOf(movementId))
                awaitState(viewModel) { !it.canChangeKind }

                // The offer ended; the open page shows the selector again.
                registration.release()
                assertTrue(awaitState(viewModel) { it.canChangeKind }.canChangeKind)
            } finally {
                collector.cancel()
                scope.cancel()
            }
        }

    /** Waits until the page state matches [expect]. */
    private fun awaitState(
        viewModel: MovementDetailViewModel,
        expect: (MovementDetailUiState) -> Boolean,
    ): MovementDetailUiState {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            viewModel.uiState.value
                ?.takeIf(expect)
                ?.let { return it }
            Thread.sleep(10)
        }
        error("the page never matched")
    }

    private fun viewModel(
        movementId: Long,
        settings: UnitSettings,
    ): MovementDetailViewModel =
        viewModels.add(
            MovementDetailViewModel(
                movementId = movementId,
                repository = repository,
                pendingRestores = pendingRestores,
                unitSettings = settings,
                clock = Clock.fixed(START, ZoneOffset.UTC),
            ),
        )

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    private fun repositoryOn(
        database: AppDatabase,
        now: Instant = START,
    ) = WorkoutRepository(database, Clock.fixed(now, ZoneOffset.UTC)) {
        readBundledMovements(context.assets)
    }

    /**
     * A finished workout started [at] with bench press sets of [grams] × [reps],
     * with the sets at [drops] (1-based positions) logged as drops.
     */
    private suspend fun logBench(
        at: Instant,
        sets: List<Pair<Int, Int>>,
        drops: Set<Int> = emptySet(),
    ) {
        val past = repositoryOn(database, at)
        val workoutId = past.startWorkout()
        val benchId = past.addMovement(workoutId, seededId(BENCH_PRESS))
        sets.forEachIndexed { index, (grams, reps) ->
            val type = if (index + 1 in drops) SetType.DROP else SetType.NORMAL
            past.logSet(benchId, SetValues.WeightReps(grams, reps = reps), type)
        }
        past.finishWorkout(workoutId)
    }

    companion object {
        private const val DATABASE = "movement-detail-vm-test.db"
    }
}
