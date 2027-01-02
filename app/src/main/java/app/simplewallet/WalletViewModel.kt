package app.simplewallet

import app.simplewallet.ui.tr
import app.simplewallet.ui.trN
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.simplewallet.core.Backup
import app.simplewallet.core.Ops
import app.simplewallet.core.WalletData
import app.simplewallet.core.WalletJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/** A short note at the bottom; [undo] shows "Undo", or [action] with its own label (e.g. "Open"). */
data class Toast(val id: Long, val text: String, val undo: (() -> Unit)?, val action: Pair<String, () -> Unit>? = null)

/**
 * The wallet couldn't be opened (unreadable, or some of it couldn't be read): nothing is saved and setup isn't
 * shown until you pick what to do on the recovery screen.
 */
class Recovery(
    /** Entries that couldn't be read; 0 = the whole file couldn't be read. */
    val skipped: Int,
    /** The newest copy that reads without problems (a safety copy or the copy from before the last change). */
    val copy: RecoveryCopy?,
    /** A copy of the file that couldn't be read (kept, never removed by itself). */
    val broken: File?
)

/** A copy the wallet can come back from, with what is in it. */
class RecoveryCopy(val file: File, val at: java.time.LocalDateTime, val accounts: Int, val entries: Int)

/** Holds the wallet, saves every change to a JSON file in the app's private storage. */
class WalletViewModel(app: Application) : AndroidViewModel(app) {
    private val file = File(app.filesDir, "wallet.json")
    private val backup = File(app.filesDir, "wallet.json.bak")
    private val saveLock = Mutex()
    // One writer at a time, in order, so an older version can never land on disk after a newer one.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(1)
    /** The newest version still to be written; back-to-back changes are written once (only the newest). */
    private val pending = java.util.concurrent.atomic.AtomicReference<WalletData?>(null)

    /** The last change couldn't be saved (e.g. phone storage full): Home shows a banner with Try again. */
    var saveFailed: Boolean by mutableStateOf(false)
        private set

    /** Set when the wallet couldn't be opened: the recovery screen shows instead of the app (or setup). (Before [data], which sets it.) */
    var recovery: Recovery? by mutableStateOf(null)
        private set
    /** Said once after opening, e.g. that the copy from before the last change was used. */
    private var loadNote: String? = null

    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set

    var data: WalletData by mutableStateOf(load())
        private set

    /** Goes up with each thing saved, paid or deleted: the phone buzzes once ([app.simplewallet.ui.Buzz]). */
    var buzz by mutableStateOf(0)
        private set
    var toast: Toast? by mutableStateOf(null)
        private set

    /** Cash entries whose bills the app just guessed, asked one at a time in a short pop-up (13 Dec pick 1A). */
    var billsAsk: List<Long> by mutableStateOf(emptyList())
    /** Bills goals moved between pockets without a picker (Keep, or by themselves), shown once to check (pick 6A). */
    var movedAsk: List<app.simplewallet.core.Cash.Shift> by mutableStateOf(emptyList())
    /** A guessed entry whose bills to change, opened from the pop-up or the notification. */
    var billsChange: Long? by mutableStateOf(null)
    /** "Change" in the message after Paid (25 Dec pick 30B): the entry its small sheet is open for. */
    var paidChange: Long? by mutableStateOf(null)

    /** Settings › When the app guesses bills = Ask me right away: new guesses get the pop-up. */
    private fun askGuesses(before: WalletData, after: WalletData) {
        if (after.settings.guessMode != app.simplewallet.core.GuessMode.ASK) return
        val ids = app.simplewallet.core.Cash.newGuesses(before, after).map { it.id }
        if (ids.isNotEmpty()) billsAsk = (billsAsk + ids).distinct()
    }

    private fun askMoves(before: WalletData, after: WalletData) {
        if (after.settings.guessMode != app.simplewallet.core.GuessMode.ASK) return
        val s = app.simplewallet.core.Cash.shifts(before, after)
        if (s.isNotEmpty()) movedAsk = movedAsk + s
    }

    /** "Back up by itself": how the last weekly backup into the picked folder went (Settings › Backup & about). Before init, which reads it. */
    var autoBackup: AutoBackupFolder.Status by mutableStateOf(AutoBackupFolder.status(app))
        private set
    /** A backup into the folder is being written right now. */
    private var autoRunning = false

    private var cachedLedger: app.simplewallet.core.Ledger? = null

    /** One Ledger per saved version of the data (and day), shared by every screen instead of rebuilt on each redraw. */
    val ledger: app.simplewallet.core.Ledger
        get() {
            val d = data
            val t = today
            cachedLedger?.let { if (it.data === d && it.today == t) return it }
            return app.simplewallet.core.Ledger(d, t).also { cachedLedger = it }
        }

    /** An "Are you sure?" question waiting for an answer (deletes, discarding typed text). */
    /** [no]: the second button's word (Cancel when null); [onNo] runs on it and on tapping outside. */
    class Confirm(val title: String, val body: String?, val yes: String, val action: () -> Unit, val no: String? = null, val onNo: (() -> Unit)? = null, /** Shown in the warning colour: it deletes, removes or throws away something. */ val danger: Boolean = false,
        /** The other way round: [no] throws something away, and a tap beside the question changes nothing. */ val safe: Boolean = false,
        /** A third answer; the answers then stand under each other. */ val more: Pair<String, () -> Unit>? = null)
    var confirm: Confirm? by mutableStateOf(null)

    /** Asks first, then runs [action] on yes. */
    fun ask(title: String, body: String?, yes: String, danger: Boolean = true, action: () -> Unit) { confirm = Confirm(title, body, yes, action, danger = danger) }
    /** Asks with two answers that both do something. */
    fun choose(title: String, body: String?, yes: String, no: String, onNo: () -> Unit, onYes: () -> Unit) { confirm = Confirm(title, body, yes, onYes, no, onNo) }
    private var toastJob: Job? = null

    /** "Check for updates" in Settings › About; only runs when tapped. */
    val updater = Updater(app, viewModelScope)
    /** App lock (off by default); see Settings › Privacy. */
    val lock = AppLock(app)
    /** How the switchable views were last left; see Settings › Screens. */
    val views = ViewMemory(app)

    init {
        refreshDay()
        loadNote?.let { showToast(it) }
        val d0 = data
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { try { Receipts.prune(app, d0) } catch (_: Exception) { } }
    }

    /** Categories added by an update (e.g. money-in ones) come with English names: in German, they get German ones. */
    private fun namedNewCategories(d: WalletData): WalletData =
        if (d.settings.language != app.simplewallet.core.Lang.EN) app.simplewallet.ui.withCategoryLanguage(d, d.settings.language) else d

    private fun load(): WalletData {
        val now = LocalDate.now()
        copyBeforeUpdate()
        // The last good version is kept as a backup in case the main file was cut off mid-write.
        if (!file.exists() || file.length() == 0L) {
            if (backup.exists()) {
                val r = try { WalletJson.readReport(backup.readText(), now) } catch (_: Exception) { null }
                if (r != null && r.skipped == 0) return r.data
                // Neither the file nor its backup can be read: never start setup over it.
                return needsRecovery(r?.data, r?.skipped ?: 0, keepBroken(backup, "unreadable"), now)
            }
            if (!file.exists()) return freshWallet(now)
        }
        return try {
            val r = WalletJson.readReport(file.readText(), now)
            // Some entries (or whole parts) could not be read: keep the original and ask what to do.
            if (r.skipped > 0) needsRecovery(namedNewCategories(r.data), r.skipped, keepBroken(file, "partly-read"), now)
            else namedNewCategories(r.data)
        } catch (e: Exception) {
            // Never overwrite data we could not read: keep a copy next to it.
            val kept = keepBroken(file, "unreadable")
            val b = try { WalletJson.readReport(backup.readText(), now) } catch (_: Exception) { null }
            if (b != null && b.skipped == 0) { loadNote = tr("The newest file couldn't be read · opened the copy from before the last change"); b.data }
            else needsRecovery(null, 0, kept, now)
        }
    }

    /** A new, empty wallet; a phone set to German starts in German, and the main currency is the phone region's (15 Dec pick 6A). */
    private fun freshWallet(now: LocalDate): WalletData {
        val fresh0 = WalletData.fresh(now)
        val fresh = fresh0.copy(settings = fresh0.settings.copy(currency = app.simplewallet.core.Region.phoneCurrency(java.util.Locale.getDefault())))
        // The phone's language when the app speaks it (15 Dec pick 13A), else English.
        val lang = app.simplewallet.ui.phoneLang()
        return if (lang == app.simplewallet.core.Lang.EN) fresh
        else app.simplewallet.ui.withCategoryLanguage(fresh.copy(settings = fresh.settings.copy(language = lang)), lang)
    }

    /**
     * Keeps a copy of a file that couldn't be (fully) read: next to the wallet, and among the safety copies so it
     * shows under Settings › Backup & about. Returns the kept copy (null if even that failed).
     */
    private fun keepBroken(src: File, tag: String): File? = try {
        // Opening again before anything was picked: the copy kept last time is used, not made again.
        val bytes = src.readBytes()
        val same = src.parentFile?.listFiles { f -> f.name.startsWith("wallet.$tag-") && f.length() == bytes.size.toLong() }
            ?.firstOrNull { it.readBytes().contentEquals(bytes) }
        if (same != null) same else keepNew(src, tag)
    } catch (_: Exception) { null }

    private fun keepNew(src: File, tag: String): File? = try {
        val kept = File(src.parentFile, "wallet.$tag-${System.currentTimeMillis()}.json")
        src.copyTo(kept, overwrite = true)
        try {
            safetyDir.mkdirs()
            val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss"))
            src.copyTo(File(safetyDir, "copy-${stamp}_before-$tag.json"), overwrite = true)
        } catch (_: Exception) {}
        kept
    } catch (_: Exception) { null }

    /** Opens the recovery screen instead of the app; [partial] is what could be read (shown only if you pick it). */
    private fun needsRecovery(partial: WalletData?, skipped: Int, broken: File?, now: LocalDate): WalletData {
        recovery = Recovery(skipped, goodCopy(now, broken), broken)
        return partial ?: freshWallet(now)
    }

    /** The newest safety copy (or the copy from before the last change) that reads without any problem. */
    private fun goodCopy(now: LocalDate, broken: File?): RecoveryCopy? {
        val stampFormat = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")
        fun at(f: File): java.time.LocalDateTime = if (f == backup) lastModified(f)
            else runCatching { java.time.LocalDateTime.parse(f.name.removePrefix("copy-").take(17), stampFormat) }.getOrNull() ?: lastModified(f)
        val candidates = (safetyCopies() + listOfNotNull(backup.takeIf { it.exists() && it.length() > 0 }))
            .filter { broken == null || it.name != broken.name }
            .sortedByDescending { at(it) }
        for (f in candidates.take(12)) {
            val r = try { WalletJson.readReport(f.readText(), now) } catch (_: Exception) { continue }
            if (r.skipped > 0 || !r.data.settings.setupDone) continue
            return RecoveryCopy(f, at(f), r.data.accounts.count { !it.archived }, r.data.txs.size)
        }
        return null
    }

    private fun lastModified(f: File): java.time.LocalDateTime =
        java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(f.lastModified()), java.time.ZoneId.systemDefault())

    /** Recovery: "Use the copy from …". False if it couldn't be read after all. */
    fun recoverFromCopy(): Boolean {
        val c = recovery?.copy ?: return false
        val text = try { c.file.readText() } catch (_: Exception) { return false }
        return recoverWith(text)
    }

    /** Recovery: a backup file you picked (or a copy). Saving starts again only once it worked. */
    fun recoverWith(text: String): Boolean {
        val keep = recovery ?: return importText(text)
        recovery = null
        val ok = importText(text, fromSetup = true)
        if (!ok) { recovery = keep; return false }
        // Undo would bring back the wallet that couldn't be opened, so it isn't offered.
        toast?.let { if (it.undo != null) toast = it.copy(undo = null) }
        refreshDay()
        return true
    }

    /** Recovery, only after some entries couldn't be read: carry on with what could be read. */
    fun recoverOpenAnyway() {
        val r = recovery ?: return
        recovery = null
        set(data)
        refreshDay()
        showToast(trN(r.skipped, "%1\$s entries couldn't be read · the original file is kept", r.skipped))
    }

    /** Recovery: an empty wallet and setup. The file that couldn't be read stays where it was kept. */
    fun recoverFresh() {
        if (recovery == null) return
        recovery = null
        set(freshWallet(LocalDate.now()))
    }

    /** Recovery: the file that couldn't be read, put where it can be shared (FileProvider "exports"). Null if there is none. */
    fun brokenForSharing(): File? {
        val src = recovery?.broken?.takeIf { it.exists() } ?: return null
        return try {
            val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            File(dir, "simplewallet-unreadable-$today.json").also { src.copyTo(it, overwrite = true) }
        } catch (_: Exception) { null }
    }

    /**
     * With "Live rates" on, gets today's rates for the switched-on currencies from the ECB data at
     * frankfurter.app. Only currency codes are sent. Fails quietly when offline; the last rates stay.
     */
    fun refreshRates(force: Boolean = false) {
        val s = data.settings
        val codes = usedCurrencies(data)
        if (!s.liveRates || codes.isEmpty()) return
        if (!force && s.ratesDate == LocalDate.now().toString() && codes.all { it in s.rates }) return
        viewModelScope.launch {
            val got = withContext(Dispatchers.IO) { fetchRates(s.currency, codes) } ?: return@launch
            remember { d -> app.simplewallet.core.Ops.applyFetched(d, got.second, got.first, nowText()) }
        }
    }

    /** A rate the app wants by itself, e.g. for a currency just picked: only with Live data on, else [onDone] gets null right away. */
    fun wantRate(code: String, onDone: (Map<String, Double>?) -> Unit = {}) {
        if (data.settings.liveRates) updateRatesNow(code, onDone) else onDone(null)
    }

    /**
     * One-time update, also with "Live rates" off: gets today's rates for [only] (or every switched-on
     * currency) and says how it went. [onDone] gets the new rates, or null when offline.
     */
    fun updateRatesNow(only: String? = null, onDone: (Map<String, Double>?) -> Unit = {}) {
        val s = data.settings
        val codes = (only?.let { listOf(it) } ?: usedCurrencies(data)).filter { it != s.currency }
        if (codes.isEmpty()) { onDone(null); return }
        viewModelScope.launch {
            val got = withContext(Dispatchers.IO) { fetchRates(s.currency, codes) }
            if (got == null) {
                showToast(app.simplewallet.ui.tr("Couldn't get rates. Are you online?"))
                onDone(null); return@launch
            }
            remember { d -> app.simplewallet.core.Ops.applyFetched(d, got.second, got.first, nowText()) }
            showToast(app.simplewallet.ui.tr("Rates updated · %1\$s", app.simplewallet.ui.fetchedText(data.settings.ratesFetched)))
            onDone(got.second)
        }
    }

    /** Local date-time to the minute, "2026-12-08T12:58". */
    fun nowText(): String = java.time.LocalDateTime.now().withSecond(0).withNano(0).toString()

    /** Every other currency the wallet uses: picked on +, accounts, recurring payments and the trip. */
    private fun usedCurrencies(d: app.simplewallet.core.WalletData): List<String> {
        val s = d.settings
        return ((if (s.multiCurrency) s.currencies else emptySet()) + d.accounts.mapNotNull { it.currency } + d.recurring.mapNotNull { it.currency } + listOfNotNull(s.tripCurrency))
            .filter { it != s.currency }.distinct()
    }

    private fun fetchRates(base: String, codes: List<String>): Pair<String, Map<String, Double>>? {
        val hosts = listOf("https://api.frankfurter.dev/v1/latest?base=$base&symbols=", "https://api.frankfurter.app/latest?from=$base&to=")
        for (h in hosts) {
            try {
                val c = java.net.URL(h + codes.joinToString(",")).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                try {
                    if (c.responseCode != 200) continue
                    val o = org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    val r = o.getJSONObject("rates")
                    val map = r.keys().asSequence().mapNotNull { k -> r.optDouble(k, 0.0).takeIf { it > 0 && it.isFinite() }?.let { k to it } }.toMap()
                    if (map.isNotEmpty()) return o.optString("date", LocalDate.now().toString()) to map
                } finally { c.disconnect() }
            } catch (_: Exception) { }
        }
        return null
    }

    // ---------- live stock prices (Settings › Live data) ----------

    /**
     * Puts today's prices into linked stocks. Uses the morning file when it already has today's prices,
     * otherwise goes online. [force] always goes online and says how it went.
     */
    fun refreshStocks(force: Boolean = false) {
        // Stocks with Live data on, coins when they update by themselves (15 Dec pick 3); ↻ also gets coins on tap.
        val syms = if (force) (app.simplewallet.core.StockQuotes.autoSymbols(data) + app.simplewallet.core.StockQuotes.coinSymbols(data)).distinct()
            else app.simplewallet.core.StockQuotes.autoSymbols(data)
        if (syms.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val cache = withContext(Dispatchers.IO) {
                val c = StockPrices.readCache(ctx)
                if (!force && StockPrices.fresh(c) && syms.all { it in c!!.quotes }) c
                else {
                    val got = StockPrices.quotes(syms, data.settings.currency)
                    if (got.isEmpty()) null else StockPrices.Cache(StockPrices.now(), (c?.quotes ?: emptyMap()) + got).also { StockPrices.writeCache(ctx, it) }
                }
            }
            if (cache == null) { if (force) showToast(tr("Couldn't get prices. Are you online?")); return@launch }
            val use = cache.quotes.filterKeys { it in syms }
            val missing = app.simplewallet.core.StockQuotes.missingRates(data, use.values)
            if (missing.isNotEmpty()) withContext(Dispatchers.IO) { fetchRates(data.settings.currency, missing) }?.let { got ->
                remember { d -> app.simplewallet.core.Ops.applyFetched(d, got.second, got.first, nowText()) }
            }
            remember { d -> app.simplewallet.core.StockQuotes.apply(d, use, cache.at, onlyNewer = !force) }
            coinAlerts()
            if (force) showToast(tr("Prices updated · %1\$s", app.simplewallet.ui.fetchedText(cache.at)))
        }
    }

    /**
     * Coin prices (15 Dec picks 3 + 4A): by themselves on opening the app, at most every 15 minutes; [force] (↻) any
     * time unless they are typed by you. Not through the morning file, so a price is never older than it says.
     */
    fun refreshCoins(force: Boolean = false, done: () -> Unit = {}) {
        val syms = app.simplewallet.core.StockQuotes.coinSymbols(data)
        val mode = app.simplewallet.core.Crypto.mode(data)
        if (syms.isEmpty() || (!force && (mode != app.simplewallet.core.CryptoMode.AUTO || !app.simplewallet.core.Crypto.stale(data, java.time.LocalDateTime.now())))) { done(); return }
        viewModelScope.launch {
            val got = withContext(Dispatchers.IO) {
                val q = StockPrices.quotes(syms, data.settings.currency)
                val missing = app.simplewallet.core.StockQuotes.missingRates(data, q.values)
                q to (if (missing.isNotEmpty()) fetchRates(data.settings.currency, missing) else null)
            }
            done()
            if (got.first.isEmpty()) { if (force) showToast(tr("Couldn't get prices. Are you online?")); return@launch }
            got.second?.let { r -> remember { d -> app.simplewallet.core.Ops.applyFetched(d, r.second, r.first, nowText()) } }
            val at = nowText()
            remember { d -> app.simplewallet.core.StockQuotes.apply(d, got.first, at) }
            coinAlerts()
            if (force) showToast(tr("Prices updated · %1\$s", app.simplewallet.ui.fetchedText(at)))
        }
    }

    /** Coin price alerts that went off (pick 14A): a note each, then they turn off. */
    private fun coinAlerts() {
        val fired = CoinAlerts.check(getApplication(), data)
        if (fired.isEmpty()) return
        // Notes aren't allowed: the app itself says it, instead of turning the alert off without a word.
        if (!PaymentReminders.canNotify(getApplication())) showToast(fired.joinToString(" · ") { CoinAlerts.title(data, it) } + " · " + tr("The alert is now off."))
        remember { d -> app.simplewallet.core.Crypto.clearAlerts(d, fired) }
        CoinAlerts.forget(getApplication(), fired)
    }

    /** A search hit with its price in the depot's currency (null when there is no price or rate). */
    data class StockFound(val hit: app.simplewallet.core.StockHit, val cents: Long?, val quote: app.simplewallet.core.Quote?)

    /** Suggestions while typing a stock name: the best matches with today's price. Null when offline. */
    fun searchStocks(q: String, depotCur: String, coinsOnly: Boolean = false, done: (List<StockFound>?) -> Unit) {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                val yahoo = StockPrices.search(q)
                // Coins (15 Dec pick 3A + note): Yahoo first, CoinGecko for coins Yahoo doesn't have. A coin is priced in the account's currency where it can be.
                val gecko = if (coinsOnly || q.trim().length >= 2) (if (coinsOnly || yahoo.isNullOrEmpty() || yahoo.any { it.coin }) StockPrices.searchCoins(q) else null) else null
                if (yahoo == null && gecko == null) return@withContext null
                val ys = (yahoo ?: emptyList()).filter { !coinsOnly || it.coin }.map { h -> app.simplewallet.core.StockQuotes.coinIn(h.symbol, depotCur)?.let { h.copy(symbol = it) } ?: h }
                val tickers = ys.filter { it.coin }.map { it.ticker.uppercase() }.toSet()
                val gs = (gecko ?: emptyList()).filter { it.ticker.uppercase() !in tickers }
                val hits = (if (coinsOnly) (ys.take(3) + gs).take(6) else ys.take(5) + gs.filter { yahoo.isNullOrEmpty() }.take(2))
                val quotes0 = StockPrices.quotes(hits.map { it.symbol }, depotCur)
                // A coin pair in the account's currency that Yahoo doesn't have: back to the dollar pair.
                val usd = hits.filter { it.coin && it.symbol !in quotes0 && app.simplewallet.core.StockQuotes.isYahooCoin(it.symbol) }.map { it.symbol.substringBeforeLast('-') + "-USD" }
                val quotes1 = if (usd.isEmpty()) emptyMap() else StockPrices.quotes(usd, depotCur)
                val fixed = hits.map { h -> val u = h.symbol.substringBeforeLast('-') + "-USD"; if (h.symbol !in quotes0 && u in quotes1) h.copy(symbol = u) else h }
                val quotes = quotes0 + quotes1
                val missing = app.simplewallet.core.StockQuotes.missingRates(data, quotes.values)
                val rates = if (missing.isNotEmpty()) fetchRates(data.settings.currency, missing) else null
                Triple(fixed, quotes, rates)
            }
            if (found == null) { done(null); return@launch }
            found.third?.let { got -> remember { d -> app.simplewallet.core.Ops.applyFetched(d, got.second, got.first, nowText()) } }
            done(found.first.map { h -> val qt = found.second[h.symbol]; StockFound(h, qt?.let { app.simplewallet.core.StockQuotes.cents(data, it, depotCur) }, qt) })
        }
    }

    /** Price lines by symbol and time span, kept while the app is open; an empty one couldn't be loaded. */
    val histories = androidx.compose.runtime.mutableStateMapOf<String, List<app.simplewallet.core.StockQuotes.PricePoint>>()

    fun loadHistory(symbol: String, span: app.simplewallet.core.StockQuotes.Span) {
        val key = symbol + span.name
        if (histories[key]?.isNotEmpty() == true) return
        histories.remove(key)
        viewModelScope.launch { histories[key] = withContext(Dispatchers.IO) { StockPrices.history(symbol, span) } ?: emptyList() }
    }

    /**
     * "Pull current price": today's price for [symbol], or for the best match of [name] when the stock isn't linked yet.
     * [done] gets the hit and the price in cents of [depotCur]; nulls with a toast when it didn't work.
     */
    fun pullPrice(symbol: String?, exchange: String?, name: String, depotCur: String, always: () -> Unit = {}, done: (app.simplewallet.core.StockHit, Long) -> Unit) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                val hit = symbol?.let { app.simplewallet.core.StockHit(it, name, exchange ?: "", "") }
                    ?: (StockPrices.search(name) ?: return@withContext "offline").firstOrNull() ?: return@withContext "none"
                val q = StockPrices.quote(hit.symbol, depotCur) ?: return@withContext "offline"
                val missing = app.simplewallet.core.StockQuotes.missingRates(data, listOf(q))
                hit to (q to (if (missing.isNotEmpty()) fetchRates(data.settings.currency, missing) else null))
            }
            always()
            when (r) {
                "offline" -> showToast(tr("Couldn't get a price. Are you online?"))
                "none" -> showToast(tr("No stock found for “%1\$s”", name.trim()))
                is Pair<*, *> -> {
                    @Suppress("UNCHECKED_CAST") val hit = r.first as app.simplewallet.core.StockHit
                    @Suppress("UNCHECKED_CAST") val pair = r.second as Pair<app.simplewallet.core.Quote, Pair<String, Map<String, Double>>?>
                    val q = pair.first; val got = pair.second
                    got?.let { g -> remember { d -> app.simplewallet.core.Ops.applyFetched(d, g.second, g.first, nowText()) } }
                    val cents = app.simplewallet.core.StockQuotes.cents(data, q, depotCur)
                    if (cents == null) showToast(tr("Price is in %1\$s, but there's no rate for it yet", q.currency)) else done(hit, cents)
                }
            }
        }
    }

    /** Called on start and whenever the app comes back: books due recurring payments. */
    fun refreshDay() {
        // Nothing runs or is saved over a wallet that couldn't be opened, until you pick what to do.
        if (recovery != null) return
        // A save that failed is tried again when you come back to the app.
        if (saveFailed) retrySave()
        refreshRates()
        refreshStocks()
        refreshCoins()
        today = LocalDate.now()
        // A broken entry must never stop the app from opening.
        val before = data
        val booked = try { Ops.processCards(Ops.processRecurring(app.simplewallet.core.Trash.prune(data, today), today), today) } catch (e: Exception) { data }
        val (next0, goalMsg) = protectGoals(booked)
        // Last month's rest goes where you set it, by itself (25 Dec pick 75 B).
        val next = try { app.simplewallet.core.MonthRest.auto(next0, today) } catch (e: Exception) { next0 }
        if (next != data) set(next)
        // Cash payments booked while you were away: a note on the phone says which bills the app guessed (pick 2B).
        if (next.settings.guessMode == app.simplewallet.core.GuessMode.ASK) try {
            app.simplewallet.core.Cash.newGuesses(before, next).forEach { BillsNote.post(getApplication<Application>(), next, it, today) }
        } catch (e: Exception) { }
        goalMsg?.let { showToast(it) }
        makeSafetyCopy()
        autoBackupIfDue()
        checkPhone()
        remindBackup()
    }

    /** Notes what this phone has that no backup holds; a wallet from another phone gets its list of what is left to do (25 Dec picks 115 A, 116 A). */
    private fun checkPhone() {
        if (recovery != null || !data.settings.setupDone) return
        val ctx = getApplication<Application>()
        val s = try { app.simplewallet.core.NewPhone.check(data.settings, PhoneMark.id(ctx), PhoneMark.has(ctx, data)) } catch (e: Exception) { return }
        if (s != data.settings) remember { it.copy(settings = s) }
    }

    /** "Later" on the card about the backup that doesn't work: quiet for three days. */
    fun backupFailLater() {
        AutoBackupFolder.later(getApplication(), today.plusDays(3))
        autoBackup = AutoBackupFolder.status(getApplication())
    }

    // ---------- safety copies (kept inside the app, never removed by Delete all data) ----------

    /** How many of the [app.simplewallet.ui.News] were seen; a fresh install has nothing new to tell. */
    var newsSeen by mutableStateOf(Int.MAX_VALUE)
        private set
    fun newsRead(n: Int) {
        newsSeen = n
        getApplication<Application>().getSharedPreferences("app", android.content.Context.MODE_PRIVATE).edit().putInt("newsSeen", n).apply()
    }

    /**
     * The first start after an app update keeps the file exactly as the older version wrote it, before this version
     * reads and changes it (SYN-01). Stays 90 days, shown with the other safety copies.
     */
    private fun copyBeforeUpdate() {
        try {
            val ctx = getApplication<Application>()
            val prefs = ctx.getSharedPreferences("app", android.content.Context.MODE_PRIVATE)
            @Suppress("DEPRECATION")
            val now = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))
            val last = prefs.getLong("lastVersion", -1L)
            // Older versions didn't count the news: everything is new after such an update.
            newsSeen = if (prefs.contains("newsSeen") || last != -1L) prefs.getInt("newsSeen", 0) else app.simplewallet.ui.News.ALL.size.also { prefs.edit().putInt("newsSeen", it).apply() }
            if (last == now) return
            if (last != -1L && file.exists() && file.length() > 0) {
                safetyDir.mkdirs()
                val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss"))
                file.copyTo(File(safetyDir, "copy-${stamp}_before-update-$last.json"), overwrite = true)
            }
            prefs.edit().putLong("lastVersion", now).apply()
        } catch (_: Exception) {}
    }

    private val safetyDir get() = File(getApplication<Application>().filesDir, "safety")

    /** Safety copies, newest first. */
    fun safetyCopies(): List<File> =
        safetyDir.listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.name } ?: emptyList()

    /** Makes a copy when one is due (or always with [force]), then keeps only the newest ones. */
    fun makeSafetyCopy(force: Boolean = false, label: String = "") {
        val s = data.settings
        if (recovery != null || !s.setupDone || (!force && !s.safetyOn)) return
        val last = safetyCopies().firstOrNull { !it.name.contains("_before-") }?.name?.removePrefix("copy-")?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (!force && !app.simplewallet.core.Backup.safetyDue(last, s.safetyEvery, today)) return
        // Copies right before a restore or delete-all always keep everything, whatever routine copies keep.
        val text = app.simplewallet.core.Backup.text(data, today, if (force) 0 else s.safetyScope)
        val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss"))
        viewModelScope.launch(io) {
            try {
                safetyDir.mkdirs()
                File(safetyDir, "copy-$stamp$label.json").writeText(text)
                // Regular copies past the number to keep go; copies made before a restore or delete-all stay 30 days.
                val regular = safetyCopies().filter { !it.name.contains("_before-") }
                regular.drop(s.safetyKeep.coerceAtLeast(1)).forEach { it.delete() }
                val cutoff = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
                val updateCutoff = System.currentTimeMillis() - 90L * 24 * 3600 * 1000
                safetyCopies().filter { it.name.contains("_before-") && it.lastModified() < (if (it.name.contains("_before-update")) updateCutoff else cutoff) }.forEach { it.delete() }
            } catch (_: Exception) {}
        }
    }

    /** Restores a safety copy; what is in the app now is kept as a copy first. */
    fun restoreSafety(f: File): Boolean {
        makeSafetyCopy(force = true, label = "_before-restore")
        return try { importText(f.readText(), keepCopy = false) } catch (e: Exception) { false }
    }

    private var remindedToday: LocalDate? = null

    /**
     * A gentle note when no backup file was made for a while, with "Back up now". Not with "Back up by itself" on.
     */
    private fun remindBackup() {
        val s = data.settings
        if (!s.setupDone || remindedToday == today || autoRunning) return
        if (s.autoBackupOn && s.autoBackupUri != null) {
            // When it doesn't work, a card on Home says so (25 Dec pick 114 A).
            return
        }
        if (s.backupRemind <= 0) return
        val last = s.lastBackupAt?.let { runCatching { java.time.LocalDateTime.parse(it).toLocalDate() }.getOrNull() }
        // Nothing backed up yet: the first reminder comes a week after the first entry, not on day one.
        val from = last ?: data.txs.minOfOrNull { it.date }?.let { maxOf(it, firstDay()) } ?: return
        if (from.plusDays(if (last == null) 7L else s.backupRemind.toLong()).isAfter(today)) return
        remindedToday = today
        showToast(if (last == null) tr("No backup yet")
            else java.time.temporal.ChronoUnit.DAYS.between(last, today).let { n -> if (n == 1L) tr("Last backup yesterday") else tr("Last backup %1\$s days ago", n) },
            action = tr("Back up now") to { backupNow() })
    }

    /** The day the app was first installed on this phone. */
    private fun firstDay(): java.time.LocalDate = runCatching {
        val a: Application = getApplication()
        java.time.Instant.ofEpochMilli(a.packageManager.getPackageInfo(a.packageName, 0).firstInstallTime).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    }.getOrDefault(today)

    /** "Back up now" on the reminder: into the picked folder when "Back up by itself" has one, else to Downloads. */
    fun backupNow() {
        val s = data.settings
        if (s.autoBackupOn && AutoBackupFolder.canWrite(getApplication(), s.autoBackupUri)) { runAutoBackup(showResult = true); return }
        val name = saveToDownloads()
        showToast(if (name != null) tr("Saved to Downloads · %1\$s", name) else tr("Couldn't save the backup"))
    }

    /** Makes the weekly backup into the picked folder when one is due (on start and coming back to the app). */
    private fun autoBackupIfDue() {
        val app = getApplication<Application>()
        autoBackup = AutoBackupFolder.status(app)
        // A backup made by the morning check counts as backed up (it can't write the wallet file itself).
        autoBackup.lastOk?.withSecond(0)?.withNano(0)?.let { ok ->
            val known = data.settings.lastBackupAt?.let { runCatching { java.time.LocalDateTime.parse(it) }.getOrNull() }
            if (recovery == null && (known == null || known.isBefore(ok))) remember { it.copy(settings = it.settings.copy(lastBackupAt = ok.toString())) }
        }
        if (recovery == null && AutoBackupFolder.due(app, data, today)) runAutoBackup(showResult = false)
    }

    /**
     * Writes a backup into the picked folder now. [showResult]: says how it went (tapped by the user); if the folder
     * didn't work, the file goes to Downloads instead. Run by itself, a failure shows as a card on Home.
     */
    fun runAutoBackup(showResult: Boolean) {
        if (autoRunning) return
        autoRunning = true
        val d = data
        val day = today
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val ok = try { AutoBackupFolder.write(app, d, day) } catch (e: Exception) { false }
            withContext(Dispatchers.Main) {
                autoRunning = false
                autoBackup = AutoBackupFolder.status(app)
                if (ok) markBackedUp()
                when {
                    ok && showResult -> showToast(tr("Backup saved to %1\$s", d.settings.autoBackupFolder ?: ""))
                    ok -> Unit
                    showResult -> {
                        val name = saveToDownloads()
                        showToast(if (name != null) tr("The folder didn't work · saved to Downloads · %1\$s", name) else tr("Couldn't save the backup"))
                    }
                    // Home shows a card with the reason (25 Dec pick 114 A).
                    else -> Unit
                }
            }
        }
    }

    /** A folder was picked for "Back up by itself": keeps the right to write there, turns it on and backs up now. */
    fun useBackupFolder(uri: android.net.Uri) {
        val app = getApplication<Application>()
        if (!AutoBackupFolder.keep(app, uri)) { showToast(tr("Couldn't use that folder")); return }
        val old = data.settings.autoBackupUri
        if (old != null && old != uri.toString()) AutoBackupFolder.release(app, old)
        AutoBackupFolder.clearFailure(app)
        val name = AutoBackupFolder.folderName(app, uri)
        remember { it.copy(settings = it.settings.copy(autoBackupOn = true, autoBackupUri = uri.toString(), autoBackupFolder = name)) }
        autoBackup = AutoBackupFolder.status(app)
        runAutoBackup(showResult = true)
    }

    /** Turns "Back up by itself" off (the folder is remembered for turning it on again). */
    fun stopAutoBackup() = remember { it.copy(settings = it.settings.copy(autoBackupOn = false)) }

    /** Notes that a backup file was just made. */
    fun markBackedUp() = remember { it.copy(settings = it.settings.copy(lastBackupAt = nowText())) }

    /** What "Delete all data" takes along (25 Dec pick 113 A). Safety copies stay unless ticked. */
    data class Wipe(val entries: Boolean = true, val vault: Boolean = true, val links: Boolean = true, val copies: Boolean = false) {
        val any: Boolean get() = entries || vault || links || copies
    }

    /**
     * Deletes what is ticked; with the entries, setup starts again. Backup files elsewhere are never touched, and
     * unless the safety copies go too, one of what is there now is made first.
     */
    fun deleteAll(w: Wipe) {
        val ctx = getApplication<Application>()
        if (!w.copies) makeSafetyCopy(force = true, label = "_before-delete")
        toast = null
        undoTo = null
        if (w.vault) DocVault.list(ctx).forEach { try { DocVault.delete(ctx, it.id) } catch (_: Exception) { } }
        // Sharing needs the accounts, so it ends with them.
        if (w.links || w.entries) PartnerKeys.forget(ctx)
        if (w.links) { lock.turnOff(); BackupLockStore.turnOff(ctx) }
        val old = data
        var next = old
        if (w.entries) {
            app.simplewallet.ui.EntryDraft.clear(ctx)
            AutoBackupFolder.release(ctx, old.settings.autoBackupUri)
            AutoBackupFolder.clearFailure(ctx)
            BankNotifs.save(ctx, emptyList())
            val fresh = WalletData.fresh(LocalDate.now())
            next = fresh.copy(cards = old.cards, settings = fresh.settings.copy(language = old.settings.language, currency = app.simplewallet.core.Region.phoneCurrency(java.util.Locale.getDefault()), payApps = old.settings.payApps))
        }
        if (w.vault) next = next.copy(cards = emptyList(), settings = next.settings.copy(payApps = emptyList()))
        if (w.links) next = app.simplewallet.core.Partner.remove(next)
        set(next)
        viewModelScope.launch(io) {
            if (w.copies) safetyCopies().forEach { it.delete() }
            if (w.copies && w.entries) Receipts.dir(ctx).listFiles()?.forEach { it.delete() }
            // The file kept from the save before would still hold everything: written twice, both are the new one.
            withContext(NonCancellable) { saveLock.withLock { try { repeat(2) { writeAtomically(WalletJson.write(next)) } } catch (_: Exception) { } } }
        }
        if (!w.entries) showToast(tr("Deleted"))
    }

    private fun set(d: WalletData) {
        data = d
        // While the recovery screen is up, the file that couldn't be read is never overwritten.
        if (recovery != null) return
        save(d)
        // One switch for bank notifications: the listener's flag follows the wallet (Delete all, restore; audit ARC-003).
        try { val ctx = getApplication<Application>(); if (BankNotifs.on(ctx) != d.settings.bankNotifs) BankNotifs.setOn(ctx, d.settings.bankNotifs); if (d.settings.bankNotifs) BankNotifs.setMain(ctx, d.settings.currency) } catch (_: Exception) { }
    }

    /**
     * Writes [d] in the background: turned into JSON off the main thread, and when changes come quickly only the
     * newest is written. A failed write (e.g. storage full) doesn't crash: [saveFailed] shows a banner.
     */
    private fun save(d: WalletData) {
        if (pending.getAndSet(d) != null) return
        val day = today
        // ATOMIC: the save starts even when the screen closes while it still waits behind another write; NonCancellable
        // then carries it to the end (PERF-2: a queued save was dropped when the scope was cancelled before it started).
        viewModelScope.launch(io, start = kotlinx.coroutines.CoroutineStart.ATOMIC) {
            // Finishes even if the screen closes, and is flushed to disk before it replaces the old file.
            withContext(NonCancellable) {
                saveLock.withLock {
                    val latest = pending.getAndSet(null)
                    if (latest != null) {
                        val ok = try { writeAtomically(WalletJson.write(latest)); true } catch (e: Exception) { false }
                        withContext(Dispatchers.Main.immediate) { saveFailed = !ok }
                        // Home-screen widget and budget warnings (QuickAdd.kt), only for data that is on disk.
                        if (ok) QuickAdd.saved(getApplication<Application>(), latest, day)
                    }
                }
            }
        }
    }

    private fun writeAtomically(text: String) {
        val tmp = File(file.parentFile, "wallet.json.tmp")
        FileOutputStream(tmp).use { out -> out.write(text.toByteArray()); out.fd.sync() }
        if (file.exists() && file.length() > 0) file.copyTo(backup, overwrite = true)
        if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
    }

    /** "Try again" on the save banner (and when coming back to the app): saves what is in the app now. */
    fun retrySave() {
        if (recovery != null) return
        save(data)
    }

    /** The wallet an open undo goes back to; settings changed meanwhile (the eye, a tab) are kept. */
    private var undoTo: WalletData? = null

    /** A change that only touches settings leaves an open undo standing; any other change ends it. */
    private fun keepUndo(before: WalletData, after: WalletData) {
        val t = toast?.takeIf { it.undo != null } ?: return
        val u = undoTo
        if (u != null && before.copy(settings = after.settings) == after) undoTo = u.copy(settings = after.settings)
        else toast = t.copy(undo = null)
    }

    /** Applies a change. With [message], shows a toast that can undo it; [onUndo] puts back what isn't in the wallet. */
    fun update(message: String? = null, undoable: Boolean = true, watchMoves: Boolean = false, onUndo: (() -> Unit)? = null, /** Another wallet altogether (a restored backup): nothing of the old one is carried over. */ other: Boolean = false, /** A second button in the message, beside Undo. */ action: Pair<String, () -> Unit>? = null, change: (WalletData) -> WalletData) {
        val before = data
        // A counted cash whose balance moved without its bills is fixed by a guess, marked as such (audit 4 pick 18B).
        val changed = change(before).let { ch -> if (other) ch else try { app.simplewallet.core.Cash.reconcile(before, ch) } catch (e: Exception) { ch } }
        val (after0, goalMsg) = protectGoals(changed)
        // A changed limit counts from this month on; earlier months keep theirs (25 Dec pick 54 A).
        val after = if (other) after0 else app.simplewallet.core.Limits.keep(before, after0, today)
        if (after == before) { if (message != null) showToast(message, null); return }
        // An older undo would also throw away this change, so it is no longer offered.
        keepUndo(before, after)
        set(after)
        if (message != null) buzz++
        askGuesses(before, after)
        // A guess checked or changed in the app: its "I guessed the bills" note goes from the shade (audit RED-106).
        try {
            val stillGuess = after.txs.filter { it.bills?.mark == app.simplewallet.core.BillsMark.GUESS }.map { it.id }.toSet()
            before.txs.filter { it.bills?.mark == app.simplewallet.core.BillsMark.GUESS && it.id !in stillGuess }
                .forEach { BillsNote.cancel(getApplication(), it.id) }
        } catch (_: Exception) { }
        // Goal Keep moves bills without asking which: say which ones moved.
        if (watchMoves) askMoves(before, changed)
        val msg = listOfNotNull(message, goalMsg).joinToString(" · ").ifEmpty { null }
        if (msg != null) {
            undoTo = before
            showToast(msg, if (undoable && message != null) ({ set(undoTo ?: before); undoTo = null; movedAsk = emptyList(); onUndo?.invoke() }) else null, action)
        }
    }

    /** What goals do by themselves (month end, payday filling, keep when full); returns the data and a message. */
    private fun protectGoals(d0: WalletData): Pair<WalletData, String?> {
        // A planned payment without a date notes since when, so Home can ask about it later (2 Jan pick 3A).
        val d = app.simplewallet.core.NoDate.stamp(d0, today)
        val (out, msgs) = try { app.simplewallet.core.Goals.automatic(d, today) } catch (e: Exception) { return d to null }
        // Without a message it still counts: a bill's money set aside, a pay already looked at, a goal's new job (2 Jan repair).
        if (msgs.isEmpty()) { if (out.goals != d.goals) askMoves(d, out); return out to null }
        // Goals that kept or filled by themselves moved bills nobody picked (pick 6A).
        askMoves(d, out)
        fun name(id: String) = out.goals.firstOrNull { it.id == id }?.let { app.simplewallet.ui.goalName(it) } ?: ""
        val text = msgs.mapNotNull { m ->
            val (kind, a, b) = m.split("|").let { Triple(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "0" }.toLongOrNull() ?: 0L) }
            val money = app.simplewallet.core.Money.format(b)
            when (kind) {
                "monthEnd" -> app.simplewallet.ui.tr("Month over · %1\$s of %2\$s stays set aside", money, name(a))
                "payday" -> if (a == "1") app.simplewallet.ui.tr("%1\$s set aside for a goal", money) else app.simplewallet.ui.tr("%1\$s set aside for %2\$s goals", money, a)
                "autoKeep" -> app.simplewallet.ui.tr("%1\$s full · %2\$s kept set aside", name(a), money)
                "autoFinish" -> app.simplewallet.ui.tr("%1\$s reached · moved to Done goals", name(a))
                else -> null
            }
        }.joinToString(" · ").ifEmpty { null }
        return out to text
    }

    /** Saves a small preference without a message. An open undo would throw it away again, so that offer ends. */
    fun remember(change: (WalletData) -> WalletData) {
        val after = app.simplewallet.core.Limits.keep(data, change(data), today)
        if (after == data) return
        keepUndo(data, after)
        set(after)
    }

    fun showToast(text: String, undo: (() -> Unit)? = null, action: Pair<String, () -> Unit>? = null) {
        val t = Toast(System.nanoTime(), text, undo, action)
        toast = t
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            val ms = if (undo != null || action != null) 5000 else 2600
            // With a screen reader (or "time to take action" set in Android) it stays as long as that person needs.
            val am = getApplication<Application>().getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            delay((if (android.os.Build.VERSION.SDK_INT >= 29 && am != null) am.getRecommendedTimeoutMillis(ms, android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT or (if (ms == 5000) android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS else 0)) else ms).toLong())
            if (toast?.id == t.id) toast = null
        }
    }

    fun undoToast() {
        val t = toast ?: return
        toast = null
        t.undo?.invoke()
    }

    fun dismissToast() { toast = null }

    /** Writes a backup file the user can share or keep. */
    fun exportFile(): File {
        val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
        // Old exports hold old money data: only the newest one is kept.
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, BackupLockStore.fileName(getApplication(), "simplewallet-backup-$today"))
        f.writeText(BackupLockStore.backupText(getApplication(), data, today))
        // Counted as backed up only once an app was picked in the share sheet (see BackupSharedReceiver).
        return f
    }

    /**
     * Saves a backup straight into the phone's Downloads folder (Android 10 and newer).
     * Returns the file name, or null if it couldn't be saved there.
     */
    fun saveToDownloads(): String? {
        if (android.os.Build.VERSION.SDK_INT < 29) return null
        val app = getApplication<Application>()
        val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm"))
        val name = BackupLockStore.fileName(app, "simplewallet-backup-$stamp")
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = app.contentResolver
        val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { it.write(BackupLockStore.backupText(app, data, today).toByteArray(Charsets.UTF_8)) } ?: throw java.io.IOException()
            resolver.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            markBackedUp()
            name
        } catch (e: Exception) {
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            null
        }
    }

    /** Writes a backup to a place the user picked (used where Downloads can't be written directly). */
    fun saveTo(uri: android.net.Uri): Boolean = try {
        (getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(BackupLockStore.backupText(getApplication(), data, today).toByteArray(Charsets.UTF_8)) } != null).also { if (it) markBackedUp() }
    } catch (e: Exception) { false }

    /** The restored backup came from a phone with the app lock on, but it is off here: the app says so once. */
    var lockGone by mutableStateOf(false)

    /** Replaces everything with a backup. Returns false if the file could not be read. */
    fun importText(text: String, fromSetup: Boolean = false, keepCopy: Boolean = true): Boolean {
        if (!WalletJson.looksLikeBackup(text)) return false
        // What is in the app now is kept as a safety copy first, so a wrong file can always be undone.
        if (!fromSetup && keepCopy) makeSafetyCopy(force = true, label = "_before-restore")
        return try {
            val r = WalletJson.readReport(text, today)
            Receipts.restoreFrom(getApplication(), text)
            today = LocalDate.now()
            // Recurring payments and card pay days that fell due since the backup are booked now.
            val d0 = try { Ops.processCards(Ops.processRecurring(namedNewCategories(r.data), today), today) } catch (e: Exception) { r.data }
            // Restoring from the first-start screen always leads into the app, never back to setup.
            // You just restored from a backup, so that counts as backed up now (not the date stored in the file).
            val d1 = d0.copy(settings = d0.settings.copy(lastBackupAt = nowText()))
            val d2 = if (fromSetup) d1.copy(settings = d1.settings.copy(setupDone = true)) else d1
            // Paired: sharing pauses until the partner's phone was heard from, so nothing is deleted there (audit 4, pick 3A).
            val d = app.simplewallet.core.Partner.afterRestore(d2)
            // Another phone's file: Home lists what is left to do, the lock too.
            lockGone = d.settings.lockWas && !lock.on && (d.settings.phone.isEmpty() || d.settings.phone == PhoneMark.id(getApplication()))
            update(if (r.skipped > 0) app.simplewallet.ui.tr("Backup restored · %1\$s broken entries skipped", r.skipped) else app.simplewallet.ui.tr("Backup restored"), other = true) { d }
            checkPhone()
            true
        } catch (e: Exception) {
            false
        }
    }
}
