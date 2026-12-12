package io.github.w3irdrobot.damnyou15s.ui.workout

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.ui.TestViewModels
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val DATABASE = "movement-picker-vm-test.db"
private val NOW = Instant.parse("2026-12-12T23:00:00Z")
private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val BACK_SQUAT = "Barbell Squat"
private const val CURL = "Barbell Curl"
private const val PICK_TIMEOUT_MILLIS = 5_000L

/** Where the picker puts a pick: linked under the card that opened it, or at the end (D-037). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MovementPickerViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository
    private val viewModels = TestViewModels()
    private var workoutId = 0L
    private var bench = 0L

    @Before
    fun setUp() {
        runBlocking {
            Dispatchers.setMain(UnconfinedTestDispatcher())
            context.deleteDatabase(DATABASE)
            database =
                Room
                    .databaseBuilder(context, AppDatabase::class.java, DATABASE)
                    .allowMainThreadQueries()
                    .build()
            repository =
                WorkoutRepository(database, Clock.fixed(NOW, ZoneOffset.UTC)) {
                    readBundledMovements(context.assets)
                }
            workoutId = repository.startWorkout()
            bench = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.addMovement(workoutId, seededId(BACK_SQUAT))
        }
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
        context.deleteDatabase(DATABASE)
        Dispatchers.resetMain()
    }

    @Test
    fun aPickFromACardsMenuLinksUnderThatCard() =
        runBlocking {
            val picked = pick(picker(anchorId = bench), CURL)

            assertEquals(listOf(BENCH_PRESS to 1, CURL to 1, BACK_SQUAT to null), places())
            assertEquals(entryId(CURL), picked)
        }

    @Test
    fun aPickFromAddMovementAppendsWithNoGroup() =
        runBlocking {
            pick(picker(anchorId = null), CURL)

            assertEquals(listOf(BENCH_PRESS to null, BACK_SQUAT to null, CURL to null), places())
        }

    @Test
    fun aPickWhoseCardWasRemovedMeanwhileIsAddedThePlainWay() =
        runBlocking {
            val picker = picker(anchorId = bench)
            repository.removeMovement(bench)

            pick(picker, CURL)

            assertEquals(listOf(BACK_SQUAT to null, CURL to null), places())
        }

    @Test
    fun aMovementCreatedFromACardsMenuLinksUnderThatCard() =
        runBlocking {
            val picker = picker(anchorId = bench)
            val picked = CompletableDeferred<Long>()

            picker.create("Backyard Rows", MovementKind.WEIGHT_REPS) { picked.complete(it) }

            withTimeout(PICK_TIMEOUT_MILLIS) { picked.await() }
            assertEquals(listOf(BENCH_PRESS to 1, "Backyard Rows" to 1, BACK_SQUAT to null), places())
        }

    @Test
    fun aDuplicateNameFromACardsMenuShowsTheMessageAndAddsNothing() =
        runBlocking {
            val picker = picker(anchorId = bench)
            val before = places()

            picker.create(CURL.uppercase(), MovementKind.WEIGHT_REPS) { error("a duplicate was picked") }

            withTimeout(PICK_TIMEOUT_MILLIS) { picker.duplicateName.first { it } }
            assertEquals(before, places())
        }

    private fun picker(anchorId: Long?): MovementPickerViewModel =
        viewModels.add(MovementPickerViewModel(workoutId, anchorId, repository, Clock.fixed(NOW, ZoneOffset.UTC)))

    private suspend fun pick(
        picker: MovementPickerViewModel,
        name: String,
    ): Long {
        val picked = CompletableDeferred<Long>()
        picker.pick(seededId(name)) { picked.complete(it) }
        return withTimeout(PICK_TIMEOUT_MILLIS) { picked.await() }
    }

    /** Each entry's movement name and superset group, in position order. */
    private suspend fun places(): List<Pair<String, Int?>> =
        repository
            .workout(workoutId)
            .first()!!
            .movements
            .map { it.movement.name to it.workoutMovement.supersetGroup }

    private suspend fun entryId(name: String): Long =
        repository
            .workout(workoutId)
            .first()!!
            .movements
            .single { it.movement.name == name }
            .workoutMovement.id

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id
}
