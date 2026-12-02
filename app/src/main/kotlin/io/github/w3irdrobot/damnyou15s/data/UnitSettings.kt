package io.github.w3irdrobot.damnyou15s.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

private val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
private val DISTANCE_UNIT = stringPreferencesKey("distance_unit")

// Only the long units are settings; a movement's scale picks ft or m (D-023).
private val DISTANCE_SETTINGS = setOf(DistanceUnit.MI, DistanceUnit.KM)

/**
 * The lb/kg and mi/km settings (D-004). They change only how values are shown
 * and typed; stored values are always grams and millimeters.
 */
class UnitSettings(
    private val dataStore: DataStore<Preferences>,
) {
    /** The current units; lb and mi until changed, as the frames draw them. */
    val units: Flow<DisplayUnits> =
        dataStore.data
            .map { preferences ->
                val defaults = DisplayUnits()
                DisplayUnits(
                    weight = enumOrNull<WeightUnit>(preferences[WEIGHT_UNIT]) ?: defaults.weight,
                    distance = enumOrNull<DistanceUnit>(preferences[DISTANCE_UNIT]) ?: defaults.distance,
                )
            }.distinctUntilChanged()

    suspend fun setWeightUnit(unit: WeightUnit) {
        dataStore.edit { it[WEIGHT_UNIT] = unit.name }
    }

    /** [unit] is MI or KM; a movement's scale picks ft or m from it. */
    suspend fun setDistanceUnit(unit: DistanceUnit) {
        require(unit in DISTANCE_SETTINGS) { "The distance setting is mi or km, not $unit" }
        dataStore.edit { it[DISTANCE_UNIT] = unit.name }
    }

    companion object {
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

private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? = enumValues<T>().firstOrNull { it.name == name }
