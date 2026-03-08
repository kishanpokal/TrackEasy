import codecs
import re

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\viewmodel\AnalyticsViewModel.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# Replace Enum with Sealed Class
sealed_class = """sealed class TimeRange(val displayName: String) {
    object WEEKLY : TimeRange("Week")
    object MONTHLY : TimeRange("Month")
    object YEARLY : TimeRange("Year")
    data class CUSTOM(val start: Long, val end: Long) : TimeRange("Custom")
}"""
text = re.sub(r'enum class TimeRange\(val displayName: String\)\s*\{[\s\S]*?\}', sealed_class, text)

# Replace when statement for periodKey
period_key_replace = r'val periodKey: \(Long\) -> String =\s*when \(timeRange\) \{[\s\S]*?\}'
period_key_new = """val periodKey: (Long) -> String =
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
text = re.sub(period_key_replace, period_key_new, text)

# Replace when statement for prevPeriodKey
prev_period_replace = r'val prevPeriodKey = run \{[\s\S]*?periodKey\(cal\.timeInMillis\)\s*\}'
prev_period_new = """val prevPeriodKey = run {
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
text = re.sub(prev_period_replace, prev_period_new, text)

# Replace when statement for currentPeriodDates
current_dates_replace = r'val currentPeriodDates = run \{[\s\S]*?calStart\.apply \{ timeInMillis = System\.currentTimeMillis\(\) \} \s*when \(timeRange\) \{[\s\S]*?\}\s*\}'
current_dates_new = """val currentPeriodDates = run {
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
                is TimeRange.CUSTOM -> {
                    Pair(timeRange.start, timeRange.end)
                }
            }
        }"""
# Since the regex above might be brittle, let's use a simpler match
text = re.sub(r'val currentPeriodDates = run \{[\s\S]*?Pair\(start, end\)\s*\n\s*\}\s*\n\s*\}', current_dates_new, text)

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
