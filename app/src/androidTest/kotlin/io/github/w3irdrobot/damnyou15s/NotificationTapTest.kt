package io.github.w3irdrobot.damnyou15s

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.w3irdrobot.damnyou15s.notify.WorkoutNotification
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentHashMap

/** Every MainActivity that exists right now, with the lifecycle stage it is in. */
private class MainActivities : ActivityLifecycleCallback {
    val stages = ConcurrentHashMap<Activity, Stage>()

    override fun onActivityLifecycleChanged(
        activity: Activity,
        stage: Stage,
    ) {
        if (activity !is MainActivity) return
        if (stage == Stage.DESTROYED) {
            stages.remove(activity)
        } else {
            stages[activity] = stage
        }
    }

    fun allIn(stage: Stage): Boolean = stages.isNotEmpty() && stages.values.all { it == stage }

    fun launcherIntentResumed(): Boolean =
        stages.any { (activity, stage) ->
            stage == Stage.RESUMED && activity.intent.hasCategory(Intent.CATEGORY_LAUNCHER)
        }
}

/** Tapping the ongoing notification opens the workout once, and only once. */
@RunWith(AndroidJUnit4::class)
class NotificationTapTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun notificationTap(): Intent =
        Intent(context, MainActivity::class.java).putExtra(WorkoutNotification.EXTRA_OPEN_WORKOUT, true)

    private fun startWorkoutInTheDatabase() {
        val app = ApplicationProvider.getApplicationContext<DamnYouApplication>()
        runBlocking { app.container.workoutRepository.startWorkout() }
    }

    @Test
    fun recreatingTheActivityDoesNotReplayTheTap() {
        startWorkoutInTheDatabase()
        ActivityScenario.launch<MainActivity>(notificationTap()).use { scenario ->
            compose.waitForText("Stop")
            pressBack()
            compose.waitForText("Back to workout")

            scenario.recreate()
            compose.waitForIdle()

            compose.onNodeWithText("Back to workout").assertExists()
        }
    }

    @Test
    fun theLauncherIconBringsForwardATaskTheTapStarted() {
        startWorkoutInTheDatabase()
        val activities = MainActivities()
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        monitor.addLifecycleCallback(activities)
        try {
            // As after a reboot: no task yet, so the tap's intent becomes the task's root.
            val newTask = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            context.startActivity(notificationTap().addFlags(newTask))
            compose.waitForText("Stop")
            instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            compose.waitUntil(WAIT_MILLIS) { activities.allIn(Stage.STOPPED) }

            val launcherIcon =
                requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(launcherIcon)
            compose.waitUntil(WAIT_MILLIS) { activities.launcherIntentResumed() }

            assertEquals(1, activities.stages.size)
        } finally {
            monitor.removeLifecycleCallback(activities)
            instrumentation.runOnMainSync { activities.stages.keys.forEach { it.finish() } }
        }
    }
}
