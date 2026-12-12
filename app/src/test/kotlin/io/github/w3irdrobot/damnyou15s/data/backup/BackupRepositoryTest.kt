package io.github.w3irdrobot.damnyou15s.data.backup

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.Movement
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.SetEntry
import io.github.w3irdrobot.damnyou15s.data.SetType
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.SettingsSnapshot
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.data.Workout
import io.github.w3irdrobot.damnyou15s.data.WorkoutMovement
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import io.github.w3irdrobot.damnyou15s.data.strengthlog.ImportPlan
import io.github.w3irdrobot.damnyou15s.data.strengthlog.ImportResult
import io.github.w3irdrobot.damnyou15s.data.strengthlog.StrengthLogFile
import io.github.w3irdrobot.damnyou15s.data.strengthlog.StrengthLogRepository
import io.github.w3irdrobot.damnyou15s.data.strengthlog.readStrengthLog
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val REAL_SIZE_FIXTURE = "real-size-workouts.csv"
private const val V1_BACKUP_FIXTURE = "v1-backup.json"
private const val REAL_SIZE_WORKOUTS = 47
private const val REAL_SIZE_SETS = 1_339
private val EXPORT_TIME = Instant.parse("2026-12-08T12:00:00Z")
private val WORKOUT_START = Instant.parse("2026-12-01T10:00:00Z")
private val WORKOUT_END = Instant.parse("2026-12-01T11:00:00Z")

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackupRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val clock = Clock.fixed(EXPORT_TIME, ZoneOffset.UTC)
    private lateinit var database: AppDatabase
    private lateinit var settings: UnitSettings
    private lateinit var pendingRestores: PendingRestores
    private lateinit var repository: BackupRepository
    private lateinit var workoutRepository: WorkoutRepository
    private lateinit var bodyWeightRepository: BodyWeightRepository
    private lateinit var strengthLog: StrengthLogRepository

    @Before
    fun openDatabase() {
        database =
            Room
                .databaseBuilder(context, AppDatabase::class.java, folder.root.resolve("backup.db").absolutePath)
                .build()
        settings = UnitSettings.open(folder.root.resolve("settings.preferences_pb"), settingsScope)
        pendingRestores = PendingRestores()
        repository = BackupRepository(database, settings, clock, pendingRestores)
        workoutRepository =
            WorkoutRepository(database, clock, pendingRestores) { readBundledMovements(context.assets) }
        bodyWeightRepository = BodyWeightRepository(database)
        strengthLog = StrengthLogRepository(database) { readBundledMovements(context.assets) }
    }

    @After
    fun closeDatabase() {
        settingsScope.cancel()
        database.close()
    }

    /**
     * The 011 real-size synthetic import (47 workouts, 1,339 sets), then the
     * kinds of edits the app makes: notes, a corrected set, a custom movement
     * on the short scale, body weight, and all three settings.
     */
    @Test
    fun realSizeExportRestoresEveryRowAndSetting() =
        runTest {
            val file = realSizeImport()
            val preview = strengthLog.preview(file, WeightUnit.LB) as ImportPlan.Workouts
            assertEquals(REAL_SIZE_WORKOUTS, preview.count)
            assertEquals(REAL_SIZE_SETS, preview.setCount)
            assertEquals(ImportResult.Finished, strengthLog.confirm(file, preview) {})

            val firstWorkout = database.backupDao().workouts().first()
            workoutRepository.updateWorkoutNote(firstWorkout.id, "  Keep this workout note  ")
            val firstEntry =
                database
                    .backupDao()
                    .workoutMovements()
                    .first { it.workoutId == firstWorkout.id }
            workoutRepository.updateMovementNote(firstEntry.id, "  Keep this movement note  ")
            val firstSet = database.backupDao().sets().first { it.workoutMovementId == firstEntry.id }
            workoutRepository.updateSet(firstSet.id, SetValues.WeightReps(123_456, 7), SetType.NORMAL)
            val customId =
                workoutRepository.createMovement(firstWorkout.id, "  My Custom Sled  ", MovementKind.DISTANCE)
            assertNotNull(customId)
            workoutRepository.setDistanceScale(checkNotNull(customId), DistanceScale.SHORT)
            bodyWeightRepository.add(80_123, Instant.parse("2026-12-07T08:30:00Z"))
            bodyWeightRepository.add(80_456, Instant.parse("2026-12-08T08:30:00Z"))
            settings.setWeightUnit(WeightUnit.KG)
            settings.setDistanceUnit(DistanceUnit.KM)
            settings.setDefaultRestSeconds(95)

            val before = contents()
            val exported = repository.export()
            assertEquals(REAL_SIZE_WORKOUTS, exported.workouts.size)
            assertEquals(REAL_SIZE_SETS, exported.sets.size)
            assertEquals(before.movements, exported.movements.map { it.toTestMovement() })
            assertTrue(exported.movements.count { !it.isCustom } >= 876)
            assertEquals(2, exported.bodyWeights.size)

            // Through the actual JSON, then into an empty database.
            val decoded = decodeBackup(encodeBackup(exported))
            assertEquals(exported, decoded)
            wipe()
            settings.restore(SettingsSnapshot(WeightUnit.LB, DistanceUnit.MI, UnitSettings.DEFAULT_REST_SECONDS))
            repository.restore(decoded)

            assertEquals(before, contents())
        }

    /**
     * Stop used to write the clock's time even when the clock had been moved
     * behind the workout's start. Those rows are already on disks, and their
     * export has to restore exactly. The current Stop clamps, so the row is
     * written through the DAO the way the old path left it.
     */
    @Test
    fun workoutEndingBeforeItStartsRoundTripsExactly() =
        runTest {
            val workoutId =
                database.workoutDao().insertWorkout(
                    Workout(
                        startedAt = WORKOUT_START,
                        endedAt = WORKOUT_START.minusSeconds(60),
                    ),
                )

            val exportedWorkout = repository.export().workouts.single()
            assertEquals(workoutId, exportedWorkout.id)
            assertTrue(checkNotNull(exportedWorkout.endedAt) < exportedWorkout.startedAt)

            assertRoundTripsExactly()
        }

    /**
     * Slice 001/002's picker inserted every chosen name as a non-custom
     * movement with no builtinId. Updated installs still hold those rows.
     */
    @Test
    fun legacyMovementWithoutBuiltinIdRoundTripsExactly() =
        runTest {
            database.movementDao().insert(
                Movement(name = "Old picker movement", kind = MovementKind.WEIGHT_REPS, isCustom = false),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun customMovementWithBuiltinIdRoundTripsExactly() =
        runTest {
            database.movementDao().insert(
                Movement(
                    name = "Custom with a catalog id",
                    kind = MovementKind.WEIGHT_REPS,
                    builtinId = "custom-builtin-id",
                    isCustom = true,
                ),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun blankMovementNameRoundTripsExactly() =
        runTest {
            database.movementDao().insert(
                Movement(name = "   ", kind = MovementKind.WEIGHT_REPS, isCustom = true),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun negativeIdsRoundTripExactly() =
        runTest {
            val movementId =
                database.movementDao().insert(
                    Movement(id = -1, name = "Negative id", kind = MovementKind.WEIGHT_REPS, isCustom = true),
                )
            val workoutId =
                database.workoutDao().insertWorkout(
                    Workout(id = -2, startedAt = WORKOUT_START, endedAt = WORKOUT_END),
                )
            val entryId =
                database.workoutDao().insertWorkoutMovement(
                    WorkoutMovement(id = -3, workoutId = workoutId, movementId = movementId, position = 1),
                )
            database.workoutDao().insertSets(
                listOf(
                    SetEntry(
                        id = -4,
                        workoutMovementId = entryId,
                        position = 1,
                        loggedAt = WORKOUT_START,
                        weightGrams = 1,
                        reps = 1,
                    ),
                ),
            )
            database.bodyWeightDao().insert(
                BodyWeight(id = -5, measuredAt = WORKOUT_START, weightGrams = 70_000),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun distanceScaleCombinationsRoundTripExactly() =
        runTest {
            database.movementDao().insert(
                Movement(
                    name = "Weighted with a scale",
                    kind = MovementKind.WEIGHT_REPS,
                    distanceScale = DistanceScale.SHORT,
                    isCustom = true,
                ),
            )
            database.movementDao().insert(
                Movement(
                    name = "Distance without a scale",
                    kind = MovementKind.DISTANCE,
                    distanceScale = null,
                    isCustom = true,
                ),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun moreThanOneActiveWorkoutRoundTripsExactly() =
        runTest {
            database.workoutDao().insertWorkout(Workout(startedAt = WORKOUT_START))
            database.workoutDao().insertWorkout(Workout(startedAt = WORKOUT_START.plusSeconds(60)))

            assertRoundTripsExactly()
        }

    @Test
    fun nonPositivePositionsRoundTripExactly() =
        runTest {
            val movementId =
                database.movementDao().insert(
                    Movement(name = "Positions", kind = MovementKind.WEIGHT_REPS, isCustom = true),
                )
            val workoutId =
                database.workoutDao().insertWorkout(
                    Workout(startedAt = WORKOUT_START, endedAt = WORKOUT_END),
                )
            val entryId =
                database.workoutDao().insertWorkoutMovement(
                    WorkoutMovement(workoutId = workoutId, movementId = movementId, position = 0),
                )
            database.workoutDao().insertSets(
                listOf(
                    SetEntry(
                        workoutMovementId = entryId,
                        position = -2,
                        loggedAt = WORKOUT_START,
                        reps = 1,
                    ),
                ),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun duplicateMovementInOneWorkoutRoundTripsExactly() =
        runTest {
            val movementId =
                database.movementDao().insert(
                    Movement(name = "Twice", kind = MovementKind.WEIGHT_REPS, isCustom = true),
                )
            val workoutId =
                database.workoutDao().insertWorkout(
                    Workout(startedAt = WORKOUT_START, endedAt = WORKOUT_END),
                )
            database.workoutDao().insertWorkoutMovement(
                WorkoutMovement(workoutId = workoutId, movementId = movementId, position = 1),
            )
            database.workoutDao().insertWorkoutMovement(
                WorkoutMovement(workoutId = workoutId, movementId = movementId, position = 2),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun negativeSetValuesRoundTripExactly() =
        runTest {
            val workoutId = workoutRepository.startWorkout()
            val weightEntry =
                workoutRepository.createMovement(workoutId, "Negative weight", MovementKind.WEIGHT_REPS)
            val distanceEntry =
                workoutRepository.createMovement(workoutId, "Negative distance", MovementKind.DISTANCE)
            val timeEntry = workoutRepository.createMovement(workoutId, "Negative time", MovementKind.TIME)
            workoutRepository.logSet(
                checkNotNull(weightEntry),
                SetValues.WeightReps(weightGrams = -1, reps = -2),
            )
            workoutRepository.logSet(
                checkNotNull(distanceEntry),
                SetValues.Distance(distanceMm = -3, durationSeconds = -4),
            )
            workoutRepository.logSet(checkNotNull(timeEntry), SetValues.Time(durationSeconds = -5))

            assertRoundTripsExactly()
        }

    @Test
    fun nonPositiveBodyWeightsRoundTripExactly() =
        runTest {
            bodyWeightRepository.add(0, WORKOUT_START)
            bodyWeightRepository.add(-1, WORKOUT_START.plusSeconds(60))

            assertRoundTripsExactly()
        }

    @Test
    fun exportWritesVersionTwoWithSetTypeAndSupersetGroup() =
        runTest {
            seedSmallLog()

            val root = Json.parseToJsonElement(encodeBackup(repository.export())).jsonObject
            assertEquals(2, root.getValue("version").jsonPrimitive.int)

            val workoutMovements = root.getValue("workoutMovements").jsonArray
            assertTrue(workoutMovements.isNotEmpty())
            assertTrue(workoutMovements.all { "supersetGroup" in it.jsonObject })

            val sets = root.getValue("sets").jsonArray
            assertTrue(sets.isNotEmpty())
            assertTrue(sets.all { "type" in it.jsonObject })
        }

    @Test
    fun dropSetAndSupersetGroupRoundTripExactly() =
        runTest {
            val curlId =
                database.movementDao().insert(
                    Movement(name = "Dumbbell Curl", kind = MovementKind.WEIGHT_REPS, isCustom = true),
                )
            val pushdownId =
                database.movementDao().insert(
                    Movement(name = "Triceps Pushdown", kind = MovementKind.WEIGHT_REPS, isCustom = true),
                )
            val workoutId =
                database.workoutDao().insertWorkout(
                    Workout(startedAt = WORKOUT_START, endedAt = WORKOUT_END),
                )
            val curlEntryId =
                database.workoutDao().insertWorkoutMovement(
                    WorkoutMovement(
                        workoutId = workoutId,
                        movementId = curlId,
                        position = 1,
                        supersetGroup = 1,
                    ),
                )
            val pushdownEntryId =
                database.workoutDao().insertWorkoutMovement(
                    WorkoutMovement(
                        workoutId = workoutId,
                        movementId = pushdownId,
                        position = 2,
                        supersetGroup = 1,
                    ),
                )
            database.workoutDao().insertSets(
                listOf(
                    SetEntry(
                        workoutMovementId = curlEntryId,
                        position = 1,
                        loggedAt = WORKOUT_START.plusSeconds(60),
                        weightGrams = 18_144,
                        reps = 10,
                        type = SetType.NORMAL,
                    ),
                    SetEntry(
                        workoutMovementId = curlEntryId,
                        position = 2,
                        loggedAt = WORKOUT_START.plusSeconds(90),
                        weightGrams = 13_608,
                        reps = 12,
                        type = SetType.DROP,
                    ),
                    SetEntry(
                        workoutMovementId = pushdownEntryId,
                        position = 1,
                        loggedAt = WORKOUT_START.plusSeconds(120),
                        weightGrams = 27_216,
                        reps = 12,
                        type = SetType.NORMAL,
                    ),
                ),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun dropSetOnTimedMovementAndUnsharedNegativeSupersetGroupRestoreAsWritten() =
        runTest {
            val plankId =
                database.movementDao().insert(
                    Movement(name = "Plank", kind = MovementKind.TIME, isCustom = true),
                )
            val workoutId =
                database.workoutDao().insertWorkout(
                    Workout(startedAt = WORKOUT_START, endedAt = WORKOUT_END),
                )
            val entryId =
                database.workoutDao().insertWorkoutMovement(
                    WorkoutMovement(
                        workoutId = workoutId,
                        movementId = plankId,
                        position = 1,
                        supersetGroup = -7,
                    ),
                )
            database.workoutDao().insertSets(
                listOf(
                    SetEntry(
                        workoutMovementId = entryId,
                        position = 1,
                        loggedAt = WORKOUT_START.plusSeconds(60),
                        durationSeconds = 60,
                        type = SetType.DROP,
                    ),
                ),
            )

            assertRoundTripsExactly()
        }

    @Test
    fun capturedVersionOneFixtureRestoresWithDefaultSetTypeAndNoSupersetGroup() =
        runTest {
            // Seed different data and default settings first so restore has to replace them.
            seedSmallLog()
            settings.restore(SettingsSnapshot(WeightUnit.LB, DistanceUnit.MI, UnitSettings.DEFAULT_REST_SECONDS))

            val decoded = decodeBackup(versionOneBackupFixture())
            repository.restore(decoded)

            val restored = contents()
            assertEquals(3, restored.movements.size)
            assertEquals(2, restored.workouts.size)
            assertEquals(3, restored.workoutMovements.size)
            assertEquals(4, restored.sets.size)
            assertEquals(2, restored.bodyWeights.size)
            assertEquals(SettingsSnapshot(WeightUnit.KG, DistanceUnit.KM, 95), restored.settings)
            assertTrue(restored.sets.all { it.type == SetType.NORMAL })
            assertTrue(restored.workoutMovements.all { it.supersetGroup == null })
        }

    @Test
    fun truncatedBackupIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())
            val truncated = valid.substring(0, valid.length / 2)

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(truncated) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertEquals(before, contents())
        }

    @Test
    fun wrongVersionIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())
            val wrongVersion = valid.replaceFirst("\"version\": 2", "\"version\": 3")

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(wrongVersion) }
            assertEquals(BackupRefusal.UNSUPPORTED_VERSION, error.refusal)
            assertFalse(error.message.isNullOrBlank())
            assertEquals(before, contents())
        }

    @Test
    fun versionTwoMissingSetTypeIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())
            val broken = editFirstItem(valid, "sets") { it.remove("type") }

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(broken) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertFalse(error.message.isNullOrBlank())
            assertEquals(before, contents())
        }

    @Test
    fun versionTwoMissingSupersetGroupIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())
            val broken = editFirstItem(valid, "workoutMovements") { it.remove("supersetGroup") }

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(broken) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertFalse(error.message.isNullOrBlank())
            assertEquals(before, contents())
        }

    @Test
    fun versionTwoUnknownSetTypeIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())
            val broken = editFirstItem(valid, "sets") { it["type"] = JsonPrimitive("WARMUP") }

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(broken) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertFalse(error.message.isNullOrBlank())
            assertEquals(before, contents())
        }

    @Test
    fun versionOneWithSetTypeFieldIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val v1 = versionOneBackupFixture()
            val broken = editFirstItem(v1, "sets") { it["type"] = JsonPrimitive("NORMAL") }

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(broken) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertFalse(error.message.isNullOrBlank())
            assertEquals(before, contents())
        }

    @Test
    fun versionOneWithSupersetGroupFieldIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val v1 = versionOneBackupFixture()
            val broken = editFirstItem(v1, "workoutMovements") { it["supersetGroup"] = JsonPrimitive(1) }

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(broken) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertFalse(error.message.isNullOrBlank())
            assertEquals(before, contents())
        }

    @Test
    fun brokenReferenceIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())
            val broken =
                valid.replaceFirst(
                    "\"workoutId\": ${before.workoutMovements.single().workoutId}",
                    "\"workoutId\": 999999",
                )

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(broken) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertEquals(before, contents())
        }

    @Test
    fun malformedJsonIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup("{ not json") }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertEquals(before, contents())
        }

    @Test
    fun missingFieldIsRefusedAndChangesNothing() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())
            val broken = editFirstItem(valid, "workouts") { it.remove("note") }

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(broken) }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertEquals(before, contents())
        }

    @Test
    fun trailingContentAfterTheBackupIsRefused() =
        runTest {
            seedSmallLog()
            val before = contents()
            val valid = encodeBackup(repository.export())

            val error = assertThrows(BackupFormatException::class.java) { decodeBackup(valid + "\n{}") }
            assertEquals(BackupRefusal.MALFORMED, error.refusal)
            assertEquals(before, contents())
        }

    @Test
    fun restoreClearsPendingUndoKindCoverage() =
        runTest {
            val registration = pendingRestores.cover(listOf(42))
            assertTrue(pendingRestores.covers(42))

            repository.restore(repository.export())

            assertFalse(pendingRestores.covers(42))
            registration.release()
        }

    @Test
    fun pendingUndoFromBeforeRestoreCannotWriteOldRowsBack() =
        runTest {
            seedSmallLog()
            val deleted =
                checkNotNull(
                    workoutRepository.removeWorkout(
                        database
                            .backupDao()
                            .workouts()
                            .single()
                            .id,
                    ),
                )
            val tracker =
                UndoTracker(
                    CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
                    clock,
                    pendingRestores,
                )
            tracker.track("Workout deleted") { workoutRepository.restoreWorkout(deleted) }
            val backupWithoutWorkout = repository.export()
            repository.restore(backupWithoutWorkout)
            val restored = contents()

            tracker.undo()
            advanceUntilIdle()

            assertEquals(restored, contents())
        }

    @Test
    fun restoreFailureRollsBackRowsAndSettings() =
        runTest {
            seedSmallLog()
            val backup = repository.export()
            val restoredSetId = backup.sets.single().id

            // Change both stores after the export, so a partial restore would show.
            val extraMovement =
                database.movementDao().insert(
                    Movement(name = "Added later", kind = MovementKind.TIME, isCustom = true),
                )
            database.workoutDao().insertWorkout(
                Workout(startedAt = WORKOUT_START.plusSeconds(7200), note = "Added later"),
            )
            database.bodyWeightDao().insert(BodyWeight(measuredAt = EXPORT_TIME, weightGrams = 70_000))
            settings.setWeightUnit(WeightUnit.LB)
            settings.setDistanceUnit(DistanceUnit.MI)
            settings.setDefaultRestSeconds(UnitSettings.DEFAULT_REST_SECONDS)
            assertTrue(extraMovement > 0)
            val before = contents()

            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_restore_set BEFORE INSERT ON SetEntry
                WHEN NEW.id = $restoredSetId
                BEGIN SELECT RAISE(ABORT, 'restore test'); END
                """.trimIndent(),
            )
            try {
                repository.restore(backup)
                fail("The restore should have failed")
            } catch (_: SQLiteConstraintException) {
                assertEquals(before, contents())
            }
        }

    private suspend fun seedSmallLog() {
        val movementId =
            database.movementDao().insert(
                Movement(name = "Custom", kind = MovementKind.WEIGHT_REPS, isCustom = true),
            )
        val workoutId =
            database.workoutDao().insertWorkout(
                Workout(startedAt = WORKOUT_START, endedAt = WORKOUT_END, note = "before"),
            )
        val entryId =
            database.workoutDao().insertWorkoutMovement(
                WorkoutMovement(workoutId = workoutId, movementId = movementId, position = 1, note = "entry"),
            )
        database.workoutDao().insertSets(
            listOf(
                SetEntry(
                    workoutMovementId = entryId,
                    position = 1,
                    loggedAt = WORKOUT_START.plusSeconds(60),
                    weightGrams = 100_000,
                    reps = 5,
                ),
            ),
        )
        database.bodyWeightDao().insert(BodyWeight(measuredAt = WORKOUT_START, weightGrams = 75_000))
        settings.setWeightUnit(WeightUnit.KG)
        settings.setDistanceUnit(DistanceUnit.KM)
        settings.setDefaultRestSeconds(75)
    }

    private suspend fun contents(): Contents =
        database.withTransaction {
            Contents(
                movements = database.backupDao().movements(),
                workouts = database.backupDao().workouts(),
                workoutMovements = database.backupDao().workoutMovements(),
                sets = database.backupDao().sets(),
                bodyWeights = database.backupDao().bodyWeights(),
                settings = settings.snapshot(),
            )
        }

    private suspend fun wipe() {
        database.withTransaction {
            database.backupDao().deleteSets()
            database.backupDao().deleteWorkoutMovements()
            database.backupDao().deleteWorkouts()
            database.backupDao().deleteBodyWeights()
            database.backupDao().deleteMovements()
        }
    }

    /** Exports through the real codec, wipes the tables, restores, and compares every row and setting. */
    private suspend fun assertRoundTripsExactly() {
        val before = contents()
        val decoded = decodeBackup(encodeBackup(repository.export()))
        wipe()
        repository.restore(decoded)
        assertEquals(before, contents())
    }

    private fun realSizeImport(): StrengthLogFile.Workouts {
        val text =
            checkNotNull(javaClass.getResource("/strengthlog/$REAL_SIZE_FIXTURE"))
                .readText()
        return readStrengthLog(text.reader()) as StrengthLogFile.Workouts
    }

    private fun versionOneBackupFixture(): String =
        checkNotNull(javaClass.getResource("/backup/$V1_BACKUP_FIXTURE")).readText()

    private fun editFirstItem(
        json: String,
        arrayKey: String,
        editItem: (MutableMap<String, JsonElement>) -> Unit,
    ): String {
        val root = Json.parseToJsonElement(json).jsonObject.toMutableMap()
        val items = root.getValue(arrayKey).jsonArray.toMutableList()
        val first = items.first().jsonObject.toMutableMap()
        editItem(first)
        items[0] = JsonObject(first)
        root[arrayKey] = JsonArray(items)
        return Json.encodeToString(JsonElement.serializer(), JsonObject(root))
    }

    private data class Contents(
        val movements: List<Movement>,
        val workouts: List<Workout>,
        val workoutMovements: List<WorkoutMovement>,
        val sets: List<SetEntry>,
        val bodyWeights: List<BodyWeight>,
        val settings: SettingsSnapshot,
    )
}

private fun BackupMovement.toTestMovement() =
    Movement(
        id = id,
        name = name,
        kind = kind,
        distanceScale = distanceScale,
        builtinId = builtinId,
        isCustom = isCustom,
    )
