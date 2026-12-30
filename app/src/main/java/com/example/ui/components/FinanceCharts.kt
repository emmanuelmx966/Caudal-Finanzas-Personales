package com.example.ui.components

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
import com.example.data.CategoryCatalog
import com.example.data.FormatUtils
import com.example.ui.CategoryBreakdownItem
import com.example.ui.MonthlySeriesPoint
import com.example.ui.theme.CaudalThemeExtras
import kotlin.math.max

@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdownItem>,
    totalCents: Long,
    currencySymbol: String,
    hideBalances: Boolean,
    selectedCategoryKey: String?,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier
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
                    val color = CategoryCatalog.find(item.categoryKey).color.copy(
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
            val cat = CategoryCatalog.find(item.categoryKey)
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
