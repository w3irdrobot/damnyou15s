package io.github.w3irdrobot.damnyou15s.notify

import android.content.Context
import io.github.w3irdrobot.damnyou15s.data.HoldTimerState
import io.github.w3irdrobot.damnyou15s.data.HoldTimerStore
import kotlinx.coroutines.flow.Flow

internal const val ACTION_START_HOLD = "io.github.w3irdrobot.damnyou15s.START_HOLD"
internal const val ACTION_HOLD_PAUSE = "io.github.w3irdrobot.damnyou15s.HOLD_PAUSE"
internal const val ACTION_HOLD_RESUME = "io.github.w3irdrobot.damnyou15s.HOLD_RESUME"
internal const val ACTION_HOLD_STOP = "io.github.w3irdrobot.damnyou15s.HOLD_STOP"
internal const val ACTION_HOLD_CLEAR = "io.github.w3irdrobot.damnyou15s.HOLD_CLEAR"
internal const val ACTION_HOLD_ALARM = "io.github.w3irdrobot.damnyou15s.HOLD_ALARM"
internal const val EXTRA_WORKOUT_MOVEMENT_ID = "io.github.w3irdrobot.damnyou15s.WORKOUT_MOVEMENT_ID"
internal const val EXTRA_HOLD_SECONDS = "io.github.w3irdrobot.damnyou15s.HOLD_SECONDS"

/**
 * The timed-set countdown's read side for the UI and the commands it sends
 * the service (D-036). As with the rest timer, the service owns every write.
 */
class HoldTimerController(
    context: Context,
    private val store: HoldTimerStore,
) {
    private val appContext = context.applicationContext

    val state: Flow<HoldTimerState?> = store.state

    /** Counts [seconds] down for the movement entry [workoutMovementId]; any rest running ends. */
    fun start(
        workoutId: Long,
        workoutMovementId: Long,
        seconds: Int,
    ) {
        sendToWorkoutService(appContext, ACTION_START_HOLD, workoutId) {
            putExtra(EXTRA_WORKOUT_MOVEMENT_ID, workoutMovementId)
            putExtra(EXTRA_HOLD_SECONDS, seconds)
        }
    }

    fun pause(workoutId: Long) {
        sendToWorkoutService(appContext, ACTION_HOLD_PAUSE, workoutId)
    }

    fun resume(workoutId: Long) {
        sendToWorkoutService(appContext, ACTION_HOLD_RESUME, workoutId)
    }

    /** Done before zero: the hold stops, keeping the time held for the Time field. */
    fun stop(workoutId: Long) {
        sendToWorkoutService(appContext, ACTION_HOLD_STOP, workoutId)
    }

    /** Ends the hold outright: Silence, and the screen once it has taken a stopped hold's time. */
    fun clear(workoutId: Long) {
        sendToWorkoutService(appContext, ACTION_HOLD_CLEAR, workoutId)
    }
}
