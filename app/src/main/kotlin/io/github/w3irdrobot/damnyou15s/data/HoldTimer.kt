package io.github.w3irdrobot.damnyou15s.data

import java.time.Clock
import java.time.Duration
import java.time.Instant

private const val MILLIS_PER_SECOND = 1_000L

/** Where a timed set's countdown is (D-036). */
enum class HoldPhase {
    RUNNING,
    PAUSED,

    /** It reached zero and the phone is ringing until it is silenced. */
    RINGING,

    /**
     * Done was tapped before zero. The time held is kept until the workout
     * screen has put it in the Time field and cleared the hold.
     */
    STOPPED,
}

/**
 * A timed set's countdown as the workout service owns it: the workout and the
 * movement entry it counts for, the target it started from, and its end. The
 * end is absolute, like a rest's (D-033), so any reader computes the same time
 * left. While paused or stopped, [pausedAt] holds when it stopped, and the
 * time left is frozen at `endsAt - pausedAt`.
 */
data class HoldTimerState(
    val workoutId: Long,
    val workoutMovementId: Long,
    val durationSeconds: Int,
    val phase: HoldPhase,
    val endsAt: Instant,
    val pausedAt: Instant? = null,
)

/** The clock-dependent arithmetic of a hold, kept apart so it is tested exactly. */
class HoldTimerMath(
    private val clock: Clock,
) {
    fun start(
        workoutId: Long,
        workoutMovementId: Long,
        durationSeconds: Int,
    ): HoldTimerState {
        require(durationSeconds > 0) { "A hold lasts at least one second" }
        return HoldTimerState(
            workoutId = workoutId,
            workoutMovementId = workoutMovementId,
            durationSeconds = durationSeconds,
            phase = HoldPhase.RUNNING,
            endsAt = clock.instant().plusSeconds(durationSeconds.toLong()),
        )
    }

    /** Whole seconds left, rounded up so a new hold reads its full target. */
    fun remainingSeconds(
        hold: HoldTimerState,
        now: Instant = clock.instant(),
    ): Long {
        val roundedUp = (remainingMillis(hold, now) + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
        return roundedUp.coerceAtMost(hold.durationSeconds.toLong())
    }

    /** The part of the hold still left, from 1 down to 0. */
    fun remainingFraction(
        hold: HoldTimerState,
        now: Instant = clock.instant(),
    ): Float {
        val totalMillis = hold.durationSeconds.toLong() * MILLIS_PER_SECOND
        return (remainingMillis(hold, now).toDouble() / totalMillis).toFloat().coerceIn(0f, 1f)
    }

    /**
     * How long the hold has been held, in whole seconds: the target less the
     * time left as shown, so the two always add up to the target.
     */
    fun heldSeconds(
        hold: HoldTimerState,
        now: Instant = clock.instant(),
    ): Int = (hold.durationSeconds - remainingSeconds(hold, now)).toInt()

    fun isDue(
        hold: HoldTimerState,
        now: Instant = clock.instant(),
    ): Boolean = hold.phase == HoldPhase.RUNNING && !now.isBefore(hold.endsAt)

    private fun remainingMillis(
        hold: HoldTimerState,
        now: Instant,
    ): Long {
        val until =
            when (hold.phase) {
                HoldPhase.RUNNING -> now
                HoldPhase.PAUSED, HoldPhase.STOPPED -> hold.pausedAt ?: now
                HoldPhase.RINGING -> return 0
            }
        return Duration.between(until, hold.endsAt).toMillis().coerceAtLeast(0)
    }
}
