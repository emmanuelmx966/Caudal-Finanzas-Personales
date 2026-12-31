package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.DebtDirection
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Fase3DomainTest {

    // --- TAREA 2.5: CurrencyConversionEngine ---

    @Test
    fun `currency symbols and rate computation handle direct, cross, same, and missing currencies`() {
        assertEquals("€", CurrencyConversionEngine.symbolForCode("eur"))
        assertEquals("$", CurrencyConversionEngine.symbolForCode(null))
        assertEquals("JPY", CurrencyConversionEngine.symbolForCode("jpy"))

        val usdRates = mapOf("USD" to 1.0, "MXN" to 20.0, "EUR" to 0.8, "BAD" to -2.0)
        assertEquals(1.0, CurrencyConversionEngine.computeRate("MXN", "mxn", usdRates)!!, 0.0001)
        assertEquals(20.0, CurrencyConversionEngine.computeRate("USD", "MXN", usdRates)!!, 0.0001)
        assertEquals(25.0, CurrencyConversionEngine.computeRate("EUR", "MXN", usdRates)!!, 0.0001)
        assertNull(CurrencyConversionEngine.computeRate("", "MXN", usdRates))
        assertNull(CurrencyConversionEngine.computeRate("USD", "ZZZ", usdRates))
        assertNull(CurrencyConversionEngine.computeRate("USD", "BAD", usdRates))

        assertEquals(250_00L, CurrencyConversionEngine.convertCents(10_00L, "EUR", "MXN", usdRates))
        assertNull(CurrencyConversionEngine.convertCents(10_00L, "EUR", "ZZZ", usdRates))
    }

    @Test
    fun `consolidated net worth converts mixed currencies, tracks missing rates, and includes debts`() {
        val usdRates = mapOf("USD" to 1.0, "MXN" to 20.0, "EUR" to 0.8)
        val accounts = listOf(
            Account(id = "a1", name = "MXN Checking", balanceCents = 100_000L, currencyCode = "MXN", includedInNetWorth = true),
            Account(id = "a2", name = "USD Savings", balanceCents = 10_000L, currencyCode = "USD", includedInNetWorth = true),
            Account(id = "a3", name = "Credit EUR", balanceCents = -4_000L, currencyCode = "EUR", includedInNetWorth = true),
            Account(id = "a4", name = "Crypto X", balanceCents = 5_000L, currencyCode = "XYZ", includedInNetWorth = true),
            Account(id = "a5", name = "Excluded", balanceCents = 999_999L, currencyCode = "MXN", includedInNetWorth = false),
            Account(id = "a6", name = "Archived", balanceCents = 999_999L, currencyCode = "MXN", archived = true)
        )
        val debts = listOf(
            Debt(id = "d1", name = "Préstamo amigo", direction = DebtDirection.OWED_TO_ME.name, remainingAmountCents = 50_000L),
            Debt(id = "d2", name = "Auto", direction = DebtDirection.OWED_BY_ME.name, remainingAmountCents = 40_000L),
            Debt(id = "d3", name = "Deleted", direction = DebtDirection.OWED_BY_ME.name, remainingAmountCents = 999_999L, deleted = true)
        )

        val result = CurrencyConversionEngine.computeConsolidatedNetWorth(accounts, debts, "MXN", usdRates)
        // a1 = 100_000 MXN
        // a2 = 10_000 USD * 20 = 200_000 MXN
        // a3 = -4_000 EUR * 25 = -100_000 MXN (liability)
        // a4 = 5_000 fallback (XYZ missing)
        // d1 = +50_000 asset, d2 = +40_000 liability
        assertEquals(355_000L, result.assetsCents)
        assertEquals(140_000L, result.liabilitiesCents)
        assertEquals(215_000L, result.netWorthCents)
        assertEquals(2, result.convertedAccountsCount)
        assertEquals(setOf("XYZ"), result.missingRateCurrencies)
    }

    @Test
    fun `fx rates json parsing, encoding, and decoding filter invalid payloads`() {
        assertTrue(CurrencyConversionEngine.parseFxRatesJson("").isEmpty())
        assertTrue(CurrencyConversionEngine.parseFxRatesJson("{\"base\":\"USD\"}").isEmpty())
        assertTrue(CurrencyConversionEngine.parseFxRatesJson("not-json").isEmpty())

        val parsed = CurrencyConversionEngine.parseFxRatesJson(
            """{"rates":{"MXN":20.15,"EUR":0.92,"BAD":-1,"LONGKEY":1.5}}"""
        )
        assertEquals(1.0, parsed["USD"]!!, 0.0001)
        assertEquals(20.15, parsed["MXN"]!!, 0.0001)
        assertEquals(0.92, parsed["EUR"]!!, 0.0001)
        assertFalse(parsed.containsKey("BAD"))
        assertFalse(parsed.containsKey("LONGKEY"))

        val encoded = CurrencyConversionEngine.encodeRatesMap(parsed)
        val decoded = CurrencyConversionEngine.decodeRatesMap(encoded)
        assertEquals(parsed, decoded)
        assertTrue(CurrencyConversionEngine.decodeRatesMap("").isEmpty())
        assertTrue(CurrencyConversionEngine.decodeRatesMap("{bad").isEmpty())
    }

    // --- TAREA 2.8: EncryptedBackupCrypto ---

    @Test
    fun `passphrase validation rejects blank and short passwords including 4-digit PINs`() {
        assertTrue(EncryptedBackupCrypto.validatePassphrase("").isFailure)
        assertTrue(EncryptedBackupCrypto.validatePassphrase("1234").isFailure)
        assertTrue(EncryptedBackupCrypto.validatePassphrase("short77").isFailure)
        assertTrue(EncryptedBackupCrypto.validatePassphrase("CaudalSafe#2026").isSuccess)
    }

    @Test
    fun `aes gcm encrypt and decrypt roundtrip works and detects wrong passphrase or tampering`() {
        val samplePayload = """{"app":"Caudal","version":3,"accounts":[{"id":"a1","balanceCents":12345}]}"""
        val encrypted = EncryptedBackupCrypto.encrypt(samplePayload, "MiClaveSegura2026!").getOrThrow()

        assertTrue(encrypted.contains(EncryptedBackupCrypto.FORMAT_VERSION))
        assertTrue(encrypted.contains(EncryptedBackupCrypto.KDF_ALGORITHM))
        assertTrue(encrypted.contains("${EncryptedBackupCrypto.PBKDF2_ITERATIONS}"))
        assertFalse(encrypted.contains("balanceCents"))

        val decrypted = EncryptedBackupCrypto.decrypt(encrypted, "MiClaveSegura2026!").getOrThrow()
        assertEquals(samplePayload, decrypted)

        assertTrue(EncryptedBackupCrypto.decrypt(encrypted, "").isFailure)
        assertTrue(EncryptedBackupCrypto.decrypt(encrypted, "ClaveEquivocada99").isFailure)

        val wrongFormat = encrypted.replace(EncryptedBackupCrypto.FORMAT_VERSION, "legacy_v0")
        assertTrue(EncryptedBackupCrypto.decrypt(wrongFormat, "MiClaveSegura2026!").isFailure)

        val tampered = encrypted.replace(Regex(""""cipherB64":\s*"[^"]*""""), """"cipherB64": "AAAA"""")
        assertTrue(EncryptedBackupCrypto.decrypt(tampered, "MiClaveSegura2026!").isFailure)
    }

    // --- TAREA 2.16: BankStatementParser ---

    @Test
    fun `ofx v1 sgml parses unclosed tags, timezone dates, bank name, categories, and FITID duplicates`() {
        val sgml = """
            OFXHEADER:100
            DATA:OFXSGML
            VERSION:102
            <OFX>
            <SIGNONMSGSRSV1><SONRS><FI><ORG>BBVA Mexico</FI></SONRS></SIGNONMSGSRSV1>
            <BANKMSGSRSV1><STMTTRNRS><STMTRS><BANKTRANLIST>
            <STMTTRN>
            <TRNTYPE>DEBIT
            <DTPOSTED>20261215120000[-6:CST]
            <TRNAMT>-245.50
            <FITID>FIT20261215_01
            <NAME>UBER TRIP CDMX
            <MEMO>Viaje aeropuerto
            <STMTTRN>
            <TRNTYPE>CREDIT
            <DTPOSTED>20261216
            <TRNAMT>15000.00
            <FITID>FIT20261216_02
            <NAME>DEPOSITO NOMINA QUINCENAL
            </BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1>
            </OFX>
        """.trimIndent()

        val existing = listOf(
            TransactionRecord(
                id = "tx1",
                clientRequestId = "ofx_FIT20261215_01",
                amountCents = 24550L
            )
        )

        val parsed = BankStatementParser.parseStatement(sgml, existing)
        assertEquals(StatementFormat.OFX_SGML, parsed.format)
        assertEquals("BBVA Mexico", parsed.detectedBank)
        assertEquals(2, parsed.rows.size)

        val row0 = parsed.rows[0]
        assertEquals(TransactionType.EXPENSE, row0.type)
        assertEquals(24550L, row0.amountCents)
        assertEquals("TRANSPORT", row0.categoryKey)
        assertEquals("ofx_FIT20261215_01", row0.idempotencyKey)
        assertTrue(row0.isDuplicate)

        val cal = Calendar.getInstance().apply { timeInMillis = row0.dateMillis }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(15, cal.get(Calendar.DAY_OF_MONTH))

        val row1 = parsed.rows[1]
        assertEquals(TransactionType.INCOME, row1.type)
        assertEquals(1_500_000L, row1.amountCents)
        assertEquals("SALARY", row1.categoryKey)
        assertFalse(row1.isDuplicate)
    }

    @Test
    fun `ofx v2 qfx xml parses closed tags and xml entities`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <OFX>
              <BANKMSGSRSV1><STMTTRNRS><STMTRS>
                <BANKACCTFROM><BANKID>014</BANKID></BANKACCTFROM>
                <BANKTRANLIST>
                  <STMTTRN>
                    <TRNTYPE>POS</TRNTYPE>
                    <DTPOSTED>20261218</DTPOSTED>
                    <TRNAMT>-89.90</TRNAMT>
                    <FITID>QFX-9901</FITID>
                    <NAME>AT&amp;T TELEFONIA</NAME>
                    <MEMO>Plan mensual</MEMO>
                  </STMTTRN>
                  <STMTTRN>
                    <TRNTYPE>DEP</TRNTYPE>
                    <DTPOSTED>20261219</DTPOSTED>
                    <TRNAMT>500.00</TRNAMT>
                    <FITID>QFX-9902</FITID>
                    <NAME>REEMBOLSO VIAJE</NAME>
                  </STMTTRN>
                </BANKTRANLIST>
              </STMTRS></STMTTRNRS></BANKMSGSRSV1>
            </OFX>
        """.trimIndent()

        val parsed = BankStatementParser.parseStatement(xml, emptyList())
        assertEquals(StatementFormat.OFX_XML, parsed.format)
        assertEquals("Banco (014)", parsed.detectedBank)
        assertEquals(2, parsed.rows.size)
        assertEquals("AT&T TELEFONIA · Plan mensual", parsed.rows[0].note)
        assertEquals("BILLS", parsed.rows[0].categoryKey)
        assertEquals("REFUND", parsed.rows[1].categoryKey)
        assertEquals(TransactionType.INCOME, parsed.rows[1].type)
    }

    @Test
    fun `multi-bank csv supports semicolon, split cargo abono columns, dd-mm-yyyy dates, and caudal positional csv`() {
        val empty = BankStatementParser.parseStatement("   ", emptyList())
        assertTrue(empty.rows.isEmpty())

        val bankCsv = """
            Fecha;Concepto;Cargo;Abono;Referencia
            15/12/2026;"SPOTIFY FAMILIAR";199,00;;REF-100
            16/12/2026;"NÓMINA EMPRESA";;"12.500,50";REF-101
            17/12/2026;"STARBUCKS REFORMA";85.00;;
        """.trimIndent()

        val existing = listOf(
            TransactionRecord(
                id = "REF-100",
                categoryKey = "SUBSCRIPTIONS",
                amountCents = 19900L,
                note = "Spotify"
            )
        )

        val parsedBank = BankStatementParser.parseStatement(bankCsv, existing)
        assertEquals(StatementFormat.CSV, parsedBank.format)
        assertNotNull(parsedBank.detectedBank)
        assertEquals(3, parsedBank.rows.size)
        assertTrue(parsedBank.rows[0].isDuplicate)
        assertEquals("SUBSCRIPTIONS", parsedBank.rows[0].categoryKey)
        assertEquals(TransactionType.INCOME, parsedBank.rows[1].type)
        assertEquals(1_250_050L, parsedBank.rows[1].amountCents)
        assertEquals("COFFEE", parsedBank.rows[2].categoryKey)

        // Positional format without header
        val positional = "2026-12-20,Gasto,Supermercado,Debito,420.00,WALMART EXPRESS,hogar,req_pos_1"
        val parsedPos = BankStatementParser.parseStatement(positional, emptyList())
        assertEquals(1, parsedPos.rows.size)
        assertEquals("GROCERIES", parsedPos.rows[0].categoryKey)
        assertEquals(listOf("hogar"), parsedPos.rows[0].tags)
        assertEquals("req_pos_1", parsedPos.rows[0].idempotencyKey)
    }
}
