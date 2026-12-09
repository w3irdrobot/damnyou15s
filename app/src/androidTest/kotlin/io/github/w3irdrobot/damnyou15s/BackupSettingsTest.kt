package io.github.w3irdrobot.damnyou15s

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupSettingsTest {
    @get:Rule
    val compose = createAppRule()

    @Test
    fun settingsOffersExportAndRestoreWithTheFramesExplanation() {
        grantNotificationPermission()
        compose.waitForText("Start workout")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("YOUR DATA")

        compose.onNodeWithText("Import from StrengthLog").assertIsDisplayed()
        compose.onNodeWithText("Export to a file").assertIsDisplayed()
        compose.onNodeWithText("Restore from a file").assertIsDisplayed()
        compose
            .onNodeWithText(
                "Everything stays on this phone. Export writes all of it to one JSON file you can keep anywhere.",
            ).assertIsDisplayed()
    }
}
