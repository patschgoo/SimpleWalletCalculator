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

    /** How a stock's price went (25 Dec pick 71 A). Null when offline. */
    fun history(symbol: String, span: StockQuotes.Span): List<StockQuotes.PricePoint>? =
        get(StockQuotes.historyPath(symbol, span))?.let { runCatching { StockQuotes.parseHistory(it) }.getOrNull() }

    /** Matching shares and funds, German listings first. Null when offline. Call off the main thread. */
    fun search(q: String): List<StockHit>? = get(StockQuotes.searchPath(q))?.let { runCatching { StockQuotes.parseSearch(it) }.getOrNull() }

    /** CoinGecko (15 Dec pick 3 note): only the typed name or the coin's id is sent, no key, no account. */
    private fun gecko(path: String): String? = try {
        val c = java.net.URL(StockQuotes.GECKO + path).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/json")
        try { if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null } finally { c.disconnect() }
    } catch (_: Exception) { null }

    /** Coins on CoinGecko, biggest first. Null when offline. */
    fun searchCoins(q: String): List<StockHit>? = gecko(StockQuotes.geckoSearchPath(q))?.let { runCatching { StockQuotes.parseGeckoSearch(it) }.getOrNull() }

    /** Today's price for [symbol], or null ("cg:…" from CoinGecko in [cur], else Yahoo). Call off the main thread. */
    fun quote(symbol: String, cur: String = "EUR"): Quote? =
        if (StockQuotes.isGecko(symbol)) gecko(StockQuotes.geckoPricePath(listOf(symbol), cur))?.let { runCatching { StockQuotes.parseGeckoPrices(it, cur)[symbol] }.getOrNull() }
        else get(StockQuotes.chartPath(symbol))?.let { runCatching { StockQuotes.parseChart(it) }.getOrNull() }?.let { if (it.symbol.isBlank()) it.copy(symbol = symbol) else it }

    /** Prices for several symbols, side by side; CoinGecko coins in one request, in [cur]. */
    fun quotes(symbols: List<String>, cur: String = "EUR"): Map<String, Quote> {
        val out = java.util.concurrent.ConcurrentHashMap<String, Quote>()
        val (cg, yahoo) = symbols.distinct().partition { StockQuotes.isGecko(it) }
        val threads = yahoo.map { s -> Thread { quote(s)?.let { out[s] = it } }.also { it.start() } } +
            listOfNotNull(cg.takeIf { it.isNotEmpty() }?.let { ids -> Thread {
                gecko(StockQuotes.geckoPricePath(ids, cur))?.let { runCatching { StockQuotes.parseGeckoPrices(it, cur) }.getOrNull() }?.let { out.putAll(it) }
            }.also { it.start() } })
        threads.forEach { it.join(20_000) }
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
        val syms = StockQuotes.autoSymbols(d)
        if (syms.isEmpty()) return
        val got = quotes(syms, d.settings.currency)
        if (got.isNotEmpty()) writeCache(ctx, Cache(now(), (readCache(ctx)?.quotes ?: emptyMap()) + got))
        // Price alerts (pick 14A) also go off from the morning job; the app turns them off when it opens.
        if (got.isNotEmpty()) CoinAlerts.check(ctx, StockQuotes.apply(d, got, now()))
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
        StockQuotes.autoSymbols(d).isNotEmpty()
    } catch (_: Exception) { false }
}

/** Coin price alerts (15 Dec pick 14A): one note when a coin is at or above / at or below the price you set. */
object CoinAlerts {
    /** Posts the alerts that went off and weren't posted yet; returns them (the app then turns them off). */
    fun check(ctx: Context, d: app.simplewallet.core.WalletData): List<app.simplewallet.core.Crypto.Alert> {
        val fired = app.simplewallet.core.Crypto.alerts(d)
        if (fired.isEmpty()) return fired
        val prefs = ctx.getSharedPreferences("coinAlerts", Context.MODE_PRIVATE)
        val sent = prefs.getStringSet("sent", emptySet())!!.toSet()
        val fresh = fired.filter { mark(it) !in sent }
        // Without permission nothing is shown, so nothing counts as told.
        if (fresh.isNotEmpty() && PaymentReminders.canNotify(ctx)) {
            prefs.edit().putStringSet("sent", (sent + fresh.map { mark(it) }).toList().takeLast(50).toSet()).apply()
            fresh.forEach { post(ctx, d, it) }
        }
        return fired
    }

    /** Alerts turned off again: setting the same price later tells you again. */
    fun forget(ctx: Context, done: List<app.simplewallet.core.Crypto.Alert>) {
        val prefs = ctx.getSharedPreferences("coinAlerts", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("sent", prefs.getStringSet("sent", emptySet())!!.toSet() - done.map { mark(it) }.toSet()).apply()
    }

    /** "Bitcoin is above 60.000 €", for the note and, without permission for notes, the message in the app. */
    fun title(d: app.simplewallet.core.WalletData, a: app.simplewallet.core.Crypto.Alert): String {
        val c = d.accounts.firstOrNull { it.id == a.accountId }?.currency?.let { app.simplewallet.core.Currency.of(it) } ?: app.simplewallet.core.Money.currency
        val at = app.simplewallet.core.Money.format(a.atCents, c = c)
        return if (a.up) app.simplewallet.ui.tr("%1\$s is above %2\$s", a.stock.name, at) else app.simplewallet.ui.tr("%1\$s is below %2\$s", a.stock.name, at)
    }

    private fun mark(a: app.simplewallet.core.Crypto.Alert) = "${a.stock.id}:${a.up}:${a.atCents}"

    private fun post(ctx: Context, d: app.simplewallet.core.WalletData, a: app.simplewallet.core.Crypto.Alert) {
        if (!PaymentReminders.canNotify(ctx)) return
        val acct = d.accounts.firstOrNull { it.id == a.accountId }
        val c = acct?.currency?.let { app.simplewallet.core.Currency.of(it) } ?: app.simplewallet.core.Money.currency
        val title = title(d, a)
        val body = if (d.settings.hideAmounts) app.simplewallet.ui.tr("The alert is now off.")
            else app.simplewallet.ui.tr("Now %1\$s · yours are worth %2\$s. The alert is now off.", app.simplewallet.core.Money.formatPrice(a.stock.price, c), app.simplewallet.core.Money.format(a.stock.valueCents, c = c))
        val tag = "coin:${a.stock.id}"
        PaymentReminders.channel(ctx)
        val b = androidx.core.app.NotificationCompat.Builder(ctx, PaymentReminders.CHANNEL).setOnlyAlertOnce(true)
            .setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(body)
            .setContentIntent(QuickAdd.pendingIntent(ctx, QuickAdd.MONEY, tag)).setAutoCancel(true)
        if (PaymentReminders.lockOn(ctx)) b.setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PRIVATE)
        try { androidx.core.app.NotificationManagerCompat.from(ctx).notify(tag, 2, b.build()) } catch (_: SecurityException) { }
    }
}
