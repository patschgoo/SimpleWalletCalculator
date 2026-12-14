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
    val current = YearMonth.from(vm.today)
    val months = l.monthsWithData(current)
    val month = ui.budgetMonth?.takeIf { it in months } ?: current
    val idx = months.indexOf(month)
    val isNow = month == current
    val st = l.monthStats(month)
    val recItems = l.recurringOut(month)
    val inItems = l.moneyInItems(month)
    val openIn = { ui.showEntries(EntryFilter(tr("Money in") + " · " + monthName(month), txIds = l.booked.filter { it.kind == app.simplewallet.core.TxKind.IN && !l.isRefund(it) && l.inMonth(it, month) }.map { it.id }.toSet())) }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            EvenText(tr("Budget"), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (ui.budgetView != 1) Row(Modifier.clip(CircleShape).background(p.surface), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).alpha(if (idx > 0) 1f else 0.3f).tap { if (idx > 0) ui.budgetMonth = months[idx - 1] }.semanticsLabel(tr("Earlier month")), contentAlignment = Alignment.Center) { LineIcon("back", p.text, 16.dp) }
                Text(if (month.year == current.year) monthName(month) else "${monthName(month)} ${month.year}", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(112.dp))
                Box(Modifier.size(48.dp).alpha(if (!isNow) 1f else 0.3f).tap { if (!isNow) ui.budgetMonth = months[idx + 1] }.semanticsLabel(tr("Later month")), contentAlignment = Alignment.Center) { LineIcon("chevron", p.text, 16.dp) }
            }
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

        if (!isNow) {
            Card {
                EvenText(tr("%1\$s is closed · read only", monthName(month)), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(tr("Spent"), fmt.small(st.spentCents), p.text, Modifier.weight(1f), 14.sp)
                    Stat(tr("Limit"), fmt.plain(st.limitCents), p.text, Modifier.weight(1f), 14.sp)
                    Stat(tr("Saved"), fmt.small(st.savedCents), p.pos, Modifier.weight(1f), 14.sp)
                }
                Gap(10.dp)
                val diff = st.leftCents
                EvenText(if (diff >= 0) tr("Stayed %1\$s under the limit", fmt.small(diff)) else tr("Went %1\$s over the limit", fmt.small(-diff)), color = if (diff >= 0) p.pos else p.over, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                EvenText(tr("Uses today's limit. Recurring payments: %1\$s · Income: %2\$s", fmt.small(st.billsCents), fmt.small(st.incomeCents)) +
                    (if (st.otherInCents > 0) tr(" · Other money in: %1\$s", fmt.small(st.otherInCents)) else ""), color = p.muted, fontSize = 12.sp)
            }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val spent = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
                    if (spent.isEmpty()) EvenText(tr("No spending logged in %1\$s.", monthName(month)), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                    spent.forEachIndexed { i, c ->
                        if (i > 0) Divider()
                        // Tap: the entries behind this row, for the month shown.
                        Row(Modifier.fillMaxWidth().tap { ui.showEntries(EntryFilter(c.category.name + " · " + monthName(month), categoryId = c.category.id, from = month.atDay(1), to = month.atEndOfMonth())) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val col = p.cat(c.category.color)
                            Chip(catIcon(c.category), col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp, 11.dp)
                            Text(c.category.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(fmt.small(c.spentCents), style = num(15.sp, FontWeight.SemiBold, p.text))
                        }
                    }
                    RecurringByCategory(l, st, recItems, vm.today, fmt) { openRecurring(ui, d.settings) }
                }
            }
            MoneyInCard(l, inItems, vm.today, fmt, openIn, app.simplewallet.core.Stocks.soldIn(l, month))
            MonthSumCard(month, st, inItems, fmt)
            return@Column
        }

        // ---- this month ----
        val over = st.over
        val frac = if (st.limitCents > 0) (st.leftCents.toFloat() / st.limitCents).coerceIn(0f, 1f) else 0f
        val drain by animateFloatAsState(frac, tween(600), label = "drain")
        val limitLabel = if (d.settings.travelMode) tr("Travel mode") else if (d.settings.limitMode == LimitMode.KEEP) tr("Keep at least") else tr("Limit")
        val limitValue = if (d.settings.travelMode) tr("All money") else if (d.settings.limitMode == LimitMode.KEEP) fmt.plain(d.settings.keepCents) else fmt.plain(st.limitCents)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (over) p.overSoft else p.surface)
                .then(if (over) Modifier.border(1.5.dp, p.over, RoundedCornerShape(20.dp)) else if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(20.dp)) else Modifier)
                .tap { ui.entry = Entry.Limit }.padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(if (over) tr("Over budget by") else tr("Left this month"), color = if (over) p.over else p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                SmallIconButton("pencil", tr("Change the limit")) { ui.entry = Entry.Limit }
            }
            val big = fmt.small(if (over) -st.leftCents else st.leftCents)
            FitLine(big, num(fitSize(big, 40.sp, 10), FontWeight.SemiBold, if (over) p.over else p.text))
            Gap(14.dp)
            if (over) Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).border(2.dp, p.over, CircleShape))
            else ProgressBar(drain, p.acc, p.track, height = 12.dp)
            Gap(10.dp)
            val spentText = fmt.small(st.spentCents) + if (st.countsRecurring && st.recurringCents + st.recurringDueCents > 0) " + " + fmt.small(st.recurringCents + st.recurringDueCents) + " ↻" else ""
            // Every month goals (main currency), added into one "saved this month" number between Spent and Keeping.
            val monthlyGoals = d.goals.filter { it.monthly && Goals.currencyOf(l, it) == null }
            // "Keep at least": two small stats, label above the number (fits in German on small phones).
            if (monthlyGoals.isEmpty() && d.settings.limitMode == LimitMode.KEEP && !d.settings.travelMode) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            // Whether recurring payments come off what is left ("Spend up to" only; switch in Settings).
            val recAll = st.recurringCents + st.recurringDueCents
            if (recAll > 0 && d.settings.limitMode == LimitMode.SPEND && !d.settings.travelMode) {
                Gap(6.dp)
                EvenText(
                    if (st.countsRecurring) (if (st.recurringDueCents > 0) tr("Recurring counted · %1\$s of it still due", fmt.small(st.recurringDueCents)) else tr("Recurring counted"))
                    else tr("Recurring %1\$s not counted · change in Settings", fmt.small(recAll)),
                    color = if (over) p.over else p.muted, fontSize = 12.sp
                )
            }
        }

        SectionLabel(tr("Spending by category")) { TextButtonSmall(tr("Edit limits")) { ui.page = Page.CATEGORIES } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val withLimit = st.byCategory.filter { it.category.limitCents > 0 }
                val noLimit = st.byCategory.filter { it.category.limitCents == 0L && it.spentCents > 0 }
                if (withLimit.isEmpty() && noLimit.isEmpty()) EvenText(tr("No category limits yet. Tap Edit limits to add some."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                // "Spent of limit" sits beside each bar in one column as wide as the widest of them, so every bar has the same length.
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val density = androidx.compose.ui.platform.LocalDensity.current
                val ofStyle = num(12.sp, FontWeight.Normal)
                val ofWidth = withLimit.maxOfOrNull { c -> measurer.measure(spentOf(c, fmt), ofStyle).size.width }?.let { with(density) { it.toDp() + 1.dp } } ?: 0.dp
                (withLimit + noLimit).forEachIndexed { i, c ->
                    if (i > 0) Divider()
                    // Tap: the entries behind this bar, for the month shown.
                    Box(Modifier.tap { ui.showEntries(EntryFilter(c.category.name + " · " + monthName(month), categoryId = c.category.id, from = month.atDay(1), to = month.atEndOfMonth())) }) { CategoryBar(c, fmt, ofWidth) }
                }
                RecurringByCategory(l, st, recItems, vm.today, fmt) { openRecurring(ui, d.settings) }
            }
        }
        MoneyInCard(l, inItems, vm.today, fmt, openIn, app.simplewallet.core.Stocks.soldIn(l, month))
        MonthSumCard(month, st, inItems, fmt)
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
    if (c.spentCents > 0) tr("%1\$s of %2\$s", fmt.small(c.spentCents), fmt.plain(c.category.limitCents)) else tr("limit %1\$s", fmt.plain(c.category.limitCents))

/** One category in two lines: name and what's left, then the bar with "spent of limit" in a column of [ofWidth] (14 Dec "less space" pick 5A). */
@Composable
private fun CategoryBar(c: Ledger.CatSpend, fmt: Fmt, ofWidth: androidx.compose.ui.unit.Dp) {
    val p = P
    val col = p.cat(c.category.color)
    val lim = c.category.limitCents
    val sp = c.spentCents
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
                    lim == 0L -> fmt.small(sp)
                    over -> fmt.small(sp - lim) + tr(" over")
                    sp == 0L -> tr("Nothing yet")
                    else -> fmt.small(lim - sp) + tr(" left")
                }
                Text(right, style = num(if (lim == 0L) 15.sp else 14.sp, FontWeight.SemiBold, if (over) p.over else p.text), maxLines = 1, softWrap = false)
            }
            if (lim > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { ProgressBar(w, if (over) p.over else col, p.track, height = 6.dp) }
                Text(spentOf(c, fmt), style = num(12.sp, FontWeight.Normal, p.muted), maxLines = 1, softWrap = false, textAlign = TextAlign.End, modifier = Modifier.width(ofWidth))
            } else EvenText(tr("No limit"), color = p.muted, fontSize = 12.sp)
        }
    }
}
