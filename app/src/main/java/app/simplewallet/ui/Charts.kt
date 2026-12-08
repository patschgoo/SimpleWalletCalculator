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
    val prevSt = l.monthStats(pm)
    val cats = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
    val total = cats.sumOf { it.spentCents }
    val prevById = prevSt.byCategory.filter { it.spentCents > 0 }.associateBy { it.category.id }
    val prevTotal = prevById.values.sumOf { it.spentCents }
    if (cats.isEmpty() && prevTotal == 0L) {
        Card { EvenText(tr("No spending logged in %1\$s.", monthName(m)), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        return
    }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val track = p.surface2
            val colors = cats.map { p.cat(it.category.color) }
            Canvas(Modifier.size(112.dp).semanticsLabel(tr("Spending by category: %1\$s", cats.joinToString(", ") { "${it.category.name} ${fmt.small(it.spentCents)}" }))) {
                val w = 18.dp.toPx()
                val inset = w / 2
                val arc = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                var start = -90f
                val gap = if (cats.size > 1) 2f else 0f
                cats.forEachIndexed { i, c ->
                    val sweep = 360f * c.spentCents / total
                    drawArc(colors[i], start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, Offset(inset, inset), arc, style = Stroke(w))
                    start += sweep
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(fmt.small(total), style = num(22.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                EvenText(tr("spent in %1\$s", monthName(m)), color = p.muted, fontSize = 13.sp)
                if (prevTotal > 0) {
                    val diff = total - prevTotal
                    val (txt, col) = when {
                        diff < 0 -> tr("%1\$s less than %2\$s", fmt.small(-diff), monthName(pm)) to p.pos
                        diff > 0 -> tr("%1\$s more than %2\$s", fmt.small(diff), monthName(pm)) to p.over
                        else -> tr("Same as %1\$s", monthName(pm)) to p.muted
                    }
                    Text(txt, color = col, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // Categories this month first (biggest first), then ones only spent on the month before.
    val rows = cats.map { it.category to it.spentCents } +
        prevById.values.filter { pc -> cats.none { it.category.id == pc.category.id } }.sortedByDescending { it.spentCents }.map { it.category to 0L }
    val maxV = (rows.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(prevById.values.maxOfOrNull { it.spentCents } ?: 0L).coerceAtLeast(1L)
    SectionLabel(tr("%1\$s vs. %2\$s", monthName(m), monthName(pm)))
    Card {
        rows.forEachIndexed { i, (cat, now) ->
            if (i > 0) Gap(14.dp)
            val before = prevById[cat.id]?.spentCents ?: 0L
            val col = p.cat(cat.color)
            Column(
                Modifier.fillMaxWidth().tap { ui.showEntries(EntryFilter(cat.name + " · " + monthName(m), categoryId = cat.id, from = m.atDay(1), to = m.atEndOfMonth())) },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(col))
                    Text(cat.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(fmt.small(now), style = num(15.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                    if (before > 0 || now > 0) {
                        val d = now - before
                        Text(if (d > 0) "+" + fmt.small(d) else if (d < 0) "−" + fmt.small(-d) else "±0", style = num(13.sp, FontWeight.SemiBold, if (d > 0) p.over else if (d < 0) p.pos else p.muted), maxLines = 1, softWrap = false)
                    }
                }
                ProgressBar(now.toFloat() / maxV, col, Color.Transparent, height = 7.dp)
                ProgressBar(before.toFloat() / maxV, p.track, Color.Transparent, height = 7.dp)
            }
        }
        Gap(12.dp)
        EvenText(tr("Coloured = %1\$s, grey = %2\$s.", monthName(m), monthName(pm)), color = p.muted, fontSize = 12.sp)
    }
    if (st.billsCents > 0) EvenText(tr("Recurring payments are not in the chart: %1\$s this month.", fmt.small(st.billsCents)), color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Start, modifier = Modifier.padding(horizontal = 4.dp))
}
