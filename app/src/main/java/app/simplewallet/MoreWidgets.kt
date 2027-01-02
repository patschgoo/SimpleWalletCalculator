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
import app.simplewallet.core.CatIconStyle
import app.simplewallet.core.Cents
import app.simplewallet.core.Currency
import app.simplewallet.core.Goals
import app.simplewallet.core.HomeWidget
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Rounding
import app.simplewallet.core.TxKind
import app.simplewallet.core.WidgetData
import app.simplewallet.ui.CatArt
import app.simplewallet.ui.Ic
import app.simplewallet.ui.appLocale
import app.simplewallet.ui.billsLine
import app.simplewallet.ui.catArgb
import app.simplewallet.ui.goalName
import app.simplewallet.ui.inDays
import app.simplewallet.ui.shortDate
import app.simplewallet.ui.sortedTxs
import app.simplewallet.ui.tr
import app.simplewallet.ui.trAs
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/** Every extra widget redraws from the saved wallet when Android asks, and again when it is resized. */
open class SwWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val r = goAsync()
        Thread { try { Widget.updateFromFile(ctx) } catch (e: Exception) { } finally { r.finish() } }.start()
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        val r = goAsync()
        Thread { try { Widget.updateFromFile(ctx) } catch (e: Exception) { } finally { r.finish() } }.start()
    }
}

/** 13 Dec pick 1B: the month's spending split by top categories around what is left. */
class CatRingWidget : SwWidget()
/** 13 Dec pick 1C: the ring plus this week's spending per day. */
class WeekRingWidget : SwWidget()
/** Picks 2A+B+C: one goal ring (2×2), one goal with Set aside (one row), or the goals list (2 rows); never taller. */
class GoalsWidget : SwWidget()
/** Picks 3A+B+C, 4 cells or wider: the rate (one row), or the converter (2 rows), the trip budget instead while a trip runs. */
class CurrencyWidget : SwWidget()
/** Picks 4A+B+C, 4 cells or wider: the next charge (one row), the next four (2 rows), the week on top and five charges (3 rows). */
class ComingWidget : SwWidget()
/** Pick 6A: the last three entries and +. */
class RecentWidget : SwWidget()
/** Picks 7A+B: what is in your wallet (2×1), with a Count button when wider. */
class CashWidget : SwWidget()
/** 19 Dec pick 7: a separate cash widget (4×2) that also lists the bills and coins you hold. */
class CashBillsWidget : SwWidget()
/** 14 Dec accounts pick B: up to four accounts as tiles (fixed 4×2). */
class AccountsWidget : SwWidget()
/** 14 Dec accounts pick F (look B): total and spendable as two small tiles, two accounts, Move and Cash (fixed 4×2). */
class AccountsButtonsWidget : SwWidget()

/** 25 Dec pick 118 B: up to four loyalty cards; a tap shows the barcode. */
class CardsWidget : SwWidget()

/** The extra widgets (13 Dec "more widgets" picks). Widget.kt draws them after its own. */
object MoreWidgets {
    val classes: List<Class<*>> = listOf(
        CatRingWidget::class.java, WeekRingWidget::class.java, GoalsWidget::class.java, CurrencyWidget::class.java,
        ComingWidget::class.java, RecentWidget::class.java, CashWidget::class.java, CashBillsWidget::class.java,
        AccountsWidget::class.java, AccountsButtonsWidget::class.java
    )

    private fun ids(ctx: Context, cls: Class<*>): IntArray =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, cls))

    fun anyPlaced(ctx: Context) = classes.any { ids(ctx, it).isNotEmpty() } || ids(ctx, QuickLogWidget::class.java).isNotEmpty() || ids(ctx, CardsWidget::class.java).isNotEmpty() || CalcWidgets.placed(ctx)

    /** A widget with several looks: Android 12+ picks the biggest that fits; older Android picks here from the size. */
    fun put(ctx: Context, cls: Class<*>, looks: List<Pair<SizeF, () -> RemoteViews>>) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = ids(ctx, cls)
        if (ids.isEmpty()) return
        if (looks.size == 1) { mgr.updateAppWidget(ids, Widget.look(ctx, looks[0].second())); return }
        if (Build.VERSION.SDK_INT >= 31) mgr.updateAppWidget(ids, RemoteViews(looks.associate { it.first to Widget.look(ctx, it.second()) }))
        else ids.forEach { id ->
            val o = mgr.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
            val fit = looks.filter { it.first.width <= w && it.first.height <= h }.maxByOrNull { it.first.width * it.first.height }
                ?: looks.minBy { it.first.width * it.first.height }
            mgr.updateAppWidget(id, Widget.look(ctx, fit.second()))
        }
    }

    /** Locked, or no wallet yet: one line instead of amounts; a tap opens the app. */
    fun message(ctx: Context, title: String, text: String, action: String = QuickAdd.HOME): RemoteViews =
        RemoteViews(ctx.packageName, R.layout.widget_message).apply {
            setTextViewText(R.id.msg_title, title)
            setTextViewText(R.id.msg_text, text)
            setOnClickPendingIntent(R.id.widget_root, QuickAdd.pendingIntent(ctx, action))
        }

    private class Ctx(val ctx: Context, val l: Ledger, val today: LocalDate, val hide: Boolean) {
        fun money(c: Cents, r: Rounding = Rounding.EXACT): String = if (hide) Money.withSymbol("••••") else Money.format(c, r)
        fun moneyIn(c: Cents, code: String, r: Rounding = Rounding.EXACT): String =
            if (hide) "••••" else Money.format(c, r, Currency.of(code))
        /** An account's money in its own currency, as in the app: [shown] with a card's debt off, or the plain balance. */
        fun inAcct(id: String, r: Rounding = Rounding.EXACT): String = l.curOf(l.account(id))?.let { moneyIn(l.nativeBalance(id), it, r) } ?: money(l.balance(id), r)
        fun shownIn(a: app.simplewallet.core.Account, r: Rounding): String = l.curOf(a)?.let { moneyIn(l.nativeShown(a.id), it, r) } ?: money(l.shown(a.id), r)
        fun pi(action: String) = QuickAdd.pendingIntent(ctx, action)
        fun color(id: Int) = ctx.getColor(id)
        fun dp(v: Float) = v * ctx.resources.displayMetrics.density
        val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        /** A category or goal colour, lighter in dark mode as in the app. */
        fun cat(c: Long) = catArgb(c, dark)
    }

    /** [l] null: no wallet or not set up. [locked]: App lock is on. */
    fun draw(ctx: Context, l: Ledger?, today: LocalDate, locked: Boolean, ring: (Float, Boolean, Float, Float, Int) -> Bitmap, fill: (RemoteViews) -> Unit) {
        if (!anyPlaced(ctx)) return
        // The calculator and Quick log show nothing private, so they work while App lock is on too.
        CalcWidgets.draw(ctx, l?.data?.settings)
        quickLog(ctx, l, today, locked)
        cards(ctx, l)
        val names = mapOf<Class<*>, String>(
            CatRingWidget::class.java to tr("Categories"), WeekRingWidget::class.java to tr("This week"), GoalsWidget::class.java to tr("Goals"),
            CurrencyWidget::class.java to tr("Currency"), ComingWidget::class.java to tr("Coming up"), RecentWidget::class.java to tr("Recent"),
            CashWidget::class.java to tr("Cash"), CashBillsWidget::class.java to tr("Bills and coins"), AccountsWidget::class.java to tr("Accounts"), AccountsButtonsWidget::class.java to tr("Accounts")
        )
        if (l == null || locked) {
            classes.forEach { c -> put(ctx, c, listOf(SizeF(40f, 40f) to { message(ctx, names[c] ?: "SimpleWallet", if (locked) tr("Unlock to see") else tr("Open the app to start")) })) }
            return
        }
        val c = Ctx(ctx, l, today, l.data.settings.hideAmounts)
        put(ctx, CatRingWidget::class.java, listOf(SizeF(220f, 110f) to { catRing(c, ring, fill) }))
        put(ctx, WeekRingWidget::class.java, listOf(SizeF(220f, 110f) to { weekRing(c, ring, fill) }))
        goals(c, ring)
        currency(c)
        coming(c)
        put(ctx, RecentWidget::class.java, listOf(SizeF(220f, 110f) to { recent(c) }))
        cash(c)
        cashBills(c)
        put(ctx, AccountsWidget::class.java, listOf(SizeF(220f, 110f) to { accountTiles(c) }))
        put(ctx, AccountsButtonsWidget::class.java, listOf(SizeF(220f, 110f) to { accountButtons(c) }))
    }

    // ---------------------------------------------------------------- loyalty cards

    /** Only the names, never a number, so it stays the same while App lock is on (the barcode asks for the PIN). */
    private fun cards(ctx: Context, l: Ledger?) {
        val cls = CardsWidget::class.java
        if (ids(ctx, cls).isEmpty()) return
        val list = l?.let { CardUse.top(ctx, it.data.cards, 4) } ?: emptyList()
        if (list.isEmpty()) {
            put(ctx, cls, listOf(SizeF(40f, 40f) to { message(ctx, tr("My cards"), if (l == null) tr("Open the app to start") else tr("Add a loyalty card in the app"), QuickAdd.MONEY) }))
            return
        }
        fun views(title: Boolean) = RemoteViews(ctx.packageName, R.layout.widget_cards).apply {
            setTextViewText(R.id.cards_title, tr("My cards"))
            setViewVisibility(R.id.cards_title, if (title) View.VISIBLE else View.GONE)
            listOf(Triple(R.id.card_tile1, R.id.card_bg1, R.id.card_name1), Triple(R.id.card_tile2, R.id.card_bg2, R.id.card_name2),
                Triple(R.id.card_tile3, R.id.card_bg3, R.id.card_name3), Triple(R.id.card_tile4, R.id.card_bg4, R.id.card_name4)).forEachIndexed { i, (tile, bg, name) ->
                val c = list.getOrNull(i)
                // Three cards: the fourth place stays empty, the tiles keep their size.
                setViewVisibility(tile, if (c != null) View.VISIBLE else if (i == 3 || i == 1) View.INVISIBLE else View.GONE)
                if (c == null) return@forEachIndexed
                setTextViewText(name, c.name)
                setInt(bg, "setColorFilter", c.color.toInt())
                setContentDescription(tile, tr("Show %1\$s", c.name))
                setOnClickPendingIntent(tile, QuickAdd.pendingIntent(ctx, QuickAdd.card(c.id)))
            }
            setViewVisibility(R.id.cards_row2, if (list.size > 2) View.VISIBLE else View.GONE)
        }
        put(ctx, cls, listOf(SizeF(110f, 40f) to { views(false) }, SizeF(110f, 130f) to { views(true) }))
    }

    // ---------------------------------------------------------------- quick log

    /** 14 Dec pick 6A: three categories at 4 cells, four at 5; a tap opens + on Spent with that category. */
    private fun quickLog(ctx: Context, l: Ledger?, today: LocalDate, locked: Boolean) {
        if (ids(ctx, QuickLogWidget::class.java).isEmpty()) return
        if (l == null) {
            put(ctx, QuickLogWidget::class.java, listOf(SizeF(40f, 40f) to { message(ctx, tr("Quick log"), tr("Open the app to start")) }))
            return
        }
        // Audit 4 pick 27A: starred favourites first, then the categories you use most.
        val items = WidgetData.quickItems(l, today, 4)
        // Prices are dots with "Hide amounts", and while App lock is on (25 Dec pick 111 A).
        val hide = l.data.settings.hideAmounts || locked
        val cx = Ctx(ctx, l, today, false)
        val pictures = l.data.settings.catIconStyle == CatIconStyle.PICTURE
        fun views(n: Int) = RemoteViews(ctx.packageName, R.layout.widget_quicklog).apply {
            listOf(Triple(R.id.ql_tile1, R.id.ql_icon1, R.id.ql_name1), Triple(R.id.ql_tile2, R.id.ql_icon2, R.id.ql_name2),
                Triple(R.id.ql_tile3, R.id.ql_icon3, R.id.ql_name3), Triple(R.id.ql_tile4, R.id.ql_icon4, R.id.ql_name4)).forEachIndexed { i, (tile, icon, name) ->
                val item = items.getOrNull(i)
                if (item == null || i >= n) { setViewVisibility(tile, View.GONE); return@forEachIndexed }
                val cat = item.category
                val fav = item.fav
                setViewVisibility(tile, View.VISIBLE)
                val price = fav?.amountCents?.let { if (hide) " ••" else " " + app.simplewallet.core.Money.format(it) }
                setTextViewText(name, if (fav != null) fav.name + (price ?: "") else cat.name)
                val art = CatArt.artFor(cat.id, cat.icon)
                val pic = if (pictures && art != null) CatArt.picture(art) else 0
                if (pic != 0) setImageViewResource(icon, pic) else setImageViewBitmap(icon, catIcon(ctx, cat, art, 30f, cx.cat(cat.color)))
                setContentDescription(tile, tr("Spent") + ": " + (fav?.name?.plus(price ?: "") ?: cat.name))
                setOnClickPendingIntent(tile, QuickAdd.pendingIntent(ctx, if (fav != null) QuickAdd.fav(fav.name) else QuickAdd.cat(cat.id)))
            }
        }
        put(ctx, QuickLogWidget::class.java, listOf(SizeF(200f, 40f) to { views(3) }, SizeF(250f, 40f) to { views(4) }))
    }

    /** A category's icon in its colour on a soft circle of that colour, as on + (solid shape, else the line icon). */
    private fun catIcon(ctx: Context, cat: app.simplewallet.core.Category, art: String?, sizeDp: Float, color: Int): Bitmap {
        val dens = ctx.resources.displayMetrics.density
        val s = (sizeDp * dens).toInt()
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = (color and 0x00FFFFFF) or 0x2E000000 }
        cv.drawCircle(s / 2f, s / 2f, s / 2f, p)
        p.color = color
        val g = s * 0.57f
        val off = (s - g) / 2f
        try {
            val solid = art?.let { CatArt.solidPath(it) }
            val path = androidx.core.graphics.PathParser.createPathFromPathData(solid ?: (Ic.paths[cat.icon] ?: Ic.paths.getValue("grid")))
            val m = android.graphics.Matrix()
            m.setScale(g / (if (solid != null) 256f else 24f), g / (if (solid != null) 256f else 24f))
            m.postTranslate(off, off)
            path.transform(m)
            if (solid != null) p.style = Paint.Style.FILL
            else { p.style = Paint.Style.STROKE; p.strokeWidth = 2f * g / 24f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND }
            cv.drawPath(path, p)
        } catch (e: Exception) {
            cv.drawCircle(s / 2f, s / 2f, s / 7f, p)
        }
        return b
    }

    /** A row's category icon: the 3D picture when chosen in Settings, else the drawn icon; no category: a soft dot. */
    private fun catImage(c: Ctx, v: RemoteViews, id: Int, cat: app.simplewallet.core.Category?, sizeDp: Float) {
        if (cat == null) {
            val s = c.dp(sizeDp).toInt()
            val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.color(R.color.widget_track) }
            Canvas(b).drawCircle(s / 2f, s / 2f, s / 2f, p)
            v.setImageViewBitmap(id, b)
            return
        }
        val art = CatArt.artFor(cat.id, cat.icon)
        val pic = if (c.l.data.settings.catIconStyle == CatIconStyle.PICTURE && art != null) CatArt.picture(art) else 0
        if (pic != 0) v.setImageViewResource(id, pic) else v.setImageViewBitmap(id, catIcon(c.ctx, cat, art, sizeDp, c.cat(cat.color)))
    }

    // ---------------------------------------------------------------- rings

    private fun catRing(c: Ctx, ring: (Float, Boolean, Float, Float, Int) -> Bitmap, fill: (RemoteViews) -> Unit): RemoteViews {
        val v = RemoteViews(c.ctx.packageName, R.layout.widget_catring)
        fill(v)
        val m = c.l.period.monthOf(c.today)
        val st = c.l.monthStats(m)
        val cats = WidgetData.topCats(c.l, m)
        // The ring and the number in it follow the same rule: recurring payments count when the limit counts them.
        val whole = maxOf(st.limitCents, st.countedCents, 1L).toFloat()
        val segs = cats.map { it.spentCents / whole to it.category.color.toInt() } +
            listOf((st.countedCents - cats.sumOf { it.spentCents }).coerceAtLeast(0) / whole to c.color(R.color.widget_muted))
        v.setImageViewBitmap(R.id.widget_ring, donut(c, segs, st.over && (st.limitCents > 0 || c.l.data.settings.limitMode == app.simplewallet.core.LimitMode.KEEP)))
        val rows = listOf(Triple(R.id.cat_row1, R.id.cat_icon1, R.id.cat_name1) to R.id.cat_amt1, Triple(R.id.cat_row2, R.id.cat_icon2, R.id.cat_name2) to R.id.cat_amt2, Triple(R.id.cat_row3, R.id.cat_icon3, R.id.cat_name3) to R.id.cat_amt3)
        rows.forEachIndexed { i, (r, amt) ->
            val cs = cats.getOrNull(i)
            when {
                cs != null -> {
                    v.setViewVisibility(r.first, View.VISIBLE)
                    v.setViewVisibility(r.second, View.VISIBLE)
                    catImage(c, v, r.second, cs.category, 18f)
                    v.setTextViewText(r.third, cs.category.name)
                    v.setTextViewText(amt, c.money(cs.spentCents, Rounding.EURO))
                }
                i == 0 -> {
                    v.setViewVisibility(r.first, View.VISIBLE)
                    v.setViewVisibility(r.second, View.GONE)
                    v.setTextViewText(r.third, tr("No spending yet"))
                    v.setTextViewText(amt, "")
                }
                else -> v.setViewVisibility(r.first, View.GONE)
            }
        }
        v.setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.BUDGET))
        return v
    }

    private fun weekRing(c: Ctx, ring: (Float, Boolean, Float, Float, Int) -> Bitmap, fill: (RemoteViews) -> Unit): RemoteViews {
        val v = RemoteViews(c.ctx.packageName, R.layout.widget_weekring)
        fill(v)
        v.setTextViewText(R.id.widget_title, tr("This week"))
        val m = c.l.period.monthOf(c.today)
        val st = c.l.monthStats(m)
        val perDay = if (st.limitCents > 0) st.limitCents / c.l.period.days(m) else 0L
        val week = WidgetData.week(c.l, c.today)
        v.setImageViewBitmap(R.id.widget_week, weekBars(c, week, perDay))
        // Audit 4 pick 14C: the week as one number (as in the week view), with the week's bills in a small line.
        val wt = WidgetData.weekTotal(c.l, c.today)
        v.setTextViewText(R.id.widget_days, tr("%1\$s this week", c.money(wt.everyday, Rounding.EXACT)) +
            if (wt.bills > 0) " · " + billsLine(wt, c.money(wt.bills, Rounding.EXACT)) else "")
        v.setContentDescription(R.id.widget_week, tr("This week") + ": " + week.joinToString(", ") { (d, x) ->
            d.dayOfWeek.getDisplayName(TextStyle.SHORT, appLocale()) + " " + c.money(x, Rounding.EURO)
        })
        v.setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.BUDGET))
        return v
    }

    /** A ring split into coloured parts (fractions of the whole ring), the rest the track colour. */
    private fun donut(c: Ctx, segs: List<Pair<Float, Int>>, over: Boolean): Bitmap {
        val s = c.dp(104f).toInt(); val stroke = c.dp(10f)
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke }
        val r = RectF(stroke / 2, stroke / 2, s - stroke / 2, s - stroke / 2)
        p.color = c.color(if (over) R.color.widget_over else R.color.widget_track)
        cv.drawArc(r, 0f, 360f, false, p)
        var at = -90f
        val gap = 3f
        for ((f, col) in segs) {
            val sweep = 360f * f.coerceIn(0f, 1f)
            if (sweep <= 0.5f) continue
            p.color = col
            cv.drawArc(r, at, (sweep - gap).coerceAtLeast(1f), false, p)
            at += sweep
            if (at >= 270f) break
        }
        return b
    }

    /** Seven bars, Monday first, with day letters: orange above the a-day amount, accent for today. */
    private fun weekBars(c: Ctx, week: List<Pair<LocalDate, Cents>>, perDay: Cents): Bitmap {
        val w = c.dp(160f).toInt(); val h = c.dp(48f).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = c.dp(9f); textAlign = Paint.Align.CENTER }
        val labelH = c.dp(12f)
        val maxV = maxOf(week.maxOf { it.second }, perDay * 3 / 2, 1L).toFloat()
        val slot = w / 7f
        val bw = slot * 0.62f
        week.forEachIndexed { i, (d, x) ->
            val cx = slot * i + slot / 2
            val bh = ((h - labelH - c.dp(2f)) * (x / maxV)).coerceAtLeast(c.dp(3f))
            p.color = c.color(when {
                d == c.today -> R.color.widget_acc
                perDay > 0 && x > perDay -> R.color.widget_over
                d.isAfter(c.today) -> R.color.widget_track
                else -> R.color.widget_muted
            })
            val top = h - labelH - bh
            cv.drawRoundRect(RectF(cx - bw / 2, top, cx + bw / 2, h - labelH), c.dp(3f), c.dp(3f), p)
            text.color = c.color(if (d == c.today) R.color.widget_text else R.color.widget_muted)
            cv.drawText(d.dayOfWeek.getDisplayName(TextStyle.NARROW, appLocale()), cx, h - c.dp(1.5f), text)
        }
        return b
    }

    // ---------------------------------------------------------------- goals

    private fun goals(c: Ctx, ring: (Float, Boolean, Float, Float, Int) -> Bitmap) {
        val open = WidgetData.openGoals(c.l)
        val main = WidgetData.mainGoal(c.l)
        if (main == null) {
            put(c.ctx, GoalsWidget::class.java, listOf(SizeF(40f, 40f) to { message(c.ctx, tr("Goals"), tr("No goals yet"), QuickAdd.MONEY) }))
            return
        }
        fun pct(g: app.simplewallet.core.Goal) = (Goals.progress(c.l, g) * 100 / g.targetCents.coerceAtLeast(1)).toInt().coerceIn(0, 100)
        val one = {
            RemoteViews(c.ctx.packageName, R.layout.widget_goal_one).apply {
                val got = Goals.progress(c.l, main)
                setTextViewText(R.id.goal_name, goalName(main))
                setTextViewText(R.id.goal_pct, "${pct(main)} %")
                setImageViewBitmap(R.id.goal_ring, ring(pct(main) / 100f, false, 70f, 8f, c.cat(main.color)))
                setTextViewText(R.id.goal_sub, if (Goals.reached(c.l, main)) tr("Reached") else tr("%1\$s to go", c.money(main.targetCents - got, Rounding.EURO)))
                setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.goal(main.id)))
            }
        }
        fun strip(button: Boolean, icon: Boolean) =
            RemoteViews(c.ctx.packageName, R.layout.widget_goal_strip).apply {
                // Narrower than 5 cells: no icon (2–3 cells also no button), the percent goes next to the bar so the name keeps its room.
                setTextViewText(R.id.goal_name, if (icon) goalName(main) + " · ${pct(main)} %" else goalName(main))
                setTextViewText(R.id.goal_pct2, "${pct(main)} %")
                setViewVisibility(R.id.goal_pct2, if (icon) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.goal_icon, if (icon) View.VISIBLE else View.GONE)
                setImageViewBitmap(R.id.goal_bar, barColor(c, pct(main) / 100f, c.cat(main.color)))
                setTextViewText(R.id.goal_aside, tr("Set aside"))
                // Narrow and one row high: no room for the button, the whole strip opens the goal instead.
                setViewVisibility(R.id.goal_aside_btn, if (button) View.VISIBLE else View.GONE)
                setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.goal(main.id)))
                setOnClickPendingIntent(R.id.goal_aside_btn, c.pi(QuickAdd.goal(main.id)))
            }
        fun list(amounts: Boolean) =
            RemoteViews(c.ctx.packageName, R.layout.widget_goal_list).apply {
                setTextViewText(R.id.goal_title, tr("Goals"))
                val rows = listOf(
                    listOf(R.id.goal_row1, R.id.goal_name1, R.id.goal_amt1, R.id.goal_bar1, R.id.goal_dot1),
                    listOf(R.id.goal_row2, R.id.goal_name2, R.id.goal_amt2, R.id.goal_bar2, R.id.goal_dot2),
                    listOf(R.id.goal_row3, R.id.goal_name3, R.id.goal_amt3, R.id.goal_bar3, R.id.goal_dot3)
                )
                rows.forEachIndexed { i, r ->
                    val g = open.getOrNull(i)
                    if (g == null) { setViewVisibility(r[0], View.GONE); return@forEachIndexed }
                    setViewVisibility(r[0], View.VISIBLE)
                    setTextViewText(r[1], goalName(g))
                    // 3 cells wide: only the percent, so names keep their room.
                    setTextViewText(r[2], if (c.hide || !amounts) "${pct(g)} %" else Money.format(Goals.progress(c.l, g), Rounding.EURO) + " / " + Money.format(g.targetCents, Rounding.EURO))
                    // Polish pick 1A: each goal in the colour set for it in the app.
                    setImageViewBitmap(r[3], barColor(c, pct(g) / 100f, c.cat(g.color)))
                    setTextColor(r[4], c.cat(g.color))
                    setOnClickPendingIntent(r[0], c.pi(QuickAdd.goal(g.id)))
                }
                setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.MONEY))
            }
        put(c.ctx, GoalsWidget::class.java, listOf(
            SizeF(90f, 40f) to { strip(button = false, icon = false) }, SizeF(90f, 110f) to one,
            SizeF(180f, 40f) to { strip(button = true, icon = false) }, SizeF(260f, 40f) to { strip(button = true, icon = true) },
            SizeF(150f, 110f) to { list(false) }, SizeF(200f, 110f) to { list(true) }
        ))
    }

    /** A thin rounded bar, [f] of it filled. */
    private fun bar(c: Ctx, f: Float, colorRes: Int): Bitmap = barColor(c, f, c.color(colorRes))

    private fun barColor(c: Ctx, f: Float, color: Int): Bitmap {
        val w = c.dp(240f).toInt(); val h = c.dp(6f).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = c.color(R.color.widget_track)
        cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), h / 2f, h / 2f, p)
        if (f > 0f) {
            p.color = color
            cv.drawRoundRect(RectF(0f, 0f, (w * f.coerceIn(0f, 1f)).coerceAtLeast(h.toFloat()), h.toFloat()), h / 2f, h / 2f, p)
        }
        return b
    }

    // ---------------------------------------------------------------- currency

    private fun currency(c: Ctx) {
        val main = c.l.data.settings.currency
        val code = WidgetData.fxCode(c.l)
        val trip = WidgetData.tripBudgetShown(c.l)
        if (code == null && !trip) {
            put(c.ctx, CurrencyWidget::class.java, listOf(SizeF(40f, 40f) to { message(c.ctx, tr("Currency"), tr("No other currency yet"), QuickAdd.CALC) }))
            return
        }
        val rate = code?.let { c.l.rate(it) }
        val rateText = if (code != null && rate != null) Money.format(100, Rounding.EURO) + " = " + Money.format(Math.round(100 * rate), Rounding.EXACT, Currency.of(code)) else ""
        fun strip(example: Boolean) =
            RemoteViews(c.ctx.packageName, R.layout.widget_fx_strip).apply {
                setTextViewText(R.id.fx_rate, rateText.ifEmpty { tr("Trip budget") })
                setTextViewText(R.id.fx_sub, tr("Tap to convert"))
                // 5 cells wide: "100 $ = 92,59 €" on the right fills the strip.
                val k = code
                if (example && k != null) {
                    setTextViewText(R.id.fx_example, Money.format(10_000, Rounding.EURO, Currency.of(k)) + " = " + Money.format(c.l.toMain(10_000, k)))
                    setViewVisibility(R.id.fx_example, View.VISIBLE)
                } else setViewVisibility(R.id.fx_example, View.GONE)
                setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.CALC))
            }
        val conv = {
            RemoteViews(c.ctx.packageName, R.layout.widget_fx_conv).apply {
                val k = code ?: main
                setTextViewText(R.id.fx_pair, "$k → $main")
                setTextViewText(R.id.fx_rate, rateText)
                listOf(Triple(R.id.fx_from1, R.id.fx_to1, 1_000L), Triple(R.id.fx_from2, R.id.fx_to2, 5_000L), Triple(R.id.fx_from3, R.id.fx_to3, 10_000L)).forEach { (from, to, cents) ->
                    setTextViewText(from, Money.format(cents, Rounding.EURO, Currency.of(k)))
                    setTextViewText(to, Money.format(c.l.toMain(cents, k)))
                }
                setTextViewText(R.id.fx_calc_text, tr("Calculator"))
                setOnClickPendingIntent(R.id.fx_calc, c.pi(QuickAdd.CALC))
                setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.CALC))
            }
        }
        val tripViews = {
            RemoteViews(c.ctx.packageName, R.layout.widget_fx_trip).apply {
                val s = c.l.data.settings
                val tc = c.l.tripCur ?: main
                val left = maxOf(0L, c.l.tripLeftNative)
                setTextViewText(R.id.fx_title, tr("Trip budget"))
                setTextViewText(R.id.fx_left, tr("%1\$s left", c.moneyIn(left, tc, Rounding.EURO)))
                setTextViewText(R.id.fx_sub, if (tc == main) tr("of %1\$s", c.moneyIn(s.travelBudgetCents, tc, Rounding.EURO))
                    else "≈ " + c.money(c.l.toMain(left, tc), Rounding.EURO) + " · " + tr("of %1\$s", c.moneyIn(s.travelBudgetCents, tc, Rounding.EURO)))
                setImageViewBitmap(R.id.fx_bar, bar(c, c.l.tripSpentNative.toFloat() / s.travelBudgetCents.coerceAtLeast(1), if (c.l.tripLeftNative < 0) R.color.widget_over else R.color.widget_acc))
                setTextViewText(R.id.widget_spend_text, if (tc == main) tr("Spend") else tr("Spend in %1\$s", Currency.of(tc).symbol))
                setOnClickPendingIntent(R.id.widget_spend, c.pi(QuickAdd.SPEND))
                setContentDescription(R.id.widget_plus, tr("New entry"))
                setOnClickPendingIntent(R.id.widget_plus, c.pi(QuickAdd.PLUS))
                setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.MONEY))
            }
        }
        put(c.ctx, CurrencyWidget::class.java, listOf(SizeF(200f, 40f) to { strip(false) }, SizeF(260f, 40f) to { strip(true) }, SizeF(200f, 110f) to if (trip) tripViews else conv))
    }

    // ---------------------------------------------------------------- coming up

    private fun coming(c: Ctx) {
        val items = WidgetData.charges(c.l, c.today)
        val first = items.firstOrNull()
        val next = {
            RemoteViews(c.ctx.packageName, R.layout.widget_coming_next).apply {
                if (first == null) {
                    setTextViewText(R.id.cn_name, tr("Coming up"))
                    setTextViewText(R.id.cn_when, tr("Nothing coming up"))
                    setTextViewText(R.id.cn_amt, "")
                } else {
                    setTextViewText(R.id.cn_name, first.name)
                    setTextViewText(R.id.cn_when, inDays(c.l.daysUntil(first.date!!, c.today)))
                    setTextViewText(R.id.cn_amt, c.money(first.cents))
                }
                setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.COMING))
            }
        }
        fun list(week: Boolean) = RemoteViews(c.ctx.packageName, R.layout.widget_coming_list).apply {
            val month = WidgetData.chargesThisMonth(items, c.today)
            setTextViewText(R.id.cl_title, tr("Coming up") + if (month > 0) " · " + c.money(month, Rounding.EURO) else "")
            if (week) {
                setViewVisibility(R.id.cl_week, View.VISIBLE)
                setImageViewBitmap(R.id.cl_week, weekCalendar(c, items))
            } else setViewVisibility(R.id.cl_week, View.GONE)
            val rows = listOf(
                listOf(R.id.cl_row1, R.id.cl_name1, R.id.cl_date1, R.id.cl_amt1),
                listOf(R.id.cl_row2, R.id.cl_name2, R.id.cl_date2, R.id.cl_amt2),
                listOf(R.id.cl_row3, R.id.cl_name3, R.id.cl_date3, R.id.cl_amt3),
                listOf(R.id.cl_row4, R.id.cl_name4, R.id.cl_date4, R.id.cl_amt4),
                listOf(R.id.cl_row5, R.id.cl_name5, R.id.cl_date5, R.id.cl_amt5)
            )
            rows.forEachIndexed { i, r ->
                val u = items.getOrNull(i)
                when {
                    // 3 rows high (with the week): five charges; 2 rows: four, so neither has empty space.
                    i >= 4 && !week -> setViewVisibility(r[0], View.GONE)
                    u != null -> {
                        setViewVisibility(r[0], View.VISIBLE)
                        setTextViewText(r[1], u.name)
                        val day = u.date!!
                        setTextViewText(r[2], if (day.isBefore(c.today)) tr("due") else shortDate(day, day.year != c.today.year))
                        setTextViewText(r[3], c.money(u.cents))
                    }
                    i == 0 -> {
                        setViewVisibility(r[0], View.VISIBLE)
                        setTextViewText(r[1], tr("Nothing coming up"))
                        setTextViewText(r[2], ""); setTextViewText(r[3], "")
                    }
                    else -> setViewVisibility(r[0], View.GONE)
                }
            }
            setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.COMING))
        }
        put(c.ctx, ComingWidget::class.java, listOf(SizeF(200f, 40f) to next, SizeF(200f, 110f) to { list(false) }, SizeF(200f, 200f) to { list(true) }))
    }

    /** The next seven days: weekday letter, day number, and what is due that day under it. */
    private fun weekCalendar(c: Ctx, items: List<app.simplewallet.core.Upcoming>): Bitmap {
        val w = c.dp(260f).toInt(); val h = c.dp(52f).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val gap = c.dp(4f)
        val cell = (w - gap * 6) / 7f
        for (i in 0 until 7) {
            val d = c.today.plusDays(i.toLong())
            val x = i * (cell + gap)
            p.color = c.color(if (i == 0) R.color.widget_track else R.color.widget_btn)
            cv.drawRoundRect(RectF(x, 0f, x + cell, h.toFloat()), c.dp(10f), c.dp(10f), p)
            val cx = x + cell / 2
            t.textSize = c.dp(9f); t.isFakeBoldText = false; t.color = c.color(R.color.widget_muted)
            cv.drawText(d.dayOfWeek.getDisplayName(TextStyle.NARROW, appLocale()), cx, c.dp(13f), t)
            t.textSize = c.dp(12f); t.isFakeBoldText = true; t.color = c.color(R.color.widget_text)
            cv.drawText(d.dayOfMonth.toString(), cx, c.dp(29f), t)
            val due = items.filter { it.date == d }.sumOf { it.cents }
            if (due > 0) {
                t.textSize = c.dp(8.5f); t.color = c.color(R.color.widget_over)
                val s = if (c.hide) "•••" else Money.format(due, Rounding.EURO).replace(Money.currency.symbol, "").trim()
                // Shrink to the cell if a big amount would not fit.
                while (t.measureText(s) > cell - c.dp(2f) && t.textSize > c.dp(6f)) t.textSize -= c.dp(0.5f)
                cv.drawText(s, cx, c.dp(44f), t)
            }
        }
        return b
    }

    // ---------------------------------------------------------------- recent and cash

    private fun recent(c: Ctx): RemoteViews = RemoteViews(c.ctx.packageName, R.layout.widget_recent).apply {
        setTextViewText(R.id.rc_title, tr("Recent"))
        val txs = sortedTxs(c.l, false).take(3)
        val rows = listOf(
            listOf(R.id.rc_row1, R.id.rc_icon1, R.id.rc_name1, R.id.rc_amt1),
            listOf(R.id.rc_row2, R.id.rc_icon2, R.id.rc_name2, R.id.rc_amt2),
            listOf(R.id.rc_row3, R.id.rc_icon3, R.id.rc_name3, R.id.rc_amt3)
        )
        rows.forEachIndexed { i, r ->
            val t = txs.getOrNull(i)
            when {
                t != null -> {
                    val cat = c.l.category(t.categoryId)
                    setViewVisibility(r[0], View.VISIBLE)
                    // Polish pick 2A: the category icon, as in the app (moves and the like: a plain dot).
                    setViewVisibility(r[1], View.VISIBLE)
                    catImage(c, this, r[1], cat, 22f)
                    // The names the app itself gave ("Lent to …") in the app's language, and corrections with their sign.
                    setTextViewText(r[2], app.simplewallet.ui.sysTitle(t.title).ifBlank { cat?.name ?: "" })
                    val sign = when (t.kind) { TxKind.OUT, TxKind.BILL, TxKind.LEND -> "−"; TxKind.IN, TxKind.REPAY -> "+"; TxKind.GOAL, TxKind.SAVE, TxKind.MOVE -> ""; else -> if (t.amountCents < 0) "−" else "+" }
                    setTextViewText(r[3], sign + c.money(kotlin.math.abs(t.amountCents)))
                    setOnClickPendingIntent(r[0], c.pi(if (t.kind == TxKind.GOAL && t.sourceId != null) QuickAdd.goal(t.sourceId!!) else QuickAdd.edit(t.id)))
                }
                i == 0 -> {
                    setViewVisibility(r[0], View.VISIBLE)
                    setViewVisibility(r[1], View.GONE)
                    setTextViewText(r[2], tr("Nothing logged yet"))
                    setTextViewText(r[3], "")
                }
                else -> setViewVisibility(r[0], View.GONE)
            }
        }
        setContentDescription(R.id.widget_plus, tr("New entry"))
        setOnClickPendingIntent(R.id.widget_plus, c.pi(QuickAdd.PLUS))
        setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.HOME))
    }

    private fun cash(c: Ctx) {
        val id = HomeWidget.cashAccountId(c.l.data)
        if (id == null) {
            put(c.ctx, CashWidget::class.java, listOf(SizeF(40f, 40f) to { message(c.ctx, tr("Cash"), tr("No cash account")) }))
            return
        }
        // In the account's own currency, like the notes in it.
        val amount = c.inAcct(id)
        fun views(layout: Int, icon: Boolean = true) = RemoteViews(c.ctx.packageName, layout).apply {
            setTextViewText(R.id.cs_amt, amount)
            setTextViewText(R.id.cs_label, tr("In your wallet"))
            setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.account(id)))
            if (layout == R.layout.widget_cash_strip) {
                setViewVisibility(R.id.cs_icon, if (icon) View.VISIBLE else View.GONE)
                setTextViewText(R.id.cs_count, trAs("widget.count", "Count"))
                setOnClickPendingIntent(R.id.cs_count_btn, c.pi(QuickAdd.count(id)))
            }
        }
        put(c.ctx, CashWidget::class.java, listOf(SizeF(90f, 40f) to { views(R.layout.widget_cash_small) }, SizeF(150f, 40f) to { views(R.layout.widget_cash_strip, icon = false) }, SizeF(200f, 40f) to { views(R.layout.widget_cash_strip) }))
    }

    /** The bills and coins of the cash account, biggest first, each in its colour: "50 € ×3   20 € ×1   …". */
    private fun cashBills(c: Ctx) {
        val id = HomeWidget.cashAccountId(c.l.data)
        val a = c.l.data.accounts.firstOrNull { it.id == id }
        if (a == null) {
            put(c.ctx, CashBillsWidget::class.java, listOf(SizeF(40f, 40f) to { message(c.ctx, tr("Bills and coins"), tr("No cash account")) }))
            return
        }
        val cc = app.simplewallet.core.Cash.currencyOf(a)
        val all = (a.cashSpend.keys + a.cashSaved.keys).associateWith { (a.cashSpend[it] ?: 0) + (a.cashSaved[it] ?: 0) }.filterValues { it > 0 }
        val text: CharSequence = when {
            a.cashCountedOn == null -> tr("Count my cash")
            all.isEmpty() -> tr("Nothing in this pocket yet.")
            c.hide -> "••••"
            else -> android.text.SpannableStringBuilder().apply {
                all.keys.sortedDescending().forEachIndexed { i, v ->
                    if (i > 0) append("   ")
                    val lab = app.simplewallet.ui.pieceLabel(v, cc).replace(' ', '\u00A0')
                    val st = length
                    append(lab)
                    setSpan(android.text.style.ForegroundColorSpan(c.cat(app.simplewallet.ui.PIECE_COLORS[v] ?: 0xFF64748BL)), st, length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    append("\u00A0×").append(all[v].toString())
                }
            }
        }
        fun views() = RemoteViews(c.ctx.packageName, R.layout.widget_cash_bills).apply {
            setTextViewText(R.id.cb_amt, c.inAcct(a.id))
            setTextViewText(R.id.cb_bills, text)
            setTextViewText(R.id.cb_count, trAs("widget.count", "Count"))
            setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.account(a.id)))
            setOnClickPendingIntent(R.id.cb_count_btn, c.pi(QuickAdd.count(a.id)))
        }
        put(c.ctx, CashBillsWidget::class.java, listOf(SizeF(180f, 90f) to { views() }))
    }

    // ---------------------------------------------------------------- accounts

    /** Accounts as on Money (archived ones left out), in their order. */
    private fun accounts(c: Ctx) = c.l.data.accounts.filter { !it.archived }

    private fun accountIcon(a: app.simplewallet.core.Account): Int = when {
        a.kind == app.simplewallet.core.AccountKind.CASH -> R.drawable.ic_widget_cash
        a.kind == app.simplewallet.core.AccountKind.DEPOT -> R.drawable.ic_widget_trend
        a.kind == app.simplewallet.core.AccountKind.CARD -> R.drawable.ic_widget_card
        a.savings == app.simplewallet.core.SavingsMode.WHOLE -> R.drawable.ic_widget_shield
        else -> R.drawable.ic_widget_bank
    }

    /** A tile's name; a crypto account adds its change over the last day in green or red (15 Dec pick 13A). */
    private fun tileName(a: app.simplewallet.core.Account): CharSequence {
        val ch = if (app.simplewallet.core.Crypto.hasCoins(a)) app.simplewallet.core.Crypto.change24(a) else null
        if (ch == null) return a.name
        val tail = " " + app.simplewallet.ui.signedPct(ch)
        return android.text.SpannableString(a.name + tail).apply {
            setSpan(android.text.style.ForegroundColorSpan(if (ch >= 0) 0xFF4ADE80.toInt() else 0xFFF87171.toInt()), a.name.length, a.name.length + tail.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun accountTiles(c: Ctx): RemoteViews = RemoteViews(c.ctx.packageName, R.layout.widget_accounts_tiles).apply {
        val list = accounts(c)
        val tiles = listOf(
            listOf(R.id.acc_tile1, R.id.acc_ic1, R.id.acc_name1, R.id.acc_amt1), listOf(R.id.acc_tile2, R.id.acc_ic2, R.id.acc_name2, R.id.acc_amt2),
            listOf(R.id.acc_tile3, R.id.acc_ic3, R.id.acc_name3, R.id.acc_amt3), listOf(R.id.acc_tile4, R.id.acc_ic4, R.id.acc_name4, R.id.acc_amt4)
        )
        tiles.forEachIndexed { i, t ->
            val a = list.getOrNull(i)
            if (a == null) { setViewVisibility(t[0], View.INVISIBLE); return@forEachIndexed }
            setViewVisibility(t[0], View.VISIBLE)
            setImageViewResource(t[1], accountIcon(a))
            setTextViewText(t[2], tileName(a))
            setTextViewText(t[3], c.shownIn(a, Rounding.EURO))
            setOnClickPendingIntent(t[0], c.pi(QuickAdd.account(a.id)))
        }
        setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.MONEY))
    }

    private fun accountButtons(c: Ctx): RemoteViews = RemoteViews(c.ctx.packageName, R.layout.widget_accounts_buttons).apply {
        setTextViewText(R.id.acc_total_label, tr("Total"))
        setTextViewText(R.id.acc_total, c.money(c.l.total, Rounding.EURO))
        setTextViewText(R.id.acc_spend_label, tr("Spendable now"))
        setTextViewText(R.id.acc_spend, c.money(c.l.spendable, Rounding.EURO))
        val list = accounts(c)
        val rows = listOf(
            listOf(R.id.acc_row1, R.id.acc_ic1, R.id.acc_name1, R.id.acc_amt1), listOf(R.id.acc_row2, R.id.acc_ic2, R.id.acc_name2, R.id.acc_amt2)
        )
        rows.forEachIndexed { i, r ->
            val a = list.getOrNull(i)
            if (a == null) { setViewVisibility(r[0], View.GONE); return@forEachIndexed }
            setViewVisibility(r[0], View.VISIBLE)
            setImageViewResource(r[1], accountIcon(a))
            setTextViewText(r[2], tileName(a))
            setTextViewText(r[3], c.shownIn(a, Rounding.EURO))
            setOnClickPendingIntent(r[0], c.pi(QuickAdd.account(a.id)))
        }
        setTextViewText(R.id.acc_move_text, tr("Move"))
        setTextViewText(R.id.acc_cash_text, tr("Cash"))
        setOnClickPendingIntent(R.id.acc_move, c.pi(QuickAdd.MOVE))
        setOnClickPendingIntent(R.id.acc_cash, c.pi(QuickAdd.CASH))
        setOnClickPendingIntent(R.id.widget_root, c.pi(QuickAdd.MONEY))
    }
}
