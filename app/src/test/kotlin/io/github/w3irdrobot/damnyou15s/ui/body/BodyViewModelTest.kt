package io.github.w3irdrobot.damnyou15s.ui.body

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.ui.TestViewModels
import io.github.w3irdrobot.damnyou15s.ui.components.UNDO_WINDOW
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executor

private val NOW = Instant.parse("2026-12-01T18:00:00Z")

/** A clock the test moves by hand. */
private class TestClock(
    var now: Instant,
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class BodyViewModelTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: BodyWeightRepository
    private lateinit var viewModel: BodyViewModel
    private val viewModels = TestViewModels()
    private lateinit var unitSettings: UnitSettings
    private val settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @get:Rule
    val folder = TemporaryFolder()
    private val clock = TestClock(NOW)

    @Before
    fun setUp() {
        // ViewModel coroutines run inline and Room runs queries on the calling
        // thread, so after each call returns the database holds the final state.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        database =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor(Executor { it.run() })
                .build()
        repository = BodyWeightRepository(database)
        unitSettings = UnitSettings.open(folder.newFile("settings.preferences_pb"), settingsScope)
        viewModel = viewModels.add(BodyViewModel(repository, unitSettings, clock))
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        settingsScope.cancel()
        database.close()
    }

    private suspend fun storedRow(): BodyEntryRow {
        val stored = repository.entries.first().single()
        return (bodyUiState(listOf(stored), WeightUnit.LB, NOW, ZoneOffset.UTC) as BodyUiState.Content).entries.single()
    }

    @Test
    fun undoPutsADeletedEntryBackAsItWas() =
        runTest {
            repository.add(83_733, Instant.parse("2026-11-30T13:05:00.123Z"))
            val row = storedRow()
            val before = repository.entries.first().single()

            viewModel.delete(row)
            assertEquals(emptyList<BodyWeight>(), repository.entries.first())
            viewModel.undo.undo()

            val restored = repository.entries.first().single()
            assertEquals(before, restored)
            assertNull(viewModel.undo.pending.value)
        }

    @Test
    fun aSecondUndoWritesNothing() =
        runTest {
            repository.add(83_733, NOW)
            viewModel.delete(storedRow())

            viewModel.undo.undo()
            viewModel.undo.undo()

            assertEquals(1, repository.entries.first().size)
        }

    @Test
    fun aDismissedOfferLeavesTheEntryDeleted() =
        runTest {
            repository.add(83_733, NOW)
            val row = storedRow()
            viewModel.delete(row)

            viewModel.undo.clear()
            viewModel.undo.undo()

            assertEquals(emptyList<BodyWeight>(), repository.entries.first())
        }

    @Test
    fun undoAfterTheOfferHasPassedWritesNothing() =
        runTest {
            repository.add(83_733, NOW)
            viewModel.delete(storedRow())

            // Away from the tab long enough; the offer ends by the clock, not by the snackbar.
            clock.now = NOW.plus(UNDO_WINDOW).plusMillis(1)
            viewModel.undo.undo()

            assertEquals(emptyList<BodyWeight>(), repository.entries.first())
            assertNull(viewModel.undo.pending.value)
        }

    @Test
    fun theOfferCountsDownByTheClock() =
        runTest {
            repository.add(83_733, NOW)
            viewModel.delete(storedRow())
            val offer = viewModel.undo.pending.value!!

            clock.now = NOW.plusSeconds(2)
            assertEquals(UNDO_WINDOW.minusSeconds(2), viewModel.undo.timeLeft(offer))
            clock.now = NOW.plus(UNDO_WINDOW).plusSeconds(60)
            assertEquals(Duration.ZERO, viewModel.undo.timeLeft(offer))
        }

    @Test
    fun saveNeverStoresATimeAfterNow() =
        runTest {
            // An evening entry moved to today in the morning, or a time read before the clock moved.
            viewModel.add(83_733, NOW.plusSeconds(14 * 60 * 60))
            val added = repository.entries.first().single()
            assertEquals(NOW, added.measuredAt)

            clock.now = NOW.plusSeconds(30)
            viewModel.update(added.id, 84_005, NOW.plusSeconds(60))

            val stored = repository.entries.first().single()
            assertEquals(NOW.plusSeconds(30), stored.measuredAt)
        }

    @Test
    fun savingAPastTimeKeepsItExactly() =
        runTest {
            val past = Instant.parse("2026-11-30T13:05:00.123Z")

            viewModel.add(83_733, past)

            assertEquals(
                past,
                repository.entries
                    .first()
                    .single()
                    .measuredAt,
            )
        }

    @Test
    fun switchingToKilogramsChangesWhatIsShownButNotWhatIsStored() =
        runTest {
            repository.add(83_733, NOW)
            val inPounds = viewModel.uiState.first { it is BodyUiState.Content } as BodyUiState.Content
            assertEquals(listOf("184.6 lb"), inPounds.entries.map { it.weightLabel })

            unitSettings.setWeightUnit(WeightUnit.KG)

            val inKilograms =
                viewModel.uiState.first { it is BodyUiState.Content && it.unit == WeightUnit.KG } as BodyUiState.Content
            assertEquals(listOf("83.7 kg"), inKilograms.entries.map { it.weightLabel })
            assertEquals(listOf(83_733), repository.entries.first().map { it.weightGrams })
        }
}
