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
 * Payment reminders: once a day, at the time picked in Settings (9:00 to start with), the app looks at your wallet file (nothing leaves the phone)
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
    const val ACTION_COPY = "app.simplewallet.REMIND_COPY"
    const val EXTRA_PAY_PLANNED = "payPlanned"

    private fun checkIntent(ctx: Context) =
        PendingIntent.getBroadcast(ctx, 1, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_CHECK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** The time picked in Settings › Reminders, in minutes after midnight (25 Dec pick 37A), when only the file is at hand. */
    private fun timeFromFile(ctx: Context): Int = try {
        org.json.JSONObject(File(ctx.filesDir, "wallet.json").readText()).optJSONObject("settings")?.optInt("remindAt", 540)?.takeIf { it in 0..1439 } ?: 540
    } catch (e: Exception) { 540 }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    /**
     * Starts or stops the daily check. Safe to call often. Each check sets the next one, because a repeating alarm
     * may come hours late while the phone sleeps. Today's time passed without a check: it follows in a minute.
     */
    fun schedule(ctx: Context, on: Boolean, minutes: Int = timeFromFile(ctx)) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = checkIntent(ctx)
        if (!on) { am.cancel(pi); return }
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atTime(minutes / 60, minutes % 60)
        if (!at.isAfter(now)) at = if (prefs(ctx).getString("checked", null) == now.toLocalDate().toString()) at.plusDays(1) else now.plusMinutes(1)
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    /** Today's check is done: the next one is tomorrow at the time picked. */
    fun checked(ctx: Context) {
        prefs(ctx).edit().putString("checked", LocalDate.now().toString()).apply()
        schedule(ctx, wantedFromFile(ctx) || AutoBackupFolder.wantedFromFile(ctx))
    }

    /** Reminders are on unless you turned them off. */
    fun wantedFromFile(ctx: Context): Boolean = try {
        val f = File(ctx.filesDir, "wallet.json")
        !f.exists() || org.json.JSONObject(f.readText()).optJSONObject("settings")?.optBoolean("remindOn", true) != false
    } catch (e: Exception) { true }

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
        val l = Ledger(d, today)
        val due = Reminders.due(l, today)
        val late = Reminders.overdue(l, today)
        val contracts = app.simplewallet.core.Contracts.toRemind(d, today)
        val ending = app.simplewallet.core.Life.endingSoon(d, today)
        val trials = app.simplewallet.core.Life.trialsEnding(d, today)
        // A document that runs out (25 Dec pick 119 A) and what was set on a receipt (120 A).
        val docs = if (d.settings.documents) DocVault.list(ctx).filter { app.simplewallet.core.Docs.soon(it.expiry, today) } else emptyList()
        val care = app.simplewallet.core.Care.due(d, today)
        if (docs.isEmpty() && care.isEmpty() && due.isEmpty() && late.isEmpty() && contracts.isEmpty() && ending.isEmpty() && trials.isEmpty() && app.simplewallet.core.People.late(l, today).isEmpty()) return
        val prefs = prefs(ctx)
        val dates = app.simplewallet.ui.Dates.of(d.settings)
        val short = app.simplewallet.core.Shortage.find(l, today)
        val sent = prefs.getStringSet("sent", emptySet())!!.filter { k -> k.substringBefore('|').let { runCatching { !LocalDate.parse(it).isBefore(today.minusDays(7)) }.getOrDefault(false) } }.toMutableSet()
        fun keyOf(it: CalItem) = "${it.date}|${it.source}|${it.id}"
        val fresh = due.filter { keyOf(it) !in sent }
        // Three or more payments on one day come as one note (25 Dec pick 38A).
        val together = Reminders.together(fresh)
        for ((day, items) in together) postTogether(ctx, l, day, items, short.firstOrNull { s -> s.date == day }, java.time.temporal.ChronoUnit.DAYS.between(today, day).toInt())
        for (it in fresh) {
            if (it.income || it.date !in together) post(ctx, l, it, java.time.temporal.ChronoUnit.DAYS.between(today, it.date).toInt(),
                // Its account can't pay it (pick 39B): the note says so and leads to the move.
                short.firstOrNull { s -> s.sourceId == it.id && s.source == it.source && s.date == it.date && it.id.isNotEmpty() }, dates)
            sent += keyOf(it)
        }
        // Not marked paid yet: reminded once, and again a week later while it stays open.
        for (it in late) {
            // Once, then every 7 days after its day while it stays open (not again just because a new week began).
            val week = (today.toEpochDay() - it.date!!.toEpochDay()) / 7
            val key = "${it.date.plusWeeks(week)}|overdue|${it.id}"
            if (key in sent) continue
            show(ctx, tr("Not marked paid yet: %1\$s %2\$s", it.title, amountText(d, it.cents)).trim(), tr("Planned for %1\$s", app.simplewallet.ui.shortDate(it.date, style = app.simplewallet.ui.Dates.of(d.settings))), "overdue:${it.id}", it.id,
                if (lockOn(ctx)) tr("Not marked paid yet: %1\$s %2\$s", it.title, "").trim() else null, QuickAdd.item("planned", it.id))
            sent += key
        }
        // Contract notice (pick 9B): once, two weeks before the last day to cancel.
        for ((r, st) in contracts) {
            val key = "${st.cancelBy}|cancel|${r.id}"
            if (key in sent) continue
            show(ctx, tr("Cancel %1\$s by %2\$s?", r.name, app.simplewallet.ui.shortDate(st.cancelBy, style = app.simplewallet.ui.Dates.of(d.settings))),
                tr("Otherwise the contract runs on. Ends %1\$s.", app.simplewallet.ui.shortDate(st.end, true, app.simplewallet.ui.Dates.of(d.settings))), "cancel:${r.id}", CANCELLED + r.id, open = QuickAdd.item("recurring", r.id))
            sent += key
        }
        // A free trial starts to cost (25 Dec pick 33A): once, three days before.
        for (r in trials) {
            val first = r.freeUntil!!.plusDays(1)
            val key = "$first|trial|${r.id}"
            if (key in sent) continue
            val pub = tr("%1\$s starts to cost. Keep it?", r.name)
            val price = Money.format(r.amountCents, c = Currency.of(r.currency ?: d.settings.currency))
            show(ctx, if (d.settings.hideAmounts) pub else tr("%1\$s starts to cost %2\$s. Keep it?", r.name, price),
                tr("Free until %1\$s. End it in the app if you don't want it.", app.simplewallet.ui.shortDate(r.freeUntil!!, style = dates)), "trial:${r.id}", null, if (lockOn(ctx)) pub else null, QuickAdd.item("recurring", r.id))
            sent += key
        }
        // Lent until a day that has passed (25 Dec pick 45B): once, the day after (or when the phone is on again).
        for (o in app.simplewallet.core.People.late(l, today)) {
            val by = o.expected!!
            val key = "$by|late|${o.id}"
            if (key in sent || by.isBefore(today.minusDays(5))) continue
            val left = Money.format(l.owedLeft(o))
            val pub = tr("%1\$s owes you money", o.name)
            show(ctx, if (d.settings.hideAmounts) pub else tr("%1\$s owes you %2\$s", o.name, left), tr("It should be back by %1\$s.", app.simplewallet.ui.shortDate(by, style = dates)), "late:${o.id}", null,
                if (lockOn(ctx)) pub else null, QuickAdd.COMING, copy = app.simplewallet.ui.paybackText(o.name, left, app.simplewallet.ui.shortDate(o.since, style = dates)))
            sent += key
        }
        // The last salary or payment (22 Dec pick 7B): once, two weeks before it.
        for (e in ending) {
            val key = "${e.last}|end|${e.rec.id}"
            if (key in sent) continue
            val title = app.simplewallet.ui.endingTitle(e, app.simplewallet.ui.shortDate(e.last, style = app.simplewallet.ui.Dates.of(d.settings)))
            val body = if (d.settings.hideAmounts) tr("Open the app to extend it or add what comes next.") else app.simplewallet.ui.endingBody(d, Ledger(d, today), e.rec) { Money.format(it) }
            show(ctx, title, body, "ending:${e.rec.id}", null, if (lockOn(ctx)) title else null, QuickAdd.item("recurring", e.rec.id))
            sent += key
        }
        // Once, three months before the document's last day.
        for (x in docs) {
            val last = app.simplewallet.core.Docs.lastDay(x.expiry) ?: continue
            val key = "$last|doc|${x.id}"
            if (key in sent) continue
            show(ctx, tr("%1\$s expires on %2\$s", x.name, app.simplewallet.ui.shortDate(last, true, dates)), tr("Getting a new one can take some weeks."), "doc:${x.id}", null, if (lockOn(ctx)) tr("A document expires soon") else null, QuickAdd.MONEY)
            sent += key
        }
        for ((t, what, last) in care) {
            val key = "$last|care-$what|${t.id}"
            if (key in sent) continue
            val name = t.title.ifBlank { d.categories.firstOrNull { it.id == t.categoryId }?.name ?: tr("Receipt") }
            val day = app.simplewallet.ui.shortDate(last, last.year != today.year, dates)
            val (title, body) = when (what) {
                app.simplewallet.core.Care.What.RETURN -> tr("%1\$s: return by %2\$s", name, day) to tr("After that the shop may not take it back. The receipt is in the app.")
                app.simplewallet.core.Care.What.WARRANTY -> tr("%1\$s: warranty until %2\$s", name, day) to tr("Is something broken? The receipt is in the app.")
                app.simplewallet.core.Care.What.DAY -> tr("Your reminder: %1\$s", name) to tr("You set this day on its receipt.")
            }
            show(ctx, title, body, "care:$what:${t.id}", null, null, QuickAdd.item("entry", t.id.toString()))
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

    private fun post(ctx: Context, l: Ledger, it: CalItem, days: Int, s: app.simplewallet.core.Shortage.Short?, dates: String) {
        val d = l.data
        val tag = "${it.source}:${it.id}:${it.date}"
        val open = QuickAdd.item(it.source, it.id)
        if (s != null) {
            val name = l.account(s.accountId)?.name ?: ""
            val day = app.simplewallet.ui.shortDate(it.date, style = dates)
            val pub = tr("%1\$s on %2\$s: not enough on %3\$s", it.title, day, name)
            val move = s.fromId?.let { f -> QuickAdd.fill(f, s.accountId, s.missingCents) }
            fun m(c: Long) = Money.format(c, c = Currency.of(l.curOf(l.account(s.accountId)) ?: d.settings.currency))
            show(ctx, if (d.settings.hideAmounts) pub else tr("%1\$s on %2\$s: %3\$s missing", it.title, day, m(s.missingCents)),
                (if (d.settings.hideAmounts) "" else tr("%1\$s on %2\$s, %3\$s needed.", m(s.hasCents), name, m(s.needCents)) + " ") + (if (move != null) tr("Tap to move money.") else ""),
                tag, null, if (lockOn(ctx)) pub else null, move ?: open, move)
            return
        }
        // With the app lock on, the lock screen shows the note without its amount.
        val pub = if (lockOn(ctx)) title(it, days, "") else null
        val button = when {
            it.source == "planned" -> it.id
            // Expected money, and money in that asks first: "Received" books it (25 Dec pick 40A).
            it.source == "owed" || (it.source == "recurring" && it.income && d.recurring.any { r -> r.id == it.id && r.ask }) -> RECEIVED + it.source + ":" + it.id
            else -> null
        }
        show(ctx, title(it, days, amountText(d, it.bankCents)), body(it), tag, button, pub, open)
    }

    /** "6 payments tomorrow · 1.214 €" (25 Dec pick 38A): the three biggest, how many more, and if the money is there. */
    private fun postTogether(ctx: Context, l: Ledger, day: LocalDate, items: List<CalItem>, s: app.simplewallet.core.Shortage.Short?, days: Int) {
        val d = l.data
        val head = when (days) { 0 -> tr("%1\$s payments today", items.size); 1 -> tr("%1\$s payments tomorrow", items.size); else -> tr("%1\$s payments in %2\$s days", items.size, days) }
        val hide = d.settings.hideAmounts
        val names = items.take(3).joinToString(", ") { (it.title + " " + amountText(d, it.bankCents)).trim() }
        val list = if (items.size > 3) tr("%1\$s and %2\$s more.", names, items.size - 3) else "$names."
        val accounts = items.mapNotNull { it.accountId }.distinct()
        val name = l.account(s?.accountId ?: accounts.singleOrNull())?.name
        val ok = when {
            s != null && hide -> tr("%1\$s doesn't have enough.", name ?: "")
            s != null -> tr("%1\$s is %2\$s short.", name ?: "", Money.format(s.missingCents, c = Currency.of(l.curOf(l.account(s.accountId)) ?: d.settings.currency)))
            // Only for bank accounts is it known what the day leaves.
            name != null && l.account(accounts.single())?.kind == app.simplewallet.core.AccountKind.BANK && l.balance(accounts.single()) >= 0 -> tr("%1\$s has enough.", name)
            else -> ""
        }
        show(ctx, if (hide) head else head + " · " + Money.format(items.sumOf { it.bankCents }), "$list $ok".trim(), "together:$day", null, if (lockOn(ctx)) head else null, QuickAdd.COMING,
            s?.fromId?.let { f -> QuickAdd.fill(f, s.accountId, s.missingCents) })
    }

    /** What a note's own button does, in the id it carries: nothing in front = "Mark paid" of a planned payment. */
    const val RECEIVED = "in:"
    const val CANCELLED = "cancelled:"

    /**
     * Posts one note. [plannedId] adds its button: "Mark paid", "Received" ([RECEIVED]) or "I've cancelled" ([CANCELLED]).
     * [open] is what a tap opens ([QuickAdd]; null = just the app), [move] adds "Move money" with the move filled in.
     */
    fun show(ctx: Context, title: String, body: String, tag: String, plannedId: String?, publicTitle: String? = null, open: String? = null, move: String? = null, /** Adds "Copy a text": this one. */ copy: String? = null) {
        if (!canNotify(ctx)) return
        channel(ctx)
        val code = tag.hashCode()
        val openIt = PendingIntent.getActivity(ctx, code, (if (open != null) QuickAdd.intent(ctx, open, tag) else Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            .setAction(ACTION_OPEN).setData(noteUri("open", tag)), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val snooze = PendingIntent.getBroadcast(ctx, code, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_SNOOZE).setData(noteUri("snooze", tag))
            .putExtra("title", title).putExtra("body", body).putExtra("tag", tag).putExtra("planned", plannedId).putExtra("ptitle", publicTitle).putExtra("open", open).putExtra("move", move).putExtra("copy", copy), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title).setContentText(body)
            // Longer notes open up instead of being cut off.
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIt).setAutoCancel(true)
        if (publicTitle != null) b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(publicTitle).setContentText(tr("Unlock to see the amount")).build())
        if (plannedId != null) {
            val pay = PendingIntent.getActivity(ctx, code + 1, Intent(ctx, MainActivity::class.java).setAction(ACTION_PAY).setData(noteUri("pay", tag)).putExtra(EXTRA_PAY_PLANNED, plannedId).putExtra("tag", tag).putExtra(IntentToken.EXTRA, IntentToken.get(ctx))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            b.addAction(0, if (plannedId.startsWith(RECEIVED)) tr("Received") else if (plannedId.startsWith(CANCELLED)) tr("I've cancelled") else tr("Mark paid"), pay)
        }
        if (move != null) b.addAction(0, tr("Move money"), PendingIntent.getActivity(ctx, code + 3, QuickAdd.intent(ctx, move, tag).setData(noteUri("move", tag)), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        if (copy != null) b.addAction(0, tr("Copy a text"), PendingIntent.getBroadcast(ctx, code + 4, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_COPY).setData(noteUri("copy", tag)).putExtra("copy", copy),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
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

    private val NOTE_KEYS = listOf("title", "body", "tag", "planned", "ptitle", "open", "move", "copy")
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
        NOTE_KEYS.forEach { k -> again.putExtra(k, i.getStringExtra(k)) }
        again.putExtra("tag", tag)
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
                Thread { try { try { Widget.updateFromFile(ctx) } catch (e: Exception) { }; try { AutoBackupFolder.fromFile(ctx) } catch (e: Exception) { }; PaymentReminders.check(ctx) } finally { try { PaymentReminders.checked(ctx) } catch (e: Exception) { }; r.finish() } }.start()
            }
            StockPrices.ACTION_FETCH -> {
                val r = goAsync()
                Thread { try { StockPrices.fetchInBackground(ctx) } finally { r.finish() } }.start()
            }
            PaymentReminders.ACTION_SNOOZE -> PaymentReminders.snooze(ctx, i)
            PaymentReminders.ACTION_COPY -> i.getStringExtra("copy")?.let { app.simplewallet.ui.copyText(ctx, it); android.widget.Toast.makeText(ctx, tr("Copied. Paste it into a message."), android.widget.Toast.LENGTH_SHORT).show() }
            BillsNote.ACTION_LATER -> BillsNote.cancel(ctx, i.getLongExtra(BillsNote.EXTRA_TX, -1L))
            PaymentReminders.ACTION_SHOW -> { i.getStringExtra("tag")?.let { PaymentReminders.shownAgain(ctx, it) }; PaymentReminders.show(ctx, i.getStringExtra("title") ?: return, i.getStringExtra("body") ?: "", i.getStringExtra("tag") ?: return, i.getStringExtra("planned"), i.getStringExtra("ptitle"), i.getStringExtra("open"), i.getStringExtra("move"), i.getStringExtra("copy")) }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                // The alarm is gone after a restart or update; the app sets it again.
                PaymentReminders.schedule(ctx, PaymentReminders.wantedFromFile(ctx) || AutoBackupFolder.wantedFromFile(ctx))
                StockPrices.schedule(ctx, StockPrices.wantedFromFile(ctx))
                PaymentReminders.restoreSnoozed(ctx)
            }
        }
    }
}
