package io.github.w3irdrobot.damnyou15s.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import io.github.w3irdrobot.damnyou15s.MainActivity
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerMath
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.setCount
import java.time.Clock
import java.time.Duration
import java.time.Instant

private val restMath = RestTimerMath(Clock.systemUTC())

/**
 * The ongoing notification for a running workout: a single low-importance
 * channel and one notification id, so every update replaces the same entry.
 * The text is written by [notificationContent] per D-024; the clock is
 * text in the title, not the system chronometer, so the title stays exact
 * under D-025's format.
 */
object WorkoutNotification {
    private const val CHANNEL_ID = "workout"
    private const val REQUEST_MINUS_30 = 2
    private const val REQUEST_PLUS_30 = 3
    private const val REQUEST_SKIP = 4
    private const val MINUS_30_LABEL = "−30 s"
    private const val PLUS_30_LABEL = "+30 s"
    private const val SKIP_LABEL = "Skip"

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
        val builder =
            Notification
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_workout)
                .setContentTitle(content.title)
                .setContentText(content.text)
                .setContentIntent(tapIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
        val restWorkoutId = content.restWorkoutId
        if (restWorkoutId != null) {
            builder.addAction(
                restAction(context, MINUS_30_LABEL, ACTION_REST_MINUS_30, REQUEST_MINUS_30, restWorkoutId),
            )
            builder.addAction(
                restAction(context, PLUS_30_LABEL, ACTION_REST_PLUS_30, REQUEST_PLUS_30, restWorkoutId),
            )
            builder.addAction(
                restAction(context, SKIP_LABEL, ACTION_REST_SKIP, REQUEST_SKIP, restWorkoutId),
            )
        }
        return builder.build()
    }

    private fun restAction(
        context: Context,
        label: String,
        action: String,
        requestCode: Int,
        workoutId: Long,
    ): Notification.Action {
        val intent =
            Intent(context, WorkoutService::class.java)
                .setAction(action)
                .putExtra(EXTRA_WORKOUT_ID, workoutId)
        val pendingIntent =
            PendingIntent.getForegroundService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val icon = Icon.createWithResource(context, R.drawable.ic_workout)
        return Notification.Action.Builder(icon, label, pendingIntent).build()
    }

    /**
     * The two lines and optional actions, as drawn in frame toAWRHGvVU.
     * [restWorkoutId] is the rest the actions belong to; null when there is
     * no rest to act on, which is also what hides the action buttons.
     */
    data class NotificationContent(
        val title: String,
        val text: String,
        val restWorkoutId: Long? = null,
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
): WorkoutNotification.NotificationContent = notificationContent(workout, rest = null, now = now)

/**
 * The frame's four states. During rest both clocks are in the text; at zero
 * the title becomes "Rest over" and the actions go away. A rest belonging to
 * an older workout is ignored.
 */
fun notificationContent(
    workout: WorkoutWithMovements,
    rest: RestTimerState?,
    now: Instant,
): WorkoutNotification.NotificationContent {
    val elapsed = Duration.between(workout.workout.startedAt, now)
    val workoutLine = "Workout ${formatElapsed(elapsed)} · ${workoutText(workout)}"
    if (rest == null || rest.workoutId != workout.workout.id) {
        return WorkoutNotification.NotificationContent(
            title = "Workout ${formatElapsed(elapsed)}",
            text = workoutText(workout),
        )
    }
    val isOver = rest.phase == RestPhase.OVER || restMath.remainingSeconds(rest, now) == 0L
    if (isOver) {
        return WorkoutNotification.NotificationContent(
            title = "Rest over",
            text = workoutLine,
        )
    }
    return WorkoutNotification.NotificationContent(
        title = "Rest ${formatElapsed(Duration.ofSeconds(restMath.remainingSeconds(rest, now)))}",
        text = workoutLine,
        restWorkoutId = rest.workoutId,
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
