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

class FinanceResponseOrchestrator(
    private val dataEngine: FinanceDataEngine,
    private val currencySymbol: String
) {
    fun generateResponse(
        input: String,
        intent: String,
        entity: FinanceEntity,
        context: ConversationContext,
        llm: LlmInferenceEngine?
    ): Flow<AiMessage> = flow {
        // Emit rule-based response instantly or based on LLM configuration
        val period = entity.period ?: "month"
        val dataPayload = try {
            when (intent) {
                "CHECK_BALANCE" -> dataEngine.getCurrentBalance().getOrDefault(0.0)
                "TODAY_SUMMARY", "WEEKLY_REPORT", "MONTHLY_REPORT", "YEARLY_REPORT",
                "LAST_MONTH_REPORT", "LAST_WEEK_REPORT" -> {
                    val p = when(intent) {
                        "TODAY_SUMMARY" -> "today"
                        "WEEKLY_REPORT" -> "week"
                        "LAST_WEEK_REPORT" -> "last week"
                        "MONTHLY_REPORT" -> "month"
                        "LAST_MONTH_REPORT" -> "last month"
                        else -> "year"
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
                "EXPENSE_FORECAST" -> dataEngine.forecastNextMonth().getOrDefault(ForecastResult(0.0, 0.0, emptyList()))
                "SPENDING_TREND" -> dataEngine.getSpendingTrend(entity.category, entity.period ?: "all").getOrDefault(TrendResult(emptyList(), "stable", 0.0))
                "COMPARE_PERIODS" -> {
                    val p1 = entity.period ?: context.lastPeriod ?: "month"
                    val p2 = when(p1) {
                        "month", "this month" -> "last month"
                        "week", "this week" -> "last week"
                        "year", "this year" -> "last year"
                        else -> "last month"
                    }
                    dataEngine.comparePeriods(p1, p2).getOrDefault(ComparisonResult(0.0,0.0,0.0,0.0,false))
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }

        if (intent == "ADD_EXPENSE" || intent == "ADD_INCOME") {
            // Context updating for streak logic
            context.lastAmount = entity.amount
            context.conversationStreak++
        }

        var finalMessage = AiResponseBuilder.buildResponse(
            intent = intent,
            entity = entity,
            data = dataPayload,
            currency = currencySymbol,
            context = context
        )

        val llmEnhancedIntents = setOf(
            FinanceNlpEngine.INTENT_UNKNOWN,
            "MOTIVATIONAL_MESSAGE",
            "FINANCIAL_HEALTH_SCORE",
            "EXPENSE_FORECAST",
            "SPENDING_TREND"
        )

        // Try LLM enhancement if available
        Log.d("Orchestrator", "LLM check: llm=${llm != null}, isReady=${llm?.isReady()}, intent=$intent, inSet=${intent in llmEnhancedIntents}")
        if (llm != null && llm.isReady() && intent in llmEnhancedIntents) {
            try {
                val expTotal = dataEngine.getTotalExpense("month").getOrDefault(0.0)
                val incTotal = dataEngine.getTotalIncome("month").getOrDefault(0.0)
                val cats = dataEngine.getCategoryBreakdown("expense", "month").getOrDefault(emptyMap())

                val summary = AiPrivacyManager.buildAnonymizedSummary(
                    expTotal, incTotal, cats, "this month"
                )

                val prompt = LlmInferenceEngine.buildFinancePromptStatic(
                    intent, summary, input
                )

                Log.d("Orchestrator", "LLM prompt (${prompt.length} chars), safe=${AiPrivacyManager.isSafePrompt(prompt)}")

                if (AiPrivacyManager.isSafePrompt(prompt)) {
                    val llmResponse = kotlinx.coroutines.withTimeout(15_000) {
                        llm.generateResponse(prompt).getOrNull()
                    }
                    Log.d("Orchestrator", "LLM response: ${llmResponse?.take(100)}")
                    if (!llmResponse.isNullOrBlank()) {
                        if (intent == FinanceNlpEngine.INTENT_UNKNOWN) {
                            // For unknown intents: fully replace with LLM response
                            finalMessage = AiMessage.TextMessage(llmResponse)
                        } else {
                            // For known intents: emit rule-based card first, then LLM insight
                            emit(finalMessage)
                            finalMessage = AiMessage.TextMessage("\uD83E\uDDE0 AI Insight: $llmResponse")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("Orchestrator", "LLM enhancement failed (silent fallback): ${e.message}")
                // LLM failure is SILENT — rule-based response is already prepared
            }
        }

        emit(finalMessage)
    }
}
