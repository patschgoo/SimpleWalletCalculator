package app.simplewallet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Ledger
import java.time.YearMonth

/**
 * Budget › Chart: a compact donut of the month's spending with the change against the month before,
 * then each category as two bars (this month in colour, the month before in grey). Tap a category for its entries.
 */
@Composable
fun SpendingDonut(vm: WalletViewModel, ui: Ui, fmt: Fmt, m: YearMonth, l: Ledger) {
    val p = P
    val st = l.monthStats(m)
    val pm = m.minusMonths(1)
    // While the month runs, the month before counts up to the same day only.
    val soFar = m == l.curMonth && l.today.isBefore(l.period.end(m))
    val prevSt = app.simplewallet.core.Review.byTheDay(l, m, pm)
    val recCol = p.muted
    val openRec = { openRecurring(ui, vm.data.settings) }
    // Month review / Year review (13 Dec pick 4C: only from here).
    ReviewButtons(vm, fmt, m)
    if (l.period.custom || soFar) EvenText(listOfNotNull(if (l.period.custom) shortDate(l.period.start(m)) + " – " + shortDate(l.period.end(m)) else null,
        if (soFar) tr("%1\$s counts up to the same day here.", monthName(pm)) else null).joinToString(" · "), color = p.muted, fontSize = 12.sp)

    // ---- money out: everyday categories plus one grey Recurring slice ----
    val cats = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
    val prevById = prevSt.byCategory.filter { it.spentCents > 0 }.associateBy { it.category.id }
    val outSlices = cats.map { it.spentCents to p.cat(it.category.color) } + (if (st.recurringCents > 0) listOf(st.recurringCents to recCol) else emptyList())
    val outTotal = cats.sumOf { it.spentCents } + st.recurringCents
    val prevOut = prevById.values.sumOf { it.spentCents } + prevSt.recurringCents
    SectionLabel(tr("Money out"))
    if (outTotal == 0L && prevOut == 0L) {
        Card { EvenText(tr("No spending logged in %1\$s.", monthName(m)), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp)) }
    } else {
        DonutCard(outSlices, fmt.small(outTotal), p.text,
            if (st.recurringCents > 0) tr("out in %1\$s", monthName(m)) else tr("spent in %1\$s", monthName(m)),
            if (st.recurringCents > 0) tr("%1\$s everyday · %2\$s recurring", fmt.small(cats.sumOf { it.spentCents }), fmt.small(st.recurringCents)) else null,
            outTotal - prevOut, prevOut > 0, pm, fmt, moreIsGood = false,
            label = tr("Spending by category: %1\$s", cats.joinToString(", ") { "${it.category.name} ${fmt.small(it.spentCents)}" }))
        val rows = ArrayList<BarRow>()
        if (st.recurringCents > 0 || prevSt.recurringCents > 0) rows.add(BarRow(tr("Recurring"), "repeat", recCol, st.recurringCents, prevSt.recurringCents, true, openRec))
        // Categories this month first (biggest first), then ones only spent on the month before.
        cats.forEach { c -> rows.add(BarRow(c.category.name, catIcon(c.category), p.cat(c.category.color), c.spentCents, prevById[c.category.id]?.spentCents ?: 0L, false) { ui.showEntries(categoryEntries(l, c.category, m)) }) }
        prevById.values.filter { pc -> cats.none { it.category.id == pc.category.id } }.sortedByDescending { it.spentCents }.forEach { c ->
            rows.add(BarRow(c.category.name, catIcon(c.category), p.cat(c.category.color), 0L, c.spentCents, false) { ui.showEntries(categoryEntries(l, c.category, m)) })
        }
        BarsCard(rows, m, pm, fmt, moreIsGood = false)
    }

    // ---- money in: received money by money-in category ----
    val ins = st.inByCategory
    val prevIn = prevSt.inByCategory.associateBy { it.category.id }
    val inTotal = ins.sumOf { it.spentCents }
    val prevInTotal = prevIn.values.sumOf { it.spentCents }
    val expected = if (m == l.curMonth) l.moneyInItems(m).filter { !it.done }.sumOf { it.amountCents } else 0L
    SectionLabel(tr("Money in"))
    if (inTotal == 0L && prevInTotal == 0L && expected == 0L) {
        Card { EvenText(tr("No money received in %1\$s.", monthName(m)), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        return
    }
    DonutCard(ins.map { it.spentCents to p.cat(it.category.color) }, "+" + fmt.small(inTotal), p.moneyIn,
        tr("received in %1\$s", monthName(m)),
        if (expected > 0) tr("+%1\$s still expected", fmt.small(expected)) else null,
        inTotal - prevInTotal, prevInTotal > 0, pm, fmt, moreIsGood = true,
        label = tr("Money in by category: %1\$s", ins.joinToString(", ") { "${it.category.name} ${fmt.small(it.spentCents)}" }))
    val inRows = ins.map { c -> BarRow(c.category.name, catIcon(c.category), p.cat(c.category.color), c.spentCents, prevIn[c.category.id]?.spentCents ?: 0L, false, null) } +
        prevIn.values.filter { pc -> ins.none { it.category.id == pc.category.id } }.sortedByDescending { it.spentCents }.map { c -> BarRow(c.category.name, catIcon(c.category), p.cat(c.category.color), 0L, c.spentCents, false, null) }
    if (inRows.isNotEmpty()) BarsCard(inRows, m, pm, fmt, moreIsGood = true)
}

private class BarRow(val name: String, val icon: String, val color: Color, val now: Long, val before: Long, val recurring: Boolean, val onTap: (() -> Unit)?)

@Composable
private fun DonutCard(slices: List<Pair<Long, Color>>, big: String, bigColor: Color, sub: String, sub2: String?, diff: Long, compare: Boolean, pm: YearMonth, fmt: Fmt, moreIsGood: Boolean, label: String) {
    val p = P
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val track = p.surface2
            val total = slices.sumOf { it.first }.coerceAtLeast(1L)
            Canvas(Modifier.size(112.dp).semanticsLabel(label)) {
                val w = 18.dp.toPx()
                val inset = w / 2
                val arc = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                var start = -90f
                val gap = if (slices.size > 1) 2f else 0f
                slices.forEach { (v, c) ->
                    val sweep = 360f * v / total
                    drawArc(c, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, Offset(inset, inset), arc, style = Stroke(w))
                    start += sweep
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(big, style = num(22.sp, FontWeight.SemiBold, bigColor), maxLines = 1, softWrap = false)
                EvenText(sub, color = p.muted, fontSize = 13.sp)
                if (sub2 != null) EvenText(sub2, color = p.muted, fontSize = 12.sp)
                if (compare) {
                    val (txt, col) = when {
                        diff < 0 -> tr("%1\$s less than %2\$s", fmt.small(-diff), monthName(pm)) to (if (moreIsGood) p.over else p.pos)
                        diff > 0 -> tr("%1\$s more than %2\$s", fmt.small(diff), monthName(pm)) to (if (moreIsGood) p.pos else p.over)
                        else -> tr("Same as %1\$s", monthName(pm)) to p.muted
                    }
                    Text(txt, color = col, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Each row as two bars: this month in colour, the month before in grey. */
@Composable
private fun BarsCard(rows: List<BarRow>, m: YearMonth, pm: YearMonth, fmt: Fmt, moreIsGood: Boolean) {
    val p = P
    val maxV = rows.maxOfOrNull { maxOf(it.now, it.before) }?.coerceAtLeast(1L) ?: 1L
    SectionLabel(tr("%1\$s vs. %2\$s", monthName(m), monthName(pm)))
    Card {
        rows.forEachIndexed { i, r ->
            if (i > 0) Gap(14.dp)
            Column(Modifier.fillMaxWidth().then(if (r.onTap != null) Modifier.tap(r.onTap) else Modifier), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineIcon(r.icon, r.color, 18.dp)
                    Text(r.name + if (r.recurring) " ↻" else "", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(fmt.small(r.now), style = num(15.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                    if (r.before > 0 || r.now > 0) {
                        val d = r.now - r.before
                        val good = if (moreIsGood) d > 0 else d < 0
                        Text(if (d > 0) "+" + fmt.small(d) else if (d < 0) "−" + fmt.small(-d) else "±0", style = num(13.sp, FontWeight.SemiBold, if (d == 0L) p.muted else if (good) p.pos else p.over), maxLines = 1, softWrap = false)
                    }
                }
                ProgressBar(r.now.toFloat() / maxV, r.color, Color.Transparent, height = 7.dp)
                ProgressBar(r.before.toFloat() / maxV, p.track, Color.Transparent, height = 7.dp)
            }
        }
        Gap(12.dp)
        EvenText(tr("Coloured = %1\$s, grey = %2\$s.", monthName(m), monthName(pm)), color = p.muted, fontSize = 12.sp)
    }
}
