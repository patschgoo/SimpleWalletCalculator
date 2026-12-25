package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.core.Category
import app.simplewallet.core.Ledger
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** The entries behind a category's number, for exactly the days the budget month covers. */
fun categoryEntries(l: Ledger, c: Category, m: YearMonth): EntryFilter =
    EntryFilter(c.name + " · " + monthName(m), categoryId = c.id, from = l.period.start(m), to = l.period.end(m), month = m)

/** How a month with a limit added up: the limit, everyday spending, recurring payments, and what was left. */
@Composable
fun LimitSum(st: Ledger.MonthStats, fmt: Fmt) {
    val p = P
    SumLine(tr("Limit"), fmt.plain(st.limitCents), p.text)
    SumLine(tr("Everyday spending"), "−" + fmt.small(st.spentCents), p.text)
    if (st.countedRecurringCents > 0) SumLine("↻ " + tr("Recurring payments"), "−" + fmt.small(st.countedRecurringCents), p.text)
    Gap(4.dp)
    Divider()
    Gap(4.dp)
    SumLine(if (st.over) tr("Over the limit") else tr("Left over"), fmt.small(kotlin.math.abs(st.leftCents)), if (st.over) p.over else p.pos)
}

/** "Paid 01.12." / "Got it 04.12." for booked items, "in 5 days" for ones still to come. */
private fun whenText(i: Ledger.MonthItem, today: LocalDate, moneyIn: Boolean): String =
    if (i.done) (if (moneyIn) tr("Got it %1\$s", shortDate(i.date)) else tr("Paid %1\$s", shortDate(i.date)))
    else inDays(ChronoUnit.DAYS.between(today, i.date))

/**
 * Budget › List: the month's recurring payments, grouped under their categories with a ↻ mark.
 * Shown inside the By category card, under the bars; they never change the bars.
 */
@Composable
fun RecurringByCategory(l: Ledger, st: Ledger.MonthStats, items: List<Ledger.MonthItem>, today: LocalDate, fmt: Fmt, onOpen: () -> Unit) {
    if (items.isEmpty()) return
    val p = P
    Divider()
    Column(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        EvenText(if (st.countsRecurring) tr("↻ Recurring · counted in your limit") else tr("↻ Recurring · not in your limit"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        EvenText(
            if (st.recurringDueCents > 0) tr("Paid %1\$s · still due %2\$s", fmt.small(st.recurringCents), fmt.small(st.recurringDueCents)) else tr("Paid %1\$s", fmt.small(st.recurringCents)),
            color = p.muted, fontSize = 12.sp
        )
    }
    // One row per category, biggest first; payments without a known category go together under "Recurring".
    val groups = items.groupBy { i -> l.category(i.categoryId)?.takeIf { !it.isIncome }?.id }
        .entries.sortedByDescending { e -> e.value.sumOf { it.amountCents } }
    groups.forEach { (catId, list) ->
        Divider()
        val cat: Category? = l.category(catId)
        val col = if (cat != null) p.cat(cat.color) else p.muted
        val allDue = list.none { it.done }
        Row(Modifier.fillMaxWidth().tap(onOpen).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(cat?.let { catIcon(it) } ?: "repeat", col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp, 11.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(cat?.name ?: tr("Recurring"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Text("↻", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).background(p.surface2).padding(horizontal = 6.dp))
                }
                list.forEach { i ->
                    Text("${i.name} · " + (if (i.fullCents > i.amountCents) tr("your part of %1\$s", fmt.small(i.fullCents)) + " · " else "") + whenText(i, today, false) + if (list.size > 1) " · ${fmt.small(i.amountCents)}" else "", color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(fmt.small(list.sumOf { it.amountCents }), style = num(15.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false, modifier = Modifier.alpha(if (allDue) 0.6f else 1f))
        }
    }
}

/** Budget › List: money received this month and still expected, each with its money-in category. */
@Composable
fun MoneyInCard(l: Ledger, items: List<Ledger.MonthItem>, today: LocalDate, fmt: Fmt, onAll: () -> Unit, soldCents: Long = 0) {
    val p = P
    SectionLabel(tr("Money in")) { TextButtonSmall(tr("All")) { onAll() } }
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            // Stock sales aren't money in: they swap stock for cash, both already in your net worth (pick 8B).
            if (soldCents > 0) {
                EvenText(tr("Stocks sold for %1\$s: moved inside your stock account, not new money (your net worth already had it).", fmt.small(soldCents)), color = p.muted, fontSize = 13.sp)
                Gap(8.dp)
            }
            if (items.isEmpty()) {
                EvenText(tr("Nothing received or expected this month."), color = p.muted, fontSize = 14.sp)
                return@Column
            }
            val got = items.filter { it.done }.sumOf { it.amountCents }
            val coming = items.filter { !it.done }.sumOf { it.amountCents }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Received "), color = p.muted, fontSize = 13.sp)
                Text("+" + fmt.small(got), style = num(13.sp, FontWeight.SemiBold, p.moneyIn), maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
                if (coming > 0) {
                    Text(tr("Expected "), color = p.muted, fontSize = 13.sp)
                    Text("+" + fmt.small(coming), style = num(13.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                }
            }
            if (coming > 0) {
                Gap(8.dp)
                Row(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(p.track)) {
                    val f = got.toFloat() / (got + coming)
                    if (f > 0f) Box(Modifier.weight(f).height(6.dp).background(p.moneyIn))
                    if (f < 1f) Box(Modifier.weight(1f - f).height(6.dp).background(p.moneyIn.copy(alpha = 0.3f)))
                }
            }
            Gap(4.dp)
            items.forEachIndexed { idx, i ->
                if (idx > 0) Divider()
                val cat = l.category(i.categoryId)?.takeIf { it.isIncome || it.id in app.simplewallet.core.MoneyIn.IN_SPENDING }
                val col = if (cat != null) p.cat(cat.color) else p.moneyIn
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).alpha(if (i.done) 1f else 0.7f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip(cat?.let { catIcon(it) } ?: "arrowIn", col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp, 11.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(i.name.ifBlank { cat?.name ?: tr("Money in") }, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((cat?.name?.let { "$it · " } ?: "") + whenText(i, today, true), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("+" + fmt.small(i.amountCents), style = num(15.sp, FontWeight.SemiBold, p.moneyIn), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Budget › List: the month in one small sum: in, everyday spending, recurring paid, and the difference. */
@Composable
fun MonthSumCard(m: YearMonth, st: Ledger.MonthStats, inItems: List<Ledger.MonthItem>, fmt: Fmt) {
    val p = P
    val got = inItems.filter { it.done }.sumOf { it.amountCents }
    val coming = inItems.filter { !it.done }.sumOf { it.amountCents }
    val diff = got - st.spentCents - st.recurringCents - st.otherBillsCents
    Card {
        EvenText(tr("%1\$s so far", monthName(m)), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Gap(8.dp)
        SumLine(tr("Money in"), "+" + fmt.small(got), p.moneyIn)
        SumLine(tr("Everyday spending"), "−" + fmt.small(st.spentCents), p.text)
        SumLine(tr("Recurring paid"), "−" + fmt.small(st.recurringCents), p.text)
        // Planned payments without a category: not in the limit, but gone from the account.
        if (st.otherBillsCents > 0) SumLine(tr("Other bills paid"), "−" + fmt.small(st.otherBillsCents), p.text)
        Gap(4.dp)
        Divider()
        Gap(4.dp)
        SumLine(tr("Difference"), (if (diff >= 0) "+" else "−") + fmt.small(kotlin.math.abs(diff)), if (diff >= 0) p.pos else p.over)
        if (coming > 0 || st.recurringDueCents > 0) {
            val after = diff + coming - st.recurringDueCents
            Gap(4.dp)
            EvenText(tr("With what's still expected and due: %1\$s", (if (after >= 0) "+" else "−") + fmt.small(kotlin.math.abs(after))), color = p.muted, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun SumLine(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = P.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, style = num(14.sp, FontWeight.SemiBold, color), maxLines = 1, softWrap = false)
    }
}
