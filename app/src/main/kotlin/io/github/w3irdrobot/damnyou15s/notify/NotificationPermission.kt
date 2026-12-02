package io.github.w3irdrobot.damnyou15s.notify

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit

/**
 * Whether Start workout asks for the notification first. Remembers one bit:
 * once the user turns the prompt down, workouts start without asking again.
 */
class NotificationPermission(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var denied: Boolean
        get() = prefs.getBoolean(KEY_DENIED, false)
        set(value) = prefs.edit { putBoolean(KEY_DENIED, value) }

    /** True on Android 13+, where posting needs the runtime permission, until it is granted or turned down. */
    fun shouldAsk(): Boolean {
        val isRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (!isRuntimePermission) {
            return false
        }
        val permissionState = appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
        val isGranted = permissionState == PackageManager.PERMISSION_GRANTED
        return !isGranted && !denied
    }

    private companion object {
        const val PREFS_NAME = "notifications"
        const val KEY_DENIED = "post_notifications_denied"
    }
}
