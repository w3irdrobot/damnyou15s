package io.github.w3irdrobot.damnyou15s

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.StatusBarNotification
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.w3irdrobot.damnyou15s.notify.WorkoutNotification
import io.github.w3irdrobot.damnyou15s.notify.WorkoutService
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val EXTRA_START_REQUESTS = 3

/** The ongoing notification follows the workout, however many times the service is asked to start. */
@RunWith(AndroidJUnit4::class)
class OngoingNotificationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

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
}
