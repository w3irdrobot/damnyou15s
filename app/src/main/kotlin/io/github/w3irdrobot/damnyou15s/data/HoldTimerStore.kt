package io.github.w3irdrobot.damnyou15s.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.time.Duration
import java.time.Instant

private val HOLD_WORKOUT_ID = longPreferencesKey("hold_workout_id")
private val HOLD_ENTRY_ID = longPreferencesKey("hold_workout_movement_id")
private val HOLD_DURATION_SECONDS = intPreferencesKey("hold_duration_seconds")
private val HOLD_PHASE = stringPreferencesKey("hold_phase")
private val HOLD_ENDS_AT = longPreferencesKey("hold_ends_at")
private val HOLD_PAUSED_AT = longPreferencesKey("hold_paused_at")

/**
 * The one persisted hold (D-036), kept in the rest timer's file. As with the
 * rest, only the workout service writes it and the workout screen reads it,
 * and every change checks it still belongs to the workout the caller names.
 */
class HoldTimerStore(
    private val dataStore: DataStore<Preferences>,
) {
    val state: Flow<HoldTimerState?> =
        dataStore.data
            .map { preferences -> preferences.holdTimerState() }
            .distinctUntilChanged()

    suspend fun replace(hold: HoldTimerState) {
        dataStore.edit { preferences ->
            val currentWorkoutId = preferences[HOLD_WORKOUT_ID]
            // As with rests: a delayed start from an older workout never
            // replaces the hold a newer one started.
            if (currentWorkoutId == null || hold.workoutId >= currentWorkoutId) {
                preferences.write(hold)
            }
        }
    }

    /** Clears the hold only if it still belongs to [workoutId]. */
    suspend fun clearWorkout(workoutId: Long) {
        dataStore.edit { preferences ->
            if (preferences[HOLD_WORKOUT_ID] == workoutId) {
                preferences.clearHold()
            }
        }
    }

    /** Clears the hold only if it is still exactly [hold], as when a ringing one times out. */
    suspend fun clearIfStill(hold: HoldTimerState) {
        dataStore.edit { preferences ->
            if (preferences.holdTimerState() == hold) {
                preferences.clearHold()
            }
        }
    }

    /** Freezes [workoutId]'s running hold at [now], unless it has already reached zero. */
    suspend fun pause(
        workoutId: Long,
        now: Instant,
    ) = update(workoutId) { current ->
        current
            .takeIf { it.phase == HoldPhase.RUNNING && now.isBefore(it.endsAt) }
            ?.copy(phase = HoldPhase.PAUSED, pausedAt = now)
    }

    /** Starts [workoutId]'s paused hold again from where it stopped. */
    suspend fun resume(
        workoutId: Long,
        now: Instant,
    ) = update(workoutId) { current ->
        val pausedAt = current.pausedAt
        if (current.phase != HoldPhase.PAUSED || pausedAt == null) {
            null
        } else {
            val left = Duration.between(pausedAt, current.endsAt)
            current.copy(phase = HoldPhase.RUNNING, endsAt = now.plus(left), pausedAt = null)
        }
    }

    /**
     * Ends [workoutId]'s running or paused hold early at [now], keeping the
     * time held for the workout screen. A running hold already past zero
     * stops at its end, so it never reads as held longer than its target.
     */
    suspend fun stop(
        workoutId: Long,
        now: Instant,
    ) = update(workoutId) { current ->
        when (current.phase) {
            HoldPhase.RUNNING -> {
                val stoppedAt = if (now.isBefore(current.endsAt)) now else current.endsAt
                current.copy(phase = HoldPhase.STOPPED, pausedAt = stoppedAt)
            }

            HoldPhase.PAUSED -> {
                current.copy(phase = HoldPhase.STOPPED)
            }

            HoldPhase.RINGING, HoldPhase.STOPPED -> {
                null
            }
        }
    }

    /**
     * Moves a due, running hold to RINGING exactly once. Returns the ringing
     * hold only for the caller that made the change, so only it rings.
     */
    suspend fun markRingingIfDue(
        workoutId: Long,
        now: Instant,
    ): HoldTimerState? =
        update(workoutId) { current ->
            current
                .takeIf { it.phase == HoldPhase.RUNNING && !now.isBefore(it.endsAt) }
                ?.copy(phase = HoldPhase.RINGING)
        }

    /** Writes what [change] makes of [workoutId]'s hold and returns it; null, and no write, when it makes nothing. */
    private suspend fun update(
        workoutId: Long,
        change: (HoldTimerState) -> HoldTimerState?,
    ): HoldTimerState? {
        var changed: HoldTimerState? = null
        dataStore.edit { preferences ->
            val current = preferences.holdTimerState()?.takeIf { it.workoutId == workoutId } ?: return@edit
            val next = change(current) ?: return@edit
            preferences.write(next)
            changed = next
        }
        return changed
    }

    private fun Preferences.holdTimerState(): HoldTimerState? {
        val workoutId = this[HOLD_WORKOUT_ID] ?: return null
        val entryId = this[HOLD_ENTRY_ID] ?: return null
        val duration = this[HOLD_DURATION_SECONDS] ?: return null
        val phase = enumValueOrNull<HoldPhase>(this[HOLD_PHASE]) ?: return null
        val endsAt = this[HOLD_ENDS_AT] ?: return null
        val pausedAt = this[HOLD_PAUSED_AT]
        val isFrozen = phase == HoldPhase.PAUSED || phase == HoldPhase.STOPPED
        if (isFrozen && pausedAt == null) return null
        return HoldTimerState(
            workoutId = workoutId,
            workoutMovementId = entryId,
            durationSeconds = duration,
            phase = phase,
            endsAt = Instant.ofEpochMilli(endsAt),
            pausedAt = pausedAt?.let(Instant::ofEpochMilli),
        )
    }

    private fun MutablePreferences.write(hold: HoldTimerState) {
        this[HOLD_WORKOUT_ID] = hold.workoutId
        this[HOLD_ENTRY_ID] = hold.workoutMovementId
        this[HOLD_DURATION_SECONDS] = hold.durationSeconds
        this[HOLD_PHASE] = hold.phase.name
        this[HOLD_ENDS_AT] = hold.endsAt.toEpochMilli()
        val pausedAt = hold.pausedAt
        if (pausedAt == null) remove(HOLD_PAUSED_AT) else this[HOLD_PAUSED_AT] = pausedAt.toEpochMilli()
    }

    private fun MutablePreferences.clearHold() {
        remove(HOLD_WORKOUT_ID)
        remove(HOLD_ENTRY_ID)
        remove(HOLD_DURATION_SECONDS)
        remove(HOLD_PHASE)
        remove(HOLD_ENDS_AT)
        remove(HOLD_PAUSED_AT)
    }

    companion object {
        fun open(
            file: File,
            scope: CoroutineScope,
        ): HoldTimerStore = HoldTimerStore(openTimerDataStore(file, scope))
    }
}
