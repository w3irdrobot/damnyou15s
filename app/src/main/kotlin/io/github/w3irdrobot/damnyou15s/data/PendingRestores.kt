package io.github.w3irdrobot.damnyou15s.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The movements a pending Undo offer would bring sets back for. While a
 * movement is covered it counts as having sets: its kind selector stays
 * hidden and [WorkoutRepository.setMovementKind] refuses, so an Undo can
 * never put sets of one kind into a movement that has another kind now.
 *
 * An offer covers its movements before its delete runs, so the movement is
 * never empty with its kind unlocked while its sets are gone, and releases
 * them on every end: undone, expired, dismissed, replaced by a newer delete,
 * the screen left, or a delete that did nothing. Two offers can cover one
 * movement, so coverage is counted.
 */
class PendingRestores {
    private val counts = MutableStateFlow<Map<Long, Int>>(emptyMap())

    /** The covered movement ids, each with how many offers cover it; covered while the count is positive. */
    val covered: StateFlow<Map<Long, Int>> = counts.asStateFlow()

    /** Whether an Undo offer is pending for [movementId]. */
    fun covers(movementId: Long): Boolean = counts.value.containsKey(movementId)

    /**
     * Covers [movementIds] until [Registration.release]. Cover before the
     * delete the offer undoes. An empty collection covers nothing, the way
     * a delete of nothing does.
     */
    fun cover(movementIds: Collection<Long>): Registration {
        if (movementIds.isNotEmpty()) {
            counts.update { map ->
                movementIds.fold(map) { m, id -> m + (id to (m[id] ?: 0) + 1) }
            }
        }
        return Registration(this, movementIds)
    }

    private fun release(movementIds: Collection<Long>) {
        if (movementIds.isEmpty()) {
            return
        }
        counts.update { map ->
            movementIds.fold(map) { m, id ->
                val left = (m[id] ?: 0) - 1
                if (left > 0) m + (id to left) else m - id
            }
        }
    }

    /** One offer's hold on its movements; [release] ends it, and a second call does nothing. */
    class Registration internal constructor(
        private val pendingRestores: PendingRestores,
        private val movementIds: Collection<Long>,
    ) {
        private val released = AtomicBoolean(false)

        fun release() {
            if (released.compareAndSet(false, true)) {
                pendingRestores.release(movementIds)
            }
        }
    }
}
