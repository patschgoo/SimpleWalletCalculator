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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Ledger
import java.time.YearMonth

/** Budget › Charts: a donut of this month's spending by category, with ‹ › through earlier months. */
@Composable
fun SpendingDonut(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val l = Ledger(vm.data)
    val current = YearMonth.from(vm.today)
    val months = l.monthsWithData(current)
    val m = ui.chartMonth?.takeIf { it in months } ?: current
    val idx = months.indexOf(m)
    val st = l.monthStats(m)
    val prev = if (idx > 0) l.monthStats(months[idx - 1]) else null
    StepHeader(if (m.year == current.year) monthName(m) else "${monthName(m)} ${m.year}", if (m == current) tr("so far") else null,
        { if (idx > 0) ui.chartMonth = months[idx - 1] }, { if (idx < months.size - 1) ui.chartMonth = months[idx + 1] })
    val cats = st.byCategory.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }
    val total = cats.sumOf { it.spentCents }
    Card {
        if (cats.isEmpty()) {
            Text(tr("No spending logged in %1\$s.", monthName(m)), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
            return@Card
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            val track = p.surface2
            val colors = cats.map { p.cat(it.category.color) }
            Canvas(Modifier.size(190.dp).semanticsLabel(tr("Spending by category: %1\$s", cats.joinToString(", ") { "${it.category.name} ${fmt.small(it.spentCents)}" }))) {
                val w = 26.dp.toPx()
                val inset = w / 2
                val arc = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                var start = -90f
                val gap = if (cats.size > 1) 1.5f else 0f
                cats.forEachIndexed { i, c ->
                    val sweep = 360f * c.spentCents / total
                    drawArc(colors[i], start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, Offset(inset, inset), arc, style = Stroke(w))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fmt.small(total), style = num(20.sp, FontWeight.SemiBold, p.text), maxLines = 1)
                Text(tr("spent"), color = p.muted, fontSize = 12.sp)
            }
        }
        Gap(6.dp)
        cats.forEachIndexed { i, c ->
            if (i > 0) Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val col = p.cat(c.category.color)
                Box(Modifier.size(10.dp).clip(CircleShape).background(col))
                Column(Modifier.weight(1f)) {
                    Text(c.category.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val before = prev?.byCategory?.firstOrNull { it.category.id == c.category.id }?.spentCents ?: 0
                    val pct = Math.round(100.0 * c.spentCents / total)
                    val change = if (before > 0 && m != current) Math.round(100.0 * (c.spentCents - before) / before) else null
                    Text("$pct %" + (change?.let { " · " + tr("%1\$s vs. month before", (if (it > 0) "+" else if (it < 0) "−" else "±") + kotlin.math.abs(it) + " %") } ?: ""), color = p.muted, fontSize = 12.sp)
                }
                Text(fmt.small(c.spentCents), style = num(15.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
            }
        }
    }
    if (st.billsCents > 0) Text(tr("Recurring payments are not in the donut: %1\$s this month.", fmt.small(st.billsCents)), color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Start, modifier = Modifier.padding(horizontal = 4.dp))
}
