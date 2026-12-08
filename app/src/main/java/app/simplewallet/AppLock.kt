package app.simplewallet

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * App lock (off by default): a 4-digit PIN, fingerprint or face as the quick way in. Kept in the app's own
 * preferences, not in wallet.json, so a backup never carries your PIN to another phone.
 */
class AppLock(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("lock", Context.MODE_PRIVATE)

    var on by mutableStateOf(prefs.getBoolean("on", false) && prefs.getString("hash", null) != null)
        private set
    var useBio by mutableStateOf(prefs.getBoolean("bio", true))
        private set
    /** Seconds away before it locks again: 0, 60 or 300. */
    var afterSec by mutableStateOf(prefs.getInt("after", 60))
        private set
    var hideRecents by mutableStateOf(prefs.getBoolean("secure", true))
        private set
    var locked by mutableStateOf(on)
        private set

    private var leftAt = 0L
    private var wrong = 0
    /** After 5 wrong PINs: no tries until this time (elapsed ms). */
    var waitUntil by mutableStateOf(0L)
        private set

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("salt", b64(salt)).putString("hash", b64(hash(pin, salt))).putBoolean("on", true).apply()
        on = true
    }

    fun turnOff() { prefs.edit().putBoolean("on", false).remove("hash").remove("salt").apply(); on = false; locked = false }
    fun changeBio(v: Boolean) { prefs.edit().putBoolean("bio", v).apply(); useBio = v }
    fun changeAfter(v: Int) { prefs.edit().putInt("after", v).apply(); afterSec = v }
    fun changeHideRecents(v: Boolean) { prefs.edit().putBoolean("secure", v).apply(); hideRecents = v }

    /** True when [pin] is right; unlocks. */
    fun tryPin(pin: String): Boolean {
        if (SystemClock.elapsedRealtime() < waitUntil) return false
        val salt = prefs.getString("salt", null)?.let { unb64(it) } ?: return false
        val want = prefs.getString("hash", null)?.let { unb64(it) } ?: return false
        val ok = MessageDigest.isEqual(hash(pin, salt), want)
        if (ok) { wrong = 0; unlock() } else if (++wrong >= 5) { wrong = 0; waitUntil = SystemClock.elapsedRealtime() + 30_000 }
        return ok
    }

    fun unlock() { locked = false; leftAt = 0 }

    /** The app went to the background. */
    fun left() { if (!locked) leftAt = SystemClock.elapsedRealtime() }

    /** The app came back: lock again when it was away long enough. */
    fun cameBack() {
        if (on && !locked && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt >= afterSec * 1000L) locked = true
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)).encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
