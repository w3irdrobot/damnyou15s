package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.R
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Spacing

private val SEARCH_HEIGHT = 56.dp

@Composable
fun SearchField(
    state: TextFieldState,
    onBack: () -> Unit,
    placeholder: String,
) {
    Row(
        modifier =
            Modifier
                .padding(start = Spacing.s4, top = Spacing.s4, end = Spacing.s4, bottom = Spacing.s2)
                .fillMaxWidth()
                .heightIn(min = SEARCH_HEIGHT)
                .background(Palette.surfaceHigh, CircleShape)
                .padding(horizontal = Spacing.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        BasicTextField(
            state = state,
            modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Palette.ink),
            cursorBrush = SolidColor(Palette.ink),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorator = { input ->
                Box(Modifier.padding(vertical = Spacing.s3)) {
                    if (state.text.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Palette.inkMuted)
                    }
                    input()
                }
            },
        )
        if (state.text.isNotEmpty()) {
            IconButton(onClick = state::clearText) {
                Icon(painterResource(R.drawable.ic_close), "Clear search", tint = Palette.inkMuted)
            }
        }
    }
}
