package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.ParsedCsvRow
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class StatementFormat(val label: String) {
    OFX_SGML("OFX SGML"),
    OFX_XML("OFX / QFX"),
    CSV("CSV")
}

data class ParsedStatementResult(
    val format: StatementFormat,
    val detectedBank: String?,
    val rows: List<ParsedCsvRow>
)

/**
 * Pure-JVM multi-bank statement parser supporting OFX v1 (SGML), OFX v2 / QFX (XML),
 * and multi-bank CSV exports with deterministic FITID / idempotency-key deduplication
 * and merchant auto-categorization (EPIC-002 Task 2.16).
 */
object BankStatementParser {

    private val isoDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    /** Fallback date-pattern order when no file-level evidence exists. */
    private val DEFAULT_DATE_PATTERNS = listOf(
        "yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "dd-MM-yyyy", "yyyy/MM/dd"
    )

    private val expenseKeywords: List<Pair<List<String>, String>> = listOf(
        listOf("uber", "didi", "cabify", "lyft", "taxi", "gasolina", "pemex", "shell", "bp ", "estacionamiento", "peaje", "metro") to "TRANSPORT",
        listOf("walmart", "soriana", "chedraui", "costco", "sam's", "superama", "heb", "oxxo", "7-eleven", "supermercado", "mercado") to "GROCERIES",
        listOf("netflix", "spotify", "disney", "hbo", "max ", "prime video", "apple.com/bill", "google one", "youtube", "icloud", "suscrip") to "SUBSCRIPTIONS",
        listOf("starbucks", "café", "cafe", "cielito", "juan valdez", "bakery", "panader") to "COFFEE",
        listOf("rappi", "uber eats", "didi food", "restaurante", "taqueria", "mcdonald", "burger", "pizza", "comida") to "FOOD",
        listOf("cfe", "luz", "agua", "telmex", "totalplay", "izzi", "telcel", "at&t", "movistar", "gas natural", "internet") to "BILLS",
        listOf("amazon", "mercado libre", "liverpool", "zara", "shein", "tienda", "compra") to "SHOPPING",
        listOf("farmacia", "hospital", "clínica", "clinica", "doctor", "médico", "medico", "dental", "salud") to "HEALTH",
        listOf("aeromexico", "volaris", "viva aerobus", "iberia", "airbnb", "hotel", "vuelo", "viaje") to "TRAVEL",
        listOf("renta", "hipoteca", "alquiler", "mantenimiento") to "HOUSING",
        listOf("universidad", "colegiatura", "udemy", "coursera", "escuela", "libro") to "EDUCATION"
    )

    private val incomeKeywords: List<Pair<List<String>, String>> = listOf(
        listOf("nómina", "nomina", "salario", "sueldo", "payroll", "quincena") to "SALARY",
        listOf("reembolso", "devolucion", "devolución", "refund", "cashback") to "REFUND",
        listOf("dividendo", "rendimiento", "intereses", "cetes", "dividend", "interest") to "INVESTMENT_INC",
        listOf("honorarios", "freelance", "consultoría", "consultoria") to "FREELANCE"
    )

    fun parseStatement(
        rawContent: String,
        existingTransactions: List<TransactionRecord>
    ): ParsedStatementResult {
        val content = rawContent.trimStart('\uFEFF').trim()
        if (content.isEmpty()) {
            return ParsedStatementResult(StatementFormat.CSV, null, emptyList())
        }

        val existingKeys = existingTransactions.flatMap { tx ->
            buildList {
                if (tx.id.isNotBlank()) add(tx.id.trim())
                tx.clientRequestId?.takeIf { it.isNotBlank() }?.let { add(it.trim()) }
            }
        }.toSet()

        val existingSignatures = existingTransactions.map {
            "${isoDate.format(Date(it.dateMillis))}|${it.amountCents}|${it.note.trim().lowercase(Locale.ROOT)}"
        }.toSet()

        val looksLikeOfx = content.contains("<OFX>", ignoreCase = true) ||
            content.contains("OFXHEADER:", ignoreCase = true) ||
            content.contains("<STMTTRN>", ignoreCase = true)

        return if (looksLikeOfx) {
            parseOfx(content, existingTransactions, existingKeys, existingSignatures)
        } else {
            parseCsv(content, existingTransactions, existingKeys, existingSignatures)
        }
    }

    private fun parseOfx(
        content: String,
        existingTransactions: List<TransactionRecord>,
        existingKeys: Set<String>,
        existingSignatures: Set<String>
    ): ParsedStatementResult {
        val isXml = content.contains("<?xml", ignoreCase = true) ||
            content.contains("</TRNAMT>", ignoreCase = true) ||
            content.contains("</FITID>", ignoreCase = true)
        val format = if (isXml) StatementFormat.OFX_XML else StatementFormat.OFX_SGML

        val org = extractOfxTag(content, "ORG")?.takeIf { it.isNotBlank() }
        val bankId = extractOfxTag(content, "BANKID")?.takeIf { it.isNotBlank() }
        val detectedBank = org ?: bankId?.let { "Banco ($it)" }

        val blockRegex = Regex("(?is)<STMTTRN>(.*?)(?=</STMTTRN>|<STMTTRN>|</BANKTRANLIST>|</CCSTMTTRNRS>|</STMTTRNRS>|$)")
        val rows = blockRegex.findAll(content).mapNotNull { match ->
            val block = match.groupValues[1]
            val amtRaw = extractOfxTag(block, "TRNAMT") ?: return@mapNotNull null
            val parsedAmt = parseSignedAmountCents(amtRaw) ?: return@mapNotNull null
            val absCents = abs(parsedAmt)
            if (absCents <= 0L) return@mapNotNull null

            val trnType = extractOfxTag(block, "TRNTYPE").orEmpty().trim().uppercase(Locale.ROOT)
            val type = when {
                parsedAmt < 0L -> TransactionType.EXPENSE
                trnType in setOf("DEBIT", "PAYMENT", "POS", "ATM", "CHECK", "FEE", "SRVCHG", "DIRECTDEBIT") -> TransactionType.EXPENSE
                parsedAmt > 0L -> TransactionType.INCOME
                trnType in setOf("CREDIT", "DEP", "DIRECTDEP", "INT", "DIV") -> TransactionType.INCOME
                else -> TransactionType.EXPENSE
            }

            val dtPosted = extractOfxTag(block, "DTPOSTED").orEmpty()
            // Policy: rows without a parseable date are REJECTED (consistent with
            // the header-CSV path) instead of being silently filed under today's
            // date, which would pollute the current month's budgets.
            val dateMillis = parseOfxDate(dtPosted) ?: return@mapNotNull null
            val name = extractOfxTag(block, "NAME").orEmpty().trim()
            val memo = extractOfxTag(block, "MEMO").orEmpty().trim()
            val note = when {
                name.isNotBlank() && memo.isNotBlank() && !memo.equals(name, ignoreCase = true) ->
                    "$name · $memo"
                name.isNotBlank() -> name
                else -> memo
            }.take(200)

            val fitId = extractOfxTag(block, "FITID").orEmpty().trim()
            val idempKey = if (fitId.isNotEmpty()) buildOfxIdempotencyKey(fitId) else ""
            val isDup = isDuplicateRow(idempKey, dateMillis, absCents, note, existingKeys, existingSignatures)
            val categoryKey = inferCategoryKey(
                explicitCategory = null,
                note = note,
                type = type,
                history = existingTransactions
            )

            ParsedCsvRow(
                dateMillis = dateMillis,
                type = type,
                categoryKey = categoryKey,
                amountCents = absCents,
                note = note,
                tags = listOfNotNull(detectedBank?.take(20)?.lowercase(Locale.ROOT)?.replace(" ", "_")),
                isDuplicate = isDup,
                idempotencyKey = idempKey
            )
        }.toList()

        return ParsedStatementResult(
            format = format,
            detectedBank = detectedBank,
            rows = rows
        )
    }

    private fun extractOfxTag(block: String, tagName: String): String? {
        val xmlRegex = Regex("(?is)<$tagName>\\s*([^<\\r\\n]+?)\\s*</$tagName>")
        xmlRegex.find(block)?.let { return decodeXmlEntities(it.groupValues[1].trim()) }
        val sgmlRegex = Regex("(?im)<$tagName>\\s*([^<\\r\\n]+)")
        sgmlRegex.find(block)?.let { return decodeXmlEntities(it.groupValues[1].trim()) }
        return null
    }

    private fun decodeXmlEntities(value: String): String =
        // Order matters: &amp; must be decoded LAST, otherwise the literal text
        // "&amp;lt;" would double-decode into "<".
        value.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")

    private fun parseOfxDate(raw: String): Long? {
        val digits = raw.takeWhile { it.isDigit() }
        if (digits.length < 8) return null
        val year = digits.substring(0, 4).toIntOrNull() ?: return null
        val month = digits.substring(4, 6).toIntOrNull() ?: return null
        val day = digits.substring(6, 8).toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        return try {
            val cal = Calendar.getInstance().apply {
                // Non-lenient: "2026-02-31" must be REJECTED, not silently rolled
                // over to March 3 by the default lenient calendar.
                isLenient = false
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCsv(
        content: String,
        existingTransactions: List<TransactionRecord>,
        existingKeys: Set<String>,
        existingSignatures: Set<String>
    ): ParsedStatementResult {
        val lines = content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) {
            return ParsedStatementResult(StatementFormat.CSV, null, emptyList())
        }

        val datePatterns = datePatternOrderFor(content)

        val delimiter = detectDelimiter(lines.first())
        val firstColsRaw = splitDelimitedLine(lines.first(), delimiter)
        val firstCols = firstColsRaw.map { it.trim().lowercase(Locale.ROOT) }
        val hasHeader = firstCols.any {
            it.contains("fecha") || it.contains("date") || it.contains("monto") ||
                it.contains("amount") || it.contains("importe") || it.contains("cargo") || it.contains("concepto")
        }

        if (!hasHeader) {
            // Backward-compatible positional Caudal CSV format:
            // Date, Type, Category, Account, Amount, Note, Tags, idempotency_key
            val rows = lines.mapNotNull { line ->
                val cols = splitDelimitedLine(line, delimiter)
                if (cols.size < 5) return@mapNotNull null
                // Reject rows with unparseable dates (consistent with the
                // header-CSV path) instead of defaulting them to today.
                val dateMillis = parseFlexibleDate(cols[0], datePatterns) ?: return@mapNotNull null
                val rawType = cols[1].trim().lowercase(Locale.ROOT)
                val type = if (rawType.contains("ingres") || rawType.contains("income")) TransactionType.INCOME else TransactionType.EXPENSE
                val amountCents = parseSignedAmountCents(cols[4])?.let(::abs) ?: return@mapNotNull null
                if (amountCents <= 0L) return@mapNotNull null
                val note = cols.getOrNull(5)?.trim().orEmpty().take(200)
                val tags = cols.getOrNull(6)?.split(";")?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(10) ?: emptyList()
                val idempKey = cols.getOrNull(7)?.trim().orEmpty()
                val catKey = inferCategoryKey(cols[2].trim(), note, type, existingTransactions)
                ParsedCsvRow(
                    dateMillis = dateMillis,
                    type = type,
                    categoryKey = catKey,
                    amountCents = amountCents,
                    note = note,
                    tags = tags,
                    isDuplicate = isDuplicateRow(idempKey, dateMillis, amountCents, note, existingKeys, existingSignatures),
                    idempotencyKey = idempKey
                )
            }
            return ParsedStatementResult(StatementFormat.CSV, null, rows)
        }

        val dateIdx = firstCols.indexOfFirst { it.contains("fecha") || it.contains("date") }
        val typeIdx = firstCols.indexOfFirst { it == "tipo" || it == "type" }
        val catIdx = firstCols.indexOfFirst { it.contains("categor") }
        val noteIdx = firstCols.indexOfFirst {
            it == "nota" || it.contains("concept") || it.contains("descrip") ||
                it.contains("memo") || it.contains("merchant") || it.contains("detalle") || it == "note"
        }
        val amountIdx = firstCols.indexOfFirst {
            it == "monto" || it == "importe" || it == "amount" || it == "valor" || it == "total"
        }
        val debitIdx = firstCols.indexOfFirst {
            it == "cargo" || it == "cargos" || it == "retiro" || it == "debit" || it == "egreso" || it == "gasto"
        }
        val creditIdx = firstCols.indexOfFirst {
            it == "abono" || it == "abonos" || it == "deposito" || it == "depósito" || it == "credit" || it == "ingreso"
        }
        val tagsIdx = firstCols.indexOfFirst { it == "etiquetas" || it == "tags" }
        val idempIdx = firstCols.indexOfFirst {
            it == "idempotency_key" || it == "client_request_id" || it == "fitid" ||
                it == "folio" || it == "referencia" || it == "reference"
        }

        val rows = lines.drop(1).mapNotNull { line ->
            val cols = splitDelimitedLine(line, delimiter)
            if (cols.isEmpty()) return@mapNotNull null

            val dateMillis = if (dateIdx in cols.indices) {
                parseFlexibleDate(cols[dateIdx], datePatterns) ?: return@mapNotNull null
            } else {
                System.currentTimeMillis()
            }

            val signedFromSingle = if (amountIdx in cols.indices) parseSignedAmountCents(cols[amountIdx]) else null
            val debitVal = if (debitIdx in cols.indices) parseSignedAmountCents(cols[debitIdx])?.let(::abs)?.takeIf { it > 0L } else null
            val creditVal = if (creditIdx in cols.indices) parseSignedAmountCents(cols[creditIdx])?.let(::abs)?.takeIf { it > 0L } else null

            val rawType = if (typeIdx in cols.indices) cols[typeIdx].trim().lowercase(Locale.ROOT) else ""
            val (type, amountCents) = when {
                creditVal != null && (debitVal == null || creditVal > 0L) -> TransactionType.INCOME to creditVal
                debitVal != null -> TransactionType.EXPENSE to debitVal
                signedFromSingle != null -> {
                    val absAmt = abs(signedFromSingle)
                    if (absAmt <= 0L) return@mapNotNull null
                    val resolvedType = when {
                        rawType.contains("ingres") || rawType.contains("income") || rawType.contains("credit") || rawType.contains("abono") ->
                            TransactionType.INCOME
                        rawType.contains("gasto") || rawType.contains("expense") || rawType.contains("debit") || rawType.contains("cargo") ->
                            TransactionType.EXPENSE
                        signedFromSingle < 0L -> TransactionType.EXPENSE
                        typeIdx >= 0 -> TransactionType.EXPENSE
                        else -> TransactionType.INCOME
                    }
                    resolvedType to absAmt
                }
                else -> return@mapNotNull null
            }

            val note = (if (noteIdx in cols.indices) cols[noteIdx].trim() else "").take(200)
            val explicitCat = if (catIdx in cols.indices) cols[catIdx].trim() else null
            val tags = if (tagsIdx in cols.indices) {
                cols[tagsIdx].split(";").map { it.trim() }.filter { it.isNotEmpty() }.take(10)
            } else {
                emptyList()
            }
            val idempKey = if (idempIdx in cols.indices) cols[idempIdx].trim() else ""
            val catKey = inferCategoryKey(explicitCat, note, type, existingTransactions)

            ParsedCsvRow(
                dateMillis = dateMillis,
                type = type,
                categoryKey = catKey,
                amountCents = amountCents,
                note = note,
                tags = tags,
                isDuplicate = isDuplicateRow(idempKey, dateMillis, amountCents, note, existingKeys, existingSignatures),
                idempotencyKey = idempKey
            )
        }

        val bankHint = when {
            debitIdx >= 0 && creditIdx >= 0 -> "Estado de cuenta CSV"
            else -> null
        }
        return ParsedStatementResult(StatementFormat.CSV, bankHint, rows)
    }

    /**
     * Builds the OFX dedup key. The repository sanitizes request ids to
     * [A-Za-z0-9_-]{64}, so raw FITIDs containing '/', ':', '.' etc. would be
     * MANGLED into colliding keys ("AB/1" and "AB.1" both become "ofx_AB1"),
     * silently dropping the second transaction as a duplicate.
     *
     * Strategy: FITIDs already in the sanitized charset keep the legacy key form
     * (existing dedup keys stay valid); anything else is hashed with SHA-256
     * (JDK-only, no new dependency) into a collision-free, charset-safe key.
     */
    private fun buildOfxIdempotencyKey(fitId: String): String {
        val wsNormalized = fitId.replace(Regex("\\s+"), "_")
        val safe = wsNormalized.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        if (safe.isNotEmpty() && safe == wsNormalized && safe.length <= 60) {
            return "ofx_$safe"
        }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(fitId.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "ofxh_${hex.take(40)}"
    }

    private fun isDuplicateRow(
        idempKey: String,
        dateMillis: Long,
        amountCents: Long,
        note: String,
        existingKeys: Set<String>,
        existingSignatures: Set<String>
    ): Boolean {
        if (idempKey.isNotEmpty()) return idempKey in existingKeys
        val sig = "${isoDate.format(Date(dateMillis))}|$amountCents|${note.trim().lowercase(Locale.ROOT)}"
        return sig in existingSignatures
    }

    private fun inferCategoryKey(
        explicitCategory: String?,
        note: String,
        type: TransactionType,
        history: List<TransactionRecord>
    ): String {
        val explicit = explicitCategory?.trim().orEmpty()
        if (explicit.isNotEmpty()) {
            knownCategoryKey(explicit, type)?.let { return it }
        }
        TransactionSearchEngine.suggestCategoryForNote(note, type, history)
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        val lower = note.lowercase(Locale.ROOT)
        val keywords = if (type == TransactionType.INCOME) incomeKeywords else expenseKeywords
        for ((terms, catKey) in keywords) {
            if (terms.any { lower.contains(it) }) return catKey
        }
        return if (type == TransactionType.INCOME) "OTHER_INCOME" else "OTHER_EXPENSE"
    }

    private fun knownCategoryKey(raw: String, type: TransactionType): String? {
        val clean = raw.trim().lowercase(Locale.ROOT)
        val map = if (type == TransactionType.INCOME) {
            mapOf(
                "salary" to "SALARY", "salario" to "SALARY", "nómina" to "SALARY", "nomina" to "SALARY",
                "freelance" to "FREELANCE", "business" to "BUSINESS", "negocio" to "BUSINESS",
                "investment_inc" to "INVESTMENT_INC", "inversiones" to "INVESTMENT_INC",
                "gift" to "GIFT", "regalo" to "GIFT", "refund" to "REFUND", "reembolso" to "REFUND",
                "other_income" to "OTHER_INCOME", "otros ingresos" to "OTHER_INCOME"
            )
        } else {
            mapOf(
                "food" to "FOOD", "alimentación" to "FOOD", "alimentacion" to "FOOD",
                "groceries" to "GROCERIES", "supermercado" to "GROCERIES",
                "housing" to "HOUSING", "vivienda" to "HOUSING",
                "bills" to "BILLS", "servicios" to "BILLS",
                "transport" to "TRANSPORT", "transporte" to "TRANSPORT",
                "health" to "HEALTH", "salud" to "HEALTH",
                "subscriptions" to "SUBSCRIPTIONS", "suscripciones" to "SUBSCRIPTIONS",
                "leisure" to "LEISURE", "ocio" to "LEISURE",
                "coffee" to "COFFEE", "café y salidas" to "COFFEE",
                "shopping" to "SHOPPING", "compras" to "SHOPPING",
                "clothing" to "CLOTHING", "ropa" to "CLOTHING",
                "tech" to "TECH", "tecnología" to "TECH",
                "education" to "EDUCATION", "educación" to "EDUCATION",
                "travel" to "TRAVEL", "viajes" to "TRAVEL",
                "sports" to "SPORTS", "deporte" to "SPORTS",
                "family" to "FAMILY", "familia" to "FAMILY",
                "pets" to "PETS", "mascotas" to "PETS",
                "debt" to "DEBT", "pago de deuda" to "DEBT",
                "other_expense" to "OTHER_EXPENSE", "otros" to "OTHER_EXPENSE"
            )
        }
        return map[clean]
    }

    private fun parseSignedAmountCents(raw: String): Long? {
        var s = raw.trim()
            .replace("$", "")
            .replace("€", "")
            .replace("MXN", "", ignoreCase = true)
            .replace("USD", "", ignoreCase = true)
            .replace("EUR", "", ignoreCase = true)
            .replace(" ", "")
        if (s.isEmpty()) return null
        val parenNegative = s.startsWith("(") && s.endsWith(")")
        if (parenNegative) s = "-" + s.substring(1, s.length - 1)

        // Handle thousand separators vs decimal separators, e.g. "1,234.56" or "1.234,56"
        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        s = when {
            lastComma >= 0 && lastDot >= 0 -> {
                if (lastComma > lastDot) s.replace(".", "").replace(",", ".")
                else s.replace(",", "")
            }
            lastComma >= 0 -> {
                val after = s.length - lastComma - 1
                if (after == 3 && !s.startsWith("0,")) s.replace(",", "") else s.replace(",", ".")
            }
            else -> s
        }
        val d = s.toDoubleOrNull() ?: return null
        if (!d.isFinite()) return null
        // Sane magnitude bound: |amount| >= 10^10 units would exceed the ±10^12
        // cents ceiling enforced by the Firestore rules (and any real statement).
        // Also blocks exponent-notation saturation (e.g. "1e18" → Long.MAX_VALUE).
        if (abs(d) >= 1e10) return null
        return (d * 100.0).roundToLong()
    }

    private fun parseFlexibleDate(raw: String, patterns: List<String> = DEFAULT_DATE_PATTERNS): Long? {
        val clean = raw.trim().substringBefore("T").substringBefore(" ")
        if (clean.isEmpty()) return null
        for (p in patterns) {
            try {
                val fmt = SimpleDateFormat(p, Locale.US).apply { isLenient = false }
                val parsed = fmt.parse(clean)
                if (parsed != null) {
                    val cal = Calendar.getInstance().apply {
                        time = parsed
                        set(Calendar.HOUR_OF_DAY, 12)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    return cal.timeInMillis
                }
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }

    /**
     * Evidence-based disambiguation of dd/MM vs MM/dd: scans every date-looking
     * token in the file for components that can only be a day (> 12). With no
     * evidence, day-first wins (matches the app's es-LatAm default and the
     * previous behavior). Ambiguous dates (both <= 12) are then interpreted
     * consistently with the rest of the file instead of being silently swapped.
     */
    private fun datePatternOrderFor(content: String): List<String> {
        var dayFirstEvidence = false
        var monthFirstEvidence = false
        val tokenRegex = Regex("\\b(\\d{1,2})[/](\\d{1,2})[/](\\d{2,4})\\b")
        for (line in content.lineSequence()) {
            for (m in tokenRegex.findAll(line)) {
                val first = m.groupValues[1].toIntOrNull() ?: continue
                val second = m.groupValues[2].toIntOrNull() ?: continue
                if (first > 12 && second <= 12) dayFirstEvidence = true
                if (second > 12 && first <= 12) monthFirstEvidence = true
            }
        }
        val slashOrder = when {
            dayFirstEvidence && !monthFirstEvidence -> listOf("dd/MM/yyyy", "MM/dd/yyyy")
            monthFirstEvidence && !dayFirstEvidence -> listOf("MM/dd/yyyy", "dd/MM/yyyy")
            else -> listOf("dd/MM/yyyy", "MM/dd/yyyy")
        }
        return listOf("yyyy-MM-dd") + slashOrder + listOf("dd-MM-yyyy", "yyyy/MM/dd")
    }

    private fun detectDelimiter(headerLine: String): Char {
        var commas = 0
        var semis = 0
        var inQuotes = false
        headerLine.forEach { ch ->
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> commas++
                ch == ';' && !inQuotes -> semis++
            }
        }
        return if (semis > commas) ';' else ','
    }

    private fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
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
                ch == delimiter && !inQuotes -> {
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
