package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.abs

/**
 * What a bank line (import) or a bank app's notification really is (25 Dec repair 8): the salary Home still asks
 * about, rent due in two days, a planned payment, a move between your own accounts, or a receipt that is already here
 * in parts. Without this each of them would be counted a second time.
 */
object BankMatch {
    enum class How {
        /** A recurring payment or pay that is due or close: it is booked now, with this amount and day. */
        RECURRING,
        /** An open planned payment: it is marked as paid. */
        PLANNED,
        /** To or from another account of yours. */
        MOVE,
        /** Already here, split over several entries. */
        SPLIT
    }

    /** [id]: the recurring or planned payment, or the other account; [parts]: the entries of a split. */
    data class Match(val how: How, val id: String, val name: String, val parts: List<Cents> = emptyList())

    /** Recurring payments booked by a line come at most this many days early or late. */
    const val DAYS = 3L
    private val MOVE_WORDS = Regex("(?iu)\\b(umbuchung|übertrag|uebertrag|eigenübertrag|own transfer|internal transfer|transfer (to|from) savings|transfer savings|virement interne|traspaso|giroconto|transferência interna|przelew własny|virman)\\b")

    fun words(s: String): List<String> = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /** One name found in the other, whole words only ("Netflix" in "NETFLIX.COM 12/26"). */
    fun sameName(a: String, b: String): Boolean {
        val x = words(a); val y = words(b)
        if (x.isEmpty() || y.isEmpty()) return false
        fun inside(n: List<String>, h: List<String>) = n.joinToString(" ").length >= 3 && h.windowed(n.size).any { it == n }
        return inside(x, y) || inside(y, x)
    }

    /**
     * [cents] is what left (below 0) or arrived in [accountId], in [cur] (null = main). [usedTx] and [usedIds] hold what
     * earlier lines already took, so one payment never answers for two lines.
     */
    fun find(d: WalletData, cents: Cents, date: LocalDate, text: String, accountId: String?, cur: String? = null, usedTx: Set<Long> = emptySet(), usedIds: Set<String> = emptySet()): Match? {
        val out = cents < 0
        val amt = abs(cents)
        val l = Ledger(d, date)
        val code = cur?.takeIf { it != d.settings.currency }
        fun near(x: LocalDate, days: Long) = abs(x.toEpochDay() - date.toEpochDay()) <= days
        fun here(t: Tx) = accountId == null || t.accountId == accountId

        // Already here in parts: a split receipt, or a payback that was more than what was owed.
        val kinds = if (out) setOf(TxKind.OUT, TxKind.BILL) else setOf(TxKind.IN, TxKind.REPAY)
        val pool = d.txs.filter { it.kind in kinds && here(it) && it.id !in usedTx && near(it.date, DAYS) }
        val groups = pool.filter { it.group != null }.groupBy { it.group }.values +
            (if (out) emptyList() else pool.groupBy { it.date to it.accountId }.values.flatMap { ts -> ts.filter { it.kind == TxKind.REPAY }.flatMap { r -> ts.filter { it.kind == TxKind.IN }.map { listOf(r, it) } } })
        groups.firstOrNull { ts -> ts.size > 1 && ts.sumOf { l.amountIn(it, code) } == amt }
            ?.let { ts -> return Match(How.SPLIT, ts.joinToString(",") { it.id.toString() }, ts.first().title, ts.map { l.amountIn(it, code) }) }

        // A recurring payment or pay that waits for a yes, or comes within a few days.
        fun close(r: Recurring): Boolean {
            val usual = if (r.currency?.takeIf { it != d.settings.currency } == code) r.amountCents else l.fromMain(l.mainAmount(r), code)
            val named = sameName(r.name, text)
            val gap = abs(usual - amt)
            val waits = r.ask && !r.nextDate.isAfter(date)
            return when {
                gap == 0L -> near(r.nextDate, if (named || waits) 10 else DAYS)
                // Pay and bills that vary a little: only with the name, or when Home is waiting for exactly this.
                named -> gap * 4 <= usual && near(r.nextDate, 10)
                r.income && waits -> gap * 5 <= usual && near(r.nextDate, 10) && usual >= 50_000
                else -> false
            }
        }
        d.recurring.filter { it.income == !out && it.id !in usedIds && it.stockId == null && (accountId == null || it.accountId == accountId || sameName(it.name, text)) && Life.dates(it).firstOrNull() == it.nextDate && close(it) }
            .minByOrNull { abs(it.nextDate.toEpochDay() - date.toEpochDay()) * 2 + if (sameName(it.name, text)) 0 else 1 }
            ?.let { return Match(How.RECURRING, it.id, it.name) }

        if (out) l.openPlanned.filter { it.kind != TxKind.MOVE && it.id !in usedIds && l.fromMain(it.amountCents, code) == amt && (sameName(it.name, text) || it.date?.let { x -> near(x, DAYS) } == true) }
            .minByOrNull { p -> p.date?.let { abs(it.toEpochDay() - date.toEpochDay()) } ?: 99 }?.let { return Match(How.PLANNED, it.id, it.name) }

        // Between your own accounts: the text names one, or says it is a transfer and there is just one savings account.
        val others = d.accounts.filter { it.id != accountId && !it.archived && it.kind != AccountKind.CASH }
        val named = others.filter { a -> words(a.name).let { n -> n.joinToString(" ").length >= 4 && words(text).windowed(n.size).any { it == n } } }
        val to = named.singleOrNull() ?: others.filter { it.savings == SavingsMode.WHOLE }.singleOrNull()?.takeIf { MOVE_WORDS.containsMatchIn(text) }
        return to?.let { Match(How.MOVE, it.id, it.name) }
    }

    /** Books what [m] says for a line of [cents] in [cur] on [date]; [tx] is the plain entry it would have been. */
    fun apply(d: WalletData, m: Match, tx: Tx, today: LocalDate): WalletData = when (m.how) {
        How.SPLIT -> d
        How.RECURRING -> {
            val r = d.recurring.firstOrNull { it.id == m.id }
            if (r == null) Ops.addTx(d, tx).first else {
                val code = r.currency?.takeIf { it != d.settings.currency }
                val amount = if (code == null) tx.amountCents else tx.fx?.takeIf { it.code == code }?.cents
                AskFirst.arrived(d, m.id, tx.date, today, amount, tx.accountId)
            }
        }
        How.PLANNED -> Ops.payPlanned(d, m.id, tx.date, tx.amountCents, tx.accountId)
        How.MOVE -> {
            val out = tx.kind == TxKind.OUT
            Ops.addTx(d, tx.copy(kind = TxKind.MOVE, accountId = if (out) tx.accountId else m.id, toAccountId = if (out) m.id else tx.accountId, categoryId = null)).first
        }
    }
}
