package app.simplewallet.core

/**
 * Which currency a new entry on + starts in, and whether it can be changed.
 * - Cash is real bills: paying from (or receiving into) a cash account is always in its own currency.
 * - A move is typed in what left the From account; between two accounts in the same currency it is locked to that one.
 * - Otherwise the trip currency in travel mode (Spent, Received), else Settings › "New entries start in".
 */
object PlusCurrency {
    data class Start(val code: String, val locked: Boolean)

    fun start(d: WalletData, kind: TxKind, fromId: String?, toId: String?): Start {
        val s = d.settings
        val main = s.currency
        val l = Ledger(d)
        val from = l.account(fromId)
        val fromCur = from?.currency ?: main
        if (kind == TxKind.MOVE) {
            val toCur = l.account(toId)?.currency ?: main
            return Start(fromCur, true).also { if (fromCur == toCur) return it }
        }
        if (from?.kind == AccountKind.CASH) return Start(fromCur, true)
        s.tripCurrency?.takeIf { s.travelMode && (kind == TxKind.OUT || kind == TxKind.IN) && it != main }?.let { return Start(it, false) }
        return Start(default(s), false)
    }

    /** The currency set in Settings › "New entries start in". */
    fun default(s: Settings): String = when (s.plusStart) {
        PlusStart.MAIN -> null
        PlusStart.SHOWN -> s.showIn
        PlusStart.LAST -> s.lastPicked
        PlusStart.FIXED -> s.plusFixed
    }?.takeIf { Currency.known(it) } ?: s.currency
}
