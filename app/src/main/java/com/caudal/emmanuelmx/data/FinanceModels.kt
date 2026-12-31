package com.caudal.emmanuelmx.data

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.roundToLong

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Oscuro");

    companion object {
        fun fromRaw(raw: String): ThemeMode = entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class DateFormatPref(val label: String, val pattern: String) {
    DMY("DD/MM/YYYY", "dd/MM/yyyy"),
    MDY("MM/DD/YYYY", "MM/dd/yyyy");

    companion object {
        fun fromRaw(raw: String): DateFormatPref = entries.firstOrNull { it.name == raw } ?: DMY
    }
}

enum class FirstDayPref(val label: String) {
    MONDAY("Lunes"),
    SUNDAY("Domingo");

    companion object {
        fun fromRaw(raw: String): FirstDayPref = entries.firstOrNull { it.name == raw } ?: MONDAY
    }
}

enum class AccountType(val label: String, val defaultIconKey: String, val defaultColorHex: String) {
    CASH("Efectivo", "wallet", "#148259"),
    CHECKING("Cuenta bancaria", "bank", "#0B422D"),
    SAVINGS("Ahorros", "savings", "#2B6CB0"),
    CREDIT_CARD("Tarjeta de crédito", "credit_card", "#B3852E"),
    INVESTMENT("Inversión", "graph", "#7B4B94");

    companion object {
        fun fromRaw(raw: String): AccountType = entries.firstOrNull { it.name == raw } ?: CHECKING
    }
}

enum class TransactionType(val label: String) {
    EXPENSE("Gasto"),
    INCOME("Ingreso"),
    TRANSFER("Transferencia");

    companion object {
        fun fromRaw(raw: String): TransactionType = entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class DebtDirection(val label: String) {
    OWED_BY_ME("Debo"),
    OWED_TO_ME("Me deben");

    companion object {
        fun fromRaw(raw: String): DebtDirection = entries.firstOrNull { it.name == raw } ?: OWED_BY_ME
    }
}

enum class InterestType(val label: String) {
    FIXED("Fijo"),
    VARIABLE("Variable");

    companion object {
        fun fromRaw(raw: String): InterestType = entries.firstOrNull { it.name == raw } ?: FIXED
    }
}

enum class DebtPayoffStrategy(val label: String, val hint: String) {
    SNOWBALL("Bola de nieve", "Liquida primero el saldo más pequeño"),
    AVALANCHE("Avalancha", "Ataca primero la tasa de interés más alta")
}

enum class RecurrenceFrequency(val label: String) {
    WEEKLY("Semanal"),
    BIWEEKLY("Quincenal"),
    MONTHLY("Mensual"),
    YEARLY("Anual");

    companion object {
        fun fromRaw(raw: String): RecurrenceFrequency = entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

data class CurrencyOption(
    val code: String,
    val symbol: String,
    val label: String
)

val SupportedCurrencies = listOf(
    CurrencyOption("USD", "$", "Dólar estadounidense (USD)"),
    CurrencyOption("EUR", "€", "Euro (EUR)"),
    CurrencyOption("MXN", "$", "Peso mexicano (MXN)"),
    CurrencyOption("COP", "$", "Peso colombiano (COP)"),
    CurrencyOption("ARS", "$", "Peso argentino (ARS)"),
    CurrencyOption("CLP", "$", "Peso chileno (CLP)"),
    CurrencyOption("PEN", "S/", "Sol peruano (PEN)"),
    CurrencyOption("GTQ", "Q", "Quetzal guatemalteco (GTQ)"),
    CurrencyOption("DOP", "RD$", "Peso dominicano (DOP)"),
    CurrencyOption("CRC", "₡", "Colón costarricense (CRC)"),
    CurrencyOption("UYU", "\$U", "Peso uruguayo (UYU)"),
    CurrencyOption("BOB", "Bs", "Boliviano (BOB)"),
    CurrencyOption("PYG", "₲", "Guaraní paraguayo (PYG)")
)

data class FinanceCategory(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val forIncome: Boolean = false,
    val isCustom: Boolean = false,
    val subcategories: List<String> = emptyList()
)

object CategoryCatalog {
    val expenseCategories = listOf(
        FinanceCategory("FOOD", "Alimentación", Icons.Rounded.Restaurant, Color(0xFFD97706), subcategories = listOf("Restaurantes", "Delivery", "Snacks")),
        FinanceCategory("GROCERIES", "Supermercado", Icons.Rounded.ShoppingCart, Color(0xFF0E7490)),
        FinanceCategory("HOUSING", "Vivienda", Icons.Rounded.Home, Color(0xFF0B422D)),
        FinanceCategory("BILLS", "Servicios", Icons.Rounded.ReceiptLong, Color(0xFF4A6FA5), subcategories = listOf("Luz", "Agua", "Gas", "Internet")),
        FinanceCategory("TRANSPORT", "Transporte", Icons.Rounded.DirectionsCar, Color(0xFF2B6CB0), subcategories = listOf("Gasolina", "Público", "App")),
        FinanceCategory("HEALTH", "Salud", Icons.Rounded.LocalHospital, Color(0xFFBC3C32)),
        FinanceCategory("SUBSCRIPTIONS", "Suscripciones", Icons.Rounded.Subscriptions, Color(0xFF7B4B94)),
        FinanceCategory("LEISURE", "Ocio", Icons.Rounded.Movie, Color(0xFFA44A68)),
        FinanceCategory("COFFEE", "Café y salidas", Icons.Rounded.LocalCafe, Color(0xFF8C5A3C)),
        FinanceCategory("SHOPPING", "Compras", Icons.Rounded.ShoppingBag, Color(0xFFB3852E)),
        FinanceCategory("CLOTHING", "Ropa", Icons.Rounded.Checkroom, Color(0xFF64748B)),
        FinanceCategory("TECH", "Tecnología", Icons.Rounded.Smartphone, Color(0xFF1D4ED8)),
        FinanceCategory("EDUCATION", "Educación", Icons.Rounded.School, Color(0xFF0F766E)),
        FinanceCategory("TRAVEL", "Viajes", Icons.Rounded.Flight, Color(0xFF0284C7)),
        FinanceCategory("SPORTS", "Deporte", Icons.Rounded.SportsSoccer, Color(0xFF15803D)),
        FinanceCategory("FAMILY", "Familia", Icons.Rounded.ChildCare, Color(0xFFC2410C)),
        FinanceCategory("PETS", "Mascotas", Icons.Rounded.Pets, Color(0xFF9A3412)),
        FinanceCategory("DEBT", "Pago de deuda", Icons.Rounded.CreditCard, Color(0xFF991B1B)),
        FinanceCategory("OTHER_EXPENSE", "Otros", Icons.Rounded.MoreHoriz, Color(0xFF5C7C6B))
    )

    val incomeCategories = listOf(
        FinanceCategory("SALARY", "Salario", Icons.Rounded.Work, Color(0xFF0E6B49), forIncome = true),
        FinanceCategory("FREELANCE", "Freelance", Icons.Rounded.Laptop, Color(0xFF1D8A99), forIncome = true),
        FinanceCategory("BUSINESS", "Negocio", Icons.Rounded.Storefront, Color(0xFF0B422D), forIncome = true),
        FinanceCategory("INVESTMENT_INC", "Inversiones", Icons.Rounded.TrendingUp, Color(0xFFB3852E), forIncome = true),
        FinanceCategory("GIFT", "Regalo", Icons.Rounded.CardGiftcard, Color(0xFFA44A68), forIncome = true),
        FinanceCategory("REFUND", "Reembolso", Icons.Rounded.Payments, Color(0xFF2B6CB0), forIncome = true),
        FinanceCategory("OTHER_INCOME", "Otros ingresos", Icons.Rounded.AttachMoney, Color(0xFF5C7C6B), forIncome = true)
    )

    val transferCategory = FinanceCategory(
        "TRANSFER",
        "Transferencia",
        Icons.Rounded.SwapHoriz,
        Color(0xFF2B5B84)
    )

    private val byKey: Map<String, FinanceCategory> =
        (expenseCategories + incomeCategories + transferCategory).associateBy { it.key }

    fun find(key: String, customCategories: List<CustomCategory> = emptyList()): FinanceCategory {
        byKey[key]?.let { return it }
        val custom = customCategories.firstOrNull { "custom_${it.id}" == key || it.id == key }
        if (custom != null) return custom.toFinanceCategory()
        return expenseCategories.last()
    }

    fun forType(
        type: TransactionType,
        customCategories: List<CustomCategory> = emptyList()
    ): List<FinanceCategory> {
        val base = when (type) {
            TransactionType.EXPENSE -> expenseCategories
            TransactionType.INCOME -> incomeCategories
            TransactionType.TRANSFER -> return listOf(transferCategory)
        }
        val custom = customCategories
            .filter { it.type == type.name }
            .map { it.toFinanceCategory() }
        return base + custom
    }

    fun accountIcon(iconKey: String): ImageVector = when (iconKey) {
        "wallet" -> Icons.Rounded.AccountBalanceWallet
        "bank" -> Icons.Rounded.AccountBalance
        "savings" -> Icons.Rounded.Savings
        "credit_card" -> Icons.Rounded.CreditCard
        "graph" -> Icons.Rounded.AutoGraph
        "shield" -> Icons.Rounded.Security
        "flight" -> Icons.Rounded.Flight
        "home" -> Icons.Rounded.Home
        "car" -> Icons.Rounded.DirectionsCar
        "school" -> Icons.Rounded.School
        "laptop" -> Icons.Rounded.Laptop
        "coffee" -> Icons.Rounded.LocalCafe
        "food" -> Icons.Rounded.Restaurant
        "shopping" -> Icons.Rounded.ShoppingBag
        "health" -> Icons.Rounded.LocalHospital
        "star" -> Icons.Rounded.Star
        "pets" -> Icons.Rounded.Pets
        else -> Icons.Rounded.AccountBalanceWallet
    }

    val goalIcons = listOf(
        "shield" to "Emergencia",
        "flight" to "Viaje",
        "home" to "Hogar",
        "car" to "Vehículo",
        "school" to "Estudios",
        "laptop" to "Equipo",
        "savings" to "Ahorro",
        "graph" to "Inversión"
    )

    val customCategoryIcons = listOf(
        "star" to "Destacado",
        "coffee" to "Café",
        "food" to "Comida",
        "shopping" to "Compras",
        "health" to "Salud",
        "home" to "Hogar",
        "car" to "Auto",
        "flight" to "Viaje",
        "pets" to "Mascotas",
        "laptop" to "Tech"
    )

    val investmentKinds = listOf("Acciones", "ETF / Fondos", "Bonos", "Bienes raíces", "Otro")

    val accentColorsHex = listOf(
        "#0B422D",
        "#148259",
        "#B3852E",
        "#2B6CB0",
        "#7B4B94",
        "#BC3C32",
        "#1D8A99",
        "#A44A68"
    )
}

object FinanceCalculations {
    fun computeNetWorth(
        accounts: List<Account>,
        debts: List<Debt>
    ): Triple<Long, Long, Long> {
        val activeIncluded = accounts.filter { !it.archived && !it.deleted && it.includedInNetWorth }
        val activeDebts = debts.filter { !it.deleted }
        val assets = activeIncluded.filter { it.balanceCents > 0L }.sumOf { it.balanceCents } +
            activeDebts.filter { it.debtDirection == DebtDirection.OWED_TO_ME }.sumOf { it.remainingAmountCents }
        val liabilities = activeIncluded.filter { it.balanceCents < 0L }.sumOf { -it.balanceCents } +
            activeDebts.filter { it.debtDirection == DebtDirection.OWED_BY_ME }.sumOf { it.remainingAmountCents }
        return Triple(assets, liabilities, assets - liabilities)
    }

    /**
     * Safe to Spend ("Saldo Seguro") formula:
     * currentBalance + scheduledRecurringIncome(<= endOfToday) - scheduledRecurringExpense(<= endOfToday) - unusedAllocatedBudget
     */
    fun calculateSafeToSpend(
        currentBalanceCents: Long,
        recurringBills: List<RecurringBill>,
        budgets: List<Budget>,
        transactions: List<TransactionRecord>,
        monthKey: String,
        asOfEndOfDayMillis: Long,
        accountId: String? = null
    ): Long {
        val scopedBills = recurringBills.filter { bill ->
            bill.active && !bill.deleted &&
                bill.nextDueMillis <= asOfEndOfDayMillis &&
                (accountId == null || bill.accountId == accountId)
        }
        val scheduledIncome = scopedBills
            .filter { it.transactionType == TransactionType.INCOME }
            .sumOf { it.amountCents }
        val scheduledExpense = scopedBills
            .filter { it.transactionType == TransactionType.EXPENSE }
            .sumOf { it.amountCents }

        val unusedAllocatedBudget = if (accountId == null) {
            val monthExpensesByCat = transactions
                .filter { !it.deleted && it.transactionType == TransactionType.EXPENSE && FormatUtils.monthKeyFromMillis(it.dateMillis) == monthKey }
                .groupBy { it.categoryKey }
                .mapValues { (_, list) -> list.sumOf { it.amountCents } }

            budgets
                .filter { !it.deleted && it.monthKey == monthKey }
                .sumOf { budget ->
                    val spent = monthExpensesByCat[budget.categoryKey] ?: 0L
                    (budget.monthlyLimitCents - spent).coerceAtLeast(0L)
                }
        } else {
            0L
        }

        return currentBalanceCents + scheduledIncome - scheduledExpense - unusedAllocatedBudget
    }

    fun monthlyInterestCents(remainingCents: Long, annualInterestRatePct: Double): Long {
        if (remainingCents <= 0L || annualInterestRatePct <= 0.0) return 0L
        val monthlyRate = (annualInterestRatePct / 100.0) / 12.0
        return (remainingCents.toDouble() * monthlyRate).roundToLong()
    }

    fun isPaymentCoveringMonthlyInterest(
        remainingCents: Long,
        monthlyPaymentCents: Long,
        annualInterestRatePct: Double
    ): Boolean {
        if (remainingCents <= 0L) return true
        if (monthlyPaymentCents <= 0L) return false
        val monthlyRate = (annualInterestRatePct / 100.0) / 12.0
        if (monthlyRate <= 0.0) return true
        return monthlyPaymentCents.toDouble() > remainingCents.toDouble() * monthlyRate
    }

    fun computeSavingsRatePct(incomeCents: Long, expenseCents: Long): Int {
        if (incomeCents <= 0L) return 0
        return (((incomeCents - expenseCents).toDouble() / incomeCents.toDouble()) * 100.0)
            .toInt()
            .coerceIn(-999, 100)
    }

    fun computeEffectiveBudgetLimit(
        budget: Budget,
        previousMonthBudget: Budget?,
        previousMonthSpentCents: Long
    ): Long {
        if (!budget.rollover || previousMonthBudget == null) return budget.monthlyLimitCents
        val unused = (previousMonthBudget.monthlyLimitCents - previousMonthSpentCents).coerceAtLeast(0L)
        return budget.monthlyLimitCents + unused
    }

    fun sortDebtsByStrategy(debts: List<Debt>, strategy: DebtPayoffStrategy): List<Debt> {
        val visible = debts.filter { !it.deleted }
        val active = visible.filter { it.remainingAmountCents > 0L }
        val settled = visible.filter { it.remainingAmountCents <= 0L }
        val sortedActive = when (strategy) {
            DebtPayoffStrategy.SNOWBALL -> active.sortedBy { it.remainingAmountCents }
            DebtPayoffStrategy.AVALANCHE -> active.sortedByDescending { it.interestRatePct }
        }
        return sortedActive + settled
    }

    fun estimatePayoffMonths(
        remainingCents: Long,
        monthlyPaymentCents: Long,
        annualInterestRatePct: Double
    ): Int? {
        if (remainingCents <= 0L) return 0
        if (monthlyPaymentCents <= 0L) return null
        val monthlyRate = (annualInterestRatePct / 100.0) / 12.0
        if (monthlyRate <= 0.0) {
            return ceil(remainingCents.toDouble() / monthlyPaymentCents.toDouble()).toInt()
        }
        var balance = remainingCents.toDouble()
        val payment = monthlyPaymentCents.toDouble()
        if (payment <= balance * monthlyRate) return null
        var months = 0
        while (balance > 0.0 && months < 600) {
            balance = balance * (1.0 + monthlyRate) - payment
            months++
        }
        return if (months >= 600) null else months
    }

    fun estimatePayoffDateMillis(
        remainingCents: Long,
        monthlyPaymentCents: Long,
        annualInterestRatePct: Double,
        fromMillis: Long = System.currentTimeMillis()
    ): Long? {
        val months = estimatePayoffMonths(remainingCents, monthlyPaymentCents, annualInterestRatePct) ?: return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = fromMillis
            add(Calendar.MONTH, months)
        }
        return cal.timeInMillis
    }

    fun expandRecurringOccurrencesInRange(
        bills: List<RecurringBill>,
        startMillis: Long,
        endMillis: Long
    ): List<Pair<Long, RecurringBill>> {
        val results = mutableListOf<Pair<Long, RecurringBill>>()
        bills.filter { it.active && !it.deleted && it.nextDueMillis > 0L }.forEach { bill ->
            var cursor = bill.nextDueMillis
            var guard = 0
            while (cursor <= endMillis && guard < 400) {
                if (cursor >= startMillis) {
                    results.add(cursor to bill)
                }
                val next = FormatUtils.nextRecurrenceMillis(cursor, bill.recurrenceFrequency)
                if (next <= cursor) break
                cursor = next
                guard++
            }
        }
        return results
    }

    fun computeMonthCashFlowProjections(
        monthKey: String,
        currentLiquidityCents: Long,
        transactions: List<TransactionRecord>,
        recurringBills: List<RecurringBill>,
        todayMillis: Long = System.currentTimeMillis()
    ): Map<Int, DayCashFlowProjection> {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return emptyMap()
        val monthZeroBased = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1

        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val daysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val endCal = (startCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, daysInMonth)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }

        val todayEnd = Calendar.getInstance().apply {
            timeInMillis = todayMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val realByDay = transactions
            .filter { !it.deleted && it.dateMillis in startCal.timeInMillis..endCal.timeInMillis }
            .groupBy { tx ->
                Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH)
            }

        val recByDay = expandRecurringOccurrencesInRange(recurringBills, startCal.timeInMillis, endCal.timeInMillis)
            .groupBy { (dueMillis, _) ->
                Calendar.getInstance().apply { timeInMillis = dueMillis }.get(Calendar.DAY_OF_MONTH)
            }
            .mapValues { (_, pairs) -> pairs.map { it.second } }

        val map = mutableMapOf<Int, DayCashFlowProjection>()
        var runningBalance = currentLiquidityCents

        for (day in 1..daysInMonth) {
            val dayStart = (startCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }.timeInMillis
            val real = realByDay[day].orEmpty()
            val scheduled = recByDay[day].orEmpty()

            val dayIncome = real.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents } +
                scheduled.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }
            val dayExpense = real.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents } +
                scheduled.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }

            if (dayStart > todayEnd) {
                val futureScheduledDelta = scheduled.sumOf {
                    if (it.transactionType == TransactionType.INCOME) it.amountCents else -it.amountCents
                }
                runningBalance += futureScheduledDelta
            }
            val netDelta = dayIncome - dayExpense
            map[day] = DayCashFlowProjection(
                dayOfMonth = day,
                dateMillis = dayStart,
                projectedBalanceCents = runningBalance,
                dayNetDeltaCents = netDelta,
                realTransactions = real,
                scheduledRecurring = scheduled
            )
        }
        return map
    }
}

data class DayCashFlowProjection(
    val dayOfMonth: Int,
    val dateMillis: Long,
    val projectedBalanceCents: Long,
    val dayNetDeltaCents: Long,
    val realTransactions: List<TransactionRecord>,
    val scheduledRecurring: List<RecurringBill>
) {
    val hasActivity: Boolean get() = realTransactions.isNotEmpty() || scheduledRecurring.isNotEmpty()
    val isPositive: Boolean get() = projectedBalanceCents >= 0L
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val email: String = "",
    val currencyCode: String = "USD",
    val currencySymbol: String = "$",
    val monthlyBudgetGoalCents: Long = 0L,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val hideBalances: Boolean = false,
    val dateFormat: String = DateFormatPref.DMY.name,
    val firstDayOfWeek: String = FirstDayPref.MONDAY.name,
    val savingsGoalPct: Long = 20L,
    val onboardingDone: Boolean = false,
    val secureScreenEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Account(
    @DocumentId val id: String = "",
    val name: String = "",
    val type: String = AccountType.CHECKING.name,
    val balanceCents: Long = 0L,
    val creditLimitCents: Long? = null,
    val colorHex: String = "#0B422D",
    val iconKey: String = "bank",
    val includedInNetWorth: Boolean = true,
    val archived: Boolean = false,
    val referenceNumber: String? = null,
    val statementDay: Long? = null,
    val paymentDueDay: Long? = null,
    val investmentKind: String? = null,
    val linkedGoalId: String? = null,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val accountType: AccountType get() = AccountType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountCents: Long = 0L,
    val categoryKey: String = "FOOD",
    val accountId: String = "",
    val toAccountId: String? = null,
    val note: String = "",
    val dateMillis: Long = 0L,
    val recurringId: String? = null,
    val feeCents: Long? = null,
    val subcategory: String? = null,
    val tags: List<String> = emptyList(),
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val clientRequestId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType get() = TransactionType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class Budget(
    @DocumentId val id: String = "",
    val categoryKey: String = "FOOD",
    val monthlyLimitCents: Long = 0L,
    val monthKey: String = "",
    val alertThresholdPct: Long = 80L,
    val rollover: Boolean = false,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val name: String = "",
    val targetAmountCents: Long = 0L,
    val currentAmountCents: Long = 0L,
    val targetDateMillis: Long? = null,
    val colorHex: String = "#10B981",
    val iconKey: String = "shield",
    val accountId: String? = null,
    val priority: Long = 3L,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Debt(
    @DocumentId val id: String = "",
    val name: String = "",
    val direction: String = DebtDirection.OWED_BY_ME.name,
    val totalAmountCents: Long = 0L,
    val remainingAmountCents: Long = 0L,
    val interestRatePct: Double = 0.0,
    val interestType: String = InterestType.FIXED.name,
    val minimumPaymentCents: Long = 0L,
    val dueDayOfMonth: Long = 1L,
    val counterparty: String = "",
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val debtDirection: DebtDirection get() = DebtDirection.fromRaw(direction)
    val interestTypeEnum: InterestType get() = InterestType.fromRaw(interestType)
}

@Keep
@IgnoreExtraProperties
data class RecurringBill(
    @DocumentId val id: String = "",
    val title: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amountCents: Long = 0L,
    val categoryKey: String = "BILLS",
    val accountId: String = "",
    val frequency: String = RecurrenceFrequency.MONTHLY.name,
    val nextDueMillis: Long = 0L,
    val active: Boolean = true,
    val unused: Boolean = false,
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType get() = TransactionType.fromRaw(type)
    val recurrenceFrequency: RecurrenceFrequency get() = RecurrenceFrequency.fromRaw(frequency)
}

@Keep
@IgnoreExtraProperties
data class CustomCategory(
    @DocumentId val id: String = "",
    val name: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val colorHex: String = "#0B422D",
    val iconKey: String = "star",
    val subcategories: List<String> = emptyList(),
    val deleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toFinanceCategory(): FinanceCategory = FinanceCategory(
        key = "custom_$id",
        label = name,
        icon = CategoryCatalog.accountIcon(iconKey),
        color = FormatUtils.parseHexColor(colorHex),
        forIncome = type == TransactionType.INCOME.name,
        isCustom = true,
        subcategories = subcategories
    )
}
