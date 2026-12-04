package io.github.w3irdrobot.damnyou15s.notify

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

private const val REST_OVER_VIBRATION_MILLIS = 400L

/** One short vibration when rest reaches zero. */
class RestVibrator(
    context: Context,
) {
    private val vibrator = context.applicationContext.getSystemService(Vibrator::class.java)

    fun restOver() {
        if (!vibrator.hasVibrator()) {
            return
        }
        val effect =
            VibrationEffect.createOneShot(
                REST_OVER_VIBRATION_MILLIS,
                VibrationEffect.DEFAULT_AMPLITUDE,
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attributes =
                VibrationAttributes
                    .Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
            vibrator.vibrate(effect, attributes)
        } else {
            vibrateWithAlarmAudioAttributes(effect)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateWithAlarmAudioAttributes(effect: VibrationEffect) {
        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()
        vibrator.vibrate(effect, attributes)
    }
}
