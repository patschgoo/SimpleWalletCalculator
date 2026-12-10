package app.simplewallet

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import app.simplewallet.core.Currency
import app.simplewallet.core.HomeWidget
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Rounding
import app.simplewallet.core.WalletData
import app.simplewallet.core.WalletJson
import app.simplewallet.ui.Tr
import app.simplewallet.ui.monthName
import app.simplewallet.ui.tr
import java.io.File
import java.time.LocalDate

/** The home-screen widget (4×1): "Left to spend in December · 412 € · 12 days" and a round + for a new entry. */
class WalletWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val r = goAsync()
        Thread { try { Widget.updateFromFile(ctx) } catch (e: Exception) { } finally { r.finish() } }.start()
    }
}

object Widget {
    private fun ids(ctx: Context): IntArray =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, WalletWidget::class.java))

    /** App lock on: the widget shows no amount (Settings › Privacy). */
    private fun locked(ctx: Context): Boolean =
        ctx.getSharedPreferences("lock", Context.MODE_PRIVATE).let { it.getBoolean("on", false) && it.getString("hash", null) != null }

    /** Reads the saved wallet (as reminders do), with its currency and language set; null when there is none. */
    fun readWallet(ctx: Context, today: LocalDate): WalletData? {
        val text = listOf(File(ctx.filesDir, "wallet.json"), File(ctx.filesDir, "wallet.json.bak")).firstNotNullOfOrNull { f ->
            try { f.takeIf { it.exists() && it.length() > 0 }?.readText()?.takeIf { it.isNotBlank() } } catch (e: Exception) { null }
        } ?: return null
        val d = try { WalletJson.read(text, today) } catch (e: Exception) { return null }
        Money.currency = Currency.of(d.settings.currency)
        Tr.lang = d.settings.language
        return d
    }

    /** From the widget's own update and the daily reminder check. */
    fun updateFromFile(ctx: Context) {
        if (ids(ctx).isEmpty()) return
        val today = LocalDate.now()
        draw(ctx, readWallet(ctx, today), today)
    }

    /** After a change in the app (data already in memory). Does nothing when no widget is placed. */
    fun update(ctx: Context, d: WalletData, today: LocalDate) {
        if (ids(ctx).isEmpty()) return
        draw(ctx, d, today)
    }

    private fun draw(ctx: Context, d: WalletData?, today: LocalDate) {
        val ids = ids(ctx)
        if (ids.isEmpty()) return
        val v = RemoteViews(ctx.packageName, R.layout.widget_left)
        if (d == null || !d.settings.setupDone) {
            v.setTextViewText(R.id.widget_title, "SimpleWallet")
            v.setTextViewText(R.id.widget_amount, "–")
            v.setViewVisibility(R.id.widget_amount, View.VISIBLE)
            v.setViewVisibility(R.id.widget_amount_over, View.GONE)
            v.setTextViewText(R.id.widget_days, "")
        } else {
            val i = HomeWidget.info(Ledger(d, today), today)
            val month = monthName(i.month)
            val over = i.over && i.limitSet
            v.setTextViewText(R.id.widget_title, if (over) tr("Over budget in %1\$s", month) else tr("Left to spend in %1\$s", month))
            val amount = when {
                locked(ctx) -> tr("Unlock to see")
                !i.limitSet -> tr("No limit set")
                d.settings.hideAmounts -> Money.withSymbol("••••")
                else -> Money.format(i.leftCents, Rounding.EURO)
            }
            // Over the limit: the amount in the warning colour (both views are coloured in the layout, light and dark).
            val shown = over && !locked(ctx)
            v.setTextViewText(R.id.widget_amount, amount)
            v.setTextViewText(R.id.widget_amount_over, amount)
            v.setViewVisibility(R.id.widget_amount, if (shown) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.widget_amount_over, if (shown) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.widget_days, "· " + if (i.daysLeft == 1) tr("last day") else tr("%1\$s days", i.daysLeft))
        }
        v.setContentDescription(R.id.widget_plus, tr("New entry"))
        v.setOnClickPendingIntent(R.id.widget_root, QuickAdd.pendingIntent(ctx, QuickAdd.BUDGET))
        v.setOnClickPendingIntent(R.id.widget_plus, QuickAdd.pendingIntent(ctx, QuickAdd.PLUS))
        AppWidgetManager.getInstance(ctx).updateAppWidget(ids, v)
    }
}
