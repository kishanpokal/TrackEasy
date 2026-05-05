package com.kishan.trackeasy.ai.viewmodel

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

// -- Model lifecycle state --
sealed class ModelStatus {
    object NotAvailable : ModelStatus()       // device unsupported or no consent
    object Downloading  : ModelStatus()       // download in progress
    object Loading      : ModelStatus()       // model initializing
    object Ready        : ModelStatus()       // model ready to use
    data class Error(val msg: String) : ModelStatus()
}

class AiChatViewModel(
    private val nlp: FinanceNlpEngine,
    private val dataEngine: FinanceDataEngine,
    private val currency: String,
    private var llm: LlmInferenceEngine? = null   // optional - null = rule-based only
) : ViewModel() {

    companion object {
        private const val TAG = "AiChatVM"
    }

    private val orchestrator = FinanceResponseOrchestrator(dataEngine, currency)

    private val _messages = MutableStateFlow<List<AiMessage>>(emptyList())
    val messages: StateFlow<List<AiMessage>> = _messages.asStateFlow()

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<ConfirmationRequest?> = _pendingConfirmation.asStateFlow()

    private val initialSuggestions = listOf(
        "What did I spend today?", "Monthly report", "Show budget status",
        "Add expense", "Financial health score", "Spending trend",
        "Plan a purchase", "Create a budget"
    )

    private val _suggestions = MutableStateFlow<List<String>>(initialSuggestions)
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    // -- Model status --
    private val _modelStatus = MutableStateFlow<ModelStatus>(ModelStatus.NotAvailable)
    val modelStatus: StateFlow<ModelStatus> = _modelStatus.asStateFlow()

    private val conversationContext = ConversationContext()

    init {
        _messages.value = emptyList()
    }

    // -- Initialize the LLM after download --
    fun initializeLlm(context: Context, modelFileName: String) {
        Log.d(TAG, "initializeLlm() called with fileName=$modelFileName")
        viewModelScope.launch {
            _modelStatus.value = ModelStatus.Loading
            val engine = LlmInferenceEngine(context)
            val result = engine.initialize(modelFileName)
            if (result.isSuccess) {
                llm = engine
                _modelStatus.value = ModelStatus.Ready
                Log.d(TAG, "LLM initialized successfully - status=Ready")
            } else {
                val errorMsg = result.exceptionOrNull()?.message ?: "Unknown error"
                _modelStatus.value = ModelStatus.Error("Model failed to load: $errorMsg")
                Log.e(TAG, "LLM init failed: $errorMsg")
            }
        }
    }

    /** Called from Activity to update status externally (e.g. during download). */
    fun setModelStatus(status: ModelStatus) {
        _modelStatus.value = status
    }

    // -- sendMessage --
    fun sendMessage(input: String) {
        val userMsg = AiMessage.UserMessage(input)
        _messages.value = _messages.value + userMsg

        _isTyping.value = true

        viewModelScope.launch {
            val mood = conversationContext.detectMood(input)
            conversationContext.mood = mood

            var rawIntent = nlp.classifyIntent(input)
            var rawEntity = nlp.extractEntities(input)
            
            val requiresAmountButMissing = rawIntent in listOf("ADD_EXPENSE", "ADD_INCOME") && rawEntity.amount == null
            val isUnknownIntent = rawIntent == FinanceNlpEngine.INTENT_UNKNOWN
            val isNotPlanning = conversationContext.planningState is ConversationContext.PlanningState.None

            if ((isUnknownIntent || requiresAmountButMissing) && isNotPlanning && llm != null && llm!!.isReady()) {
                try {
                    val prompt = LlmInferenceEngine.buildEntityExtractionPrompt(input)
                    Log.d(TAG, "Trying LLM Entity Extraction Fallback...")
                    val llmExtraction = withTimeout(10_000) { llm!!.generateResponse(prompt).getOrNull() }
                    
                    if (!llmExtraction.isNullOrBlank()) {
                        val cleanJson = llmExtraction.substringAfter("{").substringBeforeLast("}")
                        val completeJson = "{$cleanJson}"
                        val jsonObject = org.json.JSONObject(completeJson)
                        
                        if (jsonObject.has("intent") && jsonObject.getString("intent") != FinanceNlpEngine.INTENT_UNKNOWN) {
                            rawIntent = jsonObject.getString("intent")
                            
                            val amount = if (jsonObject.has("amount") && !jsonObject.isNull("amount")) jsonObject.getDouble("amount") else rawEntity.amount
                            val category = if (jsonObject.has("category") && !jsonObject.isNull("category")) jsonObject.getString("category").takeIf { it.isNotBlank() } else rawEntity.category
                            val period = if (jsonObject.has("period") && !jsonObject.isNull("period")) jsonObject.getString("period").takeIf { it.isNotBlank() } else rawEntity.period
                            
                            rawEntity = FinanceEntity(
                                amount = amount,
                                currency = rawEntity.currency,
                                category = category,
                                period = period,
                                transactionType = rawEntity.transactionType,
                                rawDate = rawEntity.rawDate,
                                note = rawEntity.note
                            )
                            Log.d(TAG, "LLM fallback successful: intent=$rawIntent, entity=$rawEntity")
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "LLM extraction parse failed: ${e.message}")
                }
            }

            val resolvedEntity = conversationContext.resolveFollowUp(rawEntity, rawIntent)
            val finalIntent = if (rawIntent == FinanceNlpEngine.INTENT_UNKNOWN && conversationContext.lastIntent != null) {
                // Heuristic: if unknown but follow-up resolves period/category, reuse last intent
                if (resolvedEntity.period != null || resolvedEntity.category != null) conversationContext.lastIntent!! else rawIntent
            } else rawIntent

            conversationContext.addTurn("user", input, finalIntent)
            conversationContext.lastIntent = finalIntent
            conversationContext.lastPeriod = resolvedEntity.period ?: conversationContext.lastPeriod
            conversationContext.lastCategory = resolvedEntity.category ?: conversationContext.lastCategory

            Log.d(TAG, "sendMessage: intent=$finalIntent, llm=${llm != null}, llmReady=${llm?.isReady()}")

            delay(800) // 800ms artificial thinking delay

            orchestrator.generateResponse(input, finalIntent, resolvedEntity, conversationContext, llm).collect { responseMessage ->
                _messages.value = _messages.value + responseMessage
                if (responseMessage is AiMessage.ConfirmationCard) {
                    _pendingConfirmation.value = responseMessage.request
                }
            }
            
            _isTyping.value = false

            updateSuggestions(finalIntent)
        }
    }

    // -- updateSuggestions --
    private fun updateSuggestions(intent: String) {
        val newSuggestions = when (intent) {
            "MONTHLY_REPORT" -> listOf("Category breakdown", "Compare to last month", "Top expenses")
            "LAST_MONTH_REPORT" -> listOf("Compare to this month", "Category breakdown", "Top expenses last month")
            "LAST_WEEK_REPORT" -> listOf("Compare to this week", "Top expenses last week", "Daily average")
            "ADD_EXPENSE" -> listOf("What did I spend today?", "Budget status", "Add another")
            "ADD_INCOME" -> listOf("Monthly report", "Savings rate", "Add another")
            "BUDGET_STATUS" -> listOf("Show warnings", "Category breakdown", "Adjust budget")
            "FINANCIAL_HEALTH_SCORE" -> listOf("How to improve?", "Savings rate", "Spending trend")
            "FULL_AI_REPORT" -> listOf("Compare to last month", "Predict next month", "Improve health score")
            "BUDGET_ADVISOR" -> listOf("Show budget status", "Category breakdown", "Set a budget")
            "COMPARE_PERIODS" -> listOf("Full AI report", "Category breakdown", "Spending trend")
            "EXPENSE_FORECAST" -> listOf("Full AI report", "Budget advisor", "Spending trend")
            "GOAL_PLAN" -> listOf("Show my goals", "Create a budget", "Monthly report")
            "BUDGET_CREATE" -> listOf("Show budget status", "Plan a purchase", "Monthly report")
            else -> initialSuggestions
        }
        _suggestions.value = newSuggestions
    }

    // -- confirmAction --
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
                // Offer follow-up suggestions
                _suggestions.value = listOf(
                    "Add another", "What did I spend today?", "Budget status"
                )
            } else {
                _messages.value = _messages.value + AiMessage.ErrorMessage("Failed to save transaction.")
            }
        }
    }

    // -- cancelAction --
    fun cancelAction() {
        _pendingConfirmation.value = null
        _messages.value = _messages.value + AiMessage.TextMessage("Action cancelled.")
    }

    // -- clearChat --
    fun clearChat() {
        conversationContext.history.clear()
        conversationContext.lastIntent = null
        conversationContext.lastEntity = null
        conversationContext.resetPlanning()
        _messages.value = listOf(
            AiMessage.PrivacyNotice("Your data stays on your device. This AI processes everything offline.")
        )
        _suggestions.value = initialSuggestions
    }

    // -- Save goal from GoalPlanCard --
    fun saveGoalFromPlan(plan: AiMessage.GoalPlanCard) {
        viewModelScope.launch {
            _isTyping.value = true
            delay(500)

            val success = dataEngine.saveGoal(
                name = plan.goalName,
                category = plan.category,
                targetAmount = plan.targetAmount,
                targetDateMillis = plan.targetDate,
                priority = plan.priority,
                currency = plan.currency
            ).isSuccess

            _isTyping.value = false
            conversationContext.resetPlanning()

            if (success) {
                _messages.value = _messages.value + AiMessage.ActionResultCard(
                    success = true,
                    title = "Goal Saved! \uD83C\uDFAF",
                    message = "\"${plan.goalName}\" has been added to your goals. Save ${plan.currency}${String.format(java.util.Locale.getDefault(), "%,.0f", plan.monthlySaving)}/month to reach your target.",
                    actionType = "GOAL_SAVED"
                )
                _suggestions.value = listOf("Show my goals", "Create a budget", "Monthly report")
            } else {
                _messages.value = _messages.value + AiMessage.ActionResultCard(
                    success = false,
                    title = "Save Failed",
                    message = "Could not save the goal. Please try again.",
                    actionType = "GOAL_SAVED"
                )
            }
        }
    }

    // -- Cleanup LLM on ViewModel clear --
    override fun onCleared() {
        super.onCleared()
        llm?.release()
    }
}
