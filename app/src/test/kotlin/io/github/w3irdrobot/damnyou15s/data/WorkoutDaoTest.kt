package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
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
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val DATABASE_FILE = "workout-dao-test.db"
private val START = Instant.parse("2026-12-01T23:32:00Z")
private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val BACK_SQUAT = "Barbell Squat"
private const val GRAMS_225_LB = 102_058

// The race lost every round before the add was one transaction; 200 rounds make a pass meaningful.
private const val CONCURRENT_PICK_ROUNDS = 200

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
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
            val benchId = pickMovement(workoutId, BENCH_PRESS)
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
            val squatId = pickMovement(workoutId, BACK_SQUAT)
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, weightGrams = GRAMS_225_LB, reps = 5)
            repository.logSet(squatId, weightGrams = null, reps = 10)
            repository.logSet(benchId, weightGrams = GRAMS_225_LB, reps = 4)

            val workout = repository.workout(workoutId).first()!!

            assertEquals(listOf(BACK_SQUAT, BENCH_PRESS), workout.movements.map { it.movement.name })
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
            val first = pickMovement(workoutId, BENCH_PRESS)
            pickMovement(workoutId, BACK_SQUAT)

            val again = pickMovement(workoutId, BENCH_PRESS)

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
            pickMovement(first, BENCH_PRESS)
            repository.finishWorkout(first)
            val second = repository.startWorkout()
            pickMovement(second, BENCH_PRESS)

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

    @Test
    fun concurrentPicksOfOneMovementReuseTheWorkoutEntry() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val movementId = seededId(BENCH_PRESS)
            repeat(CONCURRENT_PICK_ROUNDS) {
                val ids =
                    List(2) { async(Dispatchers.IO) { repository.addMovement(workoutId, movementId) } }.awaitAll()

                assertEquals(1, ids.toSet().size)
            }
            assertEquals(
                1,
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements.size,
            )
        }

    @Test
    fun seedCountMatchesTheVendoredDatasetAcrossRestarts() =
        runTest {
            val upstream = File("../vendor/free-exercise-db/exercises.json")
            val expectedCount = JSONArray(upstream.readText()).length()
            val first = repository.movements.first().map { it.movement }
            assertEquals(expectedCount, first.size)

            database.close()
            database = openFileDatabase()
            repository = repositoryOn(database)
            val reopened = repository.movements.first().map { it.movement }

            assertEquals(first.sortedBy { it.id }, reopened.sortedBy { it.id })
        }

    @Test
    fun bodyweightWalkingLungeUsesShortDistance() =
        runTest {
            assertSeedKind("Bodyweight_Walking_Lunge", MovementKind.DISTANCE, DistanceScale.SHORT)
        }

    @Test
    fun barbellWalkingLungeUsesShortDistance() =
        runTest {
            assertSeedKind("Barbell_Walking_Lunge", MovementKind.DISTANCE, DistanceScale.SHORT)
        }

    @Test
    fun plankUsesTime() =
        runTest {
            assertSeedKind("Plank", MovementKind.TIME)
        }

    @Test
    fun treadmillUsesLongDistance() =
        runTest {
            assertSeedKind("Running_Treadmill", MovementKind.DISTANCE, DistanceScale.LONG)
        }

    @Test
    fun ropeJumpingUsesLongDistance() =
        runTest {
            assertSeedKind("Rope_Jumping", MovementKind.DISTANCE, DistanceScale.LONG)
        }

    @Test
    fun frontAndBackIsometricNeckExerciseUsesTime() =
        runTest {
            assertSeedKind("Isometric_Neck_Exercise_-_Front_And_Back", MovementKind.TIME)
        }

    @Test
    fun sideIsometricNeckExerciseUsesTime() =
        runTest {
            assertSeedKind("Isometric_Neck_Exercise_-_Sides", MovementKind.TIME)
        }

    private suspend fun assertSeedKind(
        builtinId: String,
        kind: MovementKind,
        scale: DistanceScale? = null,
    ) {
        val movement =
            repository.movements
                .first()
                .single { it.movement.builtinId == builtinId }
                .movement
        assertEquals(kind, movement.kind)
        assertEquals(scale, movement.distanceScale)
    }

    @Test
    fun customNameCheckAndWorkoutInsertAreAtomic() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val names = listOf("  Home Hold ", "home hold")
            val results =
                names
                    .map { name ->
                        async(Dispatchers.IO) { repository.createMovement(workoutId, name, MovementKind.TIME) }
                    }.awaitAll()
            assertEquals(1, results.count { it != null })
            assertEquals(
                1,
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements.size,
            )
        }

    @Test
    fun creatingADuplicateOfABuiltInNameReturnsNull() =
        runTest {
            val workoutId = repository.startWorkout()
            assertNull(repository.createMovement(workoutId, "  ${BENCH_PRESS.lowercase()}  ", MovementKind.TIME))
        }

    @Test
    fun creatingABuiltInDuplicateWithExtraInnerSpacesReturnsNull() =
        runTest {
            val workoutId = repository.startWorkout()
            assertNull(repository.createMovement(workoutId, "Barbell  Curl", MovementKind.WEIGHT_REPS))
        }

    @Test
    fun customMovementKeepsCaseAndKindWithWhitespaceCollapsed() =
        runTest {
            val workoutId = repository.startWorkout()
            repository.createMovement(workoutId, "  Home  \tHold ", MovementKind.TIME)

            val custom =
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements
                    .single()
                    .movement
            assertEquals("Home Hold", custom.name)
            assertEquals(MovementKind.TIME, custom.kind)
            assertTrue(custom.isCustom)
        }

    @Test
    fun newlyAddedCustomMovementHasUsageBeforeLoggingSets() =
        runTest {
            val workoutId = repository.startWorkout()
            repository.createMovement(workoutId, "Home Hold", MovementKind.TIME)

            val usage = repository.movements.first().single { it.movement.name == "Home Hold" }
            assertEquals(START, usage.lastUsed)
        }

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id

    private suspend fun pickMovement(
        workoutId: Long,
        name: String,
    ): Long = repository.addMovement(workoutId, seededId(name))

    private fun openFileDatabase(): AppDatabase =
        Room
            .databaseBuilder(context, AppDatabase::class.java, DATABASE_FILE)
            .allowMainThreadQueries()
            .build()

    private fun repositoryOn(database: AppDatabase) =
        WorkoutRepository(database, Clock.fixed(START, ZoneOffset.UTC)) {
            readBundledMovements(context.assets)
        }
}
