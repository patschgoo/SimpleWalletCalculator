package app.simplewallet

import android.content.Context
import android.content.Intent

/**
 * A random secret of this install, put into the app's own notification and widget intents (audit SEC-005, ARC-012).
 * MainActivity is exported, so another app could send "Mark paid" or "Looks right" extras; without the secret
 * those actions are ignored.
 */
object IntentToken {
    const val EXTRA = "tok"

    fun get(ctx: Context): String {
        val p = ctx.getSharedPreferences("intentTok", Context.MODE_PRIVATE)
        p.getString("t", null)?.let { return it }
        val t = java.util.UUID.randomUUID().toString()
        p.edit().putString("t", t).apply()
        return t
    }

    /** The intent came from this app's own notification or widget, and not from the recent-apps list. */
    fun ok(ctx: Context, i: Intent?): Boolean =
        i != null && (i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0 && i.getStringExtra(EXTRA) == get(ctx)
}
