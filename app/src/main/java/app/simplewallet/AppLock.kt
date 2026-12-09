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
    /** Reminders show their amount on the lock screen too (off: "Tomorrow: Rent", amount after unlocking). */
    var notifyAmounts by mutableStateOf(prefs.getBoolean("notifyAmounts", false))
        private set
    /** "Mark paid" on a reminder works without unlocking the app first. */
    var payUnlocked by mutableStateOf(prefs.getBoolean("payUnlocked", false))
        private set
    /** Runs once the app is unlocked (e.g. a "Mark paid" that waited for it). */
    var onUnlock: (() -> Unit)? = null
    var locked by mutableStateOf(on)
        private set

    private var leftAt = 0L
    /** Wrong PINs in a row; kept across restarts, so closing the app doesn't reset the wait. */
    private var wrong = prefs.getInt("wrong", 0)
    /** After 5 wrong PINs: no tries until this time (elapsed ms). Saved as clock time, so it survives a restart. */
    var waitUntil by mutableStateOf(
        (prefs.getLong("waitWall", 0L) - System.currentTimeMillis()).takeIf { it > 0 }?.let { SystemClock.elapsedRealtime() + it } ?: 0L
    )
        private set
    /** How long the current wait is, in seconds. */
    val waitSeconds: Int get() = waitFor(prefs.getInt("rounds", 1))

    private fun waitFor(round: Int): Int = when { round <= 1 -> 30; round == 2 -> 60; round == 3 -> 300; else -> 900 }

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("salt", b64(salt)).putString("hash", b64(hash(pin, salt))).putBoolean("on", true).apply()
        on = true
    }

    fun turnOff() { prefs.edit().putBoolean("on", false).remove("hash").remove("salt").remove("wrong").remove("rounds").remove("waitWall").apply(); on = false; locked = false; waitUntil = 0L; wrong = 0 }

    /** Checks [pin] without changing whether the app is locked (for Settings changes). */
    fun checkPin(pin: String): Boolean { val was = locked; val ok = tryPin(pin); if (ok) locked = was; return ok }
    fun changeBio(v: Boolean) { prefs.edit().putBoolean("bio", v).apply(); useBio = v }
    fun changeAfter(v: Int) { prefs.edit().putInt("after", v).apply(); afterSec = v }
    fun changeNotifyAmounts(v: Boolean) { prefs.edit().putBoolean("notifyAmounts", v).apply(); notifyAmounts = v }
    fun changePayUnlocked(v: Boolean) { prefs.edit().putBoolean("payUnlocked", v).apply(); payUnlocked = v }
    fun changeHideRecents(v: Boolean) { prefs.edit().putBoolean("secure", v).apply(); hideRecents = v }

    /** True when [pin] is right; unlocks. */
    fun tryPin(pin: String): Boolean {
        if (SystemClock.elapsedRealtime() < waitUntil) return false
        val salt = prefs.getString("salt", null)?.let { unb64(it) } ?: return false
        val want = prefs.getString("hash", null)?.let { unb64(it) } ?: return false
        val ok = MessageDigest.isEqual(hash(pin, salt), want)
        if (ok) {
            wrong = 0; prefs.edit().putInt("wrong", 0).putInt("rounds", 0).remove("waitWall").apply(); unlock()
        } else if (++wrong >= 5) {
            // Every round of 5 wrong tries waits longer: 30 s, 1 min, 5 min, then 15 min.
            wrong = 0
            val round = prefs.getInt("rounds", 0) + 1
            val ms = waitFor(round) * 1000L
            waitUntil = SystemClock.elapsedRealtime() + ms
            prefs.edit().putInt("wrong", 0).putInt("rounds", round).putLong("waitWall", System.currentTimeMillis() + ms).apply()
        } else prefs.edit().putInt("wrong", wrong).apply()
        return ok
    }

    fun unlock() { locked = false; leftAt = 0; onUnlock?.invoke() }

    /** Set just before the app itself opens a file picker, share sheet or permission box. */
    private var ownScreen = false
    private var graceSec = 0

    /** The app opens one of Android's own screens (file picker, share, installer…): don't lock on the way back. */
    fun openingOwnScreen() { ownScreen = true }

    /** That screen closed without the app leaving (e.g. a permission box): the next real leave locks as usual. */
    fun ownScreenClosed() { ownScreen = false }

    /** The app went to the background. */
    fun left() {
        if (locked) return
        leftAt = SystemClock.elapsedRealtime()
        // Up to 10 minutes in a picker the app opened itself; longer than that locks as usual.
        graceSec = if (ownScreen) maxOf(afterSec, 600) else afterSec
        ownScreen = false
    }

    /** The app came back: lock again when it was away long enough. */
    fun cameBack() {
        if (on && !locked && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt >= graceSec * 1000L) locked = true
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)).encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
