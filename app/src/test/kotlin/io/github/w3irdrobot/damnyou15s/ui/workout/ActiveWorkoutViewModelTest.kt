package io.github.w3irdrobot.damnyou15s.ui.workout

import android.app.Application
import android.content.Context
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import io.github.w3irdrobot.damnyou15s.data.HoldTimerMath
import io.github.w3irdrobot.damnyou15s.data.HoldTimerStore
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.RestTimerMath
import io.github.w3irdrobot.damnyou15s.data.RestTimerStore
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.openTimerDataStore
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.notify.HoldTimerController
import io.github.w3irdrobot.damnyou15s.notify.RestTimerController
import io.github.w3irdrobot.damnyou15s.ui.TestViewModels
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList

private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val BACK_SQUAT = "Barbell Squat"
private const val BICYCLING = "Bicycling"
private const val PLANK = "Plank"
private const val CURL = "Barbell Curl"
private const val PUSHDOWN = "Cable Incline Pushdown"
private const val ACTION_START_REST = "io.github.w3irdrobot.damnyou15s.START_REST"
private const val ACTION_REST_SKIP = "io.github.w3irdrobot.damnyou15s.REST_SKIP"
private const val ACTION_HOLD_CLEAR = "io.github.w3irdrobot.damnyou15s.HOLD_CLEAR"
private const val MM_2_MI = 3_218_688
private const val GRAMS_135_LB = 61_235
private const val GRAMS_185_LB = 83_915
private const val GRAMS_225_LB = 102_058
private const val GRAMS_275_LB = 124_738
private const val GRAMS_315_LB = 142_882
private val START = Instant.parse("2026-12-01T23:32:00Z")

// Past the screen state's five-second stop timeout, so its workout reads stop.
private const val UNSUBSCRIBED_MILLIS = 5_100L

/**
 * The open movement's text fields belong to one movement; removing that
 * movement must not leak its draft into the one that survives.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ActiveWorkoutViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var pendingRestores: PendingRestores
    private lateinit var settingsFile: File
    private lateinit var restTimerFile: File

    /** The hold store the last view model reads, standing in for the service that writes it. */
    private lateinit var holdStore: HoldTimerStore

    /** The rest store the last view model reads, standing in for the service that writes it. */
    private lateinit var restStore: RestTimerStore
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
        pendingRestores = PendingRestores()
        repository =
            WorkoutRepository(database, Clock.fixed(START, ZoneOffset.UTC), pendingRestores) {
                readBundledMovements(context.assets)
            }
        settingsFile = File.createTempFile("settings", ".preferences_pb")
        restTimerFile = File.createTempFile("rest", ".preferences_pb")
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
        context.deleteDatabase(DATABASE)
        settingsFile.delete()
        restTimerFile.delete()
        Dispatchers.resetMain()
    }

    // Done before zero, from the card or the notification, stops the hold; the
    // open timed movement's Time field then takes the time held (D-036).
    @Test
    fun aStoppedHoldPutsTheTimeHeldInTheTimeFieldAndIsCleared() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val entryId = repository.addMovement(workoutId, seededId(PLANK))
            repository.logSet(entryId, SetValues.Time(durationSeconds = 105))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitTimeField(viewModel, "145")
            val running = HoldTimerMath(Clock.fixed(START, ZoneOffset.UTC)).start(workoutId, entryId, 105)
            holdStore.replace(running)
            awaitState(viewModel, "the countdown on the card") { state ->
                (state as? ActiveWorkoutUiState.Active)?.hold != null
            }
            assertEquals(
                HoldTimerUi(entryId, HoldPhase.RUNNING, "1:45", "1:45", 1f),
                activeState(viewModel)?.hold,
            )

            holdStore.replace(running.copy(phase = HoldPhase.STOPPED, pausedAt = START.plusSeconds(72)))

            awaitTimeField(viewModel, "112")
            val sent = shadowOf(context as Application).nextStartedService
            assertEquals("io.github.w3irdrobot.damnyou15s.HOLD_CLEAR", sent?.action)
            collector.cancel()
        }

    @Test
    fun removingTheOpenMovementRefillsFromTheSurvivor() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val squat = repository.addMovement(workoutId, seededId(BACK_SQUAT))
            repository.logSet(squat, SetValues.WeightReps(GRAMS_315_LB, reps = 4))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            // Coming back to the workout fills the last movement, the squat.
            awaitFieldsRefilled(viewModel, weight = "315", reps = "4")

            viewModel.openMovement(bench)
            // The fill lands on another thread; typing before it would race it,
            // so wait for the bench's own last set to show.
            awaitFieldsRefilled(viewModel, weight = "135", reps = "10")
            awaitOpenMovement(viewModel, bench)
            viewModel.fields.weight.setTextAndPlaceCursorAtEnd("225")
            viewModel.fields.reps.setTextAndPlaceCursorAtEnd("8")

            // The open bench is removed; its unsubmitted draft must not leak into the squat.
            val benchUi = awaitMovement(viewModel, bench)
            viewModel.removeMovement(benchUi)
            // The refill lands in the same coroutine as the removal, a beat after the
            // open movement flips; wait for it instead of racing it.
            awaitFieldsRefilled(viewModel, weight = "315", reps = "4")
            // Log reads the screen state, which follows the fields on the collector's
            // thread, so wait for it to show the squat's refilled input too.
            awaitState(viewModel, "the squat's refilled input") { state ->
                val input = (state as? ActiveWorkoutUiState.Active)?.input
                input?.draft?.workoutMovementId == squat && input.weight == "315" && input.reps == "4"
            }

            assertEquals(
                "315",
                viewModel.fields.weight.text
                    .toString(),
            )
            assertEquals(
                "4",
                viewModel.fields.reps.text
                    .toString(),
            )
            assertEquals(squat, activeState(viewModel)!!.openMovement?.workoutMovementId)

            // Logging now writes a set of the survivor's own values, not the removed draft.
            viewModel.logSet()
            val squatSets = awaitSets(workoutId, BACK_SQUAT, count = 2)
            assertEquals(listOf(4, 4), squatSets.map { it.reps })
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun removingTheOnlyMovementClearsTheFields() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            // Coming back to the workout fills its only movement. The open movement
            // falls back to the last one before any fill, so it cannot show that the
            // fill has landed; the filled values can.
            awaitFieldsRefilled(viewModel, weight = "135", reps = "10")
            viewModel.fields.weight.setTextAndPlaceCursorAtEnd("225")
            viewModel.fields.reps.setTextAndPlaceCursorAtEnd("8")

            val benchUi = awaitMovement(viewModel, bench)
            viewModel.removeMovement(benchUi)
            awaitFieldsCleared(viewModel)
            awaitState(viewModel, "no movements") { state ->
                state !is ActiveWorkoutUiState.Active || state.movements.isEmpty()
            }

            assertEquals(
                "",
                viewModel.fields.weight.text
                    .toString(),
            )
            assertEquals(
                "",
                viewModel.fields.reps.text
                    .toString(),
            )
            assertTrue(
                activeState(viewModel) == null ||
                    activeState(viewModel)?.movements.orEmpty().isEmpty(),
            )
            collector.cancel()
        }

    @Test
    fun theActiveWorkoutsRecordsUseTheWholeHistory() =
        runBlocking {
            val benchId = seededId(BENCH_PRESS)
            val past =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val pastWorkout = past.startWorkout()
            val pastBench = past.addMovement(pastWorkout, benchId)
            past.logSet(pastBench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            past.finishWorkout(pastWorkout)

            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, benchId)
            val activeSet = repository.logSet(bench, SetValues.WeightReps(GRAMS_315_LB, reps = 6))

            // A newer import beats the finished baseline but not the active set.
            val importedAt = START.plus(Duration.ofDays(1))
            val dao = database.workoutDao()
            val importedWorkout =
                dao.insertWorkout(
                    Workout(startedAt = importedAt, endedAt = importedAt.plusSeconds(3_600)),
                )
            val importedEntry = dao.addMovement(importedWorkout, benchId)
            dao.insertSets(
                listOf(
                    SetEntry(
                        workoutMovementId = importedEntry,
                        position = 1,
                        loggedAt = importedAt,
                        weightGrams = GRAMS_225_LB,
                        reps = 6,
                    ),
                ),
            )

            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitState(viewModel, "the active record") { state ->
                val movement =
                    (state as? ActiveWorkoutUiState.Active)
                        ?.movements
                        ?.firstOrNull { it.movementId == benchId }
                movement != null && activeSet in movement.records
            }

            val movement = activeState(viewModel)!!.movements.single { it.movementId == benchId }
            assertEquals(setOf(activeSet), movement.records)
            collector.cancel()
        }

    /** A bench press workout under way: today's first set, and the id of the workout it is in. */
    private class BenchWorkout(
        val workoutId: Long,
        val todaysSetId: Long,
    )

    /**
     * Starts a workout whose bench press has history to beat: [lastWeek] in a
     * finished workout, then [today] already logged in the active one. The
     * defaults are 135 x 10 both times.
     */
    private suspend fun benchWorkoutAfterAPastSession(
        lastWeek: SetValues.WeightReps = SetValues.WeightReps(GRAMS_135_LB, reps = 10),
        today: SetValues.WeightReps = SetValues.WeightReps(GRAMS_135_LB, reps = 10),
    ): BenchWorkout {
        val past =
            WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                readBundledMovements(context.assets)
            }
        val pastWorkout = past.startWorkout()
        val pastBench = past.addMovement(pastWorkout, seededId(BENCH_PRESS))
        past.logSet(pastBench, lastWeek)
        past.finishWorkout(pastWorkout)

        val workoutId = repository.startWorkout()
        val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
        val todaysSetId = repository.logSet(bench, today)
        return BenchWorkout(workoutId, todaysSetId)
    }

    /**
     * Types [weight] x [reps] into the bench's fields and taps Log, once
     * coming back to the workout has filled them with today's [refilled] set.
     */
    private suspend fun logBench(
        viewModel: ActiveWorkoutViewModel,
        weight: String,
        reps: String,
        refilled: Pair<String, String> = "135" to "10",
        drop: Boolean = false,
    ) {
        awaitFieldsRefilled(viewModel, weight = refilled.first, reps = refilled.second)
        viewModel.fields.weight.setTextAndPlaceCursorAtEnd(weight)
        viewModel.fields.reps.setTextAndPlaceCursorAtEnd(reps)
        // No frame runs to commit the fields, so flush the snapshot by hand.
        Snapshot.sendApplyNotifications()
        awaitState(viewModel, "the typed values") { state ->
            val input = (state as? ActiveWorkoutUiState.Active)?.input
            input != null && input.weight == weight && input.reps == reps
        }
        if (drop) {
            viewModel.logDrop()
        } else {
            viewModel.logSet()
        }
    }

    @Test
    fun aLoggedRecordArrivesPoppingInTheFirstStateThatShowsIt() =
        runBlocking {
            val workoutId = benchWorkoutAfterAPastSession().workoutId
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val states = CopyOnWriteArrayList<ActiveWorkoutUiState>()
            val collector = scope.launch { viewModel.uiState.collect { states.add(it) } }

            logBench(viewModel, weight = "225", reps = "6")

            val set = awaitSets(workoutId, BENCH_PRESS, count = 2).last()
            assertEquals(set.id, awaitFirstStateShowing(states, set.id).poppingSetId)

            // Once the screen has drawn the pop, it is not shown again.
            viewModel.popShown(set.id)
            awaitState(viewModel, "the pop settled") { state ->
                state is ActiveWorkoutUiState.Active && state.shows(set.id) && state.poppingSetId == null
            }
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun aLoggedDudNeverPops() =
        runBlocking {
            val workoutId = benchWorkoutAfterAPastSession().workoutId
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val states = CopyOnWriteArrayList<ActiveWorkoutUiState>()
            val collector = scope.launch { viewModel.uiState.collect { states.add(it) } }

            // The earlier 135 x 10 dominates it.
            logBench(viewModel, weight = "135", reps = "6")

            val set = awaitSets(workoutId, BENCH_PRESS, count = 2).last()
            awaitState(viewModel, "the dud shown") { it is ActiveWorkoutUiState.Active && it.shows(set.id) }
            awaitLogJob(viewModel)
            val popping = states.filterIsInstance<ActiveWorkoutUiState.Active>().mapNotNull { it.poppingSetId }
            assertEquals(emptyList<Long>(), popping)
            collector.cancel()
        }

    /** Every popping set id the view model has put in a state since [states] began. */
    private fun poppedIds(states: List<ActiveWorkoutUiState>): List<Long> =
        states.filterIsInstance<ActiveWorkoutUiState.Active>().mapNotNull { it.poppingSetId }

    /**
     * Waits on the collected [states] themselves, since the collector can lag
     * behind `uiState.value`, and returns the first one that shows [setId].
     */
    private fun awaitFirstStateShowing(
        states: List<ActiveWorkoutUiState>,
        setId: Long,
    ): ActiveWorkoutUiState.Active {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            states.filterIsInstance<ActiveWorkoutUiState.Active>().firstOrNull { it.shows(setId) }?.let { return it }
            Thread.sleep(10)
        }
        error("the collector never saw set $setId")
    }

    /** Waits until the bench's [setId] shows as one of its records. */
    private fun awaitRecord(
        viewModel: ActiveWorkoutViewModel,
        setId: Long,
    ) {
        awaitState(viewModel, "set $setId as a record") { state ->
            val active = state as? ActiveWorkoutUiState.Active
            active != null && active.movements.any { setId in it.records }
        }
    }

    @Test
    fun aDudEditedIntoARecordLaterDoesNotPop() =
        runBlocking {
            val workoutId = benchWorkoutAfterAPastSession().workoutId
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val states = CopyOnWriteArrayList<ActiveWorkoutUiState>()
            val collector = scope.launch { viewModel.uiState.collect { states.add(it) } }
            logBench(viewModel, weight = "135", reps = "6")
            val dud = awaitSets(workoutId, BENCH_PRESS, count = 2).last()
            awaitState(viewModel, "the dud shown") { it is ActiveWorkoutUiState.Active && it.shows(dud.id) }

            // Fixing a typo makes it 225 x 6, a record, long after it was logged.
            repository.updateSet(dud.id, SetValues.WeightReps(GRAMS_225_LB, reps = 6), SetType.NORMAL)
            awaitRecord(viewModel, dud.id)

            awaitLogJob(viewModel)
            assertEquals(emptyList<Long>(), poppedIds(states))
            collector.cancel()
        }

    @Test
    fun aDudThatBecomesARecordWhenItsBeaterIsDeletedDoesNotPop() =
        runBlocking {
            // Last week's 135 x 5 is the baseline; today's 225 x 6 beats the 225 x 5 logged next.
            val bench =
                benchWorkoutAfterAPastSession(
                    lastWeek = SetValues.WeightReps(GRAMS_135_LB, reps = 5),
                    today = SetValues.WeightReps(GRAMS_225_LB, reps = 6),
                )
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val states = CopyOnWriteArrayList<ActiveWorkoutUiState>()
            val collector = scope.launch { viewModel.uiState.collect { states.add(it) } }
            logBench(viewModel, weight = "225", reps = "5", refilled = "225" to "6")
            val dud = awaitSets(bench.workoutId, BENCH_PRESS, count = 2).last()
            awaitState(viewModel, "the dud shown") { it is ActiveWorkoutUiState.Active && it.shows(dud.id) }

            repository.deleteSet(bench.todaysSetId)
            awaitRecord(viewModel, dud.id)

            awaitLogJob(viewModel)
            assertEquals(emptyList<Long>(), poppedIds(states))
            collector.cancel()
        }

    @Test
    fun aShownPopIsNotReplayedByALaterEdit() =
        runBlocking {
            val bench = benchWorkoutAfterAPastSession()
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val states = CopyOnWriteArrayList<ActiveWorkoutUiState>()
            val collector = scope.launch { viewModel.uiState.collect { states.add(it) } }
            logBench(viewModel, weight = "225", reps = "6")
            val record = awaitSets(bench.workoutId, BENCH_PRESS, count = 2).last()
            awaitState(viewModel, "the record popping") {
                (it as? ActiveWorkoutUiState.Active)?.poppingSetId ==
                    record.id
            }
            viewModel.popShown(record.id)
            awaitState(viewModel, "the pop settled") { (it as? ActiveWorkoutUiState.Active)?.poppingSetId == null }
            states.clear()

            // Editing the record into a dud and back makes it a record again, but it was shown already.
            repository.updateSet(record.id, SetValues.WeightReps(GRAMS_135_LB, reps = 6), SetType.NORMAL)
            awaitState(viewModel, "the dud") { state ->
                (state as? ActiveWorkoutUiState.Active)?.movements?.none { record.id in it.records } == true
            }
            repository.updateSet(record.id, SetValues.WeightReps(GRAMS_225_LB, reps = 7), SetType.NORMAL)
            awaitRecord(viewModel, record.id)

            awaitLogJob(viewModel)
            assertEquals(emptyList<Long>(), poppedIds(states))
            collector.cancel()
        }

    @Test
    fun anUnshownPopOutlivesALaterEditAndIsShownOnce() =
        runBlocking {
            val bench = benchWorkoutAfterAPastSession()
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            logBench(viewModel, weight = "225", reps = "6")
            val record = awaitSets(bench.workoutId, BENCH_PRESS, count = 2).last()
            awaitState(viewModel, "the record popping") {
                (it as? ActiveWorkoutUiState.Active)?.poppingSetId ==
                    record.id
            }

            // Another read of the workout, before the screen draws the pop, keeps it.
            repository.updateSet(bench.todaysSetId, SetValues.WeightReps(GRAMS_135_LB, reps = 9), SetType.NORMAL)
            awaitState(viewModel, "today's first set edited") { state ->
                (state as? ActiveWorkoutUiState.Active)?.movements?.any { movement ->
                    movement.sets.any { it.id == bench.todaysSetId && it.reps == 9 }
                } == true
            }
            assertEquals(record.id, activeState(viewModel)?.poppingSetId)

            viewModel.popShown(record.id)
            awaitState(viewModel, "the pop settled") { (it as? ActiveWorkoutUiState.Active)?.poppingSetId == null }
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun aSetRestoredByUndoJustBeforeALogDoesNotPopInPlaceOfTheLoggedSet() =
        runBlocking {
            // Today's 225 x 6 is a record, and so is the 315 x 5 logged after it comes back.
            val bench = benchWorkoutAfterAPastSession(today = SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            var collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "225", reps = "6")
            val restored = awaitSets(bench.workoutId, BENCH_PRESS, count = 1).single()
            viewModel.deleteSet(restored)
            awaitState(viewModel, "the delete offering Undo") { state ->
                val isGone = state is ActiveWorkoutUiState.Active && !state.shows(restored.id)
                isGone && viewModel.undo.pending.value != null
            }
            viewModel.fields.weight.setTextAndPlaceCursorAtEnd("315")
            viewModel.fields.reps.setTextAndPlaceCursorAtEnd("5")
            Snapshot.sendApplyNotifications()
            awaitState(viewModel, "the typed values") { state ->
                val input = (state as? ActiveWorkoutUiState.Active)?.input
                input?.weight == "315" && input.reps == "5"
            }

            // With nothing collecting, the screen state still lacks the set Undo
            // brings back when Log is tapped, as when a read lags behind a write.
            collector.cancel()
            collector.join()
            // Take the offer before the virtual clock runs past its 4 s window,
            // which ends an offer by the clock with no screen up to keep it.
            val restore = checkNotNull(viewModel.undo.pending.value)
            viewModel.undo.clear()
            dispatcher.scheduler.advanceTimeBy(UNSUBSCRIBED_MILLIS)
            dispatcher.scheduler.runCurrent()
            // The restore runs here, with the state's collection stopped, so the
            // screen state still lacks the set Undo brings back when Log is tapped.
            restore.undo()
            viewModel.logSet()
            val logged = awaitSets(bench.workoutId, BENCH_PRESS, count = 2).last()
            collector = scope.launch { viewModel.uiState.collect {} }

            awaitState(viewModel, "both sets") { state ->
                state is ActiveWorkoutUiState.Active && state.shows(restored.id) && state.shows(logged.id)
            }
            assertEquals(logged.id, activeState(viewModel)?.poppingSetId)
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun aLoggedDropIsStoredAsADropAndKeepsTheFields() =
        runBlocking {
            val workoutId = benchWorkoutAfterAPastSession().workoutId
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }

            logBench(viewModel, weight = "185", reps = "6", drop = true)

            val sets = awaitSets(workoutId, BENCH_PRESS, count = 2)
            assertEquals(SetType.DROP, sets[1].type)
            assertEquals(GRAMS_185_LB, sets[1].weightGrams)
            assertEquals(6, sets[1].reps)
            // The fields keep what was typed, for the next drop.
            assertEquals(
                "185",
                viewModel.fields.weight.text
                    .toString(),
            )
            assertEquals(
                "6",
                viewModel.fields.reps.text
                    .toString(),
            )
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun aDropFollowsTheLoggedSetWithAnArrowInTheSummaryAndLastTime() =
        runBlocking {
            val past =
                WorkoutRepository(database, Clock.fixed(START.minus(Duration.ofDays(7)), ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            val pastWorkout = past.startWorkout()
            val pastBench = past.addMovement(pastWorkout, seededId(BENCH_PRESS))
            past.logSet(pastBench, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
            past.logSet(pastBench, SetValues.WeightReps(GRAMS_185_LB, reps = 6), SetType.DROP)
            past.finishWorkout(pastWorkout)
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_315_LB, reps = 5))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_275_LB, reps = 6), SetType.DROP)
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "275", reps = "6")

            // The collapsed card and the Last time line both read with the arrow.
            awaitState(viewModel, "the movement's summary") { state ->
                val movement =
                    (state as? ActiveWorkoutUiState.Active)?.movements?.singleOrNull {
                        it.workoutMovementId ==
                            bench
                    }
                movement?.summary == "315 × 5 → 275 × 6"
            }
            val movement = activeState(viewModel)!!.movements.single { it.workoutMovementId == bench }
            assertEquals("225 × 8 → 185 × 6", movement.lastTime?.sets)
            collector.cancel()
        }

    @Test
    fun oneNormalSetAndTwoDropsReadThreeSets() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "225", reps = "8")

            logBench(viewModel, weight = "185", reps = "6", refilled = "225" to "8", drop = true)
            awaitLogJob(viewModel)
            logBench(viewModel, weight = "135", reps = "9", refilled = "185" to "6", drop = true)
            awaitLogJob(viewModel)
            awaitSets(workoutId, BENCH_PRESS, count = 3)
            awaitState(viewModel, "the drops in the card") { state ->
                val movement =
                    (state as? ActiveWorkoutUiState.Active)?.movements?.single {
                        it.workoutMovementId ==
                            bench
                    }
                movement?.count == "3 sets"
            }

            val movement = activeState(viewModel)!!.movements.single { it.workoutMovementId == bench }
            assertEquals("225 × 8 → 185 × 6 → 135 × 9", movement.summary)
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun aDropTappedInsideTheGuardWindowAfterALogStoresNothing() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "225", reps = "8")
            awaitState(viewModel, "the typed values") { state ->
                val input = (state as? ActiveWorkoutUiState.Active)?.input
                input?.weight == "225" && input.reps == "8"
            }

            // Tap Log, and Log as drop right behind it: the second tap is inside the guard.
            viewModel.logSet()
            viewModel.logDrop()

            val sets = awaitSets(workoutId, BENCH_PRESS, count = 2)
            assertEquals(2, sets.size)
            assertEquals(SetType.NORMAL, sets[1].type)
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun twoDropsInsideTheGuardWindowLogOneDrop() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "225", reps = "8")
            awaitState(viewModel, "the typed values") { state ->
                val input = (state as? ActiveWorkoutUiState.Active)?.input
                input?.weight == "225" && input.reps == "8"
            }

            viewModel.logDrop()
            viewModel.logDrop()

            val sets = awaitSets(workoutId, BENCH_PRESS, count = 2)
            assertEquals(2, sets.size)
            assertEquals(SetType.DROP, sets[1].type)
            awaitLogJob(viewModel)
            collector.cancel()
        }

    @Test
    fun aDropWithRepsEmptyStoresNothing() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_225_LB, reps = 8))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "225", reps = "8")

            viewModel.fields.reps.setTextAndPlaceCursorAtEnd("")
            Snapshot.sendApplyNotifications()
            awaitState(viewModel, "the emptied reps") { state ->
                (state as? ActiveWorkoutUiState.Active)?.input?.reps == ""
            }
            viewModel.logDrop()

            assertEquals(1, setsOf(workoutId, BENCH_PRESS).size)
            collector.cancel()
        }

    @Test
    fun loggingAMemberThatIsNotLastEndsTheRunningRestAndOpensTheNextMemberFilled() =
        runBlocking {
            val superset = benchAndCurlSuperset()
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            restStore.replace(RestTimerMath(Clock.fixed(START, ZoneOffset.UTC)).start(superset.workoutId, 90))
            awaitFieldsRefilled(viewModel, weight = "185", reps = "12")
            openAndAwait(viewModel, superset.bench, weight = "135", reps = "10")
            startedServiceActions()

            viewModel.logSet()

            awaitOpenMovement(viewModel, superset.curl)
            // The curl's fields fill from its last set, as a tap on its card would.
            awaitFieldsRefilled(viewModel, weight = "185", reps = "12")
            awaitLogJob(viewModel)
            assertEquals(listOf(ACTION_REST_SKIP), startedServiceActions())
            assertEquals(2, setsOf(superset.workoutId, BENCH_PRESS).size)
            collector.cancel()
        }

    // Starting a rest ends a countdown in the service; a member that starts
    // none must end a ringing one itself, or the alarm rings on.
    @Test
    fun loggingATimedMemberThatIsNotLastSilencesItsRingingCountdown() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val plank = repository.addMovement(workoutId, seededId(PLANK))
            repository.logSet(plank, SetValues.Time(durationSeconds = 60))
            val bench = repository.addToSuperset(plank, seededId(BENCH_PRESS))!!
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "135", reps = "10")
            viewModel.openMovement(plank)
            awaitTimeField(viewModel, "100")
            awaitOpenMovement(viewModel, plank)
            val running = HoldTimerMath(Clock.fixed(START, ZoneOffset.UTC)).start(workoutId, plank, 60)
            holdStore.replace(running.copy(phase = HoldPhase.RINGING))
            awaitState(viewModel, "the ringing countdown") { state ->
                (state as? ActiveWorkoutUiState.Active)?.hold?.phase == HoldPhase.RINGING
            }
            startedServiceActions()

            viewModel.logSet()

            awaitOpenMovement(viewModel, bench)
            awaitLogJob(viewModel)
            assertEquals(listOf(ACTION_HOLD_CLEAR), startedServiceActions())
            assertEquals(2, setsOf(workoutId, PLANK).size)
            collector.cancel()
        }

    @Test
    fun loggingADropOnAMemberThatIsNotLastStartsNoRestAndOpensTheNextMember() =
        runBlocking {
            val superset = benchAndCurlSuperset()
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "185", reps = "12")
            openAndAwait(viewModel, superset.bench, weight = "135", reps = "10")
            startedServiceActions()

            viewModel.logDrop()

            awaitOpenMovement(viewModel, superset.curl)
            awaitLogJob(viewModel)
            assertEquals(SetType.DROP, setsOf(superset.workoutId, BENCH_PRESS).last().type)
            // No rest was running, so there is nothing to skip either.
            assertEquals(emptyList<String>(), startedServiceActions())
            collector.cancel()
        }

    @Test
    fun loggingTheLastMemberStartsTheRestAndOpensTheFirst() =
        runBlocking {
            val superset = benchAndCurlSuperset()
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            openAndAwait(viewModel, superset.curl, weight = "185", reps = "12")
            startedServiceActions()

            viewModel.logSet()

            awaitOpenMovement(viewModel, superset.bench)
            awaitFieldsRefilled(viewModel, weight = "135", reps = "10")
            awaitLogJob(viewModel)
            assertEquals(listOf(ACTION_START_REST), startedServiceActions())
            collector.cancel()
        }

    @Test
    fun aThreeWaySupersetGoesFirstSecondThirdRestFirst() =
        runBlocking {
            val superset = benchAndCurlSuperset()
            val pushdown = repository.addToSuperset(superset.curl, seededId(PUSHDOWN))!!
            repository.logSet(pushdown, SetValues.WeightReps(GRAMS_225_LB, reps = 15))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            awaitFieldsRefilled(viewModel, weight = "225", reps = "15")
            openAndAwait(viewModel, superset.bench, weight = "135", reps = "10")
            startedServiceActions()

            val opened = mutableListOf<Long>()
            val restStarts = mutableListOf<Boolean>()
            repeat(3) {
                val logged = activeState(viewModel)!!.openMovementId!!
                viewModel.logSet()
                awaitState(viewModel, "the next member open") { state ->
                    val open = (state as? ActiveWorkoutUiState.Active)?.openMovementId
                    open != null && open != logged
                }
                awaitLogJob(viewModel)
                opened += activeState(viewModel)!!.openMovementId!!
                restStarts += ACTION_START_REST in startedServiceActions()
            }

            assertEquals(listOf(superset.curl, pushdown, superset.bench), opened)
            assertEquals(listOf(false, false, true), restStarts)
            collector.cancel()
        }

    @Test
    fun loggingOutsideASupersetStartsTheRestAndKeepsTheCardOpen() =
        runBlocking {
            val superset = benchAndCurlSuperset()
            val squat = repository.addMovement(superset.workoutId, seededId(BACK_SQUAT))
            repository.logSet(squat, SetValues.WeightReps(GRAMS_315_LB, reps = 4))
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }
            openAndAwait(viewModel, squat, weight = "315", reps = "4")
            startedServiceActions()

            viewModel.logSet()

            awaitSets(superset.workoutId, BACK_SQUAT, count = 2)
            awaitLogJob(viewModel)
            assertEquals(listOf(ACTION_START_REST), startedServiceActions())
            assertEquals(squat, activeState(viewModel)?.openMovementId)
            collector.cancel()
        }

    /** Bench (135 × 10 logged) and curl (185 × 12 logged), linked as a superset in that order. */
    private suspend fun benchAndCurlSuperset(): BenchAndCurl {
        val workoutId = repository.startWorkout()
        val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
        repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
        val curl = repository.addToSuperset(bench, seededId(CURL))!!
        repository.logSet(curl, SetValues.WeightReps(GRAMS_185_LB, reps = 12))
        return BenchAndCurl(workoutId, bench, curl)
    }

    private data class BenchAndCurl(
        val workoutId: Long,
        val bench: Long,
        val curl: Long,
    )

    /**
     * Opens [workoutMovementId] and waits until the screen's input holds its
     * last set, ready to log. Call it once coming back to the workout has
     * filled the last movement, or that fill can land after this one.
     */
    private suspend fun openAndAwait(
        viewModel: ActiveWorkoutViewModel,
        workoutMovementId: Long,
        weight: String,
        reps: String,
    ) {
        viewModel.openMovement(workoutMovementId)
        awaitState(viewModel, "movement $workoutMovementId ready to log") { state ->
            val input = (state as? ActiveWorkoutUiState.Active)?.input
            input?.draft?.workoutMovementId == workoutMovementId && input.weight == weight && input.reps == reps
        }
    }

    /** The actions of the service starts sent since the last call, oldest first. */
    private fun startedServiceActions(): List<String?> {
        val application = shadowOf(context as Application)
        return generateSequence { application.nextStartedService }.map { it.action }.toList()
    }

    /**
     * Waits for the Log write, its record lookup, and the cooldown, advancing
     * the test clock so no job of the test's view model outlives the test.
     */
    private fun awaitLogJob(viewModel: ActiveWorkoutViewModel) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            val job = viewModel.loggingJob
            if (job == null || !job.isActive) return
            dispatcher.scheduler.advanceTimeBy(LOG_COOLDOWN_MILLIS + 100)
            dispatcher.scheduler.runCurrent()
            Thread.sleep(10)
        }
        error("the log job never finished")
    }

    private suspend fun awaitOpenMovement(
        viewModel: ActiveWorkoutViewModel,
        workoutMovementId: Long,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (activeState(viewModel)?.openMovementId == workoutMovementId) return
            Thread.sleep(10)
        }
        error("movement $workoutMovementId never became open")
    }

    private fun awaitState(
        viewModel: ActiveWorkoutViewModel,
        what: String,
        condition: (ActiveWorkoutUiState) -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (condition(viewModel.uiState.value)) return
            Thread.sleep(10)
        }
        error("the screen never showed $what")
    }

    private suspend fun awaitFieldsCleared(viewModel: ActiveWorkoutViewModel) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (viewModel.fields.weight.text
                    .isEmpty()
            ) {
                return
            }
            Thread.sleep(10)
        }
        error("fields never cleared")
    }

    private suspend fun awaitFieldsRefilled(
        viewModel: ActiveWorkoutViewModel,
        weight: String,
        reps: String,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (viewModel.fields.weight.text
                    .toString() == weight && viewModel.fields.reps.text
                    .toString() == reps
            ) {
                return
            }
            Thread.sleep(10)
        }
        error("fields never refilled with $weight and $reps")
    }

    private suspend fun awaitMovement(
        viewModel: ActiveWorkoutViewModel,
        workoutMovementId: Long,
    ): MovementUi {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            val found = activeState(viewModel)?.movements?.firstOrNull { it.workoutMovementId == workoutMovementId }
            if (found != null) return found
            Thread.sleep(20)
        }
        error("movement $workoutMovementId never appeared")
    }

    private suspend fun awaitSets(
        workoutId: Long,
        name: String,
        count: Int,
    ): List<io.github.w3irdrobot.damnyou15s.data.SetEntry> {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            val sets = setsOf(workoutId, name)
            if (sets.size >= count) return sets
            Thread.sleep(20)
        }
        return setsOf(workoutId, name)
    }

    @Test
    fun aPendingSetUndoLocksTheMovementsKindUntilUndone() =
        runBlocking {
            // The movement's only set is in the workout still running.
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val benchId = seededId(BENCH_PRESS)
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }

            val set = awaitMovement(viewModel, bench).sets.single()
            viewModel.deleteSet(set)
            awaitPending(viewModel.undo)
            assertTrue(pendingRestores.covers(benchId))
            // Empty or not, its kind stays locked while the Undo could bring the set back.
            assertFalse(repository.setMovementKind(benchId, MovementKind.TIME))

            viewModel.undo.undo()
            val restored = awaitSets(workoutId, BENCH_PRESS, count = 1).single()
            assertEquals(GRAMS_135_LB, restored.weightGrams)
            awaitReleased(benchId)
            assertEquals(MovementKind.WEIGHT_REPS, repository.movement(benchId).first()?.kind)
            collector.cancel()
        }

    @Test
    fun clearingTheViewModelEndsItsOffer() =
        runBlocking {
            // The movement's only set is in the workout still running.
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val benchId = seededId(BENCH_PRESS)
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }

            val set = awaitMovement(viewModel, bench).sets.single()
            viewModel.deleteSet(set)
            awaitPending(viewModel.undo)
            assertTrue(pendingRestores.covers(benchId))

            // Leaving the workout for good ends the offer, so the lock goes with it.
            viewModels.clear()
            assertFalse(pendingRestores.covers(benchId))
            collector.cancel()
        }

    @Test
    fun aPendingMovementUndoLocksTheMovementsKindUntilUndone() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(bench, SetValues.WeightReps(GRAMS_135_LB, reps = 10))
            val benchId = seededId(BENCH_PRESS)
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }

            viewModel.removeMovement(awaitMovement(viewModel, bench))
            awaitPending(viewModel.undo)
            assertTrue(pendingRestores.covers(benchId))
            assertFalse(repository.setMovementKind(benchId, MovementKind.TIME))

            viewModel.undo.undo()
            val restored = awaitSets(workoutId, BENCH_PRESS, count = 1).single()
            assertEquals(GRAMS_135_LB, restored.weightGrams)
            awaitReleased(benchId)
            collector.cancel()
        }

    @Test
    fun aDistanceScaleChangeWhileASetUndoIsPendingDoesNotBlockIt() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val bicycling = repository.addMovement(workoutId, seededId(BICYCLING))
            repository.logSet(bicycling, SetValues.Distance(MM_2_MI, durationSeconds = 900))
            val bicyclingId = seededId(BICYCLING)
            val scope = collectorScope()
            val viewModel = viewModel(scope)
            val collector = scope.launch { viewModel.uiState.collect {} }

            val set = awaitMovement(viewModel, bicycling).sets.single()
            viewModel.deleteSet(set)
            awaitPending(viewModel.undo)
            assertTrue(pendingRestores.covers(bicyclingId))

            // The scale is display-only (D-023): switching it never blocks the Undo.
            repository.setDistanceScale(bicyclingId, DistanceScale.SHORT)
            assertEquals(DistanceScale.SHORT, repository.movement(bicyclingId).first()?.distanceScale)

            viewModel.undo.undo()
            val restored = awaitSets(workoutId, BICYCLING, count = 1).single()
            assertEquals(MM_2_MI, restored.distanceMm)
            assertEquals(MovementKind.DISTANCE, repository.movement(bicyclingId).first()?.kind)
            assertEquals(DistanceScale.SHORT, repository.movement(bicyclingId).first()?.distanceScale)
            awaitReleased(bicyclingId)
            collector.cancel()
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

    private fun viewModel(scope: kotlinx.coroutines.CoroutineScope): ActiveWorkoutViewModel {
        val settings = UnitSettings.open(settingsFile, scope)
        val timerData = openTimerDataStore(restTimerFile, scope)
        restStore = RestTimerStore(timerData)
        val restTimer = RestTimerController(context, restStore)
        holdStore = HoldTimerStore(timerData)
        val holdTimer = HoldTimerController(context, holdStore)
        return viewModels.add(
            ActiveWorkoutViewModel(
                repository,
                settings,
                restTimer,
                holdTimer,
                pendingRestores,
                Clock.fixed(START, ZoneOffset.UTC),
            ),
        )
    }

    private fun awaitTimeField(
        viewModel: ActiveWorkoutViewModel,
        digits: String,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (viewModel.fields.time.text
                    .toString() == digits
            ) {
                return
            }
            Thread.sleep(10)
        }
        error("the Time field never read $digits")
    }

    private fun collectorScope() = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)

    private fun activeState(viewModel: ActiveWorkoutViewModel): ActiveWorkoutUiState.Active? =
        viewModel.uiState.value as? ActiveWorkoutUiState.Active

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    private suspend fun setsOf(
        workoutId: Long,
        name: String,
    ) = repository
        .workout(workoutId)
        .first()!!
        .movements
        .single { it.movement.name == name }
        .sets
        .sortedBy { it.position }

    companion object {
        private const val DATABASE = "active-workout-vm-test.db"
    }
}
