package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.ui.FinanceDashboardData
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
    val isDuplicate: Boolean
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
        val sb = StringBuilder()
        sb.appendLine("Fecha,Tipo,Categoría,Cuenta,Monto,Nota,Etiquetas")
        transactions.forEach { tx ->
            val dateStr = isoDate.format(Date(tx.dateMillis))
            val typeStr = tx.transactionType.label
            val catStr = csvEscape(data.categoryLabel(tx.categoryKey))
            val accStr = csvEscape(data.accountById(tx.accountId)?.name ?: "Cuenta")
            val amountStr = String.format(Locale.US, "%.2f", tx.amountCents / 100.0)
            val noteStr = csvEscape(tx.note)
            val tagsStr = csvEscape(tx.tags.joinToString(";"))
            sb.appendLine("$dateStr,$typeStr,$catStr,$accStr,$amountStr,$noteStr,$tagsStr")
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "Exportar CSV de movimientos")
    }

    fun exportExecutivePdf(
        context: Context,
        data: FinanceDashboardData
    ): Result<Unit> = runCatching {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B422D")
            textSize = 24f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#56635D")
            textSize = 11f
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B422D")
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#17201C")
            textSize = 11.5f
        }
        val accentBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B422D")
        }
        val lightBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F2F0EA")
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f
        }
        val whiteBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9BA6A1")
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }

        // Top band
        canvas.drawText("Caudal", 40f, 56f, titlePaint)
        canvas.drawText(
            "Reporte Financiero Ejecutivo · ${FormatUtils.formatMonthLabel(data.selectedMonthKey)}",
            40f,
            76f,
            subtitlePaint
        )
        canvas.drawText(
            "Usuario: ${data.profile.displayName}   |   Generado: ${isoDate.format(Date())}",
            40f,
            94f,
            subtitlePaint
        )

        // Hero Net Worth Box
        val heroRect = RectF(40f, 114f, 555f, 206f)
        canvas.drawRoundRect(heroRect, 14f, 14f, accentBg)
        canvas.drawText("Patrimonio neto", 60f, 140f, whitePaint)
        canvas.drawText(
            FormatUtils.formatMoney(data.netWorthCents, data.currencySymbol),
            60f,
            172f,
            whiteBigPaint
        )
        canvas.drawText(
            "Activos: ${FormatUtils.formatMoney(data.totalAssetsCents, data.currencySymbol)}     Deudas: ${FormatUtils.formatMoney(data.totalLiabilitiesCents, data.currencySymbol)}",
            60f,
            192f,
            whitePaint
        )

        // Monthly KPI Strip
        val kpiRect = RectF(40f, 224f, 555f, 294f)
        canvas.drawRoundRect(kpiRect, 12f, 12f, lightBg)
        canvas.drawText("Ingresos del mes", 58f, 248f, subtitlePaint)
        canvas.drawText(FormatUtils.formatMoney(data.monthIncomeCents, data.currencySymbol), 58f, 272f, headerPaint)
        canvas.drawText("Gastos del mes", 220f, 248f, subtitlePaint)
        canvas.drawText(FormatUtils.formatMoney(data.monthExpenseCents, data.currencySymbol), 220f, 272f, headerPaint)
        canvas.drawText("Tasa de ahorro", 390f, 248f, subtitlePaint)
        canvas.drawText("${data.monthSavingsRatePct}%", 390f, 272f, headerPaint)

        // Top expense categories bar list
        var y = 330f
        canvas.drawText("Principales categorías de gasto", 40f, y, headerPaint)
        y += 22f
        val topExpenses = data.breakdownForMonths(TransactionType.EXPENSE, setOf(data.selectedMonthKey)).take(8)
        if (topExpenses.isEmpty()) {
            canvas.drawText("Sin gastos registrados en este periodo.", 40f, y, bodyPaint)
            y += 22f
        } else {
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#148259") }
            topExpenses.forEach { item ->
                canvas.drawText(item.label, 40f, y, bodyPaint)
                canvas.drawText(
                    "${FormatUtils.formatMoney(item.totalCents, data.currencySymbol)} (${String.format(Locale.US, "%.1f%%", item.percentage)})",
                    380f,
                    y,
                    bodyPaint
                )
                val maxBarW = 140f
                val barW = (item.percentage / 100f * maxBarW).coerceIn(4f, maxBarW)
                canvas.drawRoundRect(RectF(220f, y - 9f, 220f + maxBarW, y - 1f), 4f, 4f, lightBg)
                canvas.drawRoundRect(RectF(220f, y - 9f, 220f + barW, y - 1f), 4f, 4f, barPaint)
                y += 24f
            }
        }

        // Accounts summary
        y += 20f
        canvas.drawText("Resumen de cuentas activas", 40f, y, headerPaint)
        y += 22f
        data.activeAccounts.take(8).forEach { acc ->
            canvas.drawText("${acc.name} (${acc.accountType.label})", 40f, y, bodyPaint)
            canvas.drawText(FormatUtils.formatMoney(acc.balanceCents, data.currencySymbol), 410f, y, bodyPaint)
            y += 20f
        }

        // Footer watermark
        canvas.drawText("Confidencial - Generado por Caudal", 297.5f, 814f, watermarkPaint)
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

    fun parseCsvForImport(
        csvContent: String,
        existingTransactions: List<TransactionRecord>
    ): List<ParsedCsvRow> {
        val lines = csvContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val startIdx = if (lines.first().lowercase().contains("fecha") || lines.first().lowercase().contains("date")) 1 else 0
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
            val sig = "${isoDate.format(Date(dateMillis))}|$amountCents|${note.lowercase()}"
            ParsedCsvRow(
                dateMillis = dateMillis,
                type = type,
                categoryKey = matchedCat,
                amountCents = amountCents,
                note = note,
                tags = tags,
                isDuplicate = sig in existingSignatures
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
