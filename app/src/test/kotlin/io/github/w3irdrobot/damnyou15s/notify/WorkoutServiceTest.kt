package io.github.w3irdrobot.damnyou15s.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import io.github.w3irdrobot.damnyou15s.DamnYouApplication
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import io.github.w3irdrobot.damnyou15s.data.HoldTimerState
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowBroadcastPendingResult
import org.robolectric.shadows.ShadowPowerManager
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

private const val AWAIT_MILLIS = 10_000L
private const val POLL_MILLIS = 20L

/**
 * The service against real Room and Android's rule for stopSelfResult (see
 * [ShadowStartIdService]): it stops once no workout is active, and never
 * before Android agrees, so a start Android is still holding keeps it in the
 * foreground.
 *
 * Each test gets a fresh app data directory from Robolectric, so the app's
 * database starts empty. Deleting it here would pull it out from under the
 * connection the app already opened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = DamnYouApplication::class, shadows = [ShadowStartIdService::class])
class WorkoutServiceTest {
    private val context = ApplicationProvider.getApplicationContext<DamnYouApplication>()
    private val repository
        get() = context.container.workoutRepository
    private val services = mutableListOf<RunningService>()

    @After
    fun destroyServices() {
        services.forEach { it.controller.destroy() }
    }

    @Test
    fun endingTheWorkoutStopsTheServiceAndRemovesTheNotification() {
        val workoutId = startWorkout()
        val service = createService()
        service.start(plainStart())
        await("the workout on the notification") { notificationText() == "No movements yet" }

        finishWorkout(workoutId)

        await("Android to accept the stop") { service.android.acceptedStop == 1 }
        assertFalse(notificationIsPosted())
    }

    @Test
    fun aStartWithNoActiveWorkoutStopsTheService() {
        val service = createService()
        service.start(plainStart())

        await("Android to accept the stop") { service.android.acceptedStop == 1 }
        assertFalse(notificationIsPosted())
    }

    // Carried from slice 004: an old workout's late stop must not take down
    // the start that belongs to the next workout.
    @Test
    fun aStopDeclinedForTheNextWorkoutsStartKeepsTheServiceInTheForeground() {
        val oldWorkoutId = startWorkout()
        runBlocking { repository.createMovement(oldWorkoutId, "Old Lift", MovementKind.WEIGHT_REPS) }
        val service = createService()
        service.start(plainStart())
        await("the old workout on the notification") { notificationText()?.startsWith("Old Lift") == true }

        // Android has accepted the next workout's start but not delivered it yet.
        val nextStart = service.android.acceptStart()
        finishWorkout(oldWorkoutId)
        await("the old workout's stop request") { service.android.askedToStop }

        assertNull("Android stopped the service the next start was headed for", service.android.acceptedStop)
        assertEquals("the old workout's end demoted the service", 0, service.android.foregroundRemovalCount)
        assertTrue("the old workout's end removed the notification", notificationIsPosted())

        startWorkout()
        service.deliver(plainStart(), nextStart)
        await("the next workout on the notification") { notificationText() == "No movements yet" }

        assertNull(service.android.acceptedStop)
        assertEquals(0, service.android.foregroundRemovalCount)
    }

    @Test
    fun aStartStillOnItsWayWhenTheWorkoutEndsStopsTheServiceOnArrival() {
        val workoutId = startWorkout()
        val service = createService()
        service.start(plainStart())
        await("the workout on the notification") { notificationText() == "No movements yet" }

        val pendingStart = service.android.acceptStart()
        finishWorkout(workoutId)
        await("the stop request") { service.android.askedToStop }
        assertEquals(
            "the service gave up the foreground before Android agreed to stop",
            0,
            service.android.foregroundRemovalCount,
        )

        service.deliver(plainStart(), pendingStart)

        await("Android to accept the stop") { service.android.acceptedStop == pendingStart }
        assertFalse(notificationIsPosted())
    }

    @Test
    fun anActionFromAnEndedWorkoutDoesNotKeepTheNextWorkoutsServiceRunning() {
        val endedWorkoutId = startWorkout()
        finishWorkout(endedWorkoutId)
        val currentWorkoutId = startWorkout()
        val service = createService()
        service.start(plainStart())
        await("the current workout on the notification") { notificationText() == "No movements yet" }

        // +30 s tapped on the ended workout's notification, delivered late.
        val staleActionStart = service.start(restAction(ACTION_REST_PLUS_30, endedWorkoutId))
        finishWorkout(currentWorkoutId)

        await("Android to accept the stop") { service.android.acceptedStop == staleActionStart }
        assertFalse(notificationIsPosted())
    }

    @Test
    fun anActionForAnEndedWorkoutStopsTheService() {
        val endedWorkoutId = startWorkout()
        finishWorkout(endedWorkoutId)
        val service = createService()

        service.start(restAction(ACTION_REST_SKIP, endedWorkoutId))

        await("Android to accept the stop") { service.android.acceptedStop == 1 }
        assertFalse(notificationIsPosted())
    }

    // Android crashes the app if a service started for the foreground stops
    // before its first startForeground, so the workout observer must not find
    // a start it can stop with while that start is still being promoted.
    @Test
    fun aWorkoutEndingWhileTheFirstStartPromotesStopsOnlyAfterThePromotion() {
        val workoutId = startWorkout()
        val service = createService()
        val stopCheckFailure = AtomicReference<Throwable>()
        // Counted down when the check returns, or when Android accepts the
        // stop it asked for. While no start is published the check must
        // return at once; one that finds a start id goes on to read the
        // database and stop, and can stall behind this held promotion.
        val stopCheckRan = CountDownLatch(1)
        service.android.afterStopAccepted = { stopCheckRan.countDown() }
        service.android.beforeFirstForeground = {
            finishWorkout(workoutId)
            // The check the workout observer makes when it sees the workout
            // end, run on a worker of its own while the promotion is held, so
            // the test never depends on the observer's timing.
            thread {
                try {
                    runBlocking { service.controller.get().stopIfNoWorkout() }
                } catch (failure: Throwable) {
                    stopCheckFailure.set(failure)
                } finally {
                    stopCheckRan.countDown()
                }
            }
            assertTrue(
                "the stop check did not return while the first promotion was held",
                stopCheckRan.await(AWAIT_MILLIS, TimeUnit.MILLISECONDS),
            )
            assertFalse(
                "Android saw the service stop before its first startForeground",
                service.android.stoppedBeforeForeground,
            )
        }

        service.start(plainStart())

        stopCheckFailure.get()?.let { throw AssertionError("the stop check failed", it) }
        assertFalse(
            "Android saw the service stop before its first startForeground",
            service.android.stoppedBeforeForeground,
        )
        await("Android to accept the stop") { service.android.acceptedStop == 1 }
        assertFalse(notificationIsPosted())
    }

    // Android lets the old service go as soon as it accepts the stop, so the
    // next workout's service can arm its alarm before the old one tidies up.
    @Test
    fun anOldWorkoutsLateTeardownLeavesTheNextWorkoutsRestAlarmArmed() {
        val oldWorkoutId = startWorkout()
        val oldService = createService()
        oldService.start(restAction(ACTION_START_REST, oldWorkoutId))
        val oldRestEnd = awaitRunningRestEnd(oldWorkoutId)
        await("the old workout's rest alarm") { alarmTriggerTimes() == listOf(oldRestEnd) }

        val stopAccepted = CountDownLatch(1)
        val resumeTeardown = CountDownLatch(1)
        val teardownResumedOnItsOwn = AtomicBoolean(false)
        oldService.android.afterStopAccepted = {
            stopAccepted.countDown()
            if (!resumeTeardown.await(AWAIT_MILLIS, TimeUnit.MILLISECONDS)) {
                teardownResumedOnItsOwn.set(true)
            }
        }
        finishWorkout(oldWorkoutId)
        assertTrue("Android never accepted the old stop", stopAccepted.await(AWAIT_MILLIS, TimeUnit.MILLISECONDS))

        val nextWorkoutId = startWorkout()
        val nextService = createService()
        nextService.start(restAction(ACTION_START_REST, nextWorkoutId))
        val nextRestEnd = awaitRunningRestEnd(nextWorkoutId)
        await("the next workout's rest alarm") { nextRestEnd in alarmTriggerTimes() }

        resumeTeardown.countDown()
        await("the old service to leave the foreground") { oldService.android.foregroundRemovalCount == 1 }

        assertFalse(
            "the old teardown timed out and resumed before the next workout's alarm was armed",
            teardownResumedOnItsOwn.get(),
        )
        assertEquals(listOf(nextRestEnd), alarmTriggerTimes())
    }

    @Test
    fun onlyTheCurrentRestsAlarmIsEverArmed() {
        val workoutId = startWorkout()
        val service = createService()

        service.start(restAction(ACTION_START_REST, workoutId))
        val firstEnd = awaitRunningRestEnd(workoutId)
        await("the first rest's alarm") { alarmTriggerTimes() == listOf(firstEnd) }

        service.start(restAction(ACTION_REST_PLUS_30, workoutId))
        val adjustedEnd = awaitRunningRestEnd(workoutId) { it != firstEnd }
        await("the adjusted rest's alarm alone") { alarmTriggerTimes() == listOf(adjustedEnd) }

        service.start(restAction(ACTION_START_REST, workoutId))
        val restartedEnd = awaitRunningRestEnd(workoutId) { it != adjustedEnd }
        await("the new rest's alarm alone") { alarmTriggerTimes() == listOf(restartedEnd) }

        service.start(restAction(ACTION_REST_SKIP, workoutId))
        // The alarm goes first and the rest after it, so wait for both.
        await("the skipped rest and its alarm to go") {
            alarmTriggerTimes().isEmpty() && runBlocking { restStore.state.first() } == null
        }

        val lastStart = service.start(restAction(ACTION_START_REST, workoutId))
        val lastEnd = awaitRunningRestEnd(workoutId)
        await("the last rest's alarm") { alarmTriggerTimes() == listOf(lastEnd) }

        finishWorkout(workoutId)
        await("Android to accept the stop") { service.android.acceptedStop == lastStart }
        await("the finished workout's alarm to go") { alarmTriggerTimes().isEmpty() }
    }

    // The process can die between a workout ending and its service clearing
    // that workout's rest; the next workout's service must still disarm it.
    @Test
    fun aRestLeftFromAnEarlierWorkoutHasItsAlarmCancelled() {
        val oldWorkoutId = startWorkout()
        val oldService = createService()
        oldService.start(restAction(ACTION_START_REST, oldWorkoutId))
        val oldRestEnd = awaitRunningRestEnd(oldWorkoutId)
        await("the old workout's rest alarm") { alarmTriggerTimes() == listOf(oldRestEnd) }
        services -= oldService
        oldService.controller.destroy()
        finishWorkout(oldWorkoutId)

        startWorkout()
        val nextService = createService()
        nextService.start(plainStart())

        await("the leftover rest to be cleared") { runningRestEnd(oldWorkoutId) == null }
        await("the leftover rest's alarm to go") { alarmTriggerTimes().isEmpty() }
    }

    // The process can die after +30 is stored and before the alarm follows
    // it: the next service must replace the old alarm, not arm a second one.
    @Test
    fun anAlarmLeftFromBeforeAnAdjustmentIsReplacedOnRestart() {
        val workoutId = startWorkout()
        val oldService = createService()
        oldService.start(restAction(ACTION_START_REST, workoutId))
        val oldEnd = awaitRunningRestEnd(workoutId)
        await("the rest's alarm") { alarmTriggerTimes() == listOf(oldEnd) }

        killProcess(oldService)
        val adjustedEnd = adjustStoredRestBy30Seconds(workoutId)
        assertEquals(listOf(oldEnd), alarmTriggerTimes())

        createService().start(plainStart())
        await("the adjusted rest's alarm") { adjustedEnd in alarmTriggerTimes() }
        assertEquals(listOf(adjustedEnd), alarmTriggerTimes())
    }

    // The same death, but the old alarm fires before anything restarts.
    @Test
    fun anAlarmLeftFromBeforeAnAdjustmentDoesNothingWhenItFires() {
        val workoutId = startWorkout()
        val oldService = createService()
        oldService.start(restAction(ACTION_START_REST, workoutId))
        val oldEnd = awaitRunningRestEnd(workoutId)
        await("the rest's alarm") { alarmTriggerTimes() == listOf(oldEnd) }

        killProcess(oldService)
        val adjustedEnd = adjustStoredRestBy30Seconds(workoutId)

        fire(scheduledAlarms().single())
        awaitReceiverFinished()
        assertNull("the stale alarm woke the service", shadowOf(context).nextStartedService)
        assertFalse("the stale alarm kept the phone awake", restAlarmWakeLock().isHeld)
        assertEquals(adjustedEnd, runningRestEnd(workoutId)?.toEpochMilli())
        assertFalse("the stale alarm changed the notification", notificationIsPosted())
        assertFalse("the stale alarm posted a rest-over alert", restOverAlertIsPosted())
        assertNull("the stale alarm vibrated", lastVibration())
    }

    // The process can die after Finish is stored and before the service
    // clears the rest and its alarm.
    @Test
    fun anAlarmLeftFromAFinishedWorkoutDoesNothingAndIsDisarmedOnRestart() {
        screenOff()
        runBlocking { context.container.unitSettings.setDefaultRestSeconds(1) }
        val workoutId = startWorkout()
        val oldService = createService()
        oldService.start(restAction(ACTION_START_REST, workoutId))
        val end = awaitRunningRestEnd(workoutId)
        await("the rest's alarm") { alarmTriggerTimes() == listOf(end) }

        killProcess(oldService)
        finishWorkout(workoutId)
        // Due, so only the finished workout can turn the alarm away.
        await("the rest's end") { System.currentTimeMillis() >= end }

        fire(scheduledAlarms().single())
        awaitReceiverFinished()
        assertNull("the stale alarm woke the service", shadowOf(context).nextStartedService)
        assertFalse("the stale alarm kept the phone awake", restAlarmWakeLock().isHeld)
        assertEquals(end, runningRestEnd(workoutId)?.toEpochMilli())
        assertFalse("the stale alarm changed the notification", notificationIsPosted())
        assertFalse("the stale alarm posted a rest-over alert", restOverAlertIsPosted())
        assertNull("the stale alarm vibrated", lastVibration())

        val restarted = createService()
        restarted.start(plainStart())
        await("the empty service to stop") { restarted.android.foregroundRemovalCount == 1 }
        assertNull(runBlocking { restStore.state.first() })
        assertEquals(emptyList<Long>(), alarmTriggerTimes())
    }

    // The alarm that is still current must ring even when the process that
    // set it is gone and the screen is off. Android keeps the phone awake only
    // while the receiver runs, so the receiver must not finish, or let go of
    // its own wake lock, before the service has vibrated and shown it.
    @Test
    fun theCurrentAlarmWakesTheServiceToEndTheRestAfterTheProcessDied() {
        screenOff()
        runBlocking { context.container.unitSettings.setDefaultRestSeconds(1) }
        val workoutId = startWorkout()
        val oldService = createService()
        oldService.start(restAction(ACTION_START_REST, workoutId))
        val end = awaitRunningRestEnd(workoutId)
        await("the rest's alarm") { alarmTriggerTimes() == listOf(end) }

        killProcess(oldService)
        await("the rest's end") { System.currentTimeMillis() >= end }
        fire(scheduledAlarms().single())

        await("the alarm to wake the service") { shadowOf(context).peekNextStartedService() != null }
        val wake = shadowOf(context).nextStartedService
        assertEquals(ACTION_REST_ALARM, wake.action)
        assertTrue("the alarm let the phone sleep before the service ran", restAlarmWakeLock().isHeld)

        // What the phone had done by the moment the receiver let it sleep.
        val atFinish = AtomicReference<Triple<Boolean, CharSequence?, CharSequence?>>()
        receiverResult().future.addListener({
            atFinish.set(Triple(lastVibration() != null, notificationTitle(), restOverAlertTitle()))
        }, Runnable::run)

        createService().start(wake)
        await("the receiver to finish") { atFinish.get() != null }
        val (vibrated, title, alertTitle) = atFinish.get()
        assertTrue("the receiver finished before the vibration", vibrated)
        assertEquals("the receiver finished before Rest over was shown", "Rest over", title)
        assertEquals("the receiver finished before the rest-over alert was posted", "Rest over", alertTitle)
        assertEquals(RestPhase.OVER, runBlocking { restStore.state.first() }?.phase)
        assertFalse("the alarm kept the phone awake after the rest ended", restAlarmWakeLock().isHeld)
    }

    // With the service still running and the screen off, nothing but the
    // alarm ends the rest, and the notification follows a moment later on
    // the service's own threads. The phone must stay awake through both.
    @Test
    fun theAlarmKeepsThePhoneAwakeUntilTheRunningServiceShowsRestOver() {
        screenOff()
        runBlocking { context.container.unitSettings.setDefaultRestSeconds(1) }
        val workoutId = startWorkout()
        val service = createService()
        service.start(restAction(ACTION_START_REST, workoutId))
        val end = awaitRunningRestEnd(workoutId)
        await("the rest's alarm") { alarmTriggerTimes() == listOf(end) }
        await("the running rest on the notification") { notificationTitle()?.startsWith("Rest ") == true }
        await("the rest's end") { System.currentTimeMillis() >= end }

        fire(scheduledAlarms().single())
        await("the alarm to wake the service") { shadowOf(context).peekNextStartedService() != null }
        val wake = shadowOf(context).nextStartedService
        val atFinish = AtomicReference<Triple<Boolean, CharSequence?, CharSequence?>>()
        receiverResult().future.addListener({
            atFinish.set(Triple(lastVibration() != null, notificationTitle(), restOverAlertTitle()))
        }, Runnable::run)

        service.start(wake)
        await("the receiver to finish") { atFinish.get() != null }
        val (vibrated, title, alertTitle) = atFinish.get()
        assertTrue("the receiver finished before the vibration", vibrated)
        assertEquals("the receiver finished before Rest over was shown", "Rest over", title)
        assertEquals("the receiver finished before the rest-over alert was posted", "Rest over", alertTitle)
        assertFalse("the alarm kept the phone awake after the rest ended", restAlarmWakeLock().isHeld)
    }

    @Test
    fun startingANewRestOrFinishingTheWorkoutClearsTheRestOverAlert() {
        screenOff()
        runBlocking { context.container.unitSettings.setDefaultRestSeconds(1) }
        val workoutId = startWorkout()
        val service = createService()
        service.start(restAction(ACTION_START_REST, workoutId))
        val firstEnd = awaitRunningRestEnd(workoutId)
        await("the first rest to end") { System.currentTimeMillis() >= firstEnd }
        fire(scheduledAlarms().single())
        await("the alarm to wake the service") { shadowOf(context).peekNextStartedService() != null }
        service.start(shadowOf(context).nextStartedService)
        await("the rest-over alert") { restOverAlertTitle() == "Rest over" }

        service.start(restAction(ACTION_START_REST, workoutId))
        await("the rest-over alert to clear on the next set") { !restOverAlertIsPosted() }

        val secondEnd = awaitRunningRestEnd(workoutId) { it != firstEnd }
        await("the second rest to end") { System.currentTimeMillis() >= secondEnd }
        fire(scheduledAlarms().single())
        await("the second alarm to wake the service") { shadowOf(context).peekNextStartedService() != null }
        service.start(shadowOf(context).nextStartedService)
        await("the second rest-over alert") { restOverAlertTitle() == "Rest over" }

        finishWorkout(workoutId)
        await("the rest-over alert to clear when the workout ends") { !restOverAlertIsPosted() }
    }

    // Holding a plank is not resting, so starting the countdown ends the rest,
    // and only the countdown's alarm stays armed (D-036).
    @Test
    fun startingAHoldEndsTheRestAndArmsOnlyTheHoldsAlarm() {
        screenOff()
        val workoutId = startWorkout()
        val entryId = timedEntry(workoutId)
        val service = createService()
        service.start(restAction(ACTION_START_REST, workoutId))
        awaitRunningRestEnd(workoutId)

        service.start(holdStart(workoutId, entryId, seconds = 60))

        val end = awaitHold("a running hold") { it.phase == HoldPhase.RUNNING }.endsAt.toEpochMilli()
        await("the rest to end") { runBlocking { restStore.state.first() } == null }
        await("only the hold's alarm") { alarmTriggerTimes() == listOf(end) }
        await("the countdown on the notification") { notificationTitle() == "Backyard Hollow Hold 1:00" }
    }

    // With the screen off, the countdown's alarm wakes the service, which
    // rings and posts the alert, and keeps ringing until Silence.
    @Test
    fun aHoldReachingZeroRingsUntilSilenced() {
        screenOff()
        val workoutId = startWorkout()
        val entryId = timedEntry(workoutId)
        val service = createService()
        service.start(holdStart(workoutId, entryId, seconds = 1))
        val end = awaitHold("a running hold") { it.phase == HoldPhase.RUNNING }.endsAt.toEpochMilli()
        await("the hold's alarm") { alarmTriggerTimes() == listOf(end) }
        await("the hold's end") { System.currentTimeMillis() >= end }

        fire(scheduledAlarms().single())
        await("the alarm to wake the service") { shadowOf(context).peekNextStartedService() != null }
        val wake = shadowOf(context).nextStartedService
        assertEquals(ACTION_HOLD_ALARM, wake.action)
        service.start(wake)

        await("the ringing alert") { holdOverAlertTitle() == "Backyard Hollow Hold · time's up" }
        assertEquals(HoldPhase.RINGING, runBlocking { holdStore.state.first() }?.phase)
        assertTrue("it rang without buzzing", vibrator().isVibrating)
        assertTrue("it rang without keeping the phone awake", ringingWakeLock().isHeld)

        service.start(holdAction(ACTION_HOLD_CLEAR, workoutId))

        await("the alert to clear") { holdOverAlertTitle() == null }
        await("the hold to clear") { runBlocking { holdStore.state.first() } == null }
        assertFalse("it kept buzzing after Silence", vibrator().isVibrating)
        assertFalse("it kept the phone awake after Silence", ringingWakeLock().isHeld)
    }

    @Test
    fun loggingTheSetSilencesTheRingingHold() {
        val workoutId = startWorkout()
        val entryId = timedEntry(workoutId)
        val service = createService()
        service.start(holdStart(workoutId, entryId, seconds = 1))
        awaitHold("the hold to ring") { it.phase == HoldPhase.RINGING }
        await("the ringing alert") { holdOverAlertTitle() != null }

        service.start(restAction(ACTION_START_REST, workoutId))

        await("the alert to clear") { holdOverAlertTitle() == null }
        await("the hold to clear") { runBlocking { holdStore.state.first() } == null }
        assertFalse("it kept buzzing after the set was logged", vibrator().isVibrating)
    }

    @Test
    fun doneFromTheNotificationKeepsTheTimeHeldForTheScreen() {
        val workoutId = startWorkout()
        val entryId = timedEntry(workoutId)
        val service = createService()
        service.start(holdStart(workoutId, entryId, seconds = 60))
        awaitHold("a running hold") { it.phase == HoldPhase.RUNNING }

        service.start(holdAction(ACTION_HOLD_STOP, workoutId))

        val stopped = awaitHold("a stopped hold") { it.phase == HoldPhase.STOPPED }
        assertEquals(entryId, stopped.workoutMovementId)
        await("the alarm to be disarmed") { scheduledAlarms().isEmpty() }
        await("the countdown to leave the notification") { notificationTitle()?.startsWith("Workout") == true }
    }

    // A service that died mid-ring left a ringing hold that nothing will
    // ever silence; the next service clears it instead of showing it.
    @Test
    fun aRingingHoldLeftByADeadServiceIsCleared() {
        val workoutId = startWorkout()
        val entryId = timedEntry(workoutId)
        val ended = Instant.now().minusSeconds(5)
        runBlocking {
            holdStore.replace(
                HoldTimerState(workoutId, entryId, durationSeconds = 30, phase = HoldPhase.RINGING, endsAt = ended),
            )
        }

        createService().start(plainStart())

        await("the stale hold to clear") { runBlocking { holdStore.state.first() } == null }
        assertNull(holdOverAlertTitle())
    }

    /** A created service and Android's view of its starts. */
    private class RunningService(
        val controller: ServiceController<WorkoutService>,
    ) {
        val android: ShadowStartIdService = Shadow.extract(controller.get())

        /** Android accepts a start and delivers it straight away; returns its id. */
        fun start(intent: Intent): Int {
            val startId = android.acceptStart()
            deliver(intent, startId)
            return startId
        }

        /** Delivers a start Android accepted earlier. */
        fun deliver(
            intent: Intent,
            startId: Int,
        ) {
            @Suppress("DEPRECATION") // withIntent is deprecated with no replacement that keeps one controller
            controller.withIntent(intent).startCommand(0, startId)
        }
    }

    private fun createService(): RunningService {
        val controller = Robolectric.buildService(WorkoutService::class.java, plainStart()).create()
        return RunningService(controller).also { services += it }
    }

    private fun startWorkout(): Long = runBlocking { repository.startWorkout() }

    private fun finishWorkout(workoutId: Long) {
        runBlocking { repository.finishWorkout(workoutId) }
    }

    private fun await(
        what: String,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + AWAIT_MILLIS
        while (!condition()) {
            assertTrue("timed out waiting for $what", System.currentTimeMillis() < deadline)
            Thread.sleep(POLL_MILLIS)
        }
    }

    /**
     * The process dies: the service is gone, but what it stored and the
     * alarm it set with Android stay.
     */
    private fun killProcess(service: RunningService) {
        services -= service
        service.controller.destroy()
    }

    /** +30 written straight to the store, as a dead service left it; returns the new end. */
    private fun adjustStoredRestBy30Seconds(workoutId: Long): Long =
        runBlocking { requireNotNull(restStore.adjust(workoutId, 30)) }.endsAt.toEpochMilli()

    /** Fires [alarm] as Android does at its time; the receiver carries on in the background. */
    private fun fire(alarm: ShadowAlarmManager.ScheduledAlarm) {
        shadowOf(context).clearStartedServices()
        shadowOf(context.getSystemService(AlarmManager::class.java)).fireAlarm(alarm)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** The receiver's hold on the alarm's broadcast, released by `finish`. */
    private fun receiverResult(): ShadowBroadcastPendingResult {
        val receiver =
            shadowOf(context)
                .registeredReceivers
                .map { it.getBroadcastReceiver() }
                .single { it is RestAlarmReceiver }
        return Shadow.extract(shadowOf(receiver).originalPendingResult)
    }

    private fun awaitReceiverFinished() {
        receiverResult().future.get(AWAIT_MILLIS, TimeUnit.MILLISECONDS)
    }

    private fun restAlarmWakeLock(): PowerManager.WakeLock {
        val lock = requireNotNull(ShadowPowerManager.getLatestWakeLock()) { "the alarm took no wake lock" }
        assertEquals("damnyou15s:rest-alarm", shadowOf(lock).tag)
        return lock
    }

    private fun screenOff() {
        shadowOf(context.getSystemService(PowerManager::class.java)).turnScreenOn(false)
    }

    private fun lastVibration(): Any? =
        shadowOf(context.getSystemService(Vibrator::class.java)).vibrationAttributesFromLastVibration

    /** The end, in epoch millis, of [workoutId]'s running rest once it satisfies [accept]. */
    private fun awaitRunningRestEnd(
        workoutId: Long,
        accept: (Long) -> Boolean = { true },
    ): Long {
        var end: Long? = null
        await("a running rest for workout $workoutId") {
            end = runningRestEnd(workoutId)?.toEpochMilli()?.takeIf(accept)
            end != null
        }
        return end!!
    }

    private fun runningRestEnd(workoutId: Long): Instant? {
        val rest = runBlocking { restStore.state.first() } ?: return null
        return rest.endsAt.takeIf { rest.workoutId == workoutId && rest.phase == RestPhase.RUNNING }
    }

    private val restStore
        get() = context.container.restTimerStore

    private val holdStore
        get() = context.container.holdTimerStore

    private fun timedEntry(workoutId: Long): Long =
        runBlocking { requireNotNull(repository.createMovement(workoutId, "Backyard Hollow Hold", MovementKind.TIME)) }

    private fun awaitHold(
        what: String,
        accept: (HoldTimerState) -> Boolean,
    ): HoldTimerState {
        var hold: HoldTimerState? = null
        await(what) {
            hold = runBlocking { holdStore.state.first() }?.takeIf(accept)
            hold != null
        }
        return hold!!
    }

    private fun holdStart(
        workoutId: Long,
        entryId: Long,
        seconds: Int,
    ): Intent =
        restAction(ACTION_START_HOLD, workoutId)
            .putExtra(EXTRA_WORKOUT_MOVEMENT_ID, entryId)
            .putExtra(EXTRA_HOLD_SECONDS, seconds)

    private fun holdAction(
        action: String,
        workoutId: Long,
    ): Intent = restAction(action, workoutId)

    private fun vibrator() = shadowOf(context.getSystemService(Vibrator::class.java))

    private fun ringingWakeLock(): PowerManager.WakeLock {
        val lock = requireNotNull(ShadowPowerManager.getLatestWakeLock()) { "nothing took a wake lock" }
        assertEquals("damnyou15s:hold-ringing", shadowOf(lock).tag)
        return lock
    }

    private fun holdOverAlertTitle(): CharSequence? {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager)
            .activeNotifications
            .firstOrNull { it.id == WorkoutNotification.HOLD_OVER_NOTIFICATION_ID }
            ?.notification
            ?.extras
            ?.getCharSequence(Notification.EXTRA_TITLE)
    }

    private fun scheduledAlarms(): List<ShadowAlarmManager.ScheduledAlarm> =
        shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms

    private fun alarmTriggerTimes(): List<Long> = scheduledAlarms().map { it.triggerAtMs }

    private fun plainStart(): Intent = Intent(context, WorkoutService::class.java)

    private fun restAction(
        action: String,
        workoutId: Long,
    ): Intent = plainStart().setAction(action).putExtra(EXTRA_WORKOUT_ID, workoutId)

    private fun notification(): Notification? {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager)
            .activeNotifications
            .firstOrNull { it.id == WorkoutNotification.NOTIFICATION_ID }
            ?.notification
    }

    private fun notificationText(): CharSequence? = notification()?.extras?.getCharSequence(Notification.EXTRA_TEXT)

    private fun notificationTitle(): CharSequence? = notification()?.extras?.getCharSequence(Notification.EXTRA_TITLE)

    private fun notificationIsPosted(): Boolean = notification() != null

    private fun restOverAlert(): Notification? {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager)
            .activeNotifications
            .firstOrNull { it.id == WorkoutNotification.REST_OVER_NOTIFICATION_ID }
            ?.notification
    }

    private fun restOverAlertTitle(): CharSequence? = restOverAlert()?.extras?.getCharSequence(Notification.EXTRA_TITLE)

    private fun restOverAlertIsPosted(): Boolean = restOverAlert() != null
}
