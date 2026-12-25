package app.simplewallet

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import app.simplewallet.core.AutoBackup
import app.simplewallet.core.Backup
import app.simplewallet.core.WalletData
import app.simplewallet.core.WalletJson
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * "Back up by itself" (Settings › Backup & about): once a week a backup file goes into a folder the user picked
 * (Android's folder picker; a Nextcloud or Drive folder takes it off the phone). Runs when the app opens and from
 * the daily check in the morning (Reminders.kt). How it went is kept in small app preferences, never in the
 * wallet file, so the morning check never writes the wallet.
 */
object AutoBackupFolder {
    private const val PREFS = "autobackup"

    /** The last good backup, the last try (good or not) and, if the last try failed, when. */
    data class Status(val lastOk: LocalDateTime?, val lastTry: LocalDateTime?, val failedAt: LocalDateTime?, /** The first of the failures in a row, and why. */ val failedSince: LocalDateTime? = null, val why: Why? = null,
        /** "Later" on Home's card: quiet until then. */ val quietUntil: LocalDate? = null) {
        val failed: Boolean get() = failedAt != null
    }

    /** The folder is gone or not allowed any more, the password lock can't be used, or the file couldn't be written. */
    enum class Why { FOLDER, LOCK, WRITE }

    private fun time(s: String?): LocalDateTime? = s?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

    fun status(ctx: Context): Status {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Status(time(p.getString("ok", null)), time(p.getString("try", null)), time(p.getString("fail", null)),
            time(p.getString("failSince", null)), p.getString("why", null)?.let { w -> Why.entries.firstOrNull { it.name == w } }, p.getString("quiet", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() })
    }

    private fun note(ctx: Context, why: Why?, at: LocalDateTime) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val e = p.edit().putString("try", at.toString())
        if (why == null) e.putString("ok", at.toString()).remove("fail").remove("failSince").remove("why").remove("quiet")
        else {
            e.putString("fail", at.toString()).putString("why", why.name)
            if (p.getString("failSince", null) == null) e.putString("failSince", at.toString())
        }
        e.apply()
    }

    /** A folder was picked again: an old failure no longer counts. */
    fun clearFailure(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("fail").remove("try").remove("failSince").remove("why").remove("quiet").apply()

    fun later(ctx: Context, until: LocalDate) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("quiet", until.toString()).apply()

    /** Keeps the right to write into the picked folder after a restart. False when Android didn't allow it. */
    fun keep(ctx: Context, tree: Uri): Boolean = try {
        ctx.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        true
    } catch (e: Exception) { false }

    /** Gives up the right to an earlier folder (after another one was picked). */
    fun release(ctx: Context, uri: String?) {
        val u = uri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return
        try { ctx.contentResolver.releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (e: Exception) { }
    }

    /** Whether the app may still write there (the folder or the app that holds it can take that right away). */
    fun canWrite(ctx: Context, uri: String?): Boolean {
        val u = uri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        return ctx.contentResolver.persistedUriPermissions.any { it.uri == u && it.isWritePermission }
    }

    /** "Nextcloud › SimpleWallet": the app that holds the folder, then the folder's name. */
    fun folderName(ctx: Context, tree: Uri): String {
        val dir = try { DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)) } catch (e: Exception) { null }
        val name = dir?.let { d ->
            try {
                ctx.contentResolver.query(d, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            } catch (e: Exception) { null }
        } ?: tree.lastPathSegment?.substringAfterLast(':') ?: ""
        val app = try {
            tree.authority?.let { a -> ctx.packageManager.resolveContentProvider(a, 0)?.loadLabel(ctx.packageManager)?.toString() }
        } catch (e: Exception) { null }
        return listOfNotNull(app?.takeIf { it.isNotBlank() }, name.takeIf { it.isNotBlank() }).joinToString(" › ")
    }

    /**
     * Writes a backup file (the same as Back up makes) into the folder, then deletes the oldest automatic ones so
     * only [AutoBackup.KEEP] stay. Notes how it went. Call off the main thread. Returns true when the file was written.
     */
    fun write(ctx: Context, d: WalletData, today: LocalDate): Boolean {
        val now = LocalDateTime.now().withNano(0)
        var why = Why.FOLDER
        val ok = try {
            // The text first: a lock that can't be used isn't the folder's fault.
            val text = try { BackupLockStore.backupText(ctx, d, today).toByteArray(Charsets.UTF_8) }
                catch (e: Exception) { why = if (BackupLockStore.isOn(ctx)) Why.LOCK else Why.WRITE; throw e }
                catch (e: OutOfMemoryError) { why = Why.WRITE; throw java.io.IOException(e) } // very many receipt photos: a failed backup, not a crash
            val tree = Uri.parse(d.settings.autoBackupUri ?: throw java.io.IOException("no folder"))
            val cr = ctx.contentResolver
            val treeId = DocumentsContract.getTreeDocumentId(tree)
            val dir = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
            val doc = DocumentsContract.createDocument(cr, dir, "application/json", AutoBackup.fileName(now)) ?: throw java.io.IOException("not created")
            val written = try {
                cr.openOutputStream(doc, "w")?.use { it.write(text) } != null
            } catch (e: Exception) { false }
            if (!written) why = Why.WRITE
            if (!written) {
                try { DocumentsContract.deleteDocument(cr, doc) } catch (e: Exception) { }
                false
            } else {
                // Only our own automatic files, and only the oldest of them.
                try {
                    val found = HashMap<String, String>()
                    cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId),
                        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                        while (c.moveToNext()) { val id = c.getString(0); val name = c.getString(1); if (id != null && name != null) found[name] = id }
                    }
                    AutoBackup.toDelete(found.keys.toList()).forEach { n ->
                        found[n]?.let { id -> try { DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, id)) } catch (e: Exception) { } }
                    }
                } catch (e: Exception) { }
                true
            }
        } catch (e: Exception) { false }
        note(ctx, if (ok) null else why, now)
        return ok
    }

    /** Is one due now, with "Back up by itself" on and a folder picked? */
    fun due(ctx: Context, d: WalletData, today: LocalDate): Boolean {
        if (!d.settings.autoBackupOn || d.settings.autoBackupUri == null || !d.settings.setupDone) return false
        val st = status(ctx)
        return AutoBackup.due(st.lastOk?.toLocalDate(), st.lastTry?.toLocalDate(), today)
    }

    /** The morning check: reads the wallet file and writes a backup when one is due. Call off the main thread. */
    fun fromFile(ctx: Context) {
        val dir = ctx.filesDir
        val text = listOf(File(dir, "wallet.json"), File(dir, "wallet.json.bak")).firstNotNullOfOrNull { f ->
            try { f.takeIf { it.exists() && it.length() > 0 }?.readText()?.takeIf { it.isNotBlank() } } catch (e: Exception) { null }
        } ?: return
        val today = LocalDate.now()
        // A file that could only partly be read is never backed up (it would push good backups out; audit ARC-004).
        val r = try { WalletJson.readReport(text, today) } catch (e: Exception) { return }
        if (r.skipped > 0) return
        val d = r.data
        if (due(ctx, d, today)) write(ctx, d, today)
    }

    /** Whether the daily morning check is needed for this (read from the file after a restart). */
    fun wantedFromFile(ctx: Context): Boolean = try {
        val f = File(ctx.filesDir, "wallet.json")
        f.exists() && org.json.JSONObject(f.readText()).optJSONObject("settings")?.optBoolean("abOn", false) == true
    } catch (e: Exception) { false }

    /**
     * Android's own backup to the Google account: true on, false off, null when the app can't tell (newer Android
     * doesn't let apps read it). The app allows it (wallet.json is in its backup rules).
     */
    fun androidBackupOn(ctx: Context): Boolean? = try {
        when (android.provider.Settings.Secure.getInt(ctx.contentResolver, "backup_enabled", -1)) { 1 -> true; 0 -> false; else -> null }
    } catch (e: Exception) { null }
}
