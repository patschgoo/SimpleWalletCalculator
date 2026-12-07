package app.simplewallet.ui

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
            Text("Budget", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Row(Modifier.clip(CircleShape).background(p.surface), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).alpha(if (idx > 0) 1f else 0.3f).tap { if (idx > 0) ui.budgetMonth = months[idx - 1] }.semanticsLabel("Earlier month"), contentAlignment = Alignment.Center) { LineIcon("back", p.text, 16.dp) }
                Text(if (month.year == current.year) monthName(month) else "${monthName(month)} ${month.year}", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 80.dp))
                Box(Modifier.size(40.dp).alpha(if (!isNow) 1f else 0.3f).tap { if (!isNow) ui.budgetMonth = months[idx + 1] }.semanticsLabel("Later month"), contentAlignment = Alignment.Center) { LineIcon("chevron", p.text, 16.dp) }
            }
        }

        if (!isNow) {
            Card {
                Text("${monthName(month)} is closed · read only", color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("Spent", fmt.small(st.spentCents), p.text, Modifier.weight(1f), 16.sp)
                    Stat("Limit", fmt.plain(st.limitCents), p.text, Modifier.weight(1f), 16.sp)
                    Stat("Saved", fmt.small(st.savedCents), p.pos, Modifier.weight(1f), 16.sp)
                }
                Gap(10.dp)
                val diff = st.leftCents
                Text(if (diff >= 0) "Stayed ${fmt.small(diff)} under the limit" else "Went ${fmt.small(-diff)} over the limit", color = if (diff >= 0) p.pos else p.warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Uses today's limit. Recurring payments: ${fmt.small(st.billsCents)} · Income: ${fmt.small(st.incomeCents)}", color = p.muted, fontSize = 12.sp)
            }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val spent = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
                    if (spent.isEmpty()) Text("No spending logged in ${monthName(month)}.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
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
        val ring by animateFloatAsState(if (over) 1f else frac, tween(600), label = "ring")
        Card(onClick = { ui.entry = Entry.Limit }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                    val track = p.track.copy(alpha = 0.5f)
                    val col = if (over) p.warn else p.acc
                    Canvas(Modifier.size(120.dp)) {
                        val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(track, -90f, 360f, false, style = stroke)
                        if (ring > 0f) drawArc(col, -90f, 360f * ring, false, style = stroke)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val centre = fmt.small(if (over) -st.leftCents else st.leftCents)
                        Text(centre, style = num(if (centre.length <= 7) 22.sp else if (centre.length <= 9) 18.sp else 15.sp, FontWeight.Medium, if (over) p.warn else p.acc), maxLines = 1)
                        Text(if (over) "over budget" else "left", color = p.muted, fontSize = 12.sp)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("Spent", fmt.small(st.spentCents), p.text)
                    if (d.settings.travelMode) Stat("Travel mode", "All money", p.text)
                    else if (d.settings.limitMode == LimitMode.KEEP) Stat("Keeping", fmt.plain(d.settings.keepCents), p.text)
                    else Stat("Monthly limit", fmt.plain(st.limitCents), p.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LineIcon("pencil", p.acc, 14.dp)
                        Text("Tap to change", color = p.acc, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Savings this month
        val goal = d.settings.savingsGoalCents
        Card(onClick = { ui.entry = Entry.Goal }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("piggy", p.posSoft, p.pos, 32.dp, 18.dp, 10.dp)
                Text("Saved this month", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(fmt.small(st.savedCents) + if (goal > 0) " of ${fmt.plain(goal)}" else "", style = num(14.sp, FontWeight.SemiBold, p.text))
            }
            if (goal > 0) { Gap(12.dp); ProgressBar(st.savedCents.toFloat() / goal, p.pos, p.track.copy(alpha = 0.5f)) }
            Gap(8.dp)
            Text(if (goal > 0) "Counts money you put aside or move to a savings account." else "Counts money you put aside or move to a savings account. Tap to set a goal.", color = p.muted, fontSize = 12.sp)
        }

        // Recurring, outside the limit: the whole list here, or a link to its own page.
        if (d.settings.recurringInBudget) {
            SectionLabel("Recurring payments & income")
            RecurringBody(vm, ui, fmt)
        } else Card(onClick = { openRecurring(ui, vm.data.settings) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("repeat", p.surface2, p.muted, 32.dp, 18.dp, 10.dp)
                Column(Modifier.weight(1f)) {
                    Text("Recurring payments", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Paid on their own, not part of your spending limit", color = p.muted, fontSize = 12.sp)
                }
                Text(fmt.small(l.recurringPerMonth), style = num(14.sp, FontWeight.SemiBold, p.text))
            }
        }

        SectionLabel("By category") { TextButtonSmall("Edit limits") { ui.page = Page.CATEGORIES } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val withLimit = st.byCategory.filter { it.category.limitCents > 0 }
                val noLimit = st.byCategory.filter { it.category.limitCents == 0L && it.spentCents > 0 }
                if (withLimit.isEmpty() && noLimit.isEmpty()) Text("No category limits yet. Tap Edit limits to add some.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                (withLimit + noLimit).forEachIndexed { i, c ->
                    if (i > 0) Divider()
                    CategoryBar(c, fmt)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 18.sp) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = P.muted, fontSize = 12.sp)
        Text(value, style = num(size, FontWeight.SemiBold, color), maxLines = 1)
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
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(c.category.icon, col.copy(alpha = if (p.dark) 0.18f else 0.12f), col)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.category.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                val note = when {
                    lim == 0L -> fmt.small(sp)
                    over -> fmt.small(sp - lim) + " over"
                    sp == 0L -> "Nothing yet"
                    else -> fmt.small(lim - sp) + " left"
                }
                Text(note, style = num(13.sp, FontWeight.SemiBold, if (over || near) p.warn else p.muted))
            }
            if (lim > 0) {
                ProgressBar(w, if (over) p.warn else col, p.track.copy(alpha = 0.45f))
                Text("Spent ${fmt.small(sp)} of ${fmt.plain(lim)}", color = p.muted, fontSize = 12.sp)
            } else {
                Text("No limit", color = p.muted, fontSize = 12.sp)
            }
        }
    }
}
