package app.simplewallet

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.simplewallet.core.BackupLock
import app.simplewallet.core.WalletJson

/**
 * Something shared into the app (25 Dec pick 23A): a bank file opens the import, a photo a new entry with the
 * receipt, a backup asks to be restored. Nothing is read or changed before the app is unlocked.
 */
object Shared {
    const val ACTION = "app.simplewallet.SHARED"

    /** The file to open next time the app is shown unlocked. */
    var pending by mutableStateOf<Uri?>(null)

    sealed interface What {
        /** Kept in the app like a receipt photo. */
        data class Photo(val name: String) : What
        data class Backup(val text: String) : What
        data class LockedBackup(val text: String) : What
        data class Bank(val text: String) : What
        data object Unreadable : What
    }

    /** From MainActivity: only what this app's own [ShareActivity] passed on. */
    fun take(ctx: Context, i: Intent?): Boolean {
        if (i?.action != ACTION) return false
        val uri = i.data
        val ok = IntentToken.ok(ctx, i)
        i.action = Intent.ACTION_MAIN; i.data = null
        if (ok && uri != null) pending = uri
        return true
    }

    /** What the file is, by its type and content (off the main thread). */
    fun read(ctx: Context, uri: Uri): What = try {
        val type = ctx.contentResolver.getType(uri) ?: ""
        val photo = if (type.startsWith("image/")) Receipts.keep(ctx, uri) else null
        if (photo != null) What.Photo(photo)
        else if (type.startsWith("image/")) What.Unreadable
        else {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (out.size() <= MAX) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                if (out.size() > MAX) null else out.toByteArray()
            }
            // Bank files are often in the old Windows letters.
            val text = bytes?.let { b -> String(b, Charsets.UTF_8).let { if ('\uFFFD' in it) String(b, charset("windows-1252")) else it } }
            when {
                text.isNullOrBlank() || '\u0000' in text -> What.Unreadable
                BackupLock.isLocked(text) -> What.LockedBackup(text)
                WalletJson.looksLikeBackup(text) -> What.Backup(text)
                else -> What.Bank(text)
            }
        }
    } catch (e: Exception) { What.Unreadable } catch (e: OutOfMemoryError) { What.Unreadable }

    private const val MAX = 200_000_000
}

/**
 * The entry in Android's Share list. It has no window: it hands the file to the app's one window, so a share never
 * opens a second copy of the app inside another app.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val uri: Uri? = if (intent?.action != Intent.ACTION_SEND) null
            else if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM)
        // Only another app's content: never a path, and never this app's own files.
        val fine = uri != null && uri.scheme == "content" && uri.authority?.startsWith(packageName) != true
        if (fine) try {
            startActivity(Intent(this, MainActivity::class.java).setAction(Shared.ACTION).setData(uri).putExtra(IntentToken.EXTRA, IntentToken.get(this))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = ClipData.newRawUri(null, uri) })
        } catch (e: Exception) { }
        finish()
    }
}
