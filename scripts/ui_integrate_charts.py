import codecs
import re

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\AnalyticsActivity.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# I want to inject currentPeriodDates into AnalyticsContentWithControls
injection = """    val coroutineScope = rememberCoroutineScope()

    val currentPeriodDates = remember(timeRange) {
        val calStart = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
        when (timeRange) {
            TimeRange.MONTHLY -> {
                calStart.set(Calendar.DAY_OF_MONTH, 1)
                val start = calStart.timeInMillis
                calStart.add(Calendar.MONTH, 1)
                calStart.add(Calendar.DAY_OF_MONTH, -1)
                val end = calStart.timeInMillis
                Pair(start, end)
            }
            TimeRange.YEARLY -> {
                calStart.set(Calendar.DAY_OF_YEAR, 1)
                val start = calStart.timeInMillis
                calStart.add(Calendar.YEAR, 1)
                calStart.add(Calendar.DAY_OF_YEAR, -1)
                val end = calStart.timeInMillis
                Pair(start, end)
            }
            TimeRange.WEEKLY -> {
                calStart.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                val start = calStart.timeInMillis
                calStart.add(Calendar.DAY_OF_YEAR, 6)
                val end = calStart.timeInMillis
                Pair(start, end)
            }
        }
    }
    
    val startingBalanceForPeriod = state.balance - state.periodIncome + state.periodExpense
"""

if "val startingBalanceForPeriod =" not in text:
    text = text.replace("    val coroutineScope = rememberCoroutineScope()\n", injection)

# For Overview Tab (page == 0): Add CumulativeBalanceAreaChart right above OverallFinancialCard
overview_chart = """                        item {
                            CumulativeBalanceAreaChart(
                                transactions = state.transactions,
                                periodStart = currentPeriodDates.first,
                                periodEnd = currentPeriodDates.second,
                                startingBalanceForPeriod = startingBalanceForPeriod,
                                currency = currency,
                                walletColor = walletColor
                            )
                        }
                        item {
"""
if "CumulativeBalanceAreaChart(" not in text:
    text = text.replace("                        item {\n                            OverallFinancialCard(", overview_chart + "                            OverallFinancialCard(")

# For Trends Tab (page == 1): Replace IncomeVsExpenseTrendChart with DayOfWeekRadarChart
trends_replace = r'item \{\s*IncomeVsExpenseTrendChart\([\s\S]*?onBarClick = onSelectLabel\s*\)\s*\}'
trends_new = """item { SectionHeader(title = "Day-of-Week Radar", icon = Icons.Default.Timeline) }
                        item { 
                            DayOfWeekRadarChart(
                                transactions = state.transactions.filter { it.createdAt in currentPeriodDates.first..currentPeriodDates.second },
                                walletColor = walletColor
                            ) 
                        }"""
if "DayOfWeekRadarChart(" not in text:
    text = re.sub(trends_replace, trends_new, text)

# For Categories Tab (page == 2): Replace CategoryPieChart with HorizontalLeaderboardBarChart
categories_replace = r'item \{\s*CategoryPieChart\([\s\S]*?currency = currency\s*\)\s*\}'
categories_new = """item {
                            HorizontalLeaderboardBarChart(
                                categoryBreakdown = state.categoryBreakdown,
                                totalExpense = state.totalExpense,
                                currency = currency
                            )
                        }"""
if "HorizontalLeaderboardBarChart(" not in text:
    text = re.sub(categories_replace, categories_new, text)

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
