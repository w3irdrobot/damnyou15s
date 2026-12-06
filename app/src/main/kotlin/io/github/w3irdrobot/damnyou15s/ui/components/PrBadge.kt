package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import io.github.w3irdrobot.damnyou15s.ui.theme.CapsLabel
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import io.github.w3irdrobot.damnyou15s.ui.theme.Radius

private const val POP_FROM_SCALE = 0.6f
private const val FULL_SCALE = 1f
private val POP_SPRING =
    spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)

/**
 * The record marker: a small PR pill in sand, as the canvas draws it on set
 * rows, in the Records block, and beside the History list's counts. [pop]
 * runs the small pop once, as when the set was just logged.
 */
@Composable
fun PrBadge(
    modifier: Modifier = Modifier,
    pop: Boolean = false,
) {
    // A badge that arrives popping starts small, so its first frame is not drawn full size.
    val scale = remember { Animatable(if (pop) POP_FROM_SCALE else FULL_SCALE) }
    LaunchedEffect(pop) {
        if (pop) {
            scale.snapTo(POP_FROM_SCALE)
        }
        // Grows from the pop, or settles from wherever a cleared pop froze.
        scale.animateTo(FULL_SCALE, POP_SPRING)
    }
    Text(
        text = "PR",
        modifier =
            modifier
                .scale(scale.value)
                .clip(RoundedCornerShape(Radius.sm))
                .background(Palette.pr)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        style = CapsLabel,
        color = Palette.onPr,
    )
}
