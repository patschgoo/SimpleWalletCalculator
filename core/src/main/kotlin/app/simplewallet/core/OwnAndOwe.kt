package app.simplewallet.core

import app.simplewallet.core.Ops.takeId
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max

/** What the bank takes for a card, and when (25 Dec pick 65 A): only purchases up to the day the statement ends. */
object CardBill {
    /** [takeOn]: the next pay day, [cents] of purchases up to [until] (null = everything); [nextOn]/[nextCents] come a month later. */
    data class Bill(val takeOn: LocalDate, val cents: Cents, val until: LocalDate?, val nextOn: LocalDate, val nextCents: Cents)

    private fun on(m: YearMonth, day: Int): LocalDate = m.atDay(minOf(day, m.lengthOfMonth()))

    /** The statement a pay day on [due] is for: the last one that ended before it. */
    fun statementBefore(card: Account, due: LocalDate): LocalDate? {
        if (card.statementDay <= 0) return null
        val m = YearMonth.from(due)
        return on(m, card.statementDay).takeIf { it.isBefore(due) } ?: on(m.minusMonths(1), card.statementDay)
    }

    /** What is taken on [due], in the main currency: owed at the end of the statement, less what was paid off since. */
    fun takenOn(d: WalletData, card: Account, due: LocalDate, today: LocalDate): Cents {
        val l = Ledger(d, today)
        val all = -l.balanceOn(card.id, due)
        val end = statementBefore(card, due) ?: return max(0, all)
        val paid = d.txs.filter { it.kind == TxKind.MOVE && it.toAccountId == card.id && it.date.isAfter(end) && !it.date.isAfter(due) }.sumOf { it.amountCents }
        return max(0, -l.balanceOn(card.id, end) - paid)
    }

    fun nextPayDay(card: Account, today: LocalDate): LocalDate = YearMonth.from(today).let { m -> listOf(m, m.plusMonths(1)).map { on(it, card.payDay) }.first { it.isAfter(today) } }

    /** Null while the card isn't paid off by itself. */
    fun of(d: WalletData, card: Account, today: LocalDate): Bill? {
        if (card.payDay <= 0) return null
        val due = nextPayDay(card, today)
        val all = max(0, -Ledger(d, today).balance(card.id))
        val first = minOf(takenOn(d, card, due, today), all)
        return Bill(due, first, statementBefore(card, due), on(YearMonth.from(due).plusMonths(1), card.payDay), all - first)
    }

    fun setStatement(d: WalletData, cardId: String, day: Int): WalletData = d.copy(accounts = d.accounts.map { if (it.id == cardId) it.copy(statementDay = day.coerceIn(0, 31)) else it })
}

/**
 * A loan you pay back (25 Dec pick 66 A). It counts in your net worth, never in what you can spend. [openCents] was
 * still owed when the newest entry was [afterId]; each later payment of [recId] (or "Paid extra") lowers it.
 */
data class Loan(
    val id: String,
    val name: String,
    /** The whole amount borrowed; at least [openCents]. */
    val totalCents: Cents,
    val openCents: Cents,
    val afterId: Long,
    /** Yearly interest in percent; 0 = none or not known. */
    val rate: Double = 0.0,
    /** The recurring payment that pays it back. */
    val recId: String? = null,
    val icon: String = "bank"
)

object Loans {
    private const val MARK = "loan:"
    fun source(id: String) = MARK + id
    fun isExtra(t: Tx): Boolean = t.kind == TxKind.BILL && t.sourceId?.startsWith(MARK) == true

    /** One payment: how much of it was interest, and what was open after it. */
    data class Paid(val tx: Tx, val interest: Cents, val left: Cents)
    /** [next] is the coming payment, split; [doneOn] when the last one is due (null: no payment, or it never ends). */
    data class State(val left: Cents, val paid: List<Paid>, val payCents: Cents, val interest: Cents, val doneOn: LocalDate?) {
        val lowers: Cents get() = max(0, payCents - interest)
    }

    private fun years(r: Recurring?): Double = when (r?.unit) {
        RepeatUnit.WEEK -> r.every / 52.0
        RepeatUnit.YEAR -> r.every.toDouble()
        else -> (r?.every ?: 1) / 12.0
    }

    private fun interest(open: Cents, rate: Double, r: Recurring?): Cents = Math.round(open * rate / 100.0 * years(r))

    fun payment(d: WalletData, x: Loan): Recurring? = d.recurring.firstOrNull { it.id == x.recId }

    fun state(l: Ledger, x: Loan): State {
        val r = payment(l.data, x)
        var open = x.openCents
        val list = ArrayList<Paid>()
        l.booked.filter { it.id > x.afterId && it.kind == TxKind.BILL && (it.sourceId == source(x.id) || (x.recId != null && it.sourceId == x.recId)) }
            .sortedWith(compareBy<Tx>({ it.date }, { it.id })).forEach { t ->
                val i = if (isExtra(t)) 0L else interest(open, x.rate, r)
                open = max(0, open + i - t.amountCents)
                list += Paid(t, i, open)
            }
        val running = r?.takeIf { !Life.isOver(it) }
        val pay = running?.let { l.mainAmount(Life.on(it, it.nextDate)) } ?: 0L
        val i = interest(open, x.rate, r)
        return State(open, list.reversed(), minOf(pay, open + i), if (pay > 0) minOf(i, pay) else 0, if (open == 0L || running == null) null else end(l, x, open, running)?.first)
    }

    /** The day of the last payment and how much it is; null when the payment never brings it down. */
    private fun end(l: Ledger, x: Loan, open0: Cents, r: Recurring): Pair<LocalDate, Cents>? {
        var open = open0
        for (day in Life.dates(r.copy(endDate = null)).take(1200)) {
            val i = interest(open, x.rate, r)
            // The amount it runs on with: ours for the last payment doesn't count.
            val pay = l.mainAmount(if (oursEnds(r)) r.copy(laterFrom = null, laterCents = 0) else Life.on(r, day))
            if (open + i <= pay) return day to open + i
            if (pay <= i) return null
            open += i - pay
        }
        return null
    }

    /** The end [tick] wrote: the last payment is the one with its own amount. */
    private fun oursEnds(r: Recurring): Boolean = r.endDate != null && r.laterFrom == r.endDate && r.laterCents > 0

    /** Ends the payment by itself: the last one takes only what is left, and none comes after it. */
    fun tick(d: WalletData, today: LocalDate): WalletData {
        var out = d
        for (x in d.loans) {
            val r = payment(out, x) ?: continue
            val l = Ledger(out, today)
            val open = state(l, x).left
            // Paid in another currency: the last amount isn't known yet, so it only ends once nothing is open.
            val own = r.currency != null && r.currency != d.settings.currency
            val new = if (open == 0L) { if (Life.isOver(r) || Life.isPaused(r, today)) r else r.copy(endDate = r.nextDate.minusDays(1), laterFrom = null, laterCents = 0) }
                else if (Life.isOver(r) || own || (r.endDate != null && !oursEnds(r)) || (r.laterFrom != null && !oursEnds(r))) r
                else end(l, x, open, r).let { e -> if (e == null) (if (oursEnds(r)) r.copy(endDate = null, laterFrom = null, laterCents = 0) else r)
                    else r.copy(endDate = e.first, laterFrom = e.first, laterCents = e.second) }
            if (new != r) out = out.copy(recurring = out.recurring.map { if (it.id == r.id) new else it })
        }
        return out
    }

    /**
     * Adds a loan. [payment] is a new monthly payment to make (its id is given here), or [recId] one that is already there.
     */
    fun add(d: WalletData, name: String, total: Cents, open: Cents, rate: Double, recId: String?, payment: Recurring?, today: LocalDate, icon: String = "bank"): WalletData {
        var out = d
        var rec = recId
        // Booked first (its first day may be today), so that payment still lowers what is open.
        val after = d.nextId
        if (payment != null) { out = Ops.addRecurring(out, payment); rec = out.recurring.last().id }
        val (id, d1) = out.takeId()
        out = d1.copy(loans = d1.loans + Loan("l$id", name.trim(), max(total, open), open, after, rate.takeIf { it.isFinite() }?.coerceIn(0.0, 100.0) ?: 0.0, rec, icon))
        return tick(Ops.processRecurring(out, today), today)
    }

    private fun WalletData.change(id: String, f: (Loan) -> Loan) = copy(loans = loans.map { if (it.id == id) f(it) else it })

    /** "Correct": this is what the bank says is still open. */
    fun correct(d: WalletData, id: String, open: Cents, today: LocalDate): WalletData =
        reopen(d.change(id) { it.copy(openCents = max(0, open), totalCents = max(it.totalCents, open), afterId = d.nextId - 1) }, id, today)

    fun edit(d: WalletData, x: Loan, today: LocalDate): WalletData = reopen(d.change(x.id) { x }, x.id, today)

    /** Money is owed again after its payment had ended by itself: it goes on. */
    private fun reopen(d: WalletData, id: String, today: LocalDate): WalletData {
        val x = d.loans.firstOrNull { it.id == id } ?: return d
        val r = payment(d, x)
        val out = if (r != null && Life.isOver(r) && state(Ledger(d, today), x).left > 0) d.copy(recurring = d.recurring.map { if (it.id == r.id) it.copy(endDate = null, laterFrom = null, laterCents = 0) else it }) else d
        return tick(out, today)
    }

    /** "Paid extra": all of it lowers the loan; not part of the monthly limit. */
    fun extra(d: WalletData, id: String, cents: Cents, accountId: String, date: LocalDate, today: LocalDate): WalletData {
        val x = d.loans.firstOrNull { it.id == id } ?: return d
        if (cents <= 0) return d
        return tick(Ops.addTx(d, Tx(0, TxKind.BILL, cents, x.name, accountId, date, sourceId = source(id))).first, today)
    }

    /** Its entries and its payment stay; only the loan goes. */
    fun delete(d: WalletData, id: String): WalletData = d.copy(loans = d.loans.filter { it.id != id })

    fun openTotal(l: Ledger): Cents = l.data.loans.sumOf { state(l, it).left }
}

/** A thing with a value (25 Dec pick 70 A): a car, gold. In your net worth, never free or saved. */
data class Thing(val id: String, val name: String, val valueCents: Cents, val valuedOn: LocalDate, val icon: String = "tag")

object Things {
    fun add(d: WalletData, name: String, cents: Cents, today: LocalDate, icon: String): WalletData {
        val (id, d1) = d.takeId()
        return d1.copy(things = d1.things + Thing("y$id", name.trim(), max(0, cents), today, icon))
    }

    /** A new value counts from today; a new name alone keeps the day. */
    fun edit(d: WalletData, id: String, name: String, cents: Cents, today: LocalDate, icon: String): WalletData =
        d.copy(things = d.things.map { if (it.id == id) it.copy(name = name.trim(), valueCents = max(0, cents), valuedOn = if (cents != it.valueCents) today else it.valuedOn, icon = icon) else it })

    fun delete(d: WalletData, id: String): WalletData = d.copy(things = d.things.filter { it.id != id })

    /** Everything you own less what you owe: accounts, things and loans. */
    fun netWorth(l: Ledger): Cents = l.total + l.data.things.sumOf { it.valueCents } - Loans.openTotal(l)
}

/** "Paid in instalments" on + (25 Dec pick 67 A): a recurring payment that knows its last day. */
object Instalments {
    fun each(cents: Cents, n: Int): Cents = cents / n

    /** [t] is the entry as typed with the whole price; the first part is paid on its day. */
    fun start(d: WalletData, t: Tx, name: String, n: Int, color: Long, today: LocalDate): WalletData {
        if (n < 2 || t.amountCents < n) return d
        val part = each(t.amountCents, n)
        val r0 = Recurring("", name, part, 1, RepeatUnit.MONTH, t.date, t.accountId, color, note = t.memo, categoryId = t.categoryId)
        val last = Life.dates(r0).take(n).last()
        val rest = t.amountCents - part * (n - 1)
        val r = r0.copy(endDate = last, endSeen = last).let { if (rest == part) it else it.copy(laterFrom = last, laterCents = rest) }
        val d1 = Ops.addRecurring(d, r)
        val id = d1.recurring.last().id
        // The tag and the receipt stay on the part that was paid first.
        return Ops.processRecurring(d1, today).let { o -> o.copy(txs = o.txs.map { if (it.sourceId == id && it.date == t.date) it.copy(tags = t.tags, photo = t.photo, care = t.care) else it }) }
    }
}
