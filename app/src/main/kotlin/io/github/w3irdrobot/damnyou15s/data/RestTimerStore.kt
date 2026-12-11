package io.github.w3irdrobot.damnyou15s.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.time.Instant

private val REST_WORKOUT_ID = longPreferencesKey("rest_workout_id")
private val REST_ENDS_AT = longPreferencesKey("rest_ends_at")
private val REST_DURATION_SECONDS = intPreferencesKey("rest_duration_seconds")
private val REST_PHASE = stringPreferencesKey("rest_phase")

/**
 * The one persisted rest. Only the workout service writes it; the workout
 * screen reads it. Keeping the end timestamp here, rather than in memory, is
 * what makes a rest that ended while the app was gone read correctly when it
 * comes back.
 */
class RestTimerStore(
    private val dataStore: DataStore<Preferences>,
) {
    val state: Flow<RestTimerState?> =
        dataStore.data
            .map { preferences -> preferences.restTimerState() }
            .distinctUntilChanged()

    suspend fun replace(rest: RestTimerState) {
        dataStore.edit { preferences ->
            val currentWorkoutId = preferences[REST_WORKOUT_ID]
            // Workout ids increase. A delayed start from an older workout
            // must not replace a rest that a newer workout already started.
            val isNewerWorkout = currentWorkoutId == null || rest.workoutId >= currentWorkoutId
            if (isNewerWorkout) {
                preferences.write(rest)
            }
        }
    }

    /**
     * Clears the rest only if it still belongs to [workoutId]. A Skip from an
     * old notification must not clear a later workout's rest.
     */
    suspend fun clearWorkout(workoutId: Long) {
        dataStore.edit { preferences ->
            if (preferences[REST_WORKOUT_ID] == workoutId) {
                preferences.clearRest()
            }
        }
    }

    /** Applies +30 or −30 to the running rest belonging to [workoutId]. */
    suspend fun adjust(
        workoutId: Long,
        deltaSeconds: Int,
    ): RestTimerState? {
        var adjusted: RestTimerState? = null
        dataStore.edit { preferences ->
            val current = preferences.restTimerState()
            if (current == null || current.workoutId != workoutId || current.phase != RestPhase.RUNNING) {
                return@edit
            }
            val next = current.withAdjustment(deltaSeconds)
            preferences.write(next)
            adjusted = next
        }
        return adjusted
    }

    /**
     * Moves a due, running rest to OVER exactly once. Returns the ended rest
     * only for the caller that made the transition, so only it vibrates.
     */
    suspend fun markOverIfDue(
        workoutId: Long,
        now: Instant,
    ): RestTimerState? {
        var ended: RestTimerState? = null
        dataStore.edit { preferences ->
            val current = preferences.restTimerState()
            if (current == null || current.workoutId != workoutId || current.phase != RestPhase.RUNNING) {
                return@edit
            }
            if (now.isBefore(current.endsAt)) {
                return@edit
            }
            val over = current.copy(phase = RestPhase.OVER)
            preferences.write(over)
            ended = over
        }
        return ended
    }

    private fun Preferences.restTimerState(): RestTimerState? {
        val workoutId = this[REST_WORKOUT_ID] ?: return null
        val endsAt = this[REST_ENDS_AT] ?: return null
        val duration = this[REST_DURATION_SECONDS] ?: return null
        val phase = enumValueOrNull<RestPhase>(this[REST_PHASE]) ?: return null
        return RestTimerState(
            workoutId = workoutId,
            endsAt = Instant.ofEpochMilli(endsAt),
            durationSeconds = duration,
            phase = phase,
        )
    }

    private fun MutablePreferences.write(rest: RestTimerState) {
        this[REST_WORKOUT_ID] = rest.workoutId
        this[REST_ENDS_AT] = rest.endsAt.toEpochMilli()
        this[REST_DURATION_SECONDS] = rest.durationSeconds
        this[REST_PHASE] = rest.phase.name
    }

    private fun MutablePreferences.clearRest() {
        remove(REST_WORKOUT_ID)
        remove(REST_ENDS_AT)
        remove(REST_DURATION_SECONDS)
        remove(REST_PHASE)
    }

    companion object {
        fun open(
            file: File,
            scope: CoroutineScope,
        ): RestTimerStore = RestTimerStore(openTimerDataStore(file, scope))
    }
}

/**
 * The file the rest and the hold timer share (D-036). One that cannot be
 * read costs only the timers, never the workout.
 */
fun openTimerDataStore(
    file: File,
    scope: CoroutineScope,
): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = { file },
    )

internal inline fun <reified T : Enum<T>> enumValueOrNull(name: String?): T? =
    enumValues<T>().firstOrNull {
        it.name ==
            name
    }
