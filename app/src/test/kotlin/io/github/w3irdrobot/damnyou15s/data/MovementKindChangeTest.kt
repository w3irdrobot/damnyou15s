package io.github.w3irdrobot.damnyou15s.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

private const val DATABASE_FILE = "movement-kind-test.db"
private val NOW = Instant.parse("2026-12-01T23:32:00Z")
private const val AB_ROLLER = "Ab Roller"
private const val GRAMS_135_LB = 61_235

/**
 * A movement's kind changes only before its first set is logged (D-003's
 * escape hatch): the kind decides what a set's fields mean, so once one is
 * logged it is fixed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MovementKindChangeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var pendingRestores: PendingRestores
    private lateinit var repository: WorkoutRepository
    private lateinit var settingsFile: File

    @Before
    fun openDatabase() {
        context.deleteDatabase(DATABASE_FILE)
        database =
            Room
                .databaseBuilder(context, AppDatabase::class.java, DATABASE_FILE)
                .allowMainThreadQueries()
                .build()
        pendingRestores = PendingRestores()
        repository =
            WorkoutRepository(database, Clock.fixed(NOW, ZoneOffset.UTC), pendingRestores) {
                readBundledMovements(context.assets)
            }
        settingsFile = File.createTempFile("settings", ".preferences_pb")
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(DATABASE_FILE)
        settingsFile.delete()
    }

    @Test
    fun kindChangesWhileNoSetIsLogged() =
        runTest {
            val rollerId = seededId(AB_ROLLER)

            val changed = repository.setMovementKind(rollerId, MovementKind.TIME)

            assertTrue(changed)
            val movement = repository.movement(rollerId).first()
            assertEquals(MovementKind.TIME, movement?.kind)
            assertEquals(null, movement?.distanceScale)
        }

    @Test
    fun comingBackToDistanceStartsFromTheLongScale() =
        runTest {
            val rollerId = seededId(AB_ROLLER)
            repository.setMovementKind(rollerId, MovementKind.DISTANCE)
            repository.setDistanceScale(rollerId, DistanceScale.SHORT)

            repository.setMovementKind(rollerId, MovementKind.TIME)
            val back = repository.setMovementKind(rollerId, MovementKind.DISTANCE)

            assertTrue(back)
            val movement = repository.movement(rollerId).first()
            // A kind that is not distance carries no scale, and coming back to
            // distance starts from the long scale, the one a new movement gets.
            assertEquals(MovementKind.DISTANCE, movement?.kind)
            assertEquals(DistanceScale.LONG, movement?.distanceScale)
        }

    @Test
    fun kindStaysOnceASetIsLogged() =
        runTest {
            val rollerId = seededId(AB_ROLLER)
            val workoutId = repository.startWorkout()
            val roller = repository.addMovement(workoutId, rollerId)
            repository.logSet(roller, SetValues.WeightReps(GRAMS_135_LB, reps = 10))

            val changed = repository.setMovementKind(rollerId, MovementKind.TIME)

            assertFalse(changed)
            assertEquals(MovementKind.WEIGHT_REPS, repository.movement(rollerId).first()?.kind)
        }

    @Test
    fun kindStaysWhileAnUndoCouldBringTheMovementsSetsBack() =
        runTest {
            val rollerId = seededId(AB_ROLLER)

            // A pending Undo covers the movement, so it counts as having sets.
            val registration = pendingRestores.cover(listOf(rollerId))
            assertFalse(repository.setMovementKind(rollerId, MovementKind.TIME))

            // The offer ended; the escape hatch is open again.
            registration.release()
            assertTrue(repository.setMovementKind(rollerId, MovementKind.TIME))
        }

    @Test
    fun aMovementThatIsGoneChangesNothing() =
        runTest {
            val changed = repository.setMovementKind(movementId = 999, kind = MovementKind.TIME)

            assertFalse(changed)
        }

    private suspend fun seededId(name: String): Long =
        repository.movements
            .first()
            .single { it.movement.name == name }
            .movement.id
}
