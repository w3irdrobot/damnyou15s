package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

private const val DATABASE_FILE = "movement-history-test.db"
private val NOV_17 = Instant.parse("2026-11-17T23:32:00Z")
private val NOV_24 = Instant.parse("2026-11-24T23:32:00Z")
private val DEC_1 = Instant.parse("2026-12-01T23:32:00Z")
private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val BACK_SQUAT = "Barbell Squat"
private const val GRAMS_225_LB = 102_058
private const val GRAMS_135_LB = 61_235

/**
 * The movement history read behind the progression page (D-022): every set
 * of one movement, finished and active workouts alike, each with its
 * workout's bounds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MovementHistoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var settingsFile: File

    @Before
    fun openDatabase() {
        context.deleteDatabase(DATABASE_FILE)
        database =
            Room
                .databaseBuilder(context, AppDatabase::class.java, DATABASE_FILE)
                .allowMainThreadQueries()
                .build()
        repository = repositoryOn(database, DEC_1)
        settingsFile = File.createTempFile("settings", ".preferences_pb")
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(DATABASE_FILE)
        settingsFile.delete()
    }

    @Test
    fun historyCarriesEachSetWithItsWorkoutBounds() =
        runTest {
            logBench(NOV_17, reps = listOf(5, 4))
            logBench(NOV_24, reps = listOf(6))

            val history = repository.movementHistory(seededId(BENCH_PRESS)).first()

            assertEquals(listOf(6, 5, 4), history.map { it.set.reps })
            assertEquals(listOf(NOV_24, NOV_17), history.map { it.workoutStartedAt }.distinct())
            assertEquals(2, history.map { it.workoutId }.distinct().size)
            assertTrue(history.all { it.workoutEndedAt != null })
            val newest = history.first()
            assertEquals(NOV_24, newest.workoutStartedAt)
            assertEquals(GRAMS_225_LB, newest.set.weightGrams)
            assertEquals(1, newest.set.position)
        }

    @Test
    fun theActiveWorkoutSetsAreIncludedWithoutAnEnd() =
        runTest {
            logBench(NOV_24, reps = listOf(5))
            val workoutId = repository.startWorkout()
            val benchId = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_135_LB, reps = 10))

            val history = repository.movementHistory(seededId(BENCH_PRESS)).first()

            assertEquals(2, history.size)
            val active = history.first()
            assertEquals(DEC_1, active.workoutStartedAt)
            assertNull(active.workoutEndedAt)
            assertEquals(10, active.set.reps)
        }

    @Test
    fun aMovementWithNoSetsHasNoHistory() =
        runTest {
            logBench(NOV_24, reps = listOf(5))

            val history = repository.movementHistory(seededId(BACK_SQUAT)).first()

            assertTrue(history.isEmpty())
        }

    @Test
    fun otherMovementsSetsStayOut() =
        runTest {
            logBench(NOV_24, reps = listOf(5))
            val workoutId = repository.startWorkout()
            val squatId = repository.addMovement(workoutId, seededId(BACK_SQUAT))
            repository.logSet(squatId, SetValues.WeightReps(GRAMS_135_LB, reps = 10))

            val history = repository.movementHistory(seededId(BENCH_PRESS)).first()

            assertEquals(listOf(5), history.map { it.set.reps })
        }

    @Test
    fun theMovementItselfIsObservableById() =
        runTest {
            val benchId = seededId(BENCH_PRESS)

            val movement = repository.movement(benchId).first()

            assertEquals(BENCH_PRESS, movement?.name)
        }

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    private fun openFileDatabase(): AppDatabase =
        Room
            .databaseBuilder(context, AppDatabase::class.java, DATABASE_FILE)
            .allowMainThreadQueries()
            .build()

    private fun repositoryOn(
        database: AppDatabase,
        now: Instant = DEC_1,
    ) = WorkoutRepository(database, Clock.fixed(now, ZoneOffset.UTC)) {
        readBundledMovements(context.assets)
    }

    /** A finished workout started [at] with bench press sets of [reps] at 225 lb. */
    private suspend fun logBench(
        at: Instant,
        reps: List<Int>,
    ) {
        val past = repositoryOn(database, now = at)
        val workoutId = past.startWorkout()
        val benchId = past.addMovement(workoutId, seededId(BENCH_PRESS))
        reps.forEach { past.logSet(benchId, SetValues.WeightReps(weightGrams = GRAMS_225_LB, reps = it)) }
        past.finishWorkout(workoutId)
    }
}
