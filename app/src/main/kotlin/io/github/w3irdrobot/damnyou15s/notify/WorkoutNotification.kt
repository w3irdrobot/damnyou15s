package io.github.w3irdrobot.damnyou15s.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.w3irdrobot.damnyou15s.MainActivity
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.setCount
import java.time.Duration
import java.time.Instant

/**
 * The ongoing notification for a running workout: a single low-importance
 * channel and one notification id, so every update replaces the same entry.
 * The text is written by [notificationContent] per D-024; the clock is
 * text in the title, not the system chronometer, so the title stays exact
 * under D-025's format.
 */
object WorkoutNotification {
    private const val CHANNEL_ID = "workout"
    const val NOTIFICATION_ID = 1

    /** Added to the tap intent; the app opens the active workout when it sees it. */
    const val EXTRA_OPEN_WORKOUT = "io.github.w3irdrobot.damnyou15s.OPEN_WORKOUT"

    fun ensureChannel(context: Context) {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                "Active workout",
                NotificationManager.IMPORTANCE_LOW,
            )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Shown for the moment it takes to read the workout from the database. */
    fun placeholder(): NotificationContent = NotificationContent(title = "Workout", text = "In progress")

    fun build(
        context: Context,
        content: NotificationContent,
    ): Notification {
        val tap = Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_WORKOUT, true)
        val tapIntent =
            PendingIntent.getActivity(
                context,
                0,
                tap,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return Notification
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_workout)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setContentIntent(tapIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .build()
    }

    /** The two lines of the notification, as drawn in frame toAWRHGvVU. */
    data class NotificationContent(
        val title: String,
        val text: String,
    )
}

/**
 * "Workout 42:18" over "Bench Press, 3 sets", or "No movements yet" for a
 * fresh workout. The movement shown is the one the workout is most likely on:
 * the one whose most recent set is the newest (the user may reopen an older
 * movement to log to it), falling back to the last-added movement when nothing
 * has been logged yet.
 */
fun notificationContent(
    workout: WorkoutWithMovements,
    now: Instant,
): WorkoutNotification.NotificationContent {
    val elapsed = Duration.between(workout.workout.startedAt, now)
    val text = workoutText(workout)
    return WorkoutNotification.NotificationContent(
        title = "Workout ${formatElapsed(elapsed)}",
        text = text,
    )
}

private fun workoutText(workout: WorkoutWithMovements): String {
    val movements = workout.movements
    if (movements.isEmpty()) {
        return "No movements yet"
    }
    val lastLogged =
        movements
            .flatMap { movement -> movement.sets.map { it.loggedAt to movement } }
            .maxByOrNull { (loggedAt, _) -> loggedAt }
            ?.second
    val shown = lastLogged ?: movements.last()
    return "${shown.movement.name}, ${setCount(shown.sets.size)}"
}
