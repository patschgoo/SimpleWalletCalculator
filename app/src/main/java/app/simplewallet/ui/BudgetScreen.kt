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
import app.simplewallet.core.Ledger
import app.simplewallet.core.LimitMode
import java.time.YearMonth

@Composable
fun BudgetScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = Ledger(d)
    val current = YearMonth.from(vm.today)
    val months = l.monthsWithData(current)
    val month = ui.budgetMonth?.takeIf { it in months } ?: current
    val idx = months.indexOf(month)
    val isNow = month == current
    val st = l.monthStats(month)

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Budget"), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (ui.budgetView == 0) Row(Modifier.clip(CircleShape).background(p.surface), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).alpha(if (idx > 0) 1f else 0.3f).tap { if (idx > 0) ui.budgetMonth = months[idx - 1] }.semanticsLabel(tr("Earlier month")), contentAlignment = Alignment.Center) { LineIcon("back", p.text, 16.dp) }
                Text(if (month.year == current.year) monthName(month) else "${monthName(month)} ${month.year}", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(112.dp))
                Box(Modifier.size(48.dp).alpha(if (!isNow) 1f else 0.3f).tap { if (!isNow) ui.budgetMonth = months[idx + 1] }.semanticsLabel(tr("Later month")), contentAlignment = Alignment.Center) { LineIcon("chevron", p.text, 16.dp) }
            }
        }

        // List (the budget as today) or Calendar (past and coming money by day, month and year).
        Segmented(listOf(0 to tr("List"), 1 to tr("Calendar"), 2 to tr("Charts")), ui.budgetView, { ui.budgetView = it })
        if (ui.budgetView == 1) {
            MoneyCalendarView(vm, ui, fmt)
            return@Column
        }
        if (ui.budgetView == 2) {
            SpendingDonut(vm, ui, fmt)
            return@Column
        }

        if (!isNow) {
            Card {
                Text(tr("%1\$s is closed · read only", monthName(month)), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(tr("Spent"), fmt.small(st.spentCents), p.text, Modifier.weight(1f), 14.sp)
                    Stat(tr("Limit"), fmt.plain(st.limitCents), p.text, Modifier.weight(1f), 14.sp)
                    Stat(tr("Saved"), fmt.small(st.savedCents), p.pos, Modifier.weight(1f), 14.sp)
                }
                Gap(10.dp)
                val diff = st.leftCents
                Text(if (diff >= 0) tr("Stayed %1\$s under the limit", fmt.small(diff)) else tr("Went %1\$s over the limit", fmt.small(-diff)), color = if (diff >= 0) p.pos else p.over, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Uses today's limit. Recurring payments: %1\$s · Income: %2\$s", fmt.small(st.billsCents), fmt.small(st.incomeCents)), color = p.muted, fontSize = 12.sp)
            }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val spent = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
                    if (spent.isEmpty()) Text(tr("No spending logged in %1\$s.", monthName(month)), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                    spent.forEachIndexed { i, c ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val col = p.cat(c.category.color)
                            Chip(c.category.icon, col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp, 11.dp)
                            Text(c.category.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(fmt.small(c.spentCents), style = num(15.sp, FontWeight.SemiBold, p.text))
                        }
                    }
                }
            }
            return@Column
        }

        // ---- this month ----
        val over = st.over
        val frac = if (st.limitCents > 0) (st.leftCents.toFloat() / st.limitCents).coerceIn(0f, 1f) else 0f
        val drain by animateFloatAsState(frac, tween(600), label = "drain")
        val limitLabel = if (d.settings.travelMode) tr("Travel mode") else if (d.settings.limitMode == LimitMode.KEEP) tr("Keeping") else tr("Limit")
        val limitValue = if (d.settings.travelMode) tr("All money") else if (d.settings.limitMode == LimitMode.KEEP) fmt.plain(d.settings.keepCents) else fmt.plain(st.limitCents)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (over) p.overSoft else p.surface)
                .then(if (over) Modifier.border(1.5.dp, p.over, RoundedCornerShape(20.dp)) else if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(20.dp)) else Modifier)
                .tap { ui.entry = Entry.Limit }.padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (over) tr("Over budget by") else tr("Left this month"), color = if (over) p.over else p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButtonBox("pencil", tr("Change the limit"), bg = if (over) Color.Transparent else p.surface2, tint = p.muted, size = 40.dp) { ui.entry = Entry.Limit }
            }
            val big = fmt.small(if (over) -st.leftCents else st.leftCents)
            Text(big, style = num(fitSize(big, 40.sp, 10), FontWeight.SemiBold, if (over) p.over else p.text), maxLines = 1, softWrap = false)
            Gap(14.dp)
            if (over) Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).border(2.dp, p.over, CircleShape))
            else ProgressBar(drain, p.acc, p.track, height = 12.dp)
            Gap(10.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Spent "), color = p.muted, fontSize = 14.sp)
                Text(fmt.small(st.spentCents), style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
                Text("${limitLabel} ", color = p.muted, fontSize = 14.sp)
                Text(limitValue, style = num(14.sp, FontWeight.SemiBold, p.text))
            }
        }

        // Savings this month
        val goal = d.settings.savingsGoalCents
        Card(onClick = { ui.entry = Entry.Goal }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("piggy", p.posSoft, p.pos, 32.dp, 18.dp, 10.dp)
                Text(tr("Saved this month"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(fmt.small(st.savedCents), style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
            }
            if (goal > 0) { Gap(12.dp); ProgressBar(st.savedCents.toFloat() / goal, p.pos, p.track, height = 4.dp) }
            Gap(8.dp)
            Text(if (goal > 0) tr("Goal %1\$s · counts money you put aside or move to a savings account.", fmt.plain(goal)) else tr("Counts money you put aside or move to a savings account. Tap to set a goal."), color = p.muted, fontSize = 12.sp)
        }

        // Recurring, outside the limit: the whole list here, or a link to its own page.
        if (d.settings.recurringInBudget) {
            SectionLabel(tr("Recurring payments & income"))
            RecurringBody(vm, ui, fmt)
        } else Card(onClick = { openRecurring(ui, vm.data.settings) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("repeat", p.surface2, p.muted, 32.dp, 18.dp, 10.dp)
                Column(Modifier.weight(1f)) {
                    Text(tr("Recurring payments"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("Paid on their own, not part of your spending limit"), color = p.muted, fontSize = 12.sp)
                }
                Text(fmt.small(l.recurringPerMonth), style = num(14.sp, FontWeight.SemiBold, p.text))
            }
        }

        SectionLabel(tr("By category")) { TextButtonSmall(tr("Edit limits")) { ui.page = Page.CATEGORIES } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val withLimit = st.byCategory.filter { it.category.limitCents > 0 }
                val noLimit = st.byCategory.filter { it.category.limitCents == 0L && it.spentCents > 0 }
                if (withLimit.isEmpty() && noLimit.isEmpty()) Text(tr("No category limits yet. Tap Edit limits to add some."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                (withLimit + noLimit).forEachIndexed { i, c ->
                    if (i > 0) Divider()
                    // Tap: the entries behind this bar, for the month shown.
                    Box(Modifier.tap { ui.showEntries(EntryFilter(c.category.name + " · " + monthName(month), categoryId = c.category.id, from = month.atDay(1), to = month.atEndOfMonth())) }) { CategoryBar(c, fmt) }
                }
            }
        }
    }
}

@Composable
internal fun Stat(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 18.sp) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = P.muted, fontSize = 12.sp)
        Text(value, style = num(size, FontWeight.SemiBold, color), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CategoryBar(c: Ledger.CatSpend, fmt: Fmt) {
    val p = P
    val col = p.cat(c.category.color)
    val lim = c.category.limitCents
    val sp = c.spentCents
    val over = lim > 0 && sp > lim
    val near = lim > 0 && !over && sp * 100 >= lim * 85
    val w by animateFloatAsState(if (lim == 0L) 0f else if (over) 1f else (lim - sp).toFloat() / lim, tween(500), label = "cat")
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(c.category.icon, col.copy(alpha = if (p.dark) 0.18f else 0.12f), col)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The name gets the whole top line; "left" or "over" sits in the line under the bar.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(c.category.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (near) Box(Modifier.size(7.dp).clip(CircleShape).background(p.over))
                if (lim == 0L) Text(fmt.small(sp), style = num(15.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
            }
            if (lim > 0) {
                ProgressBar(w, if (over) p.over else col, p.track, height = 8.dp)
                val note = when {
                    over -> fmt.small(sp - lim) + tr(" over")
                    sp == 0L -> tr("Nothing yet")
                    else -> fmt.small(lim - sp) + tr(" left")
                }
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = if (over) p.over else p.text, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
                    append(note); pop()
                    if (sp > 0) append(tr(" · %1\$s of %2\$s", fmt.small(sp), fmt.plain(lim))) else append(tr(" · limit %1\$s", fmt.plain(lim)))
                }, color = p.muted, fontSize = 13.sp)
            } else {
                Text(tr("No limit"), color = p.muted, fontSize = 13.sp)
            }
        }
    }
}
