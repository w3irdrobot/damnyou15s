package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val DELETE_ICON_SIZE = 22.dp
private val DELETE_TEXT_GAP = 6.dp
private val DELETE_EDGE_PADDING = 16.dp

/** How far the row slides when the delete affordance is revealed. */
private val REVEAL_WIDTH = 104.dp

/** The two resting points of the drag: closed, and delete revealed. */
private enum class SwipeValue { Settled, Revealed }

/**
 * Which row of a screen has its Delete open, so at most one does: revealing
 * one row closes the row that was open, and tapping anywhere closes what is
 * open (D-034). One per screen, created by [SwipeRevealProvider].
 */
class SwipeRevealState {
    /** The row whose Delete is showing, or null when none is. */
    var revealedRow: Any? by mutableStateOf(null)
        private set

    internal fun reveal(rowId: Any) {
        revealedRow = rowId
    }

    /** Closes the open row if it is [rowId]; a row closing late can't close another. */
    internal fun close(rowId: Any) {
        if (revealedRow == rowId) revealedRow = null
    }

    /** Closes whatever is open. */
    internal fun dismiss() {
        revealedRow = null
    }
}

internal val LocalSwipeReveal =
    staticCompositionLocalOf<SwipeRevealState> { error("SwipeToDelete needs SwipeRevealProvider around its screen") }

/**
 * Provides the screen's [SwipeRevealState] and closes the open Delete on any
 * tap that lands in [content], so a tap elsewhere never leaves a Delete armed.
 */
@Composable
fun SwipeRevealProvider(content: @Composable BoxScope.() -> Unit) {
    val reveal = remember { SwipeRevealState() }
    CompositionLocalProvider(LocalSwipeReveal provides reveal) {
        Box(Modifier.fillMaxSize().closeSwipeRevealOnTap()) {
            content()
        }
    }
}

/** Closes the open Delete on any tap, wherever it lands; the tap itself is not consumed. */
fun Modifier.closeSwipeRevealOnTap(): Modifier =
    composed {
        val reveal = LocalSwipeReveal.current
        pointerInput(reveal) {
            awaitEachGesture {
                // The initial pass sees the tap before any child does, so the row is closed before the tap acts.
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                reveal.dismiss()
            }
        }
    }

/**
 * A row that swipes left to reveal a Delete button, as drawn: the affordance
 * slides in from the end edge on a danger-tinted background, and the delete
 * happens only when that button is tapped, so a swipe alone never costs the
 * row (D-034). [onDelete] is backed by the caller with an Undo snackbar
 * instead of a confirmation dialog. [rowId] identifies the row to the screen's
 * [SwipeRevealState], so one row's reveal closes another's. [content] should
 * be opaque and share [shape], so only the part of it that has slid away
 * shows the background.
 */
@Composable
fun SwipeToDelete(
    shape: Shape,
    onDelete: () -> Unit,
    rowId: Any,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reveal = LocalSwipeReveal.current
    val scope = rememberCoroutineScope()
    val revealPx = with(LocalDensity.current) { REVEAL_WIDTH.toPx() }
    val anchors =
        remember(revealPx) {
            DraggableAnchors {
                SwipeValue.Settled at 0f
                SwipeValue.Revealed at -revealPx
            }
        }
    // Plain remember, not saveable: a lazy list keeps saveable state by key,
    // and undo puts a deleted row back under the id it was deleted with, so a
    // saved "revealed" state would come back with it. Every row that appears
    // starts closed.
    val state =
        remember {
            AnchoredDraggableState(initialValue = SwipeValue.Settled).also { it.updateAnchors(anchors) }
        }
    SideEffect { state.updateAnchors(anchors) }

    // One row per screen: report where this row rests, and close when the screen opens another.
    val isRevealed = reveal.revealedRow == rowId
    LaunchedEffect(state.currentValue) {
        when (state.currentValue) {
            SwipeValue.Revealed -> reveal.reveal(rowId)
            SwipeValue.Settled -> reveal.close(rowId)
        }
    }
    LaunchedEffect(isRevealed) {
        if (!isRevealed && state.currentValue == SwipeValue.Revealed) {
            state.animateTo(SwipeValue.Settled, tween())
        }
    }
    DisposableEffect(reveal) {
        onDispose { reveal.close(rowId) }
    }

    Box(modifier.clip(shape)) {
        DeleteStrip(state, onDelete)
        Box(
            Modifier
                .offset { IntOffset(state.requireOffset().roundToInt(), 0) }
                .anchoredDraggable(state, Orientation.Horizontal),
        ) {
            content()
            CollapseWhenRevealed(state, scope)
        }
    }
}

/** The danger strip behind the row, with the Delete button on its exposed part. */
@Composable
private fun BoxScope.DeleteStrip(
    state: AnchoredDraggableState<SwipeValue>,
    onDelete: () -> Unit,
) {
    // Behind the row until it is swiped away, so a screen reader must not
    // read it from, or find it in, every row.
    val exposedWhileRevealed =
        if (state.currentValue == SwipeValue.Revealed) {
            Modifier
        } else {
            Modifier.clearAndSetSemantics {}
        }
    Box(Modifier.matchParentSize().background(Palette.dangerDim))
    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .width(REVEAL_WIDTH)
            .then(exposedWhileRevealed)
            .clickable(onClick = onDelete)
            .padding(end = DELETE_EDGE_PADDING),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DELETE_TEXT_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = null,
                tint = Palette.danger,
                modifier = Modifier.size(DELETE_ICON_SIZE),
            )
            Text("Delete", color = Palette.danger, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * While the delete is revealed, the row's own tap no longer acts — it closes
 * the reveal instead, so opening the sheet takes a second, deliberate tap on
 * a closed row.
 */
@Composable
private fun BoxScope.CollapseWhenRevealed(
    state: AnchoredDraggableState<SwipeValue>,
    scope: CoroutineScope,
) {
    if (state.currentValue == SwipeValue.Revealed) {
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(state) {
                    detectTapGestures { scope.launch { state.animateTo(SwipeValue.Settled, tween()) } }
                },
        )
    }
}
