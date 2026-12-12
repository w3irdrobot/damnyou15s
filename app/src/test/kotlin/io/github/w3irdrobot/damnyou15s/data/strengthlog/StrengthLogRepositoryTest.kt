package io.github.w3irdrobot.damnyou15s.data.strengthlog

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.data.isBlank
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

private const val WORKOUT_FIXTURE = "strengthlogexport.csv"
private const val MEASUREMENTS_FIXTURE = "measurementsexport.csv"
private const val PULL_UP = "Pull-Up"
private const val FLUTTER_KICKS = "Flutter Kicks"
private const val TIMED_FLUTTER_KICKS = "Flutter Kicks (timed)"
private const val LUNGES = "Walking Lunges (distance, not reps)"
private const val START_A = 1900000000000L
private const val START_B = 1899990000000L
private const val START_OLDER_A = 1899980000000L

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class StrengthLogRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: StrengthLogRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(AppDatabase.FILE_NAME)
        database = AppDatabase.open(context)
        repository = StrengthLogRepository(database) { readBundledMovements(context.assets) }
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(AppDatabase.FILE_NAME)
    }

    @Test
    fun workoutsFixtureKeepsEverySetInCanonicalUnits() =
        runTest {
            val file = fixture(WORKOUT_FIXTURE)
            val preview = repository.preview(file, WeightUnit.LB) as ImportPlan.Workouts
            assertEquals(3, preview.count)
            assertEquals(18, preview.setCount)
            assertTrue(database.movementDao().all().isEmpty())
            assertTrue(workouts().isEmpty())

            assertEquals(ImportResult.Finished, repository.confirm(file, preview) {})
            val (newerA, b, olderA) = workouts()
            assertWorkout(newerA, "Synthetic Workout, A", START_A)
            assertWorkout(b, "Synthetic Workout, B", START_B)
            assertWorkout(olderA, "Synthetic Workout, A", START_OLDER_A)

            assertEquals(
                listOf(
                    weightReps("Squat", 20_412 to 5, null to 8),
                    weightReps("Bulgarian Split Squat (Bodyweight)", null to 8),
                    weightReps("Leg Extension", 31_751 to 12),
                    weightReps(PULL_UP, 4_536 to 6),
                    weightReps("Air Squat", null to 20, null to 10),
                    ExpectedMovement(LUNGES, MovementKind.DISTANCE, listOf(SetValues.Distance(null, null))),
                    ExpectedMovement("Plank", MovementKind.TIME, listOf(SetValues.Time(45))),
                    ExpectedMovement(TIMED_FLUTTER_KICKS, MovementKind.TIME, listOf(SetValues.Time(null))),
                ),
                setsIn(newerA),
            )
            assertEquals(
                listOf(
                    weightReps("Push-Up", null to 12),
                    weightReps("Lat Pulldown", 27_216 to 10),
                    weightReps("Glute Ham Slider Curl", null to 8),
                    weightReps("Dumbbell Seated Triceps Extension", 11_340 to 10),
                ),
                setsIn(b),
            )
            assertEquals(
                listOf(
                    ExpectedMovement(
                        "Walking",
                        MovementKind.DISTANCE,
                        listOf(SetValues.Distance(null, 1200), SetValues.Distance(1_609_344, 1320)),
                    ),
                    weightReps("Calf Raise in Leg Press", null to 15),
                    weightReps("Triceps Bodyweight Extension", null to 8),
                ),
                setsIn(olderA),
            )

            val lunges = newerA.movements.single { it.movement.name == LUNGES }
            val flutter = newerA.movements.single { it.movement.name == TIMED_FLUTTER_KICKS }
            assertEquals(DistanceScale.SHORT, lunges.movement.distanceScale)
            assertTrue(lunges.sets.single().isBlank)
            assertTrue(flutter.sets.single().isBlank)

            val squats =
                newerA.movements
                    .single { it.movement.name == "Air Squat" }
                    .sets
                    .sortedBy(SetEntry::position)
            assertEquals(listOf(1900000300000L, 1900000250000L), squats.map { it.loggedAt.toEpochMilli() })
            val walking =
                olderA.movements
                    .single { it.movement.name == "Walking" }
                    .sets
                    .minBy(SetEntry::position)
            assertEquals(Instant.ofEpochMilli(START_OLDER_A), walking.loggedAt)
        }

    @Test
    fun interleavedSupersetRowsGroupByNormalizedNameInFirstAppearanceOrder() =
        runTest {
            val lines = fixtureText(WORKOUT_FIXTURE).split("\r\n").toMutableList()
            val lastAirSquat = lines.indexOfLast { ",Air Squat," in it }
            val beforeLegExtension = lines.indexOfFirst { ",Leg Extension," in it }
            val moved = lines.removeAt(lastAirSquat).replace(",Air Squat,", ",  aIR   sQUAT  ,")
            lines.add(beforeLegExtension, moved)
            val file = readStrengthLog(lines.joinToString("\r\n").reader())

            commitImport(file)

            val first = workouts().first()
            val exercises = first.movements.sortedBy { it.workoutMovement.position }
            val airSquat = exercises.single { it.movement.name == "aIR sQUAT" }
            val legExtension = exercises.single { it.movement.name == "Leg Extension" }
            assertTrue(airSquat.workoutMovement.position < legExtension.workoutMovement.position)
            assertEquals(listOf(10, 20), airSquat.sets.sortedBy(SetEntry::position).map(SetEntry::reps))
        }

    @Test
    fun duplicateWorkoutsAreSkippedEvenIfAnotherImportConfirmedTheSamePreview() =
        runTest {
            val file = fixture(WORKOUT_FIXTURE)
            val preview = repository.preview(file, WeightUnit.LB)
            val first = async { repository.confirm(file, preview) {} }
            val second = async { repository.confirm(file, preview) {} }

            val results = listOf(first.await(), second.await())
            assertEquals(ImportResult.Finished, results.filterIsInstance<ImportResult.Finished>().single())
            val retry = results.filterIsInstance<ImportResult.UpdatedPreview>().single().plan as ImportPlan.Workouts
            assertEquals(3, retry.skipped)
            assertEquals(0, retry.count)
            assertEquals(0, retry.setCount)
            assertTrue(retry.newMovements.isEmpty())
            assertEquals(retry, repository.preview(file, WeightUnit.LB))
            assertEquals(3, workouts().size)
        }

    @Test
    fun measurementFixtureImportsOnlyBodyWeightAndSkipsItOnRepeat() =
        runTest {
            val file = fixture(MEASUREMENTS_FIXTURE)
            val preview = commitImport(file)

            assertEquals(3, preview.count)
            val entries = database.bodyWeightDao().observeAll().first()
            assertEquals(listOf(69_853, 69_763, 69_581), entries.map { it.weightGrams })
            assertEquals(
                listOf(1900000000000L, 1900086400000L, 1900172800000L),
                entries.map { it.measuredAt.toEpochMilli() },
            )
            val retry = repository.preview(file, WeightUnit.LB)
            assertEquals(0, retry.count)
            assertEquals(3, retry.skipped)
            assertEquals(entries, database.bodyWeightDao().observeAll().first())
        }

    @Test
    fun measurementUnitsComeFromEachRow() =
        runTest {
            val text = fixtureText(MEASUREMENTS_FIXTURE).replace("153.8,lb", "69.4,kg")
            commitImport(readStrengthLog(text.reader()), WeightUnit.KG)
            assertEquals(
                listOf(69_853, 69_400, 69_581),
                database
                    .bodyWeightDao()
                    .observeAll()
                    .first()
                    .map { it.weightGrams },
            )
        }

    @Test
    fun kilogramsChoiceAppliesToExternalAndAddedWeight() =
        runTest {
            commitImport(fixture(WORKOUT_FIXTURE), WeightUnit.KG)
            val movements = workouts().first().movements
            val squat = movements.single { it.movement.name == "Squat" }.sets.minBy(SetEntry::position)
            val pullUp = movements.single { it.movement.name == PULL_UP }.sets.single()
            assertEquals(45_000, squat.weightGrams)
            assertEquals(10_000, pullUp.weightGrams)
        }

    @Test
    fun preferringACompatibleSuffixKeepsTheMatchedMovementsOriginalKind() =
        runTest {
            val original = Movement(name = FLUTTER_KICKS, kind = MovementKind.WEIGHT_REPS, isCustom = true)
            val originalId = database.movementDao().insert(original)
            val parsed = fixture(WORKOUT_FIXTURE) as StrengthLogFile.Workouts

            val preview = commitImport(parsed) as ImportPlan.Workouts
            assertEquals(MovementKind.TIME, preview.newMovements.single { it.name == TIMED_FLUTTER_KICKS }.kind)
            val movements = database.movementDao().all()
            assertEquals(original.copy(id = originalId), movements.single { it.name == FLUTTER_KICKS })
            val timed = movements.single { it.name == TIMED_FLUTTER_KICKS }

            val tomorrow = 86_400L
            val rows =
                parsed.rows.filter {
                    it.workout.times.start
                        .toEpochMilli() == START_A
                }
            val laterRows =
                rows.map { row ->
                    val times = row.workout.times
                    val nextTimes = WorkoutTimes(times.start.plusSeconds(tomorrow), times.end.plusSeconds(tomorrow))
                    row.copy(
                        workout = row.workout.copy(times = nextTimes),
                        checked = row.checked?.plusSeconds(tomorrow),
                    )
                }
            val later = commitImport(StrengthLogFile.Workouts(laterRows)) as ImportPlan.Workouts
            assertEquals(1, later.count)
            assertTrue(later.newMovements.isEmpty())
            assertEquals(
                timed.id,
                workouts()
                    .first()
                    .movements
                    .single { it.movement.name == TIMED_FLUTTER_KICKS }
                    .movement.id,
            )
            assertEquals(0, repository.preview(parsed, WeightUnit.LB).count)
        }

    @Test
    fun databaseFailureRollsBackEarlierWorkoutsSetsAndNewMovements() =
        runTest {
            val file = fixture(WORKOUT_FIXTURE)
            val preview = repository.preview(file, WeightUnit.LB)
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_second_workout BEFORE INSERT ON Workout
                WHEN NEW.startedAt = $START_B
                BEGIN SELECT RAISE(ABORT, 'import test'); END
                """.trimIndent(),
            )
            try {
                repository.confirm(file, preview) {}
                fail("Second workout should fail")
            } catch (_: SQLiteConstraintException) {
                assertTrue(workouts().isEmpty())
                assertTrue(database.movementDao().all().isEmpty())
            }
        }

    @Test
    fun importedRowsUseDefaultSetTypeAndNoSupersetGroup() =
        runTest {
            commitImport(fixture(WORKOUT_FIXTURE))

            val workoutMovements = database.backupDao().workoutMovements()
            val sets = database.backupDao().sets()
            assertTrue(workoutMovements.isNotEmpty())
            assertTrue(sets.isNotEmpty())
            assertTrue(workoutMovements.all { it.supersetGroup == null })
            assertTrue(sets.all { it.type == SetType.NORMAL })
        }

    private suspend fun commitImport(
        file: StrengthLogFile,
        unit: WeightUnit = WeightUnit.LB,
    ): ImportPlan {
        val preview = repository.preview(file, unit)
        assertEquals(ImportResult.Finished, repository.confirm(file, preview) {})
        return preview
    }

    private suspend fun workouts() = database.workoutDao().observeFinished().first()
}

private fun fixture(name: String): StrengthLogFile = readStrengthLog(fixtureText(name).reader())

private fun fixtureText(name: String): String =
    checkNotNull(StrengthLogRepositoryTest::class.java.getResource("/strengthlog/$name")).readText()

private data class ExpectedMovement(
    val name: String,
    val kind: MovementKind,
    val sets: List<SetValues>,
)

private fun weightReps(
    name: String,
    vararg sets: Pair<Int?, Int>,
) = ExpectedMovement(name, MovementKind.WEIGHT_REPS, sets.map { (grams, reps) -> SetValues.WeightReps(grams, reps) })

private fun setsIn(workout: WorkoutWithMovements): List<ExpectedMovement> =
    workout.movements.sortedBy { it.workoutMovement.position }.map { entry ->
        val movement = entry.movement
        val sets =
            entry.sets.sortedBy(SetEntry::position).map { set ->
                when (movement.kind) {
                    MovementKind.WEIGHT_REPS -> SetValues.WeightReps(set.weightGrams, checkNotNull(set.reps))
                    MovementKind.DISTANCE -> SetValues.Distance(set.distanceMm, set.durationSeconds)
                    MovementKind.TIME -> SetValues.Time(set.durationSeconds)
                }
            }
        ExpectedMovement(movement.name, movement.kind, sets)
    }

private fun assertWorkout(
    workout: WorkoutWithMovements,
    title: String,
    start: Long,
) {
    assertEquals(title, workout.workout.note)
    assertEquals(Instant.ofEpochMilli(start), workout.workout.startedAt)
    assertEquals(Instant.ofEpochMilli(start + 3_600_000), workout.workout.endedAt)
}
