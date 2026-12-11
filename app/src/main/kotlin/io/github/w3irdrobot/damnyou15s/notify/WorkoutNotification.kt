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
import io.github.w3irdrobot.damnyou15s.data.HoldPhase
import io.github.w3irdrobot.damnyou15s.data.HoldTimerMath
import io.github.w3irdrobot.damnyou15s.data.HoldTimerState
import io.github.w3irdrobot.damnyou15s.data.RestPhase
import io.github.w3irdrobot.damnyou15s.data.RestTimerMath
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import io.github.w3irdrobot.damnyou15s.format.formatElapsed
import io.github.w3irdrobot.damnyou15s.format.formatSetDuration
import io.github.w3irdrobot.damnyou15s.format.setCount
import java.time.Clock
import java.time.Duration
import java.time.Instant

private val restMath = RestTimerMath(Clock.systemUTC())
private val holdMath = HoldTimerMath(Clock.systemUTC())

/**
 * Notifications for a running workout: an ongoing low-importance notification
 * (`workout`, id 1) rewritten in place per D-024 with clocks in the title text
 * rather than the system chronometer, plus a dismissible high-importance alert
 * (`rest_over`, id 2) posted once when a rest timer reaches zero so Android
 * shows a heads-up banner without sound or double vibration, and one
 * (`hold_over`, id 3) while a timed set's countdown rings (D-036), which
 * [HoldRinger] sounds rather than the channel.
 */
object WorkoutNotification {
    private const val CHANNEL_ID = "workout"
    internal const val REST_OVER_CHANNEL_ID = "rest_over"
    private const val REQUEST_OPEN_WORKOUT = 0
    private const val REQUEST_MINUS_30 = 2
    private const val REQUEST_PLUS_30 = 3
    private const val REQUEST_SKIP = 4
    private const val REQUEST_REST_OVER_TAP = 5
    private const val REQUEST_HOLD_PAUSE = 6
    private const val REQUEST_HOLD_RESUME = 7
    private const val REQUEST_HOLD_DONE = 8
    private const val REQUEST_HOLD_SILENCE = 9
    private const val REQUEST_HOLD_OVER_TAP = 10
    private const val REQUEST_HOLD_OVER_DISMISSED = 11
    internal const val HOLD_OVER_CHANNEL_ID = "hold_over"
    private const val MINUS_30_LABEL = "−30 s"
    private const val PLUS_30_LABEL = "+30 s"
    private const val SKIP_LABEL = "Skip"
    private const val PAUSE_LABEL = "Pause"
    private const val RESUME_LABEL = "Resume"
    private const val DONE_LABEL = "Done"
    private const val SILENCE_LABEL = "Silence"

    const val NOTIFICATION_ID = 1
    const val REST_OVER_NOTIFICATION_ID = 2
    const val HOLD_OVER_NOTIFICATION_ID = 3

    /** Added to the tap intent; the app opens the active workout when it sees it. */
    const val EXTRA_OPEN_WORKOUT = "io.github.w3irdrobot.damnyou15s.OPEN_WORKOUT"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val ongoing =
            NotificationChannel(
                CHANNEL_ID,
                "Active workout",
                NotificationManager.IMPORTANCE_LOW,
            )
        // High importance gives a visible heads-up banner; sound and channel
        // vibration stay off because RestVibrator handles the alarm buzz once.
        val restOver =
            NotificationChannel(
                REST_OVER_CHANNEL_ID,
                "Rest timer",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        // As with rest-over: the banner comes from the channel, the sound and
        // buzz from HoldRinger, so they stop the moment the hold is silenced.
        val holdOver =
            NotificationChannel(
                HOLD_OVER_CHANNEL_ID,
                "Timed set timer",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        manager.createNotificationChannel(ongoing)
        manager.createNotificationChannel(restOver)
        manager.createNotificationChannel(holdOver)
    }

    /** Shown for the moment it takes to read the workout from the database. */
    fun placeholder(): NotificationContent = NotificationContent(title = "Workout", text = "In progress")

    fun build(
        context: Context,
        content: NotificationContent,
    ): Notification {
        val builder =
            Notification
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_workout)
                .setContentTitle(content.title)
                .setContentText(content.text)
                .setContentIntent(openWorkoutIntent(context, REQUEST_OPEN_WORKOUT))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
        val hold = content.hold
        val restWorkoutId = content.restWorkoutId
        if (hold != null) {
            holdActions(context, hold).forEach(builder::addAction)
        } else if (restWorkoutId != null) {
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

    /** A dismissible heads-up alert posted once when a rest timer reaches zero. */
    fun buildRestOver(
        context: Context,
        content: NotificationContent,
    ): Notification =
        Notification
            .Builder(context, REST_OVER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_workout)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setContentIntent(openWorkoutIntent(context, REQUEST_REST_OVER_TAP))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build()

    /** The alert while a timed set's countdown rings; swiping it away silences it too. */
    fun buildHoldOver(
        context: Context,
        content: NotificationContent,
    ): Notification {
        val workoutId = requireNotNull(content.hold) { "a hold-over alert names its hold" }.workoutId
        return Notification
            .Builder(context, HOLD_OVER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_workout)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setContentIntent(openWorkoutIntent(context, REQUEST_HOLD_OVER_TAP))
            .setDeleteIntent(serviceIntent(context, ACTION_HOLD_CLEAR, REQUEST_HOLD_OVER_DISMISSED, workoutId))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(serviceAction(context, SILENCE_LABEL, ACTION_HOLD_CLEAR, REQUEST_HOLD_SILENCE, workoutId))
            .build()
    }

    /** Frame jWtAwaU-kM: Pause and Done while it counts, Resume and Done while paused, Silence while it rings. */
    private fun holdActions(
        context: Context,
        hold: HoldActions,
    ): List<Notification.Action> {
        val workoutId = hold.workoutId
        val done = { serviceAction(context, DONE_LABEL, ACTION_HOLD_STOP, REQUEST_HOLD_DONE, workoutId) }
        return when (hold.phase) {
            HoldPhase.RUNNING -> {
                listOf(serviceAction(context, PAUSE_LABEL, ACTION_HOLD_PAUSE, REQUEST_HOLD_PAUSE, workoutId), done())
            }

            HoldPhase.PAUSED -> {
                listOf(serviceAction(context, RESUME_LABEL, ACTION_HOLD_RESUME, REQUEST_HOLD_RESUME, workoutId), done())
            }

            HoldPhase.RINGING -> {
                listOf(serviceAction(context, SILENCE_LABEL, ACTION_HOLD_CLEAR, REQUEST_HOLD_SILENCE, workoutId))
            }

            HoldPhase.STOPPED -> {
                emptyList()
            }
        }
    }

    private fun openWorkoutIntent(
        context: Context,
        requestCode: Int,
    ): PendingIntent {
        val tap = Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_WORKOUT, true)
        return PendingIntent.getActivity(
            context,
            requestCode,
            tap,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun restAction(
        context: Context,
        label: String,
        action: String,
        requestCode: Int,
        workoutId: Long,
    ): Notification.Action = serviceAction(context, label, action, requestCode, workoutId)

    private fun serviceAction(
        context: Context,
        label: String,
        action: String,
        requestCode: Int,
        workoutId: Long,
    ): Notification.Action {
        val icon = Icon.createWithResource(context, R.drawable.ic_workout)
        return Notification.Action
            .Builder(icon, label, serviceIntent(context, action, requestCode, workoutId))
            .build()
    }

    private fun serviceIntent(
        context: Context,
        action: String,
        requestCode: Int,
        workoutId: Long,
    ): PendingIntent {
        val intent =
            Intent(context, WorkoutService::class.java)
                .setAction(action)
                .putExtra(EXTRA_WORKOUT_ID, workoutId)
        return PendingIntent.getForegroundService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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
        /** The hold the actions belong to; it takes the actions' place over a rest's (D-036). */
        val hold: HoldActions? = null,
    )

    /** Which hold the notification's actions act on, and in what phase it is. */
    data class HoldActions(
        val workoutId: Long,
        val phase: HoldPhase,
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
 * A timed set's countdown takes the title while it counts, is paused, or
 * rings (frame jWtAwaU-kM): "Plank 1:12" over "Workout 58:59 · Plank, 2 sets".
 * Without one, or with one from an older workout, the rest's states apply.
 */
fun notificationContent(
    workout: WorkoutWithMovements,
    rest: RestTimerState?,
    hold: HoldTimerState?,
    now: Instant,
): WorkoutNotification.NotificationContent {
    val shownHold =
        hold?.takeIf { it.workoutId == workout.workout.id && it.phase != HoldPhase.STOPPED }
            ?: return notificationContent(workout, rest, now)
    val elapsed = Duration.between(workout.workout.startedAt, now)
    val name = holdMovementName(workout, shownHold)
    val left = formatElapsed(Duration.ofSeconds(holdMath.remainingSeconds(shownHold, now)))
    val title =
        when (shownHold.phase) {
            HoldPhase.RUNNING -> "$name $left"
            HoldPhase.PAUSED -> "$name $left paused"
            HoldPhase.RINGING, HoldPhase.STOPPED -> "$name · time's up"
        }
    return WorkoutNotification.NotificationContent(
        title = title,
        text = "Workout ${formatElapsed(elapsed)} · ${workoutText(workout)}",
        hold = WorkoutNotification.HoldActions(shownHold.workoutId, shownHold.phase),
    )
}

/** The ringing alert (frame jWtAwaU-kM): "Plank · time's up" over "1:45 held. Tap to log set 3." */
fun holdOverContent(
    workout: WorkoutWithMovements,
    hold: HoldTimerState,
): WorkoutNotification.NotificationContent {
    val entry = workout.movements.firstOrNull { it.workoutMovement.id == hold.workoutMovementId }
    val held = "${formatSetDuration(hold.durationSeconds)} held."
    val text = if (entry == null) held else "$held Tap to log set ${entry.sets.size + 1}."
    return WorkoutNotification.NotificationContent(
        title = "${holdMovementName(workout, hold)} · time's up",
        text = text,
        hold = WorkoutNotification.HoldActions(hold.workoutId, hold.phase),
    )
}

private fun holdMovementName(
    workout: WorkoutWithMovements,
    hold: HoldTimerState,
): String =
    workout.movements
        .firstOrNull { it.workoutMovement.id == hold.workoutMovementId }
        ?.movement
        ?.name ?: "Timer"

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

/** Content for the one-shot heads-up alert when rest reaches zero. */
fun restOverContent(workout: WorkoutWithMovements): WorkoutNotification.NotificationContent {
    val text =
        if (workout.movements.isEmpty()) {
            "Time for your next set"
        } else {
            workoutText(workout)
        }
    return WorkoutNotification.NotificationContent(
        title = "Rest over",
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
