package com.caudal.emmanuelmx.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import com.caudal.emmanuelmx.data.CategoryCatalog
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.ui.CategoryBreakdownItem
import com.caudal.emmanuelmx.ui.MonthlySeriesPoint
import com.caudal.emmanuelmx.ui.theme.CaudalThemeExtras
import java.util.Calendar
import kotlin.math.max
import kotlin.random.Random

@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdownItem>,
    totalCents: Long,
    currencySymbol: String,
    hideBalances: Boolean,
    selectedCategoryKey: String?,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier,
    customCategories: List<CustomCategory> = emptyList()
) {
    val selectedItem = items.firstOrNull { it.categoryKey == selectedCategoryKey }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val centerTitle = selectedItem?.label ?: "Total"
    val centerAmount = selectedItem?.totalCents ?: totalCents
    val centerPct = selectedItem?.let { String.format("%.1f%%", it.percentage) }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(216.dp)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokeBase = 24.dp.toPx()
                val strokeActive = 30.dp.toPx()
                val inset = strokeActive / 2f
                val arcSize = Size(size.width - strokeActive, size.height - strokeActive)
                val topLeft = Offset(inset, inset)

                if (items.isEmpty() || totalCents <= 0L) {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeBase, cap = StrokeCap.Round)
                    )
                    return@Canvas
                }

                var startAngle = -90f
                val gap = if (items.size > 1) 2.2f else 0f
                items.forEach { item ->
                    val rawSweep = (item.totalCents.toFloat() / totalCents.toFloat()) * 360f
                    val sweep = (rawSweep - gap).coerceAtLeast(1f)
                    val isSelected = selectedCategoryKey == item.categoryKey
                    val dimmed = selectedCategoryKey != null && !isSelected
                    val color = CategoryCatalog.find(item.categoryKey, customCategories).color.copy(
                        alpha = if (dimmed) 0.28f else 1f
                    )
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(
                            width = if (isSelected) strokeActive else strokeBase,
                            cap = StrokeCap.Butt
                        )
                    )
                    startAngle += rawSweep
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 34.dp)
                    .clickable { onSelectCategory(null) }
            ) {
                Text(
                    text = centerTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = FormatUtils.formatMoney(centerAmount, currencySymbol, hidden = hideBalances, decimals = 0),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (centerPct != null) {
                    Text(
                        text = centerPct,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        items.forEach { item ->
            val cat = CategoryCatalog.find(item.categoryKey, customCategories)
            val isSelected = selectedCategoryKey == item.categoryKey
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) cat.color.copy(alpha = 0.12f) else Color.Transparent
                    )
                    .clickable {
                        onSelectCategory(if (isSelected) null else item.categoryKey)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(cat.color)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.count} mov. · ${String.format("%.1f%%", item.percentage)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = FormatUtils.formatMoney(item.totalCents, currencySymbol, hidden = hideBalances),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun CashflowBarChart(
    points: List<MonthlySeriesPoint>,
    currencySymbol: String,
    hideBalances: Boolean,
    modifier: Modifier = Modifier
) {
    val semantics = CaudalThemeExtras.colors
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val maxVal = max(
        points.maxOfOrNull { max(it.incomeCents, it.expenseCents) } ?: 0L,
        1L
    ).toFloat()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = semantics.income, label = "Ingresos")
            LegendDot(color = semantics.expense, label = "Gastos")
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
        ) {
            val h = size.height
            val w = size.width
            // Horizontal reference lines
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (points.isEmpty()) return@Canvas
            val groupWidth = w / points.size.toFloat()
            val barWidth = (groupWidth * 0.28f).coerceAtMost(20.dp.toPx())
            val gap = 4.dp.toPx()
            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            points.forEachIndexed { index, point ->
                val centerX = groupWidth * index + groupWidth / 2f
                val incHeight = ((point.incomeCents.toFloat() / maxVal) * (h - 8.dp.toPx())).coerceAtLeast(
                    if (point.incomeCents > 0L) 6.dp.toPx() else 0f
                )
                val expHeight = ((point.expenseCents.toFloat() / maxVal) * (h - 8.dp.toPx())).coerceAtLeast(
                    if (point.expenseCents > 0L) 6.dp.toPx() else 0f
                )

                if (incHeight > 0f) {
                    drawRoundRect(
                        color = semantics.income,
                        topLeft = Offset(centerX - barWidth - gap / 2f, h - incHeight),
                        size = Size(barWidth, incHeight),
                        cornerRadius = corner
                    )
                }
                if (expHeight > 0f) {
                    drawRoundRect(
                        color = semantics.expense,
                        topLeft = Offset(centerX + gap / 2f, h - expHeight),
                        size = Size(barWidth, expHeight),
                        cornerRadius = corner
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { point ->
                Text(
                    text = point.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val latest = points.lastOrNull()
            if (latest != null) {
                Text(
                    text = "Mes actual: ${FormatUtils.formatCompactMoney(latest.incomeCents, currencySymbol, hideBalances)} / ${FormatUtils.formatCompactMoney(latest.expenseCents, currencySymbol, hideBalances)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Máx. ${FormatUtils.formatCompactMoney(maxVal.toLong(), currencySymbol, hideBalances)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AnimatedLinearMeter(
    progress: Float,
    fillColor: Color,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    height: Int = 8,
    modifier: Modifier = Modifier
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 260f),
        label = "meter_progress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(height.dp)
                .clip(CircleShape)
                .background(fillColor)
        )
    }
}

@Composable
fun SavingsLineAreaChart(
    points: List<MonthlySeriesPoint>,
    currencySymbol: String,
    hideBalances: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    if (points.isEmpty()) return

    val minVal = (points.minOf { it.cumulativeSavingsCents }).coerceAtMost(0L).toFloat()
    val maxVal = (points.maxOf { it.cumulativeSavingsCents }).coerceAtLeast(1L).toFloat()
    val range = (maxVal - minVal).coerceAtLeast(1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val w = size.width
            val h = size.height
            val padY = 12.dp.toPx()
            val usableH = (h - padY * 2f).coerceAtLeast(1f)

            for (i in 0..2) {
                val y = padY + usableH * (i / 2f)
                drawLine(color = gridColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1.dp.toPx())
            }

            val stepX = if (points.size > 1) w / (points.size - 1).toFloat() else w
            val coords = points.mapIndexed { idx, p ->
                val x = if (points.size > 1) idx * stepX else w / 2f
                val y = padY + usableH * (1f - (p.cumulativeSavingsCents.toFloat() - minVal) / range)
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                coords.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val areaPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, h)
                lineTo(coords.first().x, h)
                close()
            }

            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            coords.forEach { pt ->
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        val last = points.last()
        Text(
            text = "Ahorro acumulado (6 meses): ${FormatUtils.formatMoney(last.cumulativeSavingsCents, currencySymbol, hidden = hideBalances, showSign = true)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun MonthlyExpenseHeatmap(
    monthKey: String,
    dailyExpenses: Map<Int, Long>,
    currencySymbol: String,
    hideBalances: Boolean,
    modifier: Modifier = Modifier
) {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
    val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val daysInMonth = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val maxDay = (dailyExpenses.values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val heatBase = CaudalThemeExtras.colors.expense
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val rows = (1..daysInMonth).chunked(7)
        rows.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                week.forEach { day ->
                    val amount = dailyExpenses[day] ?: 0L
                    val ratio = if (amount <= 0L) 0f else (amount.toFloat() / maxDay.toFloat()).coerceIn(0.18f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (amount <= 0L) emptyColor else heatBase.copy(alpha = 0.16f + ratio * 0.72f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (amount > 0L) FontWeight.Bold else FontWeight.Normal,
                            color = if (ratio > 0.55f) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                repeat(7 - week.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Días con gasto: ${dailyExpenses.size} de $daysInMonth",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Pico: ${FormatUtils.formatCompactMoney(dailyExpenses.values.maxOrNull() ?: 0L, currencySymbol, hideBalances)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class ConfettiPiece(
    val xFraction: Float,
    val speed: Float,
    val radius: Float,
    val color: Color,
    val phase: Float
)

@Composable
fun GoalConfettiOverlay(
    triggerKey: Int,
    onFinished: () -> Unit
) {
    val progress = remember(triggerKey) { Animatable(0f) }
    val pieces = remember(triggerKey) {
        val rng = Random(triggerKey + 17)
        val palette = listOf(
            Color(0xFF148259),
            Color(0xFFD9A441),
            Color(0xFF2B6CB0),
            Color(0xFFA44A68),
            Color(0xFF0B422D)
        )
        List(56) {
            ConfettiPiece(
                xFraction = rng.nextFloat(),
                speed = 0.7f + rng.nextFloat() * 0.9f,
                radius = 5f + rng.nextFloat() * 6f,
                color = palette[it % palette.size],
                phase = rng.nextFloat() * 6.28f
            )
        }
    }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(durationMillis = 2200, easing = LinearEasing))
        onFinished()
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val t = progress.value
        val alpha = (1f - t * 0.65f).coerceIn(0f, 1f)
        pieces.forEach { p ->
            val x = size.width * p.xFraction + kotlin.math.sin((t * 8f) + p.phase) * 28f
            val y = (t * size.height * 1.25f * p.speed) - 40f
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = p.radius,
                center = Offset(x, y)
            )
        }
    }
}

