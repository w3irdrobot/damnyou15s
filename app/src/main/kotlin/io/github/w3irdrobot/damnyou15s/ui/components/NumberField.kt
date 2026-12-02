package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.format.DECIMAL_POINT
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius
import kotlinx.coroutines.flow.filterIsInstance

private val BOX_HEIGHT = 72.dp
private val BOX_TOP_PADDING = 12.dp
private val UNDERLINE_WIDTH = 2.dp
private val LABEL_GAP = 6.dp
private val UNIT_TAP_PADDING = LABEL_GAP
private const val EMPTY_VALUE = "—"
private const val COMMA = ','

/**
 * A type-in number with its label above and unit inside (ui-handoff). Focus
 * selects the whole value so typing replaces it; an empty field shows a dash.
 * There are no steppers. An invalid value turns the label and underline to the
 * danger color and shows [error], why it is invalid, on a line under the field;
 * the colors alone are too close to the focus colors to tell apart.
 */
@Composable
fun NumberField(
    label: String,
    state: TextFieldState,
    modifier: Modifier = Modifier,
    unit: String? = null,
    keyboardType: KeyboardType = KeyboardType.Number,
    error: String? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    unitAction: UnitAction? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocus: () -> Unit = {},
) {
    var isFocused by remember { mutableStateOf(false) }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val keyboard = LocalSoftwareKeyboardController.current
    val textInteractions = remember { MutableInteractionSource() }
    SelectAllOnFocus(state, isFocused)
    SelectAllOnTap(state, textInteractions)
    val isError = error != null
    // A unit button's own padding is the gap before it, so the value and unit
    // sit as drawn instead of moving apart by the size of the touch area.
    val valueToUnitGap = if (unitAction == null) LABEL_GAP else 0.dp

    val underlineColor =
        when {
            isError -> Palette.danger
            isFocused -> Palette.accent
            else -> Palette.outlineStrong
        }
    val labelColor =
        when {
            isError -> Palette.danger
            isFocused -> Palette.accent
            else -> Palette.inkMuted
        }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(LABEL_GAP)) {
        Text(
            text = label.uppercase(),
            modifier = Modifier.padding(start = 4.dp),
            style = CapsLabel,
            color = labelColor,
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(BOX_HEIGHT)
                    .background(Palette.surfaceHigh, RoundedCornerShape(topStart = Radius.md, topEnd = Radius.md))
                    .drawBehind {
                        val y = size.height - UNDERLINE_WIDTH.toPx() / 2
                        drawLine(underlineColor, Offset(0f, y), Offset(size.width, y), UNDERLINE_WIDTH.toPx())
                    }.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        // A tap beside the value acts like a tap on it.
                        focusRequester.requestFocus()
                        keyboard?.show()
                        state.edit { selectAll() }
                    }.padding(top = BOX_TOP_PADDING),
            horizontalArrangement = Arrangement.spacedBy(valueToUnitGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalTextSelectionColors provides SelectionColors) {
                BasicTextField(
                    state = state,
                    interactionSource = textInteractions,
                    modifier =
                        Modifier
                            .width(IntrinsicSize.Min)
                            .weight(1f, fill = false)
                            .alignByBaseline()
                            .focusRequester(focusRequester)
                            .onPreviewKeyEvent { event -> forwardBack(event, backDispatcher) }
                            .semantics {
                                contentDescription = label
                                if (isError) {
                                    error("Not a valid ${label.lowercase()}")
                                }
                            }.onFocusChanged { focusState ->
                                if (focusState.isFocused && !isFocused) {
                                    onFocus()
                                }
                                isFocused = focusState.isFocused
                            },
                    inputTransformation = inputTransformation,
                    outputTransformation = outputTransformation,
                    textStyle = MaterialTheme.typography.displayMedium.copy(color = Palette.ink),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    cursorBrush = SolidColor(Palette.accent),
                    decorator = { innerTextField ->
                        Box {
                            if (state.text.isEmpty()) {
                                Text(
                                    EMPTY_VALUE,
                                    style = MaterialTheme.typography.displayMedium,
                                    color = Palette.inkFaint,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }
            if (unit != null) {
                Text(
                    text = unit,
                    modifier = Modifier.alignByBaseline().unitAction(unitAction),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Palette.inkMuted,
                    maxLines = 1,
                )
            }
        }
        if (error != null) {
            Text(
                text = error,
                modifier = Modifier.padding(start = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Palette.danger,
            )
        }
    }
}

/**
 * Makes a field's unit a button, as the distance field's unit switches its
 * movement between long and short distances (D-023). The frames do not draw
 * it, so it keeps the unit's look and adds only a ripple.
 */
class UnitAction(
    /** What the unit means, for screen readers: "Distance in miles". */
    val description: String,
    /** What a tap does: "Switch to feet". */
    val clickLabel: String,
    val onClick: () -> Unit,
)

private fun Modifier.unitAction(action: UnitAction?): Modifier {
    if (action == null) {
        return this
    }
    return this
        .clip(RoundedCornerShape(Radius.sm))
        .clickable(onClickLabel = action.clickLabel, role = Role.Button, onClick = action.onClick)
        .semantics { contentDescription = action.description }
        .padding(UNIT_TAP_PADDING)
}

/**
 * A Back press that reaches the field has already closed the keypad, since the
 * keypad takes the one that closes it. The text field would spend it clearing
 * its selection or its focus, so it goes to the screen instead, as it would
 * with no field focused.
 */
private fun forwardBack(
    event: KeyEvent,
    backDispatcher: OnBackPressedDispatcher?,
): Boolean {
    val isBack = event.key == Key.Back
    if (!isBack || backDispatcher == null) {
        return false
    }
    if (event.type == KeyEventType.KeyUp) {
        backDispatcher.onBackPressed()
    }
    return true
}

/**
 * Selects the whole value when the field gains focus without a tap, as from
 * the keypad's Next key. This runs as an effect, after a focusing tap has
 * placed its cursor, so the selection sticks.
 */
@Composable
private fun SelectAllOnFocus(
    state: TextFieldState,
    isFocused: Boolean,
) {
    LaunchedEffect(state, isFocused) {
        if (isFocused) {
            state.edit { selectAll() }
        }
    }
}

/**
 * Selects the whole value on every tap on it, focused or not, so typing always
 * replaces it. That includes a second tap after Back closed the keypad, which
 * looks like a new entry to the person typing. The selection is made when the
 * tap's press is released, after the text field has placed its cursor.
 */
@Composable
private fun SelectAllOnTap(
    state: TextFieldState,
    interactions: MutableInteractionSource,
) {
    LaunchedEffect(state, interactions) {
        interactions.interactions
            .filterIsInstance<PressInteraction.Release>()
            .collect { state.edit { selectAll() } }
    }
}

private val SelectionColors =
    TextSelectionColors(
        handleColor = Palette.accent,
        backgroundColor = Palette.surfaceHighest,
    )

/**
 * Keypads in many locales send a comma for the decimal separator; it means the
 * same as a point here. A comma used for grouping, as in "1,200", becomes
 * "1.200", which the weight rules in TypedNumbers.kt reject for its third
 * decimal. Nothing else is filtered: a key that makes the value invalid stays
 * visible and keeps the value from being saved, so a dropped keystroke can
 * never turn into a different weight.
 */
val CommaAsDecimalPoint =
    InputTransformation {
        for (index in 0 until length) {
            if (charAt(index) == COMMA) {
                replace(index, index + 1, DECIMAL_POINT)
            }
        }
    }
