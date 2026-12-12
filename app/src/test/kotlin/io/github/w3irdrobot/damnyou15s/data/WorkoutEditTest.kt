package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val DATABASE_FILE = "workout-edit-test.db"
private val NOW = Instant.parse("2026-12-03T23:00:00Z")
private val START = Instant.parse("2026-12-01T23:32:00Z")
private val EARLIER = Instant.parse("2026-11-30T22:00:00Z")
private const val BENCH_PRESS = "Barbell Bench Press - Medium Grip"
private const val BACK_SQUAT = "Barbell Squat"
private const val GRAMS_225_LB = 102_058

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WorkoutEditTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(DATABASE_FILE)
        database = openFileDatabase()
        repository = repositoryOn(database, now = NOW)
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(DATABASE_FILE)
    }

    @Test
    fun aLoggedDropKeepsItsTypeAcrossReopen() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6), SetType.DROP)

            database.close()
            database = openFileDatabase()
            repository = repositoryOn(database, now = NOW)

            val types = setsOf(workoutId, BENCH_PRESS).map { it.type }
            assertEquals(listOf(SetType.NORMAL, SetType.DROP), types)
        }

    @Test
    fun editingASetRewritesItsValuesAndItsType() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            val set = setAt(workoutId, BENCH_PRESS, position = 1)

            repository.updateSet(set.id, SetValues.WeightReps(weightGrams = GRAMS_225_LB, reps = 6), SetType.DROP)

            val updated = setAt(workoutId, BENCH_PRESS, position = 1)
            assertEquals(SetType.DROP, updated.type)
            assertEquals(6, updated.reps)
        }

    @Test
    fun aDeletedDropComesBackAsADropAtItsOldPosition() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6), SetType.DROP)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 7))

            val deleted = repository.deleteSet(setAt(workoutId, BENCH_PRESS, position = 2).id)!!
            repository.restoreSet(deleted)

            val sets = setsOf(workoutId, BENCH_PRESS)
            assertEquals(listOf(1, 2, 3), sets.map { it.position })
            assertEquals(listOf(SetType.NORMAL, SetType.DROP, SetType.NORMAL), sets.map { it.type })
        }

    @Test
    fun editingASetRewritesItsValuesAndKeepsItsPosition() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val second = setAt(workoutId, BENCH_PRESS, position = 2)

            repository.updateSet(second.id, SetValues.WeightReps(weightGrams = 110_000, reps = 4), SetType.NORMAL)

            val set = setAt(workoutId, BENCH_PRESS, position = 2)
            assertEquals(second.id, set.id)
            assertEquals(110_000, set.weightGrams)
            assertEquals(4, set.reps)
        }

    @Test
    fun editingASetClearsTheValuesItsKindDoesNotUse() =
        runTest {
            val workoutId = repository.startWorkout()
            val rowingId = pickMovement(workoutId, "Rowing, Stationary")
            repository.logSet(rowingId, SetValues.Distance(distanceMm = 1_609_344, durationSeconds = 478))
            val set = setAt(workoutId, "Rowing, Stationary", position = 1)

            repository.updateSet(set.id, SetValues.Distance(distanceMm = null, durationSeconds = 300), SetType.NORMAL)

            assertNull(setAt(workoutId, "Rowing, Stationary", position = 1).distanceMm)
            assertEquals(300, setAt(workoutId, "Rowing, Stationary", position = 1).durationSeconds)
        }

    @Test
    fun deletingASetRenumbersTheSetsAfterIt() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 7))
            val middle = setAt(workoutId, BENCH_PRESS, position = 2)

            val deleted = repository.deleteSet(middle.id)

            assertEquals(2, deleted?.set?.position)
            val sets = setsOf(workoutId, BENCH_PRESS)
            assertEquals(listOf(1, 2), sets.map { it.position })
            assertEquals(listOf(5, 7), sets.map { it.reps })
        }

    @Test
    fun deletingASetLeavesOtherMovementsAlone() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            val squatId = pickMovement(workoutId, BACK_SQUAT)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(squatId, SetValues.WeightReps(GRAMS_225_LB, reps = 3))
            repository.logSet(squatId, SetValues.WeightReps(GRAMS_225_LB, reps = 4))
            val benchSet = setAt(workoutId, BENCH_PRESS, position = 1)

            repository.deleteSet(benchSet.id)

            assertEquals(listOf(1, 2), setsOf(workoutId, BACK_SQUAT).map { it.position })
        }

    @Test
    fun restoringADeletedSetPutsItBackWhereItWas() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 7))
            val deleted = repository.deleteSet(setAt(workoutId, BENCH_PRESS, position = 2).id)!!

            repository.restoreSet(deleted)

            val sets = setsOf(workoutId, BENCH_PRESS)
            assertEquals(listOf(1, 2, 3), sets.map { it.position })
            assertEquals(listOf(deleted.set.id), sets.filter { it.id == deleted.set.id }.map { it.id })
            assertEquals(listOf(5, 6, 7), sets.map { it.reps })
        }

    @Test
    fun deletingASetTwiceDoesNotDuplicateIt() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            val set = setAt(workoutId, BENCH_PRESS, position = 1)

            val first = repository.deleteSet(set.id)
            val second = repository.deleteSet(set.id)

            assertEquals(set.id, first?.set?.id)
            assertNull(second)
            assertEquals(0, setsOf(workoutId, BENCH_PRESS).size)
        }

    @Test
    fun removingAMovementRemovesItsSetsAndRenumbersTheRest() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            pickMovement(workoutId, BACK_SQUAT)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val benchWorkoutMovementId = entryId(workoutId, BENCH_PRESS)

            val removed = repository.removeMovement(benchWorkoutMovementId)

            assertEquals(2, removed?.sets?.size)
            val workout = repository.workout(workoutId).first()!!
            assertEquals(listOf(BACK_SQUAT), workout.movements.map { it.movement.name })
            assertEquals(listOf(1), workout.movements.map { it.workoutMovement.position })
            assertEquals(0, orphanedSetCount())
        }

    @Test
    fun restoringARemovedMovementBringsBackItsSetsAndItsPlace() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            pickMovement(workoutId, BACK_SQUAT)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val removed = repository.removeMovement(entryId(workoutId, BENCH_PRESS))!!

            repository.restoreMovement(removed)

            val workout = repository.workout(workoutId).first()!!
            assertEquals(listOf(BENCH_PRESS, BACK_SQUAT), workout.movements.map { it.movement.name })
            assertEquals(listOf(1, 2), workout.movements.map { it.workoutMovement.position })
            val bench = workout.movements.first()
            assertEquals(removed.workoutMovement.id, bench.workoutMovement.id)
            assertEquals(listOf(5, 6), bench.sets.map { it.reps })
            assertEquals(removed.sets.map { it.id }, bench.sets.map { it.id })
        }

    @Test
    fun restoringARemovedMovementShiftsLaterMovementsBackUp() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            pickMovement(workoutId, BACK_SQUAT)
            pickMovement(workoutId, "Rowing, Stationary")
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            val removed = repository.removeMovement(entryId(workoutId, BENCH_PRESS))!!

            repository.restoreMovement(removed)

            val positions =
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements
                    .associate { it.movement.name to it.workoutMovement.position }
            assertEquals(mapOf(BENCH_PRESS to 1, BACK_SQUAT to 2, "Rowing, Stationary" to 3), positions)
        }

    @Test
    fun deletingAWorkoutRemovesItsRowsAndLeavesOthersAlone() =
        runTest {
            val first = repository.startWorkout()
            val benchId = pickMovement(first, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.finishWorkout(first)
            val second = repository.startWorkout()
            val squatId = pickMovement(second, BACK_SQUAT)
            repository.logSet(squatId, SetValues.WeightReps(GRAMS_225_LB, reps = 3))

            assertNotNull(repository.removeWorkout(first))

            assertNull(repository.workout(first).first())
            val remaining = repository.workout(second).first()!!
            assertEquals(listOf(BACK_SQUAT), remaining.movements.map { it.movement.name })
            assertEquals(
                listOf(3),
                remaining.movements
                    .single()
                    .sets
                    .map { it.reps },
            )
            assertEquals(0, orphanedSetCount())
        }

    @Test
    fun swipeDeleteAfterAMovementRestoreKeepsTheOtherSets() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))

            val third = setAt(workoutId, BENCH_PRESS, position = 3)
            val deletedThird = repository.deleteSet(third.id)!!
            repository.restoreSet(deletedThird)
            val removed = repository.removeMovement(entryId(workoutId, BENCH_PRESS))!!
            repository.restoreMovement(removed)

            val first = setAt(workoutId, BENCH_PRESS, position = 1)
            repository.deleteSet(first.id)

            val after = repository.workout(workoutId).first()!!
            assertEquals(
                listOf(6, 6),
                after.movements
                    .single()
                    .sets
                    .map { it.reps },
            )
        }

    @Test
    fun undoOfAMovementRemovalMergesWithTheReAddedEntry() =
        runTest {
            val workoutId = repository.startWorkout()
            val squatEntry = pickMovement(workoutId, BACK_SQUAT)
            repository.logSet(squatEntry, SetValues.WeightReps(180_000, reps = 5))
            val benchEntry = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchEntry, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchEntry, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            repository.updateMovementNote(benchEntry, "pause at the bottom")

            val removed = repository.removeMovement(benchEntry)!!
            val reAdded = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.logSet(reAdded, SetValues.WeightReps(GRAMS_225_LB, reps = 8))

            repository.restoreMovement(removed)

            val workout = repository.workout(workoutId).first()!!
            val bench = workout.movements.single { it.movement.name == BENCH_PRESS }
            assertEquals("the re-added entry stays the one entry", reAdded, bench.workoutMovement.id)
            assertEquals("the merged entry takes the removed entry's place", 2, bench.workoutMovement.position)
            assertEquals(
                listOf(5, 6, 8),
                bench.sets.sortedBy { it.position }.map { it.reps },
            )
            assertEquals(
                "positions are compacted in order",
                listOf(1, 2, 3),
                bench.sets
                    .sortedBy {
                        it.position
                    }.map { it.position },
            )
            assertEquals("the removed note comes back", "pause at the bottom", bench.workoutMovement.note)
            assertEquals(
                1,
                workout.movements
                    .single { it.movement.name == BACK_SQUAT }
                    .workoutMovement.position,
            )
        }

    @Test
    fun theReAddedEntryMergesBothNotesOnMerge() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchEntry = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchEntry, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.updateMovementNote(benchEntry, "pause at the bottom")

            val removed = repository.removeMovement(benchEntry)!!
            val reAdded = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.updateMovementNote(reAdded, "new grip width")

            repository.restoreMovement(removed)

            val bench =
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements
                    .single { it.movement.name == BENCH_PRESS }
            assertEquals(
                "the removed note comes first, the newer one after it",
                "pause at the bottom\nnew grip width",
                bench.workoutMovement.note,
            )
            assertEquals(listOf(5), bench.sets.map { it.reps })
        }

    @Test
    fun theReAddedEntryKeepsItsNoteWhenTheRemovedOneHasNone() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchEntry = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchEntry, SetValues.WeightReps(GRAMS_225_LB, reps = 5))

            val removed = repository.removeMovement(benchEntry)!!
            val reAdded = repository.addMovement(workoutId, seededId(BENCH_PRESS))
            repository.updateMovementNote(reAdded, "new grip width")

            repository.restoreMovement(removed)

            val bench =
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements
                    .single { it.movement.name == BENCH_PRESS }
            assertEquals("only the newer note survives, as written", "new grip width", bench.workoutMovement.note)
        }

    @Test
    fun theRemovedEntryKeepsItsNoteWhenTheReAddedOneHasNone() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchEntry = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchEntry, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.updateMovementNote(benchEntry, "pause at the bottom")

            val removed = repository.removeMovement(benchEntry)!!
            repository.addMovement(workoutId, seededId(BENCH_PRESS))

            repository.restoreMovement(removed)

            val bench =
                repository
                    .workout(workoutId)
                    .first()!!
                    .movements
                    .single { it.movement.name == BENCH_PRESS }
            assertEquals("the removed note survives, as written", "pause at the bottom", bench.workoutMovement.note)
        }

    @Test
    fun deletingAWorkoutThatIsGoneChangesNothing() =
        runTest {
            assertNull(repository.removeWorkout(999L))
        }

    @Test
    fun restoringADeletedWorkoutBringsBackItsSetsNotesAndPlaces() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 5))
            repository.logSet(benchId, SetValues.WeightReps(GRAMS_225_LB, reps = 6))
            val squatId = pickMovement(workoutId, BACK_SQUAT)
            repository.logSet(squatId, SetValues.Time(durationSeconds = 65))
            repository.updateWorkoutNote(workoutId, "felt strong")
            repository.updateMovementNote(benchId, "pause at the chest")
            repository.finishWorkout(workoutId)
            val before = repository.workout(workoutId).first()!!

            val deleted = repository.removeWorkout(workoutId)!!
            assertNull(repository.workout(workoutId).first())

            repository.restoreWorkout(deleted)

            val after = repository.workout(workoutId).first()!!
            assertEquals(before.workout, after.workout)
            assertEquals(
                before.movements.map { it.workoutMovement.id to it.workoutMovement.note },
                after.movements.map { it.workoutMovement.id to it.workoutMovement.note },
            )
            assertEquals(before.movements.map { it.movement.name }, after.movements.map { it.movement.name })
            assertEquals(before.movements.flatMap { it.sets }, after.movements.flatMap { it.sets })
            assertEquals(0, orphanedSetCount())
        }

    @Test
    fun aRestoredWorkoutShowsUpInTheFinishedListAgain() =
        runTest {
            val first = repository.startWorkout()
            pickMovement(first, BENCH_PRESS)
            repository.finishWorkout(first)

            repository.restoreWorkout(repository.removeWorkout(first)!!)

            assertEquals(listOf(first), repository.finishedWorkouts.first().map { it.workout.id })
        }

    @Test
    fun workoutAndMovementNotesRoundTripAndClear() =
        runTest {
            val workoutId = repository.startWorkout()
            val benchId = pickMovement(workoutId, BENCH_PRESS)

            repository.updateWorkoutNote(workoutId, "  slept badly  ")
            repository.updateMovementNote(benchId, "pause at the chest")

            var workout = repository.workout(workoutId).first()!!
            assertEquals("slept badly", workout.workout.note)
            assertEquals(
                "pause at the chest",
                workout.movements
                    .single()
                    .workoutMovement.note,
            )

            repository.updateWorkoutNote(workoutId, "   ")
            repository.updateMovementNote(benchId, "")

            workout = repository.workout(workoutId).first()!!
            assertNull(workout.workout.note)
            assertNull(
                workout.movements
                    .single()
                    .workoutMovement.note,
            )
        }

    @Test
    fun updatesToTimesInsideTheWorkoutSucceed() =
        runTest {
            val workoutId = repository.startWorkout()
            val end = START.plusSeconds(3600)

            val result = repository.updateWorkoutTimes(workoutId, START, end)

            assertEquals(WorkoutTimesResult.Updated, result)
            val workout = repository.workout(workoutId).first()!!.workout
            assertEquals(START, workout.startedAt)
            assertEquals(end, workout.endedAt)
        }

    @Test
    fun anEndBeforeTheStartIsRefused() =
        runTest {
            val workoutId = repository.startWorkout()

            val result = repository.updateWorkoutTimes(workoutId, START, EARLIER)

            assertEquals(WorkoutTimesResult.EndNotAfterStart, result)
            assertEquals(
                NOW,
                repository
                    .workout(workoutId)
                    .first()!!
                    .workout.startedAt,
            )
        }

    @Test
    fun anEndEqualToTheStartIsRefused() =
        runTest {
            val workoutId = repository.startWorkout()

            val result = repository.updateWorkoutTimes(workoutId, START, START)

            assertEquals(WorkoutTimesResult.EndNotAfterStart, result)
        }

    @Test
    fun timesInTheFutureAreRefused() =
        runTest {
            val workoutId = repository.startWorkout()
            val futureStart = NOW.plusSeconds(60)

            val result = repository.updateWorkoutTimes(workoutId, futureStart, futureStart.plusSeconds(60))

            assertEquals(WorkoutTimesResult.InTheFuture, result)
            val workout = repository.workout(workoutId).first()!!.workout
            assertEquals(NOW, workout.startedAt)
        }

    // Sets left without a movement would point at a deleted row.
    private suspend fun orphanedSetCount(): Int =
        database.openHelper.writableDatabase
            .query(
                "SELECT COUNT(*) FROM SetEntry WHERE workoutMovementId NOT IN (SELECT id FROM WorkoutMovement)",
            ).use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }

    private suspend fun entryId(
        workoutId: Long,
        name: String,
    ): Long =
        repository
            .workout(workoutId)
            .first()!!
            .movements
            .single { it.movement.name == name }
            .workoutMovement.id

    private suspend fun setsOf(
        workoutId: Long,
        name: String,
    ): List<SetEntry> =
        repository
            .workout(workoutId)
            .first()!!
            .movements
            .single { it.movement.name == name }
            .sets

    private suspend fun setAt(
        workoutId: Long,
        name: String,
        position: Int,
    ): SetEntry = setsOf(workoutId, name).single { it.position == position }

    private suspend fun pickMovement(
        workoutId: Long,
        name: String,
    ): Long = repository.addMovement(workoutId, seededId(name))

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
        now: Instant,
    ) = WorkoutRepository(database, Clock.fixed(now, ZoneOffset.UTC)) {
        readBundledMovements(context.assets)
    }
}
