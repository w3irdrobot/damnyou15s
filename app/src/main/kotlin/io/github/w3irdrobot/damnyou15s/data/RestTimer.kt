package io.github.w3irdrobot.damnyou15s.data

import java.time.Clock
import java.time.Duration
import java.time.Instant

private const val MILLIS_PER_SECOND = 1_000L

/** Whether a rest is still counting down or has reached zero. */
enum class RestPhase {
    RUNNING,
    OVER,
}

/**
 * A rest as the service owns it: which workout it belongs to, when it ends,
 * and the duration its progress line started from. The end is absolute, so a
 * reader that was not running while the rest elapsed computes the same value.
 * Adjusting the end also adjusts the duration, so the line keeps showing how
 * much of the current rest is left.
 */
data class RestTimerState(
    val workoutId: Long,
    val endsAt: Instant,
    val durationSeconds: Int,
    val phase: RestPhase,
) {
    fun withAdjustment(deltaSeconds: Int): RestTimerState {
        val adjustedDuration = durationSeconds.toLong() + deltaSeconds
        return copy(
            endsAt = endsAt.plusSeconds(deltaSeconds.toLong()),
            durationSeconds = adjustedDuration.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
        )
    }
}

/**
 * The clock-dependent arithmetic of a rest. The clock is injected so the
 * countdown is tested exactly, including just before and after zero.
 */
class RestTimerMath(
    private val clock: Clock,
) {
    fun start(
        workoutId: Long,
        durationSeconds: Int,
    ): RestTimerState {
        require(durationSeconds > 0) { "A rest lasts at least one second" }
        return RestTimerState(
            workoutId = workoutId,
            endsAt = clock.instant().plusSeconds(durationSeconds.toLong()),
            durationSeconds = durationSeconds,
            phase = RestPhase.RUNNING,
        )
    }

    /** Whole seconds left, rounded up so a new rest reads its full duration. */
    fun remainingSeconds(
        rest: RestTimerState,
        now: Instant = clock.instant(),
    ): Long {
        val remainingMillis = remainingMillis(rest, now)
        val roundedUp = (remainingMillis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
        // A UI tick can carry a timestamp from just before the rest started.
        // Never show more than the duration that was just started.
        return roundedUp.coerceAtMost(rest.durationSeconds.toLong())
    }

    /** The part of the rest still left, from 1 down to 0. */
    fun remainingFraction(
        rest: RestTimerState,
        now: Instant = clock.instant(),
    ): Float {
        val totalMillis = rest.durationSeconds.toLong() * MILLIS_PER_SECOND
        if (totalMillis <= 0) {
            return 0f
        }
        return (remainingMillis(rest, now).toDouble() / totalMillis).toFloat().coerceIn(0f, 1f)
    }

    fun isDue(
        rest: RestTimerState,
        now: Instant = clock.instant(),
    ): Boolean = rest.phase == RestPhase.RUNNING && !now.isBefore(rest.endsAt)

    private fun remainingMillis(
        rest: RestTimerState,
        now: Instant,
    ): Long = Duration.between(now, rest.endsAt).toMillis().coerceAtLeast(0)
}
