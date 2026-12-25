package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth

/** One line in the money calendar: something spent or received, or something still coming. */
data class CalItem(
    val date: LocalDate,
    val title: String,
    /** Always positive, in the main currency. */
    val cents: Cents,
    val income: Boolean,
    /** Not booked yet: a later-dated entry, a recurring payment, a planned payment or money you expect. */
    val coming: Boolean,
    val categoryId: String? = null,
    /** "tx", "recurring", "planned" or "owed". */
    val source: String = "tx",
    /** The entry, recurring payment, planned payment or owed entry it comes from. */
    val id: String = "",
    /** Money back for something bought: it lowers what was spent, like in the budget. */
    val back: Boolean = false,
    /** What the bank takes for a shared payment; [cents] is your part of it (25 Dec pick 36A). 0 = the same. */
    val fullCents: Cents = 0,
    val accountId: String? = null
) {
    /** What leaves or reaches the account: the full price of a shared payment. */
    val bankCents: Cents get() = if (fullCents > 0) fullCents else cents
}

/** Totals for one day, month or year. */
data class CalSum(val spent: Cents = 0, val received: Cents = 0, val comingOut: Cents = 0, val comingIn: Cents = 0) {
    operator fun plus(o: CalSum) = CalSum(spent + o.spent, received + o.received, comingOut + o.comingOut, comingIn + o.comingIn)
    val isEmpty: Boolean get() = spent == 0L && received == 0L && comingOut == 0L && comingIn == 0L
}

/**
 * Past spending and income, and what is still coming, laid out by day. Moves, savings, lending and
 * corrections are left out: they are not spending or income.
 */
class MoneyCalendar(private val l: Ledger) {
    private val today = l.today

    /** Budget months start on another day: the calendar's months say "Calendar month" (audit 4 pick 12B). */
    val calendarLabel: Boolean get() = l.period.custom

    fun items(from: LocalDate, to: LocalDate): List<CalItem> {
        val out = mutableListOf<CalItem>()
        fun inRange(d: LocalDate) = !d.isBefore(from) && !d.isAfter(to)
        for (t in l.data.txs) {
            if (!inRange(t.date) || l.outside(t)) continue
            val income = when (t.kind) {
                TxKind.OUT, TxKind.BILL -> false
                TxKind.IN -> true
                else -> continue
            }
            val title = t.title.ifBlank { l.category(t.categoryId)?.name ?: "" }
            out += CalItem(t.date, title, t.myCents, income, t.date.isAfter(today), t.categoryId, id = t.id.toString(), back = l.isRefund(t), fullCents = t.amountCents, accountId = t.accountId)
        }
        // Recurring payments and income not booked yet: from their next date on, only after today.
        for (r in l.data.recurring) {
            // Waiting for "Ask me first": not booked yet, so it shows on today, like an overdue planned payment.
            if (r.isMove || l.outside(r)) continue
            val waiting = AskFirst.isWaiting(r, today)
            fun item(on: LocalDate, due: LocalDate) = Life.on(r, due).let { CalItem(on, r.name, if (r.income) l.mainAmount(it) else l.yourPart(it), r.income, true, r.categoryId, source = "recurring", id = r.id, fullCents = l.mainAmount(it), accountId = r.accountId) }
            for (d in Life.dates(r).takeWhile { !it.isAfter(to) }.take(2000)) {
                if (d.isAfter(today) && inRange(d)) out += item(d, d)
                else if (waiting && !d.isAfter(today) && inRange(today)) out += item(today, d)
            }
        }
        // Open planned payments and money you expect; an overdue one shows on today.
        for (p in l.openPlanned) {
            if (p.kind == TxKind.MOVE) continue
            val d = p.date?.let { maxOf(it, today) } ?: continue
            if (inRange(d)) out += CalItem(d, p.name, p.amountCents, false, true, p.categoryId, "planned", p.id, accountId = p.accountId)
        }
        for (o in l.data.owed) {
            val left = l.owedLeft(o)
            val d = o.expected?.let { maxOf(it, today) } ?: continue
            if (left > 0 && inRange(d)) out += CalItem(d, o.name, left, true, true, o.refundCat, source = "owed", id = o.id, accountId = o.accountId)
        }
        return out.sortedWith(compareBy<CalItem>({ it.date }, { it.coming }, { it.income }))
    }

    /** Money back lowers spent, never below 0 (the purchase may be from another month). */
    fun sum(items: List<CalItem>): CalSum = items.fold(CalSum()) { s, i ->
        when {
            i.back && !i.coming -> s.copy(spent = s.spent - i.cents)
            i.coming && i.income -> s.copy(comingIn = s.comingIn + i.cents)
            i.coming -> s.copy(comingOut = s.comingOut + i.cents)
            i.income -> s.copy(received = s.received + i.cents)
            else -> s.copy(spent = s.spent + i.cents)
        }
    }.let { if (it.spent < 0) it.copy(spent = 0) else it }

    /** Totals for every day of [m]. */
    fun days(m: YearMonth): Map<LocalDate, CalSum> =
        items(m.atDay(1), m.atEndOfMonth()).groupBy { it.date }.mapValues { sum(it.value) }

    /** The first day of [d]'s week (Monday or Sunday, [Region.firstDay]). */
    fun weekStart(d: LocalDate): LocalDate = Region.weekOf(d)

    /** Totals for the 7 days from [start] (Week view, 14 Dec pick 1B). */
    fun week(start: LocalDate): Map<LocalDate, CalSum> =
        items(start, start.plusDays(6)).groupBy { it.date }.mapValues { sum(it.value) }

    /**
     * Spent this week minus spent on the same weekdays of the week before (pick 2A): for the current week up to
     * today, for a past week all 7 days. Null for a week that hasn't started.
     */
    fun vsLastWeek(start: LocalDate): Cents? {
        if (start.isAfter(today)) return null
        val upto = minOf(start.plusDays(6), today)
        // Everyday spending on both sides (audit 4 pick 14C): a rent week doesn't look like overspending.
        return l.spendIn(start, upto).everyday - l.spendIn(start.minusDays(7), upto.minusDays(7)).everyday
    }

    /** The week's totals (pick 14C): spent = everyday spending minus refunds; received without refunds. */
    fun weekTotal(start: LocalDate): Pair<CalSum, Ledger.SpendIn> {
        val end = start.plusDays(6)
        val s = sum(items(start, end))
        val sp = l.spendIn(start, end)
        return s.copy(spent = sp.everyday, received = s.received) to sp
    }

    /** Totals for every month of [year]. */
    fun months(year: Int): Map<YearMonth, CalSum> {
        val all = items(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31)).groupBy { YearMonth.from(it.date) }
        return (1..12).associate { YearMonth.of(year, it) to sum(all[YearMonth.of(year, it)] ?: emptyList()) }
    }

    /** Years that have entries, plus this year and next. */
    fun years(): List<Int> = (l.data.txs.map { it.date.year } + today.year + (today.year + 1)).distinct().sorted()
}

/** What a payment reminder on [today] is about: payments (and, if asked, money you expect) due in remindDays. */
object Reminders {
    fun due(l: Ledger, today: LocalDate = l.today): List<CalItem> {
        val s = l.data.settings
        if (!s.remindOn) return emptyList()
        val day = today.plusDays(s.remindDays.toLong())
        // Seen from the day before, so a payment due today still counts as coming; entries already logged for today don't.
        // A recurring payment the app already booked this morning still gets its "today" note.
        val recIds = l.data.recurring.map { it.id }.toSet()
        val fromRecurring = l.data.txs.filter { it.sourceId in recIds }.map { it.id.toString() }.toSet()
        // From today up to the reminder day, so a note missed (phone off, reminders just turned on) still comes;
        // the app keeps track of what it already announced.
        return MoneyCalendar(Ledger(l.data, today.minusDays(1))).items(today, day)
            // Money lent until a day isn't announced: a note comes only when it is late ([People.late]). Other expected money is announced once, not every day after.
            .filter { i -> i.source != "owed" || l.data.owed.firstOrNull { it.id == i.id }?.let { o -> !(o.expected?.isBefore(today) ?: false) && !(o.lent && !o.deposit && o.txId == null && o.expected?.isAfter(o.since) == true) } != false }
            .filter { it.coming && (!it.income || s.remindIncome) && !it.date.isBefore(today) && !it.date.isAfter(day) && !(it.date == today && it.source == "tx" && it.id !in fromRecurring) }
    }

    /** Days with [GROUP] or more payments get one note together instead of one each (25 Dec pick 38A); biggest first. */
    const val GROUP = 3
    fun together(due: List<CalItem>): Map<LocalDate, List<CalItem>> = due.filter { !it.income }.groupBy { it.date }.filter { it.value.size >= GROUP }.mapValues { (_, v) -> v.sortedByDescending { it.bankCents } }

    /** Planned payments whose day has passed but that aren't marked paid yet. */
    fun overdue(l: Ledger, today: LocalDate = l.today): List<CalItem> {
        if (!l.data.settings.remindOn) return emptyList()
        return l.data.planned.filter { !it.done && it.date != null && it.date.isBefore(today) }
            .map { CalItem(it.date!!, it.name, it.amountCents, false, true, it.categoryId, "planned", it.id) }
    }
}
