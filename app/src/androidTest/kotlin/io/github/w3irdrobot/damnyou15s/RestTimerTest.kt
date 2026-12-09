package io.github.w3irdrobot.damnyou15s

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.notify.WorkoutNotification
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

private const val SCREEN_OFF_WAIT_MILLIS = 7_000L

/** The rest bar, its notification actions, and the alarm that ends it. */
@RunWith(AndroidJUnit4::class)
class RestTimerTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<DamnYouApplication>().container

    @Before
    fun wakeTheDevice() {
        shell("input keyevent KEYCODE_WAKEUP")
    }

    @Test
    fun loggingASetStartsTheDefaultRestAndTheBarControlsWork() {
        setDefaultRestSeconds(120)
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")

        val beforeLog = Instant.now()
        compose.logSet(1)
        compose.waitForText("REST")

        val initial = waitForRest()
        assertEquals(120, initial.durationSeconds)
        val startedAt = initial.endsAt.minusSeconds(initial.durationSeconds.toLong())
        assertTrue("Rest started at $startedAt, before Log", !startedAt.isBefore(beforeLog))
        assertTrue("Rest started at $startedAt, in the future", !startedAt.isAfter(Instant.now()))
        val shownSeconds = compose.restBarSeconds()
        assertTrue("Rest bar showed $shownSeconds", shownSeconds in 1..120)
        compose.onNodeWithText("−30").assertIsDisplayed()
        compose.onNodeWithText("+30").assertIsDisplayed()
        compose.onNodeWithText("Skip").assertIsDisplayed()

        compose.onNodeWithText("−30").performClick()
        waitForRest { it?.endsAt == initial.endsAt.minusSeconds(30) }
        assertEquals(90, currentRest()?.durationSeconds)

        compose.onNodeWithText("+30").performClick()
        waitForRest { it?.endsAt == initial.endsAt }
        assertEquals(120, currentRest()?.durationSeconds)

        compose.onNodeWithText("Skip").performClick()
        waitForRest { it == null }
        compose.waitUntil(WAIT_MILLIS) { !hasRestBar() }
    }

    @Test
    fun theBarIsHiddenWhileTheKeypadIsOpenAndReturnsWhenItCloses() {
        setDefaultRestSeconds(120)
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        compose.waitForText("REST")

        compose.onNodeWithContentDescription("Weight").performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.isKeypadShowing() }
        compose.waitUntil(WAIT_MILLIS) { !hasRestBar() }

        pressBack()
        compose.waitUntil(WAIT_MILLIS) { !compose.isKeypadShowing() }
        compose.waitForText("REST")
    }

    @Test
    fun changingTheDefaultInSettingsAppliesToTheNextSet() {
        grantNotificationPermission()
        compose.waitForText("Start workout")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("REST TIMER")
        compose.onNodeWithText("Default rest").performClick()
        compose.waitForText("Save")
        compose.onNodeWithContentDescription("Time").assertTextEquals("2:00")

        compose.replaceText("Time", "300")
        compose.onNodeWithText("3:00").assertIsDisplayed()
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
        compose.waitUntil(WAIT_MILLIS) { storedDefaultRest() == 180 }
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
        compose.waitForText("3:00")
        closeKeypad()
        leaveSettingsForHome()
        compose.waitForText("Start workout")

        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        compose.waitForText("REST")

        assertEquals(180, currentRest()?.durationSeconds)
        assertTrue(compose.restBarSeconds() in 1..180)
    }

    @Test
    fun defaultRestAcceptsSixtySecondsAsOneMinute() {
        compose.waitForText("Start workout")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("REST TIMER")
        compose.onNodeWithText("Default rest").performClick()
        compose.waitForText("Save")

        compose.replaceText("Time", "60")
        compose.onNodeWithText("0:60").assertIsDisplayed()
        compose.clickWhenStill(compose.onNodeWithText("Save"), withTheKeypad = true)
        compose.waitUntil(WAIT_MILLIS) { storedDefaultRest() == 60 }
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
        compose.waitForText("1:00")
    }

    @Test
    fun reopeningAfterTheRestEndedShowsNoStaleCountdown() {
        setDefaultRestSeconds(1)
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)

        closeKeypad()
        pressBack()
        compose.waitForText("Back to workout")
        Thread.sleep(2_000)
        compose.onNodeWithText("Back to workout").performClick()
        compose.waitForText("Log set 2")

        compose.waitUntil(WAIT_MILLIS) { !hasRestBar() }
        assertEquals(RestPhase.OVER, currentRest()?.phase)
        compose.waitUntil(WAIT_MILLIS) { notificationTitle() == "Rest over" }
        compose.waitUntil(WAIT_MILLIS) { restOverAlertTitle() == "Rest over" }
    }

    @Test
    fun loggingAnotherSetDuringRestRestartsIt() {
        setDefaultRestSeconds(120)
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        val first = waitForRest()

        compose.logSet(2)
        val second = waitForRest()

        assertEquals(120, second.durationSeconds)
        assertTrue(second.endsAt.isAfter(first.endsAt))
        assertTrue(compose.restBarSeconds() in 1..120)
    }

    @Test
    fun notificationActionsAdjustAndSkipTheSameRest() {
        setDefaultRestSeconds(120)
        compose.startWorkoutWithOneSet()
        compose.waitUntil(WAIT_MILLIS) { notificationTitle()?.startsWith("Rest ") == true }
        val initial = waitForRest()

        notificationAction("+30 s").actionIntent.send()
        waitForRest { it?.endsAt == initial.endsAt.plusSeconds(30) }
        assertEquals(150, currentRest()?.durationSeconds)

        notificationAction("−30 s").actionIntent.send()
        waitForRest { it?.endsAt == initial.endsAt }

        notificationAction("Skip").actionIntent.send()
        waitForRest { it == null }
        compose.waitUntil(WAIT_MILLIS) { notificationTitle()?.startsWith("Workout ") == true }
    }

    @Test
    fun theRestEndsWhileTheScreenIsOff() {
        setDefaultRestSeconds(4)
        compose.startWorkout()
        compose.addMovement(BENCH_PRESS)
        compose.typeSet(weight = "225", reps = "5")
        compose.logSet(1)
        waitForRest()

        shell("input keyevent KEYCODE_SLEEP")
        try {
            Thread.sleep(SCREEN_OFF_WAIT_MILLIS)
            assertEquals("Rest over", notificationTitle())
            assertEquals("Rest over", restOverAlertTitle())
        } finally {
            shell("input keyevent KEYCODE_WAKEUP")
        }
    }

    @Test
    fun exactAlarmAccessIsAvailableToTheApp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            assertTrue(alarms.canScheduleExactAlarms())
        }
    }

    private fun closeKeypad() {
        if (compose.isKeypadShowing()) {
            pressBack()
            compose.waitUntil(WAIT_MILLIS) { !compose.isKeypadShowing() }
        }
    }

    /**
     * The system Back can be swallowed while the sheet is still closing, so
     * wait until the sheet is gone and Settings is the settled screen in
     * front, then leave through the screen's own back control.
     */
    private fun leaveSettingsForHome() {
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() && isOnSettings()
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntil(WAIT_MILLIS) { isOnHome() }
        check(isOnHome()) { "Settings' back control did not return Home" }
    }

    private fun isOnHome(): Boolean = hasTextOnScreen("Start workout") || hasTextOnScreen("Back to workout")

    private fun isOnSettings(): Boolean = hasTextOnScreen("REST TIMER")

    private fun hasTextOnScreen(text: String): Boolean =
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun setDefaultRestSeconds(seconds: Int) {
        runBlocking { container.unitSettings.setDefaultRestSeconds(seconds) }
    }

    private fun storedDefaultRest(): Int = runBlocking { container.unitSettings.defaultRestSeconds.first() }

    private fun currentRest(): RestTimerState? = runBlocking { container.restTimerStore.state.first() }

    private fun waitForRest(): RestTimerState {
        compose.waitUntil(WAIT_MILLIS) { currentRest() != null }
        return requireNotNull(currentRest())
    }

    private fun waitForRest(condition: (RestTimerState?) -> Boolean) {
        compose.waitUntil(WAIT_MILLIS) { condition(currentRest()) }
    }

    private fun hasRestBar(): Boolean = compose.onAllNodes(hasText("REST")).fetchSemanticsNodes().isNotEmpty()

    private fun AppRule.restBarSeconds(): Int {
        val text =
            onNodeWithContentDescription("Rest remaining")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("") { it.text }
        val parts = text.split(":").map { it.toInt() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            else -> parts[0] * 3_600 + parts[1] * 60 + parts[2]
        }
    }

    private fun notification(): Notification? =
        context
            .getSystemService(NotificationManager::class.java)
            .activeNotifications
            .singleOrNull { it.id == WorkoutNotification.NOTIFICATION_ID }
            ?.notification

    private fun notificationTitle(): String? =
        notification()
            ?.extras
            ?.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()

    private fun restOverAlert(): Notification? =
        context
            .getSystemService(NotificationManager::class.java)
            .activeNotifications
            .singleOrNull { it.id == WorkoutNotification.REST_OVER_NOTIFICATION_ID }
            ?.notification

    private fun restOverAlertTitle(): String? =
        restOverAlert()
            ?.extras
            ?.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()

    private fun notificationAction(label: String): Notification.Action {
        val action = notification()?.actions?.firstOrNull { it.title.toString() == label }
        return requireNotNull(action) { "notification action $label not found" }
    }

    private fun shell(command: String) {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }
}
