package app.simplewallet.core

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Coins (15 Dec 2026 picks 1C 2B 3A 4A 5A 6A 7A 8A 9A 10A 11A 12A 13A 14A). A crypto account is a depot
 * ([Account.crypto]) whose holdings are coins ([Stock.coin]); a normal depot can hold coins too. Buy and Sell are the
 * stock ones. On top: Send (to your own account or to someone else, network fee in coins), Swap one coin for another,
 * Reward (staking: the coins' worth counts as other money in), the German 1-year rule with first in, first out, and
 * price alerts. Amounts are in the account's own currency unless said otherwise.
 */
object Crypto {
    private const val EPS = 1e-12

    /** How coins get their prices: set in Settings › Live data; by default by themselves with Live data on, else on tap. */
    fun mode(d: WalletData): CryptoMode = d.settings.cryptoMode ?: if (d.settings.liveRates) CryptoMode.AUTO else CryptoMode.TAP

    /** Coins up to 8 decimals (1 satoshi), never more than there is. */
    fun floor8(x: Double): Double = Math.floor(x * 1e8 + 1e-6) / 1e8

    /** Which coin it is, the same across accounts: "btc". */
    fun key(s: Stock): String = (s.ticker?.takeIf { it.isNotBlank() }
        ?: s.symbol?.let { if (StockQuotes.isGecko(it)) it.removePrefix("cg:") else it.substringBefore('-') } ?: s.name).trim().lowercase()

    /** Short name for amounts: "BTC". */
    fun unit(s: Stock): String = s.ticker?.takeIf { it.isNotBlank() }?.uppercase()
        ?: s.symbol?.takeIf { StockQuotes.isYahooCoin(it) }?.substringBefore('-') ?: s.name

    private fun stock(d: WalletData, acct: String, id: String): Stock? = Stocks.stock(d, acct, id)
    private fun put(d: WalletData, acct: String, s: Stock) = Ops.upsertStock(d, acct, s)
    private fun coinTx(d: WalletData, native: Cents, title: String, acct: String, date: LocalDate, trade: Trade): Tx =
        Ops.nativeTx(d, TxKind.TRADE, native, title, acct, date).copy(trade = trade)
    private fun setLink(d: WalletData, id: Long, link: Long) = d.copy(txs = d.txs.map { if (it.id == id) it.copy(trade = it.trade?.copy(link = link)) else it })

    /** Cost that leaves with [n] of the coin's amount (average cost), 0 when unknown. */
    private fun costOf(s: Stock, n: Double): Cents = if (s.costCents > 0 && s.shares > EPS) Math.round(s.costCents * min(1.0, n / s.shares)) else 0

    private fun left(s: Stock, n: Double): Stock {
        val rest = s.shares - n
        return if (rest < 1e-10) s.copy(shares = 0.0, costCents = 0) else s.copy(shares = rest, costCents = max(0, s.costCents - costOf(s, n)))
    }

    private fun gained(s: Stock, n: Double, cost: Cents): Stock {
        val known = s.costCents > 0 || s.shares <= EPS
        return s.copy(shares = s.shares + n, costCents = if (known && cost > 0) s.costCents + cost else if (known) s.costCents else 0)
    }

    /**
     * Buy with the fee taken in coins (pick 6A): [coins] are bought at [priceCents], [feeCoins] of them go to the
     * exchange. You pay coins × price; the fee's worth counts as spending (Fees & bank) like a fee in money.
     */
    fun buyFeeInCoins(
        d: WalletData, acct: String, stockId: String, coins: Double, priceCents: Cents, feeCoins: Double, date: LocalDate, now: String,
        topUpFrom: String? = null, topUpCents: Cents = 0, fine: Double? = null
    ): WalletData {
        if (!(coins > feeCoins) || feeCoins < 0) return d
        val price = fine ?: priceCents.toDouble()
        // The fee's worth is what's left once the coins that arrive are priced, so coins + fee = what you pay.
        val feeValue = Math.round(coins * price) - Math.round((coins - feeCoins) * price)
        val out = Stocks.buy(d, acct, stockId, coins - feeCoins, priceCents, feeValue, date, now, topUpFrom, topUpCents, fine)
        if (out === d || feeCoins <= 0) return out
        val last = out.txs.lastOrNull { it.kind == TxKind.TRADE && it.trade?.stockId == stockId } ?: return out
        return out.copy(txs = out.txs.map { if (it.id == last.id) it.copy(trade = it.trade!!.copy(feeCoins = feeCoins)) else it })
    }

    /** Coins of the same kind in another account, or a new empty one there. */
    private fun twin(d: WalletData, toAcct: String, s: Stock): Pair<Stock, WalletData> {
        val b = Stocks.depot(d, toAcct) ?: return s to d
        b.stocks.firstOrNull { it.coin && key(it) == key(s) }?.let { return it to d }
        val (id, d1) = Ops.newStockId(d)
        val n = Stock(id, s.name, 0.0, s.priceCents, s.symbol, s.exchange, s.priceAt, s.priceTyped, priceFine = s.priceFine, coin = true, ticker = s.ticker, change24 = s.change24)
        return n to put(d1, toAcct, n)
    }

    /**
     * Send (pick 7A): [coins] leave [fromAcct] plus a network fee of [feeCoins] (its worth counts as spending).
     * To [toAcct] (your own account) the coins arrive there and keep what they cost; to someone else ([toAcct] null)
     * their worth today counts as spending ([catId], else Gifts given).
     */
    fun send(d: WalletData, fromAcct: String, stockId: String, coins: Double, feeCoins: Double, toAcct: String?, date: LocalDate, title: String, catId: String? = null): WalletData {
        val s = stock(d, fromAcct, stockId) ?: return d
        val fee = max(0.0, feeCoins)
        val total = coins + fee
        if (!(coins > EPS) || total > s.shares + 1e-10 || toAcct == fromAcct) return d
        val price = s.priceCents
        val feeValue = Math.round(fee * s.price)
        val costOut = costOf(s, total)
        if (toAcct == null) {
            val value = Math.round(coins * s.price)
            val t = coinTx(d, 0, title.ifBlank { s.name }, fromAcct, date, Trade(stockId, -total, price, feeValue, costCents = costOut, move = "gift", valueCents = value, feeCoins = fee))
                .copy(categoryId = catId)
            val out = Ops.addTx(d, t).first
            return put(out, fromAcct, left(stock(out, fromAcct, stockId)!!, total))
        }
        if (Stocks.depot(d, toAcct) == null) return d
        val (dest, d1) = twin(d, toAcct, s)
        val costIn = if (costOut > 0 && total > 0) Math.round(costOut * coins / total) else 0
        val (d2, outTx) = Ops.addTx(d1, coinTx(d1, 0, s.name, fromAcct, date, Trade(stockId, -total, price, feeValue, costCents = costOut, move = "send", feeCoins = fee)))
        val (d3, inTx) = Ops.addTx(d2, coinTx(d2, 0, s.name, toAcct, date, Trade(dest.id, coins, price, move = "recv", costIn = costIn, link = outTx.id)))
        var out = setLink(d3, outTx.id, inTx.id)
        out = put(out, fromAcct, left(stock(out, fromAcct, stockId)!!, total))
        return put(out, toAcct, gained(stock(out, toAcct, dest.id)!!, coins, costIn))
    }

    /** What [giveCoins] of a coin are worth for a swap: at its price, else at what you get. */
    fun swapValue(give: Stock, giveCoins: Double, get: Stock?, getCoins: Double): Cents =
        Math.round(giveCoins * give.price).takeIf { it > 0 } ?: get?.let { Math.round(getCoins * it.price) } ?: 0

    /**
     * Swap (pick 8A): [giveCoins] of one coin for [getCoins] of another in the same account, [feeCoins] of the new coin
     * to the exchange. Not spending; what the given coins were worth is kept for the tax year, and is what the new ones cost.
     */
    fun swap(d: WalletData, acct: String, giveId: String, giveCoins: Double, getId: String, getCoins: Double, feeCoins: Double, date: LocalDate): WalletData {
        val s = stock(d, acct, giveId) ?: return d
        val g = stock(d, acct, getId) ?: return d
        val fee = max(0.0, feeCoins)
        if (giveId == getId || !(giveCoins > EPS) || giveCoins > s.shares + 1e-10 || !(getCoins > fee)) return d
        val value = swapValue(s, giveCoins, g, getCoins)
        val getPrice = if (getCoins > 0) Math.round(value / getCoins) else g.priceCents
        val feeValue = Math.round(fee * getPrice)
        val costOut = costOf(s, giveCoins)
        val title = s.name + " → " + g.name
        val (d1, outTx) = Ops.addTx(d, coinTx(d, 0, title, acct, date, Trade(giveId, -giveCoins, Math.round(value / giveCoins), costCents = costOut, move = "swap", valueCents = value)))
        val (d2, inTx) = Ops.addTx(d1, coinTx(d1, 0, title, acct, date, Trade(getId, getCoins - fee, getPrice, feeValue, move = "swapin", costIn = value, feeCoins = fee, link = outTx.id)))
        var out = setLink(d2, outTx.id, inTx.id)
        out = put(out, acct, left(stock(out, acct, giveId)!!, giveCoins))
        return put(out, acct, gained(stock(out, acct, getId)!!, getCoins - fee, value))
    }

    /**
     * A staking reward or airdrop (pick 9A): [coins] arrive; their worth at [priceCents] counts as other money in
     * (Interest & dividends), like a dividend, and is what they cost. Two linked entries: the money in, and the coins.
     */
    fun reward(d: WalletData, acct: String, stockId: String, coins: Double, priceCents: Cents, date: LocalDate, title: String): WalletData {
        val s = stock(d, acct, stockId) ?: return d
        if (!(coins > EPS)) return d
        val value = Math.round(coins * max(0, priceCents))
        if (value <= 0) {
            val out = Ops.addTx(d, coinTx(d, 0, title.ifBlank { s.name }, acct, date, Trade(stockId, coins, 0, move = "reward"))).first
            return put(out, acct, gained(stock(out, acct, stockId)!!, coins, 0))
        }
        val cat = d.categories.firstOrNull { it.id == Stocks.DIVIDEND_CAT }?.id
        val (d1, inTx) = Ops.addTx(d, Ops.nativeTx(d, TxKind.IN, value, title.ifBlank { s.name }, acct, date).copy(categoryId = cat, trade = Trade(stockId, move = "reward", feeCoins = 0.0)))
        val (d2, coinsTx) = Ops.addTx(d1, coinTx(d1, -value, title.ifBlank { s.name }, acct, date, Trade(stockId, coins, priceCents, move = "reward", costIn = value, link = inTx.id)))
        val out = setLink(d2, inTx.id, coinsTx.id)
        return put(out, acct, gained(stock(out, acct, stockId)!!, coins, value))
    }

    /** Coins a reward brought ([Tx] is either of its two entries). */
    fun rewardCoins(d: WalletData, t: Tx): Double = (if ((t.trade?.shares ?: 0.0) > 0) t else d.txs.firstOrNull { it.id == t.trade?.link })?.trade?.shares ?: 0.0

    // ---------- German tax: the 1-year rule (pick 10A) ----------

    /** A buy still held: [coins] bought on [date] for [costPer] (main currency) each. */
    data class Lot(val date: LocalDate, val coins: Double, val costPer: Double) {
        /** First day a sale is tax-free: held for more than a year. */
        val freeFrom: LocalDate get() = date.plusYears(1).plusDays(1)
    }

    /** What the coins of one kind do for tax: the buys still held, and the year's taxable gain (sold within a year). */
    data class CoinTax(val lots: List<Lot>, val taxableByYear: Map<Int, Cents>) {
        fun freeNow(today: LocalDate): Double = lots.filter { !today.isBefore(it.freeFrom) }.sumOf { it.coins }
        /** Coins not tax-free yet, by the day they become tax-free. */
        fun coming(today: LocalDate): List<Lot> = lots.filter { today.isBefore(it.freeFrom) }.sortedBy { it.date }
    }

    /** Coins of [coinKey] in every account, first in, first out. Moves between your own accounts don't count as selling. */
    fun coinTax(d: WalletData, coinKey: String): CoinTax {
        val l = Ledger(d)
        val ids = d.accounts.flatMap { a -> a.stocks.filter { it.coin && key(it) == coinKey }.map { it.id } }.toSet()
        val txs = d.txs.filter { it.kind == TxKind.TRADE && it.trade?.stockId in ids }.sortedWith(compareBy<Tx> { it.date }.thenBy { it.id })
        val lots = ArrayDeque<Lot>()
        val gains = mutableMapOf<Int, Cents>()
        fun dispose(n0: Double, proceeds: Double, on: LocalDate) {
            var n = n0
            if (n <= EPS) return
            var gain = 0.0
            val perCoin = proceeds / n0
            while (n > EPS && lots.isNotEmpty()) {
                val lot = lots.removeFirst()
                val take = min(n, lot.coins)
                if (on.isBefore(lot.freeFrom)) gain += take * (perCoin - lot.costPer)
                if (lot.coins - take > 1e-10) lots.addFirst(lot.copy(coins = lot.coins - take))
                n -= take
            }
            // Sold more than was bought in the app (a starting amount): the rest has no known cost, so nothing is counted.
            if (gain != 0.0) gains[on.year] = (gains[on.year] ?: 0) + Math.round(gain)
        }
        for (t in txs) {
            val r = t.trade!!
            val code = l.curOf(l.account(t.accountId))
            when {
                r.split > 0 -> { val all = lots.map { it.copy(coins = it.coins * r.split, costPer = it.costPer / r.split) }; lots.clear(); lots.addAll(all) }
                r.move == "recv" -> Unit
                r.move == "send" -> dispose(r.feeCoins, l.toMain(r.feeCents, code).toDouble(), t.date)
                r.shares > 0 -> {
                    val cost = if (r.costIn > 0) r.costIn else abs(Stocks.nativeAmount(d, t))
                    lots.addLast(Lot(t.date, r.shares, l.toMain(cost, code).toDouble() / r.shares))
                }
                r.shares < 0 -> {
                    val n = -r.shares
                    val proceeds = when (r.move) { "gift", "swap" -> r.valueCents; else -> Math.round(n * r.priceCents) }
                    dispose(n, l.toMain(proceeds, code).toDouble(), t.date)
                }
            }
        }
        return CoinTax(lots.toList(), gains)
    }

    /** Taxable gains from coins sold within a year, all coins together (main currency; can be below 0). */
    fun taxableGains(d: WalletData, year: Int): Cents =
        d.accounts.flatMap { a -> a.stocks.filter { it.coin }.map { key(it) } }.distinct().sumOf { coinTax(d, it).taxableByYear[year] ?: 0L }

    /** Staking rewards of a year (main currency): their own tax-free limit of 256 €. */
    fun rewardsIn(d: WalletData, year: Int): Cents = d.txs.filter { it.kind == TxKind.IN && it.trade?.move == "reward" && it.date.year == year }.sumOf { it.amountCents }

    /** The German 1-year rule and limits apply (pick 10A): only for a user in Germany (15 Dec pick 4A). */
    fun germanRules(s: Settings): Boolean = Region.germanRules(s)

    /** German limits: gains from coins sold within a year are tax-free below 1.000 € (all of it is taxed at 1.000 € or more); rewards below 256 €. */
    const val GAINS_LIMIT: Cents = 100_000
    const val REWARDS_LIMIT: Cents = 25_600

    // ---------- the account ----------

    /** The account's change over the last 24 hours in percent, weighted by what each coin is worth (pick 13A); null = unknown. */
    fun change24(a: Account): Double? {
        val c = a.stocks.filter { it.coin && it.change24 != null && it.valueCents > 0 }
        val w = c.sumOf { it.valueCents }
        return if (w <= 0) null else c.sumOf { it.valueCents * it.change24!! } / w
    }

    /** True when the account has coins. */
    fun hasCoins(a: Account): Boolean = a.crypto || a.stocks.any { it.coin }

    /** Newest online price time of the account's coins. */
    fun lastUpdate(a: Account): String? = a.stocks.filter { it.coin && it.symbol != null && !it.priceTyped }.mapNotNull { it.priceAt }.maxOrNull()

    /** True when coins should be fetched again on opening the app (pick 4A: at most every 15 minutes). */
    fun stale(d: WalletData, now: java.time.LocalDateTime): Boolean {
        val coins = d.accounts.filter { !it.archived }.flatMap { a -> a.stocks.filter { it.coin && it.symbol != null } }
        if (coins.isEmpty()) return false
        val oldest = coins.map { it.priceAt?.let { at -> runCatching { java.time.LocalDateTime.parse(at) }.getOrNull() } }
        return oldest.any { it == null || it.isBefore(now.minusMinutes(15)) }
    }

    // ---------- price alerts (pick 14A) ----------

    /** An alert that went off: the coin, where it is, and whether it rose above (true) or fell below (false). */
    data class Alert(val accountId: String, val stock: Stock, val up: Boolean, val atCents: Cents)

    fun alerts(d: WalletData): List<Alert> = d.accounts.filter { !it.archived }.flatMap { a ->
        a.stocks.filter { it.coin && it.priceCents > 0 }.flatMap { s ->
            listOfNotNull(
                Alert(a.id, s, true, s.alertAbove).takeIf { s.alertAbove > 0 && s.priceCents >= s.alertAbove },
                Alert(a.id, s, false, s.alertBelow).takeIf { s.alertBelow > 0 && s.priceCents <= s.alertBelow }
            )
        }
    }

    /** An alert goes off once, then turns off. */
    fun clearAlerts(d: WalletData, fired: List<Alert>): WalletData {
        var out = d
        for (f in fired) {
            val s = stock(out, f.accountId, f.stock.id) ?: continue
            out = put(out, f.accountId, if (f.up) s.copy(alertAbove = 0) else s.copy(alertBelow = 0))
        }
        return out
    }
}
