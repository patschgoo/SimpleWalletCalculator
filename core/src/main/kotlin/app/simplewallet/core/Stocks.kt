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
        date: LocalDate, now: String, topUpFrom: String? = null, topUpCents: Cents = 0,
        /** The exact price in cents (0,1249 € = 12.49); null = [priceCents]. */
        fine: Double? = null
    ): WalletData {
        val s = stock(d, accountId, stockId) ?: return d
        if (!(shares > EPS) || priceCents < 0) return d
        var out = d
        if (topUpFrom != null && topUpCents > 0 && topUpFrom != accountId)
            out = Ops.addTx(out, Tx(0, TxKind.MOVE, topUpCents, s.name, topUpFrom, date, toAccountId = accountId)).first
        val cost = Math.round(shares * (fine ?: priceCents.toDouble())) + max(0, feeCents)
        val trade = Trade(stockId, shares, priceCents, max(0, feeCents))
        out = Ops.addTx(out, tradeTx(out, -cost, s.name, accountId, date, trade)).first
        // Cost stays unknown (0) when it was unknown for shares already held.
        val known = s.costCents > 0 || s.shares <= EPS
        // Logged for an earlier day (25 Dec pick 73 A): that day's price isn't today's.
        if (s.priceCents > 0 && earlier(date, now)) return setStock(out, accountId, s.copy(shares = s.shares + shares, costCents = if (known) s.costCents + cost else 0))
        return setStock(out, accountId, s.copy(shares = s.shares + shares, costCents = if (known) s.costCents + cost else 0,
            priceCents = priceCents, priceAt = now, priceTyped = true, priceFine = fine))
    }

    private fun earlier(date: LocalDate, now: String): Boolean = runCatching { LocalDate.parse(now.take(10)) }.getOrNull()?.let { date.isBefore(it) } == true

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
        val fresh = price > 0 && !(s.priceCents > 0 && earlier(date, now))
        return setStock(out, accountId, s.copy(shares = if (left < EPS) 0.0 else left, costCents = if (left < EPS) 0 else max(0, s.costCents - costOut),
            priceCents = if (fresh) price else s.priceCents, priceAt = if (fresh) now else s.priceAt, priceTyped = fresh || s.priceTyped))
    }

    /**
     * A dividend (or, with [stockId] null, interest on the depot's cash) into [intoAccount]: money in, not income.
     * [cents] is what arrived; [taxCents] what was taken off before (pick 1A: counts as spending, Taxes paid). Both
     * are in the depot's currency when it goes into the depot, else in the main currency. With [reinvest] (pick 3A)
     * and the money in the depot, it buys more of the stock right away at its latest price (part shares, no fee).
     */
    fun dividend(
        d: WalletData, depotId: String, stockId: String?, cents: Cents, intoAccount: String, date: LocalDate, title: String,
        taxCents: Cents = 0, reinvest: Boolean = false
    ): WalletData {
        if (cents <= 0) return d
        val cat = d.categories.firstOrNull { it.id == DIVIDEND_CAT }?.id
        val trade = stockId?.let { Trade(it, taxCents = max(0, taxCents)) }
        val t = Tx(0, TxKind.IN, cents, title, intoAccount, date, categoryId = cat, trade = trade)
        // A dividend into the depot is in its own currency; elsewhere it's a plain amount in the main currency.
        val tx = if (intoAccount == depotId) Ops.nativeTx(d, TxKind.IN, cents, title, intoAccount, date).copy(categoryId = cat, trade = trade) else t
        val out = Ops.addTx(d, tx).first
        val s = stock(out, depotId, stockId)
        if (!reinvest || intoAccount != depotId || s == null || s.price <= 0) return out
        val shares = reinvestShares(cents, s.price)
        if (shares <= EPS) return out
        // Like a Buy, but the stock keeps its price as it is (nothing was typed).
        val cost = Math.round(shares * s.price)
        val known = s.costCents > 0 || s.shares <= EPS
        val out2 = Ops.addTx(out, tradeTx(out, -cost, s.name, depotId, date, Trade(s.id, shares, s.priceCents))).first
        return setStock(out2, depotId, s.copy(shares = s.shares + shares, costCents = if (known) s.costCents + cost else 0))
    }

    /** Part shares a reinvested [cents] buys at [priceCents] (6 decimals, never more than the money). */
    fun reinvestShares(cents: Cents, price: Double): Double = if (price <= 0) 0.0 else Math.floor(cents / price * 1e6) / 1e6

    /**
     * A split (pick 4A): each old share becomes [ratio] shares (4.0 for 1:4; 0.25 for a 4:1 reverse split). The price
     * goes down by as much and what you paid stays; the history gets a "Split" line. Deleting it undoes it.
     */
    fun split(d: WalletData, accountId: String, stockId: String, ratio: Double, date: LocalDate): WalletData {
        val s = stock(d, accountId, stockId) ?: return d
        if (!ratio.isFinite() || ratio <= 0 || abs(ratio - 1) < EPS || s.shares <= EPS) return d
        val now = s.shares * ratio
        val trade = Trade(stockId, now - s.shares, 0, split = ratio)
        val out = Ops.addTx(d, tradeTx(d, 0, s.name, accountId, date, trade)).first
        return setStock(out, accountId, s.copy(shares = now, priceCents = Math.round(s.priceCents / ratio),
            divPerShare = Math.round(s.divPerShare / ratio)))
    }

    /** By how much later splits multiplied the shares of [t] (1.0 without one): 10 old shares are 40 of today's after 1:4. */
    fun splitAfter(d: WalletData, t: Tx): Double {
        val id = t.trade?.stockId ?: return 1.0
        return d.txs.filter { it.kind == TxKind.TRADE && it.trade != null && it.trade.stockId == id && it.trade.split > 0 && isAfter(it, t) }
            .fold(1.0) { f, s -> f * s.trade!!.split }
    }

    private fun isAfter(a: Tx, b: Tx) = a.id != b.id && (a.date.isAfter(b.date) || (a.date == b.date && a.id > b.id))

    /** [shares] fewer (or more, below 0) before later splits: the shares those splits added change along. */
    private fun fixSplits(d: WalletData, t: Tx, shares: Double): WalletData {
        val id = t.trade!!.stockId
        val later = d.txs.filter { it.trade != null && it.trade.stockId == id && it.trade.split > 0 && isAfter(it, t) }.sortedWith(compareBy({ it.date }, { it.id }))
        if (later.isEmpty()) return d
        var n = shares
        val add = HashMap<Long, Double>()
        for (s in later) { val r = s.trade!!.split; add[s.id] = n * (r - 1); n *= r }
        return d.copy(txs = d.txs.map { x -> add[x.id]?.let { x.copy(trade = x.trade!!.copy(shares = x.trade.shares - it)) } ?: x })
    }

    /**
     * A buy whose shares were sold since can't go first (audit LOGIC-109): deleting it and then the sale would
     * leave shares that were never bought. Delete the sale first.
     */
    fun blocksDelete(d: WalletData, t: Tx): Boolean {
        val r = t.trade ?: return false
        if (t.kind != TxKind.TRADE || r.shares < EPS || r.split > 0) return false
        val s = depotOf(d, r.stockId)?.stocks?.firstOrNull { it.id == r.stockId } ?: return false
        return s.shares + EPS < r.shares * splitAfter(d, t)
    }

    /** 19 Dec pick 3A: a plain buy or sale can be changed in place (not splits, coin sends/swaps/rewards or coin fees). */
    fun canEdit(t: Tx): Boolean {
        val r = t.trade ?: return false
        return t.kind == TxKind.TRADE && r.split <= 0 && r.move == null && r.feeCoins <= 0 && abs(r.shares) > EPS
    }

    /**
     * Changes a buy's shares, price, fee and date in place (pick 3A). The depot's cash follows the entry's new amount,
     * the stock's shares and what you paid follow the difference. Null when it can't be: not a buy, or fewer shares
     * than were sold since.
     */
    fun editBuy(d: WalletData, txId: Long, shares: Double, priceCents: Cents, feeCents: Cents, date: LocalDate): WalletData? {
        val t = d.txs.firstOrNull { it.id == txId }?.takeIf { canEdit(it) } ?: return null
        val r = t.trade!!
        if (r.shares <= 0 || !(shares > EPS) || priceCents < 0) return null
        val a = depotOf(d, r.stockId) ?: return null
        val s = a.stocks.first { it.id == r.stockId }
        val f = splitAfter(d, t)
        val left = s.shares + (shares - r.shares) * f
        if (left < -EPS) return null
        val oldCost = abs(nativeAmount(d, t))
        val cost = Math.round(shares * priceCents) + max(0, feeCents)
        val tx = tradeTx(d, -cost, t.title, t.accountId, date, r.copy(shares = shares, priceCents = priceCents, feeCents = max(0, feeCents))).copy(id = t.id, memo = t.memo, sourceId = t.sourceId)
        val out = fixSplits(Ops.updateTx(d, tx), t, r.shares - shares)
        return setStock(out, a.id, s.copy(shares = if (left < EPS) 0.0 else left, costCents = if (s.costCents > 0 && left > EPS) max(0, s.costCents - oldCost + cost) else s.costCents))
    }

    /**
     * Changes a sale (pick 3A): it is taken back and sold again with the new shares, total, fee, tax and date. The
     * stock's current price stays as it was. Null when it can't be (not a sale, or more shares than you hold).
     */
    fun editSale(d: WalletData, txId: Long, shares: Double, netCents: Cents, feeCents: Cents, taxCents: Cents, date: LocalDate): WalletData? {
        val t = d.txs.firstOrNull { it.id == txId }?.takeIf { canEdit(it) } ?: return null
        val r = t.trade!!
        if (r.shares >= 0 || !(shares > EPS) || netCents < 0) return null
        val a = depotOf(d, r.stockId) ?: return null
        val before = a.stocks.first { it.id == r.stockId }
        val back = Ops.deleteTx(d, txId)
        val s = stock(back, a.id, r.stockId) ?: return null
        if (shares > s.shares + EPS) return null
        val sold = sell(back, a.id, r.stockId, shares, netCents, feeCents, taxCents, date, before.priceAt ?: "")
        val now = stock(sold, a.id, r.stockId) ?: return sold
        return setStock(sold, a.id, now.copy(priceCents = before.priceCents, priceAt = before.priceAt, priceTyped = before.priceTyped))
    }

    /** What deleting a trade undoes: its shares go back (a buy's shares off, a sale's shares and their cost back on). */
    fun undo(d: WalletData, t: Tx): WalletData {
        val r = t.trade ?: return d
        if (t.kind != TxKind.TRADE || abs(r.shares) < EPS) return d
        val a = depotOf(d, r.stockId) ?: return d
        val s = a.stocks.first { it.id == r.stockId }
        if (r.split > 0) return setStock(d, a.id, s.copy(shares = max(0.0, s.shares - r.shares * splitAfter(d, t)), priceCents = Math.round(s.priceCents * r.split),
            divPerShare = Math.round(s.divPerShare * r.split)))
        val shares = max(0.0, s.shares - r.shares * splitAfter(d, t))
        val cost = if (r.shares > 0) {
            // A buy: its cost comes off again (stays unknown if it was).
            if (s.costCents > 0) max(0, s.costCents - (if (r.costIn > 0) r.costIn else abs(nativeAmount(d, t)))) else 0
        } else s.costCents + r.costCents
        return setStock(fixSplits(d, t, r.shares), a.id, s.copy(shares = if (shares < EPS) 0.0 else shares, costCents = if (shares < EPS) 0 else cost))
    }

    /** Puts a plain buy or sale back that [undo] took away; null when its stock is gone or too few shares are left to sell. */
    fun redo(d: WalletData, t: Tx): WalletData? {
        val r = t.trade ?: return d
        if (t.kind != TxKind.TRADE) return d
        val a = depotOf(d, r.stockId) ?: return null
        val s = a.stocks.first { it.id == r.stockId }
        val shares = s.shares + r.shares * splitAfter(d, t)
        if (shares < -EPS) return null
        val cost = if (r.shares > 0) (if (s.costCents > 0 || s.shares < EPS) s.costCents + (if (r.costIn > 0) r.costIn else abs(nativeAmount(d, t))) else 0) else max(0, s.costCents - r.costCents)
        return setStock(fixSplits(d, t, -r.shares), a.id, s.copy(shares = if (shares < EPS) 0.0 else shares, costCents = if (shares < EPS) 0 else cost))
    }

    /** A trade's amount in its depot's own currency. */
    fun nativeAmount(d: WalletData, t: Tx): Cents {
        val l = Ledger(d)
        return l.amountIn(t, l.curOf(l.account(t.accountId)))
    }

    /** Fee and tax of the month's trades as spending entries (Fees & bank, Taxes paid), in the main currency. */
    fun costsAsSpending(l: Ledger, txs: List<Tx>): List<Tx> = txs.filter { (it.kind == TxKind.TRADE || it.kind == TxKind.IN) && it.trade != null }.flatMap { t ->
        val r = t.trade!!
        val code = l.curOf(l.account(t.accountId))
        listOfNotNull(
            r.feeCents.takeIf { it > 0 }?.let { Tx(t.id, TxKind.OUT, l.toMain(it, code), t.title, t.accountId, t.date, categoryId = catOr(l, "fees")) },
            r.taxCents.takeIf { it > 0 }?.let { Tx(t.id, TxKind.OUT, l.toMain(it, code), t.title, t.accountId, t.date, categoryId = catOr(l, "taxpaid")) },
            // Coins sent to someone else (15 Dec pick 7A): what they were worth is spending.
            r.valueCents.takeIf { r.move == "gift" && it > 0 }?.let { Tx(t.id, TxKind.OUT, l.toMain(it, code), t.title, t.accountId, t.date, categoryId = t.categoryId?.let { c -> catOr(l, c) } ?: catOr(l, "gifts")) }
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
    data class Year(
        val dividendsCents: Cents, val soldCents: Cents,
        /** Gain (or loss, below 0) on the shares sold (pick 6B): what came in plus tax, minus what they cost; null = cost unknown. */
        val gainCents: Cents? = null,
        /** Tax taken off this year's dividends and sales, and the dividends before tax (main currency). */
        val taxCents: Cents = 0, val dividendsGrossCents: Cents = dividendsCents
    )

    fun year(d: WalletData, a: Account, year: Int): Year {
        val l = Ledger(d)
        val ids = a.stocks.map { it.id }.toSet()
        val divs = d.txs.filter { t -> t.kind == TxKind.IN && t.date.year == year && (t.trade?.stockId in ids || (t.accountId == a.id && t.categoryId == DIVIDEND_CAT)) }
        val div = divs.sumOf { it.amountCents }
        val divTax = divs.sumOf { t -> t.trade?.taxCents?.takeIf { it > 0 }?.let { l.toMain(it, l.curOf(l.account(t.accountId))) } ?: 0L }
        val sales = d.txs.filter { it.kind == TxKind.TRADE && it.accountId == a.id && it.date.year == year && it.amountCents > 0 }
        val code = l.curOf(a)
        val known = sales.filter { (it.trade?.costCents ?: 0) > 0 }
        val gain = if (known.isEmpty()) null else known.sumOf { t -> t.amountCents + l.toMain(t.trade!!.taxCents, code) - l.toMain(t.trade.costCents, code) }
        val saleTax = sales.sumOf { l.toMain(it.trade?.taxCents ?: 0, code) }
        return Year(div, sales.sumOf { it.amountCents }, gain, divTax + saleTax, div + divTax)
    }

    /**
     * A depot's yearly tax-free allowance in the main currency: its own, else the German 1.000 € for a user in
     * Germany who runs the app in euros (15 Dec pick 2A); 0 = off. Elsewhere it's off until the user sets one.
     */
    fun allowance(d: WalletData, a: Account): Cents = a.allowanceCents ?: if (Region.germanRules(d.settings) && d.settings.currency == "EUR") 100_000 else 0

    /** How much of the allowance [year] used (pick 5A): dividends and interest before tax, plus gains from sales (not below 0). */
    data class Allowance(val limitCents: Cents, val usedCents: Cents, val dividendsCents: Cents, val gainsCents: Cents) {
        val leftCents: Cents get() = max(0, limitCents - usedCents)
    }

    fun allowanceUsed(d: WalletData, a: Account, year: Int): Allowance {
        val y = year(d, a, year)
        val gains = max(0, y.gainCents ?: 0)
        return Allowance(allowance(d, a), y.dividendsGrossCents + gains, y.dividendsGrossCents, gains)
    }

    /** German tax on investment income: 25 % Kapitalertragsteuer + 5,5 % Soli on it (no church tax). */
    const val DE_TAX = 0.26375

    /** A dividend expected from last year's payments (pick 2A): around [date], [grossCents] before tax and [taxCents] estimated, in the depot's currency. */
    data class Expected(val date: LocalDate, val grossCents: Cents, val taxCents: Cents) {
        val netCents: Cents get() = grossCents - taxCents
    }

    /**
     * The stock's next dividend, guessed from last year: the last payment again if it isn't in the app yet (and is
     * less than two months old), else one [Stock.divEvery] later. Tax is only guessed for a user in Germany with an
     * allowance: nothing while the allowance covers it, 26,375 % of the rest.
     */
    fun expected(d: WalletData, a: Account, s: Stock, today: LocalDate): Expected? {
        val last = s.divLast ?: return null
        if (s.divPerShare <= 0 || s.divEvery <= 0 || s.shares <= EPS) return null
        val added = d.txs.any { it.kind == TxKind.IN && it.trade?.stockId == s.id && !it.date.isBefore(last) }
        var on = if (!added && !last.isBefore(today.minusMonths(2))) last else last.plusMonths(s.divEvery.toLong())
        while (on.isBefore(today.minusDays(30))) on = on.plusMonths(s.divEvery.toLong())
        val gross = Math.round(s.shares * s.divPerShare)
        if (gross <= 0) return null
        val al = allowanceUsed(d, a, on.year).let { if (on.year != today.year) it.copy(usedCents = 0) else it }
        // The German rate is only guessed for a user in Germany (pick 3A); elsewhere the guess is before tax.
        val tax = if (al.limitCents <= 0 || !Region.germanRules(d.settings)) 0L else {
            val l = Ledger(d)
            val grossMain = l.toMain(gross, l.curOf(a))
            val taxable = max(0, grossMain - al.leftCents)
            if (grossMain <= 0) 0L else Math.round(gross * (taxable.toDouble() / grossMain) * DE_TAX)
        }
        return Expected(on, gross, tax)
    }

    /**
     * Puts last year's dividends from online into the stock: what a share paid last time (in [to], the depot's
     * currency), on which day, and how often it pays (counted over the last 13 months).
     */
    fun withDivs(d: WalletData, s: Stock, q: Quote, to: String): Stock {
        if (q.divs.isEmpty()) return if (s.divPerShare > 0 || s.divLast != null) s.copy(divPerShare = 0, divLast = null, divEvery = 0) else s
        val zone = java.time.ZoneOffset.UTC
        val ref = maxOf(q.time, q.divs.last().time)
        val recent = q.divs.filter { it.time >= ref - 395L * 86_400 }
        val lastDiv = q.divs.last()
        // Nothing in the last 13 months: the stock stopped paying.
        if (recent.isEmpty()) return s.copy(divPerShare = 0, divLast = null, divEvery = 0)
        val every = when (recent.size) { 1 -> 12; 2 -> 6; 3, 4, 5 -> 3; else -> 1 }
        val per = StockQuotes.cents(d, q.copy(price = lastDiv.amount), to) ?: return s
        return s.copy(divPerShare = per, divLast = java.time.Instant.ofEpochSecond(lastDiv.time).atZone(zone).toLocalDate(), divEvery = every)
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
        if (s == null || s.price <= 0) return out
        val native = Ledger(out).fromMain(main, Ledger(out).curOf(a))
        // The broker's fee per run (pick 7A) comes off first; the rest buys shares.
        val fee = min(max(0, r.planFeeCents), native)
        // Coins go to 8 decimals (pick 11A), shares to 6.
        val dec = if (s.coin) 1e8 else 1e6
        val shares = Math.floor((native - fee).toDouble() / s.price * dec) / dec
        if (shares <= EPS) return out
        val cost = Math.round(shares * s.price) + fee
        val known = s.costCents > 0 || s.shares <= EPS
        out = Ops.addTx(out, tradeTx(out, -cost, s.name, a.id, date, Trade(s.id, shares, s.priceCents, fee)).copy(sourceId = r.id)).first
        return setStock(out, a.id, s.copy(shares = s.shares + shares, costCents = if (known) s.costCents + cost else 0))
    }

    /** A savings plan's shares at today's price, for "≈ 0,4612 shares". */
    fun planShares(d: WalletData, r: Recurring): Double? {
        val a = depot(d, r.depotId) ?: return null
        val s = a.stocks.firstOrNull { it.id == r.stockId } ?: return null
        if (s.price <= 0) return null
        val l = Ledger(d)
        return (l.fromMain(l.mainAmount(r), l.curOf(a)) - max(0, r.planFeeCents)).coerceAtLeast(0).toDouble() / s.price
    }
}
