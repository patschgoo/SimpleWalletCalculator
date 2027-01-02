package app.simplewallet.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Planned payments that never got a date (2 Jan pick 3A): they don't lower what is left, so nothing reminds you of
 * them. Home asks about one after two months, and again two months after "Still planned".
 */
object NoDate {
    const val MONTHS = 2L

    /** Notes since when a payment has no date; older ones count from the first look. A date ends it. */
    fun stamp(d: WalletData, today: LocalDate): WalletData {
        if (d.planned.none { !it.done && (it.date == null) != (it.since != null) }) return d
        return d.copy(planned = d.planned.map { p -> if (p.done) p else if (p.date != null) p.copy(since = null, asked = null) else if (p.since == null) p.copy(since = today) else p })
    }

    /** The one to ask about now: the longest waiting first. Paying back borrowed money has its own place, hidden ones stay quiet. */
    fun toAsk(l: Ledger): Planned? = l.openPlanned
        .filter { p -> p.date == null && p.since != null && "p:${p.id}" !in l.data.hidden && !l.holdDefault(p.id, null) && !(p.asked ?: p.since).plusMonths(MONTHS).isAfter(l.today) }
        .minByOrNull { it.since!! }

    /** How many months [p] has been without a date. */
    fun months(p: Planned, today: LocalDate): Int = ChronoUnit.MONTHS.between(p.since ?: today, today).toInt()

    private fun change(d: WalletData, id: String, f: (Planned) -> Planned) = d.copy(planned = d.planned.map { if (it.id == id) f(it) else it })

    fun still(d: WalletData, id: String, today: LocalDate): WalletData = change(d, id) { it.copy(asked = today) }

    /** With its date the money is held back as usual. */
    fun setDay(d: WalletData, id: String, day: LocalDate): WalletData = change(d, id) { it.copy(date = day, hold = null, since = null, asked = null) }
}
