package com.kishan.trackeasy.ai.model

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
class ConversationContext {
    val history: ArrayDeque<Turn> = ArrayDeque(12)
    var lastIntent: String? = null
    var lastEntity: FinanceEntity? = null
    var lastPeriod: String? = null
    var lastCategory: String? = null
    var lastAmount: Double? = null
    var conversationStreak: Int = 0
    var mood: String = "neutral"  // "positive"|"negative"|"neutral"
    var planningState: PlanningState = PlanningState.None

    // Multi-turn planning state
    sealed class PlanningState {
        object None : PlanningState()

        data class GoalPlanning(
            val goalName: String? = null,
            val targetAmount: Double? = null,
            val targetMonths: Int? = null,
            val priority: String? = null,
            val category: String? = null,
            val currentStep: String = "NAME"  // NAME -> AMOUNT -> TIMELINE -> PRIORITY -> CONFIRM
        ) : PlanningState() {
            fun nextMissingStep(): String {
                if (goalName == null) return "NAME"
                if (targetAmount == null) return "AMOUNT"
                if (targetMonths == null) return "TIMELINE"
                if (priority == null) return "PRIORITY"
                return "CONFIRM"
            }
            fun isComplete(): Boolean = goalName != null && targetAmount != null
                    && targetMonths != null && priority != null
        }

        data class BudgetPlanning(
            val category: String? = null,
            val limitAmount: Double? = null,
            val currentStep: String = "CATEGORY"  // CATEGORY -> AMOUNT -> CONFIRM
        ) : PlanningState() {
            fun nextMissingStep(): String {
                if (category == null) return "CATEGORY"
                if (limitAmount == null) return "AMOUNT"
                return "CONFIRM"
            }
            fun isComplete(): Boolean = category != null && limitAmount != null
        }
    }

    data class Turn(val role: String, val text: String, val intent: String?)

    fun addTurn(role: String, text: String, intent: String? = null) {
        if (history.size >= 12) {
            history.removeFirst()
        }
        history.addLast(Turn(role, text, intent))
    }

    fun resolveFollowUp(newEntity: FinanceEntity, newIntent: String? = null): FinanceEntity {
        // Don't inherit context for transactional intents
        val isTransactional = newIntent in listOf("ADD_EXPENSE", "ADD_INCOME", "DELETE_TRANSACTION")
        if (isTransactional) return newEntity

        var resolvedPeriod = newEntity.period
        var resolvedCategory = newEntity.category
        if (resolvedPeriod == null && lastPeriod != null) resolvedPeriod = lastPeriod
        if (resolvedCategory == null && lastCategory != null) resolvedCategory = lastCategory
        return newEntity.copy(period = resolvedPeriod, category = resolvedCategory)
    }

    fun detectMood(input: String): String {
        val lower = input.lowercase()
        val negative = listOf("bad", "waste", "too much", "worried", "stress",
            "broke", "debt", "overspent", "over budget", "negative", "terrible")
        val positive = listOf("good", "great", "happy", "saved", "under budget",
            "awesome", "excellent", "fantastic", "profit", "surplus", "goal met")
        val negHits = negative.count { lower.contains(it) }
        val posHits = positive.count { lower.contains(it) }
        return when {
            posHits > negHits -> "positive"
            negHits > posHits -> "negative"
            else -> "neutral"
        }
    }

    fun resetPlanning() {
        planningState = PlanningState.None
    }
}


