package io.github.w3irdrobot.damnyou15s.notify

import io.github.w3irdrobot.damnyou15s.data.WorkoutWithMovements
import java.time.Instant

/**
 * The one owner of anything that touches the ongoing notification: promotion,
 * rendering, per-second rewrites, and removal. Every operation takes this
 * monitor, so a tick or a promotion that was already in flight when the
 * workout ended finishes completely before the notification is removed, and
 * nothing posts afterwards.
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
    private var ended = false

    /** Brings the service to the foreground with the best content it has. */
    @Synchronized
    fun promote(now: Instant) {
        if (ended) {
            // A start arrived after the session ended (a new workout beginning
            // as the old one ends). Begin a fresh session.
            beginNewSession()
        }
        val content = latest?.let { notificationContent(it, now) } ?: WorkoutNotification.placeholder()
        startForeground(content)
    }

    /** Renders the workout, or removes the notification when the workout has ended. */
    @Synchronized
    fun show(
        workout: WorkoutWithMovements?,
        now: Instant,
    ) {
        if (workout == null) {
            end()
            return
        }
        if (ended) {
            beginNewSession()
        }
        latest = workout
        post(notificationContent(workout, now))
    }

    /** Rewrites the current content, e.g. the once-a-second clock refresh. */
    @Synchronized
    fun tick(now: Instant) {
        if (ended) return
        latest?.let { post(notificationContent(it, now)) }
    }

    /** Removes the notification for good, e.g. when the service is destroyed. */
    @Synchronized
    fun end() {
        if (ended) return
        ended = true
        remove()
    }

    private fun beginNewSession() {
        ended = false
        latest = null
    }
}
