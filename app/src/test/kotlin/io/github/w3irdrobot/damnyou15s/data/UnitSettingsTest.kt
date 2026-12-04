package io.github.w3irdrobot.damnyou15s.data

import io.github.w3irdrobot.damnyou15s.format.DisplayUnits
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// No preferences file holds these: a run of 0xFF is a protobuf varint that never ends.
private val NOT_A_SETTINGS_FILE = ByteArray(16) { 0xFF.toByte() }

class UnitSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun closeDataStore() {
        scope.cancel()
    }

    @Test
    fun anUnreadableSettingsFileReadsAsTheDefaults() {
        val file = folder.newFile("settings.preferences_pb")
        file.writeBytes(NOT_A_SETTINGS_FILE)

        val units = runBlocking { UnitSettings.open(file, scope).units.first() }

        assertEquals(DisplayUnits(), units)
    }

    @Test
    fun theDefaultRestIsTwoMinutesUntilChanged() {
        val file = folder.newFile("settings.preferences_pb")
        val settings = UnitSettings.open(file, scope)

        val initial = runBlocking { settings.defaultRestSeconds.first() }
        runBlocking { settings.setDefaultRestSeconds(90) }
        val changed = runBlocking { settings.defaultRestSeconds.first() }

        assertEquals(UnitSettings.DEFAULT_REST_SECONDS, initial)
        assertEquals(90, changed)
    }

    @Test
    fun anUnreadableSettingsFileStillReadsTheDefaultRest() {
        val file = folder.newFile("settings.preferences_pb")
        file.writeBytes(NOT_A_SETTINGS_FILE)

        val settings = UnitSettings.open(file, scope)
        val rest = runBlocking { settings.defaultRestSeconds.first() }

        assertEquals(UnitSettings.DEFAULT_REST_SECONDS, rest)
    }

    @Test
    fun aChoiceCanBeMadeAfterAnUnreadableFileIsReplaced() {
        val file = folder.newFile("settings.preferences_pb")
        file.writeBytes(NOT_A_SETTINGS_FILE)
        val settings = UnitSettings.open(file, scope)

        val units =
            runBlocking {
                settings.setWeightUnit(WeightUnit.KG)
                settings.units.first()
            }

        assertEquals(WeightUnit.KG, units.weight)
    }
}
