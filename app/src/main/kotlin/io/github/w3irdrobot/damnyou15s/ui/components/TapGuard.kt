package io.github.w3irdrobot.damnyou15s.ui.components

import android.annotation.SuppressLint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.Window
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireView
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.flow.drop

// Long enough to cover the second tap of a quick double tap, short enough
// that a deliberate next tap is rarely the one ignored.
internal const val QUIET_MILLIS = 400L

// A screen transition ignores taps until it ends, but never longer than this,
// so a transition that somehow never finishes can't leave the app unusable.
private const val MAX_SETTLING_MILLIS = 1_000L

/**
 * The app's double-tap rule. When the screen changes under a finger, the
 * second tap of a quick double tap lands on whatever is there now: Log under
 * a closing sheet or a leaving snackbar, a dialog's scrim, the card that
 * moves up when a movement is removed. So for a moment after the screen
 * changes, every new touch is ignored, in every window the app shows. Log
 * keeps its own longer rule on top of this one.
 *
 * The moment runs from the change itself, as it lands on screen, not from the
 * tap that asked for it. These are the changes: a screen transition; a sheet,
 * dialog, or menu appearing or leaving; a snackbar coming or going; a row
 * added, removed, or put back; another movement opening. A tap that only
 * changes a value in place (−30, +30, Skip, a unit switch), focuses a field,
 * or lands on a label marks nothing, so quick repeats on it all count. A
 * screen transition puts the next screen's controls under the finger, so
 * touches are ignored while it runs and for the moment after it; the fades are
 * at most 150 ms (D-031), shorter than that moment, so the moment is what
 * usually covers a double tap. Switching tabs has no animation and is covered
 * by the moment alone.
 *
 * The system Back follows a narrower rule, enforced on the back-dispatcher
 * path in AppNavHost (Android 16+ never dispatches a Back key event for apps
 * targeting this SDK, so the main window cannot see one): only a screen
 * transition swallows it — while the transition runs, and for the moment
 * after it ends. The check is made inside that handler, against the clock,
 * so it holds no matter when the press was dispatched relative to
 * recomposition. It is not a double-Back guarantee: screens with their own
 * Back handler (the active workout, the stop summary) pop without it, and the
 * handler is off on Home, so two fast Backs from the workout, Settings, or the
 * picker can still skip a screen or leave the app. The quieter changes a
 * touch waits out never swallow a Back: logging a set puts a row on screen
 * and a snackbar over it, and a deliberate Back right behind that must still
 * leave the workout (D-034).
 *
 * One per app, held by the container so the instrumented tests can wait it
 * out, and reached in composition through [LocalTapGuard].
 */
class TapGuard {
    // Read by the instrumented tests' idling check off the main thread.
    @Volatile
    private var changedAt = -QUIET_MILLIS

    // When the screen transition under way started, or null when none is.
    @Volatile
    private var settlingSince: Long? = null

    // When the Back swallow was last armed: a transition starting, a
    // transition ending, or a Back-consuming pop. Checked against the clock
    // in the handler itself, never through composition.
    @Volatile
    private var backSwallowArmedAt = 0L

    fun screenChanged() {
        changedAt = SystemClock.uptimeMillis()
    }

    /**
     * A screen transition started ([isSettling]) or ended; either is a change.
     * Both arm the Back swallow: the arm runs from the change itself until
     * the moment is over.
     */
    fun screenSettling(isSettling: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (isSettling) {
            settlingSince = settlingSince ?: now
            backSwallowArmedAt = now
        } else {
            if (settlingSince != null) backSwallowArmedAt = now
            settlingSince = null
        }
        changedAt = now
    }

    /**
     * Arm the Back swallow synchronously, from inside the handler that is
     * about to pop: a second Back can be dispatched before any frame for the
     * first pop has run, and only a same-call-stack arm is guaranteed visible
     * to it.
     */
    fun armBackSwallow() {
        backSwallowArmedAt = SystemClock.uptimeMillis()
    }

    /** Whether a Back dispatched now is the tail of the transition that armed the swallow. */
    fun isBackSwallowArmed(): Boolean {
        val now = SystemClock.uptimeMillis()
        val since = settlingSince
        return (since != null && now - since < MAX_SETTLING_MILLIS) ||
            (backSwallowArmedAt != 0L && now - backSwallowArmedAt < QUIET_MILLIS)
    }

    /**
     * Whether a touch that went down at [downUptimeMillis] and reaches the app
     * now came too soon after the screen changed. Either time can show it: the
     * down time catches a tap that waited behind a slow frame, and the time it
     * arrives judges events stamped on another clock, like the instrumented
     * tests' own, which carry the test clock's time.
     */
    fun ignoresTouchDownAt(downUptimeMillis: Long): Boolean =
        isIgnoringTouches || downUptimeMillis - changedAt in 0 until QUIET_MILLIS

    /** Whether a touch reaching the app now is ignored, whenever it went down. */
    val isIgnoringTouches: Boolean
        get() {
            val now = SystemClock.uptimeMillis()
            val since = settlingSince
            return now - changedAt < QUIET_MILLIS || (since != null && now - since < MAX_SETTLING_MILLIS)
        }
}

val LocalTapGuard = staticCompositionLocalOf<TapGuard> { error("No TapGuard provided") }

/**
 * Applies [guard] to one window's touches, ahead of everything in the window.
 * The decision is made when the first finger goes down and holds until the
 * last one lifts: a gesture that starts inside the moment is dropped whole,
 * even if it goes on past it, so no control ever sees half a swipe or the
 * end of a tap without its start.
 */
internal class WindowTouchFilter(
    private val guard: TapGuard,
) {
    private var isIgnoringGesture = false

    /** Whether [event] is ignored, so the window must not handle it. */
    fun ignores(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isIgnoringGesture = guard.ignoresTouchDownAt(event.downTime)
            }

            MotionEvent.ACTION_OUTSIDE -> {
                return guard.ignoresTouchDownAt(event.eventTime)
            }
        }
        return isIgnoringGesture
    }
}

/**
 * Puts the window this content is in under [guard], the app's double-tap
 * rule: a sheet, dialog, or menu is a window of its own, which the activity's
 * touch filter never sees. Apply it to the root of the window's content.
 * Every touch in the window then passes the rule first, including taps on a
 * scrim or outside the content, and the window appearing and leaving count
 * as screen changes. A sheet also needs [MarksSheetLanding] for its slide.
 */
fun Modifier.tapGuardedWindow(guard: TapGuard): Modifier = this then TapGuardedWindowElement(guard)

private data class TapGuardedWindowElement(
    val guard: TapGuard,
) : ModifierNodeElement<TapGuardedWindowNode>() {
    override fun create() = TapGuardedWindowNode(guard)

    override fun update(node: TapGuardedWindowNode) {
        node.guard = guard
    }
}

private class TapGuardedWindowNode(
    var guard: TapGuard,
) : DelegatingNode() {
    private var stopFiltering: () -> Unit = {}

    override fun onAttach() {
        guard.screenChanged()
        val view = requireView()
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        stopFiltering =
            if (dialogWindow != null) {
                filterTouches(dialogWindow, WindowTouchFilter(guard))
            } else {
                filterPopupTouches(view)
            }
    }

    override fun onDetach() {
        stopFiltering()
        guard.screenChanged()
    }

    /**
     * A popup's touches inside its content go straight to Compose, so they
     * are filtered here; the ones outside it reach its window, which closes
     * the popup on them. The window's listener only drops touches and leaves
     * clicks to the popup, so it has no click of its own to perform.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun filterPopupTouches(view: View): () -> Unit {
        val inside = WindowTouchFilter(guard)
        val content =
            delegate(
                SuspendingPointerInputModifierNode {
                    awaitEachGesture {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val motionEvent = event.motionEvent
                            if (motionEvent != null && inside.ignores(motionEvent)) {
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
            )
        val popup = view.parent as View
        val outside = WindowTouchFilter(guard)
        popup.setOnTouchListener { _, event -> outside.ignores(event) }
        return {
            popup.setOnTouchListener(null)
            undelegate(content)
        }
    }
}

/** Runs [filter] ahead of every touch the dialog's window receives. */
private fun filterTouches(
    window: Window,
    filter: WindowTouchFilter,
): () -> Unit {
    val callback = window.callback
    window.callback = GuardedWindowCallback(callback, filter)
    return { window.callback = callback }
}

private class GuardedWindowCallback(
    private val callback: Window.Callback,
    private val filter: WindowTouchFilter,
) : Window.Callback by callback {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        filter.ignores(event) || callback.dispatchTouchEvent(event)
}

/**
 * Counts this content appearing and leaving as screen changes, for content
 * that comes and goes inside a window, like a snackbar.
 */
@Composable
fun MarksScreenChanges() {
    val guard = LocalTapGuard.current
    DisposableEffect(guard) {
        guard.screenChanged()
        onDispose { guard.screenChanged() }
    }
}

/**
 * Counts a bottom sheet coming to rest, done sliding up or back down, as a
 * screen change. Its window counted already when it opened, as the slide
 * began; the keypad lifting the sheet leaves [sheetState] alone, so focusing
 * a field is no change. Call it from the sheet's content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarksSheetLanding(sheetState: SheetState) {
    val guard = LocalTapGuard.current
    LaunchedEffect(guard, sheetState) {
        snapshotFlow { sheetState.currentValue }
            .drop(1)
            .collect { guard.screenChanged() }
    }
}

/**
 * Counts a row added, removed, or put back as a screen change: everything
 * after it moves under a finger that may be about to tap again. [rows]
 * identifies the rows shown, by id, so edits to a row's values don't count.
 */
@Composable
fun MarksRowChanges(rows: Any) {
    val guard = LocalTapGuard.current
    LaunchedEffect(guard, rows) { guard.screenChanged() }
}
