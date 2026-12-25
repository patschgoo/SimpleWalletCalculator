package app.simplewallet

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.simplewallet.core.BudgetAlerts
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Rounding
import app.simplewallet.core.WalletData
import app.simplewallet.ui.monthName
import app.simplewallet.ui.tr
import java.time.LocalDate

/**
 * Budget warnings (Settings › Reminders › Warn me about my budget): after a change is saved, one note when the
 * month's spending passes 80 % and one at 100 % of the limit (and of category limits, if wanted). Each is sent
 * once per month (marks kept in the "budgetWarn" preferences). Uses the payment reminders' channel.
 */
object BudgetWarnings {
    fun check(ctx: Context, d: WalletData, today: LocalDate) {
        if (!d.settings.budgetWarnOn || !d.settings.setupDone) return
        val prefs = ctx.getSharedPreferences("budgetWarn", Context.MODE_PRIVATE)
        val l = Ledger(d, today)
        val sent = BudgetAlerts.prune(prefs.getStringSet("sent", emptySet())!!.toSet(), today, l.curMonth)
        val r = BudgetAlerts.due(l, today, sent)
        if (r.marks.isEmpty()) return
        prefs.edit().putStringSet("sent", sent + r.marks).apply()
        r.alerts.forEach { post(ctx, d, it) }
    }

    private fun amount(d: WalletData, c: Long): String = Money.format(c, Rounding.EURO)

    private fun post(ctx: Context, d: WalletData, a: BudgetAlerts.Alert) {
        if (!PaymentReminders.canNotify(ctx)) return
        val month = monthName(a.month)
        val pct = "${a.percent} %"
        val cat = a.categoryName
        val title = when {
            cat != null && a.percent >= 100 -> tr("Your %1\$s limit is used up", cat)
            cat != null -> tr("%1\$s of your %2\$s limit is used", pct, cat)
            a.percent >= 100 -> tr("%1\$s's budget is used up", month)
            a.billsCents > 0 -> tr("%1\$s of your everyday money is used", pct)
            else -> tr("%1\$s of your budget is used", pct)
        }
        val days = if (a.daysLeft == 1) tr("Last day of the month.") else tr("%1\$s days to go.", a.daysLeft)
        val body = when {
            // "Hide amounts" in the app: no amounts in the note either.
            d.settings.hideAmounts -> days
            a.percent >= 100 -> tr("%1\$s of %2\$s spent.", amount(d, a.spentCents), amount(d, a.limitCents)) + " " + days
            cat != null -> tr("You've used %1\$s of your %2\$s for %3\$s.", pct, amount(d, a.limitCents), cat) + " " + leftFor(d, a)
            else -> tr("You've used %1\$s of %2\$s's %3\$s.", pct, month, amount(d, a.limitCents)) + " " + leftFor(d, a)
        }.let { if (a.billsCents > 0 && cat == null && !d.settings.hideAmounts) it + " " + tr("Bills (%1\$s) are set aside.", amount(d, a.billsCents)) else it }
        val tag = "budget:${a.key}"
        PaymentReminders.channel(ctx)
        val b = NotificationCompat.Builder(ctx, PaymentReminders.BUDGET_CHANNEL).setOnlyAlertOnce(true)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(QuickAdd.pendingIntent(ctx, QuickAdd.BUDGET, tag)).setAutoCancel(true)
            .addAction(0, tr("Open Budget"), QuickAdd.pendingIntent(ctx, QuickAdd.BUDGET, tag))
            .addAction(0, tr("Turn off"), QuickAdd.pendingIntent(ctx, QuickAdd.WARN_OFF, tag))
        // App lock on: the lock screen shows the title only ("80 % of your budget is used"), no amounts.
        if (PaymentReminders.lockOn(ctx)) b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, PaymentReminders.BUDGET_CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(tr("Unlock to see the amount")).build())
        try { NotificationManagerCompat.from(ctx).notify(tag, 1, b.build()) } catch (e: SecurityException) { }
    }

    /** "200 € left for 12 days." */
    private fun leftFor(d: WalletData, a: BudgetAlerts.Alert): String =
        if (a.daysLeft == 1) tr("%1\$s left for the last day.", amount(d, a.leftCents)) else tr("%1\$s left for %2\$s days.", amount(d, a.leftCents), a.daysLeft)
}
