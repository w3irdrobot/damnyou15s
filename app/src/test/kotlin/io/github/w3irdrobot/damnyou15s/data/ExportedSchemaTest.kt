package io.github.w3irdrobot.damnyou15s.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks the checked-in schema JSON against the design's data model (D-027, D-037). */
class ExportedSchemaTest {
    // Unit tests run with the app module as the working directory.
    private val schemaFile = File("schemas/io.github.w3irdrobot.damnyou15s.data.AppDatabase/2.json")

    private val designedColumns =
        mapOf(
            "Movement" to listOf("id", "name", "kind", "distanceScale", "builtinId", "isCustom"),
            "Workout" to listOf("id", "startedAt", "endedAt", "note"),
            "WorkoutMovement" to listOf("id", "workoutId", "movementId", "position", "note", "supersetGroup"),
            "SetEntry" to
                listOf(
                    "id",
                    "workoutMovementId",
                    "position",
                    "loggedAt",
                    "weightGrams",
                    "reps",
                    "distanceMm",
                    "durationSeconds",
                    "type",
                ),
            "BodyWeight" to listOf("id", "measuredAt", "weightGrams"),
        )

    private val database: JsonObject by lazy {
        val schema = Json.parseToJsonElement(schemaFile.readText()).jsonObject
        schema.getValue("database").jsonObject
    }

    @Test
    fun schemaIsVersionTwo() {
        assertEquals(2, database.getValue("version").jsonPrimitive.int)
    }

    @Test
    fun schemaHasExactlyTheDesignedTablesAndColumns() {
        val exportedColumns =
            database.getValue("entities").jsonArray.associate { entity ->
                val table =
                    entity.jsonObject
                        .getValue("tableName")
                        .jsonPrimitive.content
                val columns =
                    entity.jsonObject.getValue("fields").jsonArray.map {
                        it.jsonObject
                            .getValue("columnName")
                            .jsonPrimitive.content
                    }
                table to columns
            }

        assertEquals(designedColumns, exportedColumns)
    }

    @Test
    fun setTypeDefaultsToNormalAndSupersetGroupIsNullable() {
        val setType = field("SetEntry", "type")
        assertEquals("TEXT", setType.getValue("affinity").jsonPrimitive.content)
        assertTrue(setType["notNull"]?.jsonPrimitive?.booleanOrNull == true)
        assertEquals("'NORMAL'", setType["defaultValue"]?.jsonPrimitive?.contentOrNull)

        val supersetGroup = field("WorkoutMovement", "supersetGroup")
        assertEquals("INTEGER", supersetGroup.getValue("affinity").jsonPrimitive.content)
        assertNull(supersetGroup["notNull"])
    }

    private fun field(
        tableName: String,
        columnName: String,
    ): JsonObject {
        val entity =
            database
                .getValue("entities")
                .jsonArray
                .map { it.jsonObject }
                .single { it.getValue("tableName").jsonPrimitive.content == tableName }
        return entity
            .getValue("fields")
            .jsonArray
            .map { it.jsonObject }
            .single { it.getValue("columnName").jsonPrimitive.content == columnName }
    }
}
