package app.simplewallet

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

data class Toast(val id: Long, val text: String, val undo: (() -> Unit)?)

/** Holds the wallet, saves every change to a JSON file in the app's private storage. */
class WalletViewModel(app: Application) : AndroidViewModel(app) {
    private val file = File(app.filesDir, "wallet.json")
    private val backup = File(app.filesDir, "wallet.json.bak")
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

    init {
        refreshDay()
    }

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
            if (r.skipped > 0) file.copyTo(File(file.parentFile, "wallet.partly-read-${System.currentTimeMillis()}.json"), overwrite = true)
            r.data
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

    /** Called on start and whenever the app comes back: books due recurring payments. */
    fun refreshDay() {
        refreshRates()
        today = LocalDate.now()
        // A broken entry must never stop the app from opening.
        val next = try { Ops.processCards(Ops.processRecurring(data, today), today) } catch (e: Exception) { data }
        if (next != data) set(next)
    }

    private fun set(d: WalletData) {
        data = d
        val text = WalletJson.write(d)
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
        }
    }

    /** Applies a change. With [message], shows a toast that can undo it. */
    fun update(message: String? = null, undoable: Boolean = true, change: (WalletData) -> WalletData) {
        val before = data
        val after = change(before)
        if (after == before) { if (message != null) showToast(message, null); return }
        // An older undo would also throw away this change, so it is no longer offered.
        toast?.let { if (it.undo != null) toast = it.copy(undo = null) }
        set(after)
        if (message != null) showToast(message, if (undoable) ({ set(before) }) else null)
    }

    /** Saves a small preference without a message. An open undo would throw it away again, so that offer ends. */
    fun remember(change: (WalletData) -> WalletData) {
        val after = change(data)
        if (after == data) return
        toast?.let { if (it.undo != null) toast = it.copy(undo = null) }
        set(after)
    }

    fun showToast(text: String, undo: (() -> Unit)? = null) {
        val t = Toast(System.nanoTime(), text, undo)
        toast = t
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(if (undo != null) 5000 else 2600)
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
            name
        } catch (e: Exception) {
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            null
        }
    }

    /** Writes a backup to a place the user picked (used where Downloads can't be written directly). */
    fun saveTo(uri: android.net.Uri): Boolean = try {
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(Backup.text(data, today).toByteArray(Charsets.UTF_8)) } != null
    } catch (e: Exception) { false }

    /** Replaces everything with a backup. Returns false if the file could not be read. */
    fun importText(text: String, fromSetup: Boolean = false): Boolean {
        if (!WalletJson.looksLikeBackup(text)) return false
        return try {
            val r = WalletJson.readReport(text, today)
            today = LocalDate.now()
            // Recurring payments and card pay days that fell due since the backup are booked now.
            val d0 = try { Ops.processCards(Ops.processRecurring(r.data, today), today) } catch (e: Exception) { r.data }
            // Restoring from the first-start screen always leads into the app, never back to setup.
            val d = if (fromSetup) d0.copy(settings = d0.settings.copy(setupDone = true)) else d0
            update(if (r.skipped > 0) app.simplewallet.ui.tr("Backup restored · %1\$s broken entries skipped", r.skipped) else app.simplewallet.ui.tr("Backup restored")) { d }
            true
        } catch (e: Exception) {
            false
        }
    }
}
