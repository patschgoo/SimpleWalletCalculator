package app.simplewallet.core

import java.time.LocalDate

/**
 * "Fresh start" (28 Dec picks 1A, 3B, 5B): from here on the month bar counts only what is new. It is only a mark:
 * no entry changes, what is left stays the same, and taking it back shows the whole month again, with everything
 * that came in or went out since. Entries up to [lastId] on that [date] were there before.
 */
data class FreshStart(val date: LocalDate, val lastId: Long) {
    fun counts(t: Tx): Boolean = t.date.isAfter(date) || t.date == date && t.id > lastId
}

object Fresh {
    /** The fresh start in effect: this budget month's; the next month starts normally again. Not on a trip. */
    fun of(l: Ledger): FreshStart? = l.data.freshStart?.takeIf {
        !l.data.settings.travelMode && !it.date.isAfter(l.today) && l.period.monthOf(it.date) == l.curMonth &&
            (Limits.mode(l.data, l.curMonth) == LimitMode.KEEP || l.monthStats(l.curMonth).limitCents > 0)
    }

    /** Whether something is used up, so that starting again changes the bar. */
    fun useful(l: Ledger): Boolean = !l.data.settings.travelMode && l.barStats.let { st ->
        (l.data.settings.limitMode == LimitMode.KEEP || l.monthStats(l.curMonth).limitCents > 0) && (st.leftCents <= 0 || st.leftCents < st.wholeCents)
    }

    /** What was spent this month before the fresh start. */
    fun spentBefore(l: Ledger): Cents = maxOf(0, l.monthStats(l.curMonth).spentCents - l.barStats.spentCents)

    /** Starts again with what is left now; without anything left there is nothing to start with (pick 7A). */
    fun start(d: WalletData, today: LocalDate): WalletData =
        if (d.settings.travelMode || Ledger(d, today).let { it.monthStats(it.curMonth).leftCents } <= 0) d
        else d.copy(freshStart = FreshStart(today, d.nextId - 1))

    /** An old purchase typed in after the fresh start: how much less is left, and what is left now (2 Jan pick 4A). Null for anything else. */
    fun lateSpend(before: WalletData, after: WalletData, today: LocalDate): Pair<Cents, Cents>? {
        val l = Ledger(before, today)
        val from = of(l) ?: return null
        if (after.txs.none { it.id >= before.nextId && it.kind == TxKind.OUT && !from.counts(it) }) return null
        val now = Ledger(after, today).barStats.leftCents
        return (l.barStats.leftCents - now).takeIf { it > 0 }?.let { it to now }
    }

    /** The whole month counts again. */
    fun back(d: WalletData): WalletData = d.copy(freshStart = null)
}
