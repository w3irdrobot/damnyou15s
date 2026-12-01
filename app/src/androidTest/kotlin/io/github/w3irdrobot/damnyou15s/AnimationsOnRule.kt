package io.github.w3irdrobot.damnyou15s

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

private val ANIMATION_SCALES =
    listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")

/**
 * Turns the system animations on for a test, as they are on a phone, and puts
 * the old settings back after. The test emulator runs with them off, which
 * hides bugs that need a screen change still in progress.
 */
class AnimationsOnRule : ExternalResource() {
    private var saved: Map<String, String> = emptyMap()

    override fun before() {
        saved = ANIMATION_SCALES.associateWith { shell("settings get global $it").trim() }
        ANIMATION_SCALES.forEach { shell("settings put global $it 1") }
    }

    override fun after() {
        saved.forEach { (scale, value) ->
            if (value == "null") {
                shell("settings delete global $scale")
            } else {
                shell("settings put global $scale $value")
            }
        }
    }

    private fun shell(command: String): String {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText() }
    }
}
