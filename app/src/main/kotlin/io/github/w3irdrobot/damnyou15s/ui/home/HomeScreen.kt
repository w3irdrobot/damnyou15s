package io.github.w3irdrobot.damnyou15s.ui.home

import android.Manifest
import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.notify.NotificationPermission
import io.github.w3irdrobot.damnyou15s.ui.components.AppButton
import io.github.w3irdrobot.damnyou15s.ui.components.AppTopBar
import io.github.w3irdrobot.damnyou15s.ui.components.ButtonSize
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.tapGuardedWindow
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

// The frames center Home's content a little above the middle.
private val CONTENT_BOTTOM_PADDING = 40.dp

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    notificationPermission: NotificationPermission,
    onOpenWorkout: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showRationale by remember { mutableStateOf(false) }

    // The rationale only shows where shouldAsk() is true, which is API 33+,
    // and the compiler inlines the constant, so it is safe on minSdk 26 too.
    @SuppressLint("InlinedApi")
    val postNotifications = Manifest.permission.POST_NOTIFICATIONS
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationPermission.denied = !granted
            viewModel.startWorkout(onStarted = onOpenWorkout)
        }

    // The first workout start asks for the notification with a one-line reason;
    // a denial is remembered and never asked again. The workout starts either way.
    val startWorkout: () -> Unit = {
        if (notificationPermission.shouldAsk()) {
            showRationale = true
        } else {
            viewModel.startWorkout(onStarted = onOpenWorkout)
        }
    }

    if (showRationale) {
        NotificationRationaleDialog(
            onAllow = {
                showRationale = false
                permissionLauncher.launch(postNotifications)
            },
            onNotNow = {
                showRationale = false
                notificationPermission.denied = true
                viewModel.startWorkout(onStarted = onOpenWorkout)
            },
        )
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        AppTopBar(title = "Damn You, 15s") {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = "Settings",
                    tint = Palette.inkMuted,
                )
            }
        }
        when (val state = uiState) {
            HomeUiState.Loading -> {
                // Nothing to draw until the database answers.
            }

            is HomeUiState.Idle -> {
                HomeContent(spacing = Spacing.s4) {
                    AppButton(
                        text = "Start workout",
                        onClick = startWorkout,
                        modifier = Modifier.fillMaxWidth(),
                        size = ButtonSize.Large,
                    )
                    if (state.lastWorkout != null) {
                        Text(
                            text = state.lastWorkout,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.inkMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            is HomeUiState.InProgress -> {
                HomeContent(spacing = Spacing.s1) {
                    Text("Workout in progress".uppercase(), style = CapsLabel, color = Palette.inkMuted)
                    Text(state.elapsed, style = MaterialTheme.typography.displayLarge)
                    Text(state.details, style = MaterialTheme.typography.bodyLarge, color = Palette.inkMuted)
                    // The frame puts 24 dp under the details on top of the 4 dp gap.
                    Spacer(Modifier.height(Spacing.s6 - Spacing.s1))
                    AppButton(
                        text = "Back to workout",
                        onClick = onOpenWorkout,
                        modifier = Modifier.fillMaxWidth(),
                        size = ButtonSize.Large,
                    )
                }
            }
        }
    }
}

/**
 * One line before the system prompt, shown only the first time a workout
 * starts (the frames do not draw this screen; M3 dialog with app colors).
 */
@Composable
private fun NotificationRationaleDialog(
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onNotNow,
        title = { Text("Notification") },
        text = {
            Text(
                "Keeps the workout clock on screen while you train.",
                Modifier.tapGuardedWindow(LocalTapGuard.current),
            )
        },
        confirmButton = { TextButton(onClick = onAllow) { Text("Allow") } },
        dismissButton = { TextButton(onClick = onNotNow) { Text("Not now") } },
    )
}

@Composable
private fun ColumnScope.HomeContent(
    spacing: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = Spacing.s6, end = Spacing.s6, bottom = CONTENT_BOTTOM_PADDING),
        verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
        content = content,
    )
}
