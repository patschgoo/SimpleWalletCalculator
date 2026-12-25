package app.simplewallet

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.simplewallet.core.Backup
import app.simplewallet.core.BackupLock
import app.simplewallet.core.WalletData
import java.security.KeyStore
import java.time.LocalDate
import java.time.LocalDateTime
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * "Lock backups with a password" (13 Dec picks 7A, 8B). When on, every backup file the app writes (Back up, Save
 * elsewhere, Send, the weekly one) is a locked file (core [BackupLock]). Safety copies inside the app stay plain.
 *
 * Kept in the app's own preferences, never in wallet.json: the lock's header and the file key, itself encrypted
 * with a key in Android Keystore (no fingerprint needed, so the weekly backup works in the background). The
 * password and the recovery key are never stored. Documents are never in any backup.
 */
object BackupLockStore {
    private const val PREFS = "backuplock"
    private const val ALIAS = "simplewallet.backuplock.v1"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isOn(ctx: Context): Boolean = prefs(ctx).let { it.getString("header", null) != null && it.getString("key", null) != null }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private fun b64(b: ByteArray) = android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP)
    private fun unb64(s: String) = android.util.Base64.decode(s, android.util.Base64.NO_WRAP)

    private fun saveFileKey(ctx: Context, fileKey: ByteArray, header: BackupLock.Header) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val box = c.iv + c.doFinal(fileKey)
        prefs(ctx).edit().putString("header", header.toJson()).putString("key", b64(box)).commit()
    }

    private fun fileKey(ctx: Context): ByteArray {
        val box = unb64(prefs(ctx).getString("key", null) ?: throw IllegalStateException("no key"))
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, box, 0, 12))
        return c.doFinal(box, 12, box.size - 12)
    }

    private fun header(ctx: Context): BackupLock.Header =
        BackupLock.Header.fromJson(prefs(ctx).getString("header", null) ?: throw IllegalStateException("no header")) ?: throw IllegalStateException("bad header")

    /** Turns the lock on with [password] and [recoveryKey]. Slow (key making): call off the main thread. */
    fun turnOn(ctx: Context, password: String, recoveryKey: String): Boolean = try {
        val s = BackupLock.create(password, recoveryKey)
        saveFileKey(ctx, s.fileKey, s.header)
        isOn(ctx)
    } catch (e: Exception) { false }

    /** A new password for new backup files. Slow: call off the main thread. */
    fun changePassword(ctx: Context, password: String): Boolean = try {
        val key = fileKey(ctx)
        saveFileKey(ctx, key, BackupLock.changePassword(header(ctx), key, password))
        true
    } catch (e: Exception) { false }

    fun turnOff(ctx: Context) { prefs(ctx).edit().remove("header").remove("key").commit() }

    /**
     * The text of a backup file as the app writes it to Downloads, a folder or a share: locked when the lock is on.
     * Throws when the lock is on but can't be used, so a file is never quietly written unlocked.
     */
    fun backupText(ctx: Context, d: WalletData, today: LocalDate): String {
        // A new phone can then say that the lock is off there.
        @Suppress("NAME_SHADOWING") val d = d.copy(settings = d.settings.copy(lockWas = ctx.getSharedPreferences("lock", Context.MODE_PRIVATE).getBoolean("on", false), phoneHad = PhoneMark.has(ctx, d)))
        val base = Backup.text(d, today)
        val plain = if (d.settings.backupReceipts) Receipts.addToBackup(ctx, base) else base
        if (!isOn(ctx)) return plain
        return BackupLock.lock(plain, header(ctx), fileKey(ctx), LocalDateTime.now().withNano(0).toString())
    }

    /** "simplewallet-backup-2026-12-13" → with "-locked" when the lock is on. */
    fun fileName(ctx: Context, base: String): String = if (isOn(ctx)) "$base-locked.json" else "$base.json"
}
