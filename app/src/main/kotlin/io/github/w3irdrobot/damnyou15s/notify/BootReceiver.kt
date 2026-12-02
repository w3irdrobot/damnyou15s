package io.github.w3irdrobot.damnyou15s.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.w3irdrobot.damnyou15s.DamnYouApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Brings the notification back after a reboot if a workout was still open.
 * specialUse is not on the Android 15 list of types barred from
 * BOOT_COMPLETED (camera, dataSync, media playback, media projection,
 * microphone, phone call), so this is allowed there.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as DamnYouApplication
        val pending = goAsync()
        app.container.appScope.launch {
            try {
                // The app's own observer may start the service too; a second
                // start only promotes the same notification again.
                val workoutOpen =
                    app.container.workoutRepository.activeWorkout
                        .first() != null
                if (workoutOpen) {
                    WorkoutService.requestStart(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
