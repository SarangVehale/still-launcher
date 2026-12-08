package app.still.launcher.core

import java.time.LocalDate
import java.time.LocalDateTime

/** The stretch of time the statistics are showing: a day, week, month or year around [anchor]. */
data class Period(val span: Span, val anchor: LocalDate) {
    enum class Span(val title: String) { DAY("Day"), WEEK("Week"), MONTH("Month"), YEAR("Year") }

    /** Weeks start on Monday. */
    val first: LocalDate = when (span) {
        Span.DAY -> anchor
        Span.WEEK -> anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
        Span.MONTH -> anchor.withDayOfMonth(1)
        Span.YEAR -> anchor.withDayOfYear(1)
    }

    val last: LocalDate = when (span) {
        Span.DAY -> first
        Span.WEEK -> first.plusDays(6)
        Span.MONTH -> first.plusMonths(1).minusDays(1)
        Span.YEAR -> first.plusYears(1).minusDays(1)
    }

    operator fun contains(day: LocalDate) = day >= first && day <= last

    /** [by] periods later, or earlier when negative; never past the one holding [today]. */
    fun shifted(by: Long, today: LocalDate): Period {
        val next = when (span) {
            Span.DAY -> anchor.plusDays(by)
            Span.WEEK -> anchor.plusWeeks(by)
            Span.MONTH -> anchor.plusMonths(by)
            Span.YEAR -> anchor.plusYears(by)
        }
        return copy(anchor = minOf(next, today))
    }

    /** One value for each bar: hours of the day, days of the week or month, months of the year. */
    fun bars(hours: Map<LocalDateTime, Int>, days: Map<LocalDate, Int>): IntArray = when (span) {
        Span.DAY -> IntArray(24) { hours[first.atTime(it, 0)] ?: 0 }
        Span.WEEK, Span.MONTH -> IntArray(last.toEpochDay().toInt() - first.toEpochDay().toInt() + 1) {
            days[first.plusDays(it.toLong())] ?: 0
        }
        Span.YEAR -> IntArray(12).also { sums ->
            for ((day, minutes) in days) if (day.year == first.year) sums[day.monthValue - 1] += minutes
        }
    }

    /** The bar that stands for [now], or -1 when it lies outside the period. */
    fun barOf(now: LocalDateTime): Int {
        val day = now.toLocalDate()
        if (day !in this) return -1
        return when (span) {
            Span.DAY -> now.hour
            Span.WEEK, Span.MONTH -> (day.toEpochDay() - first.toEpochDay()).toInt()
            Span.YEAR -> day.monthValue - 1
        }
    }

    fun minutes(days: Map<LocalDate, Int>) = days.entries.sumOf { if (it.key in this) it.value else 0 }

    /** Minutes a day, over only the days that had any focus. */
    fun average(days: Map<LocalDate, Int>): Int {
        val active = days.count { it.key in this && it.value > 0 }
        return if (active == 0) 0 else minutes(days) / active
    }
}
