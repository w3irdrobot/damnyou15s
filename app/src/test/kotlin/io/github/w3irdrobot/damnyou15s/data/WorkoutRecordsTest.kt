package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.records.Records
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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

private const val DATABASE_FILE = "workout-records-test.db"
private val NOV_24 = Instant.parse("2026-11-24T23:32:00Z")
private val NOV_27 = Instant.parse("2026-11-27T23:32:00Z")
private val START = Instant.parse("2026-12-01T23:32:00Z")
private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val PLANK = "Plank"
private const val GRAMS_135_LB = 61_235
private const val GRAMS_225_LB = 102_058

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WorkoutRecordsTest {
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
    fun recordsAreComputedFromEveryEarlierWorkout() =
        runTest {
            logBench(NOV_24, listOf(5))
            val second = logBench(NOV_27, listOf(6, 6))
            val third = logBench(START, listOf(7))

            val records = repository.recordSetIds(seededId(BENCH_PRESS), MovementKind.WEIGHT_REPS)

            // The first session yields none, an equal set is not a record, and the sets that beat history are.
            assertEquals(setOf(second.first(), third.first()), records)
        }

    @Test
    fun aDropCompetesForRecordsLikeAnySet() =
        runTest {
            // History's most reps at 135 lb or heavier is 8.
            logBench(NOV_24, listOf(8))
            val workoutId = repository.startWorkout()
            val bench = seededId(BENCH_PRESS)
            val entry = repository.addMovement(workoutId, bench)
            val drop =
                repository.logSet(
                    entry,
                    SetValues.WeightReps(weightGrams = GRAMS_135_LB, reps = 9),
                    SetType.DROP,
                )
            repository.finishWorkout(workoutId)

            assertEquals(setOf(drop), repository.recordSetIds(bench, MovementKind.WEIGHT_REPS))
        }

    @Test
    fun editingASetReEvaluatesTheRecords() =
        runTest {
            logBench(NOV_24, listOf(5))
            val second = logBench(NOV_27, listOf(8))
            val third = logBench(START, listOf(6))
            val bench = seededId(BENCH_PRESS)
            assertEquals(setOf(second.first()), repository.recordSetIds(bench, MovementKind.WEIGHT_REPS))

            repository.updateSet(
                second.first(),
                SetValues.WeightReps(weightGrams = GRAMS_225_LB, reps = 4),
                SetType.NORMAL,
            )

            // The edited set no longer beats history, and the later set now does.
            assertEquals(setOf(third.first()), repository.recordSetIds(bench, MovementKind.WEIGHT_REPS))
        }

    @Test
    fun deletingASetReEvaluatesTheRecords() =
        runTest {
            logBench(NOV_24, listOf(5))
            val second = logBench(NOV_27, listOf(8))
            val third = logBench(START, listOf(6))
            val bench = seededId(BENCH_PRESS)
            assertEquals(setOf(second.first()), repository.recordSetIds(bench, MovementKind.WEIGHT_REPS))

            repository.deleteSet(second.first())

            assertEquals(setOf(third.first()), repository.recordSetIds(bench, MovementKind.WEIGHT_REPS))
        }

    @Test
    fun importedSetsCountAsHistoryAndShareTheirLoggedTimeByPosition() =
        runTest {
            val bench = seededId(BENCH_PRESS)
            val dao = database.workoutDao()
            val first = dao.insertWorkout(Workout(startedAt = NOV_24, endedAt = NOV_24.plusSeconds(3_600)))
            val firstEntry = dao.addMovement(first, bench)
            dao.insertSets(
                listOf(
                    SetEntry(
                        workoutMovementId = firstEntry,
                        position = 1,
                        loggedAt = NOV_24,
                        weightGrams = GRAMS_225_LB,
                        reps = 5,
                    ),
                    SetEntry(
                        workoutMovementId = firstEntry,
                        position = 2,
                        loggedAt = NOV_24,
                        weightGrams = GRAMS_225_LB,
                        reps = 6,
                    ),
                ),
            )
            val second = dao.insertWorkout(Workout(startedAt = NOV_27, endedAt = NOV_27.plusSeconds(3_600)))
            val secondEntry = dao.addMovement(second, bench)
            // Both sets share the workout's start as their logged time, as an import without checked times writes them.
            dao.insertSets(
                listOf(
                    SetEntry(
                        workoutMovementId = secondEntry,
                        position = 2,
                        loggedAt = NOV_27,
                        weightGrams = GRAMS_225_LB,
                        reps = 6,
                    ),
                    SetEntry(
                        workoutMovementId = secondEntry,
                        position = 1,
                        loggedAt = NOV_27,
                        weightGrams = GRAMS_225_LB,
                        reps = 7,
                    ),
                ),
            )

            val records = repository.recordSetIds(bench, MovementKind.WEIGHT_REPS)
            val imported =
                repository
                    .workout(second)
                    .first()!!
                    .movements
                    .single()
                    .sets

            // The 7 of position 1 is a record; the 6 of position 2 is judged after it and does not beat the first session's 6.
            assertEquals(setOf(imported.single { it.reps == 7 }.id), records)
        }

    @Test
    fun recordSetIdsOfAWorkoutCoverEachOfItsMovements() =
        runTest {
            logBench(NOV_24, listOf(5))
            val workoutId = repository.startWorkout()
            val bench = seededId(BENCH_PRESS)
            val plank = seededId(PLANK)
            val benchEntry = repository.addMovement(workoutId, bench)
            val plankEntry = repository.addMovement(workoutId, plank)
            val benchSet = repository.logSet(benchEntry, SetValues.WeightReps(weightGrams = GRAMS_225_LB, reps = 6))
            repository.logSet(plankEntry, SetValues.Time(durationSeconds = 90))

            val records = repository.recordSetIds(repository.workout(workoutId).first()!!)

            assertEquals(setOf(bench, plank), records.keys)
            assertEquals(setOf(benchSet), records[bench])
            // Plank has never been logged before, so this session carries no marker.
            assertEquals(emptySet<Long>(), records[plank])
        }

    @Test
    fun recordSetIdsOfAWholeHistoryMatchThePerMovementLookups() =
        runTest {
            logBench(NOV_24, listOf(5))
            val second = logBench(NOV_27, listOf(6, 8))
            val workoutId = repository.startWorkout()
            val bench = seededId(BENCH_PRESS)
            val plank = seededId(PLANK)
            val benchEntry = repository.addMovement(workoutId, bench)
            val plankEntry = repository.addMovement(workoutId, plank)
            val benchSet = repository.logSet(benchEntry, SetValues.WeightReps(weightGrams = GRAMS_225_LB, reps = 9))
            repository.logSet(plankEntry, SetValues.Time(durationSeconds = 90))
            repository.finishWorkout(workoutId)

            val records = Records.recordSetIds(repository.allWorkouts.first())

            assertEquals(setOf(bench, plank), records.keys)
            // The whole-history pass finds the same records as the per-movement lookup.
            assertEquals(setOf(second.first(), second.last(), benchSet), records[bench])
            assertEquals(repository.recordSetIds(bench, MovementKind.WEIGHT_REPS), records[bench])
            // Plank has never been logged before, so this session carries no marker.
            assertEquals(emptySet<Long>(), records[plank])
        }

    /** A finished workout started [at] with bench press sets of [reps] at 225 lb, returning the set ids. */
    private suspend fun logBench(
        at: Instant,
        reps: List<Int>,
    ): List<Long> {
        val past = repositoryOn(database, now = at)
        val workoutId = past.startWorkout()
        val benchId = past.addMovement(workoutId, seededId(BENCH_PRESS))
        val setIds = reps.map { past.logSet(benchId, SetValues.WeightReps(weightGrams = GRAMS_225_LB, reps = it)) }
        past.finishWorkout(workoutId)
        return setIds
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
        now: Instant = START,
    ) = WorkoutRepository(database, Clock.fixed(now, ZoneOffset.UTC)) {
        readBundledMovements(context.assets)
    }
}
