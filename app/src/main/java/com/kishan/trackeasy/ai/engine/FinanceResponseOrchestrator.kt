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
        "HELP",
        "MOTIVATIONAL_MESSAGE",
        "LARGEST_INCOME",
        "RECURRING_STATUS",
        "UPCOMING_BILLS",
        "CATEGORY_LIMIT_WARNING",
        "GOAL_PROGRESS",
        "TRANSACTION_SEARCH",
        "CHECK_BALANCE",
        "GOAL_PLAN",
        "BUDGET_CREATE"
    )

    fun generateResponse(
        input: String,
        intent: String,
        entity: FinanceEntity,
        context: ConversationContext,
        llm: LlmInferenceEngine?
    ): Flow<AiMessage> = flow {
        // ── Step 0: Handle active planning conversations ────────
        if (context.planningState !is ConversationContext.PlanningState.None) {
            handlePlanningContinuation(input, entity, context)
            return@flow
        }

        // ── Step 0b: Start new planning flows ─────────────────
        if (intent == "GOAL_PLAN") {
            startGoalPlanning(input, entity, context)
            return@flow
        }
        if (intent == "BUDGET_CREATE") {
            startBudgetPlanning(input, entity, context)
            return@flow
        }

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
                "CATEGORY_BREAKDOWN" -> dataEngine.getCategoryBreakdown("expense", period).getOrDefault(emptyMap())
                "TOP_EXPENSES" -> dataEngine.getTopTransactions("expense", period, 5).getOrDefault(emptyList())
                "INCOME_SUMMARY" -> dataEngine.getTotalIncome(period).getOrDefault(0.0)
                "SAVINGS_RATE" -> dataEngine.getSavingsRate(period).getOrDefault(0.0)
                "BUDGET_STATUS" -> dataEngine.getBudgetStatus().getOrDefault(emptyList())
                "FINANCIAL_HEALTH_SCORE" -> dataEngine.getFinancialHealthScore().getOrDefault(HealthScore(0, "D", 0, 0, 0, listOf("Not enough data")))
                "SPENDING_TREND" -> dataEngine.getSpendingTrend(entity.category, period).getOrDefault(TrendResult(emptyList(), "stable", 0.0))
                "AVERAGE_DAILY_SPEND" -> dataEngine.getAverageDailySpend(period).getOrDefault(0.0)
                "NO_SPEND_DAYS" -> dataEngine.getNoSpendDays(period).getOrDefault(0)

                "BUDGET_ADVISOR" -> {
                    val salary = entity.amount ?: dataEngine.getMonthlySalaryEstimate().getOrDefault(0.0)
                    val actualCats = dataEngine.getCategoryBreakdown("expense", "this month").getOrDefault(emptyMap())
                    mapOf("salary" to salary, "actualCategories" to actualCats)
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
                    val p = entity.period ?: context.lastPeriod ?: "this month"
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
                val resolvedPeriod = entity.period ?: context.lastPeriod ?: "this month"
                val summary = buildFullOnDeviceContext(resolvedPeriod)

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
                    val cleanResp = cleanLlmOutput(llmResponse ?: "")
                    Log.d(TAG, "LLM response: ${cleanResp.take(100)}")
                    if (cleanResp.isNotBlank()) {
                        if (intent == FinanceNlpEngine.INTENT_UNKNOWN) {
                            // For unknown intents: fully replace with LLM response
                            emit(AiMessage.TextMessage(cleanResp))
                        } else {
                            // For known intents: LLM insight follows the rule-based card
                            emit(AiMessage.TextMessage(cleanResp))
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
        val period = data["resolvedPeriod"] as? String ?: "This Month"
        val humanPeriod = period.replaceFirstChar { it.uppercase() }
        val inc = data["income"] as? Double ?: 0.0
        val exp = data["expense"] as? Double ?: 0.0
        val cats = data["categories"] as? Map<String, Double> ?: emptyMap()
        val budgets = data["budgets"] as? List<BudgetStatus> ?: emptyList()
        val topExp = data["topExpenses"] as? List<Transaction> ?: emptyList()
        val trend = data["trend"] as? TrendResult
        val health = data["health"] as? HealthScore
        val rate = data["savingsRate"] as? Double ?: 0.0

        // 1. Summary card
        emit(AiMessage.SummaryCard(humanPeriod, exp, inc, inc - exp, currencySymbol))

        // 2. Category chart
        if (cats.isNotEmpty()) {
            emit(AiMessage.CategoryChart(cats, currencySymbol, humanPeriod))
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
                val summary = buildFullOnDeviceContext(period)
                val prompt = LlmInferenceEngine.buildFullReportPrompt(summary)
                if (AiPrivacyManager.isSafePrompt(prompt)) {
                    val llmResponse = kotlinx.coroutines.withTimeout(20_000) {
                        llm.generateResponse(prompt).getOrNull()
                    }
                    val cleanResp = cleanLlmOutput(llmResponse ?: "")
                    if (cleanResp.isNotBlank()) {
                        emit(AiMessage.TextMessage(cleanResp))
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
                        emit(AiMessage.TextMessage(llmResponse))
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
                        emit(AiMessage.TextMessage(llmResponse))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LLM forecast narrative failed (silent): ${e.message}")
            }
        }
    }

    // ── Helper Methods ──────────────────────────────────────────────

    private suspend fun buildFullOnDeviceContext(period: String): String {
        val inc = dataEngine.getTotalIncome(period).getOrDefault(0.0)
        val exp = dataEngine.getTotalExpense(period).getOrDefault(0.0)
        val cats = dataEngine.getCategoryBreakdown("expense", period).getOrDefault(emptyMap())
        val budgets = dataEngine.getBudgetStatus().getOrDefault(emptyList())
        val rate = if (inc > 0) ((inc - exp) / inc * 100) else 0.0
        val countRes = dataEngine.getTopTransactions("expense", period, 50).getOrDefault(emptyList())
        
        return AiPrivacyManager.buildOnDeviceSummary(
            totalExpense = exp,
            totalIncome = inc,
            allCategories = cats,
            period = period,
            budgetStatus = budgets,
            savingsRate = rate,
            transactionCount = countRes.size,
            currency = currencySymbol
        )
    }

    private fun cleanLlmOutput(output: String): String {
        return output.replace(Regex("<start_of_turn>.*?(?=\\n|$)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<end_of_turn>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?i)model\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    // ══════════════════════════════════════════════════════════════
    //  GOAL PLANNING FLOW
    // ══════════════════════════════════════════════════════════════

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.startGoalPlanning(
        input: String,
        entity: FinanceEntity,
        context: ConversationContext
    ) {
        // Extract goal name from user input
        val goalName = extractGoalName(input)
        val amount = entity.amount

        val state = ConversationContext.PlanningState.GoalPlanning(
            goalName = goalName,
            targetAmount = amount
        )
        context.planningState = state

        // Emit introductory message
        emit(AiMessage.TextMessage("Great! Let's plan for ${goalName ?: "your goal"} \uD83C\uDFAF\nI'll help you create a savings plan."))

        // Ask the first missing question
        emitNextGoalQuestion(state)
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.emitNextGoalQuestion(
        state: ConversationContext.PlanningState.GoalPlanning
    ) {
        when (state.nextMissingStep()) {
            "NAME" -> emit(AiMessage.QuestionCard(
                questionId = "goal_name",
                questionText = "What are you planning to save for?",
                options = listOf("Bike", "Car", "Laptop", "Vacation", "Phone", "Emergency Fund"),
                allowCustom = true,
                emoji = "\uD83C\uDFAF"
            ))
            "AMOUNT" -> emit(AiMessage.QuestionCard(
                questionId = "goal_amount",
                questionText = "What's your target budget for ${state.goalName}?",
                options = listOf("${currencySymbol}10,000", "${currencySymbol}25,000", "${currencySymbol}50,000",
                    "${currencySymbol}1,00,000", "${currencySymbol}2,00,000", "${currencySymbol}5,00,000"),
                allowCustom = true,
                emoji = "\uD83D\uDCB0"
            ))
            "TIMELINE" -> emit(AiMessage.QuestionCard(
                questionId = "goal_timeline",
                questionText = "When do you want to achieve this?",
                options = listOf("1 month", "3 months", "6 months", "1 year", "2 years"),
                allowCustom = true,
                emoji = "\u23F0"
            ))
            "PRIORITY" -> emit(AiMessage.QuestionCard(
                questionId = "goal_priority",
                questionText = "What priority level for this goal?",
                options = listOf("\uD83D\uDD34 High", "\uD83D\uDFE1 Medium", "\uD83D\uDFE2 Low"),
                allowCustom = false,
                emoji = "\u2B50"
            ))
            "CONFIRM" -> emitGoalPlanCard(state)
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.emitGoalPlanCard(
        state: ConversationContext.PlanningState.GoalPlanning
    ) {
        val months = state.targetMonths ?: 6
        val amount = state.targetAmount ?: 0.0
        val monthly = if (months > 0) amount / months else amount

        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.MONTH, months)
        val targetDateMillis = cal.timeInMillis

        val priority = state.priority?.replace(Regex("[\uD83D\uDD34\uD83D\uDFE1\uD83D\uDFE2] "), "") ?: "Medium"

        emit(AiMessage.GoalPlanCard(
            goalName = state.goalName ?: "My Goal",
            targetAmount = amount,
            monthlySaving = monthly,
            targetDate = targetDateMillis,
            monthsToGoal = months,
            priority = priority,
            category = state.category ?: "Savings",
            currency = currencySymbol
        ))
    }

    // ══════════════════════════════════════════════════════════════
    //  BUDGET CREATION FLOW
    // ══════════════════════════════════════════════════════════════

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.startBudgetPlanning(
        input: String,
        entity: FinanceEntity,
        context: ConversationContext
    ) {
        val category = entity.category
        val amount = entity.amount

        val state = ConversationContext.PlanningState.BudgetPlanning(
            category = category,
            limitAmount = amount
        )
        context.planningState = state

        emit(AiMessage.TextMessage("Let's set up a budget! \uD83D\uDCCA\nI'll help you create a spending limit."))

        emitNextBudgetQuestion(state, context)
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.emitNextBudgetQuestion(
        state: ConversationContext.PlanningState.BudgetPlanning,
        context: ConversationContext
    ) {
        when (state.nextMissingStep()) {
            "CATEGORY" -> {
                val categories = try {
                    dataEngine.getExistingCategories().getOrDefault(
                        listOf("Food", "Transport", "Shopping", "Entertainment",
                            "Health", "Education", "Bills", "Rent")
                    )
                } catch (_: Exception) {
                    listOf("Food", "Transport", "Shopping", "Entertainment",
                        "Health", "Education", "Bills", "Rent")
                }
                emit(AiMessage.CategorySelectCard(
                    questionId = "budget_category",
                    prompt = "What category do you want to budget for?",
                    categories = categories,
                    allowCustom = true
                ))
            }
            "AMOUNT" -> {
                // Try to suggest amounts based on past spending
                val suggestedAmounts = try {
                    val catBreakdown = dataEngine.getCategoryBreakdown("expense", "month").getOrDefault(emptyMap())
                    val currentSpend = catBreakdown[state.category] ?: 0.0
                    if (currentSpend > 0) {
                        val rounded = (currentSpend / 500).toInt() * 500
                        listOf(
                            "${currencySymbol}${rounded}",
                            "${currencySymbol}${(rounded * 0.8).toInt()}",
                            "${currencySymbol}${(rounded * 1.2).toInt()}",
                            "${currencySymbol}${(rounded * 1.5).toInt()}"
                        )
                    } else {
                        listOf("${currencySymbol}2,000", "${currencySymbol}5,000",
                            "${currencySymbol}8,000", "${currencySymbol}10,000")
                    }
                } catch (_: Exception) {
                    listOf("${currencySymbol}2,000", "${currencySymbol}5,000",
                        "${currencySymbol}8,000", "${currencySymbol}10,000")
                }
                emit(AiMessage.QuestionCard(
                    questionId = "budget_amount",
                    questionText = "How much do you want to budget for ${state.category} this month?",
                    options = suggestedAmounts,
                    allowCustom = true,
                    emoji = "\uD83D\uDCB5"
                ))
            }
            "CONFIRM" -> {
                // Budget is complete — emit a confirmation card
                emit(AiMessage.TextMessage(
                    "\u2705 Budget plan ready!\n\n" +
                    "\uD83D\uDCC1 Category: ${state.category}\n" +
                    "\uD83D\uDCB0 Monthly Limit: ${currencySymbol}${String.format(java.util.Locale.getDefault(), "%,.0f", state.limitAmount)}\n\n" +
                    "Tap \"Save Budget\" below to apply this limit."
                ))
                // Emit the question with save action
                emit(AiMessage.QuestionCard(
                    questionId = "budget_confirm",
                    questionText = "Would you like to save this budget?",
                    options = listOf("\uD83D\uDCBE Save Budget", "\u270F\uFE0F Change Amount", "\uD83D\uDDD1 Cancel"),
                    allowCustom = false,
                    emoji = "\u2705"
                ))
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  PLANNING CONTINUATION (handles user answers)
    // ══════════════════════════════════════════════════════════════

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.handlePlanningContinuation(
        input: String,
        entity: FinanceEntity,
        context: ConversationContext
    ) {
        when (val state = context.planningState) {
            is ConversationContext.PlanningState.GoalPlanning -> {
                handleGoalAnswer(input, entity, state, context)
            }
            is ConversationContext.PlanningState.BudgetPlanning -> {
                handleBudgetAnswer(input, entity, state, context)
            }
            else -> {
                context.resetPlanning()
            }
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.handleGoalAnswer(
        input: String,
        entity: FinanceEntity,
        state: ConversationContext.PlanningState.GoalPlanning,
        context: ConversationContext
    ) {
        val lower = input.trim().lowercase()

        // Check for cancel
        if (lower in listOf("cancel", "stop", "nevermind", "never mind", "quit")) {
            context.resetPlanning()
            emit(AiMessage.TextMessage("No problem! Goal planning cancelled. \uD83D\uDC4D"))
            return
        }

        val updatedState = when (state.nextMissingStep()) {
            "NAME" -> state.copy(goalName = input.trim(), currentStep = "AMOUNT")
            "AMOUNT" -> {
                val amount = entity.amount ?: parseAmountFromInput(input)
                if (amount != null && amount > 0) {
                    state.copy(targetAmount = amount, currentStep = "TIMELINE")
                } else {
                    emit(AiMessage.TextMessage("I couldn't understand the amount. Please enter a number like \"50000\" or \"1,00,000\""))
                    return
                }
            }
            "TIMELINE" -> {
                val months = parseMonthsFromInput(input)
                if (months != null && months > 0) {
                    state.copy(targetMonths = months, currentStep = "PRIORITY")
                } else {
                    emit(AiMessage.TextMessage("Please select a timeline or type like \"6 months\" or \"1 year\""))
                    return
                }
            }
            "PRIORITY" -> {
                val priority = input.trim()
                state.copy(priority = priority, currentStep = "CONFIRM")
            }
            else -> state
        }

        context.planningState = updatedState
        emitNextGoalQuestion(updatedState)
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiMessage>.handleBudgetAnswer(
        input: String,
        entity: FinanceEntity,
        state: ConversationContext.PlanningState.BudgetPlanning,
        context: ConversationContext
    ) {
        val lower = input.trim().lowercase()

        // Check for cancel
        if (lower in listOf("cancel", "stop", "nevermind", "never mind", "quit") ||
            lower.contains("cancel")) {
            context.resetPlanning()
            emit(AiMessage.TextMessage("Budget creation cancelled. \uD83D\uDC4D"))
            return
        }

        // Handle confirmation step
        if (lower.contains("save budget") || lower.contains("save")) {
            if (state.isComplete()) {
                val success = dataEngine.saveBudget(
                    category = state.category!!,
                    limitAmount = state.limitAmount!!,
                    currency = currencySymbol
                ).isSuccess
                context.resetPlanning()
                if (success) {
                    emit(AiMessage.ActionResultCard(
                        success = true,
                        title = "Budget Saved!",
                        message = "${state.category} budget set to ${currencySymbol}${String.format(java.util.Locale.getDefault(), "%,.0f", state.limitAmount)} for this month.",
                        actionType = "BUDGET_SAVED"
                    ))
                } else {
                    emit(AiMessage.ActionResultCard(
                        success = false,
                        title = "Save Failed",
                        message = "Could not save the budget. Please try again.",
                        actionType = "BUDGET_SAVED"
                    ))
                }
                return
            }
        }

        // Handle change amount
        if (lower.contains("change amount") || lower.contains("change") || lower.contains("edit")) {
            val resetState = state.copy(limitAmount = null, currentStep = "AMOUNT")
            context.planningState = resetState
            emitNextBudgetQuestion(resetState, context)
            return
        }

        val updatedState = when (state.nextMissingStep()) {
            "CATEGORY" -> state.copy(category = input.trim(), currentStep = "AMOUNT")
            "AMOUNT" -> {
                val amount = entity.amount ?: parseAmountFromInput(input)
                if (amount != null && amount > 0) {
                    state.copy(limitAmount = amount, currentStep = "CONFIRM")
                } else {
                    emit(AiMessage.TextMessage("I couldn't understand the amount. Please enter a number like \"5000\" or \"8,000\""))
                    return
                }
            }
            else -> state
        }

        context.planningState = updatedState
        emitNextBudgetQuestion(updatedState, context)
    }

    // ══════════════════════════════════════════════════════════════
    //  HELPER: Parse values from user input
    // ══════════════════════════════════════════════════════════════

    private fun extractGoalName(input: String): String? {
        val patterns = listOf(
            Regex("(?:want to |plan to |planning to |need to |going to )?(?:buy|purchase|get|save for|saving for)\\s+(?:a |an |the )?(.*)", RegexOption.IGNORE_CASE),
            Regex("(?:plan for|goal for|save for|saving for)\\s+(?:a |an |the )?(.*)", RegexOption.IGNORE_CASE),
            Regex("(?:make|create|set)\\s+(?:a )?(?:plan|goal)\\s+(?:for|to)\\s+(?:buy |get |purchase )?(?:a |an |the )?(.*)", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val match = pattern.find(input)
            if (match != null) {
                val name = match.groupValues[1].trim()
                    .replace(Regex("\\s+"), " ")
                    .replaceFirstChar { it.uppercase() }
                if (name.isNotBlank() && name.length > 1) return name
            }
        }
        return null
    }

    private fun parseAmountFromInput(input: String): Double? {
        val lower = input.lowercase()
        val shortRegex = Regex("(\\d+(?:,\\d+)*(?:\\.\\d+)?)\\s*(k|lakh|lac|l|m)(?![a-z])", RegexOption.IGNORE_CASE)
        val shortMatch = shortRegex.find(lower)
        if (shortMatch != null) {
            val numStr = shortMatch.groupValues[1].replace(",", "")
            val num = numStr.toDoubleOrNull() ?: return null
            return when (shortMatch.groupValues[2].lowercase()) {
                "k" -> num * 1000
                "l", "lac", "lakh" -> num * 100000
                "m" -> num * 1000000
                else -> num
            }
        }
        val cleaned = input.replace(Regex("[₹\\$€£,\\s]"), "")
        val numberMatch = Regex("(\\d+(?:\\.\\d+)?)").find(cleaned)
        return numberMatch?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun parseMonthsFromInput(input: String): Int? {
        val lower = input.trim().lowercase()

        // Direct "X months" pattern
        Regex("(\\d+)\\s*months?").find(lower)?.let {
            return it.groupValues[1].toIntOrNull()
        }

        // "X years" pattern
        Regex("(\\d+)\\s*years?").find(lower)?.let {
            val years = it.groupValues[1].toIntOrNull() ?: return null
            return years * 12
        }

        // Word-based
        return when {
            lower.contains("1 month") || lower == "1" -> 1
            lower.contains("3 month") || lower == "3" -> 3
            lower.contains("6 month") || lower == "6" -> 6
            lower.contains("1 year") || lower.contains("12 month") || lower == "12" -> 12
            lower.contains("2 year") || lower.contains("24 month") || lower == "24" -> 24
            else -> lower.toIntOrNull()  // bare number = months
        }
    }
}
