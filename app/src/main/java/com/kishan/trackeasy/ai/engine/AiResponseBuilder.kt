package com.kishan.trackeasy.ai.engine

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
object AiResponseBuilder {
    private fun smartText(vararg options: String): String = options.random()

    val proTips = listOf(
        "ðŸ’¡ Pro Tip: Review your subscriptions monthly to save money.",
        "ðŸ’¡ Insight: Track every expenseâ€”small daily leaks sink big ships.",
        "ðŸ’¡ Pro Tip: Try a 'no-spend day' once a week to reset habits.",
        "ðŸ’¡ Pro Tip: Set a monthly budget for 'Food' to easily curb spending.",
        "ðŸ’¡ Insight: Consistently saving 20% of your income ensures great financial health."
    )

    private fun humanPeriod(period: String): String = when(period.lowercase()) {
        "today" -> "Today"
        "yesterday" -> "Yesterday"
        "week", "this week" -> "This Week"
        "last week" -> "Last Week"
        "month", "30 days", "last 30 days" -> "Last 30 Days"
        "this month" -> "This Month"
        "last month" -> "Last Month"
        "year", "this year" -> "This Year"
        "last year" -> "Last Year"
        "all" -> "All Time"
        else -> period.replaceFirstChar { it.uppercase() }
    }

    fun buildResponse(
        intent: String,
        entity: FinanceEntity,
        data: Any?,
        currency: String,
        context: ConversationContext
    ): AiMessage {
        val period = entity.period ?: context.lastPeriod ?: "month"
        val tone = context.mood

        return when (intent) {
            "CHECK_BALANCE" -> {
                if (data is Double) {
                    AiMessage.BalanceCard(data, currency, 0.0, 0.0)
                } else AiMessage.ErrorMessage("Couldn't retrieve your balance right now.")
            }
            "TODAY_SUMMARY", "WEEKLY_REPORT", "MONTHLY_REPORT", "YEARLY_REPORT",
            "LAST_MONTH_REPORT", "LAST_WEEK_REPORT" -> {
                if (data is Map<*, *>) {
                    val inc = data["income"] as? Double ?: 0.0
                    val exp = data["expense"] as? Double ?: 0.0
                    val rp = data["resolvedPeriod"] as? String ?: period
                    AiMessage.SummaryCard(humanPeriod(rp), exp, inc, inc - exp, currency)
                } else AiMessage.ErrorMessage("Couldn't retrieve the summary.")
            }
            "CATEGORY_BREAKDOWN" -> {
                if (data is Map<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    AiMessage.CategoryChart(data as Map<String, Double>, currency, humanPeriod(period))
                } else AiMessage.TextMessage("You have no expenses logged for this period.")
            }
            "TOP_EXPENSES" -> {
                if (data is List<*>) {
                    @Suppress("UNCHECKED_CAST")
                    val txns = data as List<Transaction>
                    if (txns.isEmpty()) AiMessage.TextMessage("No expenses found for this period.")
                    else AiMessage.TopTransactionsCard(txns, currency)
                } else AiMessage.ErrorMessage("No transactions found.")
            }
            "INCOME_SUMMARY" -> {
                val inc = data as? Double ?: 0.0
                val msg = if (tone == "positive") smartText("Awesome! Your total income so far is $currency$inc.", "Great job! You've earned $currency$inc.")
                          else smartText("Your total income for this $period is $currency$inc.", "You made $currency$inc this $period.")
                AiMessage.TextMessage(msg)
            }
            "SAVINGS_RATE" -> {
                val rate = data as? Double ?: 0.0
                val base = smartText("You're saving ${rate.toInt()}%.", "Your current savings rate is ${rate.toInt()}%.")
                val extra = if (rate > 20) " That's an excellent savings margin!" else ""
                val msg = "$base$extra"
                val finalMsg = when {
                    rate >= 30 -> "🏆 $msg Keep it up!"
                    rate >= 20 -> "😊 $msg"
                    rate >= 10 -> "📊 $msg Aim for 20%+ for financial health."
                    rate > 0  -> "⚠️ $msg Try to cut some expenses."
                    else      -> "🔴 You spent more than you earned this $period. Review your budget."
                }
                AiMessage.TextMessage(finalMsg)
            }
            "BUDGET_STATUS" -> {
                if (data is List<*>) {
                    @Suppress("UNCHECKED_CAST")
                    val budgets = data as List<BudgetStatus>
                    if (budgets.isEmpty()) AiMessage.TextMessage("You don't have any active budgets.")
                    else AiMessage.BudgetStatusCard(budgets, currency)
                } else AiMessage.TextMessage("Error loading budgets.")
            }
            "BUDGET_ADVISOR" -> {
                val salary = data as? Double ?: entity.amount ?: 0.0
                if (salary <= 0) {
                    AiMessage.TextMessage(
                        "To give you a budget plan, tell me your monthly income.\n" +
                        "Example: \"My salary is 50000, suggest a budget\""
                    )
                } else {
                    val needs = salary * 0.50
                    val wants = salary * 0.30
                    val savings = salary * 0.20
                    val breakdown = mapOf(
                        "Rent/Housing" to needs * 0.40,
                        "Food" to needs * 0.25,
                        "Transport" to needs * 0.15,
                        "Utilities" to needs * 0.10,
                        "Health" to needs * 0.10,
                        "Entertainment" to wants * 0.40,
                        "Shopping" to wants * 0.35,
                        "Personal" to wants * 0.25,
                        "Savings/Investment" to savings
                    )
                    AiMessage.BudgetPlanCard(salary, needs, wants, savings, breakdown, currency)
                }
            }
            "FINANCIAL_HEALTH_SCORE" -> {
                if (data is HealthScore) AiMessage.HealthScoreCard(data)
                else AiMessage.ErrorMessage("Unable to calculate health score.")
            }
            "EXPENSE_FORECAST" -> {
                val forecastData = data as? Map<*, *>
                val forecast = forecastData?.get("forecast") as? ForecastResult
                    ?: data as? ForecastResult
                if (forecast != null) {
                    AiMessage.ForecastCard(forecast, currency)
                } else {
                    AiMessage.ErrorMessage("Unable to forecast expenses.")
                }
            }
            "SPENDING_TREND" -> {
                if (data is TrendResult) {
                    val label = if (entity.category != null) "Trend for ${entity.category}" else "Overall Spending Trend"
                    AiMessage.TrendChart(data, currency, label)
                } else AiMessage.ErrorMessage("Error fetching spending trend.")
            }
            "COMPARE_PERIODS" -> {
                val mapData = data as? Map<*, *>
                val comparison = mapData?.get("comparison") as? ComparisonResult
                    ?: data as? ComparisonResult
                if (comparison != null) AiMessage.ComparisonCard(comparison, currency)
                else AiMessage.ErrorMessage("Error comparing periods.")
            }
            "ADD_EXPENSE" -> {
                when {
                    entity.amount != null && entity.category != null -> {
                        val req = ConfirmationRequest("ADD_EXPENSE", entity.amount, entity.category, entity.note, null)
                        AiMessage.ConfirmationCard(req, currency)
                    }
                    entity.amount != null -> {
                        val req = ConfirmationRequest("ADD_EXPENSE", entity.amount, "Other", entity.note, null)
                        AiMessage.ConfirmationCard(req, currency)
                    }
                    entity.category != null -> {
                        AiMessage.TextMessage("How much did you spend on ${entity.category}?")
                    }
                    else -> {
                        AiMessage.TextMessage(
                            "Sure! Tell me the amount and category.\n" +
                            "Example: \"spent 500 on food\" or \"paid 1200 for electricity\""
                        )
                    }
                }
            }
            "ADD_INCOME" -> {
                when {
                    entity.amount != null && entity.category != null -> {
                        val req = ConfirmationRequest("ADD_INCOME", entity.amount, entity.category, entity.note, null)
                        AiMessage.ConfirmationCard(req, currency)
                    }
                    entity.amount != null -> {
                        val req = ConfirmationRequest("ADD_INCOME", entity.amount, "Salary", entity.note, null)
                        AiMessage.ConfirmationCard(req, currency)
                    }
                    else -> {
                        AiMessage.TextMessage(
                            "How much income did you receive?\n" +
                            "Example: \"received 50000 salary\" or \"earned 15000 freelance\""
                        )
                    }
                }
            }
            "GREETING" -> AiMessage.TextMessage(
                "Hello! 👋 I'm your TrackEasy AI assistant. " +
                "I can help you log expenses, track budgets, and analyze your financial health.\n\n" +
                "How can I help you today?"
            )
            "HELP" -> AiMessage.TextMessage(
                "Here are some things you can ask me:\n\n" +
                "• \"Add 500 for food\"\n" +
                "• \"What did I spend today?\"\n" +
                "• \"Monthly report\"\n" +
                "• \"Category breakdown\"\n" +
                "• \"Show my top expenses\"\n" +
                "• \"How are my budgets doing?\"\n" +
                "• \"What's my financial health score?\"\n" +
                "• \"Compare this month to last month\"\n" +
                "• \"Spending trend\"\n" +
                "• \"Suggest a budget for my salary\"\n" +
                "• \"Give me a full AI report\"\n" +
                "• \"Predict next month expenses\"\n" +
                "• \"Motivate me\""
            )
            "MOTIVATIONAL_MESSAGE" -> {
                val tips = listOf(
                    "💪 Every rupee saved today is freedom tomorrow. Track your spending consistently — you're already ahead of 90% of people who don't!",
                    "🌟 Small wins add up! Even saving 5% of your income can grow into a life-changing amount over time.",
                    "🎯 Set a no-spend day this week. Challenge yourself — you'll be surprised how little you actually need!",
                    "📊 Review your subscriptions monthly. Cancel ones you haven't used in 30 days — that's money back in your pocket.",
                    "🏆 The 50/30/20 rule: 50% needs, 30% wants, 20% savings. Even aiming for it makes a difference!",
                    "💡 Before buying anything, wait 24 hours. If you still want it tomorrow, it might be worth it.",
                    "🔥 You're already tracking your finances — that puts you ahead! Keep going, consistency beats perfection."
                )
                AiMessage.TextMessage(tips.random())
            }
            "NO_SPEND_DAYS" -> {
                val days = data as? Int ?: 0
                val msg = if (days > 0) "You had $days no-spend days this ${humanPeriod(period)}. Great job keeping your wallet closed! ðŸŽ‰" 
                          else "You didn't have any no-spend days this ${humanPeriod(period)}. Every day had some expense."
                AiMessage.TextMessage(msg)
            }
            "AVERAGE_DAILY_SPEND" -> {
                val avg = data as? Double ?: 0.0
                val formatted = com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(avg)
                AiMessage.TextMessage("Your average daily spend for this ${humanPeriod(period)} is $currency$formatted. ðŸ“Š")
            }
            "LARGEST_INCOME" -> AiMessage.TextMessage("I can find your biggest earnings. Try: \"What's my largest income this month?\"")
            "RECURRING_STATUS" -> AiMessage.TextMessage("I can check your recurring payments. This feature reads from your scheduled transactions.")
            "UPCOMING_BILLS" -> AiMessage.TextMessage("I can check for upcoming bills from your recurring transactions.")
            "CATEGORY_LIMIT_WARNING" -> AiMessage.TextMessage("I can warn you about budget limits. Try: \"Show budget status\" to see which categories are close to their limit.")
            "INCOME_VS_EXPENSE" -> AiMessage.TextMessage("I can compare your income vs expenses. Try: \"Monthly report\" for a full breakdown.")
            "DELETE_TRANSACTION" -> AiMessage.TextMessage("To delete a transaction, please go to your Transactions page and swipe to delete the entry you'd like to remove.")
            "TRANSACTION_SEARCH" -> AiMessage.TextMessage("I can search your transactions! Try: \"Find food expenses\" or \"Show transactions over 1000\".")
            "GOAL_PROGRESS" -> AiMessage.TextMessage("I can check your savings goals! Visit the Goals section to see your progress towards each target.")
            FinanceNlpEngine.INTENT_UNKNOWN -> {
                val exampleText = if (context.history.isEmpty()) {
                    "Here are things you can ask me: 'Add 500 for food', 'Show budget status', or 'Weekly report'."
                } else {
                    smartText(
                        "I'm not exactly sure what you mean. Try 'Monthly report' or 'Add income 1000'.",
                        "Could you rephrase that? You can always say 'Help' for a list of commands.",
                        "Here are some examples: 'What did I spend today?' or 'Spending trend'."
                    )
                }
                AiMessage.TextMessage(exampleText)
            }
            else -> AiMessage.TextMessage("I'm still learning how to handle that request.")
        }
    }
}
