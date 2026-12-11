package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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

private const val DATABASE_FILE = "movement-rename-test.db"
private val NOW = Instant.parse("2026-12-10T18:00:00Z")
private const val AB_ROLLER = "Ab Roller"

/** Only movements the user created can be renamed, and never onto another movement's name (D-036). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MovementRenameTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(DATABASE_FILE)
        database =
            Room
                .databaseBuilder(context, AppDatabase::class.java, DATABASE_FILE)
                .allowMainThreadQueries()
                .build()
        repository =
            WorkoutRepository(database, Clock.fixed(NOW, ZoneOffset.UTC), PendingRestores()) {
                readBundledMovements(context.assets)
            }
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(DATABASE_FILE)
    }

    @Test
    fun customMovementTakesTheNormalizedName() =
        runTest {
            val id = requireNotNull(repository.createMovement("Sled Drag", MovementKind.DISTANCE))

            val result = repository.renameMovement(id, "  Backyard   Sled ")

            assertEquals(RenameResult.RENAMED, result)
            assertEquals("Backyard Sled", repository.movement(id).first()?.name)
        }

    @Test
    fun anotherMovementsNameIsRefused() =
        runTest {
            val id = requireNotNull(repository.createMovement("Sled Drag", MovementKind.DISTANCE))

            val result = repository.renameMovement(id, "ab  ROLLER")

            assertEquals(RenameResult.DUPLICATE, result)
            assertEquals("Sled Drag", repository.movement(id).first()?.name)
        }

    @Test
    fun changingOnlyTheCaseOfItsOwnNameIsAllowed() =
        runTest {
            val id = requireNotNull(repository.createMovement("sled drag", MovementKind.DISTANCE))

            assertEquals(RenameResult.RENAMED, repository.renameMovement(id, "Sled Drag"))
            assertEquals("Sled Drag", repository.movement(id).first()?.name)
        }

    @Test
    fun builtInMovementKeepsItsName() =
        runTest {
            val rollerId =
                repository.movements
                    .first()
                    .single { it.movement.name == AB_ROLLER }
                    .movement.id

            assertEquals(RenameResult.NOT_RENAMED, repository.renameMovement(rollerId, "Wheel Rollout"))
            assertEquals(AB_ROLLER, repository.movement(rollerId).first()?.name)
        }
}
