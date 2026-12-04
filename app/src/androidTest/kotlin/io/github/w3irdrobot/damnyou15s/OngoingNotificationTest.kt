package io.github.w3irdrobot.damnyou15s

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.service.notification.StatusBarNotification
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.w3irdrobot.damnyou15s.notify.ACTION_REST_PLUS_30
import io.github.w3irdrobot.damnyou15s.notify.EXTRA_WORKOUT_ID
import io.github.w3irdrobot.damnyou15s.notify.WorkoutNotification
import io.github.w3irdrobot.damnyou15s.notify.WorkoutService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val EXTRA_START_REQUESTS = 3

// Long enough for the service to see a finished workout while the main thread
// is held, so the start Android accepted meanwhile arrives afterwards.
private const val SERVICE_REACTION_MILLIS = 1_500L

/** The ongoing notification follows the workout, however many times the service is asked to start. */
@RunWith(AndroidJUnit4::class)
class OngoingNotificationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container.workoutRepository

    private fun workoutNotification(): StatusBarNotification? =
        context
            .getSystemService(NotificationManager::class.java)
            .activeNotifications
            .singleOrNull { it.id == WorkoutNotification.NOTIFICATION_ID }

    private fun notificationText(): String? =
        workoutNotification()
            ?.notification
            ?.extras
            ?.getCharSequence(Notification.EXTRA_TEXT)
            ?.toString()

    @Test
    fun extraStartRequestsKeepTheWorkoutTextAndStopStillRemovesIt() {
        grantNotificationPermission()
        compose.startWorkout()
        compose.waitUntil(WAIT_MILLIS) { notificationText() == "No movements yet" }

        // As when the app and the boot receiver both ask for the same workout.
        repeat(EXTRA_START_REQUESTS) { WorkoutService.requestStart(context) }
        instrumentation.waitForIdleSync()

        assertEquals("No movements yet", notificationText())

        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitUntil(WAIT_MILLIS) { workoutNotification() == null }
    }

    @Test
    fun anActionFromAnEndedWorkoutDoesNotKeepTheNextWorkoutsNotification() {
        compose.startWorkout()
        val endedWorkoutId = activeWorkoutId()
        finishWorkout()
        compose.waitUntil(WAIT_MILLIS) { workoutNotification() == null }
        compose.startWorkout()
        compose.waitUntil(WAIT_MILLIS) { notificationText() == "No movements yet" }

        // +30 s tapped on the ended workout's notification, delivered late.
        val staleAction =
            Intent(context, WorkoutService::class.java)
                .setAction(ACTION_REST_PLUS_30)
                .putExtra(EXTRA_WORKOUT_ID, endedWorkoutId)
        context.startForegroundService(staleAction)
        instrumentation.waitForIdleSync()
        finishWorkout()

        compose.waitUntil(WAIT_MILLIS) { workoutNotification() == null }
    }

    @Test
    fun aStartStillOnItsWayWhenTheWorkoutEndsDoesNotLeaveANotification() {
        compose.startWorkout()
        compose.waitUntil(WAIT_MILLIS) { notificationText() == "No movements yet" }
        val workoutId = activeWorkoutId()

        instrumentation.runOnMainSync {
            // Android accepts this start now but can deliver it only once the
            // main thread is free, after the service has seen the workout end.
            WorkoutService.requestStart(context)
            runBlocking { repository.finishWorkout(workoutId) }
            Thread.sleep(SERVICE_REACTION_MILLIS)
        }

        compose.waitUntil(WAIT_MILLIS) { workoutNotification() == null }
    }

    private fun activeWorkoutId(): Long = requireNotNull(runBlocking { repository.activeWorkout.first() }).id

    private fun finishWorkout() {
        compose.onNodeWithText("Stop").performClick()
        compose.waitForText("Finish")
        compose.onNodeWithText("Finish").performClick()
        compose.waitForText("Done")
        compose.onNodeWithText("Done").performClick()
        compose.waitForText("Start workout")
    }
}
