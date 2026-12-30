package com.example.data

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
        fun fromRaw(raw: String): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class AccountType(val label: String, val defaultIconKey: String, val defaultColorHex: String) {
    CASH("Efectivo", "wallet", "#148259"),
    CHECKING("Cuenta bancaria", "bank", "#0B422D"),
    SAVINGS("Ahorros", "savings", "#2B6CB0"),
    CREDIT_CARD("Tarjeta de crédito", "credit_card", "#B3852E"),
    INVESTMENT("Inversión", "graph", "#7B4B94");

    companion object {
        fun fromRaw(raw: String): AccountType =
            entries.firstOrNull { it.name == raw } ?: CHECKING
    }
}

enum class TransactionType(val label: String) {
    EXPENSE("Gasto"),
    INCOME("Ingreso"),
    TRANSFER("Transferencia");

    companion object {
        fun fromRaw(raw: String): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class DebtDirection(val label: String) {
    OWED_BY_ME("Debo"),
    OWED_TO_ME("Me deben");

    companion object {
        fun fromRaw(raw: String): DebtDirection =
            entries.firstOrNull { it.name == raw } ?: OWED_BY_ME
    }
}

enum class RecurrenceFrequency(val label: String) {
    WEEKLY("Semanal"),
    BIWEEKLY("Quincenal"),
    MONTHLY("Mensual"),
    YEARLY("Anual");

    companion object {
        fun fromRaw(raw: String): RecurrenceFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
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
    val forIncome: Boolean = false
)

object CategoryCatalog {
    val expenseCategories = listOf(
        FinanceCategory("FOOD", "Alimentación", Icons.Rounded.Restaurant, Color(0xFFD97706)),
        FinanceCategory("GROCERIES", "Supermercado", Icons.Rounded.ShoppingCart, Color(0xFF0E7490)),
        FinanceCategory("HOUSING", "Vivienda", Icons.Rounded.Home, Color(0xFF0B422D)),
        FinanceCategory("BILLS", "Servicios", Icons.Rounded.ReceiptLong, Color(0xFF4A6FA5)),
        FinanceCategory("TRANSPORT", "Transporte", Icons.Rounded.DirectionsCar, Color(0xFF2B6CB0)),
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

    fun find(key: String): FinanceCategory = byKey[key] ?: expenseCategories.last()

    fun forType(type: TransactionType): List<FinanceCategory> = when (type) {
        TransactionType.EXPENSE -> expenseCategories
        TransactionType.INCOME -> incomeCategories
        TransactionType.TRANSFER -> listOf(transferCategory)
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
    val colorHex: String = "#148259",
    val iconKey: String = "shield",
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
    val minimumPaymentCents: Long = 0L,
    val dueDayOfMonth: Long = 1L,
    val counterparty: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val debtDirection: DebtDirection get() = DebtDirection.fromRaw(direction)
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType get() = TransactionType.fromRaw(type)
    val recurrenceFrequency: RecurrenceFrequency get() = RecurrenceFrequency.fromRaw(frequency)
}
