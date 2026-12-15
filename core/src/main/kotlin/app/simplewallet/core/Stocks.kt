package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Stocks linked to money (picks 13 Dec: 4C, 5A, 6A, 7B, 8B, 9A, 10B). A buy takes money from the depot's cash and adds
 * shares; a sale adds money and takes shares off; a dividend is money in that names its stock. Amounts, prices, fees
 * and costs are in the depot's own currency. Selling is not money in (it swaps stock for cash, both already in the
 * net worth); fee and tax count as spending.
 */
object Stocks {
    const val DIVIDEND_CAT = "in_int"
    private const val EPS = 1e-9

    fun depot(d: WalletData, accountId: String?): Account? = d.accounts.firstOrNull { it.id == accountId && it.kind == AccountKind.DEPOT }
    fun stock(d: WalletData, accountId: String?, stockId: String?): Stock? = depot(d, accountId)?.stocks?.firstOrNull { it.id == stockId }

    /** The depot holding [stockId]. */
    fun depotOf(d: WalletData, stockId: String?): Account? = d.accounts.firstOrNull { a -> a.kind == AccountKind.DEPOT && a.stocks.any { it.id == stockId } }

    /** Gain on the shares held (value minus what was paid), or null when the buy cost isn't known. */
    fun gain(s: Stock): Cents? = if (s.costCents > 0 && s.shares > EPS) s.valueCents - s.costCents else null

    /** [gain] as a percentage of the cost. */
    fun gainPercent(s: Stock): Double? = gain(s)?.let { it * 100.0 / s.costCents }

    /** Average price paid per share, or null. */
    fun avgPrice(s: Stock): Cents? = if (s.costCents > 0 && s.shares > EPS) Math.round(s.costCents / s.shares) else null

    private fun setStock(d: WalletData, accountId: String, s: Stock): WalletData = Ops.upsertStock(d, accountId, s)

    private fun tradeTx(d: WalletData, native: Cents, title: String, accountId: String, date: LocalDate, trade: Trade): Tx =
        Ops.nativeTx(d, TxKind.TRADE, native, title, accountId, date).copy(trade = trade)

    /**
     * Buys [shares] at [priceCents] (+ [feeCents]) from the depot's cash. With [topUpFrom], [topUpCents] (in the main
     * currency) first moves there from that account (pick 6A: "Top up from Girokonto"). [now] stamps the new price.
     */
    fun buy(
        d: WalletData, accountId: String, stockId: String, shares: Double, priceCents: Cents, feeCents: Cents,
        date: LocalDate, now: String, topUpFrom: String? = null, topUpCents: Cents = 0
    ): WalletData {
        val s = stock(d, accountId, stockId) ?: return d
        if (!(shares > EPS) || priceCents < 0) return d
        var out = d
        if (topUpFrom != null && topUpCents > 0 && topUpFrom != accountId)
            out = Ops.addTx(out, Tx(0, TxKind.MOVE, topUpCents, s.name, topUpFrom, date, toAccountId = accountId)).first
        val cost = Math.round(shares * priceCents) + max(0, feeCents)
        val trade = Trade(stockId, shares, priceCents, max(0, feeCents))
        out = Ops.addTx(out, tradeTx(out, -cost, s.name, accountId, date, trade)).first
        // Cost stays unknown (0) when it was unknown for shares already held.
        val known = s.costCents > 0 || s.shares <= EPS
        return setStock(out, accountId, s.copy(shares = s.shares + shares, costCents = if (known) s.costCents + cost else 0,
            priceCents = priceCents, priceAt = now, priceTyped = true))
    }

    /**
     * Sells [shares] for [netCents] that arrived in the depot's cash (after [feeCents] and [taxCents], which are only
     * recorded as spending). The cost of the sold shares leaves with them (average cost).
     */
    fun sell(
        d: WalletData, accountId: String, stockId: String, shares: Double, netCents: Cents, feeCents: Cents, taxCents: Cents,
        date: LocalDate, now: String
    ): WalletData {
        val s = stock(d, accountId, stockId) ?: return d
        val n = min(shares, s.shares)
        if (!(n > EPS) || netCents < 0) return d
        val fee = max(0, feeCents); val tax = max(0, taxCents)
        val gross = netCents + fee + tax
        val price = Math.round(gross / n)
        val costOut = if (s.costCents > 0) Math.round(s.costCents * (n / s.shares)) else 0
        val trade = Trade(stockId, -n, price, fee, tax, costOut)
        val out = Ops.addTx(d, tradeTx(d, netCents, s.name, accountId, date, trade)).first
        val left = s.shares - n
        return setStock(out, accountId, s.copy(shares = if (left < EPS) 0.0 else left, costCents = if (left < EPS) 0 else max(0, s.costCents - costOut),
            priceCents = if (price > 0) price else s.priceCents, priceAt = if (price > 0) now else s.priceAt, priceTyped = price > 0 || s.priceTyped))
    }

    /** A dividend (or, with [stockId] null, interest on the depot's cash) into [intoAccount]: money in, not income. */
    fun dividend(d: WalletData, depotId: String, stockId: String?, cents: Cents, intoAccount: String, date: LocalDate, title: String): WalletData {
        if (cents <= 0) return d
        val cat = d.categories.firstOrNull { it.id == DIVIDEND_CAT }?.id
        val t = Tx(0, TxKind.IN, cents, title, intoAccount, date, categoryId = cat, trade = stockId?.let { Trade(it) })
        // A dividend into the depot is in its own currency; elsewhere it's a plain amount in the main currency.
        val tx = if (intoAccount == depotId) Ops.nativeTx(d, TxKind.IN, cents, title, intoAccount, date).copy(categoryId = cat, trade = t.trade) else t
        return Ops.addTx(d, tx).first
    }

    /**
     * A buy whose shares were sold since can't go first (audit LOGIC-109): deleting it and then the sale would
     * leave shares that were never bought. Delete the sale first.
     */
    fun blocksDelete(d: WalletData, t: Tx): Boolean {
        val r = t.trade ?: return false
        if (t.kind != TxKind.TRADE || r.shares < EPS) return false
        val s = depotOf(d, r.stockId)?.stocks?.firstOrNull { it.id == r.stockId } ?: return false
        return s.shares + EPS < r.shares
    }

    /** What deleting a trade undoes: its shares go back (a buy's shares off, a sale's shares and their cost back on). */
    fun undo(d: WalletData, t: Tx): WalletData {
        val r = t.trade ?: return d
        if (t.kind != TxKind.TRADE || abs(r.shares) < EPS) return d
        val a = depotOf(d, r.stockId) ?: return d
        val s = a.stocks.first { it.id == r.stockId }
        val shares = max(0.0, s.shares - r.shares)
        val cost = if (r.shares > 0) {
            // A buy: its cost comes off again (stays unknown if it was).
            if (s.costCents > 0) max(0, s.costCents - (abs(nativeAmount(d, t)))) else 0
        } else s.costCents + r.costCents
        return setStock(d, a.id, s.copy(shares = if (shares < EPS) 0.0 else shares, costCents = if (shares < EPS) 0 else cost))
    }

    /** A trade's amount in its depot's own currency. */
    fun nativeAmount(d: WalletData, t: Tx): Cents {
        val l = Ledger(d)
        return l.amountIn(t, l.curOf(l.account(t.accountId)))
    }

    /** Fee and tax of the month's trades as spending entries (Fees & bank, Taxes paid), in the main currency. */
    fun costsAsSpending(l: Ledger, txs: List<Tx>): List<Tx> = txs.filter { it.kind == TxKind.TRADE && it.trade != null }.flatMap { t ->
        val r = t.trade!!
        val code = l.curOf(l.account(t.accountId))
        listOfNotNull(
            r.feeCents.takeIf { it > 0 }?.let { Tx(t.id, TxKind.OUT, l.toMain(it, code), t.title, t.accountId, t.date, categoryId = catOr(l, "fees")) },
            r.taxCents.takeIf { it > 0 }?.let { Tx(t.id, TxKind.OUT, l.toMain(it, code), t.title, t.accountId, t.date, categoryId = catOr(l, "taxpaid")) }
        )
    }

    private fun catOr(l: Ledger, id: String): String = if (l.data.categories.any { it.id == id && !it.isIncome }) id else "other"

    /** Entries of one stock, newest first: buys, sales and its dividends. */
    fun history(d: WalletData, stockId: String): List<Tx> =
        d.txs.filter { it.trade?.stockId == stockId }.sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })

    /** Dividends of a stock in [year], in the main currency. */
    fun dividendsIn(d: WalletData, stockId: String, year: Int): Cents =
        d.txs.filter { it.kind == TxKind.IN && it.trade?.stockId == stockId && it.date.year == year }.sumOf { it.amountCents }

    /** A depot's year: dividends and interest that came in for it, and what sales brought into its cash (main currency). */
    data class Year(val dividendsCents: Cents, val soldCents: Cents)

    fun year(d: WalletData, a: Account, year: Int): Year {
        val ids = a.stocks.map { it.id }.toSet()
        val div = d.txs.filter { t -> t.kind == TxKind.IN && t.date.year == year && (t.trade?.stockId in ids || (t.accountId == a.id && t.categoryId == DIVIDEND_CAT)) }.sumOf { it.amountCents }
        val sold = d.txs.filter { it.kind == TxKind.TRADE && it.accountId == a.id && it.date.year == year && it.amountCents > 0 }.sumOf { it.amountCents }
        return Year(div, sold)
    }

    /** Sales booked in a month (main currency): shown on Budget › Money in as "not money in". */
    fun soldIn(l: Ledger, m: java.time.YearMonth): Cents = l.booked.filter { it.kind == TxKind.TRADE && it.amountCents > 0 && l.inMonth(it, m) }.sumOf { it.amountCents }

    /**
     * One run of a savings plan: the money moves from the plan's account to its depot and buys the stock at its
     * latest price (fractional shares, no fee). Without a price it only moves the money.
     */
    fun bookPlan(d: WalletData, r: Recurring, date: LocalDate): WalletData {
        val a = depot(d, r.depotId) ?: return d
        val s = a.stocks.firstOrNull { it.id == r.stockId }
        val l = Ledger(d)
        val main = l.mainAmount(r)
        var out = Ops.addTx(d, Tx(0, TxKind.MOVE, main, r.name, r.accountId, date, toAccountId = a.id, sourceId = r.id)).first
        if (s == null || s.priceCents <= 0) return out
        val native = Ledger(out).fromMain(main, Ledger(out).curOf(a))
        val shares = Math.floor(native.toDouble() / s.priceCents * 1e6) / 1e6
        if (shares <= EPS) return out
        val cost = Math.round(shares * s.priceCents)
        val known = s.costCents > 0 || s.shares <= EPS
        out = Ops.addTx(out, tradeTx(out, -cost, s.name, a.id, date, Trade(s.id, shares, s.priceCents)).copy(sourceId = r.id)).first
        return setStock(out, a.id, s.copy(shares = s.shares + shares, costCents = if (known) s.costCents + cost else 0))
    }

    /** A savings plan's shares at today's price, for "≈ 0,4612 shares". */
    fun planShares(d: WalletData, r: Recurring): Double? {
        val a = depot(d, r.depotId) ?: return null
        val s = a.stocks.firstOrNull { it.id == r.stockId } ?: return null
        if (s.priceCents <= 0) return null
        val l = Ledger(d)
        return l.fromMain(l.mainAmount(r), l.curOf(a)).toDouble() / s.priceCents
    }
}
