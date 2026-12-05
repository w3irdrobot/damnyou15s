package io.github.w3irdrobot.damnyou15s

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.w3irdrobot.damnyou15s.notify.WorkoutNotification
import io.github.w3irdrobot.damnyou15s.ui.AppNavHost
import io.github.w3irdrobot.damnyou15s.ui.components.BackKeyFilter
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.WindowTouchFilter
import io.github.w3irdrobot.damnyou15s.ui.components.filterBackKey
import io.github.w3irdrobot.damnyou15s.ui.theme.DamnYouTheme

class MainActivity : ComponentActivity() {
    private var openWorkoutRequest by mutableStateOf(false)
    private lateinit var touchFilter: WindowTouchFilter

    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is dark only, so the system bars always get light icons.
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)
        super.onCreate(savedInstanceState)
        // A recreated activity (rotation, restore) and a launch from recents
        // carry the notification tap's old intent; only a fresh tap counts.
        val isRecreated = savedInstanceState != null
        val isFromRecents = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (!isRecreated && !isFromRecents) {
            openWorkoutRequest = takeOpenWorkout(intent)
        }
        val container = (application as DamnYouApplication).container
        touchFilter = WindowTouchFilter(container.tapGuard)
        // The double-tap rule also judges every system Back that isn't the
        // keypad's or a sheet's. It wraps the window's callback because androidx
        // keeps the activity's dispatchKeyEvent to itself.
        filterBackKey(window, BackKeyFilter(container.tapGuard))
        setContent {
            DamnYouTheme {
                CompositionLocalProvider(LocalTapGuard provides container.tapGuard) {
                    AppNavHost(
                        container,
                        openWorkout = openWorkoutRequest,
                        onOpenWorkoutHandled = { openWorkoutRequest = false },
                    )
                }
            }
        }
    }

    // The app's double-tap rule sees every touch on the main window first.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        touchFilter.ignores(event) || super.dispatchTouchEvent(event)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (takeOpenWorkout(intent)) {
            openWorkoutRequest = true
        }
    }

    /** Whether [intent] is a notification tap, removing the extra so it is handled once. */
    private fun takeOpenWorkout(intent: Intent): Boolean {
        val isNotificationTap = intent.getBooleanExtra(WorkoutNotification.EXTRA_OPEN_WORKOUT, false)
        intent.removeExtra(WorkoutNotification.EXTRA_OPEN_WORKOUT)
        return isNotificationTap
    }
}
