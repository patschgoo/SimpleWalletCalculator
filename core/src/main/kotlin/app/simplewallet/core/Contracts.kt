package app.simplewallet.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Contracts and price rises on recurring payments (14 Dec pick 9B). A contract has a minimum term end and a
 * notice period; if it isn't cancelled in time it runs on for [Recurring.renewMonths]. "Price up" compares the
 * last two bookings you already have, so it needs nothing new from you.
 */
object Contracts {
    data class Status(val end: LocalDate, val cancelBy: LocalDate, val daysLeft: Long)

    /** Notice periods offered on the form: (count, unit). */
    val NOTICES = listOf(0 to RepeatUnit.WEEK, 2 to RepeatUnit.WEEK, 4 to RepeatUnit.WEEK, 1 to RepeatUnit.MONTH, 3 to RepeatUnit.MONTH, 6 to RepeatUnit.MONTH)

    /** Days before "cancel by" that the badge shows up and the reminder comes. */
    const val BADGE_DAYS = 60L
    const val REMIND_DAYS = 14L

    fun cancelBy(r: Recurring, end: LocalDate): LocalDate = when (r.noticeUnit) {
        RepeatUnit.WEEK -> end.minusWeeks(r.notice.toLong())
        else -> end.minusMonths(r.notice.toLong())
    }

    /** The term end that still matters today: past ends roll on by the renewal until cancelling is possible again. */
    fun status(r: Recurring, today: LocalDate): Status? {
        // An end is set: it is cancelled already, so there is nothing left to warn about (25 Dec pick 32A).
        val first = r.contractEnd?.takeIf { !Life.isOver(r) && r.endDate == null } ?: return null
        var end = first
        var k = 0L
        // Always from the original date, so a 31st stays the month's last day (audit RED-105).
        while (cancelBy(r, end).isBefore(today) && k < 600) { k++; end = first.plusMonths(k * r.renewMonths.coerceAtLeast(1)) }
        val by = cancelBy(r, end)
        return Status(end, by, ChronoUnit.DAYS.between(today, by))
    }

    /** Shown as a "Cancel by" badge: within [BADGE_DAYS]. */
    fun soon(r: Recurring, today: LocalDate): Status? = status(r, today)?.takeIf { it.daysLeft <= BADGE_DAYS }

    /** "I've cancelled": it ends with the term that is running now, and the warnings stop. */
    fun cancelled(d: WalletData, id: String, today: LocalDate): WalletData = d.copy(recurring = d.recurring.map { r ->
        if (r.id != id) r else status(r, today)?.let { r.copy(endDate = it.end, endSeen = null) } ?: r
    })

    /** Recurring payments whose last day to cancel is within [REMIND_DAYS] (for the daily reminder). */
    fun toRemind(d: WalletData, today: LocalDate): List<Pair<Recurring, Status>> =
        d.recurring.filter { !it.income }.mapNotNull { r -> status(r, today)?.takeIf { it.daysLeft in 0..REMIND_DAYS }?.let { r to it } }

    /**
     * How much more the last booking cost than the one before (null = not higher). Only for payments in the main
     * currency (foreign ones move with the rate), and only while the last booking is recent (90 days).
     */
    fun priceRise(d: WalletData, r: Recurring, today: LocalDate): Cents? {
        // "Ask me first" payments vary on purpose (electricity): no "Price up" for them (audit RED-105).
        if (r.income || r.currency != null || r.ask) return null
        val booked = d.txs.filter { it.sourceId == r.id && (it.kind == TxKind.BILL || it.kind == TxKind.OUT) && it.fx == null }.sortedWith(compareBy({ it.date }, { it.id }))
        if (booked.size < 2) return null
        val last = booked.last()
        val prev = booked[booked.size - 2]
        if (last.date.isBefore(today.minusDays(90))) return null
        return (last.amountCents - prev.amountCents).takeIf { it > 0 }
    }
}
