package app.simplewallet.core

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max

/**
 * The limits as they were up to and including the budget month [until] (25 Dec pick 54 A): lowering your limit
 * today never makes an old month look overspent.
 */
data class OldLimits(
    val until: YearMonth,
    val monthlyCents: Cents,
    /** Category id -> its limit; categories without one are left out. */
    val cats: Map<String, Cents> = emptyMap(),
    val mode: LimitMode = LimitMode.SPEND,
    val keepCents: Cents = 0,
    val countsRecurring: Boolean = true
)

object Limits {
    private fun now(d: WalletData, until: YearMonth) = OldLimits(until, d.settings.monthlyLimitCents,
        d.categories.filter { it.limitCents > 0 }.associate { it.id to it.limitCents }, d.settings.limitMode, d.settings.keepCents, d.settings.limitCountsRecurring)

    /** Call after every change: when it changed a limit, the months before this one keep what they had. */
    fun keep(before: WalletData, after: WalletData, today: LocalDate): WalletData {
        if (before.settings.currency != after.settings.currency) return after
        val last = BudgetPeriod(before).monthOf(today).minusMonths(1)
        val was = now(before, last)
        if (was == now(after, last)) return after
        // Already kept when the first change of this month was made.
        if (after.oldLimits.any { it.until >= last }) return after
        val start = BudgetPeriod(before).start(last.plusMonths(1))
        if (before.txs.none { it.date.isBefore(start) }) return after
        return after.copy(oldLimits = after.oldLimits + was)
    }

    /** What was in effect in month [m]; null = today's limits. */
    fun of(d: WalletData, m: YearMonth): OldLimits? = d.oldLimits.filter { it.until >= m }.minByOrNull { it.until }

    fun monthly(d: WalletData, m: YearMonth): Cents = of(d, m)?.monthlyCents ?: d.settings.monthlyLimitCents
    fun mode(d: WalletData, m: YearMonth): LimitMode = of(d, m)?.mode ?: d.settings.limitMode
    fun keepAtLeast(d: WalletData, m: YearMonth): Cents = of(d, m)?.keepCents ?: d.settings.keepCents
    fun countsRecurring(d: WalletData, m: YearMonth): Boolean = of(d, m)?.countsRecurring ?: d.settings.limitCountsRecurring
    fun category(d: WalletData, c: Category, m: YearMonth): Cents = of(d, m).let { if (it == null) c.limitCents else it.cats[c.id] ?: 0 }

    /** Whether the month's bills count in the category limits: always, except when they are kept out of the monthly limit. */
    fun billsInCategories(d: WalletData, m: YearMonth): Boolean = mode(d, m) == LimitMode.KEEP || countsRecurring(d, m)

    /** "Keep what's left for next month" (pick 55 A), counted from month [m] on. */
    fun keepLeft(d: WalletData, categoryId: String, on: Boolean, m: YearMonth): WalletData =
        d.copy(categories = d.categories.map { if (it.id == categoryId) it.copy(keepSince = if (on) m.toString() else null) else it })

    /** What a category brings into month [m] from the month before; never a minus. */
    fun carried(l: Ledger, c: Category, m: YearMonth): Cents {
        val since = c.keepSince?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: return 0
        if (m <= since || category(l.data, c, m) <= 0) return 0
        return max(0, l.monthStats(m.minusMonths(1)).byCategory.firstOrNull { it.category.id == c.id }?.let { if (it.limitCents > 0) it.leftCents else 0L } ?: 0L)
    }
}

/** A category over the last 12 budget months (25 Dec pick 57 A). */
object CatYear {
    data class Trend(val up: Boolean?, val fromCents: Cents, val from: Pair<YearMonth, YearMonth>, val toCents: Cents, val to: Pair<YearMonth, YearMonth>)
    data class Year(val months: List<Pair<YearMonth, Cents>>, /** Average of the finished months since you started. */ val averageCents: Cents?, val trend: Trend?, /** The average as a round limit. */ val limitCents: Cents)

    fun of(l: Ledger, categoryId: String): Year {
        val now = l.curMonth
        val months = (11 downTo 0).map { now.minusMonths(it.toLong()) }.map { m -> m to max(0L, l.monthStats(m).byCategory.firstOrNull { it.category.id == categoryId }?.countedCents ?: 0L) }
        val first = l.booked.minOfOrNull { it.date }?.let { l.period.monthOf(it) }
        // Only whole months: this one isn't over, and the first may have started in the middle.
        val done = months.filter { (m, _) -> m < now && first != null && (m > first || l.booked.any { it.date == l.period.start(first) }) }
        val avg = if (done.isEmpty()) null else done.sumOf { it.second } / done.size
        val trend = if (done.size < 6) null else {
            val a = done.take(3); val b = done.takeLast(3)
            val x = a.sumOf { it.second } / 3; val y = b.sumOf { it.second } / 3
            val far = kotlin.math.abs(y - x) >= 500 && kotlin.math.abs(y - x) * 100 >= max(x, y) * 8
            if (x == 0L && y == 0L) null else Trend(if (!far) null else y > x, x, a.first().first to a.last().first, y, b.first().first to b.last().first)
        }
        val round = avg?.let { val step = if (it >= 10_000) 1_000L else 500L; Math.round(it.toDouble() / step) * step } ?: 0L
        return Year(months, avg, trend, round)
    }
}

/** How a number is made, line by line (25 Dec pick 48 A). The lines always add up to the number. */
object Sums {
    enum class Of { LEFT, FREE_BILLS, TOTAL, /** With things and loans (25 Dec picks 66 A, 70 A). */ NET, FREE, SAVED, STOCKS, SPENT }
    enum class What { LIMIT, EVERYDAY, PAID, DUE, /** Bills the next pay covers ([Ledger.payCovers]). */ PAY, SPENDABLE, KEEP, ACCOUNT, CARD, SET_ASIDE, TRIP_BUDGET, TRIP_SPENT, CATEGORY, ROUND, THING, LOAN }
    data class Line(val what: What, val cents: Cents, /** An account, category or null. */ val id: String? = null)

    fun of(l: Ledger, what: Of, m: YearMonth = l.curMonth, trip: Boolean = false): List<Line> {
        val d = l.data
        val s = d.settings
        return when (what) {
            Of.LEFT -> when {
                trip -> listOf(Line(What.TRIP_BUDGET, l.toMain(s.travelBudgetCents, l.tripCur)), Line(What.TRIP_SPENT, l.tripLeft - l.toMain(s.travelBudgetCents, l.tripCur)))
                (s.travelMode || Limits.mode(d, m) == LimitMode.KEEP) && m == l.curMonth -> listOfNotNull(
                    Line(What.SPENDABLE, if (s.travelMode) l.travelSpendable else l.spendable),
                    if (s.travelMode || s.keepCents == 0L) null else Line(What.KEEP, -s.keepCents),
                    Line(What.DUE, -l.stillDueThisMonth()),
                    if (l.payCovers == 0L) null else Line(What.PAY, l.payCovers))
                    .let { ls -> val gap = l.monthStats(m).leftCents - ls.sumOf { it.cents }; if (gap != 0L) ls + Line(What.ROUND, gap) else ls }
                else -> l.monthStats(m).let { st ->
                    listOfNotNull(Line(What.LIMIT, st.limitCents), Line(What.EVERYDAY, -st.spentCents),
                        if (st.countsRecurring && st.recurringCents != 0L) Line(What.PAID, -st.recurringCents) else null,
                        if (st.countsRecurring && st.recurringDueCents != 0L) Line(What.DUE, -st.recurringDueCents) else null)
                }
            }
            Of.FREE_BILLS -> perAccount(l) { l.spendableIn(it) } + cards(l) + Line(What.DUE, -l.stillDueThisMonth())
            Of.TOTAL -> perAccount(l) { l.balance(it.id) } + cards(l)
            Of.NET -> of(l, Of.TOTAL) + d.things.map { Line(What.THING, it.valueCents, it.id) } + d.loans.map { Line(What.LOAN, -Loans.state(l, it).left, it.id) }
            Of.FREE -> perAccount(l) { Worth.free(l, it) } + cards(l)
            Of.SAVED -> perAccount(l) { Worth.saved(l, it) }
            Of.STOCKS -> perAccount(l) { Worth.stocks(l, it) }
            Of.SPENT -> l.monthStats(m).let { st ->
                val ls = st.byCategory.filter { it.spentCents != 0L }.sortedByDescending { it.spentCents }.map { Line(What.CATEGORY, it.spentCents, it.category.id) }
                val gap = st.spentCents - ls.sumOf { it.cents }
                if (gap != 0L) ls + Line(What.ROUND, gap) else ls
            }
        }
    }

    /** The payments by name behind the [What.DUE] line of [what] (30 Dec pick 3A); they add up to it. */
    fun due(l: Ledger, what: Of, m: YearMonth = l.curMonth, trip: Boolean = false): List<Ledger.Ahead> = when {
        what == Of.FREE_BILLS || (what == Of.LEFT && !trip && !byLimit(l, m)) -> l.dueItems
        what == Of.LEFT && !trip && l.monthStats(m).countsRecurring -> l.recurringOut(m).filter { !it.done && it.amountCents != 0L }.map { Ledger.Ahead(it.name, it.date, it.amountCents) }
        else -> emptyList()
    }

    /** What the number of [what] leaves out for now: payments not held back, then money still expected this month. */
    fun notYet(l: Ledger, what: Of, m: YearMonth = l.curMonth, trip: Boolean = false): List<Ledger.Ahead> =
        if (what == Of.FREE_BILLS || (what == Of.LEFT && !trip && !byLimit(l, m))) l.notHeld + (if (what == Of.LEFT) payRest(l) else l.expectedIn) else emptyList()

    /** Money still expected, less the part of the pay that already counts for the month's bills ([Ledger.payCovers]). */
    private fun payRest(l: Ledger): List<Ledger.Ahead> {
        var used = l.payCovers
        return l.expectedIn.map { x -> if (!x.pay) x else minOf(used, x.cents).let { c -> used -= c; x.copy(cents = x.cents - c) } }.filter { it.cents > 0 }
    }

    /** Whether "left" is counted against a fixed limit (or for a past month), not from the money you have. */
    private fun byLimit(l: Ledger, m: YearMonth): Boolean = !((l.data.settings.travelMode || Limits.mode(l.data, m) == LimitMode.KEEP) && m == l.curMonth)

    private fun perAccount(l: Ledger, cents: (Account) -> Cents): List<Line> =
        l.mine.filter { it.kind != AccountKind.CARD }.map { Line(What.ACCOUNT, cents(it), it.id) }.filter { it.cents != 0L }

    private fun cards(l: Ledger): List<Line> = l.mine.filter { it.kind == AccountKind.CARD }.map { Line(What.CARD, l.balance(it.id), it.id) }.filter { it.cents != 0L }
}

/**
 * Net worth in three parts that always add up to it (25 Dec pick 47 B): free to spend (after the cards), set aside
 * (goals, savings accounts, locked accounts and what a partner holds back), and stocks.
 */
object Worth {
    /** A locked depot counts as a whole: its cash waits there for the next buy. */
    fun stocks(l: Ledger, a: Account): Cents = if (a.kind == AccountKind.DEPOT && a.locked) l.balance(a.id) - l.goalIn(a.id) else l.stocksValue(a)
    fun free(l: Ledger, a: Account): Cents = when {
        a.kind == AccountKind.CARD || a.locked || a.savings == SavingsMode.WHOLE -> 0
        a.kind == AccountKind.DEPOT -> l.cashBalance(a.id) - l.goalIn(a.id)
        else -> l.free(a.id)
    }
    fun saved(l: Ledger, a: Account): Cents = if (a.kind == AccountKind.CARD) 0 else l.balance(a.id) - stocks(l, a) - free(l, a)

    fun stocks(l: Ledger): Cents = l.mine.sumOf { stocks(l, it) }
    fun saved(l: Ledger): Cents = l.mine.sumOf { saved(l, it) }
    fun free(l: Ledger): Cents = l.total - stocks(l) - saved(l)
}

/** Whether an entry's money is gone, new, or still yours (25 Dec pick 50 A): only the first two carry a sign. */
enum class Flow {
    GONE, NEW, OWN;

    companion object {
        fun of(l: Ledger, t: Tx): Flow = when (t.kind) {
            TxKind.OUT -> GONE
            TxKind.BILL -> if (l.isLoanBack(t)) OWN else GONE
            TxKind.IN -> NEW
            else -> OWN
        }

        /** Spent and received among [txs] (pick 51 A): without what was lent, moved or set aside; money back lowers "spent". */
        fun sums(l: Ledger, txs: List<Tx>): Pair<Cents, Cents> {
            var out = 0L; var new = 0L
            txs.forEach { t -> when { l.outside(t) -> {}; l.isRefund(t) -> out -= t.amountCents; of(l, t) == GONE -> out += t.myCents; of(l, t) == NEW -> new += t.amountCents } }
            return out to new
        }
    }
}
