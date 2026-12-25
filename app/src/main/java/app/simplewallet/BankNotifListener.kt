package app.simplewallet

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import app.simplewallet.core.BankNotif
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * Reads the notifications of banking and wallet apps (14 Dec pick 11A, off by default). A payment in one becomes a
 * waiting item on Home (bank-notifs.json); nothing is booked until you tap Add. Other apps' notes are ignored.
 */
class BankNotifListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        val extra = BankNotifs.extra(this)[n.packageName]
        if (BankNotif.known(n.packageName) == null && extra == null) return
        if (!BankNotifs.on(this) || n.packageName in BankNotifs.off(this)) return
        val ex = n.notification?.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val day = Instant.ofEpochMilli(n.postTime).atZone(ZoneId.systemDefault()).toLocalDate()
        val main = BankNotifs.main(this)
        val p = BankNotif.parse(n.packageName, title, text, day, extra, main) ?: return
        // Two equal payments on one day are two notifications: both stay (audit LOGIC-118).
        BankNotifs.add(this, p.copy(key = p.key + "|" + n.key.hashCode()))
    }
}

/** The waiting list on disk and the on/off switch the listener reads. */
object BankNotifs {
    private val lock = Any()
    private fun file(ctx: Context) = File(ctx.filesDir, "bank-notifs.json")

    /** The account payments from one bank app go into (audit 4 pick 11A); null until the first Add asked. */
    fun accountFor(ctx: Context, app: String): String? = ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).getString("acct:$app", null)
    fun setAccountFor(ctx: Context, app: String, accountId: String) {
        ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).edit().putString("acct:$app", accountId).apply()
    }

    /** Known banking apps the user switched off (their notifications are not read). */
    fun off(ctx: Context): Set<String> = ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).getStringSet("off", null)?.toSet() ?: emptySet()
    fun setOff(ctx: Context, apps: Set<String>) { ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).edit().putStringSet("off", apps).apply() }

    /** Apps the user added (15 Dec pick 8A): package → name. Kept on the phone, like the switch. */
    fun extra(ctx: Context): Map<String, String> =
        ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).getString("extra", null).orEmpty().split('\n')
            .mapNotNull { l -> l.split('\t').takeIf { it.size == 2 && it[0].isNotBlank() }?.let { it[0] to it[1] } }.toMap()
    fun setExtra(ctx: Context, apps: Map<String, String>) {
        ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).edit()
            .putString("extra", apps.entries.joinToString("\n") { it.key + "\t" + it.value.replace('\t', ' ').replace('\n', ' ') }).apply()
    }

    /** The main currency, so a notification in it isn't marked as foreign (saved by the app; euro until then). */
    fun main(ctx: Context): String = ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).getString("main", null) ?: "EUR"
    fun setMain(ctx: Context, code: String) {
        val p = ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE)
        if (p.getString("main", null) != code) p.edit().putString("main", code).apply()
    }

    fun on(ctx: Context): Boolean = ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).getBoolean("on", false)
    fun setOn(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences("banknotifs", Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        if (!on) save(ctx, emptyList())
    }

    /** Android's "Notification access" for this app is granted. */
    fun allowed(ctx: Context): Boolean = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun openAccessSettings(ctx: Context) {
        val i = if (android.os.Build.VERSION.SDK_INT >= 30)
            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, BankNotifListener::class.java).flattenToString())
        else android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
        try { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: Exception) { try { ctx.startActivity(android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Exception) { } }
    }

    fun load(ctx: Context): List<BankNotif.Pending> = synchronized(lock) {
        val f = file(ctx)
        if (!f.exists()) emptyList() else BankNotif.read(runCatching { f.readText() }.getOrNull())
    }

    fun save(ctx: Context, list: List<BankNotif.Pending>) = synchronized(lock) {
        runCatching { file(ctx).writeText(BankNotif.write(list)) }
    }

    fun add(ctx: Context, p: BankNotif.Pending) = synchronized(lock) { save(ctx, BankNotif.add(load(ctx), p)) }

    fun remove(ctx: Context, key: String) = synchronized(lock) { save(ctx, load(ctx).filter { it.key != key }) }
}
