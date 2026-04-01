package com.kishan.trackeasy.ai

object AiResponseBuilder {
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
                val msg = if (tone == "positive") "Awesome! Your total income so far is $currency$inc."
                          else "Your total income for this $period is $currency$inc."
                AiMessage.TextMessage(msg)
            }
            "SAVINGS_RATE" -> {
                val rate = data as? Double ?: 0.0
                val (emoji, msg) = when {
                    rate >= 30 -> "🏆" to "Excellent! You're saving ${rate.toInt()}% — keep it up."
                    rate >= 20 -> "😊" to "Good job! You're saving ${rate.toInt()}% this $period."
                    rate >= 10 -> "📊" to "You're saving ${rate.toInt()}%. Aim for 20%+ for financial health."
                    rate > 0  -> "⚠️" to "Low savings rate of ${rate.toInt()}%. Try to cut some expenses."
                    else      -> "🔴" to "You spent more than you earned this $period. Review your budget."
                }
                AiMessage.TextMessage("$emoji $msg")
            }
            "BUDGET_STATUS" -> {
                if (data is List<*>) {
                    @Suppress("UNCHECKED_CAST")
                    val budgets = data as List<BudgetStatus>
                    if (budgets.isEmpty()) AiMessage.TextMessage("You don't have any active budgets.")
                    else AiMessage.BudgetStatusCard(budgets, currency)
                } else AiMessage.TextMessage("Error loading budgets.")
            }
            "FINANCIAL_HEALTH_SCORE" -> {
                if (data is HealthScore) AiMessage.HealthScoreCard(data)
                else AiMessage.ErrorMessage("Unable to calculate health score.")
            }
            "EXPENSE_FORECAST" -> {
                if (data is ForecastResult) AiMessage.ForecastCard(data, currency)
                else AiMessage.ErrorMessage("Unable to forecast expenses.")
            }
            "SPENDING_TREND" -> {
                if (data is TrendResult) {
                    val label = if (entity.category != null) "Trend for ${entity.category}" else "Overall Spending Trend"
                    AiMessage.TrendChart(data, currency, label)
                } else AiMessage.ErrorMessage("Error fetching spending trend.")
            }
            "COMPARE_PERIODS" -> {
                if (data is ComparisonResult) AiMessage.ComparisonCard(data, currency)
                else AiMessage.ErrorMessage("Error comparing periods.")
            }
            "ADD_EXPENSE" -> {
                if (entity.amount != null) {
                    val req = ConfirmationRequest("ADD_EXPENSE", entity.amount, entity.category ?: "Other", entity.note, null)
                    AiMessage.ConfirmationCard(req, currency)
                } else if (entity.category != null) {
                    AiMessage.TextMessage("How much did you spend on ${entity.category}?")
                } else {
                    AiMessage.TextMessage("How much was the expense? (e.g. 'add 500 for food')")
                }
            }
            "ADD_INCOME" -> {
                if (entity.amount != null) {
                    val req = ConfirmationRequest("ADD_INCOME", entity.amount, entity.category ?: "Salary", entity.note, null)
                    AiMessage.ConfirmationCard(req, currency)
                } else AiMessage.TextMessage("How much income did you receive?")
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
                "• \"Compare this month to last month\""
            )
            FinanceNlpEngine.INTENT_UNKNOWN -> AiMessage.TextMessage("I'm not sure I understood that. You can ask me about your spending, budgets, or ask me to add an expense.")
            else -> AiMessage.TextMessage("I'm still learning how to handle that request.")
        }
    }
}
