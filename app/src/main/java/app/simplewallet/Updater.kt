package app.simplewallet

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Where the "Check for updates" row in Settings › About stands. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val version: String, val url: String, val size: Long) : UpdateState
    data class Downloading(val version: String, val done: Long, val total: Long) : UpdateState
    data class Ready(val version: String, val file: File) : UpdateState
    /** Android needs "Install unknown apps" allowed for SimpleWallet first. */
    data class NeedsPermission(val version: String, val file: File) : UpdateState
    /** Handed to Android; the app closes and comes back as the new version. */
    data class Installing(val version: String) : UpdateState
    data class Failed(val download: Boolean) : UpdateState
}

/**
 * Asks GitHub for the newest release ("latest") only when you tap Check, downloads the APK into the
 * app's cache and hands it to Android's installer. Nothing about your money is sent.
 */
class Updater(private val app: Context, private val scope: CoroutineScope) {
    var state: UpdateState by mutableStateOf(UpdateState.Idle)
        private set
    private var job: Job? = null
    /** Set by Cancel; the running download checks it and stops (its file is deleted). */
    @Volatile private var stop = false

    val installed: String get() = try { app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }

    fun check() {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        state = UpdateState.Checking
        job = scope.launch {
            val found = withContext(Dispatchers.IO) { latest() }
            state = when {
                found == null -> UpdateState.Failed(download = false)
                newer(found.first, installed) -> UpdateState.Available(found.first, found.second, found.third)
                else -> UpdateState.UpToDate
            }
        }
    }

    fun download(onReady: () -> Unit) {
        val a = state as? UpdateState.Available ?: return
        lastUrl = a.url
        state = UpdateState.Downloading(a.version, 0, a.size)
        stop = false
        job = scope.launch {
            val f = withContext(Dispatchers.IO) { fetch(a) }
            if (!isActive || stop) return@launch
            if (f == null) state = UpdateState.Failed(download = true)
            else { state = UpdateState.Ready(a.version, f); onReady() }
        }
    }

    /** Stops a download for real and goes back to "Update available" (the version is already known). */
    fun cancel() {
        val d = state as? UpdateState.Downloading
        stop = true
        job?.cancel()
        val url = lastUrl
        state = if (d != null && url != null) UpdateState.Available(d.version, url, d.total) else UpdateState.Idle
    }
    private var lastUrl: String? = null

    /**
     * Installs the update straight from the app (PackageInstaller session) and tells Android no tap is
     * needed. On Android 12+ that updates silently; Android may still ask once (older Android, some phone
     * makers), and then [UpdateReceiver] shows its box. First asks for "Install unknown apps" if not allowed.
     */
    fun install(ctx: Context) {
        val (version, file) = when (val s = state) {
            is UpdateState.Ready -> s.version to s.file
            is UpdateState.NeedsPermission -> s.version to s.file
            else -> return
        }
        if (!file.exists()) { state = UpdateState.Idle; check(); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.NeedsPermission(version, file)
            ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)))
            return
        }
        state = UpdateState.Installing(version)
        current = this
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { commit(file) }.isSuccess }
            if (!ok) state = UpdateState.Ready(version, file)
        }
    }

    private fun commit(file: File) {
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(app.packageName)
        params.setSize(file.length())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("update.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val status = PendingIntent.getBroadcast(app, id,
                    Intent(app, UpdateReceiver::class.java).setAction(app.packageName + ".UPDATE_STATUS"), flags)
                session.commit(status.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** Called by [UpdateReceiver] when Android didn't install (cancelled or failed): back to "Install". */
    internal fun installFailed() {
        val s = state as? UpdateState.Installing ?: return
        val f = File(File(app.cacheDir, "updates"), "SimpleWallet-${s.version}.apk")
        state = if (f.exists()) UpdateState.Ready(s.version, f) else UpdateState.Failed(download = true)
    }

    /** Newest release: version, APK link and size. Null when offline or GitHub doesn't answer. */
    private fun latest(): Triple<String, String, Long>? = try {
        val c = URL(RELEASE_API).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 10000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "SimpleWallet")
        try {
            if (c.responseCode != 200) null
            else {
                val assets = org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("assets")
                (0 until assets.length()).map { assets.getJSONObject(it) }
                    .mapNotNull { a -> APK.find(a.optString("name"))?.let { m -> Triple(m.groupValues[1], a.optString("browser_download_url"), a.optLong("size")) } }
                    .filter { it.second.startsWith("https://") }
                    .maxWithOrNull { x, y -> if (newer(x.first, y.first)) 1 else if (newer(y.first, x.first)) -1 else 0 }
            }
        } finally { c.disconnect() }
    } catch (e: Exception) { null }

    private fun fetch(a: UpdateState.Available): File? {
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "SimpleWallet-${a.version}.apk")
        return try {
            var url = URL(a.url)
            var c: HttpURLConnection
            var hops = 0
            // GitHub sends the file from another host; follow the redirect (https only).
            while (true) {
                c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 30000; c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "SimpleWallet")
                val code = c.responseCode
                if (code in 300..399 && hops++ < 5) {
                    val next = URL(url, c.getHeaderField("Location") ?: return null.also { c.disconnect() })
                    c.disconnect()
                    if (next.protocol != "https") return null
                    url = next; continue
                }
                if (code != 200) { c.disconnect(); return null }
                break
            }
            val total = c.contentLengthLong.takeIf { it > 0 } ?: a.size
            try {
                c.inputStream.use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var shown = 0L
                        while (true) {
                            if (stop) { out.delete(); return null }
                            val n = input.read(buf); if (n < 0) break
                            o.write(buf, 0, n); done += n
                            if (done - shown > 128 * 1024 && !stop) { shown = done; state = UpdateState.Downloading(a.version, done, total) }
                        }
                    }
                }
            } finally { c.disconnect() }
            if (a.size > 0 && out.length() != a.size) { out.delete(); null } else out
        } catch (e: Exception) { out.delete(); null }
    }

    companion object {
        /** The updater that started the running install, so [UpdateReceiver] can report back. */
        @Volatile internal var current: Updater? = null
        private const val RELEASE_API = "https://api.github.com/repos/patschgoo/SimpleWalletCalculator/releases/tags/latest"
        private val APK = Regex("""^SimpleWallet-(\d+(?:\.\d+)*)\.apk$""")

        /** True when version [a] is higher than [b], e.g. 1.0.110 > 1.0.109. */
        fun newer(a: String, b: String): Boolean {
            val x = a.split('.').map { it.toIntOrNull() ?: 0 }
            val y = b.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(x.size, y.size)) {
                val d = (x.getOrNull(i) ?: 0) - (y.getOrNull(i) ?: 0)
                if (d != 0) return d > 0
            }
            return false
        }
    }
}

/** Android's answer to an update install. Shows Android's confirm box if it still wants a tap. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else intent.getParcelableExtra(Intent.EXTRA_INTENT))
                if (confirm == null) { Updater.current?.installFailed(); return }
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { context.startActivity(confirm) } catch (e: Exception) { Updater.current?.installFailed() }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // The app is replaced and restarted by Android.
            else -> Updater.current?.installFailed()
        }
    }
}
