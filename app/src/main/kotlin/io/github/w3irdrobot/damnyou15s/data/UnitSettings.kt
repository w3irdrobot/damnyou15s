package io.github.w3irdrobot.damnyou15s.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

private val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
private val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
private val DEFAULT_REST_SECONDS_KEY = intPreferencesKey("default_rest_seconds")

/** The three settings as one value, for a backup to carry. */
data class SettingsSnapshot(
    val weight: WeightUnit,
    val distance: DistanceUnit,
    val defaultRestSeconds: Int,
)

// Only the long units are settings; a movement's scale picks ft or m (D-023).
private val DISTANCE_SETTINGS = setOf(DistanceUnit.MI, DistanceUnit.KM)

/**
 * The lb/kg and mi/km settings (D-004) and the rest timer's one default
 * (D-009). Unit choices change only how values are shown and typed; stored
 * values are always grams, millimeters, and seconds.
 */
class UnitSettings(
    private val dataStore: DataStore<Preferences>,
) {
    /** The current units; lb and mi until changed, as the frames draw them. */
    val units: Flow<DisplayUnits> =
        dataStore.data
            .map(::displayUnits)
            .distinctUntilChanged()

    /** The rest a newly logged set starts from; 2:00 until changed. */
    val defaultRestSeconds: Flow<Int> =
        dataStore.data
            .map(::restSeconds)
            .distinctUntilChanged()

    /** Every setting as it stands now, defaults included, for an export. */
    suspend fun snapshot(): SettingsSnapshot {
        val preferences = dataStore.data.first()
        val units = displayUnits(preferences)
        return SettingsSnapshot(units.weight, units.distance, restSeconds(preferences))
    }

    /** Puts back a snapshot in one DataStore edit, which is atomic. */
    suspend fun restore(snapshot: SettingsSnapshot) {
        require(snapshot.distance in DISTANCE_SETTINGS) { "The distance setting is mi or km, not ${snapshot.distance}" }
        require(snapshot.defaultRestSeconds in VALID_REST_SECONDS) { "A default rest lasts from 1 second to 99:59:59" }
        dataStore.edit { preferences ->
            preferences[WEIGHT_UNIT] = snapshot.weight.name
            preferences[DISTANCE_UNIT] = snapshot.distance.name
            preferences[DEFAULT_REST_SECONDS_KEY] = snapshot.defaultRestSeconds
        }
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        dataStore.edit { it[WEIGHT_UNIT] = unit.name }
    }

    /** [unit] is MI or KM; a movement's scale picks ft or m from it. */
    suspend fun setDistanceUnit(unit: DistanceUnit) {
        require(unit in DISTANCE_SETTINGS) { "The distance setting is mi or km, not $unit" }
        dataStore.edit { it[DISTANCE_UNIT] = unit.name }
    }

    /** [seconds] is the whole, positive length the default-rest field accepts. */
    suspend fun setDefaultRestSeconds(seconds: Int) {
        require(seconds in VALID_REST_SECONDS) { "A default rest lasts from 1 second to 99:59:59" }
        dataStore.edit { it[DEFAULT_REST_SECONDS_KEY] = seconds }
    }

    companion object {
        const val DEFAULT_REST_SECONDS = 120

        /** Six time digits, as the field accepts: 99:59:59 at most. */
        const val MAX_REST_SECONDS = 359_999
        val VALID_REST_SECONDS = 1..MAX_REST_SECONDS

        /**
         * The settings kept in [file]. A file that cannot be read is replaced
         * with the defaults, since every screen that shows a weight or distance
         * reads it and would otherwise fail to open.
         */
        fun open(
            file: File,
            scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        ): UnitSettings {
            val dataStore =
                PreferenceDataStoreFactory.create(
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                    scope = scope,
                    produceFile = { file },
                )
            return UnitSettings(dataStore)
        }
    }
}

private fun displayUnits(preferences: Preferences): DisplayUnits {
    val defaults = DisplayUnits()
    return DisplayUnits(
        weight = enumOrNull<WeightUnit>(preferences[WEIGHT_UNIT]) ?: defaults.weight,
        distance = enumOrNull<DistanceUnit>(preferences[DISTANCE_UNIT]) ?: defaults.distance,
    )
}

private fun restSeconds(preferences: Preferences): Int =
    preferences[DEFAULT_REST_SECONDS_KEY]
        ?.takeIf { it in UnitSettings.VALID_REST_SECONDS } ?: UnitSettings.DEFAULT_REST_SECONDS

private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? = enumValues<T>().firstOrNull { it.name == name }
