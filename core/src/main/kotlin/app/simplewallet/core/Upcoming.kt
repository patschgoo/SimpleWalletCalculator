package app.simplewallet.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** What kind of thing is coming: the small label on a Coming up row. */
enum class UpcomingKind { PLANNED, RECURRING, EXPECTED, OWED, ENTRY,
    /** A dividend guessed from last year's payments (pick 2A); its id is the stock's id. */
    DIVIDEND }

/** One thing still ahead: a planned payment, a recurring payment's next day, money you expect, or a later-dated entry. */
data class Upcoming(
    val kind: UpcomingKind,
    /** The planned payment, recurring payment or owed entry it comes from; for an entry, the entry's id. */
    val id: String,
    val name: String,
    /** Null = no date set (shown under "No date"). */
    val date: LocalDate?,
    /** Always positive, in the main currency. */
    val cents: Cents,
    val income: Boolean,
    val accountId: String? = null,
    val categoryId: String? = null,
    /** For [UpcomingKind.ENTRY]: the entry's kind. */
    val txKind: TxKind? = null
) {
    /** Moves, savings, goal money and corrections are not money in or out, so totals leave them out. */
    val counts: Boolean get() = txKind == null || txKind in listOf(TxKind.OUT, TxKind.BILL, TxKind.LEND, TxKind.IN, TxKind.REPAY)
}

/** The filter pills over a Coming up list: everything, only money going out, only money coming in. */
enum class UpcomingFilter { ALL, PAY, GET }

/** The headings a Coming up list is split into, in this order. */
sealed class UpcomingGroup {
    /** Its day has passed and it is not done yet. */
    object Overdue : UpcomingGroup()
    object ThisWeek : UpcomingGroup()
    object LaterThisMonth : UpcomingGroup()
    data class Month(val month: YearMonth) : UpcomingGroup()
    object NoDate : UpcomingGroup()
}

/**
 * Everything ahead, in date order (things without a date last): planned payments, recurring payments and income
 * (the next day of each, plus every further one up to [until]), money you expect and money owed to you, and
 * entries saved with a later date. Hidden items are left out unless [showHidden]; money owed only with [owed].
 */
fun Ledger.upcoming(until: LocalDate, owed: Boolean = data.settings.showOwed, showHidden: Boolean = false): List<Upcoming> {
    val out = ArrayList<Upcoming>()
    fun shown(key: String) = showHidden || key !in data.hidden
    for (t in scheduled) {
        if (!shown("t:${t.id}")) continue
        val title = t.title.ifBlank { category(t.categoryId)?.name ?: "" }
        out += Upcoming(UpcomingKind.ENTRY, t.id.toString(), title, t.date, kotlin.math.abs(t.amountCents),
            t.kind == TxKind.IN || t.kind == TxKind.REPAY, t.accountId, t.categoryId, t.kind)
    }
    for (r in data.recurring) {
        // Always its next day (a yearly one may be far off), then every further one up to [until]. None once ended or paused.
        for ((n, d) in Life.dates(r).withIndex()) {
            if ((n > 0 && d.isAfter(until)) || n >= 400) break
            out += Upcoming(UpcomingKind.RECURRING, r.id, r.name, d, mainAmount(Life.on(r, d)), r.income, r.accountId, r.categoryId, TxKind.MOVE.takeIf { r.isMove })
        }
    }
    for (p in openPlanned) {
        if (!shown("p:${p.id}")) continue
        out += Upcoming(UpcomingKind.PLANNED, p.id, p.name, p.date, p.amountCents, false, p.accountId, p.categoryId, p.kind.takeIf { it == TxKind.MOVE })
    }
    if (owed) for (o in openOwed) {
        if (!shown("o:${o.id}")) continue
        val left = owedLeft(o)
        if (left <= 0) continue
        out += Upcoming(if (o.lent) UpcomingKind.OWED else UpcomingKind.EXPECTED, o.id, o.name, o.expected, left, true, o.accountId, o.refundCat)
    }
    // Dividends expected from last year's payments (pick 2A), after tax as far as it can be guessed.
    for (a in data.accounts) if (a.kind == AccountKind.DEPOT && !a.archived) for (s in a.stocks) {
        if (!shown("d:${s.id}")) continue
        val e = Stocks.expected(data, a, s, today) ?: continue
        if (e.date.isAfter(until)) continue
        out += Upcoming(UpcomingKind.DIVIDEND, s.id, s.name, e.date, toMain(e.netCents, curOf(a)), true, a.id, Stocks.DIVIDEND_CAT)
    }
    val never = LocalDate.MAX
    return out.sortedWith(compareBy<Upcoming>({ it.date ?: never }, { it.income }, { it.name.lowercase() }))
}

object Coming {
    /** How far ahead Coming up lists go (Home's card, the page, Money): recurring payments repeat up to this day. */
    fun until(today: LocalDate): LocalDate = today.plusMonths(2)

    /** [items] under one filter pill. Moves and savings dated later are neither in nor out, so only All shows them. */
    fun filter(items: List<Upcoming>, f: UpcomingFilter): List<Upcoming> = when (f) {
        UpcomingFilter.ALL -> items
        UpcomingFilter.PAY -> items.filter { it.counts && !it.income }
        UpcomingFilter.GET -> items.filter { it.counts && it.income }
    }

    /** Rows with their own button: a planned payment (Paid), money owed or expected (Got it). */
    fun settles(u: Upcoming): Boolean = u.kind == UpcomingKind.PLANNED || u.kind == UpcomingKind.OWED || u.kind == UpcomingKind.EXPECTED

    /** The heading [date] goes under, seen from [today]. The week ends the day before [Region.firstDay]. */
    fun group(date: LocalDate?, today: LocalDate): UpcomingGroup = when {
        date == null -> UpcomingGroup.NoDate
        date.isBefore(today) -> UpcomingGroup.Overdue
        !date.isAfter(Region.weekOf(today).plusDays(6)) -> UpcomingGroup.ThisWeek
        YearMonth.from(date) == YearMonth.from(today) -> UpcomingGroup.LaterThisMonth
        else -> UpcomingGroup.Month(YearMonth.from(date))
    }

    /** [items] split under their headings, keeping their order. */
    fun grouped(items: List<Upcoming>, today: LocalDate): List<Pair<UpcomingGroup, List<Upcoming>>> {
        val out = ArrayList<Pair<UpcomingGroup, MutableList<Upcoming>>>()
        for (u in items) {
            val g = group(u.date, today)
            if (out.isNotEmpty() && out.last().first == g) out.last().second += u else out += g to mutableListOf(u)
        }
        return out
    }

    /** Money going out and coming in over the next [days] days (overdue things count too): (out, in). */
    fun totals(items: List<Upcoming>, today: LocalDate, days: Long = 30): Pair<Cents, Cents> {
        val end = today.plusDays(days)
        val within = items.filter { it.counts && it.date != null && !it.date.isAfter(end) }
        return within.filter { !it.income }.sumOf { it.cents } to within.filter { it.income }.sumOf { it.cents }
    }
}
