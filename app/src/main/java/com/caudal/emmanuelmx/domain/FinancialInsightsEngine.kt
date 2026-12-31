package com.caudal.emmanuelmx.domain

import com.caudal.emmanuelmx.data.Account
import com.caudal.emmanuelmx.data.AccountType
import com.caudal.emmanuelmx.data.Budget
import com.caudal.emmanuelmx.data.CustomCategory
import com.caudal.emmanuelmx.data.FormatUtils
import com.caudal.emmanuelmx.data.RecurrenceFrequency
import com.caudal.emmanuelmx.data.RecurringBill
import com.caudal.emmanuelmx.data.SavingsGoal
import com.caudal.emmanuelmx.data.TransactionRecord
import com.caudal.emmanuelmx.data.TransactionType
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

enum class InsightSeverity(val weight: Int) {
    ALERT(100),
    WARNING(80),
    POSITIVE(60),
    INFO(40)
}

enum class InsightKind {
    BUDGET_PACE,
    CREDIT_UTILIZATION,
    CARD_PAYMENT_DUE,
    CASHFLOW_RISK,
    SPENDING_TREND,
    SUBSCRIPTION_AUDIT,
    SAVINGS_PACE,
    GOAL_PROGRESS
}

data class FinancialInsight(
    val id: String,
    val kind: InsightKind,
    val severity: InsightSeverity,
    val title: String,
    val message: String,
    val metricLabel: String? = null,
    val relatedCategoryKey: String? = null
)

/**
 * Pure-JVM smart financial insights engine (EPIC-002 Task 2.10).
 * Analyses spending velocity, budget burn rate, credit card utilization, recurring waste,
 * savings pace, goal milestones, and projected negative cashflow days without Android SDK dependencies.
 */
object FinancialInsightsEngine {

    fun generate(
        accounts: List<Account>,
        transactions: List<TransactionRecord>,
        budgets: List<Budget>,
        goals: List<SavingsGoal>,
        recurringBills: List<RecurringBill>,
        selectedMonthKey: String,
        currencySymbol: String,
        savingsGoalPct: Long = 20L,
        hideBalances: Boolean = false,
        categoryLabelProvider: (String) -> String = { it },
        liquidBalanceCents: Long? = null,
        languageTag: String = "es",
        nowMillis: Long = System.currentTimeMillis()
    ): List<FinancialInsight> {
        val lang = normalizeLang(languageTag)
        val activeTx = transactions.filter { !it.deleted }
        val activeAccounts = accounts.filter { !it.archived && !it.deleted }
        val activeBudgets = budgets.filter { !it.deleted && it.monthKey == selectedMonthKey }
        val activeGoals = goals.filter { !it.deleted }
        val activeBills = recurringBills.filter { !it.deleted }
        val prevMonthKey = FormatUtils.shiftMonthKey(selectedMonthKey, -1)

        val monthTx = activeTx.filter { FormatUtils.monthKeyFromMillis(it.dateMillis) == selectedMonthKey }
        val monthIncome = monthTx.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountCents }
        val monthExpense = monthTx.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountCents }

        val insights = mutableListOf<FinancialInsight>()

        // 1. Budget pace & threshold alerts
        val monthSpentByCat = monthTx
            .filter { it.transactionType == TransactionType.EXPENSE }
            .groupBy { it.categoryKey }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        val prevSpentByCat = activeTx
            .filter { it.transactionType == TransactionType.EXPENSE && FormatUtils.monthKeyFromMillis(it.dateMillis) == prevMonthKey }
            .groupBy { it.categoryKey }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        val worstBudget = activeBudgets.mapNotNull { budget ->
            val prevBudget = budgets.firstOrNull { !it.deleted && it.monthKey == prevMonthKey && it.categoryKey == budget.categoryKey }
            val effectiveLimit = FinanceCalculations.computeEffectiveBudgetLimit(
                budget = budget,
                previousMonthBudget = prevBudget,
                previousMonthSpentCents = prevSpentByCat[budget.categoryKey] ?: 0L
            )
            if (effectiveLimit <= 0L) null
            else {
                val spent = monthSpentByCat[budget.categoryKey] ?: 0L
                val pct = ((spent.toDouble() / effectiveLimit.toDouble()) * 100.0).roundToInt()
                Triple(budget, effectiveLimit, spent to pct)
            }
        }.maxByOrNull { it.third.second }

        if (worstBudget != null && worstBudget.third.second >= 80) {
            val (budget, limit, pair) = worstBudget
            val (spent, pct) = pair
            val catLabel = categoryLabelProvider(budget.categoryKey)
            val exceeded = spent > limit
            val formattedSpent = FormatUtils.formatMoney(spent, currencySymbol, hideBalances, decimals = 0)
            val formattedLimit = FormatUtils.formatMoney(limit, currencySymbol, hideBalances, decimals = 0)
            insights += FinancialInsight(
                id = "budget_${budget.categoryKey}",
                kind = InsightKind.BUDGET_PACE,
                severity = if (exceeded) InsightSeverity.ALERT else InsightSeverity.WARNING,
                title = when (lang) {
                    "en" -> if (exceeded) "Budget exceeded: $catLabel" else "Budget near limit: $catLabel"
                    "pt" -> if (exceeded) "Orçamento excedido: $catLabel" else "Orçamento quase no limite: $catLabel"
                    else -> if (exceeded) "Presupuesto excedido: $catLabel" else "Presupuesto cerca del límite: $catLabel"
                },
                message = when (lang) {
                    "en" -> "You've used $pct% ($formattedSpent of $formattedLimit) this month."
                    "pt" -> "Você já usou $pct% ($formattedSpent de $formattedLimit) neste mês."
                    else -> "Llevas $pct% usado ($formattedSpent de $formattedLimit) este mes."
                },
                metricLabel = "$pct%",
                relatedCategoryKey = budget.categoryKey
            )
        }

        // 2. Credit card utilization (>= 70%) & upcoming due day (0..4 days)
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayDay = calNow.get(Calendar.DAY_OF_MONTH)
        val daysInCurMonth = calNow.getActualMaximum(Calendar.DAY_OF_MONTH)

        activeAccounts.filter { it.accountType == AccountType.CREDIT_CARD }.forEach { card ->
            val limit = card.creditLimitCents
            if (limit != null && limit > 0L && card.balanceCents < 0L) {
                val used = abs(card.balanceCents)
                val utilPct = ((used.toDouble() / limit.toDouble()) * 100.0).roundToInt()
                if (utilPct >= 70) {
                    insights += FinancialInsight(
                        id = "card_util_${card.id}",
                        kind = InsightKind.CREDIT_UTILIZATION,
                        severity = if (utilPct >= 90) InsightSeverity.ALERT else InsightSeverity.WARNING,
                        title = when (lang) {
                            "en" -> "High credit utilization: ${card.name}"
                            "pt" -> "Uso elevado do cartão: ${card.name}"
                            else -> "Uso alto de crédito: ${card.name}"
                        },
                        message = when (lang) {
                            "en" -> "Using $utilPct% of your credit limit. Keeping utilization below 30% protects your score."
                            "pt" -> "Você está usando $utilPct% do limite. Manter abaixo de 30% ajuda sua saúde financeira."
                            else -> "Usas $utilPct% de tu línea disponible. Mantenerlo bajo 30% cuida tu historial."
                        },
                        metricLabel = "$utilPct%"
                    )
                }
            }
            val due = card.paymentDueDay?.toInt()
            if (due != null) {
                // Clamp to the actual month length: a due-day of 31 never exists in
                // a 30-day month (and silently pointed at a phantom date before).
                val effectiveDue = due.coerceAtMost(daysInCurMonth)
                val diff = if (effectiveDue >= todayDay) effectiveDue - todayDay else (daysInCurMonth - todayDay) + effectiveDue
                if (diff in 0..4) {
                    insights += FinancialInsight(
                        id = "card_due_${card.id}",
                        kind = InsightKind.CARD_PAYMENT_DUE,
                        severity = if (diff <= 1) InsightSeverity.ALERT else InsightSeverity.WARNING,
                        title = when (lang) {
                            "en" -> "Card payment due soon: ${card.name}"
                            "pt" -> "Fatura próxima do vencimento: ${card.name}"
                            else -> "Pago próximo de tarjeta: ${card.name}"
                        },
                        message = when (lang) {
                            "en" -> if (diff == 0) "Payment due today (day $due)." else "Payment due in $diff day(s) (day $due)."
                            "pt" -> if (diff == 0) "Vence hoje (dia $due)." else "Vence em $diff dia(s) (dia $due)."
                            else -> if (diff == 0) "Tu fecha de pago es hoy (día $due)." else "Vence en $diff día(s) (día $due)."
                        },
                        metricLabel = "${due}"
                    )
                }
            }
        }

        // 3. Projected cash-flow negative days warning
        val baseLiquidity = liquidBalanceCents ?: activeAccounts
            .filter { it.accountType == AccountType.CASH || it.accountType == AccountType.CHECKING || it.accountType == AccountType.SAVINGS }
            .sumOf { it.balanceCents }
        if (activeBills.any { it.active }) {
            val projections = FinanceCalculations.computeMonthCashFlowProjections(
                monthKey = selectedMonthKey,
                currentLiquidityCents = baseLiquidity,
                transactions = activeTx,
                recurringBills = activeBills,
                todayMillis = nowMillis
            )
            val riskDays = projections.values.filter { !it.isPositive }
            if (riskDays.isNotEmpty()) {
                val firstRiskDay = riskDays.minByOrNull { it.dayOfMonth }?.dayOfMonth ?: 1
                insights += FinancialInsight(
                    id = "cashflow_risk_$selectedMonthKey",
                    kind = InsightKind.CASHFLOW_RISK,
                    severity = InsightSeverity.ALERT,
                    title = when (lang) {
                        "en" -> "Projected cash-flow shortfall"
                        "pt" -> "Risco de saldo negativo projetado"
                        else -> "Riesgo en tu flujo de efectivo"
                    },
                    message = when (lang) {
                        "en" -> "${riskDays.size} day(s) project negative liquidity starting day $firstRiskDay based on scheduled bills."
                        "pt" -> "${riskDays.size} dia(s) projetam saldo negativo a partir do dia $firstRiskDay pelas contas programadas."
                        else -> "Hay ${riskDays.size} día(s) con liquidez proyectada negativa desde el día $firstRiskDay por pagos programados."
                    },
                    metricLabel = "${riskDays.size}d"
                )
            }
        }

        // 4. Month-over-month category trend
        if (monthExpense > 0L) {
            val topEntry = monthSpentByCat.maxByOrNull { it.value }
            if (topEntry != null) {
                val catKey = topEntry.key
                val curSpent = topEntry.value
                val prevSpent = prevSpentByCat[catKey] ?: 0L
                val catLabel = categoryLabelProvider(catKey)
                val sharePct = ((curSpent.toDouble() / monthExpense.toDouble()) * 100.0).roundToInt()

                if (prevSpent > 0L) {
                    val pctDiff = (((curSpent - prevSpent).toDouble() / prevSpent.toDouble()) * 100.0).roundToInt()
                    if (abs(pctDiff) >= 8) {
                        val higher = pctDiff > 0
                        insights += FinancialInsight(
                            id = "trend_$catKey",
                            kind = InsightKind.SPENDING_TREND,
                            severity = if (higher) InsightSeverity.WARNING else InsightSeverity.POSITIVE,
                            title = when (lang) {
                                "en" -> if (higher) "Spending spike in $catLabel" else "Lower spending in $catLabel"
                                "pt" -> if (higher) "Alta de gastos em $catLabel" else "Economia em $catLabel"
                                else -> if (higher) "Alza en $catLabel" else "Ahorro en $catLabel"
                            },
                            message = when (lang) {
                                "en" -> "You spent ${abs(pctDiff)}% ${if (higher) "more" else "less"} on $catLabel vs last month."
                                "pt" -> "Você gastou ${abs(pctDiff)}% ${if (higher) "a mais" else "a menos"} em $catLabel comparado ao mês anterior."
                                else -> "Has gastado un ${abs(pctDiff)}% ${if (higher) "más" else "menos"} en $catLabel comparado con el mes anterior."
                            },
                            metricLabel = "${if (higher) "+" else "-"}${abs(pctDiff)}%",
                            relatedCategoryKey = catKey
                        )
                    }
                } else {
                    insights += FinancialInsight(
                        id = "top_cat_$catKey",
                        kind = InsightKind.SPENDING_TREND,
                        severity = InsightSeverity.INFO,
                        title = when (lang) {
                            "en" -> "Top category: $catLabel"
                            "pt" -> "Maior categoria: $catLabel"
                            else -> "Mayor categoría: $catLabel"
                        },
                        message = when (lang) {
                            "en" -> "$catLabel represents $sharePct% of your expenses this month."
                            "pt" -> "$catLabel representa $sharePct% dos seus gastos neste mês."
                            else -> "Tu mayor gasto este mes es $catLabel ($sharePct% del total)."
                        },
                        metricLabel = "$sharePct%",
                        relatedCategoryKey = catKey
                    )
                }
            }
        }

        // 5. Subscription audit & recurring overhead
        val unusedBills = activeBills.filter { it.unused }
        if (unusedBills.isNotEmpty()) {
            val monthlyWaste = unusedBills.sumOf { monthlyEquivalentCents(it) }
            val annualWaste = monthlyWaste * 12L
            val annualText = FormatUtils.formatMoney(annualWaste, currencySymbol, hideBalances, decimals = 0)
            insights += FinancialInsight(
                id = "unused_subs",
                kind = InsightKind.SUBSCRIPTION_AUDIT,
                severity = InsightSeverity.WARNING,
                title = when (lang) {
                    "en" -> "${unusedBills.size} unused subscription(s)"
                    "pt" -> "${unusedBills.size} assinatura(s) sem uso"
                    else -> "${unusedBills.size} suscripción(es) sin usar"
                },
                message = when (lang) {
                    "en" -> "Canceling them could save up to $annualText per year."
                    "pt" -> "Cancelá-las pode economizar até $annualText por ano."
                    else -> "Cancelarlas podría ahorrarte hasta $annualText al año."
                },
                metricLabel = annualText
            )
        } else {
            val monthlySubs = activeBills
                .filter { it.active && it.transactionType == TransactionType.EXPENSE }
                .sumOf { monthlyEquivalentCents(it) }
            if (monthlySubs > 0L) {
                val subsText = FormatUtils.formatMoney(monthlySubs, currencySymbol, hideBalances, decimals = 0)
                insights += FinancialInsight(
                    id = "recurring_load",
                    kind = InsightKind.SUBSCRIPTION_AUDIT,
                    severity = InsightSeverity.INFO,
                    title = when (lang) {
                        "en" -> "Monthly recurring commitments"
                        "pt" -> "Compromissos mensais recorrentes"
                        else -> "Compromisos fijos mensuales"
                    },
                    message = when (lang) {
                        "en" -> "Your active recurring expenses total $subsText per month."
                        "pt" -> "Suas despesas recorrentes ativas somam $subsText por mês."
                        else -> "Tus pagos recurrentes estimados suman $subsText al mes."
                    },
                    metricLabel = subsText
                )
            }
        }

        // 6. Savings rate vs configured goal
        if (monthIncome > 0L) {
            val rate = FinanceCalculations.computeSavingsRatePct(monthIncome, monthExpense)
            val target = savingsGoalPct.toInt()
            val onTrack = rate >= target
            insights += FinancialInsight(
                id = "savings_rate",
                kind = InsightKind.SAVINGS_PACE,
                severity = if (onTrack) InsightSeverity.POSITIVE else InsightSeverity.INFO,
                title = when (lang) {
                    "en" -> if (onTrack) "Savings goal on track" else "Savings rate below target"
                    "pt" -> if (onTrack) "Meta de economia no caminho" else "Taxa de economia abaixo da meta"
                    else -> if (onTrack) "¡Meta de ahorro en camino!" else "Ritmo de ahorro por debajo de tu meta"
                },
                message = when (lang) {
                    "en" -> if (onTrack) "Great job! Your $rate% savings rate beats your $target% target." else "Current savings rate is $rate% (target: $target%)."
                    "pt" -> if (onTrack) "Muito bem! Sua taxa de $rate% supera a meta de $target%." else "Sua taxa atual é $rate% (meta configurada: $target%)."
                    else -> if (onTrack) "¡Vas por buen camino! Tu tasa de ahorro ($rate%) cumple tu meta del $target%." else "Tu tasa de ahorro actual es $rate% (meta configurada: $target%)."
                },
                metricLabel = "$rate%"
            )
        }

        // 7. Savings goal nearing completion (>= 75% and < 100%)
        val nearGoal = activeGoals
            .filter { it.targetAmountCents > 0L && it.currentAmountCents < it.targetAmountCents }
            .map { g -> g to ((g.currentAmountCents.toDouble() / g.targetAmountCents.toDouble()) * 100.0).roundToInt() }
            .filter { it.second >= 75 }
            .maxByOrNull { it.second }

        if (nearGoal != null) {
            val (goal, pct) = nearGoal
            val remainingText = FormatUtils.formatMoney(
                (goal.targetAmountCents - goal.currentAmountCents).coerceAtLeast(0L),
                currencySymbol,
                hideBalances,
                decimals = 0
            )
            insights += FinancialInsight(
                id = "goal_near_${goal.id}",
                kind = InsightKind.GOAL_PROGRESS,
                severity = InsightSeverity.POSITIVE,
                title = when (lang) {
                    "en" -> "Goal almost complete: ${goal.name}"
                    "pt" -> "Meta quase concluída: ${goal.name}"
                    else -> "Meta casi lista: ${goal.name}"
                },
                message = when (lang) {
                    "en" -> "You're at $pct%! Only $remainingText left to reach your target."
                    "pt" -> "Você está em $pct%! Faltam apenas $remainingText para concluir."
                    else -> "Llevas $pct% completado. Solo faltan $remainingText para lograrlo."
                },
                metricLabel = "$pct%"
            )
        }

        return insights.sortedByDescending { it.severity.weight }
    }

    private fun monthlyEquivalentCents(bill: RecurringBill): Long = when (bill.recurrenceFrequency) {
        // 52 weeks / 12 months ≈ 4.333: using exactly 4 overstates monthly cost by
        // ~8%, which flows into the "annual waste" recommendation. Round to cents.
        RecurrenceFrequency.WEEKLY -> Math.round(bill.amountCents * (52.0 / 12.0)).toLong()
        RecurrenceFrequency.BIWEEKLY -> Math.round(bill.amountCents * (26.0 / 12.0)).toLong()
        RecurrenceFrequency.MONTHLY -> bill.amountCents
        RecurrenceFrequency.YEARLY -> Math.round(bill.amountCents / 12.0).toLong()
    }

    fun normalizeLang(tag: String): String = when {
        tag.startsWith("en", ignoreCase = true) -> "en"
        tag.startsWith("pt", ignoreCase = true) -> "pt"
        else -> "es"
    }
}
