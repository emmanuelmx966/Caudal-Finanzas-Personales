package com.caudal.emmanuelmx.data.local

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.Debt
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.UserProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure entity ↔ domain mappers for the offline cache. No Android dependencies
 * beyond org.json, so they are unit-testable on the JVM (Robolectric provides
 * org.json for local tests).
 */
object LocalCacheMappers {

    // ── Tags / string-list JSON codec ──────────────────────────────────────────

    fun encodeStringList(values: List<String>): String {
        val arr = JSONArray()
        values.forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    // ── Balance-deltas JSON codec (pending optimistic operations) ──────────────

    fun encodeBalanceDeltas(deltas: Map<String, Long>): String {
        if (deltas.isEmpty()) return "{}"
        val obj = JSONObject()
        deltas.forEach { (accId, delta) -> obj.put(accId, delta) }
        return obj.toString()
    }

    fun decodeBalanceDeltas(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, Long>()
            for (key in obj.keys()) out[key] = obj.optLong(key, 0L)
            out
        }.getOrDefault(emptyMap())
    }

    // ── Transactions ───────────────────────────────────────────────────────────

    fun transactionToEntity(tx: TransactionRecord, userId: String, nowMillis: Long = System.currentTimeMillis()): TransactionEntity =
        TransactionEntity(
            id = tx.id,
            userId = userId,
            type = tx.type,
            amountCents = tx.amountCents,
            categoryKey = tx.categoryKey,
            accountId = tx.accountId,
            toAccountId = tx.toAccountId,
            note = tx.note,
            dateMillis = tx.dateMillis,
            recurringId = tx.recurringId,
            feeCents = tx.feeCents,
            subcategory = tx.subcategory,
            tags = encodeStringList(tx.tags),
            originalCurrencyCode = tx.originalCurrencyCode,
            originalAmountCents = tx.originalAmountCents,
            exchangeRate = tx.exchangeRate,
            deleted = tx.deleted,
            deletedAtMillis = tx.deletedAtMillis,
            clientRequestId = tx.clientRequestId,
            pendingSync = false,
            pendingBalanceDeltas = "{}",
            updatedAtMillis = nowMillis
        )

    fun entityToTransaction(e: TransactionEntity): TransactionRecord = TransactionRecord(
        id = e.id,
        type = e.type,
        amountCents = e.amountCents,
        categoryKey = e.categoryKey,
        accountId = e.accountId,
        toAccountId = e.toAccountId,
        note = e.note,
        dateMillis = e.dateMillis,
        recurringId = e.recurringId,
        feeCents = e.feeCents,
        subcategory = e.subcategory,
        tags = decodeStringList(e.tags),
        originalCurrencyCode = e.originalCurrencyCode,
        originalAmountCents = e.originalAmountCents,
        exchangeRate = e.exchangeRate,
        deleted = e.deleted,
        deletedAtMillis = e.deletedAtMillis,
        clientRequestId = e.clientRequestId
    )

    // ── Accounts ───────────────────────────────────────────────────────────────

    fun accountToEntity(acc: Account, userId: String, nowMillis: Long = System.currentTimeMillis()): AccountEntity =
        AccountEntity(
            id = acc.id,
            userId = userId,
            name = acc.name,
            type = acc.type,
            balanceCents = acc.balanceCents,
            creditLimitCents = acc.creditLimitCents,
            colorHex = acc.colorHex,
            iconKey = acc.iconKey,
            includedInNetWorth = acc.includedInNetWorth,
            archived = acc.archived,
            referenceNumber = acc.referenceNumber,
            statementDay = acc.statementDay,
            paymentDueDay = acc.paymentDueDay,
            investmentKind = acc.investmentKind,
            linkedGoalId = acc.linkedGoalId,
            currencyCode = acc.currencyCode,
            deleted = acc.deleted,
            deletedAtMillis = acc.deletedAtMillis,
            updatedAtMillis = nowMillis
        )

    fun entityToAccount(e: AccountEntity, optimisticDeltaCents: Long = 0L): Account = Account(
        id = e.id,
        name = e.name,
        type = e.type,
        balanceCents = e.balanceCents + optimisticDeltaCents,
        creditLimitCents = e.creditLimitCents,
        colorHex = e.colorHex,
        iconKey = e.iconKey,
        includedInNetWorth = e.includedInNetWorth,
        archived = e.archived,
        referenceNumber = e.referenceNumber,
        statementDay = e.statementDay,
        paymentDueDay = e.paymentDueDay,
        investmentKind = e.investmentKind,
        linkedGoalId = e.linkedGoalId,
        currencyCode = e.currencyCode,
        deleted = e.deleted,
        deletedAtMillis = e.deletedAtMillis
    )

    // ── Budgets ────────────────────────────────────────────────────────────────

    fun budgetToEntity(b: Budget, userId: String): BudgetEntity = BudgetEntity(
        id = b.id,
        userId = userId,
        categoryKey = b.categoryKey,
        monthlyLimitCents = b.monthlyLimitCents,
        monthKey = b.monthKey,
        alertThresholdPct = b.alertThresholdPct,
        rollover = b.rollover,
        deleted = b.deleted,
        deletedAtMillis = b.deletedAtMillis
    )

    fun entityToBudget(e: BudgetEntity): Budget = Budget(
        id = e.id,
        categoryKey = e.categoryKey,
        monthlyLimitCents = e.monthlyLimitCents,
        monthKey = e.monthKey,
        alertThresholdPct = e.alertThresholdPct,
        rollover = e.rollover,
        deleted = e.deleted,
        deletedAtMillis = e.deletedAtMillis
    )

    // ── Goals ──────────────────────────────────────────────────────────────────

    fun goalToEntity(g: SavingsGoal, userId: String): SavingsGoalEntity = SavingsGoalEntity(
        id = g.id,
        userId = userId,
        name = g.name,
        targetAmountCents = g.targetAmountCents,
        currentAmountCents = g.currentAmountCents,
        targetDateMillis = g.targetDateMillis,
        colorHex = g.colorHex,
        iconKey = g.iconKey,
        accountId = g.accountId,
        priority = g.priority,
        deleted = g.deleted,
        deletedAtMillis = g.deletedAtMillis
    )

    fun entityToGoal(e: SavingsGoalEntity): SavingsGoal = SavingsGoal(
        id = e.id,
        name = e.name,
        targetAmountCents = e.targetAmountCents,
        currentAmountCents = e.currentAmountCents,
        targetDateMillis = e.targetDateMillis,
        colorHex = e.colorHex,
        iconKey = e.iconKey,
        accountId = e.accountId,
        priority = e.priority,
        deleted = e.deleted,
        deletedAtMillis = e.deletedAtMillis
    )

    // ── Debts ──────────────────────────────────────────────────────────────────

    fun debtToEntity(d: Debt, userId: String): DebtEntity = DebtEntity(
        id = d.id,
        userId = userId,
        name = d.name,
        direction = d.direction,
        totalAmountCents = d.totalAmountCents,
        remainingAmountCents = d.remainingAmountCents,
        interestRatePct = d.interestRatePct,
        interestType = d.interestType,
        minimumPaymentCents = d.minimumPaymentCents,
        dueDayOfMonth = d.dueDayOfMonth,
        counterparty = d.counterparty,
        deleted = d.deleted,
        deletedAtMillis = d.deletedAtMillis
    )

    fun entityToDebt(e: DebtEntity): Debt = Debt(
        id = e.id,
        name = e.name,
        direction = e.direction,
        totalAmountCents = e.totalAmountCents,
        remainingAmountCents = e.remainingAmountCents,
        interestRatePct = e.interestRatePct,
        interestType = e.interestType,
        minimumPaymentCents = e.minimumPaymentCents,
        dueDayOfMonth = e.dueDayOfMonth,
        counterparty = e.counterparty,
        deleted = e.deleted,
        deletedAtMillis = e.deletedAtMillis
    )

    // ── Recurring bills ────────────────────────────────────────────────────────

    fun recurringToEntity(r: RecurringBill, userId: String): RecurringBillEntity = RecurringBillEntity(
        id = r.id,
        userId = userId,
        title = r.title,
        type = r.type,
        amountCents = r.amountCents,
        categoryKey = r.categoryKey,
        accountId = r.accountId,
        frequency = r.frequency,
        nextDueMillis = r.nextDueMillis,
        active = r.active,
        unused = r.unused,
        deleted = r.deleted,
        deletedAtMillis = r.deletedAtMillis
    )

    fun entityToRecurring(e: RecurringBillEntity): RecurringBill = RecurringBill(
        id = e.id,
        title = e.title,
        type = e.type,
        amountCents = e.amountCents,
        categoryKey = e.categoryKey,
        accountId = e.accountId,
        frequency = e.frequency,
        nextDueMillis = e.nextDueMillis,
        active = e.active,
        unused = e.unused,
        deleted = e.deleted,
        deletedAtMillis = e.deletedAtMillis
    )

    // ── Custom categories ──────────────────────────────────────────────────────

    fun categoryToEntity(c: CustomCategory, userId: String): CustomCategoryEntity = CustomCategoryEntity(
        id = c.id,
        userId = userId,
        name = c.name,
        type = c.type,
        colorHex = c.colorHex,
        iconKey = c.iconKey,
        subcategories = encodeStringList(c.subcategories),
        deleted = c.deleted,
        deletedAtMillis = c.deletedAtMillis
    )

    fun entityToCategory(e: CustomCategoryEntity): CustomCategory = CustomCategory(
        id = e.id,
        name = e.name,
        type = e.type,
        colorHex = e.colorHex,
        iconKey = e.iconKey,
        subcategories = decodeStringList(e.subcategories),
        deleted = e.deleted,
        deletedAtMillis = e.deletedAtMillis
    )

    // ── Profile ────────────────────────────────────────────────────────────────

    fun profileToEntity(p: UserProfile, userId: String): UserProfileEntity = UserProfileEntity(
        userId = userId,
        displayName = p.displayName,
        email = p.email,
        currencyCode = p.currencyCode,
        currencySymbol = p.currencySymbol,
        monthlyBudgetGoalCents = p.monthlyBudgetGoalCents,
        themeMode = p.themeMode,
        hideBalances = p.hideBalances,
        dateFormat = p.dateFormat,
        firstDayOfWeek = p.firstDayOfWeek,
        savingsGoalPct = p.savingsGoalPct,
        onboardingDone = p.onboardingDone,
        secureScreenEnabled = p.secureScreenEnabled
    )

    fun entityToProfile(e: UserProfileEntity): UserProfile = UserProfile(
        id = e.userId,
        displayName = e.displayName,
        email = e.email,
        currencyCode = e.currencyCode,
        currencySymbol = e.currencySymbol,
        monthlyBudgetGoalCents = e.monthlyBudgetGoalCents,
        themeMode = e.themeMode,
        hideBalances = e.hideBalances,
        dateFormat = e.dateFormat,
        firstDayOfWeek = e.firstDayOfWeek,
        savingsGoalPct = e.savingsGoalPct,
        onboardingDone = e.onboardingDone,
        secureScreenEnabled = e.secureScreenEnabled
    )
}
