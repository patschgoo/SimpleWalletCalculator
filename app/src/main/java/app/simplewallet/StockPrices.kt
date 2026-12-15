package app.simplewallet

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.simplewallet.core.Quote
import app.simplewallet.core.StockHit
import app.simplewallet.core.StockQuotes
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Live stock prices (Settings › Live data). Only the typed name or the ticker is sent to Yahoo Finance.
 * Every morning around 8:00 the prices of linked stocks are fetched into a small file next to the wallet;
 * the app puts them into the stocks when it opens. The wallet file itself is never written from here.
 */
object StockPrices {
    const val ACTION_FETCH = "app.simplewallet.STOCKS_FETCH"
    // "2": the file now also holds past dividends (pick 2A), so older files are fetched again once.
    private const val CACHE = "stock-quotes2.json"

    private fun get(path: String): String? {
        for (h in StockQuotes.hosts) {
            try {
                val c = java.net.URL(h + path).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SimpleWallet")
                c.setRequestProperty("Accept", "application/json")
                try {
                    if (c.responseCode != 200) continue
                    return c.inputStream.bufferedReader().use { it.readText() }
                } finally { c.disconnect() }
            } catch (_: Exception) { }
        }
        return null
    }

    /** Matching shares and funds, German listings first. Null when offline. Call off the main thread. */
    fun search(q: String): List<StockHit>? = get(StockQuotes.searchPath(q))?.let { runCatching { StockQuotes.parseSearch(it) }.getOrNull() }

    /** Today's price for [symbol], or null. Call off the main thread. */
    fun quote(symbol: String): Quote? = get(StockQuotes.chartPath(symbol))?.let { runCatching { StockQuotes.parseChart(it) }.getOrNull() }?.let { if (it.symbol.isBlank()) it.copy(symbol = symbol) else it }

    /** Prices for several symbols, side by side. */
    fun quotes(symbols: List<String>): Map<String, Quote> {
        val out = java.util.concurrent.ConcurrentHashMap<String, Quote>()
        symbols.distinct().map { s -> Thread { quote(s)?.let { out[s] = it } }.also { it.start() } }.forEach { it.join(20_000) }
        return out
    }

    // ---------- the morning file ----------

    data class Cache(val at: String, val quotes: Map<String, Quote>)

    fun readCache(ctx: Context): Cache? = try {
        val o = JSONObject(File(ctx.filesDir, CACHE).readText())
        val q = o.getJSONObject("quotes")
        Cache(o.getString("at"), q.keys().asSequence().mapNotNull { k ->
            q.optJSONObject(k)?.let { v ->
                val dv = v.optJSONArray("d")
                val divs = if (dv == null) emptyList() else (0 until dv.length()).mapNotNull { i -> dv.optJSONArray(i)?.let { e -> app.simplewallet.core.QuoteDiv(e.optLong(0), e.optDouble(1)) } }
                k to Quote(k, v.getDouble("p"), v.getString("c"), v.optLong("t"), divs)
            }
        }.toMap())
    } catch (_: Exception) { null }

    fun writeCache(ctx: Context, c: Cache) {
        try {
            val q = JSONObject()
            c.quotes.forEach { (k, v) -> q.put(k, JSONObject().put("p", v.price).put("c", v.currency).put("t", v.time).put("d", org.json.JSONArray(v.divs.map { org.json.JSONArray().put(it.time).put(it.amount) }))) }
            val f = File(ctx.filesDir, CACHE)
            val tmp = File(ctx.filesDir, "$CACHE.tmp")
            tmp.writeText(JSONObject().put("at", c.at).put("quotes", q).toString())
            if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
        } catch (_: Exception) { }
    }

    fun now(): String = LocalDateTime.now().withSecond(0).withNano(0).toString()

    /** True when the file already has today's prices. */
    fun fresh(c: Cache?): Boolean = c != null && c.at.take(10) == LocalDate.now().toString()

    /** The morning job: reads which stocks are linked, fetches their prices, writes the file. */
    fun fetchInBackground(ctx: Context) {
        val text = try { File(ctx.filesDir, "wallet.json").readText() } catch (_: Exception) { return }
        val d = try { app.simplewallet.core.WalletJson.read(text, LocalDate.now()) } catch (_: Exception) { return }
        if (!d.settings.liveRates) return
        val syms = StockQuotes.linked(d)
        if (syms.isEmpty()) return
        val got = quotes(syms)
        if (got.isNotEmpty()) writeCache(ctx, Cache(now(), (readCache(ctx)?.quotes ?: emptyMap()) + got))
    }

    private fun pending(ctx: Context) =
        PendingIntent.getBroadcast(ctx, 7, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FETCH), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Starts or stops the morning update. Safe to call often. */
    fun schedule(ctx: Context, on: Boolean) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx)
        if (!on) { am.cancel(pi); return }
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atTime(8, 0)
        if (!at.isAfter(now)) at = at.plusDays(1)
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY, pi)
    }

    /** Whether the morning update should run for this wallet file (used after a restart). */
    fun wantedFromFile(ctx: Context): Boolean = try {
        val d = app.simplewallet.core.WalletJson.read(File(ctx.filesDir, "wallet.json").readText(), LocalDate.now())
        d.settings.liveRates && StockQuotes.linked(d).isNotEmpty()
    } catch (_: Exception) { false }
}
