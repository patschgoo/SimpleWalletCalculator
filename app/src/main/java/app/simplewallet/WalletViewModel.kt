package app.simplewallet

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.simplewallet.core.Ops
import app.simplewallet.core.WalletData
import app.simplewallet.core.WalletJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate

data class Toast(val id: Long, val text: String, val undo: (() -> Unit)?)

/** Holds the wallet, saves every change to a JSON file in the app's private storage. */
class WalletViewModel(app: Application) : AndroidViewModel(app) {
    private val file = File(app.filesDir, "wallet.json")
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
    private var toastJob: Job? = null

    init {
        refreshDay()
    }

    private fun load(): WalletData {
        val now = LocalDate.now()
        if (!file.exists()) return WalletData.fresh(now)
        return try {
            val r = WalletJson.readReport(file.readText(), now)
            // Some entries could not be read: keep the original file so nothing is lost for good.
            if (r.skipped > 0) file.copyTo(File(file.parentFile, "wallet.partly-read-${System.currentTimeMillis()}.json"), overwrite = true)
            r.data
        } catch (e: Exception) {
            // Never overwrite data we could not read: keep a copy next to it.
            file.copyTo(File(file.parentFile, "wallet.unreadable-${System.currentTimeMillis()}.json"), overwrite = true)
            WalletData.fresh(now)
        }
    }

    /** Called on start and whenever the app comes back: books due recurring payments. */
    fun refreshDay() {
        today = LocalDate.now()
        val next = Ops.processCards(Ops.processRecurring(data, today), today)
        if (next != data) set(next)
    }

    private fun set(d: WalletData) {
        data = d
        val text = WalletJson.write(d)
        viewModelScope.launch(io) {
            saveLock.withLock {
                val tmp = File(file.parentFile, "wallet.json.tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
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

    /** Saves a small preference without a message and without touching the undo offer. */
    fun remember(change: (WalletData) -> WalletData) {
        val after = change(data)
        if (after != data) set(after)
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
        val f = File(dir, "simplewallet-backup-$today.json")
        f.writeText(WalletJson.write(data))
        return f
    }

    /** Replaces everything with a backup. Returns false if the file could not be read. */
    fun importText(text: String): Boolean {
        if (!WalletJson.looksLikeBackup(text)) return false
        return try {
            val d = WalletJson.read(text, today)
            update("Backup restored") { d }
            true
        } catch (e: Exception) {
            false
        }
    }
}
