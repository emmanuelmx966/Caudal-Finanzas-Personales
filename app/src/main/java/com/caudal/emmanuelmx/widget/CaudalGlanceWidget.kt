package com.caudal.emmanuelmx.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.caudal.emmanuelmx.MainActivity
import com.caudal.emmanuelmx.data.FormatUtils

/**
 * Responsive Jetpack Glance Home Screen widget supporting Small, Medium, and Large sizes,
 * system light/dark themes, and privacy masking (`hideBalances` -> "••••").
 */
class CaudalGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SMALL_SIZE, MEDIUM_SIZE, LARGE_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Tolerate a corrupted DataStore file: an empty snapshot is far better than
        // a broken widget (the previous code let IOException/CorruptionException
        // escape and fail the render).
        val snapshot = runCatching { WidgetDataStore.load(context) }.getOrDefault(WidgetSnapshot())
        provideContent {
            GlanceTheme {
                WidgetContent(snapshot)
            }
        }
    }

    companion object {
        val SMALL_SIZE = DpSize(120.dp, 100.dp)
        val MEDIUM_SIZE = DpSize(240.dp, 100.dp)
        val LARGE_SIZE = DpSize(260.dp, 210.dp)
    }
}

/** A widget older than 24 h may mislead the user: mark it as stale. */
private const val STALENESS_THRESHOLD_MILLIS = 24L * 60L * 60L * 1000L

@Composable
private fun WidgetContent(snapshot: WidgetSnapshot) {
    val size = LocalSize.current
    when {
        size.height >= CaudalGlanceWidget.LARGE_SIZE.height -> LargeWidget(snapshot)
        size.width >= CaudalGlanceWidget.MEDIUM_SIZE.width -> MediumWidget(snapshot)
        else -> SmallWidget(snapshot)
    }
}

private fun formatWidgetMoney(cents: Long, snapshot: WidgetSnapshot, showSign: Boolean = false): String {
    if (snapshot.hideBalances) return "••••"
    return FormatUtils.formatMoney(cents, snapshot.currencySymbol, hidden = false, showSign = showSign, decimals = 0)
}

private fun isStale(snapshot: WidgetSnapshot, nowMillis: Long = System.currentTimeMillis()): Boolean =
    snapshot.updatedAtMillis > 0L &&
        (nowMillis - snapshot.updatedAtMillis) > STALENESS_THRESHOLD_MILLIS

/** Privacy: when hideBalances is on, transaction titles are masked as well. */
private fun safeWidgetTitle(tx: com.caudal.emmanuelmx.widget.WidgetTransactionItem, snapshot: WidgetSnapshot): String =
    if (snapshot.hideBalances) "Movimiento" else tx.title.ifBlank { "Movimiento" }

@Composable
private fun SmallWidget(snapshot: WidgetSnapshot) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(20.dp)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Saldo seguro",
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp
            )
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = formatWidgetMoney(snapshot.safeToSpendCents, snapshot),
            style = TextStyle(
                color = GlanceTheme.colors.primary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Spacer(GlanceModifier.height(8.dp))
        Button(
            text = "+ Registrar",
            onClick = actionStartActivity<MainActivity>(),
            modifier = GlanceModifier.fillMaxWidth()
        )
    }
}

@Composable
private fun MediumWidget(snapshot: WidgetSnapshot) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "Saldo seguro de hoy",
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)
                )
                Text(
                    text = formatWidgetMoney(snapshot.safeToSpendCents, snapshot),
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Button(
                text = "+",
                onClick = actionStartActivity<MainActivity>()
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("Ingresos hoy", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp))
                Text(
                    text = formatWidgetMoney(snapshot.todayIncomeCents, snapshot, showSign = true),
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("Gastos hoy", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp))
                Text(
                    text = formatWidgetMoney(-snapshot.todayExpenseCents, snapshot, showSign = true),
                    style = TextStyle(color = GlanceTheme.colors.error, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun LargeWidget(snapshot: WidgetSnapshot) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(22.dp)
            .padding(16.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = if (isStale(snapshot)) "Caudal · Resumen mensual · Desactualizado" else "Caudal · Resumen mensual",
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)
                )
                Text(
                    text = formatWidgetMoney(snapshot.safeToSpendCents, snapshot),
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                )
            }
            Button(text = "+ Registrar", onClick = actionStartActivity<MainActivity>())
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("Ingresos", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp))
                Text(
                    text = formatWidgetMoney(snapshot.monthIncomeCents, snapshot),
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("Gastos", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp))
                Text(
                    text = formatWidgetMoney(snapshot.monthExpenseCents, snapshot),
                    style = TextStyle(color = GlanceTheme.colors.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("Balance", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp))
                Text(
                    text = formatWidgetMoney(snapshot.monthNetCents, snapshot, showSign = true),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
        Spacer(GlanceModifier.height(10.dp))
        Text("Últimos movimientos", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.height(4.dp))
        if (snapshot.recentTransactions.isEmpty()) {
            Text(
                text = "Sin movimientos recientes",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)
            )
        } else {
            snapshot.recentTransactions.take(3).forEach { tx ->
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = safeWidgetTitle(tx, snapshot),
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    val signed = when {
                        tx.isTransfer -> tx.amountCents
                        tx.isIncome -> tx.amountCents
                        else -> -tx.amountCents
                    }
                    Text(
                        text = formatWidgetMoney(signed, snapshot, showSign = !tx.isTransfer),
                        style = TextStyle(
                            color = when {
                                tx.isTransfer -> GlanceTheme.colors.onSurfaceVariant
                                tx.isIncome -> GlanceTheme.colors.primary
                                else -> GlanceTheme.colors.error
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
