import codecs
import re

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\AnalyticsActivity.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# Make sure imports are present
if "import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset" not in text:
    text = text.replace("import androidx.compose.material3.*", "import androidx.compose.material3.*\nimport androidx.compose.material3.TabRowDefaults.tabIndicatorOffset")


# 1. Update AnalyticsContentWithControls to use Tabbed Layout
tabbed_content = """@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsContentWithControls(
        state: AnalyticsUiState,
        currency: String,
        walletColor: Color,
        timeRange: TimeRange,
        onTimeRangeChange: (TimeRange) -> Unit,
        selectedLabel: String?,
        onSelectLabel: (String?) -> Unit,
        onDateClick: (LocalDate) -> Unit
) {
    val tabs = listOf("Overview", "Trends", "Categories")
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black) // Moody, true black aesthetic
    ) {
        androidx.compose.material3.PrimaryScrollableTabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = Color.Black,
            contentColor = Color.White,
            indicator = { tabPositions ->
                androidx.compose.material3.TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(tabPositions[pagerState.currentPage]),
                    color = walletColor
                )
            },
            divider = {}
        ) {
            tabs.forEachIndexed { index, title ->
                androidx.compose.material3.Tab(
                    selected = pagerState.currentPage == index,
                    onClick = {
                        coroutineScope.launch { pagerState.animateScrollToPage(index) }
                    },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Medium,
                            color = if (pagerState.currentPage == index) Color.White else Color.Gray
                        )
                    }
                )
            }
        }

        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                when (page) {
                    0 -> { // Overview
                        item { TimeRangeSelector(selectedRange = timeRange, onRangeSelected = onTimeRangeChange) }
                        item {
                            OverallFinancialCard(
                                balance = state.balance,
                                totalIncome = state.totalIncome,
                                totalExpense = state.totalExpense,
                                monthlyIncome = state.periodIncome,
                                monthlyExpense = state.periodExpense,
                                savingsRate = state.savingsRate,
                                currency = currency,
                                walletColor = walletColor,
                                healthScore = state.healthScore
                            )
                        }
                        item { InsightsSection(insights = state.insights, walletColor = walletColor) }
                        // Keep Transaction Calendar here for now
                        item {
                            SectionHeader(title = "Transaction Calendar", icon = Icons.Default.CalendarMonth)
                            Spacer(modifier = Modifier.height(8.dp))
                            TransactionCalendar(dailySummaries = state.dailySummaries, onDateClick = onDateClick)
                        }
                    }
                    1 -> { // Trends
                        item { TimeRangeSelector(selectedRange = timeRange, onRangeSelected = onTimeRangeChange) }
                        item {
                            IncomeVsExpenseTrendChart(
                                monthlyTotals = state.monthlyTotals,
                                monthlyIncomes = state.monthlyIncomes,
                                currency = currency,
                                walletColor = walletColor,
                                selectedLabel = selectedLabel,
                                onBarClick = onSelectLabel
                            )
                        }
                        selectedLabel?.let { label ->
                            item {
                                SelectedMonthDetailsCard(
                                    monthKey = label,
                                    transactions = state.transactions.filter { txn ->
                                        val keyFunc: (Long) -> String = when (timeRange) {
                                            TimeRange.MONTHLY -> { ts -> getMonthKey(ts) }
                                            TimeRange.YEARLY -> { ts -> 
                                                val cal = Calendar.getInstance().apply { timeInMillis = ts }
                                                SimpleDateFormat("yyyy", Locale.getDefault()).format(cal.time)
                                            }
                                            TimeRange.WEEKLY -> { ts -> getWeekNumberLabel(ts) }
                                        }
                                        keyFunc(txn.createdAt) == label
                                    },
                                    currency = currency,
                                    walletColor = walletColor
                                )
                            }
                        }
                    }
                    2 -> { // Categories
                        item { TimeRangeSelector(selectedRange = timeRange, onRangeSelected = onTimeRangeChange) }
                        item { SectionHeader(title = "Category Analysis", icon = Icons.Default.PieChart) }
                        item {
                            CategoryPieChart(
                                categoryBreakdown = state.categoryBreakdown,
                                totalExpense = state.totalExpense,
                                currency = currency
                            )
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(32.dp)) }
            }
        }
    }
}
"""

text = re.sub(r'fun AnalyticsContentWithControls\([\s\S]*?(?=fun getWeekNumberLabel\()', tabbed_content, text)

# 2. Add `containerColor = Color.Black` to Scaffold if not added yet
if "containerColor = Color.Black" not in text:
    text = re.sub(r'(Scaffold\(\s*topBar = \{)', r'Scaffold(\n            containerColor = Color.Black,\n            topBar = {', text)

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
