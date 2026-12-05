package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

/**
 * The canvas's Snackbar (FEnQTQUdP-): a cream bar with dark text and one
 * action, floating above whatever is docked at the bottom of the screen.
 */
@Composable
fun AppSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState, modifier.padding(Spacing.s4)) { data ->
        MarksScreenChanges()
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(Radius.sm),
            containerColor = Palette.ink,
            contentColor = Palette.ground,
            actionColor = Palette.onAccent,
        )
    }
}
