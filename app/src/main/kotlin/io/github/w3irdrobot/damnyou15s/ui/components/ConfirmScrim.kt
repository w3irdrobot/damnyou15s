package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette

/**
 * The dark full-screen scrim behind the app's dialogs, with [content]
 * centered on it. A tap on the scrim runs [onScrimTap], if given; taps that
 * land on [content] never reach it.
 */
@Composable
fun ConfirmScrim(
    onScrimTap: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .tapGuardedWindow(LocalTapGuard.current)
                .background(Palette.scrim)
                .let { scrim ->
                    if (onScrimTap == null) {
                        scrim
                    } else {
                        scrim.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onScrimTap,
                        )
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        // The card consumes its own taps so they don't fall through to the scrim.
        Box(Modifier.pointerInput(Unit) { detectTapGestures() }) {
            content()
        }
    }
}
