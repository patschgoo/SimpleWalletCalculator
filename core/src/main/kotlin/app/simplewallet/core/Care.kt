package app.simplewallet.core

import java.time.LocalDate

/** Set on a receipt (25 Dec pick 120 A): the last day to bring it back, the last day of its warranty, or any day. */
data class Care(val returnBy: LocalDate? = null, val warrantyBy: LocalDate? = null, val remindBy: LocalDate? = null) {
    val any: Boolean get() = returnBy != null || warrantyBy != null || remindBy != null

    enum class What { RETURN, WARRANTY, DAY }

    /** One reminder that is due now: [last] is the day it is about. */
    data class Due(val tx: Tx, val what: What, val last: LocalDate)

    companion object {
        const val RETURN_DAYS = 14L
        const val WARRANTY_YEARS = 2L

        fun returnBy(bought: LocalDate): LocalDate = bought.plusDays(RETURN_DAYS)
        fun warrantyBy(bought: LocalDate): LocalDate = bought.plusYears(WARRANTY_YEARS)

        /** From when it is said: 3 days before the last day to return it, a month before the warranty ends, a day of your own on that day. */
        fun from(what: What, last: LocalDate): LocalDate = when (what) {
            What.RETURN -> last.minusDays(3)
            What.WARRANTY -> last.minusMonths(1)
            What.DAY -> last
        }

        /** What to say today. A day of your own is still said up to 5 days later, when the phone was off. Money back for it: nothing left to return. */
        fun due(d: WalletData, today: LocalDate): List<Due> = d.txs.filter { it.care != null }.flatMap { t ->
            val c = t.care!!
            listOfNotNull(
                c.returnBy?.takeIf { d.txs.none { r -> r.kind == TxKind.IN && r.refundOf == t.id } }?.let { Due(t, What.RETURN, it) },
                c.warrantyBy?.let { Due(t, What.WARRANTY, it) }, c.remindBy?.let { Due(t, What.DAY, it) }
            )
        }.filter { !today.isBefore(from(it.what, it.last)) && !today.isAfter(if (it.what == What.DAY) it.last.plusDays(5) else it.last) }
    }
}
