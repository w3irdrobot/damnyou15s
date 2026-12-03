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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * One deletion the user can still take back. The snackbar shows [message];
 * tapping Undo runs [restore].
 */
class PendingUndo(
    val message: String,
    private val restore: suspend () -> Unit,
) {
    suspend fun undo() = restore()
}

/**
 * Holds the one deletion that can still be undone. The owning view model owns
 * the restore too: [undo] launches it on [scope], so it runs to completion even
 * if the screen leaves composition while the snackbar is up. Screens observe
 * [pending]; the screen's snackbar calls [undo] or [clear]. A new deletion
 * replaces a pending one, making the older one final.
 */
class UndoTracker(
    private val scope: CoroutineScope,
) {
    private val _pending = MutableStateFlow<PendingUndo?>(null)
    val pending: StateFlow<PendingUndo?> = _pending.asStateFlow()

    fun track(pending: PendingUndo) {
        _pending.value = pending
    }

    fun clear() {
        _pending.value = null
    }

    /** Runs the pending restore on [scope] and clears it; a no-op when nothing is pending. */
    fun undo() {
        val pending = _pending.value ?: return
        _pending.value = null
        scope.launch { pending.undo() }
    }
}

/** The canvas's Snackbar with Undo, above the navigation bar, for the pending deletion. */
@Composable
fun UndoSnackbarHost(
    undo: UndoTracker,
    modifier: Modifier = Modifier,
) {
    val hostState = remember { SnackbarHostState() }
    val pending by undo.pending.collectAsStateWithLifecycle()

    LaunchedEffect(pending) {
        val current = pending ?: return@LaunchedEffect
        val result =
            hostState.showSnackbar(
                message = current.message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Long,
            )
        when (result) {
            SnackbarResult.ActionPerformed -> undo.undo()
            SnackbarResult.Dismissed -> undo.clear()
        }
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
