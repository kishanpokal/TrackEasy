package com.kishan.trackeasy.ai.model

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
sealed class AiMessage {
    data class UserMessage(val text: String, val timestamp: Long = System.currentTimeMillis()) : AiMessage()
    data class TextMessage(val text: String, val timestamp: Long = System.currentTimeMillis()) : AiMessage()
    data class BalanceCard(val balance: Double, val currency: String, val income: Double, val expense: Double) : AiMessage()
    data class SummaryCard(val period: String, val totalExpense: Double, val totalIncome: Double, val savings: Double, val currency: String) : AiMessage()
    data class CategoryChart(val data: Map<String, Double>, val currency: String, val period: String) : AiMessage()
    data class TopTransactionsCard(val transactions: List<Transaction>, val currency: String) : AiMessage()
    data class BudgetStatusCard(val budgets: List<BudgetStatus>, val currency: String) : AiMessage()
    data class GoalProgressCard(val goals: List<Map<String, Any>>, val currency: String) : AiMessage()
    data class TrendChart(val result: TrendResult, val currency: String, val label: String) : AiMessage()
    data class ForecastCard(val result: ForecastResult, val currency: String) : AiMessage()
    data class HealthScoreCard(val score: HealthScore) : AiMessage()
    data class ComparisonCard(val result: ComparisonResult, val currency: String) : AiMessage()
    data class ConfirmationCard(val request: ConfirmationRequest, val currency: String) : AiMessage()
    data class SuccessCard(val message: String, val amount: Double?, val currency: String?) : AiMessage()
    data class BudgetPlanCard(
        val salary: Double,
        val needs: Double,
        val wants: Double,
        val savings: Double,
        val breakdown: Map<String, Double>,
        val currency: String
    ) : AiMessage()
    data class GoalPlanCard(
        val goalName: String,
        val targetAmount: Double,
        val monthlySaving: Double,
        val targetDate: Long,        // epoch millis
        val monthsToGoal: Int,
        val priority: String,        // "High" | "Medium" | "Low"
        val category: String,
        val currency: String,
        val planId: String = System.currentTimeMillis().toString()
    ) : AiMessage()
    data class QuestionCard(
        val questionId: String,      // unique id to track which question
        val questionText: String,
        val options: List<String>,
        val allowCustom: Boolean = true,
        val emoji: String = "🤔"
    ) : AiMessage()
    data class CategorySelectCard(
        val questionId: String,
        val prompt: String,
        val categories: List<String>,
        val allowCustom: Boolean = true
    ) : AiMessage()
    data class ActionResultCard(
        val success: Boolean,
        val title: String,
        val message: String,
        val actionType: String       // "GOAL_SAVED" | "BUDGET_SAVED"
    ) : AiMessage()
    data class ErrorMessage(val text: String) : AiMessage()
    data class PrivacyNotice(val text: String) : AiMessage()
    object TypingIndicator : AiMessage()
}

data class ConfirmationRequest(
    val type: String,           // "ADD_EXPENSE" | "ADD_INCOME" | "DELETE"
    val amount: Double?,
    val category: String?,
    val note: String?,
    val transactionId: String?  // for delete only
)

