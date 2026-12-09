package io.github.w3irdrobot.damnyou15s.ui.strengthlog

import android.app.Application
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.data.strengthlog.ImportPlan
import io.github.w3irdrobot.damnyou15s.data.strengthlog.ImportResult
import io.github.w3irdrobot.damnyou15s.data.strengthlog.StrengthLogFile
import io.github.w3irdrobot.damnyou15s.data.strengthlog.StrengthLogRepository
import io.github.w3irdrobot.damnyou15s.data.strengthlog.readStrengthLog
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.ui.TestViewModels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private const val WORKOUT_FIXTURE = "strengthlogexport.csv"
private const val SECOND_WORKOUT_TITLE = "Synthetic Workout, B"
private const val STATE_TIMEOUT_MILLIS = 10_000L

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class StrengthLogViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var database: AppDatabase
    private lateinit var repository: StrengthLogRepository
    private lateinit var viewModel: StrengthLogViewModel
    private val viewModels = TestViewModels()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Application>()
        val databaseFile = File(folder.root, "import.db")
        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseFile.absolutePath).build()
        repository = StrengthLogRepository(database) { readBundledMovements(context.assets) }
        val units = UnitSettings.open(folder.newFile("settings.preferences_pb"), settingsScope)
        viewModel = viewModels.add(StrengthLogViewModel(repository, units, context.contentResolver))
    }

    @After
    fun tearDown() {
        viewModels.clear()
        settingsScope.cancel()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun wrongColumnCountShowsUnreadableWithoutWriting() =
        runBlocking {
            val damaged = fixtureText().substringBeforeLast(",")
            val file = folder.newFile("short-workout.csv").apply { writeText(damaged) }

            viewModel.open(Uri.fromFile(file))

            // The damaged row is the file's last one, counted with the header as row 1.
            val lastRow = damaged.lines().size
            val state = awaitState<ImportScreenState.Unreadable>()

            assertEquals(
                ImportScreenState.Unreadable(file.name, reason = "Row $lastRow: wrong number of columns"),
                state,
            )
            assertEmptyLog()
        }

    @Test
    fun sqliteFailureShowsSaveFailedAndRollsBackTheImport() =
        runBlocking {
            openWorkoutFixture()
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_second_workout BEFORE INSERT ON Workout
                WHEN NEW.note = '$SECOND_WORKOUT_TITLE'
                BEGIN SELECT RAISE(ABORT, 'import test'); END
                """.trimIndent(),
            )

            viewModel.confirm()

            awaitState<ImportScreenState.SaveFailed>()
            assertEmptyLog()
        }

    @Test
    fun staleConfirmShowsUpdatedPreviewBeforeSavingTheRemainingWorkouts() =
        runBlocking {
            openWorkoutFixture()
            viewModel.selectUnit(WeightUnit.KG)

            // Another import commits just the second workout after the preview opens.
            val parsed = readStrengthLog(fixtureText().reader()) as StrengthLogFile.Workouts
            val otherFile = parsed.copy(rows = parsed.rows.filter { it.workout.title == SECOND_WORKOUT_TITLE })
            val otherPreview = repository.preview(otherFile, WeightUnit.LB)
            assertEquals(1, otherPreview.count)
            assertEquals(ImportResult.Finished, repository.confirm(otherFile, otherPreview) {})

            viewModel.confirm()

            val revised = awaitState<ImportScreenState.Preview> { it.plan.skipped == 1 }
            val plan = revised.plan as ImportPlan.Workouts
            assertEquals(WORKOUT_FIXTURE, revised.name)
            assertEquals(WeightUnit.KG, plan.unit)
            assertEquals(2, plan.count)
            assertEquals(
                1,
                database
                    .workoutDao()
                    .observeFinished()
                    .first()
                    .size,
            )

            viewModel.confirm()

            assertEquals(plan, awaitState<ImportScreenState.Done>().plan)
            assertEquals(
                3,
                database
                    .workoutDao()
                    .observeFinished()
                    .first()
                    .size,
            )
        }

    private suspend fun openWorkoutFixture(): ImportScreenState.Preview {
        val file = folder.newFile(WORKOUT_FIXTURE).apply { writeText(fixtureText()) }
        viewModel.open(Uri.fromFile(file))
        return awaitState<ImportScreenState.Preview>()
    }

    private suspend fun assertEmptyLog() {
        assertTrue(
            database
                .workoutDao()
                .observeFinished()
                .first()
                .isEmpty(),
        )
        assertTrue(database.movementDao().all().isEmpty())
        assertTrue(
            database
                .bodyWeightDao()
                .observeAll()
                .first()
                .isEmpty(),
        )
    }

    private suspend inline fun <reified T : ImportScreenState> awaitState(
        noinline predicate: (T) -> Boolean = { true },
    ): T = withTimeout(STATE_TIMEOUT_MILLIS) { viewModel.uiState.filterIsInstance<T>().first(predicate) }

    private fun fixtureText(): String = checkNotNull(javaClass.getResource("/strengthlog/$WORKOUT_FIXTURE")).readText()
}
