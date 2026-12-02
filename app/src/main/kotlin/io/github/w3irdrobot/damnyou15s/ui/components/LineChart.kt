package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.w3irdrobot.damnyou15s.ui.theme.BarlowCondensed
import io.github.w3irdrobot.damnyou15s.ui.theme.Palette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** One point on a [LineChart]. */
data class ChartPoint(
    val at: Instant,
    val value: Double,
)

private val PLOT_HEIGHT = 132.dp
private val X_LABEL_TOP_GAP = 6.dp
private val X_LABEL_HEIGHT = 18.dp
private val Y_LABEL_WIDTH = 24.dp
private val Y_LABEL_GAP = 4.dp
private val Y_INSET = 2.dp
private val DOT_RADIUS = 4.dp
private val LINE_WIDTH = 2.5.dp
private val GRIDLINE_WIDTH = 1.dp
private val CHART_HEIGHT = PLOT_HEIGHT + X_LABEL_TOP_GAP + X_LABEL_HEIGHT

private val LABEL_STYLE =
    TextStyle(fontFamily = BarlowCondensed, fontSize = 12.sp, color = Palette.inkMuted)
private val MONTH = DateTimeFormatter.ofPattern("MMM", Locale.US)
private val MONTH_AND_YEAR = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
private val DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val DAY_AND_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/** An x-axis label and where its anchor sits, as a fraction of the plot width. */
internal data class XTick(
    val text: String,
    val fraction: Float,
)

/**
 * The axis labels: first, middle, and last point of the range. When the whole
 * range falls inside one day, a single centered label carries it; when month
 * labels would repeat, each date is spelled out instead. A range that crosses
 * a year names the year on every label, so two years never read as months.
 */
internal fun xAxisTicks(
    start: Instant,
    end: Instant,
    zone: ZoneId,
): List<XTick> {
    val startDay = start.atZone(zone).toLocalDate()
    val endDay = end.atZone(zone).toLocalDate()
    if (startDay == endDay) {
        return listOf(XTick(DAY.withZone(zone).format(start), 0.5f))
    }
    val mid = Instant.ofEpochMilli(start.toEpochMilli() + (end.toEpochMilli() - start.toEpochMilli()) / 2)
    val edges = listOf(start, mid, end)
    val months = edges.map { MONTH.withZone(zone).format(it) }
    val spellsDays = months[0] == months[1] || months[1] == months[2]
    val crossesYears = startDay.year != endDay.year
    val format =
        when {
            spellsDays && crossesYears -> DAY_AND_YEAR
            spellsDays -> DAY
            crossesYears -> MONTH_AND_YEAR
            else -> MONTH
        }.withZone(zone)
    val ticks = edges.mapIndexed { index, at -> XTick(format.format(at), index * 0.5f) }
    // A one- or two-day span puts the middle point on a label already used by an edge;
    // drop the duplicate middle tick rather than print it twice.
    if (ticks[1].text == ticks[0].text || ticks[1].text == ticks[2].text) {
        return listOf(ticks[0], ticks[2])
    }
    return ticks
}

/** The y axis: three evenly spaced gridlines, each on a multiple of the step between them. */
internal data class ChartScale(
    val bottom: Double,
    val step: Double,
) {
    val top: Double get() = bottom + 2 * step
    val gridlines: List<Double> get() = listOf(bottom, bottom + step, top)
}

// Steps are these times a power of ten: 1, 2, 2.5, 3, 4, 5, 10, 20, 25, ...
private val NICE_MANTISSAS = listOf(1.0, 2.0, 2.5, 3.0, 4.0, 5.0)

// A value within this fraction of the finest step from a gridline counts as on it. Stored
// grams read back as pounds up to 0.0011 lb off what was typed (half a gram), so 189 lb may
// arrive as 189.0001 and should still sit on the 189 line rather than push the scale out.
private const val ON_LINE_FRACTION = 0.02
private const val MULTIPLE_TOLERANCE = 1e-6

/**
 * The smallest nice step whose three gridlines hold [min] to [max], with the
 * lines on multiples of the step so each label names exactly where its line
 * is. [minStep] is the finest step the labels can name (0.1 for labels with
 * one decimal); every step is a whole multiple of it, so labels never repeat.
 * The data is centered on the middle line when it fits there. Data that never
 * goes below zero gets no negative gridline.
 */
internal fun chartScale(
    min: Double,
    max: Double,
    minStep: Double,
): ChartScale {
    require(min.isFinite() && max.isFinite() && min <= max && minStep > 0)
    val slack = minStep * ON_LINE_FRACTION
    var exponent = floor(log10(minStep)).toInt()
    while (true) {
        val power = 10.0.pow(exponent)
        for (mantissa in NICE_MANTISSAS) {
            val step = mantissa * power
            if (!isWholeMultipleOf(step, minStep)) {
                continue
            }
            val bottom = fittingBottom(min, max, step, slack) ?: continue
            return ChartScale(bottom, step)
        }
        exponent++
    }
}

private fun fittingBottom(
    min: Double,
    max: Double,
    step: Double,
    slack: Double,
): Double? {
    val centered = (((min + max) / 2 / step).roundToLong() - 1) * step
    val lowest = floor((min + slack) / step) * step
    return listOf(centered, lowest).firstOrNull { bottom ->
        val holdsData = bottom <= min + slack && bottom + 2 * step >= max - slack
        val noNegativeLine = min < 0 || bottom > -slack
        holdsData && noNegativeLine
    }
}

private fun isWholeMultipleOf(
    value: Double,
    unit: Double,
): Boolean {
    val ratio = value / unit
    return ratio.roundToLong() >= 1 && abs(ratio - ratio.roundToLong()) < MULTIPLE_TOLERANCE
}

/**
 * The canvas's line chart: three gridlines, a label per gridline, the range's
 * boundary dates under the axis, and the last point marked. Values may be in
 * any unit; [axisLabel] renders the gridline labels, and [minStep] is the
 * finest gridline spacing those labels can tell apart (0.1 for one decimal).
 * Dates are read in [zone], which should be the app clock's.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    axisLabel: (Double) -> String,
    minStep: Double,
    zone: ZoneId,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) {
        return
    }
    val textMeasurer = rememberTextMeasurer()
    val sorted = remember(points) { points.sortedBy { it.at } }
    val scale = remember(sorted, minStep) { chartScale(sorted.minOf { it.value }, sorted.maxOf { it.value }, minStep) }
    val ticks = remember(sorted, zone) { xAxisTicks(sorted.first().at, sorted.last().at, zone) }
    Canvas(modifier = modifier.fillMaxWidth().height(CHART_HEIGHT)) {
        val plot = plotArea(scale, sorted.first().at, sorted.last().at)
        drawGridlines(plot, scale, axisLabel, textMeasurer)
        drawSeries(plot, sorted)
        drawXTicks(plot, ticks, textMeasurer)
    }
}

/** Where values and instants land on the canvas, in pixels. */
private class PlotArea(
    val left: Float,
    val right: Float,
    val height: Float,
    val dotRadius: Float,
    inset: Float,
    private val scale: ChartScale,
    private val first: Instant,
    last: Instant,
) {
    private val top = inset
    private val bottom = height - inset
    private val spanMillis = last.toEpochMilli() - first.toEpochMilli()

    fun y(value: Double): Float =
        (bottom - (value - scale.bottom) / (scale.top - scale.bottom) * (bottom - top)).toFloat()

    /** A single instant sits in the middle. */
    fun x(at: Instant): Float =
        if (spanMillis == 0L) {
            (left + right) / 2
        } else {
            (left + (at.toEpochMilli() - first.toEpochMilli()).toDouble() / spanMillis * (right - left)).toFloat()
        }
}

private fun DrawScope.plotArea(
    scale: ChartScale,
    first: Instant,
    last: Instant,
): PlotArea {
    val dotRadius = DOT_RADIUS.toPx()
    return PlotArea(
        left = Y_LABEL_WIDTH.toPx() + Y_LABEL_GAP.toPx() + dotRadius,
        right = size.width - dotRadius,
        height = PLOT_HEIGHT.toPx(),
        dotRadius = dotRadius,
        inset = dotRadius + Y_INSET.toPx(),
        scale = scale,
        first = first,
        last = last,
    )
}

private fun DrawScope.drawGridlines(
    plot: PlotArea,
    scale: ChartScale,
    axisLabel: (Double) -> String,
    textMeasurer: TextMeasurer,
) {
    scale.gridlines.forEach { gridline ->
        val y = plot.y(gridline)
        drawLine(
            color = Palette.outline,
            start = Offset(plot.left, y),
            end = Offset(plot.right, y),
            strokeWidth = GRIDLINE_WIDTH.toPx(),
        )
        val text = axisLabel(gridline)
        val measured = textMeasurer.measure(text, LABEL_STYLE)
        drawText(
            textMeasurer,
            text,
            topLeft = Offset(Y_LABEL_WIDTH.toPx() - measured.size.width, y - measured.size.height / 2f),
            style = LABEL_STYLE,
        )
    }
}

/** The line through every point, oldest first, and a dot on the last one. */
private fun DrawScope.drawSeries(
    plot: PlotArea,
    sorted: List<ChartPoint>,
) {
    val path =
        Path().apply {
            sorted.forEachIndexed { index, point ->
                val x = plot.x(point.at)
                val y = plot.y(point.value)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
    drawPath(
        path,
        Palette.chart,
        style = Stroke(width = LINE_WIDTH.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    val last = sorted.last()
    drawCircle(Palette.chart, radius = plot.dotRadius, center = Offset(plot.x(last.at), plot.y(last.value)))
}

private fun DrawScope.drawXTicks(
    plot: PlotArea,
    ticks: List<XTick>,
    textMeasurer: TextMeasurer,
) {
    val top = plot.height + X_LABEL_TOP_GAP.toPx()
    for (tick in ticks) {
        val measured = textMeasurer.measure(tick.text, LABEL_STYLE)
        val anchor = plot.left + tick.fraction * (plot.right - plot.left)
        drawText(
            textMeasurer,
            tick.text,
            topLeft = Offset(anchor - measured.size.width * tick.fraction, top),
            style = LABEL_STYLE,
        )
    }
}
