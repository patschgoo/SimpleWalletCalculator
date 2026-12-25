package app.simplewallet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.simplewallet.core.Tags
import app.simplewallet.core.WalletData
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Receipt photos on entries (14 Dec pick 2A). Kept as JPEG files in the app's own storage (never in the Gallery);
 * the wallet file only names them. Backup files carry the photos of the entries they hold, so a restore brings them back.
 */
object Receipts {
    private const val MAX_SIDE = 1600

    fun dir(ctx: Context): File = File(ctx.filesDir, "receipts").apply { mkdirs() }
    fun file(ctx: Context, name: String): File? = name.takeIf { Tags.safeFile(it) }?.let { File(dir(ctx), it) }?.takeIf { it.exists() }

    /** Where the camera app writes a new receipt photo before it is shrunk and kept. */
    fun cameraFile(ctx: Context): File = File(File(ctx.cacheDir, "rcam").apply { mkdirs() }, "shot.jpg")

    /** Shrinks a picture to at most [MAX_SIDE] px and keeps it; returns its name, or null when it can't be read. */
    fun keep(ctx: Context, uri: Uri): String? = try {
        val bytes = DocVault.load(ctx, uri) ?: throw IllegalStateException()
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IllegalStateException()
        val f = maxOf(bmp.width, bmp.height).toFloat() / MAX_SIDE
        val out = if (f > 1f) Bitmap.createScaledBitmap(bmp, (bmp.width / f).toInt(), (bmp.height / f).toInt(), true) else bmp
        val name = "r" + System.currentTimeMillis() + ".jpg"
        File(dir(ctx), name).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        name
    } catch (e: Exception) { null }

    /** Photos no entry points to any more (kept a day, so Undo still finds them). */
    fun prune(ctx: Context, d: WalletData) {
        val used = (listOfNotNull(app.simplewallet.ui.EntryDraft.photo(ctx)) + d.trash.flatMap { x -> x.txs.mapNotNull { it.photo } + (x.planned.mapNotNull { it.draft } + x.owed.mapNotNull { it.draft }).mapNotNull { it.photo } } + d.txs.mapNotNull { it.photo } + d.planned.mapNotNull { it.draft?.photo } + d.owed.mapNotNull { it.draft?.photo }).toSet()
        val dayAgo = System.currentTimeMillis() - 24 * 3600_000L
        dir(ctx).listFiles()?.forEach { if (it.name !in used && it.lastModified() < dayAgo) it.delete() }
        File(ctx.cacheDir, "rcam").listFiles()?.forEach { it.delete() }
    }

    /** Adds the photos of the entries in [json] (a plain backup text) under "receipts". */
    fun addToBackup(ctx: Context, json: String): String = try {
        val o = JSONObject(json)
        val txs = o.optJSONArray("txs")
        val pics = JSONObject()
        val names = (0 until (txs?.length() ?: 0)).mapNotNull { txs?.optJSONObject(it)?.optString("photo", "") } +
            // Planned payments and expected money can have a photo already.
            listOf("planned", "owed").flatMap { k -> o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("draft")?.optString("photo", "") } } ?: emptyList() }
        for (name in names) {
            if (name.isNotEmpty() && !pics.has(name)) file(ctx, name)?.let { pics.put(name, java.util.Base64.getEncoder().encodeToString(it.readBytes())) }
        }
        if (pics.length() > 0) { o.put("receipts", pics); o.toString() } else json
    } catch (e: Exception) { json }

    /** Writes the photos a backup carries back into the app. */
    fun restoreFrom(ctx: Context, json: String) {
        try {
            val pics = JSONObject(json).optJSONObject("receipts") ?: return
            pics.keys().forEach { name ->
                if (Tags.safeFile(name)) File(dir(ctx), name).takeIf { !it.exists() }?.writeBytes(java.util.Base64.getDecoder().decode(pics.getString(name)))
            }
        } catch (_: Exception) { }
    }

    fun bitmap(ctx: Context, name: String, maxSide: Int = 1600): android.graphics.Bitmap? = file(ctx, name)?.let { f ->
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / s > maxSide) s *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }
}
