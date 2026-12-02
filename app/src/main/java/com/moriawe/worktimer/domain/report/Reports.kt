package com.moriawe.worktimer.domain.report

import com.moriawe.worktimer.domain.model.WorkBlock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** A report period. Weeks start on Monday; a month contains only its own days. */
sealed interface ReportPeriod {
    val first: LocalDate
    val last: LocalDate
    fun previous(): ReportPeriod
    fun next(): ReportPeriod

    data class Week(val monday: LocalDate) : ReportPeriod {
        init {
            require(monday.dayOfWeek == DayOfWeek.MONDAY) { "$monday is not a Monday" }
        }

        override val first get() = monday
        override val last: LocalDate get() = monday.plusDays(6)
        override fun previous() = Week(monday.minusWeeks(1))
        override fun next() = Week(monday.plusWeeks(1))
    }

    data class Month(val yearMonth: YearMonth) : ReportPeriod {
        override val first: LocalDate get() = yearMonth.atDay(1)
        override val last: LocalDate get() = yearMonth.atEndOfMonth()
        override fun previous() = Month(yearMonth.minusMonths(1))
        override fun next() = Month(yearMonth.plusMonths(1))
    }

    companion object {
        fun weekOf(date: LocalDate) = Week(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
        fun monthOf(date: LocalDate) = Month(YearMonth.from(date))
    }
}

data class DaySummary(
    val date: LocalDate,
    val blocks: List<WorkBlock>,
    val total: Duration,
    /** Time per assignment id. Only assignments with time that day are present. */
    val byAssignment: Map<Long, Duration>,
    /** Some block was auto-stopped at midnight and should be checked. */
    val needsReview: Boolean,
)

data class PeriodReport(
    val period: ReportPeriod,
    /** Every day in the period, empty days included, in date order. */
    val days: List<DaySummary>,
    val total: Duration,
    val byAssignment: Map<Long, Duration>,
)

fun summarizeDay(date: LocalDate, blocks: List<WorkBlock>, now: LocalDateTime): DaySummary {
    val dayBlocks = blocks.filter { it.date == date }.sortedBy { it.start }
    val byAssignment = sumByAssignment(dayBlocks, now)
    return DaySummary(
        date = date,
        blocks = dayBlocks,
        total = byAssignment.values.fold(Duration.ZERO, Duration::plus),
        byAssignment = byAssignment,
        needsReview = dayBlocks.any { it.autoStopped },
    )
}

fun buildReport(period: ReportPeriod, blocks: List<WorkBlock>, now: LocalDateTime): PeriodReport {
    val inPeriod = blocks.filter { !it.date.isBefore(period.first) && !it.date.isAfter(period.last) }
    val blocksByDate = inPeriod.groupBy { it.date }
    val days = generateSequence(period.first) { it.plusDays(1) }
        .takeWhile { !it.isAfter(period.last) }
        .map { date -> summarizeDay(date, blocksByDate[date].orEmpty(), now) }
        .toList()
    val byAssignment = sumByAssignment(inPeriod, now)
    return PeriodReport(
        period = period,
        days = days,
        total = byAssignment.values.fold(Duration.ZERO, Duration::plus),
        byAssignment = byAssignment,
    )
}

/** Sums exact durations; nothing is rounded until it is formatted. */
private fun sumByAssignment(blocks: List<WorkBlock>, now: LocalDateTime): Map<Long, Duration> =
    blocks.groupBy { it.assignmentId }
        .mapValues { (_, list) -> list.fold(Duration.ZERO) { acc, b -> acc + b.duration(now) } }

/** Formats as hours:minutes, e.g. "7:05" or "38:15". Seconds are dropped, never rounded up. */
fun Duration.toHoursMinutes(): String {
    val minutes = toMinutes()
    return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60)
}
