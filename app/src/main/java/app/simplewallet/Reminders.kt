package app.simplewallet

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.simplewallet.core.CalItem
import app.simplewallet.core.Currency
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Reminders
import app.simplewallet.core.WalletJson
import app.simplewallet.ui.Tr
import app.simplewallet.ui.tr
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Payment reminders: once a day around 9:00 the app looks at your wallet file (nothing leaves the phone)
 * and posts a note for each payment due in the chosen number of days. The same daily check makes the weekly
 * "Back up by itself" file when it is due, so it runs while either is on.
 */
object PaymentReminders {
    const val CHANNEL = "payments"
    /** Budget warnings have their own switch in Android's settings. */
    const val BUDGET_CHANNEL = "budget"
    const val ACTION_CHECK = "app.simplewallet.REMIND_CHECK"
    const val ACTION_SNOOZE = "app.simplewallet.REMIND_SNOOZE"
    const val ACTION_SHOW = "app.simplewallet.REMIND_SHOW"
    const val ACTION_OPEN = "app.simplewallet.REMIND_OPEN"
    const val ACTION_PAY = "app.simplewallet.REMIND_PAY"
    const val EXTRA_PAY_PLANNED = "payPlanned"

    private fun checkIntent(ctx: Context) =
        PendingIntent.getBroadcast(ctx, 1, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_CHECK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Starts or stops the daily check. Safe to call often. */
    fun schedule(ctx: Context, on: Boolean) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = checkIntent(ctx)
        if (!on) { am.cancel(pi); return }
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atTime(9, 0)
        if (!at.isAfter(now)) at = at.plusDays(1)
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, ms, AlarmManager.INTERVAL_DAY, pi)
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun channel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Payment reminders"), NotificationManager.IMPORTANCE_DEFAULT))
            nm.createNotificationChannel(NotificationChannel(BUDGET_CHANNEL, tr("Budget warnings"), NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    /** Reads the wallet and posts what is due; each payment is only announced once. */
    fun check(ctx: Context) {
        val dir = ctx.filesDir
        val text = listOf(File(dir, "wallet.json"), File(dir, "wallet.json.bak")).firstNotNullOfOrNull { f ->
            try { f.takeIf { it.exists() && it.length() > 0 }?.readText()?.takeIf { it.isNotBlank() } } catch (e: Exception) { null }
        } ?: return
        val today = LocalDate.now()
        val d = try { WalletJson.read(text, today) } catch (e: Exception) { return }
        if (!d.settings.remindOn) return
        app.simplewallet.ui.applyRegion(ctx, d.settings)
        Tr.lang = d.settings.language
        val due = Reminders.due(Ledger(d, today), today)
        val late = Reminders.overdue(Ledger(d, today), today)
        val contracts = app.simplewallet.core.Contracts.toRemind(d, today)
        val ending = app.simplewallet.core.Life.endingSoon(d, today)
        if (due.isEmpty() && late.isEmpty() && contracts.isEmpty() && ending.isEmpty()) return
        val prefs = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val sent = prefs.getStringSet("sent", emptySet())!!.filter { k -> k.substringBefore('|').let { runCatching { !LocalDate.parse(it).isBefore(today.minusDays(7)) }.getOrDefault(false) } }.toMutableSet()
        for (it in due) {
            val key = "${it.date}|${it.source}|${it.id}"
            if (key in sent) continue
            post(ctx, d, it, java.time.temporal.ChronoUnit.DAYS.between(today, it.date).toInt())
            sent += key
        }
        // Not marked paid yet: reminded once, and again a week later while it stays open.
        for (it in late) {
            // Once, then every 7 days after its day while it stays open (not again just because a new week began).
            val week = (today.toEpochDay() - it.date!!.toEpochDay()) / 7
            val key = "${it.date.plusWeeks(week)}|overdue|${it.id}"
            if (key in sent) continue
            show(ctx, tr("Not marked paid yet: %1\$s %2\$s", it.title, amountText(d, it.cents)).trim(), tr("Planned for %1\$s", app.simplewallet.ui.shortDate(it.date, style = app.simplewallet.ui.Dates.of(d.settings))), "overdue:${it.id}", it.id,
                if (lockOn(ctx)) tr("Not marked paid yet: %1\$s %2\$s", it.title, "").trim() else null)
            sent += key
        }
        // Contract notice (pick 9B): once, two weeks before the last day to cancel.
        for ((r, st) in contracts) {
            val key = "${st.cancelBy}|cancel|${r.id}"
            if (key in sent) continue
            show(ctx, tr("Cancel %1\$s by %2\$s?", r.name, app.simplewallet.ui.shortDate(st.cancelBy, style = app.simplewallet.ui.Dates.of(d.settings))),
                tr("Otherwise the contract runs on. Ends %1\$s.", app.simplewallet.ui.shortDate(st.end, true, app.simplewallet.ui.Dates.of(d.settings))), "cancel:${r.id}", null)
            sent += key
        }
        // The last salary or payment (22 Dec pick 7B): once, two weeks before it.
        for (e in ending) {
            val key = "${e.last}|end|${e.rec.id}"
            if (key in sent) continue
            val title = app.simplewallet.ui.endingTitle(e, app.simplewallet.ui.shortDate(e.last, style = app.simplewallet.ui.Dates.of(d.settings)))
            val body = if (d.settings.hideAmounts) tr("Open the app to extend it or add what comes next.") else app.simplewallet.ui.endingBody(d, Ledger(d, today), e.rec) { Money.format(it) }
            show(ctx, title, body, "ending:${e.rec.id}", null, if (lockOn(ctx)) title else null)
            sent += key
        }
        prefs.edit().putStringSet("sent", sent).apply()
    }

    /** The amount for a note, or nothing when amounts are hidden in the app. */
    private fun amountText(d: app.simplewallet.core.WalletData, cents: Long): String = if (d.settings.hideAmounts) "" else Money.format(cents)

    /** App lock on and amounts not allowed on the lock screen (Settings › Privacy). */
    fun lockOn(ctx: Context): Boolean = ctx.getSharedPreferences("lock", Context.MODE_PRIVATE).let { it.getBoolean("on", false) && it.getString("hash", null) != null && !it.getBoolean("notifyAmounts", false) }

    private fun title(it: CalItem, days: Int, amt: String): String = titleWith(it, days, amt).trim()

    private fun titleWith(it: CalItem, days: Int, amt: String): String {
        return when {
            it.income && days == 0 -> tr("Coming in today: %1\$s %2\$s", it.title, amt)
            it.income && days == 1 -> tr("Coming in tomorrow: %1\$s %2\$s", it.title, amt)
            it.income -> tr("Income in %1\$s days: %2\$s %3\$s", days, it.title, amt)
            days == 0 -> tr("Today: %1\$s %2\$s", it.title, amt)
            days == 1 -> tr("Tomorrow: %1\$s %2\$s", it.title, amt)
            else -> tr("In %1\$s days: %2\$s %3\$s", days, it.title, amt)
        }
    }

    private fun body(it: CalItem): String = when (it.source) {
        "recurring" -> if (it.income) tr("Recurring income") else tr("Recurring payment · booked on its day")
        "planned" -> tr("Planned payment")
        "owed" -> tr("Money you expect")
        else -> tr("Entry dated later")
    }

    private fun post(ctx: Context, d: app.simplewallet.core.WalletData, it: CalItem, days: Int) {
        // With the app lock on, the lock screen shows the note without its amount.
        val pub = if (lockOn(ctx)) title(it, days, "") else null
        show(ctx, title(it, days, amountText(d, it.cents)), body(it), "${it.source}:${it.id}:${it.date}", if (it.source == "planned") it.id else null, pub)
    }

    /** Posts one note. [plannedId] adds “Mark paid”. */
    fun show(ctx: Context, title: String, body: String, tag: String, plannedId: String?, publicTitle: String? = null) {
        if (!canNotify(ctx)) return
        channel(ctx)
        val code = tag.hashCode()
        val open = PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java).setAction(ACTION_OPEN).setData(noteUri("open", tag)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val snooze = PendingIntent.getBroadcast(ctx, code, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_SNOOZE).setData(noteUri("snooze", tag))
            .putExtra("title", title).putExtra("body", body).putExtra("tag", tag).putExtra("planned", plannedId).putExtra("ptitle", publicTitle), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title).setContentText(body)
            .setContentIntent(open).setAutoCancel(true)
        if (publicTitle != null) b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(publicTitle).setContentText(tr("Unlock to see the amount")).build())
        if (plannedId != null) {
            val pay = PendingIntent.getActivity(ctx, code + 1, Intent(ctx, MainActivity::class.java).setAction(ACTION_PAY).setData(noteUri("pay", tag)).putExtra(EXTRA_PAY_PLANNED, plannedId).putExtra("tag", tag).putExtra(IntentToken.EXTRA, IntentToken.get(ctx))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            b.addAction(0, tr("Mark paid"), pay)
        }
        b.addAction(0, tr("Snooze 3 h"), snooze)
        try { NotificationManagerCompat.from(ctx).notify(tag, 1, b.build()) } catch (e: SecurityException) { }
    }

    /**
     * Each note's taps get their own action and address, so two notes can never share a PendingIntent: before,
     * "Mark paid" of one planned payment and the open tap of the next had the same identity (PERF-1).
     */
    private fun noteUri(kind: String, tag: String): android.net.Uri =
        android.net.Uri.Builder().scheme("simplewallet").authority(kind).appendPath(tag).build()

    fun cancel(ctx: Context, tag: String) = NotificationManagerCompat.from(ctx).cancel(tag, 1)

    private val NOTE_KEYS = listOf("title", "body", "tag", "planned", "ptitle")
    private fun snoozed(ctx: Context) = ctx.getSharedPreferences("snoozed", Context.MODE_PRIVATE)

    /** Shows the same note again in three hours, also when the phone restarts before that. */
    fun snooze(ctx: Context, i: Intent) {
        val tag = i.getStringExtra("tag") ?: return
        cancel(ctx, tag)
        val at = System.currentTimeMillis() + 3 * 3600_000L
        val o = org.json.JSONObject().put("at", at)
        NOTE_KEYS.forEach { k -> i.getStringExtra(k)?.let { o.put(k, it) } }
        snoozed(ctx).edit().putString(tag, o.toString()).apply()
        again(ctx, i, tag, at)
    }

    fun shownAgain(ctx: Context, tag: String) = snoozed(ctx).edit().remove(tag).apply()

    /** Android forgets alarms when it restarts: snoozed notes are set again (one whose time has passed shows soon). */
    fun restoreSnoozed(ctx: Context) {
        for ((tag, v) in snoozed(ctx).all) {
            val o = try { org.json.JSONObject(v as? String ?: continue) } catch (e: Exception) { continue }
            val i = Intent()
            NOTE_KEYS.forEach { k -> if (o.has(k)) i.putExtra(k, o.getString(k)) }
            again(ctx, i, tag, maxOf(o.optLong("at"), System.currentTimeMillis() + 60_000L))
        }
    }

    private fun again(ctx: Context, i: Intent, tag: String, at: Long) {
        val again = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_SHOW).setData(noteUri("show", tag))
            .putExtra("title", i.getStringExtra("title")).putExtra("body", i.getStringExtra("body")).putExtra("tag", tag).putExtra("planned", i.getStringExtra("planned")).putExtra("ptitle", i.getStringExtra("ptitle"))
        val pi = PendingIntent.getBroadcast(ctx, tag.hashCode() + 2, again, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        ctx.getSystemService(AlarmManager::class.java)?.set(AlarmManager.RTC_WAKEUP, at, pi)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        // Android may have closed the app since: notes and their buttons follow the app language, not the default (English).
        try {
            val f = File(ctx.filesDir, "wallet.json")
            if (f.exists()) org.json.JSONObject(f.readText()).optJSONObject("settings")?.optString("language")?.let { l -> app.simplewallet.core.Lang.values().firstOrNull { it.name == l } }?.let { Tr.lang = it }
        } catch (e: Exception) { }
        when (i.action) {
            PaymentReminders.ACTION_CHECK -> {
                val r = goAsync()
                // The home-screen widget's days left move on once a day too.
                // "Back up by itself" runs from here too when a weekly backup is due (AutoBackupFolder.kt).
                Thread { try { try { Widget.updateFromFile(ctx) } catch (e: Exception) { }; try { AutoBackupFolder.fromFile(ctx) } catch (e: Exception) { }; PaymentReminders.check(ctx) } finally { r.finish() } }.start()
            }
            StockPrices.ACTION_FETCH -> {
                val r = goAsync()
                Thread { try { StockPrices.fetchInBackground(ctx) } finally { r.finish() } }.start()
            }
            PaymentReminders.ACTION_SNOOZE -> PaymentReminders.snooze(ctx, i)
            BillsNote.ACTION_LATER -> BillsNote.cancel(ctx, i.getLongExtra(BillsNote.EXTRA_TX, -1L))
            PaymentReminders.ACTION_SHOW -> { i.getStringExtra("tag")?.let { PaymentReminders.shownAgain(ctx, it) }; PaymentReminders.show(ctx, i.getStringExtra("title") ?: return, i.getStringExtra("body") ?: "", i.getStringExtra("tag") ?: return, i.getStringExtra("planned"), i.getStringExtra("ptitle")) }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                // The alarm is gone after a restart or update; the app sets it again (it is on unless you turned reminders off).
                val on = try {
                    val f = File(ctx.filesDir, "wallet.json")
                    !f.exists() || org.json.JSONObject(f.readText()).optJSONObject("settings")?.optBoolean("remindOn", true) != false
                } catch (e: Exception) { true }
                PaymentReminders.schedule(ctx, on || AutoBackupFolder.wantedFromFile(ctx))
                StockPrices.schedule(ctx, StockPrices.wantedFromFile(ctx))
                PaymentReminders.restoreSnoozed(ctx)
            }
        }
    }
}
