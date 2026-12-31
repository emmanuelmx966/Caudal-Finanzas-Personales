package com.caudal.emmanuelmx.data

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.caudal.emmanuelmx.ui.FinanceDashboardData
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedCsvRow(
    val dateMillis: Long,
    val type: TransactionType,
    val categoryKey: String,
    val amountCents: Long,
    val note: String,
    val tags: List<String>,
    val isDuplicate: Boolean,
    val idempotencyKey: String = ""
)

object ExportImportUtils {

    private val isoDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun exportTransactionsCsv(
        context: Context,
        data: FinanceDashboardData,
        transactions: List<TransactionRecord> = data.activeTransactions
    ): Result<Unit> = runCatching {
        val file = File(exportsDir(context), "caudal_movimientos_${isoDate.format(Date())}.csv")
        file.writeText(buildCsvString(data, transactions), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "Exportar CSV de movimientos")
    }

    /**
     * Pure JVM-testable CSV builder containing the mandatory `idempotency_key` column.
     */
    fun buildCsvString(
        data: FinanceDashboardData,
        transactions: List<TransactionRecord>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Fecha,Tipo,Categoría,Cuenta,Monto,Nota,Etiquetas,idempotency_key")
        transactions.forEach { tx ->
            val dateStr = isoDate.format(Date(tx.dateMillis))
            val typeStr = tx.transactionType.label
            val catStr = csvEscape(data.categoryLabel(tx.categoryKey))
            val accStr = csvEscape(data.accountById(tx.accountId)?.name ?: "Cuenta")
            val amountStr = String.format(Locale.US, "%.2f", tx.amountCents / 100.0)
            val noteStr = csvEscape(tx.note)
            val tagsStr = csvEscape(tx.tags.joinToString(";"))
            val idempKey = csvEscape(tx.clientRequestId?.takeIf { it.isNotBlank() } ?: tx.id)
            sb.appendLine("$dateStr,$typeStr,$catStr,$accStr,$amountStr,$noteStr,$tagsStr,$idempKey")
        }
        return sb.toString()
    }

    fun exportExecutivePdf(
        context: Context,
        data: FinanceDashboardData
    ): Result<Unit> = runCatching {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val emeraldDark = Color.parseColor("#047857")
        val emeraldBright = Color.parseColor("#10B981")
        val slateDark = Color.parseColor("#0F172A")
        val slateMuted = Color.parseColor("#334155")
        val coral = Color.parseColor("#B91C1C")
        val surfaceTint = Color.parseColor("#F1F5F9")
        val dividerColor = Color.parseColor("#CBD5E1")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateDark
            textSize = 24f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateMuted
            textSize = 10.5f
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateDark
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateDark
            textSize = 10.5f
        }
        val amountPosPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emeraldDark
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val amountNegPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = coral
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
        }
        val whiteBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 23f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val heroBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2922")
        }
        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = surfaceTint
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            strokeWidth = 1f
        }
        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }

        // Vector Caudal Logo Mark (rounded badge + twin wave arcs)
        val logoBadge = RectF(40f, 32f, 78f, 70f)
        canvas.drawRoundRect(logoBadge, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = emeraldDark })
        val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
        }
        val wave1 = Path().apply {
            moveTo(48f, 49f)
            quadTo(54f, 41f, 59f, 49f)
            quadTo(64f, 57f, 70f, 49f)
        }
        val wave2 = Path().apply {
            moveTo(48f, 57f)
            quadTo(54f, 49f, 59f, 57f)
            quadTo(64f, 65f, 70f, 57f)
        }
        canvas.drawPath(wave1, wavePaint)
        canvas.drawPath(wave2, wavePaint)

        canvas.drawText("Caudal", 88f, 55f, titlePaint)
        canvas.drawText(
            "Reporte Financiero Ejecutivo · ${FormatUtils.formatMonthLabel(data.selectedMonthKey)}",
            88f,
            72f,
            subtitlePaint
        )
        canvas.drawText(
            "Titular: ${data.profile.displayName}   |   Generado: ${isoDate.format(Date())}",
            40f,
            96f,
            subtitlePaint
        )

        // Hero Safe-to-Spend & Net Worth Card
        val heroRect = RectF(40f, 110f, 555f, 206f)
        canvas.drawRoundRect(heroRect, 14f, 14f, heroBg)
        canvas.drawText("Saldo seguro disponible hoy", 60f, 134f, whitePaint)
        canvas.drawText(
            FormatUtils.formatMoney(data.safeToSpendTodayCents(), data.currencySymbol),
            60f,
            168f,
            whiteBigPaint
        )
        canvas.drawText(
            "Patrimonio neto: ${FormatUtils.formatMoney(data.netWorthCents, data.currencySymbol)}    •    Activos: ${FormatUtils.formatMoney(data.totalAssetsCents, data.currencySymbol)}    •    Deudas: ${FormatUtils.formatMoney(data.totalLiabilitiesCents, data.currencySymbol)}",
            60f,
            191f,
            Paint(whitePaint).apply { textSize = 9.5f; color = Color.parseColor("#D1FAE5") }
        )

        // Monthly KPI Strip
        val kpiRect = RectF(40f, 222f, 555f, 286f)
        canvas.drawRoundRect(kpiRect, 12f, 12f, cardBg)
        canvas.drawText("Ingresos del mes", 58f, 244f, subtitlePaint)
        canvas.drawText(FormatUtils.formatMoney(data.monthIncomeCents, data.currencySymbol), 58f, 268f, headerPaint)
        canvas.drawText("Gastos del mes", 225f, 244f, subtitlePaint)
        canvas.drawText(FormatUtils.formatMoney(data.monthExpenseCents, data.currencySymbol), 225f, 268f, headerPaint)
        canvas.drawText("Tasa de ahorro", 405f, 244f, subtitlePaint)
        canvas.drawText("${data.monthSavingsRatePct}%", 405f, 268f, headerPaint)

        // Donut / Ring Chart of Expenses
        val chartSectionY = 318f
        canvas.drawText("Distribución de gastos (gráfico de anillo)", 40f, chartSectionY, headerPaint)
        val topExpenses = data.breakdownForMonths(TransactionType.EXPENSE, setOf(data.selectedMonthKey)).take(6)
        val donutColors = listOf(
            emeraldBright,
            Color.parseColor("#334155"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#3B82F6"),
            Color.parseColor("#F87171"),
            Color.parseColor("#8B5CF6")
        )

        if (topExpenses.isEmpty()) {
            canvas.drawText("Sin gastos registrados en este periodo.", 40f, chartSectionY + 26f, bodyPaint)
        } else {
            val ringBounds = RectF(58f, chartSectionY + 20f, 198f, chartSectionY + 160f)
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 26f
                strokeCap = Paint.Cap.BUTT
            }
            var startAngle = -90f
            topExpenses.forEachIndexed { idx, item ->
                val sweep = (item.percentage / 100f * 360f).coerceAtLeast(2f)
                arcPaint.color = donutColors[idx % donutColors.size]
                canvas.drawArc(ringBounds, startAngle, sweep - 1.5f, false, arcPaint)
                startAngle += sweep
            }
            // Center total
            val centerLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slateMuted
                textSize = 9f
                textAlign = Paint.Align.CENTER
            }
            val centerValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slateDark
                textSize = 11.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Total gastos", ringBounds.centerX(), ringBounds.centerY() - 5f, centerLabel)
            canvas.drawText(
                FormatUtils.formatMoney(data.monthExpenseCents, data.currencySymbol),
                ringBounds.centerX(),
                ringBounds.centerY() + 11f,
                centerValue
            )

            // Legend beside donut
            var ly = chartSectionY + 34f
            topExpenses.forEachIndexed { idx, item ->
                val swatch = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = donutColors[idx % donutColors.size] }
                canvas.drawRoundRect(RectF(230f, ly - 9f, 242f, ly + 3f), 3f, 3f, swatch)
                canvas.drawText(item.label, 250f, ly + 1f, bodyPaint)
                canvas.drawText(
                    "${FormatUtils.formatMoney(item.totalCents, data.currencySymbol)} (${String.format(Locale.US, "%.1f%%", item.percentage)})",
                    545f,
                    ly + 1f,
                    Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
                )
                ly += 24f
            }
        }

        // Summary table of active accounts
        var tableY = 528f
        canvas.drawText("Resumen de cuentas activas", 40f, tableY, headerPaint)
        tableY += 12f
        canvas.drawRoundRect(RectF(40f, tableY, 555f, tableY + 24f), 6f, 6f, cardBg)
        canvas.drawText("Cuenta", 52f, tableY + 16f, Paint(subtitlePaint).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) })
        canvas.drawText("Tipo", 290f, tableY + 16f, Paint(subtitlePaint).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) })
        canvas.drawText("Saldo", 543f, tableY + 16f, Paint(subtitlePaint).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); textAlign = Paint.Align.RIGHT })
        tableY += 42f

        data.activeAccounts.take(8).forEach { acc ->
            canvas.drawText(acc.name, 52f, tableY, bodyPaint)
            canvas.drawText(acc.accountType.label, 290f, tableY, subtitlePaint)
            val valPaint = if (acc.balanceCents >= 0L) amountPosPaint else amountNegPaint
            canvas.drawText(FormatUtils.formatMoney(acc.balanceCents, data.currencySymbol), 543f, tableY, valPaint)
            canvas.drawLine(40f, tableY + 8f, 555f, tableY + 8f, linePaint)
            tableY += 26f
        }

        // Exact required local confidentiality watermark
        canvas.drawLine(40f, 796f, 555f, 796f, linePaint)
        canvas.drawText(
            "Documento confidencial generado localmente por Caudal",
            297.5f,
            816f,
            watermarkPaint
        )
        doc.finishPage(page)

        val file = File(exportsDir(context), "caudal_reporte_${data.selectedMonthKey}.pdf")
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        shareFile(context, file, "application/pdf", "Compartir reporte PDF")
    }

    fun exportFullBackupJson(
        context: Context,
        data: FinanceDashboardData
    ): Result<Unit> = runCatching {
        val root = JSONObject().apply {
            put("app", "Caudal")
            put("version", 2)
            put("exportedAt", System.currentTimeMillis())
            put("profile", JSONObject().apply {
                put("displayName", data.profile.displayName)
                put("currencyCode", data.profile.currencyCode)
                put("currencySymbol", data.profile.currencySymbol)
                put("dateFormat", data.profile.dateFormat)
                put("firstDayOfWeek", data.profile.firstDayOfWeek)
                put("savingsGoalPct", data.profile.savingsGoalPct)
            })
            put("accounts", JSONArray().apply {
                data.accounts.forEach { a ->
                    put(JSONObject().apply {
                        put("name", a.name)
                        put("type", a.type)
                        put("balanceCents", a.balanceCents)
                        put("archived", a.archived)
                        put("colorHex", a.colorHex)
                    })
                }
            })
            put("transactions", JSONArray().apply {
                data.transactions.forEach { t ->
                    put(JSONObject().apply {
                        put("type", t.type)
                        put("amountCents", t.amountCents)
                        put("categoryKey", t.categoryKey)
                        put("accountId", t.accountId)
                        put("note", t.note)
                        put("dateMillis", t.dateMillis)
                        put("tags", JSONArray(t.tags))
                        put("deleted", t.deleted)
                        put("idempotency_key", t.clientRequestId?.takeIf { it.isNotBlank() } ?: t.id)
                    })
                }
            })
            put("budgets", JSONArray().apply {
                data.budgets.forEach { b ->
                    put(JSONObject().apply {
                        put("categoryKey", b.categoryKey)
                        put("monthlyLimitCents", b.monthlyLimitCents)
                        put("monthKey", b.monthKey)
                        put("rollover", b.rollover)
                    })
                }
            })
            put("goals", JSONArray().apply {
                data.goals.forEach { g ->
                    put(JSONObject().apply {
                        put("name", g.name)
                        put("targetAmountCents", g.targetAmountCents)
                        put("currentAmountCents", g.currentAmountCents)
                    })
                }
            })
            put("debts", JSONArray().apply {
                data.debts.forEach { d ->
                    put(JSONObject().apply {
                        put("name", d.name)
                        put("direction", d.direction)
                        put("totalAmountCents", d.totalAmountCents)
                        put("remainingAmountCents", d.remainingAmountCents)
                        put("interestRatePct", d.interestRatePct)
                    })
                }
            })
        }
        val file = File(exportsDir(context), "caudal_backup_${isoDate.format(Date())}.json")
        file.writeText(root.toString(2), Charsets.UTF_8)
        shareFile(context, file, "application/json", "Exportar backup JSON")
    }

    /**
     * Parses CSV rows with 100% deterministic duplicate detection via `idempotency_key`
     * when present (matching existing `clientRequestId` or document `id`).
     */
    fun parseCsvForImport(
        csvContent: String,
        existingTransactions: List<TransactionRecord>
    ): List<ParsedCsvRow> {
        val lines = csvContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val firstCols = splitCsvLine(lines.first()).map { it.trim().lowercase() }
        val hasHeader = firstCols.any { it.contains("fecha") || it.contains("date") }
        val startIdx = if (hasHeader) 1 else 0
        val idempColIndex = if (hasHeader) {
            firstCols.indexOfFirst { it == "idempotency_key" || it == "client_request_id" }
        } else {
            7
        }

        val existingKeys = existingTransactions.flatMap { tx ->
            buildList {
                if (tx.id.isNotBlank()) add(tx.id.trim())
                tx.clientRequestId?.takeIf { it.isNotBlank() }?.let { add(it.trim()) }
            }
        }.toSet()

        val existingSignatures = existingTransactions.map {
            "${isoDate.format(Date(it.dateMillis))}|${it.amountCents}|${it.note.trim().lowercase()}"
        }.toSet()

        return lines.drop(startIdx).mapNotNull { line ->
            val cols = splitCsvLine(line)
            if (cols.size < 5) return@mapNotNull null
            val dateMillis = try {
                isoDate.parse(cols[0].trim())?.time ?: System.currentTimeMillis()
            } catch (_: Exception) {
                System.currentTimeMillis()
            }
            val rawType = cols[1].trim().lowercase()
            val type = when {
                rawType.contains("ingres") || rawType.contains("income") -> TransactionType.INCOME
                else -> TransactionType.EXPENSE
            }
            val catLabel = cols[2].trim().lowercase()
            val matchedCat = CategoryCatalog.forType(type)
                .firstOrNull { it.label.lowercase() == catLabel || it.key.lowercase() == catLabel }
                ?.key ?: if (type == TransactionType.INCOME) "OTHER_INCOME" else "OTHER_EXPENSE"
            val amountCents = FormatUtils.parseAmountToCents(cols[4])?.let { kotlin.math.abs(it) } ?: return@mapNotNull null
            if (amountCents <= 0L) return@mapNotNull null
            val note = cols.getOrNull(5)?.trim().orEmpty().take(200)
            val tags = cols.getOrNull(6)?.split(";")?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(10) ?: emptyList()
            val idempKey = if (idempColIndex >= 0) cols.getOrNull(idempColIndex)?.trim().orEmpty() else ""

            val isDup = if (idempKey.isNotEmpty()) {
                idempKey in existingKeys
            } else {
                val sig = "${isoDate.format(Date(dateMillis))}|$amountCents|${note.lowercase()}"
                sig in existingSignatures
            }

            ParsedCsvRow(
                dateMillis = dateMillis,
                type = type,
                categoryKey = matchedCat,
                amountCents = amountCents,
                note = note,
                tags = tags,
                isDuplicate = isDup,
                idempotencyKey = idempKey
            )
        }
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            "\"$escaped\""
        } else escaped
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"'); i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }
}
