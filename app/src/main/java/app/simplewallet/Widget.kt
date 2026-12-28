package app.simplewallet

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.simplewallet.core.Currency
import app.simplewallet.core.HomeWidget
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Rounding
import app.simplewallet.core.WalletData
import app.simplewallet.core.WalletJson
import app.simplewallet.ui.Tr
import app.simplewallet.ui.monthName
import app.simplewallet.ui.shortDate
import app.simplewallet.ui.tr
import java.io.File
import java.time.LocalDate

/**
 * The home-screen widget, one row high (13 Dec picks 1A, 3B; 20:41 the user removed the tall and narrow-big sizes):
 * pulled small (2×1) the amount and + (3 cells: also the days); wider "Left to spend in December · 412 € · 12 days", the month bar and +.
 */
class WalletWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val r = goAsync()
        Thread { try { Widget.updateFromFile(ctx) } catch (e: Exception) { } finally { r.finish() } }.start()
    }

    /** Resized (older Android picks the layout here; Android 12+ picks it from the sizes given). */
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        val r = goAsync()
        Thread { try { Widget.updateFromFile(ctx) } catch (e: Exception) { } finally { r.finish() } }.start()
    }
}

/** The buttons widget, fixed 4×2 (pick 2A): the strip and month bar, + and Spend · Cash · Received. */
class WalletBigWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val r = goAsync()
        Thread { try { Widget.updateFromFile(ctx) } catch (e: Exception) { } finally { r.finish() } }.start()
    }
}

/** The ring widget, fixed 4×2 (pick 1C): a ring of what's left, the days, "≈ 21 € a day", Spend and +. */
class WalletRingWidget : SwWidget()

/** The small ring, fixed 2×2 (13 Dec "more widgets" pick 1A): the ring and the days. */
class SmallRingWidget : SwWidget()

object Widget {
    private fun ids(ctx: Context, cls: Class<*>): IntArray =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, cls))

    fun anyPlaced(ctx: Context) = listOf(WalletWidget::class.java, WalletBigWidget::class.java, WalletRingWidget::class.java, SmallRingWidget::class.java).any { ids(ctx, it).isNotEmpty() } || MoreWidgets.anyPlaced(ctx)

    /** App lock on: the widget shows no amount (Settings › Privacy). */
    private fun locked(ctx: Context): Boolean =
        ctx.getSharedPreferences("lock", Context.MODE_PRIVATE).let { it.getBoolean("on", false) && it.getString("hash", null) != null }

    /** Reads the saved wallet (as reminders do), with its currency and language set; null when there is none. */
    fun readWallet(ctx: Context, today: LocalDate): WalletData? {
        val text = listOf(File(ctx.filesDir, "wallet.json"), File(ctx.filesDir, "wallet.json.bak")).firstNotNullOfOrNull { f ->
            try { f.takeIf { it.exists() && it.length() > 0 }?.readText()?.takeIf { it.isNotBlank() } } catch (e: Exception) { null }
        } ?: return null
        // Rent due today counts even before the app was opened: booked here for the picture only, never saved.
        val d = try { WalletJson.read(text, today).let { r -> try { Ops.processCards(Ops.processRecurring(r, today), today) } catch (e: Exception) { r } } } catch (e: Exception) { return null }
        app.simplewallet.ui.applyRegion(ctx, d.settings)
        Tr.lang = d.settings.language
        // Dates on widgets follow the chosen date style too (audit ARC-006).
        app.simplewallet.ui.Dates.style = app.simplewallet.ui.Dates.of(d.settings)
        return d
    }

    /** From the widget's own update and the daily reminder check. */
    fun updateFromFile(ctx: Context) {
        if (!anyPlaced(ctx)) return
        val today = LocalDate.now()
        draw(ctx, readWallet(ctx, today), today)
    }

    /** After a change in the app (data already in memory). Does nothing when no widget is placed. */
    fun update(ctx: Context, d: WalletData, today: LocalDate) {
        if (!anyPlaced(ctx)) return
        draw(ctx, d, today)
    }

    /** What every size shows, worked out once. */
    private class Shown(
        val title: String, val shortTitle: String, val amount: String, val over: Boolean, val days: String,
        val perDay: String?, val bar: Boolean, val used: Float, val time: Float, val ringTitle: String,
        /** Saved out of the free money ("Keep at least"): green in the bar and the ring (28 Dec pick 6A). */ val saved: Float = 0f
    )

    private fun shown(ctx: Context, d: WalletData?, today: LocalDate): Shown {
        if (d == null || !d.settings.setupDone) return Shown("SimpleWallet", "SimpleWallet", "–", false, "", null, false, 0f, 0f, "SimpleWallet")
        val i = HomeWidget.info(Ledger(d, today), today)
        val month = monthName(i.month)
        val over = i.over && i.limitSet
        // A month that starts on payday isn't "December": say until when the money has to last.
        val until = Ledger(d, today).period.takeIf { it.custom }?.end(i.month)?.let { shortDate(it) }
        val lock = locked(ctx)
        val hide = d.settings.hideAmounts
        val amount = when {
            lock -> tr("Unlock to see")
            !i.limitSet -> tr("No limit set")
            hide -> Money.withSymbol("••••")
            else -> Money.format(i.leftCents, Rounding.EURO)
        }
        val days = if (i.daysLeft == 1) tr("last day") else tr("%1\$s days", i.daysLeft)
        val perDay = if (lock || hide || !i.limitSet) null
            else if (over || i.perDayCents <= 0) tr("Nothing left to spend") else tr("≈ %1\$s a day", Money.format(i.perDayCents, Rounding.EURO))
        return Shown(
            if (until != null) (if (over) tr("Over budget until %1\$s", until) else tr("Left until %1\$s", until)) else if (over) tr("Over budget in %1\$s", month) else tr("Left to spend in %1\$s", month),
            if (until != null) tr("Left until %1\$s", until) else tr("Left · %1\$s", month.take(3)),
            amount, over && !lock, days, perDay,
            bar = !lock && i.limitSet, used = if (over) 1f else i.usedFraction, time = i.timeFraction,
            ringTitle = (until?.let { tr("until %1\$s", it) } ?: month) + " · $days", saved = if (over || lock) 0f else i.savedFraction
        )
    }

    private fun draw(ctx: Context, d: WalletData?, today: LocalDate) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val clear = d?.settings?.widgetClear == true
        if (clear != clear(ctx)) ctx.getSharedPreferences("widgetlook", Context.MODE_PRIVATE).edit().putBoolean("clear", clear).commit()
        val s = shown(ctx, d, today)
        val main = ids(ctx, WalletWidget::class.java)
        if (main.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= 31) {
                // The launcher picks the biggest layout that fits as the widget is resized sideways.
                mgr.updateAppWidget(main, RemoteViews(mapOf(
                    SizeF(100f, 40f) to sized(ctx, R.layout.widget_small, s),
                    SizeF(150f, 40f) to sized(ctx, R.layout.widget_small, s, days = true),
                    SizeF(200f, 40f) to sized(ctx, R.layout.widget_left, s)
                )))
            } else main.forEach { id ->
                val w = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                mgr.updateAppWidget(id, if (w < 150) sized(ctx, R.layout.widget_small, s) else if (w < 200) sized(ctx, R.layout.widget_small, s, days = true) else sized(ctx, R.layout.widget_left, s))
            }
        }
        val bigIds = ids(ctx, WalletBigWidget::class.java)
        if (bigIds.isNotEmpty()) mgr.updateAppWidget(bigIds, sized(ctx, R.layout.widget_big, s))
        val ringIds = ids(ctx, WalletRingWidget::class.java)
        if (ringIds.isNotEmpty()) mgr.updateAppWidget(ringIds, ringViews(ctx, s))
        val smallRing = ids(ctx, SmallRingWidget::class.java)
        if (smallRing.isNotEmpty()) mgr.updateAppWidget(smallRing, ringSmall(ctx, s))
        val l = d?.takeIf { it.settings.setupDone }?.let { Ledger(it, today) }
        MoreWidgets.draw(ctx, l, today, locked(ctx),
            ring = { left, over, size, stroke, color -> ring(ctx, left, over, size, stroke, color) },
            fill = { v -> ringFill(ctx, v, s) })
    }

    /** What every ring look shares: the amount and "left", the ring, the month and days, the a-day line. */
    private fun ringFill(ctx: Context, v: RemoteViews, s: Shown) {
        amountViews(v, s)
        v.setTextViewText(R.id.widget_left_word, if (s.bar) tr("left") else "")
        v.setTextViewText(R.id.widget_title, s.ringTitle)
        v.setTextViewText(R.id.widget_days, s.perDay ?: "")
        v.setImageViewBitmap(R.id.widget_ring, ring(ctx, if (s.bar) 1f - s.used - s.saved else 0f, s.over, saved = if (s.bar) s.saved else 0f))
    }

    /** The small ring widget (2×2): the ring and the days left. */
    private fun ringSmall(ctx: Context, s: Shown): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_ring_small)
        amountViews(v, s)
        v.setTextViewText(R.id.widget_left_word, if (s.bar) tr("left") else "")
        v.setTextViewText(R.id.widget_days, s.days)
        v.setImageViewBitmap(R.id.widget_ring, ring(ctx, if (s.bar) 1f - s.used - s.saved else 0f, s.over, 78f, 8f, saved = if (s.bar) s.saved else 0f))
        v.setOnClickPendingIntent(R.id.widget_root, QuickAdd.pendingIntent(ctx, QuickAdd.BUDGET))
        return look(ctx, v)
    }

    private fun amountViews(v: RemoteViews, s: Shown) {
        v.setTextViewText(R.id.widget_amount, s.amount)
        v.setTextViewText(R.id.widget_amount_over, s.amount)
        // Over the limit: the amount in the warning colour (both views are coloured in the layout, light and dark).
        v.setViewVisibility(R.id.widget_amount, if (s.over) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.widget_amount_over, if (s.over) View.VISIBLE else View.GONE)
    }

    /** One of the three sizes of the main widget. */
    private fun sized(ctx: Context, layout: Int, s: Shown, days: Boolean = false): RemoteViews {
        val v = RemoteViews(ctx.packageName, layout)
        amountViews(v, s)
        if (layout == R.layout.widget_small) {
            v.setTextViewText(R.id.widget_title, s.shortTitle)
            v.setTextViewText(R.id.widget_small_days, s.days)
            v.setViewVisibility(R.id.widget_small_days, if (days && s.days.isNotEmpty()) View.VISIBLE else View.GONE)
        }
        else {
            v.setTextViewText(R.id.widget_title, s.title)
            // Polish pick 4A: when the number was last worked out ("· 19 days · 9:41"); the text shrinks to fit.
            v.setTextViewText(R.id.widget_days, if (s.days.isEmpty()) "" else "· " + s.days + " · " + updatedTime())
            if (s.bar) {
                v.setImageViewBitmap(R.id.widget_bar, monthBar(ctx, s.used, s.time, s.over, s.saved))
                v.setViewVisibility(R.id.widget_bar, View.VISIBLE)
                v.setContentDescription(R.id.widget_bar, tr("%1\$s of the limit used", "${(s.used * 100).toInt()} %"))
            } else v.setViewVisibility(R.id.widget_bar, View.GONE)
        }
        if (layout == R.layout.widget_big) {
            v.setTextViewText(R.id.widget_spend_text, tr("Spend"))
            v.setTextViewText(R.id.widget_cash_text, tr("Cash"))
            v.setTextViewText(R.id.widget_received_text, tr("Received"))
            v.setOnClickPendingIntent(R.id.widget_spend, QuickAdd.pendingIntent(ctx, QuickAdd.SPEND))
            v.setOnClickPendingIntent(R.id.widget_cash, QuickAdd.pendingIntent(ctx, QuickAdd.CASH))
            v.setOnClickPendingIntent(R.id.widget_received, QuickAdd.pendingIntent(ctx, QuickAdd.RECEIVED))
        }
        v.setContentDescription(R.id.widget_plus, tr("New entry"))
        v.setOnClickPendingIntent(R.id.widget_root, QuickAdd.pendingIntent(ctx, QuickAdd.BUDGET))
        v.setOnClickPendingIntent(R.id.widget_plus, QuickAdd.pendingIntent(ctx, QuickAdd.PLUS))
        return look(ctx, v)
    }

    private fun ringViews(ctx: Context, s: Shown): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_ring)
        ringFill(ctx, v, s)
        v.setTextViewText(R.id.widget_spend_text, tr("Spend"))
        v.setOnClickPendingIntent(R.id.widget_spend, QuickAdd.pendingIntent(ctx, QuickAdd.SPEND))
        v.setContentDescription(R.id.widget_plus, tr("New entry"))
        v.setOnClickPendingIntent(R.id.widget_root, QuickAdd.pendingIntent(ctx, QuickAdd.BUDGET))
        v.setOnClickPendingIntent(R.id.widget_plus, QuickAdd.pendingIntent(ctx, QuickAdd.PLUS))
        return look(ctx, v)
    }

    /** The time now, as the chosen clock shows it (15:40 / 3:40 PM, 15 Dec pick 7B). */
    private fun updatedTime(): String = app.simplewallet.core.Region.time(java.time.LocalTime.now())

    /** See-through widgets (Settings › Look, polish pick 3A), saved here so key taps on the calculator know it too. */
    fun clear(ctx: Context): Boolean = ctx.getSharedPreferences("widgetlook", Context.MODE_PRIVATE).getBoolean("clear", false)

    /** Every widget's card: solid, or see-through when switched on. */
    fun look(ctx: Context, v: RemoteViews): RemoteViews {
        if (clear(ctx)) v.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_clear)
        return v
    }

    private fun dp(ctx: Context, v: Float) = v * ctx.resources.displayMetrics.density

    /** The month bar (pick 3B): what's used of the limit, and a tick for how far through the month today is. */
    private fun monthBar(ctx: Context, used: Float, time: Float, over: Boolean, saved: Float = 0f): Bitmap {
        val w = dp(ctx, 280f).toInt(); val h = dp(ctx, 10f).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val track = dp(ctx, 6f); val top = (h - track) / 2f
        p.color = ctx.getColor(R.color.widget_track)
        c.drawRoundRect(RectF(0f, top, w.toFloat(), top + track), track / 2, track / 2, p)
        if (used > 0f) {
            p.color = ctx.getColor(if (over) R.color.widget_over else R.color.widget_acc)
            c.drawRoundRect(RectF(0f, top, (w * used).coerceAtLeast(track), top + track), track / 2, track / 2, p)
        }
        if (saved > 0f) {
            p.color = ctx.getColor(R.color.widget_pos)
            val from = if (used > 0f) (w * used).coerceAtLeast(track) + dp(ctx, 1.5f) else 0f
            c.drawRoundRect(RectF(from, top, (from + w * saved).coerceAtMost(w.toFloat()), top + track), track / 2, track / 2, p)
        }
        p.color = ctx.getColor(R.color.widget_text)
        val x = (w * time).coerceIn(dp(ctx, 1f), w - dp(ctx, 1f))
        c.drawRoundRect(RectF(x - dp(ctx, 1f), 0f, x + dp(ctx, 1f), h.toFloat()), dp(ctx, 1f), dp(ctx, 1f), p)
        return b
    }

    /** A ring ([sizeDp] across): the part of the limit still left (or a goal's progress, in [color]). */
    private fun ring(ctx: Context, left: Float, over: Boolean, sizeDp: Float = 104f, strokeDp: Float = 10f, color: Int = ctx.getColor(R.color.widget_acc), saved: Float = 0f): Bitmap {
        val s = dp(ctx, sizeDp).toInt(); val stroke = dp(ctx, strokeDp)
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        val r = RectF(stroke / 2, stroke / 2, s - stroke / 2, s - stroke / 2)
        p.color = ctx.getColor(if (over) R.color.widget_over else R.color.widget_track)
        c.drawArc(r, 0f, 360f, false, p)
        // Drawn first, so the part still left lies on top where they meet.
        if (saved > 0f) {
            p.color = ctx.getColor(R.color.widget_pos)
            c.drawArc(r, -90f + 360f * left.coerceIn(0f, 1f), 360f * saved.coerceIn(0f, 1f), false, p)
        }
        if (left > 0f) {
            p.color = color
            c.drawArc(r, -90f, 360f * left.coerceIn(0f, 1f), false, p)
        }
        return b
    }
}
