import codecs

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\viewmodel\AnalyticsViewModel.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# Replace Enum with Sealed Class
enum_code = """enum class TimeRange(val displayName: String) {
    WEEKLY("Week"),
    MONTHLY("Month"),
    YEARLY("Year")
}"""
sealed_class = """sealed class TimeRange(val displayName: String) {
    object WEEKLY : TimeRange("Week")
    object MONTHLY : TimeRange("Month")
    object YEARLY : TimeRange("Year")
    data class CUSTOM(val start: Long, val end: Long) : TimeRange("Custom")
}"""
text = text.replace(enum_code, sealed_class)

# Replace periodKey definition
period_key_old = """        val periodKey: (Long) -> String =
                when (timeRange) {
                    TimeRange.MONTHLY -> { ts -> getMonthKey(ts) }
                    TimeRange.YEARLY -> { ts ->
                                val cal = Calendar.getInstance().apply { timeInMillis = ts }
                                sdfYear.format(cal.time)
                            }
                    TimeRange.WEEKLY -> { ts ->
                                val cal = Calendar.getInstance().apply { timeInMillis = ts }
                                if (cal.get(Calendar.YEAR) == currentYear) {
                                    val week = cal.get(Calendar.WEEK_OF_YEAR)
                                    val shortYear = cal.get(Calendar.YEAR) % 100
                                    "W${week}-'$shortYear"
                                } else ""
                            }
                }"""
period_key_new = """        val periodKey: (Long) -> String =
                when (timeRange) {
                    TimeRange.MONTHLY -> { ts -> getMonthKey(ts) }
                    TimeRange.YEARLY -> { ts ->
                                val cal = Calendar.getInstance().apply { timeInMillis = ts }
                                sdfYear.format(cal.time)
                            }
                    TimeRange.WEEKLY -> { ts ->
                                val cal = Calendar.getInstance().apply { timeInMillis = ts }
                                if (cal.get(Calendar.YEAR) == currentYear) {
                                    val week = cal.get(Calendar.WEEK_OF_YEAR)
                                    val shortYear = cal.get(Calendar.YEAR) % 100
                                    "W${week}-'$shortYear"
                                } else ""
                            }
                    is TimeRange.CUSTOM -> { ts ->
                                val start = timeRange.start
                                val end = timeRange.end
                                val days = (end - start) / (1000 * 60 * 60 * 24)
                                if (days <= 31) {
                                    SimpleDateFormat("MMM dd", Locale.getDefault()).format(Date(ts))
                                } else if (days <= 365) {
                                    getMonthKey(ts)
                                } else {
                                    val cal = Calendar.getInstance().apply { timeInMillis = ts }
                                    sdfYear.format(cal.time)
                                }
                            }
                }"""
text = text.replace(period_key_old, period_key_new)

# Replace prevPeriodKey definition
prev_period_old = """        val prevPeriodKey = run {
            val cal = Calendar.getInstance()
            when (timeRange) {
                TimeRange.MONTHLY -> cal.add(Calendar.MONTH, -1)
                TimeRange.YEARLY -> cal.add(Calendar.YEAR, -1)
                TimeRange.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, -1)
            }
            periodKey(cal.timeInMillis)
        }"""
prev_period_new = """        val prevPeriodKey = run {
            val cal = Calendar.getInstance()
            when (timeRange) {
                TimeRange.MONTHLY -> cal.add(Calendar.MONTH, -1)
                TimeRange.YEARLY -> cal.add(Calendar.YEAR, -1)
                TimeRange.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, -1)
                is TimeRange.CUSTOM -> {
                    val duration = timeRange.end - timeRange.start
                    cal.timeInMillis = timeRange.start - duration
                }
            }
            periodKey(cal.timeInMillis)
        }"""
text = text.replace(prev_period_old, prev_period_new)


# Replace currentPeriodDates definition
current_dates_old = """        val currentPeriodDates = run {
            val calStart =
                    Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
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
        }"""
current_dates_new = """        val currentPeriodDates = run {
            val calStart =
                    Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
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
                is TimeRange.CUSTOM -> {
                    Pair(timeRange.start, timeRange.end)
                }
            }
        }"""
text = text.replace(current_dates_old, current_dates_new)

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
