package io.github.w3irdrobot.damnyou15s.notify

import android.app.Notification
import android.app.NotificationManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.MainActivity
import io.github.w3irdrobot.damnyou15s.data.AppDatabase
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.data.readBundledMovements
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private const val DATABASE_NAME = "notification-test.db"
private val START = Instant.parse("2026-12-01T17:32:00Z")

/** Each read advances ten seconds, so sets come out in a known order. */
private class TickingClock : Clock() {
    private var now = START

    override fun instant(): Instant = now.also { now = now.plusSeconds(10) }

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this
}

/** Notification content, driven by sets in a real Room database (as the app loads it). */
@RunWith(RobolectricTestRunner::class)
class WorkoutNotificationTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(DATABASE_NAME)
        database =
            Room
                .databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME)
                .allowMainThreadQueries()
                .build()
        repository = WorkoutRepository(database, TickingClock()) { readBundledMovements(context.assets) }
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(DATABASE_NAME)
    }

    /** Adds a custom weight-and-reps movement, so the names match the frame's copy. */
    private suspend fun addMovement(
        workoutId: Long,
        name: String,
    ): Long = repository.createMovement(workoutId, name, MovementKind.WEIGHT_REPS)!!

    private fun storedWorkout(workoutId: Long) =
        runBlocking {
            repository.workout(workoutId).first()!!
        }

    @Test
    fun `a fresh workout says no movements yet`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val content = notificationContent(storedWorkout(workoutId), START.plusSeconds(7))
            assertEquals("Workout 0:07", content.title)
            assertEquals("No movements yet", content.text)
        }

    @Test
    fun `shows the clock and the set count of the only movement`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val movement = addMovement(workoutId, "Bench Press")
            repeat(3) { repository.logSet(movement, SetValues.WeightReps(weightGrams = 102_058, reps = 5)) }
            val content = notificationContent(storedWorkout(workoutId), START.plusSeconds(7 * 60 + 42))
            assertEquals("Workout 7:42", content.title)
            assertEquals("Bench Press, 3 sets", content.text)
        }

    @Test
    fun `counts hours once they pass`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val content = notificationContent(storedWorkout(workoutId), START.plusSeconds(3_784))
            assertEquals("Workout 1:03:04", content.title)
        }

    @Test
    fun `a workout with one set says 1 set`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val movement = addMovement(workoutId, "Bench Press")
            repository.logSet(movement, SetValues.WeightReps(weightGrams = 102_058, reps = 5))
            val content = notificationContent(storedWorkout(workoutId), START.plusSeconds(60))
            assertEquals("Bench Press, 1 set", content.text)
        }

    @Test
    fun `the text tracks the movement with the newest set, not the last added`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val squat = addMovement(workoutId, "Back Squat")
            val bench = addMovement(workoutId, "Bench Press")
            // Log squat, then bench, then back to the squat: the notification
            // must follow the logged work, not the insertion order.
            repository.logSet(squat, SetValues.WeightReps(weightGrams = 140_000, reps = 5))
            repository.logSet(bench, SetValues.WeightReps(weightGrams = 102_058, reps = 5))
            repository.logSet(squat, SetValues.WeightReps(weightGrams = 140_000, reps = 5))
            assertEquals(
                "Back Squat, 2 sets",
                notificationContent(storedWorkout(workoutId), START).text,
            )
            repository.logSet(bench, SetValues.WeightReps(weightGrams = 102_058, reps = 5))
            assertEquals(
                "Bench Press, 2 sets",
                notificationContent(storedWorkout(workoutId), START).text,
            )
        }

    @Test
    fun `with no sets yet it shows the most recent movement and zero sets`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            addMovement(workoutId, "Back Squat")
            addMovement(workoutId, "Bench Press")
            assertEquals(
                "Bench Press, 0 sets",
                notificationContent(storedWorkout(workoutId), START).text,
            )
        }

    @Test
    fun `rest counts down with both clocks and the three actions`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val movement = addMovement(workoutId, "Bench Press")
            repeat(3) { repository.logSet(movement, SetValues.WeightReps(weightGrams = 102_058, reps = 5)) }
            val now = START.plusSeconds(18)
            val rest =
                RestTimerState(
                    workoutId = workoutId,
                    endsAt = now.plusSeconds(102),
                    durationSeconds = 120,
                    phase = RestPhase.RUNNING,
                )

            val content = notificationContent(storedWorkout(workoutId), rest, now)

            assertEquals("Rest 1:42", content.title)
            assertEquals("Workout 0:18 · Bench Press, 3 sets", content.text)
            assertEquals(workoutId, content.restWorkoutId)
        }

    @Test
    fun `rest over keeps both clocks and drops the actions`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val movement = addMovement(workoutId, "Bench Press")
            repository.logSet(movement, SetValues.WeightReps(weightGrams = 102_058, reps = 5))
            val now = START.plusSeconds(138)
            val rest =
                RestTimerState(
                    workoutId = workoutId,
                    endsAt = now.minusSeconds(18),
                    durationSeconds = 120,
                    phase = RestPhase.OVER,
                )

            val content = notificationContent(storedWorkout(workoutId), rest, now)

            assertEquals("Rest over", content.title)
            assertEquals("Workout 2:18 · Bench Press, 1 set", content.text)
            assertEquals(null, content.restWorkoutId)
        }

    @Test
    fun `rest from an earlier workout is ignored`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val now = START.plusSeconds(10)
            val stale =
                RestTimerState(
                    workoutId = workoutId + 1,
                    endsAt = now.plusSeconds(30),
                    durationSeconds = 120,
                    phase = RestPhase.RUNNING,
                )

            val content = notificationContent(storedWorkout(workoutId), stale, now)

            assertEquals("Workout 0:10", content.title)
            assertEquals("No movements yet", content.text)
            assertEquals(null, content.restWorkoutId)
        }

    @Test
    fun `a rest notification has the drawn action labels`() =
        runBlocking {
            val workoutId = repository.startWorkout()
            val now = START.plusSeconds(18)
            val content =
                notificationContent(
                    storedWorkout(workoutId),
                    RestTimerState(
                        workoutId = workoutId,
                        endsAt = now.plusSeconds(102),
                        durationSeconds = 120,
                        phase = RestPhase.RUNNING,
                    ),
                    now,
                )

            val notification = WorkoutNotification.build(context, content)

            assertEquals(
                listOf("−30 s", "+30 s", "Skip"),
                notification.actions.map { it.title.toString() },
            )
        }

    @Test
    fun `the tap intent opens MainActivity with the open-workout extra`() {
        val notification =
            WorkoutNotification.build(
                context,
                WorkoutNotification.NotificationContent("Workout 0:07", "No movements yet"),
            )

        assertNotEquals(0, notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertEquals(
            "Workout 0:07",
            notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        )
        assertEquals(
            "No movements yet",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        )

        val tap = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, tap.component?.className)
        assertTrue(tap.getBooleanExtra(WorkoutNotification.EXTRA_OPEN_WORKOUT, false))
    }

    @Test
    fun `rest over alert channel is high importance and silent`() {
        WorkoutNotification.ensureChannels(context)

        val channel =
            context
                .getSystemService(NotificationManager::class.java)
                .getNotificationChannel(WorkoutNotification.REST_OVER_CHANNEL_ID)
        assertEquals("Rest timer", channel.name)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
        assertEquals(Notification.VISIBILITY_PUBLIC, channel.lockscreenVisibility)
    }

    @Test
    fun `rest over alert names the current movement or falls back when empty`() =
        runBlocking {
            val emptyWorkout = repository.startWorkout()
            val emptyContent = restOverContent(storedWorkout(emptyWorkout))
            assertEquals("Rest over", emptyContent.title)
            assertEquals("Time for your next set", emptyContent.text)

            val movement = addMovement(emptyWorkout, "Bench Press")
            repeat(3) { repository.logSet(movement, SetValues.WeightReps(weightGrams = 102_058, reps = 5)) }
            val activeContent = restOverContent(storedWorkout(emptyWorkout))
            assertEquals("Rest over", activeContent.title)
            assertEquals("Bench Press, 3 sets", activeContent.text)
        }

    @Test
    fun `rest over alert is dismissible and opens the active workout`() {
        val notification =
            WorkoutNotification.buildRestOver(
                context,
                WorkoutNotification.NotificationContent("Rest over", "Bench Press, 3 sets"),
            )

        assertEquals(WorkoutNotification.REST_OVER_CHANNEL_ID, notification.channelId)
        assertEquals(0, notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertNotEquals(0, notification.flags and Notification.FLAG_AUTO_CANCEL)
        assertEquals(Notification.CATEGORY_ALARM, notification.category)
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertEquals("Rest over", notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Bench Press, 3 sets", notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())

        val tap = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, tap.component?.className)
        assertTrue(tap.getBooleanExtra(WorkoutNotification.EXTRA_OPEN_WORKOUT, false))
    }
}
