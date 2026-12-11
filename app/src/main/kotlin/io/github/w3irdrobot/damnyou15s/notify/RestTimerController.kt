package io.github.w3irdrobot.damnyou15s.notify

import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.w3irdrobot.damnyou15s.data.RestTimerState
import io.github.w3irdrobot.damnyou15s.data.RestTimerStore
import kotlinx.coroutines.flow.Flow

internal const val EXTRA_WORKOUT_ID = "io.github.w3irdrobot.damnyou15s.WORKOUT_ID"
internal const val ACTION_START_REST = "io.github.w3irdrobot.damnyou15s.START_REST"
internal const val ACTION_REST_MINUS_30 = "io.github.w3irdrobot.damnyou15s.REST_MINUS_30"
internal const val ACTION_REST_PLUS_30 = "io.github.w3irdrobot.damnyou15s.REST_PLUS_30"
internal const val ACTION_REST_SKIP = "io.github.w3irdrobot.damnyou15s.REST_SKIP"
internal const val ACTION_REST_ALARM = "io.github.w3irdrobot.damnyou15s.REST_ALARM"

/**
 * The rest timer's read side for the UI plus the commands it sends to the
 * service. The service owns every write; a command is only a request, so a
 * tap cannot leave a second owner of the timer.
 */
class RestTimerController(
    context: Context,
    private val store: RestTimerStore,
) {
    private val appContext = context.applicationContext

    val state: Flow<RestTimerState?> = store.state

    fun start(workoutId: Long) {
        send(ACTION_START_REST, workoutId)
    }

    fun subtractThirtySeconds(workoutId: Long) {
        send(ACTION_REST_MINUS_30, workoutId)
    }

    fun addThirtySeconds(workoutId: Long) {
        send(ACTION_REST_PLUS_30, workoutId)
    }

    fun skip(workoutId: Long) {
        send(ACTION_REST_SKIP, workoutId)
    }

    private fun send(
        action: String,
        workoutId: Long,
    ) {
        sendToWorkoutService(appContext, action, workoutId)
    }
}

/**
 * Sends a timer command to the workout service, which owns every timer
 * write. [extras] adds what the command carries beyond the workout id.
 */
internal fun sendToWorkoutService(
    appContext: Context,
    action: String,
    workoutId: Long,
    extras: Intent.() -> Unit = {},
) {
    val intent =
        Intent(appContext, WorkoutService::class.java)
            .setAction(action)
            .putExtra(EXTRA_WORKOUT_ID, workoutId)
            .apply(extras)
    try {
        appContext.startForegroundService(intent)
    } catch (failure: RuntimeException) {
        Log.w(TIMER_COMMAND_TAG, "could not send $action", failure)
    }
}

private const val TIMER_COMMAND_TAG = "TimerCommand"
