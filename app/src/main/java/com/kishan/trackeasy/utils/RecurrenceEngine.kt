package com.kishan.trackeasy.utils

import com.kishan.trackeasy.models.RecurringTransaction
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.TemporalAdjusters

/**
 * Pure Kotlin recurrence calculation engine.
 * NO Android imports, NO Firestore imports — fully unit-testable.
 *
 * Supported frequencies: DAILY, WEEKLY, MONTHLY, YEARLY
 * Supported end types:   never, after, onDate
 */
object RecurrenceEngine {

    // ──────────────────────────────────────────────
    //  Public API
    // ──────────────────────────────────────────────

    /**
     * Returns true if [date] is a valid occurrence for this template.
     * A date is an occurrence if it falls exactly on a recurrence point
     * starting from the template's start date, according to the frequency rules.
     */
    fun isOccurrenceDate(template: RecurringTransaction, date: LocalDate): Boolean {
        val startDate = parseDate(template.recurringStartDate) ?: return false
        if (date.isBefore(startDate)) return false
        if (hasEnded(template, date)) return false

        return when (template.recurringFrequency.uppercase()) {
            "DAILY" -> isDailyOccurrence(startDate, date, template.recurringInterval)
            "WEEKLY" -> isWeeklyOccurrence(startDate, date, template.recurringInterval, template.recurringWeekdays)
            "MONTHLY" -> isMonthlyOccurrence(startDate, date, template.recurringInterval, template.recurringMonthDays)
            "YEARLY" -> isYearlyOccurrence(startDate, date, template.recurringInterval)
            else -> false
        }
    }

    /**
     * Returns the next [count] exact occurrence date-times strictly after [from].
     * Combines the date with `recurringTime`.
     */
    fun nextExactOccurrences(
        template: RecurringTransaction,
        from: java.time.LocalDateTime,
        count: Int = 3
    ): List<java.time.LocalDateTime> {
        if (count <= 0) return emptyList()
        val startDate = parseDate(template.recurringStartDate) ?: return emptyList()
        val time = parseTime(template.recurringTime) ?: java.time.LocalTime.MIDNIGHT
        val results = mutableListOf<java.time.LocalDateTime>()
        
        // Start scanning from the day of `from`, or startDate if `from` is before it
        val fromDate = from.toLocalDate()
        var cursor = if (fromDate.isBefore(startDate)) startDate else fromDate

        // Scan limit
        val maxScanDays = 365L * 10
        val scanLimit = cursor.plusDays(maxScanDays)

        while (results.size < count && !cursor.isAfter(scanLimit)) {
            if (hasEnded(template, cursor)) break
            if (isOccurrenceDate(template, cursor)) {
                val exactDateTime = java.time.LocalDateTime.of(cursor, time)
                if (exactDateTime.isAfter(from)) {
                    results.add(exactDateTime)
                }
            }
            cursor = cursor.plusDays(1)
        }
        return results
    }

    fun nextOccurrences(
        template: RecurringTransaction,
        from: LocalDate,
        count: Int = 6
    ): List<LocalDate> {
        if (count <= 0) return emptyList()
        val startDate = parseDate(template.recurringStartDate) ?: return emptyList()
        val results = mutableListOf<LocalDate>()

        // Start scanning from the day after `from`, or startDate if `from` is before it
        var cursor = if (from.isBefore(startDate)) startDate else from.plusDays(1)

        val maxScanDays = 365L * 10 // 10 years ahead max
        val scanLimit = cursor.plusDays(maxScanDays)

        while (results.size < count && !cursor.isAfter(scanLimit)) {
            if (hasEnded(template, cursor)) break
            if (isOccurrenceDate(template, cursor)) {
                results.add(cursor)
            }
            cursor = cursor.plusDays(1)
        }

        return results
    }

    fun hasEnded(template: RecurringTransaction, asOf: LocalDate): Boolean {
        return when (template.recurringEndType.lowercase()) {
            "after" -> {
                val maxCount = template.recurringEndCount ?: return false
                template.occurrenceCount >= maxCount
            }
            "ondate" -> {
                val endDate = parseDate(template.recurringEndDate) ?: return false
                asOf.isAfter(endDate)
            }
            else -> false // "never" → never ends
        }
    }

    fun computeNextRunDate(template: RecurringTransaction, afterDate: LocalDate): LocalDate? {
        val results = nextOccurrences(template, afterDate, count = 1)
        return results.firstOrNull()
    }

    // ──────────────────────────────────────────────
    //  DAILY
    // ──────────────────────────────────────────────

    private fun isDailyOccurrence(
        startDate: LocalDate,
        date: LocalDate,
        interval: Int
    ): Boolean {
        if (interval <= 0) return false
        val daysBetween = java.time.temporal.ChronoUnit.DAYS.between(startDate, date)
        return daysBetween >= 0 && daysBetween % interval == 0L
    }

    // ──────────────────────────────────────────────
    //  WEEKLY
    // ──────────────────────────────────────────────

    private fun isWeeklyOccurrence(
        startDate: LocalDate,
        date: LocalDate,
        interval: Int,
        weekdays: List<Int>
    ): Boolean {
        if (interval <= 0) return false

        // Check if this day-of-week is in the allowed weekdays
        // 1=Monday..7=Sunday (ISO standard, matches DayOfWeek.value)
        val effectiveWeekdays = weekdays.ifEmpty { listOf(startDate.dayOfWeek.value) }
        if (date.dayOfWeek.value !in effectiveWeekdays) return false

        // Check if this is the correct week interval
        // Find the Monday of the start week and the Monday of the date's week
        val startWeekMonday = startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val dateWeekMonday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeksBetween = java.time.temporal.ChronoUnit.WEEKS.between(startWeekMonday, dateWeekMonday)
        return weeksBetween >= 0 && weeksBetween % interval == 0L
    }

    // ──────────────────────────────────────────────
    //  MONTHLY
    // ──────────────────────────────────────────────

    private fun isMonthlyOccurrence(
        startDate: LocalDate,
        date: LocalDate,
        interval: Int,
        monthDays: List<Int>
    ): Boolean {
        if (interval <= 0) return false

        // Determine the target day of month
        val targetDay = when {
            monthDays.isNotEmpty() -> monthDays[0]
            else -> startDate.dayOfMonth
        }

        // Clamp to last day of the current month (e.g. 31 → 28 in Feb)
        val lastDayOfMonth = date.lengthOfMonth()
        val clampedDay = targetDay.coerceAtMost(lastDayOfMonth)

        if (date.dayOfMonth != clampedDay) return false

        // Check that the month difference is a multiple of the interval
        val monthsBetween = monthsBetween(startDate, date)
        return monthsBetween >= 0 && monthsBetween % interval == 0L
    }

    // ──────────────────────────────────────────────
    //  YEARLY
    // ──────────────────────────────────────────────

    private fun isYearlyOccurrence(
        startDate: LocalDate,
        date: LocalDate,
        interval: Int
    ): Boolean {
        if (interval <= 0) return false

        // Must be same month
        if (date.monthValue != startDate.monthValue) return false

        // Same day (clamped for Feb 29 → Feb 28 in non-leap years)
        val lastDayOfMonth = date.lengthOfMonth()
        val clampedDay = startDate.dayOfMonth.coerceAtMost(lastDayOfMonth)
        if (date.dayOfMonth != clampedDay) return false

        // Year gap must be a multiple of interval
        val yearsBetween = (date.year - startDate.year).toLong()
        return yearsBetween >= 0 && yearsBetween % interval == 0L
    }

    // ──────────────────────────────────────────────
    //  Utilities
    // ──────────────────────────────────────────────

    private fun parseDate(dateStr: String?): LocalDate? {
        if (dateStr.isNullOrBlank()) return null
        return try {
            LocalDate.parse(dateStr)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun parseTime(timeStr: String?): java.time.LocalTime? {
        if (timeStr.isNullOrBlank()) return null
        return try {
            java.time.LocalTime.parse(timeStr)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun monthsBetween(start: LocalDate, end: LocalDate): Long {
        return java.time.Period.between(
            start.withDayOfMonth(1),
            end.withDayOfMonth(1)
        ).toTotalMonths()
    }
}
