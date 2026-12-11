package io.github.w3irdrobot.damnyou15s.notify

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How long a countdown rings unless it is silenced first, as the Clock app's timer does (D-036). */
internal val HOLD_RING_LIMIT: Duration = 60.seconds

// On for 600 ms, off for 400 ms, repeated from the start until stopped.
private val RING_VIBRATION = longArrayOf(0, 600, 400)
private const val REPEAT_FROM_START = 0
private const val WAKE_LOCK_TAG = "damnyou15s:hold-ringing"

/**
 * Rings for a timed set's countdown at zero (D-036): the phone's alarm sound,
 * looped on the alarm stream so it plays like the Clock app's timer, with a
 * repeating vibration, until [stop]. It holds a wake lock while ringing, so
 * the service's own [HOLD_RING_LIMIT] cutoff runs with the screen off.
 */
class HoldRinger(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val vibrator = appContext.getSystemService(Vibrator::class.java)
    private var awake: PowerManager.WakeLock? = null
    private var player: MediaPlayer? = null

    fun start() {
        stop()
        awake =
            appContext
                .getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
                .apply {
                    setReferenceCounted(false)
                    // A little past the limit, so the lock lets go even if stop never comes.
                    acquire((HOLD_RING_LIMIT + 5.seconds).inWholeMilliseconds)
                }
        vibrate()
        player = playAlarmSound()
    }

    fun stop() {
        player?.let { playing ->
            try {
                playing.stop()
            } catch (failure: IllegalStateException) {
                Log.w(TAG, "the alarm sound was not playing", failure)
            }
            playing.release()
        }
        player = null
        vibrator.cancel()
        awake?.release()
        awake = null
    }

    private fun vibrate() {
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(RING_VIBRATION, REPEAT_FROM_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attributes = VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_ALARM).build()
            vibrator.vibrate(effect, attributes)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, ALARM_AUDIO)
        }
    }

    /** The alarm sound looping, or null if the phone has none that plays; the vibration still runs. */
    private fun playAlarmSound(): MediaPlayer? {
        val sound = alarmSoundUri() ?: return null
        val playing = MediaPlayer()
        return try {
            playing.setAudioAttributes(ALARM_AUDIO)
            playing.setDataSource(appContext, sound)
            playing.isLooping = true
            playing.prepare()
            playing.start()
            playing
        } catch (failure: IOException) {
            unplayable(playing, failure)
        } catch (failure: IllegalStateException) {
            unplayable(playing, failure)
        } catch (failure: IllegalArgumentException) {
            unplayable(playing, failure)
        } catch (failure: SecurityException) {
            unplayable(playing, failure)
        }
    }

    private fun unplayable(
        player: MediaPlayer,
        failure: Exception,
    ): MediaPlayer? {
        Log.w(TAG, "could not play the alarm sound", failure)
        player.release()
        return null
    }

    private fun alarmSoundUri(): Uri? =
        RingtoneManager.getActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_RINGTONE)

    private companion object {
        const val TAG = "HoldRinger"

        val ALARM_AUDIO: AudioAttributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
    }
}
