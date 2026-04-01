package com.kishan.trackeasy.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AiChatViewModel(
    private val nlp: FinanceNlpEngine,
    private val dataEngine: FinanceDataEngine,
    private val currency: String
) : ViewModel() {

    private val _messages = MutableStateFlow<List<AiMessage>>(emptyList())
    val messages: StateFlow<List<AiMessage>> = _messages.asStateFlow()

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<ConfirmationRequest?> = _pendingConfirmation.asStateFlow()

    private val initialSuggestions = listOf(
        "What did I spend today?", "Monthly report", "Show budget status",
        "Add expense", "Financial health score", "Spending trend"
    )

    private val _suggestions = MutableStateFlow<List<String>>(initialSuggestions)
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val conversationContext = ConversationContext()

    init {
        _messages.value = listOf(
            AiMessage.PrivacyNotice("Your data stays on your device. This AI processes everything offline.")
        )
    }

    fun sendMessage(input: String) {
        val userMsg = AiMessage.UserMessage(input)
        _messages.value = _messages.value + userMsg

        _isTyping.value = true

        viewModelScope.launch {
            val mood = conversationContext.detectMood(input)
            conversationContext.mood = mood

            val rawIntent = nlp.classifyIntent(input)
            val rawEntity = nlp.extractEntities(input)

            val resolvedEntity = conversationContext.resolveFollowUp(rawEntity, rawIntent)
            val finalIntent = if (rawIntent == FinanceNlpEngine.INTENT_UNKNOWN && conversationContext.lastIntent != null) {
                // Heuristic: if unknown but follow-up resolves period/category, reuse last intent
                if (resolvedEntity.period != null || resolvedEntity.category != null) conversationContext.lastIntent!! else rawIntent
            } else rawIntent

            conversationContext.addTurn("user", input, finalIntent)
            conversationContext.lastIntent = finalIntent
            conversationContext.lastPeriod = resolvedEntity.period ?: conversationContext.lastPeriod
            conversationContext.lastCategory = resolvedEntity.category ?: conversationContext.lastCategory

            delay(800) // 800ms artificial thinking delay

            val responseMessage = fetchDataAndBuildResponse(finalIntent, resolvedEntity)
            
            _messages.value = _messages.value + responseMessage
            _isTyping.value = false

            updateSuggestions(finalIntent)
        }
    }

    private suspend fun fetchDataAndBuildResponse(intent: String, entity: FinanceEntity): AiMessage {
        val period = entity.period ?: "month"

        return try {
            val data: Any? = when (intent) {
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
                    val p1 = entity.period ?: conversationContext.lastPeriod ?: "month"
                    val p2 = when(p1) {
                        "month", "this month" -> "last month"
                        "week", "this week" -> "last week"
                        "year", "this year" -> "last year"
                        else -> "last month"
                    }
                    dataEngine.comparePeriods(p1, p2).getOrDefault(ComparisonResult(0.0,0.0,0.0,0.0,false))
                }
                "ADD_EXPENSE", "ADD_INCOME" -> {
                    if (entity.amount != null) {
                        val req = ConfirmationRequest(intent, entity.amount, entity.category ?: if (intent == "ADD_EXPENSE") "Other" else "Salary", entity.note, null)
                        _pendingConfirmation.value = req
                    }
                    null
                }
                else -> null
            }

            AiResponseBuilder.buildResponse(intent, entity, data, currency, conversationContext)
        } catch (e: Exception) {
            AiMessage.ErrorMessage("Sorry, I encountered an error fetching your data.")
        }
    }

    private fun updateSuggestions(intent: String) {
        val newSuggestions = when (intent) {
            "MONTHLY_REPORT" -> listOf("Category breakdown", "Compare to last month", "Top expenses")
            "LAST_MONTH_REPORT" -> listOf("Compare to this month", "Category breakdown", "Top expenses last month")
            "LAST_WEEK_REPORT" -> listOf("Compare to this week", "Top expenses last week", "Daily average")
            "ADD_EXPENSE" -> listOf("What did I spend today?", "Budget status", "Add another")
            "BUDGET_STATUS" -> listOf("Show warnings", "Category breakdown", "Adjust budget")
            "FINANCIAL_HEALTH_SCORE" -> listOf("How to improve?", "Savings rate", "Spending trend")
            else -> initialSuggestions
        }
        _suggestions.value = newSuggestions
    }

    fun confirmAction(request: ConfirmationRequest) {
        viewModelScope.launch {
            _pendingConfirmation.value = null
            _isTyping.value = true
            delay(500)
            
            val success = when (request.type) {
                "ADD_EXPENSE" -> dataEngine.addExpenseConfirmed(request.amount ?: 0.0, request.category ?: "Other", request.note ?: "", currency).isSuccess
                "ADD_INCOME" -> dataEngine.addIncomeConfirmed(request.amount ?: 0.0, request.category ?: "Salary", request.note ?: "", currency).isSuccess
                else -> false
            }

            _isTyping.value = false
            if (success) {
                _messages.value = _messages.value + AiMessage.SuccessCard("Transaction saved successfully", request.amount, currency)
            } else {
                _messages.value = _messages.value + AiMessage.ErrorMessage("Failed to save transaction.")
            }
        }
    }

    fun cancelAction() {
        _pendingConfirmation.value = null
        _messages.value = _messages.value + AiMessage.TextMessage("Action cancelled.")
    }

    fun clearChat() {
        conversationContext.history.clear()
        conversationContext.lastIntent = null
        conversationContext.lastEntity = null
        _messages.value = listOf(
            AiMessage.PrivacyNotice("Your data stays on your device. This AI processes everything offline.")
        )
        _suggestions.value = initialSuggestions
    }
}
