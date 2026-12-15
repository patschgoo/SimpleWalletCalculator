package app.simplewallet.core

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Backup files locked with a password (Settings › Backup & about › Lock backups with a password).
 *
 * The wallet text is sealed with a random 256-bit file key (AES-256-GCM). That file key is stored in the file
 * twice: once locked with a key made from your password and once with a key made from your recovery key
 * (PBKDF2-HMAC-SHA256, [ITERATIONS] rounds, own salt each). Either one opens the file; a changed file doesn't open.
 *
 * The app keeps the file key itself (in Android's Keystore) plus the [Header], so a weekly backup can be locked
 * without asking for the password and without the slow key making each time. A locked file is still a small JSON
 * text, so file pickers and mail treat it like the plain backups.
 */
object BackupLock {
    const val MARK = "simplewallet-locked"
    const val ITERATIONS = 600_000
    /** Letters and digits that can't be mixed up when written by hand (no 0/O, 1/I/L). */
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private val rnd = SecureRandom()
    private val b64e = Base64.getEncoder()
    private val b64d = Base64.getDecoder()

    /** What every locked file carries to unlock its file key: salts, rounds and the two locked copies of the key. */
    data class Header(val iterations: Int, val pwSalt: ByteArray, val pwWrap: ByteArray, val rkSalt: ByteArray, val rkWrap: ByteArray) {
        fun toJson(): String = JSONObject()
            .put("iter", iterations).put("pwSalt", b64e.encodeToString(pwSalt)).put("pwKey", b64e.encodeToString(pwWrap))
            .put("rkSalt", b64e.encodeToString(rkSalt)).put("rkKey", b64e.encodeToString(rkWrap)).toString()

        companion object {
            fun fromJson(s: String): Header? = try { from(JSONObject(s)) } catch (e: Exception) { null }
            // A damaged or made-up header can't crash the app or run for hours (audit SEC-010).
            internal fun from(o: JSONObject): Header = Header(
                o.getInt("iter").also { require(it in 1_000..10_000_000) }, b64d.decode(o.getString("pwSalt")), b64d.decode(o.getString("pwKey")),
                b64d.decode(o.getString("rkSalt")), b64d.decode(o.getString("rkKey"))
            )
        }
    }

    /** A new lock: the header to keep, the file key to keep safely, and the recovery key to show once. */
    class Setup(val header: Header, val fileKey: ByteArray, val recoveryKey: String)

    /** A new recovery key: 16 easy letters and digits, shown as K7QD-M2XP-9WRT-4HNB. */
    fun newRecoveryKey(): String = (1..16).map { ALPHABET[rnd.nextInt(ALPHABET.length)] }.joinToString("").chunked(4).joinToString("-")

    /** A typed recovery key without spaces and dashes, upper case; null when it can't be one. */
    fun normRecovery(s: String): String? {
        val k = s.uppercase().filter { it.isLetterOrDigit() }
        return k.takeIf { it.length == 16 && it.all { c -> c in ALPHABET } }
    }

    /** Is [password] long enough? */
    fun goodPassword(password: String): Boolean = password.length >= 8

    fun create(password: String, recoveryKey: String = newRecoveryKey(), iterations: Int = ITERATIONS): Setup {
        val fileKey = bytes(32)
        val pwSalt = bytes(16); val rkSalt = bytes(16)
        val rk = normRecovery(recoveryKey) ?: throw IllegalArgumentException("recovery key")
        val h = Header(iterations, pwSalt, seal(fileKey, derive(password, pwSalt, iterations)), rkSalt, seal(fileKey, derive(rk, rkSalt, iterations)))
        return Setup(h, fileKey, recoveryKey)
    }

    /** The same lock with a new password (the recovery key and old files' recovery stay as they are). */
    fun changePassword(h: Header, fileKey: ByteArray, password: String): Header {
        val salt = bytes(16)
        return h.copy(pwSalt = salt, pwWrap = seal(fileKey, derive(password, salt, h.iterations)))
    }

    /** A locked backup file of [plain] (the wallet JSON). [made] = when, as ISO date-time text. */
    fun lock(plain: String, h: Header, fileKey: ByteArray, made: String): String = JSONObject()
        .put("format", MARK).put("v", 1).put("made", made).put("lock", JSONObject(h.toJson()))
        .put("data", b64e.encodeToString(seal(plain.toByteArray(Charsets.UTF_8), fileKey))).toString()

    fun isLocked(text: String): Boolean = text.length < 40_000_000 && text.trimStart().startsWith("{") &&
        try { JSONObject(text).optString("format") == MARK } catch (e: Exception) { false }

    /** When the locked file was made (ISO date-time), or null. */
    fun made(text: String): String? = try { JSONObject(text).optString("made").takeIf { it.isNotBlank() } } catch (e: Exception) { null }

    /**
     * Opens a locked file with a password or the recovery key. Returns the wallet text, or null when neither fits.
     * Slow on purpose (the key making): call off the main thread.
     */
    fun open(text: String, secret: String): String? {
        val o = try { JSONObject(text) } catch (e: Exception) { return null }
        val h = try { Header.from(o.getJSONObject("lock")) } catch (e: Exception) { return null }
        val data = try { b64d.decode(o.getString("data")) } catch (e: Exception) { return null }
        val tries = buildList {
            val rk = normRecovery(secret)
            // A recovery key is tried first when it looks like one; a password could look like one too, so both are tried.
            if (rk != null) add(derive(rk, h.rkSalt, h.iterations) to h.rkWrap)
            add(derive(secret, h.pwSalt, h.iterations) to h.pwWrap)
        }
        for ((k, wrap) in tries) {
            val fileKey = unseal(wrap, k) ?: continue
            return unseal(data, fileKey)?.toString(Charsets.UTF_8)
        }
        return null
    }

    private fun bytes(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    private fun derive(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }

    /** AES-256-GCM: a fresh 12-byte IV, then the sealed bytes with their tag. */
    private fun seal(plain: ByteArray, key: ByteArray): ByteArray {
        val iv = bytes(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return iv + c.doFinal(plain)
    }

    private fun unseal(box: ByteArray, key: ByteArray): ByteArray? = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, box, 0, 12))
        c.doFinal(box, 12, box.size - 12)
    } catch (e: Exception) { null }
}

/** What a backup file holds, shown before it replaces what's in the app. */
object BackupPreview {
    data class Info(val accounts: Int, val netCents: Cents, val entries: Int, val goals: Int)

    fun of(d: WalletData, today: java.time.LocalDate): Info = Info(
        d.accounts.count { !it.archived },
        try { Ledger(d, today).totalOn(today) } catch (e: Exception) { 0L },
        d.txs.size,
        d.goals.size
    )
}
