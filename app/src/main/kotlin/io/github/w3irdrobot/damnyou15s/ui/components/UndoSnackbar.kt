package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

/**
 * How long every undo offer lasts, by the clock, wherever it was made: the
 * snackbar leaves when the window passes, and a screen that was away while it
 * ran shows nothing on return, not a fresh window (D-034).
 */
internal val UNDO_WINDOW: Duration = Duration.ofSeconds(4)

/**
 * One deletion the user can still take back, until [offeredUntil] by the
 * clock. The snackbar shows [message]; tapping Undo runs [restore]. [onGone]
 * runs when the offer ends — after a restore finishes, or on any end without
 * one — so whatever the offer held goes with it; [end] runs it exactly once.
 */
class PendingUndo(
    val message: String,
    val offeredUntil: Instant,
    private val restore: suspend () -> Unit,
    private val onGone: (() -> Unit)? = null,
    val generation: Long,
) {
    private val ended = AtomicBoolean(false)

    /** Ends the offer's hold on what it deleted; safe to call more than once. */
    fun end() {
        if (ended.getAndSet(true)) {
            return
        }
        onGone?.invoke()
    }

    suspend fun undo() = restore()
}

/**
 * Holds the one deletion that can still be undone. The owning view model owns
 * the restore too: [undo] launches it on [scope], so it runs to completion even
 * if the screen leaves composition while the snackbar is up. Screens observe
 * [pending]; the screen's snackbar calls [undo] or [clear]. A new deletion
 * replaces a pending one, making the older one final.
 *
 * The offer is clock-counted: [track] stamps it [UNDO_WINDOW] ahead, and
 * [timeLeft] shows whatever remains, so the window runs while its screen is
 * away and never restarts on return. Every end — undone, cleared, replaced, or
 * the window passing — runs the offer's [PendingUndo.end], and the window ends
 * by the clock even when no screen is up to dismiss the snackbar, so an offer
 * that outlived its screen still lets go of what it deleted.
 */
class UndoTracker(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val pendingRestores: PendingRestores = PendingRestores(),
) {
    private val _pending = MutableStateFlow<PendingUndo?>(null)
    val pending: StateFlow<PendingUndo?> = _pending.asStateFlow()

    /** Offers [message] with Undo for [UNDO_WINDOW] by the clock. */
    fun track(
        message: String,
        onGone: (() -> Unit)? = null,
        restore: suspend () -> Unit,
    ) {
        val offer =
            PendingUndo(
                message = message,
                offeredUntil = clock.instant().plus(UNDO_WINDOW),
                restore = restore,
                onGone = onGone,
                generation = pendingRestores.generation(),
            )
        _pending.value?.end()
        _pending.value = offer
        scope.launch {
            delay(UNDO_WINDOW.toMillis())
            if (_pending.value === offer) {
                offer.end()
                _pending.value = null
            }
        }
    }

    /** Whatever is left of [pending]'s offer by the clock. */
    fun timeLeft(pending: PendingUndo): Duration =
        Duration.between(clock.instant(), pending.offeredUntil).coerceAtLeast(Duration.ZERO)

    fun clear() {
        _pending.value?.end()
        _pending.value = null
    }

    /**
     * Runs the pending restore on [scope] and clears it; a no-op when nothing is
     * pending or the offer already ran out, so an undo tapped as the window ends
     * cannot resurrect the deleted row. The offer's hold ends after the restore
     * commits, never before it, so the restored rows and the hold change
     * together.
     */
    fun undo() {
        val pending = _pending.value ?: return
        _pending.value = null
        if (timeLeft(pending).isZero) {
            pending.end()
            return
        }
        scope.launch {
            try {
                pendingRestores.withRestoreBarrier {
                    // A restore that replaced the database after this offer
                    // was made owns the rows now; the captured ones are stale.
                    if (pendingRestores.generation() == pending.generation) {
                        pending.undo()
                    }
                }
            } finally {
                pending.end()
            }
        }
    }
}

/**
 * The canvas's Snackbar with Undo, above the navigation bar, for the pending
 * deletion, for whatever is left of its offer by the clock.
 */
@Composable
fun UndoSnackbarHost(
    undo: UndoTracker,
    modifier: Modifier = Modifier,
) {
    val hostState = remember { SnackbarHostState() }
    val pending by undo.pending.collectAsStateWithLifecycle()

    LaunchedEffect(pending) {
        val current = pending ?: return@LaunchedEffect
        val remaining = undo.timeLeft(current)
        if (remaining.isZero) {
            undo.clear()
            return@LaunchedEffect
        }
        val result =
            withTimeoutOrNull(remaining.toMillis()) {
                hostState.showSnackbar(
                    message = current.message,
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Indefinite,
                )
            }
        if (result == SnackbarResult.ActionPerformed) undo.undo() else undo.clear()
    }

    Box(
        modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AppSnackbarHost(hostState)
    }
}
