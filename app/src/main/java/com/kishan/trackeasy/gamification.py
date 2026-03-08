import codecs
import re

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\viewmodel\AnalyticsViewModel.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# Add streak calculation right after dailySummaries
streak_logic = """
        val dailySummaries = calculateDailySummaries(transactions)
        
        var currentStreak = 0
        val today = LocalDate.now(ZoneId.systemDefault())
        val earliestDate = dailySummaries.keys.minOrNull() ?: today
        var d = today
        while (!d.isBefore(earliestDate)) {
            val dailyExpense = dailySummaries[d]?.totalExpense ?: 0.0
            if (dailyExpense == 0.0) {
                currentStreak++
            } else {
                break
            }
            d = d.minusDays(1)
        }
"""
text = re.sub(r'\s*val dailySummaries = calculateDailySummaries\(transactions\)', streak_logic, text)

# Pass currentStreak and timeRange to generateInsights
text = text.replace("noSpendDays", "noSpendDays,\n                        currentStreak,\n                        timeRange")

# Update generateInsights signature
old_sig = """    private fun generateInsights(
            income: Double,
            expense: Double,
            savingsRate: Double,
            momChange: Double,
            topCategory: CategoryBreakdown,
            overspendPercent: Double,
            currentTopAmount: Double,
            prevTopAmount: Double,
            noSpendDays: Int
    ): List<Insight>"""
new_sig = """    private fun generateInsights(
            income: Double,
            expense: Double,
            savingsRate: Double,
            momChange: Double,
            topCategory: CategoryBreakdown,
            overspendPercent: Double,
            currentTopAmount: Double,
            prevTopAmount: Double,
            noSpendDays: Int,
            currentStreak: Int,
            timeRange: TimeRange
    ): List<Insight>"""
text = text.replace(old_sig, new_sig)

# Add streak and projection insights inside generateInsights
insights_addition = """
        if (currentStreak >= 3) {
            insights.add(Insight("🔥 You are on a $currentStreak-day no-spend streak!", true))
        }

        if (timeRange is TimeRange.MONTHLY) {
            val today = LocalDate.now(ZoneId.systemDefault())
            val daysInMonth = java.time.YearMonth.from(today).lengthOfMonth()
            val currentDay = today.dayOfMonth
            if (currentDay in 1 until daysInMonth) {
                val avgDailySpend = expense / currentDay
                val projectedSpend = expense + avgDailySpend * (daysInMonth - currentDay)
                if (income > 0 && projectedSpend > income) {
                    insights.add(Insight("🚨 Projected spend (₹${projectedSpend.toInt()}) exceeds income! Slow down.", false))
                } else if (expense > 0) {
                    insights.add(Insight("💡 Projected spend for this month: ₹${projectedSpend.toInt()}", true))
                }
            }
        }
        
        return insights
"""
text = re.sub(r'\s*return insights\s*\}', insights_addition + "    }", text)

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
