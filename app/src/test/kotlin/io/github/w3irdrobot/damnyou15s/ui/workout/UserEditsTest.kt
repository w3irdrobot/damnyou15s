package io.github.w3irdrobot.damnyou15s.ui.workout

import android.app.Application
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FIELD = "Distance"

/** Which changes to a real text field count as the user's edits, which end a filled value (Draft). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class UserEditsTest {
    @get:Rule
    val compose = createComposeRule()

    private val state = TextFieldState("0.01")
    private var edits = 0

    private fun showField() {
        compose.setContent {
            BasicTextField(
                state = state,
                modifier = Modifier.semantics { contentDescription = FIELD },
                inputTransformation = userEdits { edits++ },
            )
        }
    }

    @Test
    fun clearingAndTypingBackTheSameTextAreEdits() {
        showField()

        compose.onNodeWithContentDescription(FIELD).performTextClearance()
        compose.onNodeWithContentDescription(FIELD).performTextInput("0.01")

        assertEquals("0.01", state.text.toString())
        assertEquals(2, edits)
    }

    @Test
    fun textTheAppSetsIsNotAnEdit() {
        showField()

        compose.runOnIdle { state.setTextAndPlaceCursorAtEnd("40") }
        compose.waitForIdle()

        assertEquals(0, edits)
    }
}
