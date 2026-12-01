package io.github.w3irdrobot.damnyou15s.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val DATABASE_FILE = "workout-dao-test.db"
private val START = Instant.parse("2026-12-01T23:32:00Z")
private const val BENCH_PRESS = "Bench Press"
private const val GRAMS_225_LB = 102_058

// The race lost every round before the add was one transaction; 200 rounds make a pass meaningful.
private const val CONCURRENT_PICK_ROUNDS = 200

@RunWith(RobolectricTestRunner::class)
class WorkoutDaoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(DATABASE_FILE)
        database = openFileDatabase()
        repository = repositoryOn(database)
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(DATABASE_FILE)
    }

    @Test
    fun loggedSetIsReadBackAfterTheDatabaseIsReopened() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = repository.addMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, weightGrams = GRAMS_225_LB, reps = 5)

            database.close()
            database = openFileDatabase()

            val workout = database.workoutDao().observeWorkout(workoutId).first()
            assertNotNull(workout)
            val set =
                workout!!
                    .movements
                    .single()
                    .sets
                    .single()
            assertEquals(GRAMS_225_LB, set.weightGrams)
            assertEquals(5, set.reps)
            assertEquals(START, set.loggedAt)
        }

    @Test
    fun startingWhileAWorkoutIsActiveReturnsTheActiveOne() =
        runTest {
            val first = repository.startWorkout()
            val second = repository.startWorkout()

            assertEquals(first, second)
        }

    @Test
    fun finishingEndsTheWorkoutAndClearsTheActiveOne() =
        runTest {
            val workoutId = repository.startWorkout()

            assertTrue(repository.finishWorkout(workoutId))

            assertNull(repository.activeWorkout.first())
            val finished = repository.finishedWorkouts.first().single()
            assertEquals(workoutId, finished.workout.id)
            assertEquals(START, finished.workout.endedAt)
        }

    @Test
    fun finishingAnAlreadyFinishedWorkoutChangesNothing() =
        runTest {
            val workoutId = repository.startWorkout()
            repository.finishWorkout(workoutId)

            assertFalse(repository.finishWorkout(workoutId))
        }

    @Test
    fun aNewWorkoutCanStartAfterTheActiveOneFinishes() =
        runTest {
            val first = repository.startWorkout()
            repository.finishWorkout(first)

            val second = repository.startWorkout()

            assertTrue(second != first)
            assertEquals(second, repository.activeWorkout.first()?.id)
        }

    @Test
    fun setsAndMovementsAreNumberedInTheOrderTheyAreAdded() =
        runTest {
            val workoutId = repository.startWorkout()
            val squatId = repository.addMovement(workoutId, "Back Squat")
            val benchId = repository.addMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, weightGrams = GRAMS_225_LB, reps = 5)
            repository.logSet(squatId, weightGrams = null, reps = 10)
            repository.logSet(benchId, weightGrams = GRAMS_225_LB, reps = 4)

            val workout = repository.workout(workoutId).first()!!

            assertEquals(listOf("Back Squat", BENCH_PRESS), workout.movements.map { it.movement.name })
            assertEquals(listOf(1, 2), workout.movements.map { it.workoutMovement.position })
            val benchSets = workout.movements[1].sets
            assertEquals(listOf(1, 2), benchSets.map { it.position })
            assertEquals(listOf(5, 4), benchSets.map { it.reps })
            assertEquals(3, workout.setCount)
        }

    @Test
    fun pickingAMovementAlreadyInTheWorkoutReturnsItsEntry() =
        runTest {
            val workoutId = repository.startWorkout()
            val first = repository.addMovement(workoutId, BENCH_PRESS)
            repository.addMovement(workoutId, "Back Squat")

            val again = repository.addMovement(workoutId, BENCH_PRESS)

            assertEquals(first, again)
            assertEquals(
                2,
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements.size,
            )
        }

    @Test
    fun addingAMovementAgainReusesItsRow() =
        runTest {
            val first = repository.startWorkout()
            repository.addMovement(first, BENCH_PRESS)
            repository.finishWorkout(first)
            val second = repository.startWorkout()
            repository.addMovement(second, BENCH_PRESS)

            val firstMovement =
                repository
                    .workout(first)
                    .first()!!
                    .movements
                    .single()
                    .movement
            val secondMovement =
                repository
                    .workout(second)
                    .first()!!
                    .movements
                    .single()
                    .movement

            assertEquals(firstMovement.id, secondMovement.id)
            assertEquals(MovementKind.WEIGHT_REPS, secondMovement.kind)
        }

    /** A double tap in the picker adds one name twice at once. */
    @Test
    fun concurrentPicksOfOneNameMakeOneMovementRow() =
        runBlocking {
            val workoutId = repository.startWorkout()
            repeat(CONCURRENT_PICK_ROUNDS) { round ->
                val name = "Movement $round"

                val ids = List(2) { async(Dispatchers.IO) { repository.addMovement(workoutId, name) } }.awaitAll()

                assertEquals("WorkoutMovement ids for $name", 1, ids.toSet().size)
                assertEquals("Movement rows for $name", 1, movementRowsNamed(name))
            }
        }

    private fun movementRowsNamed(name: String): Int =
        database.openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM Movement WHERE name = ?", arrayOf(name))
            .use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }

    private fun openFileDatabase(): AppDatabase =
        Room
            .databaseBuilder(context, AppDatabase::class.java, DATABASE_FILE)
            .allowMainThreadQueries()
            .build()

    private fun repositoryOn(database: AppDatabase) = WorkoutRepository(database, Clock.fixed(START, ZoneOffset.UTC))
}
