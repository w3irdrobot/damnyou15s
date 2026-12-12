package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

private val FINISHED_WORKOUT_START = Instant.parse("2026-12-01T10:00:00Z")
private val FINISHED_WORKOUT_END = Instant.parse("2026-12-01T11:00:00Z")
private val ACTIVE_WORKOUT_START = Instant.parse("2026-12-05T09:00:00Z")
private val FULL_SET_LOGGED_AT = Instant.parse("2026-12-01T10:15:00Z")
private val BLANK_SET_LOGGED_AT = Instant.parse("2026-12-05T09:10:00Z")
private val BODY_WEIGHT_MEASURED_AT = Instant.parse("2026-12-01T08:00:00Z")

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MigrationTest {
    // Unit tests run with the app module as the working directory.
    private val schemaV1File = File("schemas/io.github.w3irdrobot.damnyou15s.data.AppDatabase/1.json")
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var database: AppDatabase? = null

    @Before
    fun cleanDatabase() {
        context.deleteDatabase(AppDatabase.FILE_NAME)
    }

    @After
    fun closeDatabase() {
        database?.close()
        database = null
        context.deleteDatabase(AppDatabase.FILE_NAME)
    }

    @Test
    fun migratingFromVersionOneKeepsEveryRowWithDefaultSetTypeAndNoSupersetGroup() =
        runTest {
            val expectedMovements =
                listOf(
                    Movement(
                        id = 1L,
                        name = "Barbell Bench Press - Medium Grip",
                        kind = MovementKind.WEIGHT_REPS,
                        distanceScale = null,
                        builtinId = "Barbell_Bench_Press_-_Medium_Grip",
                        isCustom = false,
                    ),
                    Movement(
                        id = 2L,
                        name = "Sled Push",
                        kind = MovementKind.DISTANCE,
                        distanceScale = DistanceScale.SHORT,
                        builtinId = null,
                        isCustom = true,
                    ),
                )
            val expectedWorkouts =
                listOf(
                    Workout(
                        id = 10L,
                        startedAt = FINISHED_WORKOUT_START,
                        endedAt = FINISHED_WORKOUT_END,
                        note = "Heavy day",
                    ),
                    Workout(
                        id = 11L,
                        startedAt = ACTIVE_WORKOUT_START,
                        endedAt = null,
                        note = null,
                    ),
                )
            val expectedWorkoutMovements =
                listOf(
                    WorkoutMovement(
                        id = 20L,
                        workoutId = 10L,
                        movementId = 1L,
                        position = 1,
                        note = "Paused on chest",
                        supersetGroup = null,
                    ),
                    WorkoutMovement(
                        id = 21L,
                        workoutId = 11L,
                        movementId = 2L,
                        position = 1,
                        note = null,
                        supersetGroup = null,
                    ),
                )
            val expectedSets =
                listOf(
                    SetEntry(
                        id = 30L,
                        workoutMovementId = 20L,
                        position = 1,
                        loggedAt = FULL_SET_LOGGED_AT,
                        weightGrams = 102_058,
                        reps = 5,
                        distanceMm = 12_192,
                        durationSeconds = 45,
                        type = SetType.NORMAL,
                    ),
                    SetEntry(
                        id = 31L,
                        workoutMovementId = 21L,
                        position = 1,
                        loggedAt = BLANK_SET_LOGGED_AT,
                        weightGrams = null,
                        reps = null,
                        distanceMm = null,
                        durationSeconds = null,
                        type = SetType.NORMAL,
                    ),
                )
            val expectedBodyWeights =
                listOf(
                    BodyWeight(
                        id = 40L,
                        measuredAt = BODY_WEIGHT_MEASURED_AT,
                        weightGrams = 81_647,
                    ),
                )

            createVersionOneDatabase { db ->
                for (movement in expectedMovements) {
                    db.insertOrThrow(
                        "Movement",
                        null,
                        ContentValues().apply {
                            put("id", movement.id)
                            put("name", movement.name)
                            put("kind", movement.kind.name)
                            put("distanceScale", movement.distanceScale?.name)
                            put("builtinId", movement.builtinId)
                            put("isCustom", if (movement.isCustom) 1 else 0)
                        },
                    )
                }
                for (workout in expectedWorkouts) {
                    db.insertOrThrow(
                        "Workout",
                        null,
                        ContentValues().apply {
                            put("id", workout.id)
                            put("startedAt", workout.startedAt.toEpochMilli())
                            put("endedAt", workout.endedAt?.toEpochMilli())
                            put("note", workout.note)
                        },
                    )
                }
                for (entry in expectedWorkoutMovements) {
                    db.insertOrThrow(
                        "WorkoutMovement",
                        null,
                        ContentValues().apply {
                            put("id", entry.id)
                            put("workoutId", entry.workoutId)
                            put("movementId", entry.movementId)
                            put("position", entry.position)
                            put("note", entry.note)
                        },
                    )
                }
                for (set in expectedSets) {
                    db.insertOrThrow(
                        "SetEntry",
                        null,
                        ContentValues().apply {
                            put("id", set.id)
                            put("workoutMovementId", set.workoutMovementId)
                            put("position", set.position)
                            put("loggedAt", set.loggedAt.toEpochMilli())
                            put("weightGrams", set.weightGrams)
                            put("reps", set.reps)
                            put("distanceMm", set.distanceMm)
                            put("durationSeconds", set.durationSeconds)
                        },
                    )
                }
                for (bodyWeight in expectedBodyWeights) {
                    db.insertOrThrow(
                        "BodyWeight",
                        null,
                        ContentValues().apply {
                            put("id", bodyWeight.id)
                            put("measuredAt", bodyWeight.measuredAt.toEpochMilli())
                            put("weightGrams", bodyWeight.weightGrams)
                        },
                    )
                }
            }

            // Opening through AppDatabase runs MIGRATION_1_2 and Room's own schema check.
            val migrated = AppDatabase.open(context).also { database = it }
            val dao = migrated.backupDao()

            assertEquals(expectedMovements, dao.movements())
            assertEquals(expectedWorkouts, dao.workouts())
            assertEquals(expectedWorkoutMovements, dao.workoutMovements())
            assertEquals(expectedSets, dao.sets())
            assertEquals(expectedBodyWeights, dao.bodyWeights())
            assertEquals(2, migrated.openHelper.readableDatabase.version)
        }

    @Test
    fun migratedDatabaseStoresDropSetsAndSupersetGroups() =
        runTest {
            createVersionOneDatabase(seed = {})

            val migrated = AppDatabase.open(context).also { database = it }
            val movementId =
                migrated.movementDao().insert(
                    Movement(name = "Curl", kind = MovementKind.WEIGHT_REPS, isCustom = true),
                )
            val workoutId =
                migrated.workoutDao().insertWorkout(
                    Workout(startedAt = FINISHED_WORKOUT_START, endedAt = FINISHED_WORKOUT_END),
                )
            val entryId =
                migrated.workoutDao().insertWorkoutMovement(
                    WorkoutMovement(
                        workoutId = workoutId,
                        movementId = movementId,
                        position = 1,
                        supersetGroup = 1,
                    ),
                )
            migrated.workoutDao().insertSets(
                listOf(
                    SetEntry(
                        workoutMovementId = entryId,
                        position = 1,
                        loggedAt = FULL_SET_LOGGED_AT,
                        weightGrams = 15_876,
                        reps = 10,
                        type = SetType.DROP,
                    ),
                ),
            )

            val savedEntry = migrated.backupDao().workoutMovements().single()
            val savedSet = migrated.backupDao().sets().single()
            assertEquals(1, savedEntry.supersetGroup)
            assertEquals(SetType.DROP, savedSet.type)
        }

    private fun createVersionOneDatabase(seed: (SQLiteDatabase) -> Unit) {
        val dbFile = context.getDatabasePath(AppDatabase.FILE_NAME)
        dbFile.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            sqlite.execSQL("PRAGMA foreign_keys = ON")
            sqlite.beginTransaction()
            try {
                for (statement in versionOneSchemaStatements()) {
                    sqlite.execSQL(statement)
                }
                sqlite.version = 1
                seed(sqlite)
                sqlite.setTransactionSuccessful()
            } finally {
                sqlite.endTransaction()
            }
        } finally {
            sqlite.close()
        }
    }

    private fun versionOneSchemaStatements(): List<String> {
        val schema = Json.parseToJsonElement(schemaV1File.readText()).jsonObject
        val dbObject = schema.getValue("database").jsonObject
        val statements = mutableListOf<String>()
        for (entityElement in dbObject.getValue("entities").jsonArray) {
            val entity = entityElement.jsonObject
            val tableName = entity.getValue("tableName").jsonPrimitive.content
            val createTable = entity.getValue("createSql").jsonPrimitive.content
            statements += createTable.replace("\${TABLE_NAME}", tableName)
            val indices = entity["indices"]?.jsonArray.orEmpty()
            for (indexElement in indices) {
                val index = indexElement.jsonObject
                val createIndex = index.getValue("createSql").jsonPrimitive.content
                statements += createIndex.replace("\${TABLE_NAME}", tableName)
            }
        }
        for (query in dbObject.getValue("setupQueries").jsonArray) {
            statements += query.jsonPrimitive.content
        }
        return statements
    }
}
