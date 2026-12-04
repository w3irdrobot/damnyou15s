package io.github.w3irdrobot.damnyou15s.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

/**
 * The unit and rest choices. A choice is written in [writeScope], which
 * outlives the screen, so leaving Settings right after a tap cannot cancel it.
 */
class SettingsViewModel(
    private val unitSettings: UnitSettings,
    private val writeScope: CoroutineScope,
) : ViewModel() {
    /** Null until the settings are read, so the choices never flash a default. */
    val units: StateFlow<DisplayUnits?> =
        unitSettings.units.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Null until the setting is read, so the row never flashes 2:00. */
    val defaultRestSeconds: StateFlow<Int?> =
        unitSettings.defaultRestSeconds.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            null,
        )

    fun setWeightUnit(unit: WeightUnit) {
        writeScope.launch { unitSettings.setWeightUnit(unit) }
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        writeScope.launch { unitSettings.setDistanceUnit(unit) }
    }

    fun setDefaultRestSeconds(seconds: Int) {
        writeScope.launch { unitSettings.setDefaultRestSeconds(seconds) }
    }
}
