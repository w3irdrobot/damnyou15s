package io.github.w3irdrobot.damnyou15s.ui.workout

import android.app.Application
import android.content.Context
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.RestTimerStore
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.notify.RestTimerController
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val BACK_SQUAT = "Barbell Squat"
private const val GRAMS_135_LB = 61_235
private const val GRAMS_315_LB = 142_882
private val START = Instant.parse("2026-12-01T23:32:00Z")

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
    private lateinit var settingsFile: File
    private lateinit var restTimerFile: File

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
        restTimerFile = File.createTempFile("rest", ".preferences_pb")
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(DATABASE)
        settingsFile.delete()
        restTimerFile.delete()
        Dispatchers.resetMain()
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

    private fun viewModel(scope: kotlinx.coroutines.CoroutineScope): ActiveWorkoutViewModel {
        val settings = UnitSettings.open(settingsFile, scope)
        val restTimer = RestTimerController(context, RestTimerStore.open(restTimerFile, scope))
        return ActiveWorkoutViewModel(repository, settings, restTimer, Clock.fixed(START, ZoneOffset.UTC))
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
