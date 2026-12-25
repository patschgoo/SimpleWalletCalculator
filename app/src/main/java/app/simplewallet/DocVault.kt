package app.simplewallet

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** One saved document. Only these words are kept in the clear (in the app's own folder); the photos are encrypted. */
data class SavedDoc(val id: String, val name: String, val kind: String, val expiry: String, val hasBack: Boolean)

/**
 * Money tab › Documents (13 Dec picks 1A, 4A): passport, licence and ID card photos, kept only on this phone.
 *
 * - Each photo is encrypted with AES-256-GCM. The key is made inside Android Keystore (the phone's security chip
 *   where there is one), can't be copied out, and only works for a few seconds after your fingerprint, face or
 *   phone PIN, so every open and every save asks for it.
 * - Files live in noBackupFilesDir: never in Google's backup, device transfer, wallet.json or the app's own backups.
 * - Losing or resetting the phone, removing its screen lock, or uninstalling the app makes them unreadable for good.
 */
object DocVault {
    private const val ALIAS = "simplewallet.documents.v1"
    private const val AUTH_SECONDS = 10
    private const val MAX_SIDE = 2400

    private fun dir(ctx: Context) = File(ctx.noBackupFilesDir, "documents").apply { mkdirs() }
    private fun index(ctx: Context) = File(dir(ctx), "index.json")
    private fun photo(ctx: Context, id: String, back: Boolean) = File(dir(ctx), "$id-${if (back) "back" else "front"}.bin")

    /** A screen lock (PIN, pattern or password) is needed before Android makes a key that asks for it. */
    fun phoneHasLock(ctx: Context): Boolean = ctx.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun list(ctx: Context): List<SavedDoc> = try {
        val a = JSONArray(index(ctx).takeIf { it.exists() }?.readText() ?: "[]")
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            SavedDoc(o.getString("id"), o.getString("name"), o.optString("kind", "other"), o.optString("expiry", ""), o.optBoolean("back", false))
        }
    } catch (e: Exception) { emptyList() }

    private fun writeIndex(ctx: Context, docs: List<SavedDoc>) {
        val a = JSONArray()
        docs.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind).put("expiry", it.expiry).put("back", it.hasBack)) }
        atomic(index(ctx), a.toString().toByteArray())
    }

    private fun atomic(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.outputStream().use { it.write(bytes); it.fd.sync() }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            // A new fingerprint doesn't wipe your documents; the phone PIN still guards adding one.
            .setInvalidatedByBiometricEnrollment(false)
            .apply {
                if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(AUTH_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
                else @Suppress("DEPRECATION") setUserAuthenticationValidityDurationSeconds(AUTH_SECONDS)
                if (Build.VERSION.SDK_INT >= 28) setUnlockedDeviceRequired(true)
            }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run { init(spec); generateKey() }
    }

    /** Makes the key now (no fingerprint needed for that), so the first prompt can unlock it. False without a screen lock. */
    fun ready(ctx: Context): Boolean = phoneHasLock(ctx) && try { key(); true } catch (e: Exception) { false }

    private fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return c.iv.size.toByte().let { byteArrayOf(it) } + c.iv + c.doFinal(plain)
    }

    private fun open(sealed: ByteArray): ByteArray {
        val n = sealed[0].toInt()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 1, n)) }
        return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
    }

    /** Encrypts and saves a new document. Call right after [unlock] succeeded. */
    fun add(ctx: Context, name: String, kind: String, expiry: String, front: ByteArray, back: ByteArray?): SavedDoc {
        val id = "d" + System.currentTimeMillis()
        atomic(photo(ctx, id, false), seal(front))
        if (back != null) atomic(photo(ctx, id, true), seal(back))
        val doc = SavedDoc(id, name, kind, expiry, back != null)
        writeIndex(ctx, list(ctx) + doc)
        return doc
    }

    /**
     * Changes a saved document (25 Dec pick 121 A). [photos] = front and back were changed too: they are encrypted
     * again, so call it right after [unlock] then; name, kind and expiry alone need no key.
     */
    fun update(ctx: Context, id: String, name: String, kind: String, expiry: String, photos: Pair<ByteArray, ByteArray?>?) {
        val docs = list(ctx)
        val old = docs.firstOrNull { it.id == id } ?: return
        if (photos != null) {
            // Both are locked first, so a failure in between never leaves half a document.
            val front = seal(photos.first); val back = photos.second?.let { seal(it) }
            atomic(photo(ctx, id, false), front)
            if (back != null) atomic(photo(ctx, id, true), back)
        }
        val hasBack = if (photos != null) photos.second != null else old.hasBack
        writeIndex(ctx, docs.map { if (it.id == id) SavedDoc(id, name, kind, expiry, hasBack) else it })
        if (!hasBack) photo(ctx, id, true).delete()
    }

    /** The photos of [doc] as JPEG bytes, decrypted in memory only. Call right after [unlock] succeeded. */
    fun read(ctx: Context, doc: SavedDoc): Pair<ByteArray, ByteArray?> {
        fun one(back: Boolean): ByteArray? = photo(ctx, doc.id, back).takeIf { it.exists() }?.readBytes()?.let { open(it) }
        val front = one(false) ?: error("missing")
        return front to (if (doc.hasBack) one(true) else null)
    }

    fun picture(b: ByteArray): Bitmap = BitmapFactory.decodeByteArray(b, 0, b.size)

    fun delete(ctx: Context, id: String) {
        photo(ctx, id, false).delete(); photo(ctx, id, true).delete()
        writeIndex(ctx, list(ctx).filter { it.id != id })
    }

    /**
     * Android's own fingerprint / face / PIN box. Android 11+: a strong fingerprint or face, or the phone PIN.
     * Older phones also offer face unlock that can't open the key; then [onFail] says to use the fingerprint or PIN.
     */
    fun unlock(act: FragmentActivity, title: String, onOk: () -> Unit, onFail: (String) -> Unit) {
        val prompt = BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                if (code != BiometricPrompt.ERROR_USER_CANCELED && code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_CANCELED) onFail(msg.toString())
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(app.simplewallet.ui.tr("Use your fingerprint, face or phone PIN"))
            .setAllowedAuthenticators(if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
        try { prompt.authenticate(info) } catch (e: Exception) { onFail(e.message ?: "") }
    }

    /** A picked or photographed picture, turned upright, at most [MAX_SIDE] px, as JPEG bytes (kept in memory only). */
    fun load(ctx: Context, uri: Uri): ByteArray? = try {
        val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
                val s = info.size
                val f = maxOf(s.width, s.height).toFloat() / MAX_SIDE
                if (f > 1f) dec.setTargetSize((s.width / f).toInt(), (s.height / f).toInt())
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var sample = 1
            while (maxOf(o.outWidth, o.outHeight) / sample > MAX_SIDE) sample *= 2
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }
        bmp?.let { b -> ByteArrayOutputStream().use { out -> b.compress(Bitmap.CompressFormat.JPEG, 90, out); out.toByteArray() } }
    } catch (e: Exception) { null }

    /** Where the camera app writes a new photo; read right away and deleted (cache, never in the Gallery). */
    fun cameraFile(ctx: Context): File = File(File(ctx.cacheDir, "doccam").apply { mkdirs() }, "shot.jpg")

    /** Removes a camera photo left behind (e.g. the app was closed while the camera was open). */
    fun cleanCamera(ctx: Context) { File(ctx.cacheDir, "doccam").listFiles()?.forEach { it.delete() } }
}
