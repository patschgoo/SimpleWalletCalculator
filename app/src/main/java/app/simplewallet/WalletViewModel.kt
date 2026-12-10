package app.simplewallet

import app.simplewallet.ui.tr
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

/** Holds the wallet, saves every change to a JSON file in the app's private storage. */
class WalletViewModel(app: Application) : AndroidViewModel(app) {
    private val file = File(app.filesDir, "wallet.json")
    private val backup = File(app.filesDir, "wallet.json.bak")
    /** Entries that couldn't be read at start; said once, so a gap doesn't go unnoticed. (Before [data], which sets it.) */
    private var skippedOnLoad = 0
    private val saveLock = Mutex()
    // One writer at a time, in order, so an older version can never land on disk after a newer one.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(1)

    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set

    var data: WalletData by mutableStateOf(load())
        private set

    var toast: Toast? by mutableStateOf(null)
        private set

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
    class Confirm(val title: String, val body: String?, val yes: String, val action: () -> Unit)
    var confirm: Confirm? by mutableStateOf(null)

    /** Asks first, then runs [action] on yes. */
    fun ask(title: String, body: String?, yes: String, action: () -> Unit) { confirm = Confirm(title, body, yes, action) }
    private var toastJob: Job? = null

    /** "Check for updates" in Settings › About; only runs when tapped. */
    val updater = Updater(app, viewModelScope)
    /** App lock (off by default); see Settings › Privacy. */
    val lock = AppLock(app)
    /** How the switchable views were last left; see Settings › Screens. */
    val views = ViewMemory(app)

    init {
        refreshDay()
        if (skippedOnLoad > 0) showToast(tr("%1\$s entries couldn't be read · the original file is kept", skippedOnLoad))
    }

    /** Categories added by an update (e.g. money-in ones) come with English names: in German, they get German ones. */
    private fun namedNewCategories(d: WalletData): WalletData =
        if (d.settings.language == app.simplewallet.core.Lang.DE) app.simplewallet.ui.withCategoryLanguage(d, app.simplewallet.core.Lang.DE) else d

    private fun load(): WalletData {
        val now = LocalDate.now()
        // The last good version is kept as a backup in case the main file was cut off mid-write.
        if (!file.exists() || file.length() == 0L) {
            if (backup.exists()) try { return WalletJson.read(backup.readText(), now) } catch (_: Exception) {}
            if (!file.exists()) {
                // A phone set to German starts in German.
                val fresh = WalletData.fresh(now)
                return if (java.util.Locale.getDefault().language != "de") fresh
                else app.simplewallet.ui.withCategoryLanguage(fresh.copy(settings = fresh.settings.copy(language = app.simplewallet.core.Lang.DE)), app.simplewallet.core.Lang.DE)
            }
        }
        return try {
            val r = WalletJson.readReport(file.readText(), now)
            // Some entries could not be read: keep the original file so nothing is lost for good.
            if (r.skipped > 0) { file.copyTo(File(file.parentFile, "wallet.partly-read-${System.currentTimeMillis()}.json"), overwrite = true); skippedOnLoad = r.skipped }
            namedNewCategories(r.data)
        } catch (e: Exception) {
            // Never overwrite data we could not read: keep a copy next to it.
            file.copyTo(File(file.parentFile, "wallet.unreadable-${System.currentTimeMillis()}.json"), overwrite = true)
            try { WalletJson.read(backup.readText(), now) } catch (_: Exception) { WalletData.fresh(now) }
        }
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
        if (!data.settings.liveRates) return
        val syms = app.simplewallet.core.StockQuotes.linked(data)
        if (syms.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val cache = withContext(Dispatchers.IO) {
                val c = StockPrices.readCache(ctx)
                if (!force && StockPrices.fresh(c) && syms.all { it in c!!.quotes }) c
                else {
                    val got = StockPrices.quotes(syms)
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
            if (force) showToast(tr("Prices updated · %1\$s", app.simplewallet.ui.fetchedText(cache.at)))
        }
    }

    /** A search hit with its price in the depot's currency (null when there is no price or rate). */
    data class StockFound(val hit: app.simplewallet.core.StockHit, val cents: Long?, val quote: app.simplewallet.core.Quote?)

    /** Suggestions while typing a stock name: the best matches with today's price. Null when offline. */
    fun searchStocks(q: String, depotCur: String, done: (List<StockFound>?) -> Unit) {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                val hits = StockPrices.search(q)?.take(5) ?: return@withContext null
                val quotes = StockPrices.quotes(hits.map { it.symbol })
                val missing = app.simplewallet.core.StockQuotes.missingRates(data, quotes.values)
                val rates = if (missing.isNotEmpty()) fetchRates(data.settings.currency, missing) else null
                Triple(hits, quotes, rates)
            }
            if (found == null) { done(null); return@launch }
            found.third?.let { got -> remember { d -> app.simplewallet.core.Ops.applyFetched(d, got.second, got.first, nowText()) } }
            done(found.first.map { h -> val qt = found.second[h.symbol]; StockFound(h, qt?.let { app.simplewallet.core.StockQuotes.cents(data, it, depotCur) }, qt) })
        }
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
                val q = StockPrices.quote(hit.symbol) ?: return@withContext "offline"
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
        refreshRates()
        refreshStocks()
        today = LocalDate.now()
        // A broken entry must never stop the app from opening.
        val booked = try { Ops.processCards(Ops.processRecurring(data, today), today) } catch (e: Exception) { data }
        val (next, goalMsg) = protectGoals(booked)
        if (next != data) set(next)
        goalMsg?.let { showToast(it) }
        makeSafetyCopy()
        remindBackup()
    }

    // ---------- safety copies (kept inside the app, never removed by Delete all data) ----------

    private val safetyDir get() = File(getApplication<Application>().filesDir, "safety")

    /** Safety copies, newest first. */
    fun safetyCopies(): List<File> =
        safetyDir.listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.name } ?: emptyList()

    /** Makes a copy when one is due (or always with [force]), then keeps only the newest ones. */
    fun makeSafetyCopy(force: Boolean = false, label: String = "") {
        val s = data.settings
        if (!s.setupDone || (!force && !s.safetyOn)) return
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
                safetyCopies().filter { it.name.contains("_before-") && it.lastModified() < cutoff }.forEach { it.delete() }
            } catch (_: Exception) {}
        }
    }

    /** Restores a safety copy; what is in the app now is kept as a copy first. */
    fun restoreSafety(f: File): Boolean {
        makeSafetyCopy(force = true, label = "_before-restore")
        return try { importText(f.readText(), keepCopy = false) } catch (e: Exception) { false }
    }

    private var remindedToday: LocalDate? = null

    /** A gentle note when no backup file was made for a while (Settings › Backup › Remind me). */
    private fun remindBackup() {
        val s = data.settings
        if (!s.setupDone || s.backupRemind <= 0 || remindedToday == today) return
        val last = s.lastBackupAt?.let { runCatching { java.time.LocalDateTime.parse(it).toLocalDate() }.getOrNull() }
        if (last != null && last.plusDays(s.backupRemind.toLong()).isAfter(today)) return
        remindedToday = today
        showToast(if (last == null) app.simplewallet.ui.tr("No backup yet · Settings › Backup › Back up")
            else java.time.temporal.ChronoUnit.DAYS.between(last, today).let { n -> if (n == 1L) app.simplewallet.ui.tr("Last backup yesterday · Settings › Backup") else app.simplewallet.ui.tr("Last backup %1\$s days ago · Settings › Backup", n) })
    }

    /** Notes that a backup file was just made. */
    fun markBackedUp() = remember { it.copy(settings = it.settings.copy(lastBackupAt = nowText())) }

    /**
     * Deletes everything in the app and starts setup again. Backup files and safety copies are not touched;
     * a safety copy of what is there now is made first.
     */
    fun deleteAll() {
        makeSafetyCopy(force = true, label = "_before-delete")
        val lang = data.settings.language
        app.simplewallet.ui.EntryDraft.clear(getApplication())
        toast = null
        val fresh = WalletData.fresh(LocalDate.now())
        set(fresh.copy(settings = fresh.settings.copy(language = lang)))
    }

    private fun set(d: WalletData) {
        data = d
        val text = WalletJson.write(d)
        val day = today
        viewModelScope.launch(io) {
            // Finishes even if the screen closes, and is flushed to disk before it replaces the old file.
            withContext(NonCancellable) {
                saveLock.withLock {
                    val tmp = File(file.parentFile, "wallet.json.tmp")
                    FileOutputStream(tmp).use { out -> out.write(text.toByteArray()); out.fd.sync() }
                    if (file.exists() && file.length() > 0) file.copyTo(backup, overwrite = true)
                    if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
                }
            }
            // Home-screen widget and budget warnings (QuickAdd.kt).
            QuickAdd.saved(getApplication<Application>(), d, day)
        }
    }

    /** Applies a change. With [message], shows a toast that can undo it. */
    fun update(message: String? = null, undoable: Boolean = true, change: (WalletData) -> WalletData) {
        val before = data
        val (after, goalMsg) = protectGoals(change(before))
        if (after == before) { if (message != null) showToast(message, null); return }
        // An older undo would also throw away this change, so it is no longer offered.
        toast?.let { if (it.undo != null) toast = it.copy(undo = null) }
        set(after)
        val msg = listOfNotNull(message, goalMsg).joinToString(" · ").ifEmpty { null }
        if (msg != null) showToast(msg, if (undoable && message != null) ({ set(before) }) else null)
    }

    /** What goals do by themselves (month end, payday filling, keep when full); returns the data and a message. */
    private fun protectGoals(d: WalletData): Pair<WalletData, String?> {
        val (out, msgs) = try { app.simplewallet.core.Goals.automatic(d, today) } catch (e: Exception) { return d to null }
        if (msgs.isEmpty()) return d to null
        fun name(id: String) = out.goals.firstOrNull { it.id == id }?.let { app.simplewallet.ui.goalName(it) } ?: ""
        val text = msgs.mapNotNull { m ->
            val (kind, a, b) = m.split("|").let { Triple(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "0" }.toLongOrNull() ?: 0L) }
            val money = app.simplewallet.core.Money.format(b)
            when (kind) {
                "monthEnd" -> app.simplewallet.ui.tr("Month over · %1\$s of %2\$s went into keeping", money, name(a))
                "payday" -> if (a == "1") app.simplewallet.ui.tr("%1\$s went into a goal", money) else app.simplewallet.ui.tr("%1\$s went into %2\$s goals", money, a)
                "autoKeep" -> app.simplewallet.ui.tr("%1\$s full · %2\$s went into keeping", name(a), money)
                "autoFinish" -> app.simplewallet.ui.tr("%1\$s reached · moved to Done goals", name(a))
                else -> null
            }
        }.joinToString(" · ").ifEmpty { null }
        return out to text
    }

    /** Saves a small preference without a message. An open undo would throw it away again, so that offer ends. */
    fun remember(change: (WalletData) -> WalletData) {
        val after = change(data)
        if (after == data) return
        toast?.let { if (it.undo != null) toast = it.copy(undo = null) }
        set(after)
    }

    fun showToast(text: String, undo: (() -> Unit)? = null, action: Pair<String, () -> Unit>? = null) {
        val t = Toast(System.nanoTime(), text, undo, action)
        toast = t
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(if (undo != null || action != null) 5000 else 2600)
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
        val f = File(dir, "simplewallet-backup-$today.json")
        f.writeText(Backup.text(data, today))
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
        val name = "simplewallet-backup-$stamp.json"
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = app.contentResolver
        val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { it.write(Backup.text(data, today).toByteArray(Charsets.UTF_8)) } ?: throw java.io.IOException()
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
        (getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(Backup.text(data, today).toByteArray(Charsets.UTF_8)) } != null).also { if (it) markBackedUp() }
    } catch (e: Exception) { false }

    /** Replaces everything with a backup. Returns false if the file could not be read. */
    fun importText(text: String, fromSetup: Boolean = false, keepCopy: Boolean = true): Boolean {
        if (!WalletJson.looksLikeBackup(text)) return false
        // What is in the app now is kept as a safety copy first, so a wrong file can always be undone.
        if (!fromSetup && keepCopy) makeSafetyCopy(force = true, label = "_before-restore")
        return try {
            val r = WalletJson.readReport(text, today)
            today = LocalDate.now()
            // Recurring payments and card pay days that fell due since the backup are booked now.
            val d0 = try { Ops.processCards(Ops.processRecurring(namedNewCategories(r.data), today), today) } catch (e: Exception) { r.data }
            // Restoring from the first-start screen always leads into the app, never back to setup.
            // You just restored from a backup, so that counts as backed up now (not the date stored in the file).
            val d1 = d0.copy(settings = d0.settings.copy(lastBackupAt = nowText()))
            val d = if (fromSetup) d1.copy(settings = d1.settings.copy(setupDone = true)) else d1
            update(if (r.skipped > 0) app.simplewallet.ui.tr("Backup restored · %1\$s broken entries skipped", r.skipped) else app.simplewallet.ui.tr("Backup restored")) { d }
            true
        } catch (e: Exception) {
            false
        }
    }
}
