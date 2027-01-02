package app.simplewallet.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Goals
import app.simplewallet.core.Ledger
import app.simplewallet.core.LimitMode
import java.time.YearMonth

@Composable
fun BudgetScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val current = l.curMonth
    val months = l.monthsWithData(current)
    val month = ui.budgetMonth?.takeIf { it in months } ?: current
    val idx = months.indexOf(month)
    val isNow = month == current
    val st = l.monthStats(month)
    // Counting recurring was turned on by the 14 Dec update: ask once about the limit (pick 2A).
    LaunchedEffect(d.settings.limitRecAsk) { if (d.settings.limitRecAsk && vm.confirm == null) askRaiseLimit(vm) }
    val recItems = l.recurringOut(month)
    val inItems = l.moneyInItems(month)

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(pageScroll(ui))
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // A swipe on this line changes the month too (25 Dec pick 100 A); the arrows stay.
        val monthEarlier: (() -> Unit)? = if (ui.budgetView == 1 && ui.calMode == 1) ({ ui.calMonth = (ui.calMonth ?: current).minusMonths(1); ui.calPicked = null }) else if (ui.budgetView != 1 && idx > 0) ({ ui.budgetMonth = months[idx - 1] }) else null
        val monthLater: (() -> Unit)? = if (ui.budgetView == 1 && ui.calMode == 1) ({ ui.calMonth = (ui.calMonth ?: current).plusMonths(1); ui.calPicked = null }) else if (ui.budgetView != 1 && !isNow) ({ ui.budgetMonth = months[idx + 1] }) else null
        val byMonth = ui.budgetView != 1 || ui.calMode == 1
        Row(Modifier.fillMaxWidth().then(if (byMonth) Modifier.flick(monthLater, monthEarlier) else Modifier).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Back to today from anywhere in the calendar (25 Dec pick 85 A).
            val thisMonth = YearMonth.from(vm.today)
            val away = ui.budgetView == 1 && (ui.calendarDay(vm.today) != null || when (ui.calMode) {
                1 -> ui.calMonth.let { it != null && it != thisMonth }
                2 -> ui.calYear.let { it != null && it != vm.today.year }
                3 -> ui.calWeek.let { it != null && (vm.today < it || vm.today > it.plusDays(6)) }
                else -> false
            })
            Box(Modifier.weight(1f)) { FitLine(tr("Budget"), num(24.sp, FontWeight.SemiBold, p.text)) }
            // Beside "Today" there is no room for the eye.
            if (!away) Box(Modifier.padding(start = 6.dp, end = 6.dp)) { EyeButton(vm) }
            if (away) Box(Modifier.padding(end = 8.dp)) { Pill(tr("Today"), true) { ui.calMonth = null; ui.calDay = null; ui.calWeek = null; ui.calYear = null; ui.calPicked = if (ui.calMode == 1) vm.today else null } }
            if (ui.budgetView == 1 && ui.calMode == 1) {
                // The calendar's month sits in the same place; it can go further back and ahead.
                val m = ui.calMonth ?: YearMonth.from(vm.today)
                MonthPill(if (m.year == vm.today.year) monthName(m) else "${monthName(m)} ${m.year}", monthEarlier, monthLater)
            }
            if (ui.budgetView != 1) MonthPill(if (month.year == current.year) monthName(month) else "${monthName(month)} ${month.year}", monthEarlier, monthLater)
        }

        // List (the budget), Chart (spending donut) or Calendar (past and coming money by day, month and year).
        // List and Chart share the month picker above; Calendar pages on its own.
        Segmented(listOf(0 to tr("List"), 2 to tr("Chart"), 1 to tr("Calendar")), ui.budgetView, { ui.budgetView = it })
        if (ui.budgetView == 1) {
            MoneyCalendarView(vm, ui, fmt)
            return@Column
        }
        if (ui.budgetView == 2) {
            SpendingDonut(vm, ui, fmt, month, l)
            return@Column
        }

        // A month that starts on payday (or another day): which days it covers.
        if (l.period.custom) EvenText(shortDate(l.period.start(month)) + " – " + shortDate(l.period.end(month)), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))

        if (!isNow) {
            Card {
                EvenText(tr("%1\$s is closed", monthName(month)), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Gap(6.dp)
                if (st.limitCents > 0) LimitSum(st, fmt) else SumLine(tr("Everyday spending"), fmt.small(st.spentCents), p.text)
                Gap(4.dp)
                EvenText(tr("With the limit you had then.") + (if (st.savedCents != 0L) " " + tr("Saved: %1\$s", fmt.small(st.savedCents)) else ""), color = p.muted, fontSize = 12.sp)
            }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val spent = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
                    if (spent.isEmpty()) EvenText(tr("No spending logged in %1\$s.", monthName(month)), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                    spent.forEachIndexed { i, c ->
                        if (i > 0) Divider()
                        // Tap: the entries behind this row, for the month shown.
                        Row(Modifier.fillMaxWidth().tap { ui.showEntries(categoryEntries(l, c.category, month)) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val col = p.cat(c.category.color)
                            Chip(catIcon(c.category), col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp, 11.dp)
                            Text(c.category.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(fmt.small(c.spentCents), style = num(15.sp, FontWeight.SemiBold, p.text))
                            LineIcon("chevron", p.muted, 14.dp)
                        }
                    }
                    RecurringByCategory(l, st, recItems, vm.today, fmt) { openMonthItem(ui, l, it, false) }
                }
            }
            MoneyInCard(l, inItems, vm.today, fmt, { openMonthItem(ui, l, it, true) }, app.simplewallet.core.Stocks.soldIn(l, month))
            MonthSumCard(month, st, inItems, fmt, month == l.curMonth)
            return@Column
        }

        // ---- this month ----
        // The card counts from a fresh start on (28 Dec pick 1A); the list below keeps the whole month (4A).
        val bs = l.barStats
        val fresh = app.simplewallet.core.Fresh.of(l)
        val over = bs.over
        val frac = if (bs.limitCents > 0) (bs.leftCents.toFloat() / bs.wholeCents).coerceIn(0f, 1f) else 0f
        val drain by animateFloatAsState(frac, tween(600), label = "drain")
        val limitLabel = if (d.settings.travelMode) tr("Travel mode") else if (d.settings.limitMode == LimitMode.KEEP) tr("Keep at least") else tr("Limit")
        val limitValue = if (d.settings.travelMode) tr("All money") else if (d.settings.limitMode == LimitMode.KEEP) fmt.plain(app.simplewallet.core.KeepSaving.shown(l)) else fmt.plain(st.limitCents)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (over) p.overSoft else p.surface)
                .then(if (over) Modifier.border(1.5.dp, p.over, RoundedCornerShape(20.dp)) else if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(20.dp)) else Modifier)
                .tap { ui.entry = Entry.Limit }.padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(if (over) tr("Over budget by") else if (l.period.custom) tr("Left until %1\$s", shortDate(l.period.end(month))) else tr("Left this month"), color = if (over) p.over else p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (fresh != null || app.simplewallet.core.Fresh.useful(l)) SmallIconButton("restart", tr("Fresh start")) { askFresh(vm, ui, fmt) }
                SmallIconButton("pencil", tr("Change the limit")) { ui.entry = Entry.Limit }
            }
            val big = fmt.small(if (over) -bs.leftCents else bs.leftCents)
            Box(Modifier.tap { ui.sum = SumAsk(app.simplewallet.core.Sums.Of.LEFT, month) }) { FitLine(big, num(fitSize(big, 40.sp, 10), FontWeight.SemiBold, if (over) p.over else p.text)) }
            Gap(14.dp)
            val recAll = bs.recurringCents + bs.recurringDueCents
            // Recurring counted (pick 1B): the bar shows recurring (paid, striped = still due) and everyday spending before what is left.
            val split = bs.countsRecurring && recAll > 0
            if (over) Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).border(2.dp, p.over, CircleShape))
            else if (split) SplitBar(bs, d.settings, drain)
            else if (bs.asideCents > 0) {
                SavedBar(drain, bs.asideCents.toFloat() / bs.wholeCents.coerceAtLeast(1), 12.dp)
                Gap(8.dp)
                SavedLegend(bs, fmt)
            }
            else ProgressBar(drain, p.acc, p.track, height = 12.dp)
            Gap(10.dp)
            val spentText = fmt.small(bs.spentCents) + if (split) " + " + fmt.small(recAll) + " ↻" else ""
            // Every month goals (main currency), added into one "saved this month" number between Spent and Keeping.
            val monthlyGoals = d.goals.filter { it.monthly && Goals.currencyOf(l, it) == null }
            // "Keep at least": two small stats, label above the number (fits in German on small phones).
            // Recurring counted makes "Spent" long: label above the number too, so the limit keeps its place.
            if (monthlyGoals.isEmpty() && (split || d.settings.limitMode == LimitMode.KEEP) && !d.settings.travelMode) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(tr("Spent"), spentText, p.text, Modifier.weight(1f), 14.sp)
                Stat(limitLabel, limitValue, p.text, Modifier.weight(1f), 14.sp, Alignment.End)
            } else if (monthlyGoals.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Spent "), color = p.muted, fontSize = 14.sp)
                Text(spentText, style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
                Text("${limitLabel} ", color = p.muted, fontSize = 14.sp)
                Text(limitValue, style = num(14.sp, FontWeight.SemiBold, p.text))
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val saved = monthlyGoals.sumOf { Goals.progress(l, it) }
                val target = monthlyGoals.sumOf { it.targetCents }
                Stat(tr("Spent"), spentText, p.text, Modifier.weight(1f), 14.sp)
                Stat(tr("Saved this month"), tr("%1\$s of %2\$s", fmt.small(saved), fmt.small(target)), if (target > 0 && saved >= target) p.pos else p.text, Modifier.weight(1.5f), 14.sp, Alignment.CenterHorizontally)
                Stat(limitLabel, limitValue, p.text, Modifier.weight(1f), 14.sp, Alignment.End)
            }
            // What "Keep at least" is made of, once money is set aside (28 Dec pick 5B).
            if (!d.settings.travelMode) keepMadeOf(l, fmt)?.let { Gap(8.dp); EvenText(it, color = if (over) p.over else p.muted, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()) }
            // Whether recurring payments come off what is left ("Spend up to" only; switch in Settings).
            if (split) {
                Gap(8.dp)
                SplitLegend(bs, d.settings, fmt, over)
            } else if (fresh == null && recAll > 0 && d.settings.limitMode == LimitMode.SPEND && !d.settings.travelMode) {
                Gap(6.dp)
                EvenText(tr("Recurring %1\$s not counted · change in Settings", fmt.small(recAll)), color = if (over) p.over else p.muted, fontSize = 12.sp)
            }
            if (fresh != null) { Gap(4.dp); FreshLine(l, fresh, fmt) { ui.fresh = FreshAsk.SEE } }
        }

        SectionLabel(tr("Spending by category")) { TextButtonSmall(tr("Edit limits")) { ui.page = Page.CATEGORIES } }
        if (fresh != null) EvenText(tr("Whole %1\$s", monthName(month)), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val withLimit = st.byCategory.filter { it.limitCents > 0 }
                val noLimit = st.byCategory.filter { it.limitCents == 0L && it.spentCents != 0L }
                if (withLimit.isEmpty() && noLimit.isEmpty()) EvenText(tr("No category limits yet. Tap Edit limits to add some."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                // "Spent of limit" sits beside each bar in one column as wide as the widest of them, so every bar has the same length.
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val density = androidx.compose.ui.platform.LocalDensity.current
                val ofStyle = num(12.sp, FontWeight.Normal)
                val ofWidth = withLimit.maxOfOrNull { c -> measurer.measure(spentOf(c, fmt), ofStyle).size.width }?.let { with(density) { it.toDp() + 1.dp } } ?: 0.dp
                (withLimit + noLimit).forEachIndexed { i, c ->
                    if (i > 0) Divider()
                    // Tap: the entries behind this bar, for the month shown.
                    Box(Modifier.tap { ui.showEntries(categoryEntries(l, c.category, month)) }) { CategoryBar(c, fmt, ofWidth) }
                }
                RecurringByCategory(l, st, recItems, vm.today, fmt) { openMonthItem(ui, l, it, false) }
            }
        }
        MoneyInCard(l, inItems, vm.today, fmt, { openMonthItem(ui, l, it, true) }, app.simplewallet.core.Stocks.soldIn(l, month))
        MonthSumCard(month, st, inItems, fmt, month == l.curMonth)
    }
}

@Composable
internal fun Stat(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 18.sp, align: Alignment.Horizontal = Alignment.Start) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = align) {
        WholeWordText(label, color = P.muted, fontSize = 12.sp, textAlign = when (align) { Alignment.CenterHorizontally -> TextAlign.Center; Alignment.End -> TextAlign.End; else -> null })
        FitLine(value, num(size, FontWeight.SemiBold, color))
    }
}

private fun spentOf(c: Ledger.CatSpend, fmt: Fmt): String =
    if (c.countedCents > 0) tr("%1\$s of %2\$s", fmt.small(c.countedCents), fmt.plain(c.limitCents)) else tr("limit %1\$s", fmt.plain(c.limitCents))

/** One category in two lines: name and what's left, then the bar with "spent of limit" in a column of [ofWidth] (14 Dec "less space" pick 5A). */
@Composable
private fun CategoryBar(c: Ledger.CatSpend, fmt: Fmt, ofWidth: androidx.compose.ui.unit.Dp) {
    val p = P
    val col = p.cat(c.category.color)
    val lim = c.limitCents
    // Its bills count in the limit (25 Dec pick 53 A); without a limit the row shows everyday spending only.
    val all = if (lim > 0) c.countedCents else c.spentCents
    // Below 0: money back this month for an earlier purchase (audit 4 pick 15A).
    val refund = all < 0
    val sp = maxOf(0L, all)
    val over = lim > 0 && sp > lim
    val near = lim > 0 && !over && sp * 100 >= lim * 85
    val w by animateFloatAsState(if (lim == 0L) 0f else if (over) 1f else (lim - sp).toFloat() / lim, tween(500), label = "cat")
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(catIcon(c.category), col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp, 11.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(c.category.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (near) Box(Modifier.size(7.dp).clip(CircleShape).background(p.over))
                val right = when {
                    refund -> tr("refund %1\$s", "−" + fmt.small(-all))
                    lim == 0L -> fmt.small(sp)
                    over -> fmt.small(sp - lim) + tr(" over")
                    sp == 0L -> tr("Nothing yet")
                    else -> fmt.small(lim - sp) + tr(" left")
                }
                Text(right, style = num(if (lim == 0L) 15.sp else 14.sp, FontWeight.SemiBold, if (over) p.over else if (refund) p.pos else p.text), maxLines = 1, softWrap = false)
            }
            if (lim > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    ProgressBar(w, if (over) p.over else col, p.track, height = 6.dp)
                    // The bills as the paler part at the end of what is used up.
                    if (!over && c.billsCents > 0) Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth((c.billsCents.toFloat() / lim).coerceIn(0f, 1f - w)).height(6.dp).clip(CircleShape).background(col.copy(alpha = 0.4f)))
                }
                Text(spentOf(c, fmt), style = num(12.sp, FontWeight.Normal, p.muted), maxLines = 1, softWrap = false, textAlign = TextAlign.End, modifier = Modifier.width(ofWidth))
            } else EvenText(tr("No limit"), color = p.muted, fontSize = 12.sp)
            if (lim > 0) listOfNotNull(
                if (c.billsCents > 0) (if (c.spentCents > 0) fmt.small(c.spentCents) + " + " else "") + fmt.small(c.billsCents) + " ↻" else null,
                if (c.carriedCents > 0) tr("%1\$s left from last month is in it", fmt.small(c.carriedCents)) else null
            ).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp) }
        }
        LineIcon("chevron", p.muted, 14.dp)
    }
}

/** Budget bar colours from Settings › Customise › Colours (0 = grey for the everyday part). */
@Composable
internal fun barRecColor(s: app.simplewallet.core.Settings): androidx.compose.ui.graphics.Color = P.cat(s.barRecColor.takeIf { it != 0L } ?: app.simplewallet.core.BAR_REC_DEFAULT)

@Composable
internal fun barSpentColor(s: app.simplewallet.core.Settings): androidx.compose.ui.graphics.Color = if (s.barSpentColor == 0L) P.muted else P.cat(s.barSpentColor)

/**
 * The limit as one bar (14 Dec pick 1B): recurring paid, recurring still due (striped), everyday spending, then
 * what is left in the accent colour. [left] is the left fraction (animated).
 */
@Composable
internal fun SplitBar(st: Ledger.MonthStats, s: app.simplewallet.core.Settings, left: Float) {
    val p = P
    val rec = barRecColor(s)
    val spent = barSpentColor(s)
    val acc = p.acc
    val lim = st.limitCents.coerceAtLeast(1).toFloat()
    val paidF = (st.recurringCents / lim).coerceIn(0f, 1f)
    val dueF = (st.recurringDueCents / lim).coerceIn(0f, 1f - paidF)
    val spentF = (st.spentCents / lim).coerceIn(0f, 1f - paidF - dueF)
    val leftF = left.coerceIn(0f, 1f - paidF - dueF - spentF)
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.track)) {
        val w = size.width
        val h = size.height
        val gap = 2.dp.toPx()
        var x = 0f
        fun part(f: Float, draw: (Float, Float) -> Unit) {
            if (f <= 0f) return
            val pw = (f * w - gap).coerceAtLeast(1f)
            draw(x, pw)
            x += f * w
        }
        part(paidF) { x0, pw -> drawRect(rec, androidx.compose.ui.geometry.Offset(x0, 0f), androidx.compose.ui.geometry.Size(pw, h)) }
        part(dueF) { x0, pw ->
            drawRect(rec.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(x0, 0f), androidx.compose.ui.geometry.Size(pw, h))
            clipRect(x0, 0f, x0 + pw, h) {
                val step = 6.dp.toPx()
                var sx = x0 - h
                while (sx < x0 + pw) {
                    drawLine(rec, androidx.compose.ui.geometry.Offset(sx, h), androidx.compose.ui.geometry.Offset(sx + h, 0f), strokeWidth = 3.dp.toPx())
                    sx += step
                }
            }
        }
        part(spentF) { x0, pw -> drawRect(spent, androidx.compose.ui.geometry.Offset(x0, 0f), androidx.compose.ui.geometry.Size(pw, h)) }
        if (leftF > 0f) drawRect(acc, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size((leftF * w).coerceAtMost(w - x), h))
    }
}

/** Under the split bar: which colour is which, and how much recurring is still due. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SplitLegend(st: Ledger.MonthStats, s: app.simplewallet.core.Settings, fmt: Fmt, over: Boolean) {
    val p = P
    val muted = if (over) p.over else p.muted
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(barRecColor(s)))
            Text(tr("Recurring %1\$s", fmt.small(st.recurringCents + st.recurringDueCents)), color = muted, fontSize = 12.sp, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(barSpentColor(s)))
            Text(tr("Everyday %1\$s", fmt.small(st.spentCents)), color = muted, fontSize = 12.sp, maxLines = 1)
        }
    }
    if (st.recurringDueCents > 0) EvenText(tr("Striped: %1\$s recurring still due", fmt.small(st.recurringDueCents)), color = muted, fontSize = 12.sp)
}

/**
 * Counting recurring payments in the limit just got turned on (14 Dec pick 2A): offer once to raise the limit by
 * this month's recurring payments, so the switch doesn't suddenly put you over.
 */
fun askRaiseLimit(vm: WalletViewModel) {
    val d = vm.data
    val s = d.settings
    val done = { if (vm.data.settings.limitRecAsk) vm.update(undoable = false) { it.copy(settings = it.settings.copy(limitRecAsk = false)) } }
    if (s.limitMode != LimitMode.SPEND || !s.limitCountsRecurring || s.travelMode) { done(); return }
    // The budget month, and amounts hidden when Hide amounts is on (audit ARC-007).
    val st = vm.ledger.monthStats(vm.ledger.curMonth)
    val rec = st.recurringCents + st.recurringDueCents
    if (rec <= 0) { done(); return }
    val lim = s.monthlyLimitCents
    val after = lim - st.spentCents - rec
    val raised = lim + rec
    val hide = s.hideAmounts
    fun mf(c: Long): String = maskAmounts(app.simplewallet.core.Money.format(c), hide)
    vm.choose(
        tr("Count recurring in your limit?"),
        tr("Your recurring payments come to %1\$s this month.", mf(rec)) + " " +
            (if (after < 0) tr("With your limit of %1\$s you would be %2\$s over right now.", mf(lim), mf(-after))
            else tr("With your limit of %1\$s you would have %2\$s left.", mf(lim), mf(after))),
        tr("Raise limit to %1\$s", mf(raised)),
        tr("Keep %1\$s", mf(lim)),
        onNo = done
    ) {
        vm.update(tr("Limit is now %1\$s", mf(raised))) { it.copy(settings = it.settings.copy(monthlyLimitCents = raised, limitRecAsk = false)) }
    }
}

/** The month with ‹ and ›, at the top right of Budget in List, Chart and Calendar. A null side is greyed out. */
@Composable
private fun MonthPill(name: String, earlier: (() -> Unit)?, later: (() -> Unit)?) {
    val p = P
    Row(Modifier.clip(CircleShape).background(p.surface), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).alpha(if (earlier != null) 1f else 0.3f).tap { earlier?.invoke() }.semanticsLabel(tr("Earlier month")), contentAlignment = Alignment.Center) { LineIcon("back", p.text, 16.dp) }
        Text(name, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.widthIn(min = 76.dp))
        Box(Modifier.size(48.dp).alpha(if (later != null) 1f else 0.3f).tap { later?.invoke() }.semanticsLabel(tr("Later month")), contentAlignment = Alignment.Center) { LineIcon("chevron", p.text, 16.dp) }
    }
}
