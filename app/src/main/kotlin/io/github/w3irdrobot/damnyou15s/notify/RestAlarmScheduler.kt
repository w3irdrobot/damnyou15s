package io.github.w3irdrobot.damnyou15s.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import java.time.Instant

private const val EXTRA_REST_ENDS_AT = "io.github.w3irdrobot.damnyou15s.REST_ENDS_AT"

/**
 * Wakes the app at the rest's end, even in Doze. Exact alarms are the one
 * mechanism that can vibrate at zero with the screen off; the service's
 * one-second ticker stops when the screen does (D-024). A device that
 * withholds exact-alarm access still gets an inexact alarm rather than no
 * rest-over signal at all.
 *
 * A workout has one alarm, a single PendingIntent named by the workout, so
 * every new or adjusted rest replaces it instead of adding a second one, even
 * when the process died before the previous rest's alarm could be cancelled.
 * Another workout's alarm has a different name, so a service still tidying up
 * after its workout ended cannot take down the one the next workout has set.
 *
 * The alarm goes to [RestAlarmReceiver], which acts only if the rest it was
 * set for is still the stored one.
 */
class RestAlarmScheduler(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val alarms = appContext.getSystemService(AlarmManager::class.java)

    /** Arms [alarm], replacing whatever alarm its workout had. */
    fun schedule(alarm: RestAlarm) {
        val triggerAtMillis = alarm.endsAt.toEpochMilli()
        val operation =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_REST_ALARM,
                alarmIntent(alarm.workoutId).putExtra(EXTRA_REST_ENDS_AT, triggerAtMillis),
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

    /** Disarms [workoutId]'s alarm, if it has one. */
    fun cancel(workoutId: Long) {
        val operation =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_REST_ALARM,
                alarmIntent(workoutId),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: return
        alarms.cancel(operation)
        operation.cancel()
    }

    private fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    // PendingIntents are told apart by their intent's data, not its extras,
    // so the data names the workout and the extras carry the rest's end.
    private fun alarmIntent(workoutId: Long): Intent {
        val identity =
            Uri
                .Builder()
                .scheme(ALARM_SCHEME)
                .appendPath(workoutId.toString())
                .build()
        return Intent(appContext, RestAlarmReceiver::class.java)
            .setData(identity)
            .putExtra(EXTRA_WORKOUT_ID, workoutId)
    }

    private companion object {
        const val REQUEST_REST_ALARM = 1
        const val ALARM_SCHEME = "damnyou15s-rest-alarm"
        const val TAG = "RestAlarm"
    }
}

/** The alarm for one rest: [workoutId]'s rest ending at [endsAt]. */
data class RestAlarm(
    val workoutId: Long,
    val endsAt: Instant,
) {
    companion object {
        /** The rest an alarm's intent was set for, or null if it names none. */
        fun from(intent: Intent): RestAlarm? {
            if (!intent.hasExtra(EXTRA_WORKOUT_ID) || !intent.hasExtra(EXTRA_REST_ENDS_AT)) return null
            return RestAlarm(
                workoutId = intent.getLongExtra(EXTRA_WORKOUT_ID, 0),
                endsAt = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_REST_ENDS_AT, 0)),
            )
        }
    }
}
