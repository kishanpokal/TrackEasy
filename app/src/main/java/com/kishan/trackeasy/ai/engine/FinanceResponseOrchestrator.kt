package com.kishan.trackeasy.ai.engine

import android.util.Log
import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.abs

class FinanceResponseOrchestrator(
    private val dataEngine: FinanceDataEngine,
    private val currencySymbol: String
) {
    companion object {
        private const val TAG = "Orchestrator"
    }

    // Intents that should NEVER go to LLM (transactional or static)
    private val llmSkipIntents = setOf(
        "ADD_EXPENSE",
        "ADD_INCOME",
        "DELETE_TRANSACTION",
        "GREETING",
        "HELP"
    )

    fun generateResponse(
        input: String,
        intent: String,
        entity: FinanceEntity,
        context: ConversationContext,
        llm: LlmInferenceEngine?
    ): Flow<AiMessage> = flow {
        val period = entity.period ?: "month"

        // ── Step 1: Fetch data based on intent ──────────────────────
        val dataPayload = try {
            when (intent) {
                "CHECK_BALANCE" -> dataEngine.getCurrentBalance().getOrDefault(0.0)
                "TODAY_SUMMARY", "WEEKLY_REPORT", "MONTHLY_REPORT", "YEARLY_REPORT",
                "LAST_MONTH_REPORT", "LAST_WEEK_REPORT" -> {
                    val p = when(intent) {
                        "TODAY_SUMMARY" -> "today"
                        "WEEKLY_REPORT" -> "this week"
                        "LAST_WEEK_REPORT" -> "last week"
                        "MONTHLY_REPORT" -> "this month"
                        "LAST_MONTH_REPORT" -> "last month"
                        else -> "this year"
                    }
                    val inc = dataEngine.getTotalIncome(p).getOrDefault(0.0)
                    val exp = dataEngine.getTotalExpense(p).getOrDefault(0.0)
                    mapOf("income" to inc, "expense" to exp, "resolvedPeriod" to p)
                }
                "CATEGORY_BREAKDOWN" -> dataEngine.getCategoryBreakdown("expense", entity.period ?: "all").getOrDefault(emptyMap())
                "TOP_EXPENSES" -> dataEngine.getTopTransactions("expense", entity.period ?: "all", 5).getOrDefault(emptyList())
                "INCOME_SUMMARY" -> dataEngine.getTotalIncome(period).getOrDefault(0.0)
                "SAVINGS_RATE" -> dataEngine.getSavingsRate(period).getOrDefault(0.0)
                "BUDGET_STATUS" -> dataEngine.getBudgetStatus().getOrDefault(emptyList())
                "FINANCIAL_HEALTH_SCORE" -> dataEngine.getFinancialHealthScore().getOrDefault(HealthScore(0, "D", 0, 0, 0, listOf("Not enough data")))
                "SPENDING_TREND" -> dataEngine.getSpendingTrend(entity.category, entity.period ?: "all").getOrDefault(TrendResult(emptyList(), "stable", 0.0))

                "BUDGET_ADVISOR" -> {
                    // Use mentioned amount if present, else fetch actual monthly income
                    entity.amount ?: dataEngine.getMonthlySalaryEstimate().getOrDefault(0.0)
                }

                "EXPENSE_FORECAST" -> {
                    val forecast = dataEngine.forecastNextMonth().getOrDefault(ForecastResult(0.0, 0.0, emptyList()))
                    val catBreakdown = dataEngine.getCategoryBreakdown("expense", "month").getOrDefault(emptyMap())
                    val projectedCats = catBreakdown.mapValues { (_, v) -> v * 1.05 }
                    mapOf("forecast" to forecast, "projectedCategories" to projectedCats)
                }

                "COMPARE_PERIODS" -> {
                    var p1 = entity.period ?: context.lastPeriod ?: "this month"
                    if (p1 == "last month") p1 = "this month"
                    if (p1 == "last week") p1 = "this week"
                    if (p1 == "yesterday") p1 = "today"
                    if (p1 == "last year") p1 = "this year"

                    val p2 = when(p1.lowercase()) {
                        "month", "this month" -> "last month"
                        "week", "this week" -> "last week"
                        "year", "this year" -> "last year"
                        "today" -> "yesterday"
                        else -> "last month"
                    }
                    val exp1 = dataEngine.getTotalExpense(p1).getOrDefault(0.0)
                    val exp2 = dataEngine.getTotalExpense(p2).getOrDefault(0.0)
                    val inc1 = dataEngine.getTotalIncome(p1).getOrDefault(0.0)
                    val inc2 = dataEngine.getTotalIncome(p2).getOrDefault(0.0)
                    val cats1 = dataEngine.getCategoryBreakdown("expense", p1).getOrDefault(emptyMap())
                    val cats2 = dataEngine.getCategoryBreakdown("expense", p2).getOrDefault(emptyMap())
                    val diff = abs(exp1 - exp2)
                    val pct = if (exp2 > 0) (diff / exp2) * 100 else 0.0
                    mapOf(
                        "comparison" to ComparisonResult(exp1, exp2, diff, pct, exp1 > exp2),
                        "p1Label" to p1, "p2Label" to p2,
                        "inc1" to inc1, "inc2" to inc2,
                        "cats1" to cats1, "cats2" to cats2
                    )
                }

                "FULL_AI_REPORT" -> {
                    val p = "this month"
                    val inc = dataEngine.getTotalIncome(p).getOrDefault(0.0)
                    val exp = dataEngine.getTotalExpense(p).getOrDefault(0.0)
                    val cats = dataEngine.getCategoryBreakdown("expense", p).getOrDefault(emptyMap())
                    val budgets = dataEngine.getBudgetStatus().getOrDefault(emptyList())
                    val topExp = dataEngine.getTopTransactions("expense", p, 5).getOrDefault(emptyList())
                    val trend = dataEngine.getSpendingTrend(null, p).getOrDefault(TrendResult(emptyList(), "stable", 0.0))
                    val health = dataEngine.getFinancialHealthScore().getOrDefault(HealthScore(0, "D", 0, 0, 0, emptyList()))
                    val rate = if (inc > 0) ((inc - exp) / inc * 100) else 0.0
                    mapOf(
                        "income" to inc, "expense" to exp, "categories" to cats,
                        "budgets" to budgets, "topExpenses" to topExp,
                        "trend" to trend, "health" to health, "savingsRate" to rate,
                        "resolvedPeriod" to p
                    )
                }

                else -> null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Data fetch failed for intent=$intent: ${e.message}")
            null
        }

        // ── Step 2: Update context for transactional intents ────────
        if (intent == "ADD_EXPENSE" || intent == "ADD_INCOME") {
            context.lastAmount = entity.amount
            context.conversationStreak++
        }

        // ── Step 3: Handle FULL_AI_REPORT specially (multi-emit) ────
        if (intent == "FULL_AI_REPORT" && dataPayload is Map<*, *>) {
            handleFullAiReport(dataPayload, llm, input)
            return@flow
        }

        // ── Step 4: Handle COMPARE_PERIODS with extra category charts ─
        if (intent == "COMPARE_PERIODS" && dataPayload is Map<*, *>) {
            handleEnhancedComparison(dataPayload, entity, context, llm, input)
            return@flow
        }

        // ── Step 5: Handle EXPENSE_FORECAST with projected categories ─
        if (intent == "EXPENSE_FORECAST" && dataPayload is Map<*, *>) {
            handleEnhancedForecast(dataPayload, entity, context, llm, input)
            return@flow
        }

        // ── Step 6: Build rule-based response ──────────────────────
        val finalMessage = AiResponseBuilder.buildResponse(
            intent = intent,
            entity = entity,
            data = dataPayload,
            currency = currencySymbol,
            context = context
        )

        // ── Step 7: LLM-First mode ─────────────────────────────────
        val shouldUseLlm = llm != null && llm.isReady() && intent !in llmSkipIntents
        Log.d(TAG, "LLM check: llm=${llm != null}, isReady=${llm?.isReady()}, intent=$intent, shouldUseLlm=$shouldUseLlm")

        if (shouldUseLlm && llm != null) {
            try {
                // Emit rule-based card first (except for INTENT_UNKNOWN)
                if (intent != FinanceNlpEngine.INTENT_UNKNOWN) {
                    emit(finalMessage)
                }

                // Fetch rich context for LLM
                val expTotal = dataEngine.getTotalExpense("this month").getOrDefault(0.0)
                val incTotal = dataEngine.getTotalIncome("this month").getOrDefault(0.0)
                val cats = dataEngine.getCategoryBreakdown("expense", "this month").getOrDefault(emptyMap())
                val budgets = dataEngine.getBudgetStatus().getOrDefault(emptyList())
                val savingsRate = if (incTotal > 0) ((incTotal - expTotal) / incTotal * 100) else 0.0

                val summary = AiPrivacyManager.buildRichAnonymizedSummary(
                    expTotal, incTotal, cats, "this month", budgets, savingsRate
                )

                // Use intent-specific prompt if available
                val prompt = when (intent) {
                    "BUDGET_ADVISOR" -> LlmInferenceEngine.buildBudgetAdvisorPrompt(summary)
                    else -> LlmInferenceEngine.buildFinancePromptStatic(intent, summary, input)
                }

                Log.d(TAG, "LLM prompt (${prompt.length} chars), safe=${AiPrivacyManager.isSafePrompt(prompt)}")

                if (AiPrivacyManager.isSafePrompt(prompt)) {
                    val llmResponse = kotlinx.coroutines.withTimeout(15_000) {
                        llm.generateResponse(prompt).getOrNull()
                    }
                    Log.d(TAG, "LLM response: ${llmResponse?.take(100)}")
                    if (!llmResponse.isNullOrBlank()) {
                        if (intent == FinanceNlpEngine.INTENT_UNKNOWN) {
                            // For unknown intents: fully replace with LLM response
                            emit(AiMessage.TextMessage(llmResponse))
                        } else {
                            // For known intents: LLM insight follows the rule-based card
                            emit(AiMessage.TextMessage("\uD83E\uDDE0 AI Insight: $llmResponse"))
                        }
                        return@flow
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LLM enhancement failed (silent fallback): ${e.message}")
            }

            // If LLM failed for INTENT_UNKNOWN, emit the rule-based fallback
            if (intent == FinanceNlpEngine.INTENT_UNKNOWN) {
                emit(finalMessage)
            }
        } else {
            emit(finalMessage)
        }
    }

    // ── FULL_AI_REPORT: emit 6+ cards in sequence ──────────────────
    @Suppress("UNCHECKED_CAST")
    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.handleFullAiReport(
        data: Map<*, *>,
        llm: LlmInferenceEngine?,
        userQuery: String
    ) {
        val inc = data["income"] as? Double ?: 0.0
        val exp = data["expense"] as? Double ?: 0.0
        val cats = data["categories"] as? Map<String, Double> ?: emptyMap()
        val budgets = data["budgets"] as? List<BudgetStatus> ?: emptyList()
        val topExp = data["topExpenses"] as? List<Transaction> ?: emptyList()
        val trend = data["trend"] as? TrendResult
        val health = data["health"] as? HealthScore
        val rate = data["savingsRate"] as? Double ?: 0.0

        // 1. Summary card
        emit(AiMessage.SummaryCard("This Month", exp, inc, inc - exp, currencySymbol))

        // 2. Category chart
        if (cats.isNotEmpty()) {
            emit(AiMessage.CategoryChart(cats, currencySymbol, "This Month"))
        }

        // 3. Top expenses
        if (topExp.isNotEmpty()) {
            emit(AiMessage.TopTransactionsCard(topExp, currencySymbol))
        }

        // 4. Budget status
        if (budgets.isNotEmpty()) {
            emit(AiMessage.BudgetStatusCard(budgets, currencySymbol))
        }

        // 5. Health score
        if (health != null) {
            emit(AiMessage.HealthScoreCard(health))
        }

        // 6. Trend
        if (trend != null) {
            emit(AiMessage.TrendChart(trend, currencySymbol, "Spending Trend"))
        }

        // 7. LLM narrative (if available)
        if (llm != null && llm.isReady()) {
            try {
                val summary = AiPrivacyManager.buildRichAnonymizedSummary(
                    exp, inc, cats, "this month", budgets, rate, topExp.size
                )
                val prompt = LlmInferenceEngine.buildFullReportPrompt(summary)
                if (AiPrivacyManager.isSafePrompt(prompt)) {
                    val llmResponse = kotlinx.coroutines.withTimeout(20_000) {
                        llm.generateResponse(prompt).getOrNull()
                    }
                    if (!llmResponse.isNullOrBlank()) {
                        emit(AiMessage.TextMessage("\uD83E\uDDE0 AI Summary: $llmResponse"))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LLM full report narrative failed (silent): ${e.message}")
            }
        }
    }

    // ── Enhanced COMPARE_PERIODS: cards + category charts ───────────
    @Suppress("UNCHECKED_CAST")
    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.handleEnhancedComparison(
        data: Map<*, *>,
        entity: FinanceEntity,
        context: ConversationContext,
        llm: LlmInferenceEngine?,
        userQuery: String
    ) {
        val comparison = data["comparison"] as? ComparisonResult
        val p1Label = data["p1Label"] as? String ?: "Current"
        val p2Label = data["p2Label"] as? String ?: "Previous"
        val cats1 = data["cats1"] as? Map<String, Double> ?: emptyMap()
        val cats2 = data["cats2"] as? Map<String, Double> ?: emptyMap()

        // 1. Comparison card
        if (comparison != null) {
            emit(AiMessage.ComparisonCard(comparison, currencySymbol))
        }

        // 2. Category charts side by side
        if (cats1.isNotEmpty()) {
            emit(AiMessage.CategoryChart(cats1, currencySymbol, p1Label.replaceFirstChar { it.uppercase() }))
        }
        if (cats2.isNotEmpty()) {
            emit(AiMessage.CategoryChart(cats2, currencySymbol, p2Label.replaceFirstChar { it.uppercase() }))
        }

        // 3. LLM narration
        if (llm != null && llm.isReady() && comparison != null) {
            try {
                val direction = if (comparison.isHigher) "higher" else "lower"
                val changedCats = (cats1.keys + cats2.keys).toSet().take(3).joinToString(", ")
                val summaryText = "$p1Label: spending was $direction than $p2Label by approximately ${AiPrivacyManager.roundToNearest50(comparison.difference).toInt()}. Top categories that changed: $changedCats"
                val prompt = LlmInferenceEngine.buildComparisonPrompt(summaryText)
                if (AiPrivacyManager.isSafePrompt(prompt)) {
                    val llmResponse = kotlinx.coroutines.withTimeout(15_000) {
                        llm.generateResponse(prompt).getOrNull()
                    }
                    if (!llmResponse.isNullOrBlank()) {
                        emit(AiMessage.TextMessage("\uD83E\uDDE0 AI Insight: $llmResponse"))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LLM comparison narrative failed (silent): ${e.message}")
            }
        }
    }

    // ── Enhanced EXPENSE_FORECAST: forecast + projected categories ──
    @Suppress("UNCHECKED_CAST")
    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.handleEnhancedForecast(
        data: Map<*, *>,
        entity: FinanceEntity,
        context: ConversationContext,
        llm: LlmInferenceEngine?,
        userQuery: String
    ) {
        val forecast = data["forecast"] as? ForecastResult
        val projectedCats = data["projectedCategories"] as? Map<String, Double>

        // 1. Forecast card
        if (forecast != null) {
            emit(AiMessage.ForecastCard(forecast, currencySymbol))
        }

        // 2. Projected category breakdown
        if (!projectedCats.isNullOrEmpty()) {
            emit(AiMessage.CategoryChart(projectedCats, currencySymbol, "Projected Next Month by Category"))
        }

        // 3. LLM prediction narrative
        if (llm != null && llm.isReady() && forecast != null) {
            try {
                val topCat = projectedCats?.entries?.maxByOrNull { it.value }?.key ?: "Unknown"
                val conf = ((forecast.confidence) * 100).toInt()
                val summaryText = "Based on the last 90 days, the user spends approximately ${AiPrivacyManager.roundToNearest50(forecast.projectedTotal).toInt()} per month. Their highest category is $topCat. Confidence in this forecast: $conf%."
                val prompt = LlmInferenceEngine.buildPredictionPrompt(summaryText)
                if (AiPrivacyManager.isSafePrompt(prompt)) {
                    val llmResponse = kotlinx.coroutines.withTimeout(15_000) {
                        llm.generateResponse(prompt).getOrNull()
                    }
                    if (!llmResponse.isNullOrBlank()) {
                        emit(AiMessage.TextMessage("\uD83E\uDDE0 AI Prediction: $llmResponse"))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LLM forecast narrative failed (silent): ${e.message}")
            }
        }
    }
}
