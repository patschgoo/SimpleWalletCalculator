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

    /** 1 = calendar months. */
    val startDay: Int = when {
        d.settings.monthStartPay -> salary?.nextDate?.dayOfMonth?.coerceIn(1, 28) ?: 1
        else -> d.settings.monthStart.coerceIn(1, 28)
    }
    val custom: Boolean get() = startDay > 1 || salary != null

    private val salaryDays: List<LocalDate> = salary?.let { r ->
        // A new job keeps the paydays of the one it follows, so past months don't move.
        val ids = generateSequence(r) { x -> d.recurring.firstOrNull { it.id == x.follows } }.take(20).map { it.id }.toSet()
        d.txs.filter { it.kind == TxKind.IN && it.sourceId in ids }.map { it.date }.sorted() } ?: emptyList()
    private val cache = HashMap<YearMonth, LocalDate>()

    /** First day of budget month [m]. */
    fun start(m: YearMonth): LocalDate = cache.getOrPut(m) {
        val nominal = if (startDay <= 1) m.atDay(1) else m.minusMonths(1).let { p -> p.atDay(minOf(startDay, p.lengthOfMonth())) }
        // The salary came a few days early: the new month starts that day.
        salaryDays.firstOrNull { !it.isAfter(nominal) && !it.isBefore(nominal.minusDays(7)) } ?: nominal
    }

    /** Last day of budget month [m]. */
    fun end(m: YearMonth): LocalDate = start(m.plusMonths(1)).minusDays(1)

    /** The budget month a day belongs to. */
    fun monthOf(date: LocalDate): YearMonth {
        if (!custom) return YearMonth.from(date)
        var m = if (startDay > 1 && date.dayOfMonth >= startDay) YearMonth.from(date).plusMonths(1) else YearMonth.from(date)
        var guard = 0
        while (!date.isBefore(start(m.plusMonths(1))) && guard++ < 3) m = m.plusMonths(1)
        while (date.isBefore(start(m)) && guard++ < 6) m = m.minusMonths(1)
        return m
    }

    fun contains(m: YearMonth, date: LocalDate): Boolean = !date.isBefore(start(m)) && !date.isAfter(end(m))
    fun days(m: YearMonth): Int = (end(m).toEpochDay() - start(m).toEpochDay() + 1).toInt()
}
