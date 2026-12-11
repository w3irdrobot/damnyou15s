package io.github.w3irdrobot.damnyou15s.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.w3irdrobot.damnyou15s.AppContainer
import io.github.w3irdrobot.damnyou15s.DamnYouApplication
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * How long a timer alarm may keep the phone awake. Well inside the ten
 * seconds Android gives the shortest broadcast before it calls it hung.
 */
internal val REST_ALARM_AWAKE_LIMIT = 5.seconds

/**
 * Where a timer alarm lands. It wakes the workout service only if the alarm
 * is for the timer that is stored and running, for the active workout, and
 * that timer's end has come. Any other alarm is stale (its timer was
 * adjusted, replaced, skipped, or its workout finished, and the process died
 * before the alarm could be cancelled): it starts no service, ends nothing,
 * and never buzzes. If the alarm had to start the process, the app itself
 * still brings the service up for an open workout, which reposts the
 * notification from the stored state (D-033).
 *
 * Checking here rather than in the service matters because a service started
 * for the foreground must promote, which posts the notification, before it
 * may look at anything.
 *
 * Android keeps the phone awake only until a receiver finishes, and the
 * service ends the timer later, on its own threads. So the receiver holds a
 * wake lock of its own and waits for the service to say it has ended the
 * timer and shown it, for at most [REST_ALARM_AWAKE_LIMIT].
 */
abstract class TimerAlarmReceiver(
    private val wakeLockTag: String,
) : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val alarm = TimerAlarm.from(intent) ?: return
        val app = context.applicationContext as DamnYouApplication
        val pending = goAsync()
        // Taken before onReceive returns, while the alarm still holds the
        // phone awake.
        val awake =
            app
                .getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, wakeLockTag)
        awake.setReferenceCounted(false)
        awake.acquire((REST_ALARM_AWAKE_LIMIT + 1.seconds).inWholeMilliseconds)
        app.container.appScope.launch {
            try {
                keepAwakeWhile(awake, REST_ALARM_AWAKE_LIMIT) {
                    val isCurrent =
                        app.container.isStoredAndDue(alarm) &&
                            app.container.workoutRepository.activeWorkout
                                .first()
                                ?.id == alarm.workoutId
                    if (isCurrent) {
                        ring(app, alarm.workoutId)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    /** Whether [alarm] is for the timer stored now, running, and due. */
    protected abstract suspend fun AppContainer.isStoredAndDue(alarm: TimerAlarm): Boolean

    /** Wakes the service to end the timer, returning once it has. */
    protected abstract suspend fun ring(
        context: Context,
        workoutId: Long,
    )
}

/** The rest alarm (D-033). */
class RestAlarmReceiver : TimerAlarmReceiver("damnyou15s:rest-alarm") {
    override suspend fun AppContainer.isStoredAndDue(alarm: TimerAlarm): Boolean {
        val rest = restTimerStore.state.first() ?: return false
        val isStoredRest =
            rest.phase == RestPhase.RUNNING &&
                TimerAlarm(rest.workoutId, rest.endsAt) == alarm
        return isStoredRest && !clock.instant().isBefore(rest.endsAt)
    }

    override suspend fun ring(
        context: Context,
        workoutId: Long,
    ) = WorkoutService.ringRestAlarm(context, workoutId)
}

/** The timed set's countdown alarm (D-036). */
class HoldAlarmReceiver : TimerAlarmReceiver("damnyou15s:hold-alarm") {
    override suspend fun AppContainer.isStoredAndDue(alarm: TimerAlarm): Boolean {
        val hold = holdTimerStore.state.first() ?: return false
        val isStoredHold =
            hold.phase == HoldPhase.RUNNING &&
                TimerAlarm(hold.workoutId, hold.endsAt) == alarm
        return isStoredHold && !clock.instant().isBefore(hold.endsAt)
    }

    override suspend fun ring(
        context: Context,
        workoutId: Long,
    ) = WorkoutService.ringHoldAlarm(context, workoutId)
}

/**
 * Runs [work] for at most [limit], then releases [awake], which the caller
 * has acquired, however [work] ends: done, failed, or out of time.
 */
internal suspend fun keepAwakeWhile(
    awake: PowerManager.WakeLock,
    limit: Duration,
    work: suspend () -> Unit,
) {
    try {
        withTimeoutOrNull(limit) { work() }
    } finally {
        // Not reference counted, so this is safe even if the lock's own
        // timeout already let go.
        awake.release()
    }
}
