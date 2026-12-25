package app.simplewallet.core

import org.json.JSONObject
import java.net.URLEncoder

/** A stock or fund found by the search while you type its name. */
data class StockHit(val symbol: String, val name: String, val exchange: String, val type: String, val ticker: String = "") {
    val coin: Boolean get() = type == "CRYPTOCURRENCY"
}

/** A price from online: [price] per share in [currency] (pence already turned into pounds), [time] in epoch seconds. */
data class Quote(val symbol: String, val price: Double, val currency: String, val time: Long, val divs: List<QuoteDiv> = emptyList(), val change24: Double? = null)

/** One past dividend from online: its ex-day (epoch seconds) and what one share paid, in the quote's currency, before tax. */
data class QuoteDiv(val time: Long, val amount: Double)

/**
 * Stock search and prices from Yahoo Finance's public quote service (no account, no key).
 * Only the typed name or the ticker is sent. Parsing lives here so it is tested; the app does the network part.
 */
object StockQuotes {
    val hosts = listOf("https://query1.finance.yahoo.com", "https://query2.finance.yahoo.com")

    fun searchPath(q: String) = "/v1/finance/search?q=" + URLEncoder.encode(q.trim(), "UTF-8") + "&quotesCount=12&newsCount=0&listsCount=0"
    fun chartPath(symbol: String) = "/v8/finance/chart/" + URLEncoder.encode(symbol, "UTF-8") +
        // A coin trades day and night: daily points give the change over the last day (pick 4A).
        if (isYahooCoin(symbol)) "?range=5d&interval=1d" else "?range=2y&interval=1mo&events=div"

    /** How far back a stock's price line goes (25 Dec pick 71 A). */
    enum class Span(val days: Long, internal val query: String) { MONTH(31, "range=1mo&interval=1d"), YEAR(366, "range=1y&interval=1wk"), TWO(731, "range=2y&interval=1mo") }

    /** A price on a day, in the listing's currency; only its shape is shown. */
    data class PricePoint(val day: java.time.LocalDate, val price: Double)

    fun historyPath(symbol: String, span: Span) = "/v8/finance/chart/" + URLEncoder.encode(symbol, "UTF-8") + "?" + span.query

    /** The prices of a chart answer, oldest first; days without one are left out. */
    fun parseHistory(json: String): List<PricePoint> {
        val r = JSONObject(json).optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return emptyList()
        val at = r.optJSONArray("timestamp") ?: return emptyList()
        val close = r.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close") ?: return emptyList()
        return (0 until minOf(at.length(), close.length())).mapNotNull { i ->
            val p = close.optDouble(i, Double.NaN)
            if (!p.isFinite() || p <= 0) null
            else PricePoint(java.time.Instant.ofEpochSecond(at.getLong(i)).atZone(java.time.ZoneOffset.UTC).toLocalDate(), p)
        }.distinctBy { it.day }.sortedBy { it.day }
    }

    /** Where [day] lies on the line: 0 to 1 from left to right, and the price there; null outside it. */
    fun spot(line: List<PricePoint>, day: java.time.LocalDate): Pair<Float, Double>? {
        if (line.size < 2) return null
        val a = line.first().day.toEpochDay(); val b = line.last().day.toEpochDay(); val x = day.toEpochDay()
        // Bought today, or since the last weekly point: at the end of the line.
        if (x < a) return null
        if (x >= b) return 1f to line.last().price
        val i = line.indexOfLast { it.day.toEpochDay() <= x }
        val l = line[i]; val r = line[i + 1]
        val part = (x - l.day.toEpochDay()).toDouble() / (r.day.toEpochDay() - l.day.toEpochDay())
        return ((x - a).toFloat() / (b - a)) to l.price + (r.price - l.price) * part
    }

    private val types = setOf("EQUITY", "ETF", "MUTUALFUND", "INDEX", "CRYPTOCURRENCY")
    private val fiat = setOf("USD", "EUR", "GBP", "CHF", "JPY", "CAD", "AUD")

    /** A Yahoo coin pair such as "BTC-USD" or "ETH-EUR". */
    fun isYahooCoin(symbol: String): Boolean = Regex("^[A-Z0-9]{2,12}-([A-Z]{3})$").matchEntire(symbol)?.groupValues?.get(1) in fiat

    /** The same coin priced in [cur]: "BTC-USD" -> "BTC-EUR". Null when it isn't a coin pair or already is. */
    fun coinIn(symbol: String, cur: String): String? = if (isYahooCoin(symbol) && !symbol.endsWith("-$cur") && cur in fiat) symbol.substringBeforeLast('-') + "-" + cur else null

    // ---------- CoinGecko (15 Dec pick 3 note): coins Yahoo doesn't have. Symbols are kept as "cg:<id>". ----------

    const val GECKO = "https://api.coingecko.com/api/v3"
    fun isGecko(symbol: String?) = symbol?.startsWith("cg:") == true
    fun geckoSearchPath(q: String) = "/search?query=" + URLEncoder.encode(q.trim(), "UTF-8")
    fun geckoPricePath(ids: Collection<String>, cur: String) = "/simple/price?ids=" + URLEncoder.encode(ids.joinToString(",") { it.removePrefix("cg:") }, "UTF-8") +
        "&vs_currencies=" + cur.lowercase() + "&include_24hr_change=true&include_last_updated_at=true"

    /** Coins of a CoinGecko search answer, biggest first (by market rank). */
    fun parseGeckoSearch(json: String): List<StockHit> {
        val arr = JSONObject(json).optJSONArray("coins") ?: return emptyList()
        val out = mutableListOf<Pair<Int, StockHit>>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            val id = c.optString("id").takeIf { it.isNotBlank() } ?: continue
            val rank = c.optInt("market_cap_rank", 0).takeIf { it > 0 } ?: 100_000
            val sym = c.optString("symbol").uppercase()
            out += rank to StockHit("cg:$id", c.optString("name").ifBlank { id }, if (rank < 100_000) "#$rank" else "", "CRYPTOCURRENCY", sym)
        }
        return out.sortedBy { it.first }.map { it.second }
    }

    /** Prices of a CoinGecko simple-price answer in [cur], keyed "cg:<id>". */
    fun parseGeckoPrices(json: String, cur: String): Map<String, Quote> {
        val o = JSONObject(json)
        val k = cur.lowercase()
        val out = mutableMapOf<String, Quote>()
        for (id in o.keys()) {
            val v = o.optJSONObject(id) ?: continue
            val p = v.optDouble(k, Double.NaN)
            if (!p.isFinite() || p <= 0) continue
            val ch = v.optDouble("${k}_24h_change", Double.NaN).takeIf { it.isFinite() }
            out["cg:$id"] = Quote("cg:$id", p, cur.uppercase(), v.optLong("last_updated_at", 0), change24 = ch)
        }
        return out
    }

    /** Yahoo's listing suffixes (and exchange names) per country, for "your country's exchanges first" (15 Dec pick 11A). */
    private val HOME: Map<String, Pair<Set<String>, Set<String>>> = mapOf(
        "US" to (setOf("") to setOf("NMS", "NYQ", "NGM", "NCM", "ASE", "PCX", "BTS", "NASDAQ", "NYSE", "NYSEARCA", "NYSE AMERICAN")),
        "GB" to (setOf("L", "IL") to setOf("LSE", "LONDON")), "IE" to (setOf("IR") to setOf("ISE", "IRISH")),
        "FR" to (setOf("PA") to setOf("PAR", "PARIS")), "IT" to (setOf("MI") to setOf("MIL", "MILAN")), "ES" to (setOf("MC") to setOf("MCE", "MADRID")),
        "NL" to (setOf("AS") to setOf("AMS", "AMSTERDAM")), "BE" to (setOf("BR") to setOf("BRU", "BRUSSELS")), "PT" to (setOf("LS") to setOf("LIS", "LISBON")),
        "AT" to (setOf("VI") to setOf("VIE", "VIENNA")), "CH" to (setOf("SW") to setOf("EBS", "SWISS")), "PL" to (setOf("WA") to setOf("WSE", "WARSAW")),
        "TR" to (setOf("IS") to setOf("IST", "ISTANBUL")), "CA" to (setOf("TO", "V", "NE", "CN") to setOf("TOR", "VAN", "TORONTO")), "AU" to (setOf("AX") to setOf("ASX")),
        "SE" to (setOf("ST") to setOf("STO", "STOCKHOLM")), "DK" to (setOf("CO") to setOf("CPH", "COPENHAGEN")), "NO" to (setOf("OL") to setOf("OSL", "OSLO")),
        "FI" to (setOf("HE") to setOf("HEL", "HELSINKI")), "JP" to (setOf("T") to setOf("JPX", "TOKYO")), "IN" to (setOf("NS", "BO") to setOf("NSI", "BSE", "NSE")),
        "HK" to (setOf("HK") to setOf("HKG", "HKSE"))
    )

    /**
     * German listings first (Xetra, then Frankfurt and the other German exchanges), then other euro ones; else
     * Yahoo's order. For a user in another country ([country], 15 Dec pick 11A) that country's exchanges come first.
     */
    fun rank(h: StockHit, country: String = Region.countryNow): Int {
        val sx = h.symbol.substringAfterLast('.', "").uppercase()
        val ex = h.exchange.uppercase()
        val home = HOME[country.uppercase()]
        if (home != null) return if (sx in home.first || ex in home.second) 0 else 5 + rank(h, "DE")
        return when {
            sx == "DE" || ex == "GER" || ex == "XETRA" -> 0
            sx == "F" || ex == "FRA" || ex == "FRANKFURT" -> 1
            sx in setOf("SG", "MU", "BE", "DU", "HM", "HA") -> 2
            sx in setOf("PA", "AS", "MI", "MC", "BR", "LS", "VI", "HE", "IR") -> 3
            else -> 4
        }
    }

    /** Hits of a search answer, shares and funds only, the user's country's listings first ([rank]). */
    fun parseSearch(json: String, country: String = Region.countryNow): List<StockHit> {
        val arr = JSONObject(json).optJSONArray("quotes") ?: return emptyList()
        val out = mutableListOf<StockHit>()
        for (i in 0 until arr.length()) {
            val q = arr.optJSONObject(i) ?: continue
            val sym = q.optString("symbol").takeIf { it.isNotBlank() } ?: continue
            val type = q.optString("quoteType")
            if (type.isNotEmpty() && type !in types) continue
            val name = listOf("longname", "shortname").map { q.optString(it) }.firstOrNull { it.isNotBlank() } ?: sym
            val ex = q.optString("exchDisp").ifBlank { q.optString("exchange") }
            // A coin's name on Yahoo is "Bitcoin USD": the pair's currency comes off.
            val coin = type == "CRYPTOCURRENCY"
            out += StockHit(sym, if (coin) name.trim().replace(Regex("\\s+[A-Z]{3}$"), "") else name.trim(), ex, type, if (coin) sym.substringBefore('-') else "")
        }
        return out.distinctBy { it.symbol }.withIndex().sortedWith(compareBy({ rank(it.value, country) }, { it.index })).map { it.value }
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
        // Daily points (coins): the change since the day before.
        val closes = r.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close")
        val prev = closes?.let { c -> (0 until c.length()).map { c.optDouble(it, Double.NaN) }.filter { it.isFinite() && it > 0 } }?.let { if (it.size >= 2) it[it.size - 2] else null }
        val ch = if (isYahooCoin(m.optString("symbol")) && prev != null) (m.optDouble("regularMarketPrice") / prev - 1) * 100 else null
        return Quote(m.optString("symbol").ifBlank { "" }, price, cur.uppercase(), m.optLong("regularMarketTime", 0), divs, ch)
    }

    /** A quote as cents of [to] (the depot's currency), converted with the saved rates when needed. Null without a rate. */
    fun cents(d: WalletData, q: Quote, to: String): Cents? {
        val c = Math.round(q.price * 100)
        return if (q.currency == to) c else Ops.convertBetween(d, c, q.currency, to)
    }

    /** Like [cents], with the parts of a cent (a coin at 0,1249 € is 12.49). */
    fun exact(d: WalletData, q: Quote, to: String): Double? {
        val c = q.price * 100
        return if (q.currency == to) c else Ops.rateBetween(d, q.currency, to)?.let { c * it }
    }

    /** Currency a depot's prices are kept in. */
    fun depotCurrency(d: WalletData, a: Account): String = a.currency ?: d.settings.currency

    /** Stocks that update by themselves. */
    fun linked(d: WalletData): List<String> = d.accounts.filter { !it.archived }.flatMap { a -> a.stocks.mapNotNull { it.symbol } }.distinct()

    /** What the morning job and opening the app fetch: stocks with Live data on, coins when they update by themselves. */
    fun autoSymbols(d: WalletData): List<String> = d.accounts.filter { !it.archived }.flatMap { a -> a.stocks.filter { s ->
        if (s.coin) Crypto.mode(d) == CryptoMode.AUTO else d.settings.liveRates
    }.mapNotNull { it.symbol } }.distinct()

    /** Linked coins (any mode but typed). */
    fun coinSymbols(d: WalletData): List<String> = if (Crypto.mode(d) == CryptoMode.OFF) emptyList()
        else d.accounts.filter { !it.archived }.flatMap { a -> a.stocks.filter { it.coin }.mapNotNull { it.symbol } }.distinct()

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
                    // Coins can cost less than a cent: the exact price is kept too.
                    if (s.coin) s.copy(priceCents = c, priceFine = exact(d, q, to), priceAt = now, priceTyped = false, change24 = q.change24 ?: s.change24)
                    else Stocks.withDivs(d, s.copy(priceCents = c, priceAt = now, priceTyped = false), q, to)
                })
            }
        }
        return if (changed) d.copy(accounts = accounts) else d
    }

    /** The newest online price time among the depot's linked stocks. */
    fun lastUpdate(a: Account): String? = a.stocks.filter { it.symbol != null && !it.priceTyped }.mapNotNull { it.priceAt }.maxOrNull()
}
