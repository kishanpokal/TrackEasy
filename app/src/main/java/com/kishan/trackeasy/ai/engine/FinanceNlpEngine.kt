package com.kishan.trackeasy.ai.engine

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import kotlin.math.min

class FinanceNlpEngine {

    companion object {
        const val INTENT_UNKNOWN = "INTENT_UNKNOWN"
    }

    var conversationContextRef: ConversationContext? = null

    private val masterCategories =
            listOf(
                            "Food",
                            "Transport",
                            "Shopping",
                            "Health",
                            "Entertainment",
                            "Utilities",
                            "Rent",
                            "Fuel",
                            "Gym",
                            "Education",
                            "Travel",
                            "Clothing",
                            "Electronics",
                            "Other",
                            "Salary",
                            "Freelance",
                            "Business",
                            "Investment",
                            "Gift",
                            "Bonus"
                    )
                    .map { it.lowercase() }

    private fun stem(token: String): String {
        var word = token

        if (word.endsWith("ies")) word = word.dropLast(3) + "y"
        else if (word.endsWith("es")) word = word.dropLast(2)
        else if (word.endsWith("s") && !word.endsWith("ss")) word = word.dropLast(1)

        if (word.endsWith("ing")) word = word.dropLast(3)
        else if (word.endsWith("ed")) word = word.dropLast(2)

        return word
    }

    fun tokenize(input: String): List<String> {
        val sanitized = input.lowercase().replace(Regex("[^a-z0-9\\s₹$.]"), "")
        val tokens = sanitized.split(Regex("\\s+")).filter { it.isNotBlank() }
        return tokens.map { stem(it) }
    }

    fun normalize(input: String): String {
        val typos =
                mapOf(
                        "expnese" to "expense",
                        "incme" to "income",
                        "balence" to "balance",
                        "spnd" to "spend",
                        "budgt" to "budget",
                        "weeky" to "weekly",
                        "montly" to "monthly",
                        "anlytics" to "analytics",
                        "transction" to "transaction",
                        "recieve" to "receive",
                        "categry" to "category",
                        "totl" to "total",
                        "savng" to "saving",
                        "reprot" to "report",
                        "sumarry" to "summary",
                        "overiew" to "overview",
                        "balnce" to "balance",
                        "yealy" to "yearly",
                        "expence" to "expense",
                        "inccome" to "income",
                        "balace" to "balance",
                        "speding" to "spending",
                        "bdget" to "budget",
                        "anual" to "annual",
                        "forcast" to "forecast",
                        "transation" to "transaction",
                        "cateory" to "category",
                        "reciept" to "receipt",
                        "recuring" to "recurring",
                        "predct" to "predict",
                        "finacial" to "financial",
                        "helth" to "health",
                        "analsis" to "analytics"
                )
        val synonyms =
                mapOf(
                        "spent" to "expense",
                        "paid" to "expense",
                        "bought" to "expense",
                        "purchased" to "expense",
                        "used" to "expense",
                        "gave" to "expense",
                        "charged" to "expense",
                        "debited" to "expense",
                        "withdrew" to "expense",
                        "earned" to "income",
                        "received" to "income",
                        "got" to "income",
                        "credited" to "income",
                        "gained" to "income",
                        "deposited" to "income",
                        "transferred" to "income",
                        "show" to "query",
                        "display" to "query",
                        "tell" to "query",
                        "give" to "query",
                        "what" to "query",
                        "how much" to "query",
                        "add" to "add",
                        "log" to "add",
                        "record" to "add",
                        "create" to "add",
                        "save" to "add",
                        "enter" to "add",
                        "delete" to "delete",
                        "remove" to "delete",
                        "cancel" to "delete",
                        "week" to "weekly",
                        "7 days" to "weekly",
                        "past week" to "weekly",
                        "last 7" to "weekly",
                        "this week" to "weekly",
                        "month" to "monthly",
                        "30 days" to "monthly",
                        "past month" to "monthly",
                        "this month" to "monthly",
                        "year" to "yearly",
                        "annual" to "yearly",
                        "365 days" to "yearly",
                        "this year" to "yearly",
                        "today" to "today",
                        "now" to "today",
                        "current day" to "today",
                        "yesterday" to "yesterday",
                        "last day" to "yesterday"
                )

        var normalized = input.lowercase()

        synonyms.forEach { (k, v) -> normalized = normalized.replace(Regex("\\b$k\\b"), " $v ") }

        val words = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
        val corrected =
                words.map { w ->
                    var word = w
                    typos.forEach { (misspelled, correct) ->
                        if (editDistance(word, misspelled) <= 1) {
                            word = correct
                        }
                    }
                    word
                }
        return corrected.joinToString(" ")
    }

    private fun editDistance(word1: String, word2: String): Int {
        val dp = Array(word1.length + 1) { IntArray(word2.length + 1) }
        for (i in 0..word1.length) {
            for (j in 0..word2.length) {
                if (i == 0) dp[i][j] = j
                else if (j == 0) dp[i][j] = i
                else if (word1[i - 1] == word2[j - 1]) dp[i][j] = dp[i - 1][j - 1]
                else dp[i][j] = 1 + min(dp[i][j - 1], min(dp[i - 1][j], dp[i - 1][j - 1]))
            }
        }
        return dp[word1.length][word2.length]
    }

    fun extractEntities(input: String): FinanceEntity {
        val lower = input.lowercase()
        
        var period: String? = null
        if (lower.contains("mtd") || lower.contains("this month") || lower.contains("month")) period = "this month"
        else if (lower.contains("ytd") || lower.contains("year to date") || lower.contains("this year") || lower.contains("annual")) period = "this year"
        else if (lower.contains("so far this month")) period = "this month"
        else if (lower.contains("today") || lower.contains("now")) period = "today"
        else if (lower.contains("yesterday")) period = "yesterday"
        else if (lower.contains("last week")) period = "last week"
        else if (lower.contains("week") || lower.contains("this week")) period = "this week"
        else if (lower.contains("last month")) period = "last month"
        else if (lower.contains("last year")) period = "last year"
        else if (lower.contains("all") || lower.contains("total") || lower.contains("overall") || lower.contains("complete") || lower.contains("entire") || lower.contains("full") || lower.contains("everything")) period = "all"
        else {
            val relDayMap = mapOf(
                "last friday" to "this week", "last monday" to "this week", "last tuesday" to "this week",
                "last wednesday" to "this week", "last thursday" to "this week", "last saturday" to "this week",
                "last sunday" to "this week", "this monday" to "this week", "end of month" to "this month",
                "start of month" to "this month", "this quarter" to "this month", "beginning of month" to "this month"
            )
            relDayMap.forEach { (phrase, p) -> if (lower.contains(phrase)) period = p }
        }

        val lastNDays = Regex("last\\s+(\\d+)\\s+days?").find(lower)
        if (period == null && lastNDays != null) {
            period = "last_${lastNDays.groupValues[1]}_days"
        }
        
        if (period == null && (lower.contains("30 days") || lower.contains("last 30 days"))) {
            period = "last 30 days"
        }

        var amount: Double? = null
        var currency: String? = null

        val shortRegex = Regex("(\\d+(?:,\\d+)*(?:\\.\\d+)?)\\s*(k|lakh|lac|l|m)(?![a-z])", RegexOption.IGNORE_CASE)
        val shortMatch = shortRegex.find(lower)
        if (shortMatch != null) {
            val numStr = shortMatch.groupValues[1].replace(",", "")
            val num = numStr.toDoubleOrNull()
            val suffix = shortMatch.groupValues[2].lowercase()
            if (num != null) {
                amount = when (suffix) {
                    "k" -> num * 1000
                    "l", "lac", "lakh" -> num * 100000
                    "m" -> num * 1000000
                    else -> num
                }
            }
            val currencyRegex = Regex("([₹\\$€£])")
            val currMatch = currencyRegex.find(lower)
            if (currMatch != null) {
                currency = currMatch.groupValues[1]
            }
        } else {
            val regex = Regex("([₹\\$€£])?\\s*(\\d+(?:,\\d+)*(?:\\.\\d+)?)")
            val match = regex.find(lower)
            if (match != null) {
                currency = match.groupValues[1].takeIf { it.isNotBlank() }
                amount = match.groupValues[2].replace(",", "").toDoubleOrNull()
            }
        }



        var category: String? = null
        val words = lower.split(Regex("\\s+"))
        for (w in words) {
            val matched = masterCategories.find { editDistance(it, w) <= 2 && w.length >= 3 }
            if (matched != null) {
                category = matched.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                break
            }
        }

        if (amount == null) {
            val compositeMap = mapOf(
                "two and a half thousand" to 2500.0, "one and a half thousand" to 1500.0,
                "quarter lakh" to 25000.0, "half lakh" to 50000.0, "one lakh" to 100000.0
            )
            compositeMap.forEach { (phrase, num) -> if (lower.contains(phrase)) amount = num }
        }

        val transactionType: String? =
                if (lower.contains("expense") ||
                                lower.contains("spent") ||
                                lower.contains("paid") ||
                                lower.contains("bought") ||
                                lower.contains("charged") ||
                                lower.contains("debited") ||
                                lower.contains("withdrew")
                )
                        "expense"
                else if (lower.contains("income") ||
                                lower.contains("earned") ||
                                lower.contains("got") ||
                                lower.contains("received") ||
                                lower.contains("deposited") ||
                                lower.contains("credited") ||
                                lower.contains("transferred")
                )
                        "income"
                else null

        val notePatterns = listOf("for ", "towards ", "because ", "at ")
        var note: String? = null
        for (pattern in notePatterns) {
            val idx = lower.indexOf(pattern)
            if (idx != -1) {
                val candidate = lower.substring(idx + pattern.length).trim()
                val periodWords = setOf("today","yesterday","week","month","year","now","last","this")
                val firstWord = candidate.split(" ").firstOrNull() ?: ""
                if (firstWord !in periodWords && candidate.length > 2) {
                    note = candidate.split(Regex("\\s+(on|for|at|last|this|today|week|month)\\s+")).first().trim()
                    break
                }
            }
        }

        return FinanceEntity(amount, currency, category, period, transactionType, period, note)
    }

    data class IntentDef(
            val name: String,
            val exactPhrases: List<String>,
            val keywords: List<String>,
            val synonyms: List<String> = emptyList()
    )

    private val intents =
            listOf(
                    IntentDef(
                            "FULL_AI_REPORT",
                            listOf("full ai report", "detailed report", "comprehensive report", "give me a full ai report"),
                            listOf("full", "ai", "comprehensive"),
                            listOf("report", "analysis", "summary")
                    ),
                    IntentDef(
                            "ADD_EXPENSE",
                            listOf("added expense", "log expense", "expense"),
                            listOf("add", "expense", "log"),
                            listOf("spent", "bought", "paid", "purchased")
                    ),
                    IntentDef(
                            "ADD_INCOME",
                            listOf("salary credited", "added income", "log income", "income"),
                            listOf("add", "income", "log"),
                            listOf("received", "earned", "got")
                    ),
                    IntentDef(
                            "CHECK_BALANCE",
                            listOf(
                                    "how much do i have",
                                    "current balance",
                                    "total money",
                                    "what's left"
                            ),
                            listOf("balance", "wallet")
                    ),
                    IntentDef(
                            "TODAY_SUMMARY",
                            listOf(
                                    "what did i spend today",
                                    "today report",
                                    "today's summary",
                                    "today's expenses"
                            ),
                            listOf("today")
                    ),
                    IntentDef(
                            "WEEKLY_REPORT",
                            listOf(
                                    "week report",
                                    "week summary",
                                    "weekly spending",
                                    "this week",
                                    "weekly report"
                            ),
                            listOf("weekly", "week")
                    ),
                    IntentDef(
                            "MONTHLY_REPORT",
                            listOf(
                                    "month report",
                                    "month summary",
                                    "monthly spending",
                                    "this month",
                                    "monthly report",
                                    "month report"
                            ),
                            listOf("monthly", "month", "month")
                    ),
                    IntentDef(
                            "YEARLY_REPORT",
                            listOf(
                                    "year report",
                                    "year summary",
                                    "annual spending",
                                    "this year",
                                    "annual",
                                    "yearly report"
                            ),
                            listOf("yearly", "year", "annual")
                    ),
                    IntentDef(
                            "CATEGORY_BREAKDOWN",
                            listOf(
                                    "where did i spend",
                                    "most spent",
                                    "by category",
                                    "show chart",
                                    "chart on all data",
                                    "full data chart",
                                    "chart for full data",
                                    "make chart"
                            ),
                            listOf("category", "breakdown", "categories", "chart", "graph", "pie")
                    ),
                    IntentDef(
                            "TOP_EXPENSES",
                            listOf(
                                    "biggest expense",
                                    "highest expense",
                                    "top expenses",
                                    "most expensive",
                                    "largest transaction"
                            ),
                            listOf("top", "biggest", "highest")
                    ),
                    IntentDef(
                            "INCOME_SUMMARY",
                            listOf("how much earned", "total income", "income this month"),
                            listOf("income", "earnings")
                    ),
                    IntentDef(
                            "SAVINGS_RATE",
                            listOf("saving rate", "how much saved", "net savings"),
                            listOf("savings", "saved", "rate")
                    ),
                    IntentDef(
                            "BUDGET_STATUS",
                            listOf(
                                    "budget status",
                                    "am i over budget",
                                    "budget left",
                                    "remaining budget",
                                    "limit"
                            ),
                            listOf("budget", "status", "limit", "remaining")
                    ),
                    IntentDef(
                            "GOAL_PROGRESS",
                            listOf("savings goal", "how close am i", "goal progress"),
                            listOf("goal", "goals", "target", "progress")
                    ),
                    IntentDef(
                            "COMPARE_PERIODS",
                            listOf("more than last", "less than last", "compare", "versus"),
                            listOf("compare", "vs", "versus", "difference", "change")
                    ),
                    IntentDef(
                            "NO_SPEND_DAYS",
                            listOf("no spend", "clean days", "zero expense days", "clean day"),
                            listOf("streak", "zero")
                    ),
                    IntentDef(
                            "AVERAGE_DAILY_SPEND",
                            listOf("daily average", "per day", "average spending", "daily spend"),
                            listOf("average", "daily", "per")
                    ),
                    IntentDef(
                            "LARGEST_INCOME",
                            listOf(
                                    "biggest income",
                                    "highest income",
                                    "largest earning",
                                    "most earned",
                                    "top income"
                            ),
                            listOf("biggest", "highest")
                    ),
                    IntentDef(
                            "TRANSACTION_SEARCH",
                            listOf("look for", "show me", "transactions with", "where is", "find"),
                            listOf("find", "search", "show")
                    ),
                    IntentDef(
                            "DELETE_TRANSACTION",
                            listOf("cancel transaction", "wrong entry", "delete last", "undo"),
                            listOf("delete", "remove", "undo", "cancel")
                    ),
                    IntentDef(
                            "RECURRING_STATUS",
                            listOf("auto payments", "repeat payments", "recurring payments"),
                            listOf("recurring", "subscriptions", "scheduled")
                    ),
                    IntentDef(
                            "UPCOMING_BILLS",
                            listOf(
                                    "bills due",
                                    "next payment",
                                    "coming up",
                                    "scheduled payment",
                                    "next scheduled"
                            ),
                            listOf("upcoming", "due", "next")
                    ),
                    IntentDef(
                            "SPENDING_TREND",
                            listOf("going up", "going down", "spending trend", "trend"),
                            listOf("trend", "trending", "increasing", "decreasing", "pattern")
                    ),
                    IntentDef(
                            "FINANCIAL_HEALTH_SCORE",
                            listOf("financial health", "how am i doing", "overall score"),
                            listOf("health", "score", "overall", "performance")
                    ),
                    IntentDef(
                            "MOTIVATIONAL_MESSAGE",
                            listOf(
                                    "how to save",
                                    "help me save",
                                    "motivate me",
                                    "give me a saving tip"
                            ),
                            listOf("motivate", "encourage", "advice", "tip", "suggestion")
                    ),
                    IntentDef(
                            "EXPENSE_FORECAST",
                            listOf(
                                    "next month",
                                    "how much will i spend",
                                    "predict next",
                                    "forecast"
                            ),
                            listOf("forecast", "predict", "estimate")
                    ),
                    IntentDef(
                            "CATEGORY_LIMIT_WARNING",
                            listOf(
                                    "close to limit",
                                    "almost over",
                                    "budget warning",
                                    "overspending"
                            ),
                            listOf("warning", "alert", "close")
                    ),
                    IntentDef(
                            "INCOME_VS_EXPENSE",
                            listOf("income vs expense", "balance sheet", "more income or expense"),
                            listOf("net", "profit", "loss")
                    ),
                    IntentDef(
                            "HELP",
                            listOf(
                                    "what can you do",
                                    "how to use",
                                    "commands",
                                    "features",
                                    "guide",
                                    "help",
                                    "help me"
                            ),
                            listOf("help", "commands", "features", "guide")
                    ),
                    IntentDef(
                            "GREETING",
                            listOf("hey", "hi", "hello", "good morning", "good evening", "good afternoon", "greetings"),
                            listOf("hi", "hello", "hey", "greetings")
                    ),
                    IntentDef(
                            "BUDGET_ADVISOR",
                            listOf(
                                    "how much should i spend", "suggest a budget", "suggest budget",
                                    "create a budget", "create budget", "budget plan",
                                    "budget advice", "budget recommendation", "recommend budget",
                                    "how should i budget", "how to allocate", "how to distribute",
                                    "50 30 20", "my salary is", "my income is", "i earn"
                            ),
                            listOf("allocate", "distribute", "advisor"),
                            listOf("budget plan", "budget advice", "salary budget")
                    ),
                    IntentDef(
                            "FULL_AI_REPORT",
                            listOf(
                                    "full report", "complete report", "full analysis",
                                    "ai report", "detailed report", "generate report",
                                    "monthly analysis", "full monthly", "deep analysis",
                                    "comprehensive report", "analyze my month", "analyze this month"
                            ),
                            listOf("comprehensive", "detailed", "analyze"),
                            listOf("full report", "complete analysis", "deep analysis")
                    ),
                    IntentDef(
                            "GOAL_PLAN",
                            listOf(
                                    "i want to buy", "plan to buy", "save for",
                                    "saving for", "plan for buying", "help me plan",
                                    "want to save for", "goal plan", "create a goal",
                                    "make a plan", "plan a purchase", "purchase plan",
                                    "i want to save", "saving plan", "help me save for",
                                    "plan to save", "make plan for", "make a goal",
                                    "set a goal", "new goal", "add goal",
                                    "i need to buy", "planning to buy", "how to save for"
                            ),
                            listOf("plan", "goal", "buy", "purchase", "save"),
                            listOf("want to buy", "save for", "planning", "purchase plan", "goal plan")
                    ),
                    IntentDef(
                            "BUDGET_CREATE",
                            listOf(
                                    "create a budget", "set a budget", "make a budget",
                                    "add a budget", "new budget", "set budget for",
                                    "create budget for", "budget for food", "budget for transport",
                                    "set spending limit", "spending limit", "limit my spending",
                                    "set limit for", "monthly limit", "make budget plan",
                                    "set budget limit", "add budget for"
                            ),
                            listOf("create", "set", "limit", "new"),
                            listOf("create budget", "set budget", "budget limit", "spending limit", "new budget")
                    )
            )

    fun classifyIntent(input: String): String {
        val originalText = input.lowercase()
        val normalized = normalize(input)
        val tokens = tokenize(normalized)

        var bestIntent = INTENT_UNKNOWN
        var bestScore = 0

        for (intent in intents) {
            var score = 0

            // Tier 1: Exact phrase
            for (phrase in intent.exactPhrases) {
                if (originalText.contains(phrase) || normalized.contains(phrase)) score += 25
            }

            // Tier 2: Position-aware keyword scoring
            for (kw in intent.keywords) {
                val idx = tokens.indexOf(stem(kw))
                if (idx != -1) score += if (idx < 3) 12 else 7
            }

            // Tier 3: Synonym scoring
            for (syn in intent.synonyms) {
                if (originalText.contains(syn)) score += 8
            }

            // Tier 4: Negative penalty for conflicting signals
            if (intent.name == "ADD_EXPENSE") {
                if (originalText.contains("income") || originalText.contains("earned") ||
                    originalText.contains("received") || originalText.contains("salary")) score -= 20
            }
            if (intent.name == "ADD_INCOME") {
                if (originalText.contains("spent") || originalText.contains("expense") ||
                    originalText.contains("paid") || originalText.contains("bought")) score -= 20
            }
            if (intent.name == "WEEKLY_REPORT") {
                if (originalText.contains("month") && !originalText.contains("week")) score -= 10
            }
            if (intent.name == "MONTHLY_REPORT") {
                if (originalText.contains("week") && !originalText.contains("month")) score -= 10
            }

            // Tier 5: Context boost
            if (intent.name == conversationContextRef?.lastIntent &&
                tokens.any { it in listOf("week", "month", "year", "today", "yesterday") }) {
                score += 5
            }

            if (score > bestScore) {
                bestScore = score
                bestIntent = intent.name
            }
        }

        if (bestScore < 8 && conversationContextRef?.lastIntent != null) {
            val lastIntent = conversationContextRef!!.lastIntent!!
            val reportIntents = setOf("MONTHLY_REPORT", "WEEKLY_REPORT", "CATEGORY_BREAKDOWN",
                "SPENDING_TREND", "BUDGET_STATUS", "TODAY_SUMMARY", "YEARLY_REPORT")
            val hasContextualToken = tokens.any { t ->
                t in listOf("week","month","year","today","yesterday","food","transport",
                    "health","rent","gym","education","shopping","entertainment")
            }
            if (lastIntent in reportIntents && hasContextualToken) return lastIntent
        }

        return if (bestScore >= 8) bestIntent else INTENT_UNKNOWN
    }
}

