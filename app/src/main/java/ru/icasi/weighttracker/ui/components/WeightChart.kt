package ru.icasi.weighttracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.icasi.weighttracker.domain.model.WeightRecord
import ru.icasi.weighttracker.domain.model.WeightUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private data class ChartBounds(
    val minY: Float,
    val maxY: Float,
    val plotLeft: Float,
    val plotRight: Float,
    val plotTop: Float,
    val plotBottom: Float
) {
    val plotWidth: Float get() = max(1f, plotRight - plotLeft)
    val plotHeight: Float get() = max(1f, plotBottom - plotTop)
    val rangeY: Float get() = max(0.5f, maxY - minY)
}

/**
 * Интерактивный линейный график динамики веса на Jetpack Compose Canvas.
 */
@Composable
fun WeightChart(
    recordsAsc: List<WeightRecord>,
    unit: WeightUnit,
    targetWeightKg: Float?,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 230.dp,
    compactMode: Boolean = false
) {
    if (recordsAsc.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(chartHeight),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Нет данных за выбранный период",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var selectedIndex by remember(recordsAsc) { mutableStateOf<Int?>(recordsAsc.lastIndex) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val targetColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    Column(modifier = modifier.fillMaxWidth()) {
        if (!compactMode) {
            val activeRecord = selectedIndex?.let { recordsAsc.getOrNull(it) } ?: recordsAsc.last()
            SelectedPointBanner(record = activeRecord, unit = unit)
        }

        var pointPositions by remember { mutableStateOf<List<Offset>>(emptyList()) }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .then(
                    if (compactMode) {
                        Modifier
                    } else {
                        Modifier.pointerInput(recordsAsc) {
                            detectTapGestures { tapOffset ->
                                val nearest = findNearestPointIndex(pointPositions, tapOffset)
                                if (nearest != null) {
                                    selectedIndex = nearest
                                }
                            }
                        }
                    }
                )
        ) {
            val bounds = computeBounds(
                recordsAsc = recordsAsc,
                unit = unit,
                targetWeightKg = targetWeightKg,
                width = size.width,
                height = size.height,
                compactMode = compactMode
            )

            drawHorizontalGrid(bounds, unit, gridColor, labelColor, textMeasurer, compactMode)
            drawTargetLine(bounds, unit, targetWeightKg, targetColor, textMeasurer, compactMode)

            val coords = mapPoints(recordsAsc, unit, bounds)
            pointPositions = coords

            drawCurveAndFill(coords, bounds, primaryColor)
            drawDataPoints(
                coords = coords,
                selectedIndex = if (compactMode) null else selectedIndex,
                primaryColor = primaryColor,
                surfaceColor = surfaceColor
            )
            if (!compactMode) {
                drawDateLabels(recordsAsc, coords, bounds, labelColor, textMeasurer)
            }
        }
    }
}

@Composable
private fun SelectedPointBanner(record: WeightRecord, unit: WeightUnit) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = formatWeight(record.weightKg, unit),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = formatFullDateTime(record.timestampEpochMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = record.bmi?.let {
                    String.format(Locale.getDefault(), "ИМТ %.1f", it)
                } ?: record.source.displayLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

private fun computeBounds(
    recordsAsc: List<WeightRecord>,
    unit: WeightUnit,
    targetWeightKg: Float?,
    width: Float,
    height: Float,
    compactMode: Boolean
): ChartBounds {
    val values = recordsAsc.map { unit.fromKg(it.weightKg) }.toMutableList()
    if (targetWeightKg != null && targetWeightKg > 0f) {
        values.add(unit.fromKg(targetWeightKg))
    }
    val rawMin = values.minOrNull() ?: 60f
    val rawMax = values.maxOrNull() ?: 80f
    val span = max(2f, rawMax - rawMin)
    val padding = span * 0.18f

    return ChartBounds(
        minY = rawMin - padding,
        maxY = rawMax + padding,
        plotLeft = if (compactMode) 16f else 108f,
        plotRight = width - 24f,
        plotTop = 20f,
        plotBottom = if (compactMode) height - 16f else height - 56f
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHorizontalGrid(
    bounds: ChartBounds,
    unit: WeightUnit,
    gridColor: Color,
    labelColor: Color,
    textMeasurer: TextMeasurer,
    compactMode: Boolean
) {
    val linesCount = if (compactMode) 3 else 4
    val labelStyle = TextStyle(color = labelColor, fontSize = 11.sp)
    for (step in 0..linesCount) {
        val ratio = step.toFloat() / linesCount
        val y = bounds.plotBottom - ratio * bounds.plotHeight
        drawLine(
            color = gridColor,
            start = Offset(bounds.plotLeft, y),
            end = Offset(bounds.plotRight, y),
            strokeWidth = 1.5f
        )
        if (!compactMode) {
            val value = bounds.minY + ratio * bounds.rangeY
            val text = String.format(Locale.getDefault(), "%.1f", value)
            val measured = textMeasurer.measure(text, style = labelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = (bounds.plotLeft - measured.size.width - 12f).coerceAtLeast(0f),
                    y = y - measured.size.height / 2f
                )
            )
        }
    }
    if (!compactMode) {
        val unitMeasured = textMeasurer.measure(unit.shortLabel, style = labelStyle)
        drawText(unitMeasured, topLeft = Offset(8f, 0f))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTargetLine(
    bounds: ChartBounds,
    unit: WeightUnit,
    targetWeightKg: Float?,
    targetColor: Color,
    textMeasurer: TextMeasurer,
    compactMode: Boolean
) {
    if (targetWeightKg == null || targetWeightKg <= 0f) return
    val targetDisplay = unit.fromKg(targetWeightKg)
    val y = bounds.plotBottom - ((targetDisplay - bounds.minY) / bounds.rangeY) * bounds.plotHeight
    if (y !in bounds.plotTop..bounds.plotBottom) return

    drawLine(
        color = targetColor,
        start = Offset(bounds.plotLeft, y),
        end = Offset(bounds.plotRight, y),
        strokeWidth = 2.5f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
    )
    if (!compactMode) {
        val text = String.format(Locale.getDefault(), "Цель %.1f", targetDisplay)
        val measured = textMeasurer.measure(
            text,
            style = TextStyle(color = targetColor, fontSize = 11.sp)
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                x = bounds.plotRight - measured.size.width - 4f,
                y = (y - measured.size.height - 4f).coerceAtLeast(0f)
            )
        )
    }
}

private fun mapPoints(
    recordsAsc: List<WeightRecord>,
    unit: WeightUnit,
    bounds: ChartBounds
): List<Offset> {
    val count = recordsAsc.size
    if (count == 1) {
        val y = valueToY(unit.fromKg(recordsAsc.first().weightKg), bounds)
        return listOf(Offset((bounds.plotLeft + bounds.plotRight) / 2f, y))
    }
    val minTime = recordsAsc.first().timestampEpochMs
    val maxTime = recordsAsc.last().timestampEpochMs
    val timeSpan = maxTime - minTime

    return recordsAsc.mapIndexed { idx, record ->
        val xRatio = if (timeSpan > 0L) {
            (record.timestampEpochMs - minTime).toFloat() / timeSpan.toFloat()
        } else {
            idx.toFloat() / (count - 1).toFloat()
        }
        val x = bounds.plotLeft + xRatio * bounds.plotWidth
        val y = valueToY(unit.fromKg(record.weightKg), bounds)
        Offset(x, y)
    }
}

private fun valueToY(value: Float, bounds: ChartBounds): Float {
    val ratio = (value - bounds.minY) / bounds.rangeY
    return bounds.plotBottom - ratio * bounds.plotHeight
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCurveAndFill(
    coords: List<Offset>,
    bounds: ChartBounds,
    primaryColor: Color
) {
    if (coords.size < 2) return
    val linePath = Path().apply {
        moveTo(coords.first().x, coords.first().y)
        for (i in 1 until coords.size) {
            val prev = coords[i - 1]
            val curr = coords[i]
            val midX = (prev.x + curr.x) / 2f
            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
        }
    }
    val fillPath = Path().apply {
        addPath(linePath)
        lineTo(coords.last().x, bounds.plotBottom)
        lineTo(coords.first().x, bounds.plotBottom)
        close()
    }
    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(primaryColor.copy(alpha = 0.28f), Color.Transparent),
            startY = bounds.plotTop,
            endY = bounds.plotBottom
        )
    )
    drawPath(
        path = linePath,
        color = primaryColor,
        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDataPoints(
    coords: List<Offset>,
    selectedIndex: Int?,
    primaryColor: Color,
    surfaceColor: Color
) {
    val pointRadius = if (coords.size > 25) 6f else 8f
    coords.forEachIndexed { index, offset ->
        val isSelected = index == selectedIndex
        if (isSelected) {
            drawCircle(
                color = primaryColor.copy(alpha = 0.24f),
                radius = pointRadius + 10f,
                center = offset
            )
        }
        drawCircle(
            color = primaryColor,
            radius = if (isSelected) pointRadius + 2f else pointRadius,
            center = offset
        )
        drawCircle(
            color = surfaceColor,
            radius = if (isSelected) pointRadius - 2f else max(2.5f, pointRadius - 3.5f),
            center = offset
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDateLabels(
    recordsAsc: List<WeightRecord>,
    coords: List<Offset>,
    bounds: ChartBounds,
    labelColor: Color,
    textMeasurer: TextMeasurer
) {
    val style = TextStyle(color = labelColor, fontSize = 11.sp)
    val indices = linkedSetOf(0, recordsAsc.lastIndex / 2, recordsAsc.lastIndex)
    for (idx in indices) {
        val label = formatShortDate(recordsAsc[idx].timestampEpochMs)
        val measured = textMeasurer.measure(label, style = style)
        val rawX = coords[idx].x - measured.size.width / 2f
        val clampedX = min(
            max(rawX, bounds.plotLeft),
            (bounds.plotRight - measured.size.width).coerceAtLeast(bounds.plotLeft)
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(clampedX, bounds.plotBottom + 10f)
        )
    }
}

private fun findNearestPointIndex(points: List<Offset>, tap: Offset): Int? {
    if (points.isEmpty()) return null
    var bestIndex = 0
    var bestDist = Float.MAX_VALUE
    points.forEachIndexed { idx, offset ->
        val dist = abs(offset.x - tap.x) + abs(offset.y - tap.y) * 0.5f
        if (dist < bestDist) {
            bestDist = dist
            bestIndex = idx
        }
    }
    return bestIndex
}
