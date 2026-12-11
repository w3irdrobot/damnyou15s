package io.github.w3irdrobot.damnyou15s.notify

import io.github.w3irdrobot.damnyou15s.data.HoldTimerState
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import java.time.Instant

/**
 * The one owner of anything that touches the ongoing notification: promotion,
 * rendering, per-second rewrites, and removal. Every operation takes this
 * monitor, so a tick or a render that was already in flight when the session
 * ended finishes completely before the notification is removed.
 *
 * Ending is final. The service ends the gate only once Android has agreed to
 * stop it, and Android delivers no further start to a stopped service, so
 * nothing may promote or post afterwards; a new start gets a new service and
 * a new gate.
 *
 * Plain monitor rather than a coroutine lock: the critical sections are
 * short, callers are both coroutine and main thread, and the semantics are
 * easy to reason about.
 */
internal class NotificationGate(
    private val startForeground: (WorkoutNotification.NotificationContent) -> Unit,
    private val post: (WorkoutNotification.NotificationContent) -> Unit,
    private val remove: () -> Unit,
) {
    private var latest: WorkoutWithMovements? = null
    private var latestRest: RestTimerState? = null
    private var latestHold: HoldTimerState? = null
    private var ended = false

    /** Brings the service to the foreground with the best content it has. */
    @Synchronized
    fun promote(now: Instant) {
        if (ended) return
        val content =
            latest?.let { notificationContent(it, latestRest, latestHold, now) }
                ?: WorkoutNotification.placeholder()
        startForeground(content)
    }

    /** Renders the workout without a rest. */
    fun show(
        workout: WorkoutWithMovements,
        now: Instant,
    ) = show(workout, null, now)

    /** Renders the workout and its rest. */
    fun show(
        workout: WorkoutWithMovements,
        rest: RestTimerState?,
        now: Instant,
    ) = show(workout, rest, null, now)

    /** Renders the workout, its rest, and a timed set's countdown (D-036). */
    @Synchronized
    fun show(
        workout: WorkoutWithMovements,
        rest: RestTimerState?,
        hold: HoldTimerState?,
        now: Instant,
    ) {
        if (ended) return
        latest = workout
        latestRest = rest
        latestHold = hold
        post(notificationContent(workout, rest, hold, now))
    }

    /** Rewrites the current content, e.g. the once-a-second clock refresh. */
    @Synchronized
    fun tick(now: Instant) {
        if (ended) return
        latest?.let { post(notificationContent(it, latestRest, latestHold, now)) }
    }

    /** Removes the notification for good. */
    @Synchronized
    fun end() {
        if (ended) return
        ended = true
        remove()
    }
}
