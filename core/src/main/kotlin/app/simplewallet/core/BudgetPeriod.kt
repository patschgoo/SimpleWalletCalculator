package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth

/**
 * The budget month (14 Dec pick 5B). By default the calendar month. With a start day (e.g. 25) the month runs
 * 25 Nov – 24 Dec and is named after the month it ends in (December). "When pay arrives" takes the start day
 * from the monthly recurring salary, and starts the month early when the salary was booked up to a week early.
 */
class BudgetPeriod(private val d: WalletData) {
    private val salary: Recurring? = if (!d.settings.monthStartPay) null
        else d.recurring.filter { it.income && it.unit == RepeatUnit.MONTH && it.every == 1 }
            // The salary you get now; one that has ended only when there is no other.
            .let { all -> all.filter { !Life.isOver(it) }.ifEmpty { all } }
            .maxByOrNull { if (it.categoryId == MoneyIn.SALARY || it.categoryId == null) Long.MAX_VALUE else it.amountCents }

    /** 1 = calendar months. Payday goes up to the 31st (the last day in shorter months). */
    val startDay: Int = when {
        d.settings.monthStartPay -> salary?.let(::payDay) ?: 1
        else -> d.settings.monthStart.coerceIn(1, 28)
    }
    val custom: Boolean get() = startDay > 1 || salary != null

    /** The day of the month [r] is paid on: its start keeps the 31st, a next date in February doesn't. */
    private fun payDay(r: Recurring): Int = if (r.startDate.dayOfMonth > r.nextDate.dayOfMonth && r.nextDate.dayOfMonth == r.nextDate.lengthOfMonth()) r.startDate.dayOfMonth else r.nextDate.dayOfMonth

    /** The salary of today, then the ones before it: the job it follows, else the last one that ended before it began. */
    private val jobs: List<Recurring> = salary?.let { now ->
        generateSequence(now) { x ->
            d.recurring.firstOrNull { it.id == x.follows } ?: d.recurring.filter { it.income && it.unit == RepeatUnit.MONTH && it.every == 1 && it.id != x.id && Life.isOver(it) &&
                (it.categoryId == MoneyIn.SALARY || it.categoryId == null) && it.endDate!!.isBefore(x.startDate) }.maxByOrNull { it.endDate!! }
        }.take(20).toList()
    } ?: emptyList()

    private val salaryDays: List<LocalDate> = if (jobs.isEmpty()) emptyList() else {
        val ids = jobs.map { it.id }.toSet()
        d.txs.filter { it.kind == TxKind.IN && it.sourceId in ids }.map { it.date }.sorted()
    }
    private val cache = HashMap<YearMonth, LocalDate>()

    private fun on(day: Int, m: YearMonth): LocalDate = if (day <= 1) m.atDay(1) else m.minusMonths(1).let { p -> p.atDay(minOf(day, p.lengthOfMonth())) }

    /** First day of budget month [m]. Months before a new job keep the payday of the job they had. */
    fun start(m: YearMonth): LocalDate = cache.getOrPut(m) {
        if (jobs.isEmpty()) return@getOrPut on(startDay, m)
        val job = jobs.firstOrNull { !on(payDay(it), m).isBefore(it.startDate) } ?: jobs.last()
        val nominal = on(payDay(job), m)
        // The salary came a few days early: the new month starts that day.
        salaryDays.firstOrNull { !it.isAfter(nominal) && !it.isBefore(nominal.minusDays(7)) }
            // Before the payday was changed: the day it was really paid then.
            ?: (if (nominal.isBefore(job.startDate)) salaryDays.filter { kotlin.math.abs(it.toEpochDay() - nominal.toEpochDay()) <= 14 }.minByOrNull { kotlin.math.abs(it.toEpochDay() - nominal.toEpochDay()) } else null)
            ?: nominal
    }

    /** Last day of budget month [m]. */
    fun end(m: YearMonth): LocalDate = start(m.plusMonths(1)).minusDays(1)

    /** The budget month a day belongs to. */
    fun monthOf(date: LocalDate): YearMonth {
        if (!custom) return YearMonth.from(date)
        var m = YearMonth.from(date)
        var guard = 0
        while (!date.isBefore(start(m.plusMonths(1))) && guard++ < 3) m = m.plusMonths(1)
        while (date.isBefore(start(m)) && guard++ < 6) m = m.minusMonths(1)
        return m
    }

    fun contains(m: YearMonth, date: LocalDate): Boolean = !date.isBefore(start(m)) && !date.isAfter(end(m))
    fun days(m: YearMonth): Int = (end(m).toEpochDay() - start(m).toEpochDay() + 1).toInt()
}
