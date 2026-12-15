package app.simplewallet.core

import org.json.JSONObject
import java.net.URLEncoder

/** A stock or fund found by the search while you type its name. */
data class StockHit(val symbol: String, val name: String, val exchange: String, val type: String)

/** A price from online: [price] per share in [currency] (pence already turned into pounds), [time] in epoch seconds. */
data class Quote(val symbol: String, val price: Double, val currency: String, val time: Long, val divs: List<QuoteDiv> = emptyList())

/** One past dividend from online: its ex-day (epoch seconds) and what one share paid, in the quote's currency, before tax. */
data class QuoteDiv(val time: Long, val amount: Double)

/**
 * Stock search and prices from Yahoo Finance's public quote service (no account, no key).
 * Only the typed name or the ticker is sent. Parsing lives here so it is tested; the app does the network part.
 */
object StockQuotes {
    val hosts = listOf("https://query1.finance.yahoo.com", "https://query2.finance.yahoo.com")

    fun searchPath(q: String) = "/v1/finance/search?q=" + URLEncoder.encode(q.trim(), "UTF-8") + "&quotesCount=12&newsCount=0&listsCount=0"
    fun chartPath(symbol: String) = "/v8/finance/chart/" + URLEncoder.encode(symbol, "UTF-8") + "?range=2y&interval=1mo&events=div"

    private val types = setOf("EQUITY", "ETF", "MUTUALFUND", "INDEX")

    /** German listings first (Xetra, then Frankfurt and the other German exchanges), then other euro ones; else Yahoo's order. */
    fun rank(h: StockHit): Int {
        val sx = h.symbol.substringAfterLast('.', "").uppercase()
        val ex = h.exchange.uppercase()
        return when {
            sx == "DE" || ex == "GER" || ex == "XETRA" -> 0
            sx == "F" || ex == "FRA" || ex == "FRANKFURT" -> 1
            sx in setOf("SG", "MU", "BE", "DU", "HM", "HA") -> 2
            sx in setOf("PA", "AS", "MI", "MC", "BR", "LS", "VI", "HE", "IR") -> 3
            else -> 4
        }
    }

    /** Hits of a search answer, shares and funds only, German listings first. */
    fun parseSearch(json: String): List<StockHit> {
        val arr = JSONObject(json).optJSONArray("quotes") ?: return emptyList()
        val out = mutableListOf<StockHit>()
        for (i in 0 until arr.length()) {
            val q = arr.optJSONObject(i) ?: continue
            val sym = q.optString("symbol").takeIf { it.isNotBlank() } ?: continue
            val type = q.optString("quoteType")
            if (type.isNotEmpty() && type !in types) continue
            val name = listOf("longname", "shortname").map { q.optString(it) }.firstOrNull { it.isNotBlank() } ?: sym
            val ex = q.optString("exchDisp").ifBlank { q.optString("exchange") }
            out += StockHit(sym, name.trim(), ex, type)
        }
        return out.distinctBy { it.symbol }.withIndex().sortedWith(compareBy({ rank(it.value) }, { it.index })).map { it.value }
    }

    /** The latest price in a chart answer, or null. Prices in pence (GBp, ZAc, ILA) become pounds, rand, shekels. */
    fun parseChart(json: String): Quote? {
        val r = JSONObject(json).optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return null
        val m = r.optJSONObject("meta") ?: return null
        var price = m.optDouble("regularMarketPrice", Double.NaN)
        if (!price.isFinite() || price <= 0) return null
        var cur = m.optString("currency").ifBlank { return null }
        when (cur) { "GBp", "GBX" -> { cur = "GBP"; price /= 100 }; "ZAc" -> { cur = "ZAR"; price /= 100 }; "ILA" -> { cur = "ILS"; price /= 100 } }
        // Past dividends of the last two years (pick 2A), oldest first.
        val dv = r.optJSONObject("events")?.optJSONObject("dividends")
        val divs = dv?.keys()?.asSequence()?.mapNotNull { k ->
            val e = dv.optJSONObject(k) ?: return@mapNotNull null
            var a = e.optDouble("amount", Double.NaN)
            val t = e.optLong("date", k.toLongOrNull() ?: 0)
            if (!a.isFinite() || a <= 0 || t <= 0) return@mapNotNull null
            if (m.optString("currency") in setOf("GBp", "GBX", "ZAc", "ILA")) a /= 100
            QuoteDiv(t, a)
        }?.sortedBy { it.time }?.toList() ?: emptyList()
        return Quote(m.optString("symbol").ifBlank { "" }, price, cur.uppercase(), m.optLong("regularMarketTime", 0), divs)
    }

    /** A quote as cents of [to] (the depot's currency), converted with the saved rates when needed. Null without a rate. */
    fun cents(d: WalletData, q: Quote, to: String): Cents? {
        val c = Math.round(q.price * 100)
        return if (q.currency == to) c else Ops.convertBetween(d, c, q.currency, to)
    }

    /** Currency a depot's prices are kept in. */
    fun depotCurrency(d: WalletData, a: Account): String = a.currency ?: d.settings.currency

    /** Stocks that update by themselves. */
    fun linked(d: WalletData): List<String> = d.accounts.filter { !it.archived }.flatMap { a -> a.stocks.mapNotNull { it.symbol } }.distinct()

    /** Quote currencies that still need an exchange rate before [quotes] can be used. */
    fun missingRates(d: WalletData, quotes: Collection<Quote>): List<String> =
        quotes.map { it.currency }.distinct().filter { it != d.settings.currency && Currency.known(it) && d.settings.rates[it] == null }

    /**
     * Puts [quotes] (fetched at [now]) into every linked stock, overwriting whatever price it had, typed or not.
     * With [onlyNewer], a stock whose price is from [now] or later (e.g. typed after the morning update) keeps it.
     */
    fun apply(d: WalletData, quotes: Map<String, Quote>, now: String, onlyNewer: Boolean = false): WalletData {
        var changed = false
        val accounts = d.accounts.map { a ->
            if (a.stocks.none { it.symbol in quotes }) a else {
                val to = depotCurrency(d, a)
                a.copy(stocks = a.stocks.map { s ->
                    val q = s.symbol?.let { quotes[it] } ?: return@map s
                    if (onlyNewer && s.priceAt != null && s.priceAt >= now) return@map s
                    val c = cents(d, q, to) ?: return@map s
                    changed = true
                    Stocks.withDivs(d, s.copy(priceCents = c, priceAt = now, priceTyped = false), q, to)
                })
            }
        }
        return if (changed) d.copy(accounts = accounts) else d
    }

    /** The newest online price time among the depot's linked stocks. */
    fun lastUpdate(a: Account): String? = a.stocks.filter { it.symbol != null && !it.priceTyped }.mapNotNull { it.priceAt }.maxOrNull()
}
