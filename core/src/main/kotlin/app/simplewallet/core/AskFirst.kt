package app.simplewallet.core

import java.time.LocalDate

/**
 * "Ask me first" for recurring payments and money in ([Recurring.ask]). A due one is not booked by itself:
 * Home asks "Did it arrive?" and it is booked only when you say yes (at its amount or one you type). Until
 * then balances don't change, and it never disappears by itself, however late it is.
 */
object AskFirst {
    /** One payment waiting for you to confirm it: [date] is the day it was due. */
    data class Waiting(val rec: Recurring, val date: LocalDate) {
        val id: String get() = rec.id
    }

    /** Is [r] due and waiting for a yes? */
    fun isWaiting(r: Recurring, today: LocalDate): Boolean = r.ask && !r.nextDate.isAfter(today) && !Life.isOver(r) && !Life.isOpenPause(r)

    /** Every payment waiting for a yes, oldest first (also the ones put off with "Not yet"). */
    fun waiting(d: WalletData, today: LocalDate): List<Waiting> =
        d.recurring.filter { isWaiting(it, today) }.map { Waiting(it, it.nextDate) }.sortedWith(compareBy({ it.date }, { it.rec.name }))

    /** The ones Home asks about today: waiting, and not put off until a later day. */
    fun toAsk(d: WalletData, today: LocalDate): List<Waiting> =
        waiting(d, today).filter { w -> w.rec.askAgain?.isAfter(today) != true }

    /**
     * "Yes": books the waiting payment of [id] on the day it was due, the way it would have been booked by itself
     * (savings part, shares; payday goal filling follows from the booked income). [amount] is a different amount,
     * in the currency the payment is kept in (null = the usual one). Its next date then moves on, so it's
     * booked exactly once; nothing happens when it isn't waiting.
     */
    fun confirm(d: WalletData, id: String, today: LocalDate, amount: Cents? = null, forGood: Boolean = false): WalletData {
        val r = d.recurring.firstOrNull { it.id == id } ?: return d
        if (!isWaiting(r, today) || !Ledger(d, today).hasRate(r.currency)) return d
        val use = if (amount != null && amount > 0) Life.on(r, r.nextDate).copy(amountCents = amount) else r
        val booked = Ops.bookRecurring(d, use, r.nextDate, today)
        val done = booked.copy(recurring = booked.recurring.map { if (it.id == id) Life.booked(it, r.nextDate).copy(askAgain = null) else it })
        return if (forGood && amount != null) fromNowOn(done, id, amount) else done
    }

    /** The price changed for good (25 Dec pick 28A): from the next one on it is [amount]; what is booked stays. */
    fun fromNowOn(d: WalletData, id: String, amount: Cents): WalletData = if (amount <= 0) d else
        d.copy(recurring = d.recurring.map { if (it.id == id) it.copy(amountCents = amount, laterFrom = null, laterCents = 0) else it })

    /** "Didn't come this time" (25 Dec pick 29A): nothing is booked, the next one is asked for on its day. */
    fun notThisTime(d: WalletData, id: String): WalletData =
        d.copy(recurring = d.recurring.map { r -> if (r.id == id && !Life.isOver(r) && !Life.isOpenPause(r)) Life.booked(r, r.nextDate).copy(askAgain = null) else r })

    /**
     * The next payment of [id] happened on [date]: booked on that day with [amount] (in the currency it is kept in,
     * null = the usual one) and [accountId] (null = its own), also when it came before its day. The next date moves on,
     * so it's booked exactly once.
     */
    fun arrived(d: WalletData, id: String, date: LocalDate, today: LocalDate, amount: Cents? = null, accountId: String? = null, forGood: Boolean = false): WalletData {
        val r = d.recurring.firstOrNull { it.id == id } ?: return d
        if (Life.isOver(r) || Life.isOpenPause(r) || !Ledger(d, today).hasRate(r.currency)) return d
        // In effect on the day it was due, so paying a day early doesn't change the price.
        val now = Life.on(r, r.nextDate)
        // [use] has no change planned any more, so booking it on a later day can't swap the amount.
        val use = now.copy(laterFrom = null, laterCents = 0, amountCents = amount?.takeIf { it > 0 } ?: now.amountCents, accountId = accountId?.takeIf { a -> d.accounts.any { it.id == a } } ?: r.accountId)
        val booked = Ops.bookRecurring(d, use, date, today)
        val done = booked.copy(recurring = booked.recurring.map { if (it.id == id) Life.booked(it, r.nextDate).copy(askAgain = null) else it })
        return if (forGood && amount != null) fromNowOn(done, id, amount) else done
    }

    /** "Not yet": Home asks again tomorrow. Nothing is booked and nothing moves. */
    fun notYet(d: WalletData, id: String, today: LocalDate): WalletData =
        d.copy(recurring = d.recurring.map { if (it.id == id && isWaiting(it, today)) it.copy(askAgain = today.plusDays(1)) else it })

    /**
     * Switches "Ask me first" for [id]. Switched off, anything still waiting is booked now, as it would have been
     * on its day.
     */
    fun setAsk(d: WalletData, id: String, on: Boolean, today: LocalDate): WalletData {
        val changed = d.copy(recurring = d.recurring.map { if (it.id == id) it.copy(ask = on, askAgain = null) else it })
        return if (on) changed else Ops.processRecurring(changed, today)
    }
}
