package io.github.w3irdrobot.damnyou15s.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import java.time.Instant

// Named for the rest alarm it first carried; alarms set by earlier versions still use it.
private const val EXTRA_ALARM_ENDS_AT = "io.github.w3irdrobot.damnyou15s.REST_ENDS_AT"

/**
 * Wakes the app at a timer's end, even in Doze: a rest's (D-033) or a timed
 * set's countdown (D-036). Exact alarms are the one mechanism that can buzz
 * at zero with the screen off; the service's one-second ticker stops when the
 * screen does (D-024). A device that withholds exact-alarm access still gets
 * an inexact alarm rather than no signal at all.
 *
 * Each workout has one alarm per timer, a single PendingIntent named by the
 * workout, so every new or adjusted timer replaces it instead of adding a
 * second one, even when the process died before the previous one could be
 * cancelled. Another workout's alarm has a different name, so a service still
 * tidying up after its workout ended cannot take down the one the next
 * workout has set.
 *
 * The alarm goes to [receiver], which acts only if the timer it was set for is
 * still the stored one.
 */
class TimerAlarmScheduler private constructor(
    context: Context,
    private val receiver: Class<out BroadcastReceiver>,
    private val scheme: String,
) {
    private val appContext = context.applicationContext
    private val alarms = appContext.getSystemService(AlarmManager::class.java)

    /** Arms [alarm], replacing whatever alarm its workout had for this timer. */
    fun schedule(alarm: TimerAlarm) {
        val triggerAtMillis = alarm.endsAt.toEpochMilli()
        val operation =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_ALARM,
                alarmIntent(alarm.workoutId).putExtra(EXTRA_ALARM_ENDS_AT, triggerAtMillis),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        try {
            if (canScheduleExact()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
            }
        } catch (failure: SecurityException) {
            Log.w(TAG, "exact alarm access was revoked; using an inexact alarm", failure)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    /** Disarms [workoutId]'s alarm for this timer, if it has one. */
    fun cancel(workoutId: Long) {
        val operation =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_ALARM,
                alarmIntent(workoutId),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: return
        alarms.cancel(operation)
        operation.cancel()
    }

    private fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    // PendingIntents are told apart by their intent's data, not its extras,
    // so the data names the timer and workout and the extras carry the end.
    private fun alarmIntent(workoutId: Long): Intent {
        val identity =
            Uri
                .Builder()
                .scheme(scheme)
                .appendPath(workoutId.toString())
                .build()
        return Intent(appContext, receiver)
            .setData(identity)
            .putExtra(EXTRA_WORKOUT_ID, workoutId)
    }

    companion object {
        private const val REQUEST_ALARM = 1
        private const val TAG = "TimerAlarm"

        fun forRests(context: Context) =
            TimerAlarmScheduler(context, RestAlarmReceiver::class.java, "damnyou15s-rest-alarm")

        fun forHolds(context: Context) =
            TimerAlarmScheduler(context, HoldAlarmReceiver::class.java, "damnyou15s-hold-alarm")
    }
}

/** The alarm for one timer: [workoutId]'s rest or hold ending at [endsAt]. */
data class TimerAlarm(
    val workoutId: Long,
    val endsAt: Instant,
) {
    companion object {
        /** The timer an alarm's intent was set for, or null if it names none. */
        fun from(intent: Intent): TimerAlarm? {
            if (!intent.hasExtra(EXTRA_WORKOUT_ID) || !intent.hasExtra(EXTRA_ALARM_ENDS_AT)) return null
            return TimerAlarm(
                workoutId = intent.getLongExtra(EXTRA_WORKOUT_ID, 0),
                endsAt = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_ALARM_ENDS_AT, 0)),
            )
        }
    }
}
