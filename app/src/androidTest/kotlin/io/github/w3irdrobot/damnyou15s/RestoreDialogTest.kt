package io.github.w3irdrobot.damnyou15s

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.w3irdrobot.damnyou15s.ui.components.LocalTapGuard
import io.github.w3irdrobot.damnyou15s.ui.components.TapGuard
import io.github.w3irdrobot.damnyou15s.ui.settings.RestoreConfirmDialog
import io.github.w3irdrobot.damnyou15s.ui.theme.DamnYouTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RestoreDialogTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun namesTheFileCountsAndBodyWeight() {
        show(onCancel = {}, onReplace = {})

        compose.onNodeWithText("Replace everything?").assertIsDisplayed()
        compose
            .onNodeWithText(
                "damnyou15s-2026-11-30.json holds 486 workouts and 52 body weight entries. " +
                    "Restoring replaces all workouts, movements, body weight and settings on this phone " +
                    "with what is in the file.",
            ).assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithText("Replace").assertIsDisplayed()
    }

    @Test
    fun replaceRunsItsCallback() {
        var replaced = false
        show(onCancel = {}, onReplace = { replaced = true })

        compose.onNodeWithText("Replace").performClick()

        assertTrue(replaced)
    }

    private fun show(
        onCancel: () -> Unit,
        onReplace: () -> Unit,
    ) {
        compose.setContent {
            CompositionLocalProvider(LocalTapGuard provides TapGuard()) {
                DamnYouTheme {
                    RestoreConfirmDialog(
                        fileName = "damnyou15s-2026-11-30.json",
                        workouts = 486,
                        bodyWeightEntries = 52,
                        onCancel = onCancel,
                        onReplace = onReplace,
                    )
                }
            }
        }
    }
}
