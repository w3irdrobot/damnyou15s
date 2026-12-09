package io.github.w3irdrobot.damnyou15s.notify

import io.github.w3irdrobot.damnyou15s.data.RestTimerStore
import java.time.Clock

/**
 * The one place a running rest becomes rest-over. The store decides which
 * caller wins, so the exact alarm and the screen-on ticker can race at zero
 * without vibrating twice.
 */
class RestTimerEnder(
    private val store: RestTimerStore,
    private val clock: Clock,
    private val onRestOver: suspend (Long) -> Unit,
) {
    /** Ends [workoutId]'s rest if it is due. Returns whether this call ended it. */
    suspend fun endIfDue(workoutId: Long): Boolean {
        store.markOverIfDue(workoutId, clock.instant()) ?: return false
        onRestOver(workoutId)
        return true
    }
}
