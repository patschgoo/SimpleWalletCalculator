package app.simplewallet

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.simplewallet.core.CalcPad
import app.simplewallet.core.Currency
import app.simplewallet.core.Lang
import app.simplewallet.core.Money
import app.simplewallet.core.Rounding
import app.simplewallet.core.Settings
import app.simplewallet.ui.Tr
import app.simplewallet.ui.tr

/**
 * The currency calculator widget (14 Dec picks 1B + 1C, 2A, 3A, 4C, 5A). Widgets can't open a keyboard, so every
 * key is a button that comes back here; the typed amount is kept in prefs and the widget is redrawn at once.
 */
class CalcWidget : SwWidget() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == KEY) {
            val k = intent.getStringExtra("key") ?: return
            val r = goAsync()
            Thread { try { CalcWidgets.press(ctx, k) } catch (e: Exception) { } finally { r.finish() } }.start()
            return
        }
        super.onReceive(ctx, intent)
    }

    companion object { const val KEY = "app.simplewallet.CALC_KEY" }
}

/** Quick log (14 Dec pick 6A): the categories you use most; a tap opens + with that category. */
class QuickLogWidget : SwWidget()

object CalcWidgets {
    private const val PREFS = "calcwidget"

    private fun ids(ctx: Context): IntArray =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, CalcWidget::class.java))

    fun placed(ctx: Context) = ids(ctx).isNotEmpty()

    /** What a key tap needs without reading the wallet: main currency, the offered currencies with rates, the language. */
    private class Cache(val main: String, val codes: List<String>, val rates: Map<String, Double>, val lang: Lang, val num: String)

    private fun save(ctx: Context, s: Settings) {
        val codes = CalcPad.codes(s)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("main", s.currency)
            .putString("codes", codes.joinToString(","))
            .putString("rates", codes.joinToString(",") { "$it=${s.rates[it]}" })
            .putString("lang", s.language.name)
            .putString("num", app.simplewallet.core.Region.numStyle(s))
            .apply()
    }

    private fun cache(ctx: Context): Cache? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val main = p.getString("main", null) ?: return null
        val codes = p.getString("codes", "").orEmpty().split(',').filter { it.isNotBlank() }
        val rates = p.getString("rates", "").orEmpty().split(',').mapNotNull { e ->
            val (k, v) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            v.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }?.let { k to it }
        }.toMap()
        val lang = try { Lang.valueOf(p.getString("lang", "EN") ?: "EN") } catch (e: Exception) { Lang.EN }
        return Cache(main, codes.filter { it in rates }, rates, lang, p.getString("num", "de") ?: "de")
    }

    private fun state(ctx: Context): CalcPad.State {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return CalcPad.State(p.getString("input", "").orEmpty(), p.getString("code", null), p.getBoolean("fromMain", false))
    }

    private fun keep(ctx: Context, st: CalcPad.State) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("input", st.input).putString("code", st.code).putBoolean("fromMain", st.fromMain).apply()
    }

    /** From Widget.draw: [s] null means no wallet yet. */
    fun draw(ctx: Context, s: Settings?) {
        if (!placed(ctx)) return
        if (s == null || !s.setupDone) {
            MoreWidgets.put(ctx, CalcWidget::class.java, listOf(SizeF(40f, 40f) to { MoreWidgets.message(ctx, tr("Calculator"), tr("Open the app to start")) }))
            return
        }
        save(ctx, s)
        render(ctx)
    }

    /** A key was tapped. */
    fun press(ctx: Context, key: String) {
        val c = cache(ctx) ?: return
        keep(ctx, CalcPad.press(CalcPad.fix(state(ctx), c.codes), key))
        render(ctx)
    }

    private fun render(ctx: Context) {
        val c = cache(ctx) ?: return
        Tr.lang = c.lang
        Money.numStyle = c.num
        Money.currency = Currency.of(c.main)
        if (c.codes.isEmpty()) {
            MoreWidgets.put(ctx, CalcWidget::class.java, listOf(SizeF(40f, 40f) to { MoreWidgets.message(ctx, tr("Calculator"), tr("No other currency yet"), QuickAdd.CALC) }))
            return
        }
        val st = CalcPad.fix(state(ctx), c.codes)
        MoreWidgets.put(ctx, CalcWidget::class.java, listOf(
            // 4 cells wide, 2 rows: one pill beside the display (a tap moves to the next currency), so the display keeps its room.
            SizeF(200f, 110f) to { views(ctx, c, st, R.layout.widget_calc_wide, tall = false, pills = 1) },
            SizeF(250f, 110f) to { views(ctx, c, st, R.layout.widget_calc_wide, tall = false, pills = 3) },
            SizeF(200f, 190f) to { views(ctx, c, st, R.layout.widget_calc_tall, tall = true, pills = 3) }
        ))
    }

    private fun keyPi(ctx: Context, k: String): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, ("calc:$k").hashCode(),
            Intent(ctx, CalcWidget::class.java).setAction(CalcWidget.KEY).setData(Uri.parse("swcalc://key/" + Uri.encode(k))).putExtra("key", k),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun views(ctx: Context, c: Cache, st: CalcPad.State, layout: Int, tall: Boolean, pills: Int): RemoteViews = RemoteViews(ctx.packageName, layout).apply {
        val code = st.code ?: c.codes.first()
        val rate = c.rates[code] ?: 1.0
        val from = Currency.of(CalcPad.from(st, c.main))
        val to = Currency.of(CalcPad.to(st, c.main))
        // Display: what you type, big; under it the other currency (the rate while nothing is typed).
        setTextViewText(R.id.calc_in, CalcPad.shownInput(st, from))
        val typed = CalcPad.typed(st)
        setTextViewText(R.id.calc_out,
            if (typed == 0L) Money.format(100, Rounding.EXACT, from) + " = " + Money.format(CalcPad.result(st.copy(input = "1"), rate), Rounding.EXACT, to)
            else "= " + Money.format(CalcPad.result(st, rate), Rounding.EXACT, to))
        setOnClickPendingIntent(R.id.calc_display, QuickAdd.pendingIntent(ctx, QuickAdd.CALC))
        // Pills: the currencies with a rate (trip currency first); the picked one filled.
        val shown = if (pills == 1) listOf(code) else c.codes
        listOf(R.id.calc_pill1, R.id.calc_pill2, R.id.calc_pill3).forEachIndexed { i, id ->
            val k = shown.getOrNull(i)
            if (k == null) { setViewVisibility(id, View.GONE); return@forEachIndexed }
            setViewVisibility(id, View.VISIBLE)
            setTextViewText(id, k)
            val on = k == code
            setInt(id, "setBackgroundResource", if (on) R.drawable.widget_pill_on_bg else R.drawable.widget_pill_bg)
            setTextColor(id, ctx.getColor(if (on) R.color.widget_acc_ink else R.color.widget_muted))
            val next = if (pills == 1) c.codes[(c.codes.indexOf(k) + 1) % c.codes.size] else k
            setOnClickPendingIntent(id, keyPi(ctx, "cur:$next"))
        }
        val keys = mutableListOf(
            R.id.calc_k_0 to "0", R.id.calc_k_1 to "1", R.id.calc_k_2 to "2", R.id.calc_k_3 to "3", R.id.calc_k_4 to "4",
            R.id.calc_k_5 to "5", R.id.calc_k_6 to "6", R.id.calc_k_7 to "7", R.id.calc_k_8 to "8", R.id.calc_k_9 to "9",
            R.id.calc_k_comma to ",", R.id.calc_k_back to "<", R.id.calc_k_swap to "swap"
        )
        if (tall) keys += listOf(R.id.calc_k_clear to "C", R.id.calc_k_dz to "00")
        keys.forEach { (id, k) -> setOnClickPendingIntent(id, keyPi(ctx, k)) }
        setTextViewText(R.id.calc_k_comma, from.decimal.toString())
        setContentDescription(R.id.calc_k_back, tr("Delete"))
        setContentDescription(R.id.calc_k_swap, tr("Swap currencies"))
        // ✓ opens + with the amount and currency filled in (pick 5A).
        setContentDescription(R.id.calc_k_ok, tr("Log as spending"))
        setOnClickPendingIntent(R.id.calc_k_ok, QuickAdd.pendingIntent(ctx, QuickAdd.log(typed, from.code)))
    }
}
