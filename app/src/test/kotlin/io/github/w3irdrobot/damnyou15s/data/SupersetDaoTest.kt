package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val DATABASE_FILE = "superset-dao-test.db"
private val NOW = Instant.parse("2026-12-12T23:00:00Z")
private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val BACK_SQUAT = "Barbell Squat"
private const val CURL = "Barbell Curl"
private const val DEADLIFT = "Barbell Deadlift"
private const val PUSHDOWN = "Cable Incline Pushdown"
private const val GRAMS_135_LB = 61_235

/** One entry as the tests read a workout back: its movement and its group, in position order. */
private data class Place(
    val name: String,
    val group: Int?,
)

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SupersetDaoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository
    private var workoutId = 0L

    @Before
    fun openDatabase() =
        runTest {
            context.deleteDatabase(DATABASE_FILE)
            database = openFileDatabase()
            repository = repositoryOn(database)
            workoutId = repository.startWorkout()
        }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(DATABASE_FILE)
    }

    @Test
    fun aNewSupersetTakesGroupOneAndPutsThePickRightUnderTheCard() =
        runTest {
            val bench = add(BENCH_PRESS)
            add(BACK_SQUAT)

            repository.addToSuperset(bench, seededId(CURL))

            assertEquals(
                listOf(Place(BENCH_PRESS, 1), Place(CURL, 1), Place(BACK_SQUAT, null)),
                places(),
            )
            assertEquals(listOf(1, 2, 3), positions())
        }

    @Test
    fun aNewSupersetTakesOneMoreThanTheHighestGroupInTheWorkout() =
        runTest {
            val bench = add(BENCH_PRESS)
            repository.addToSuperset(bench, seededId(CURL))
            val squat = add(BACK_SQUAT)

            repository.addToSuperset(squat, seededId(DEADLIFT))

            assertEquals(
                listOf(Place(BENCH_PRESS, 1), Place(CURL, 1), Place(BACK_SQUAT, 2), Place(DEADLIFT, 2)),
                places(),
            )
        }

    @Test
    fun aPickFromTheFirstMemberJoinsAfterTheLastMember() =
        runTest {
            val bench = add(BENCH_PRESS)
            repository.addToSuperset(bench, seededId(CURL))
            add(BACK_SQUAT)

            repository.addToSuperset(bench, seededId(PUSHDOWN))

            assertEquals(
                listOf(Place(BENCH_PRESS, 1), Place(CURL, 1), Place(PUSHDOWN, 1), Place(BACK_SQUAT, null)),
                places(),
            )
            assertEquals(listOf(1, 2, 3, 4), positions())
        }

    @Test
    fun aPickFromTheLastMemberJoinsTheSameSuperset() =
        runTest {
            val bench = add(BENCH_PRESS)
            val curl = repository.addToSuperset(bench, seededId(CURL))!!

            repository.addToSuperset(curl, seededId(PUSHDOWN))

            assertEquals(
                listOf(Place(BENCH_PRESS, 1), Place(CURL, 1), Place(PUSHDOWN, 1)),
                places(),
            )
        }

    @Test
    fun aPickAlreadyInTheWorkoutMovesItsEntryWithItsSetsAndNote() =
        runTest {
            val squat = add(BACK_SQUAT)
            repository.logSet(squat, SetValues.WeightReps(GRAMS_135_LB, reps = 5))
            repository.updateMovementNote(squat, "Belt on")
            val bench = add(BENCH_PRESS)
            add(CURL)

            val linked = repository.addToSuperset(bench, seededId(BACK_SQUAT))

            assertEquals(squat, linked)
            assertEquals(
                listOf(Place(BENCH_PRESS, 1), Place(BACK_SQUAT, 1), Place(CURL, null)),
                places(),
            )
            assertEquals(listOf(1, 2, 3), positions())
            val moved = entry(BACK_SQUAT)
            assertEquals(squat, moved.workoutMovement.id)
            assertEquals("Belt on", moved.workoutMovement.note)
            assertEquals(listOf(5), moved.sets.map { it.reps })
        }

    @Test
    fun pickingTheCardsOwnMovementChangesNothing() =
        runTest {
            val bench = add(BENCH_PRESS)
            add(BACK_SQUAT)
            val before = workoutMovements()

            val linked = repository.addToSuperset(bench, seededId(BENCH_PRESS))

            assertEquals(bench, linked)
            assertEquals(before, workoutMovements())
        }

    @Test
    fun aPickWhoseCardIsGoneAddsNothing() =
        runTest {
            val bench = add(BENCH_PRESS)
            repository.removeMovement(bench)

            assertNull(repository.addToSuperset(bench, seededId(CURL)))
            assertEquals(emptyList<Place>(), places())
        }

    @Test
    fun thePlainAddStillAppendsWithNoGroup() =
        runTest {
            val bench = add(BENCH_PRESS)
            repository.addToSuperset(bench, seededId(CURL))

            add(BACK_SQUAT)

            assertEquals(Place(BACK_SQUAT, null), places().last())
            assertEquals(listOf(1, 2, 3), positions())
        }

    @Test
    fun removingAMemberMovesItAfterTheLastRemainingMember() =
        runTest {
            val bench = add(BENCH_PRESS)
            repository.addToSuperset(bench, seededId(CURL))
            repository.addToSuperset(bench, seededId(PUSHDOWN))
            add(BACK_SQUAT)

            repository.removeFromSuperset(bench)

            assertEquals(
                listOf(Place(CURL, 1), Place(PUSHDOWN, 1), Place(BENCH_PRESS, null), Place(BACK_SQUAT, null)),
                places(),
            )
            assertEquals(listOf(1, 2, 3, 4), positions())
        }

    @Test
    fun removingOneOfTwoMembersLeavesNoSuperset() =
        runTest {
            val bench = add(BENCH_PRESS)
            val curl = repository.addToSuperset(bench, seededId(CURL))!!

            repository.removeFromSuperset(curl)

            assertEquals(listOf(Place(BENCH_PRESS, 1), Place(CURL, null)), places())
            val groups = workoutMovements().map { it.supersetGroup }
            assertEquals(emptyList<IntRange>(), supersets(groups))
        }

    @Test
    fun undoingARemovedMemberRestoresTheSupersetAsItWas() =
        runTest {
            val bench = add(BENCH_PRESS)
            val curl = repository.addToSuperset(bench, seededId(CURL))!!
            repository.addToSuperset(curl, seededId(PUSHDOWN))
            add(BACK_SQUAT)
            val before = places()

            val removed = repository.removeMovement(curl)!!
            repository.restoreMovement(removed)

            assertEquals(before, places())
            assertEquals(listOf(1, 2, 3, 4), positions())
        }

    private suspend fun add(name: String): Long = repository.addMovement(workoutId, seededId(name))

    private suspend fun workoutMovements(): List<WorkoutMovement> = workout().map { it.workoutMovement }

    private suspend fun places(): List<Place> =
        workout().map { Place(it.movement.name, it.workoutMovement.supersetGroup) }

    private suspend fun positions(): List<Int> = workoutMovements().map { it.position }

    private suspend fun entry(name: String): WorkoutMovementWithSets = workout().single { it.movement.name == name }

    private suspend fun workout(): List<WorkoutMovementWithSets> = repository.workout(workoutId).first()!!.movements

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

    private fun repositoryOn(database: AppDatabase) =
        WorkoutRepository(database, Clock.fixed(NOW, ZoneOffset.UTC)) {
            readBundledMovements(context.assets)
        }
}
