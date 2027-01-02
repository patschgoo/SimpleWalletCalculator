package app.simplewallet.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Ledger
import app.simplewallet.core.Review
import java.time.YearMonth

/**
 * Budget › Chart: the two buttons that open the reviews (13 Dec pick 4C: only here, never by itself).
 * [m] is the month the chart shows; the year review is that month's year.
 */
@Composable
fun ReviewButtons(vm: WalletViewModel, fmt: Fmt, m: YearMonth) {
    val p = P
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Int>(0) }
    ButtonRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftButton(tr("Month review"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc, height = 44.dp) { open = 1 }
        SoftButton(tr("Year review"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc, height = 44.dp) { open = 2 }
    }
    if (open != 0) ReviewStory(vm, fmt, if (open == 1) m else null, m.year) { open = 0 }
}

/** One card of a story: a headline, a big number, a line, and maybe a picture under it. */
private class StoryCard(val headline: String, val big: String?, val bigColor: Color?, val line: String?, val visual: (@Composable () -> Unit)? = null)

/**
 * The review as full-screen cards you tap through (picks 5B, 6B): tap the right side for the next card, the left
 * side for the one before. [month] null = the year review of [year].
 */
@Composable
fun ReviewStory(vm: WalletViewModel, fmt: Fmt, month: YearMonth?, year: Int, onClose: () -> Unit) {
    val p = P
    val l = Ledger(vm.data, vm.today)
    val cards = remember(vm.data, month, year) { if (month != null) monthCards(Review.month(l, month), fmt, p) else yearCards(Review.year(l, year), fmt, p, vm) }
    val label = if (month != null) "${monthName(month)} ${month.year}" else tr("Your %1\$s", year)
    var i by remember { mutableIntStateOf(0) }
    val tint = if (month != null) p.acc else p.pos
    SheetDialog(onClose) {
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(p.bg, tint, if (p.dark) 0.22f else 0.14f), p.bg)))
                // A swipe turns the page too (25 Dec pick 100 A).
                .flick({ if (i < cards.size - 1) i++ else onClose() }, { if (i > 0) i-- })
                .pointerInput(cards.size) {
                    // Plain down and up: detectTapGestures could crash when a tap ended just as the story closed.
                    awaitEachGesture {
                        awaitFirstDown()
                        val o = (waitForUpOrCancellation() ?: return@awaitEachGesture).also { it.consume() }.position
                        if (o.x < size.width / 3f) { if (i > 0) i-- }
                        else if (i < cards.size - 1) i++ else onClose()
                    }
                }
                // TalkBack: step through the cards with actions (audit UX-014).
                .semantics {
                    customActions = listOf(
                        androidx.compose.ui.semantics.CustomAccessibilityAction(tr("Next")) { if (i < cards.size - 1) { i++; true } else { onClose(); true } },
                        androidx.compose.ui.semantics.CustomAccessibilityAction(tr("Back")) { if (i > 0) { i--; true } else false }
                    )
                }
        ) {
            Column(Modifier.fillMaxSize().dialogBars(WindowInsetsSides.Top + WindowInsetsSides.Bottom).padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    cards.indices.forEach { k ->
                        Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (k <= i) p.text else p.text.copy(alpha = 0.25f)))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("%1\$s · %2\$s of %3\$s", label, i + 1, cards.size), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    IconButtonBox("close", tr("Close"), bg = Color.Transparent, tint = p.text, onClick = onClose)
                }
                AnimatedContent(i, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "story") { k ->
                    val c = cards[k]
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        EvenText(c.headline, color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp)
                        if (c.big != null) FitLine(c.big, num(52.sp, FontWeight.ExtraBold, c.bigColor ?: p.text))
                        if (c.line != null) EvenText(c.line, color = p.muted, fontSize = 16.sp, lineHeight = 22.sp)
                        c.visual?.let { v ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surface.copy(alpha = 0.7f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { v() }
                        }
                    }
                }
                Text(if (i < cards.size - 1) tr("Tap for next") else tr("Tap to close"), color = p.muted, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp))
            }
        }
    }
}

/** "Groceries 412 € −8 %" rows with a bar each. */
@Composable
private fun CatBars(cats: List<Review.Cat>, fmt: Fmt, showChange: Boolean) {
    val p = P
    val max = cats.maxOfOrNull { it.cents }?.coerceAtLeast(1L) ?: 1L
    cats.forEach { c ->
        val col = p.cat(c.category.color)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(catIcon(c.category), col.copy(alpha = 0.16f), col, 34.dp, 18.dp, 11.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.category.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(fmt.small(c.cents), style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                }
                ProgressBar(c.cents.toFloat() / max, col, p.track, height = 6.dp)
            }
            if (showChange) {
                val ch = c.changePct
                Text(when { ch == null -> tr("new"); ch > 0 -> "+$ch %"; ch < 0 -> "−${-ch} %"; else -> "±0 %" },
                    style = num(12.sp, FontWeight.SemiBold, when { ch == null -> p.muted; ch > 0 -> p.warn; ch < 0 -> p.pos; else -> p.muted }),
                    modifier = Modifier.width(48.dp), maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
}

@Composable
private fun InOutKept(inC: Long, outC: Long, fmt: Fmt) {
    val p = P
    listOf(Triple(tr("Came in"), "+" + fmt.small(inC), p.pos), Triple(tr("Went out"), fmt.small(outC), p.text),
        Triple(tr("Kept"), (if (inC - outC < 0) "−" else "") + fmt.small(kotlin.math.abs(inC - outC)), if (inC - outC < 0) p.warn else p.acc)).forEach { (a, b, c) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a, color = p.muted, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(b, style = num(15.sp, FontWeight.SemiBold, c))
        }
    }
}

private fun signed(c: Long, fmt: Fmt): String = (if (c > 0) "+" else if (c < 0) "−" else "") + fmt.small(kotlin.math.abs(c))

private fun monthCards(r: Review.Month, fmt: Fmt, p: Palette): List<StoryCard> {
    val name = monthName(r.month)
    if (r.empty) return listOf(StoryCard(tr("Nothing logged in %1\$s", name), null, null, tr("Add entries with + and the review fills itself.")))
    val out = ArrayList<StoryCard>()
    // The month still runs: "so far", and compared with the same days of other months.
    val now = r.soFar
    out += if (r.keptCents >= 0) StoryCard(if (now) tr("%1\$s so far: you kept", name) else tr("In %1\$s you kept", name), fmt.small(r.keptCents), p.acc,
            tr("%1\$s came in, %2\$s went out, recurring payments included.", fmt.small(r.inCents), fmt.small(r.outCents))) { InOutKept(r.inCents, r.outCents, fmt) }
        else StoryCard(if (now) tr("%1\$s so far: more went out than came in", name) else tr("In %1\$s more went out than came in", name), fmt.small(-r.keptCents), p.warn,
            tr("%1\$s came in, %2\$s went out, recurring payments included.", fmt.small(r.inCents), fmt.small(r.outCents))) { InOutKept(r.inCents, r.outCents, fmt) }
    r.top.firstOrNull()?.let { t ->
        val up = r.top.drop(1).filter { (it.changePct ?: 0) >= 20 }.maxByOrNull { it.changePct ?: 0 }
        val line = listOfNotNull(
            t.changePct?.let { ch -> if (now) (if (ch < 0) tr("%1\$s %% less than usual by this day.", -ch) else if (ch > 0) tr("%1\$s %% more than usual by this day.", ch) else tr("The same as usual by this day.")) else if (ch < 0) tr("%1\$s %% less than your usual month.", -ch) else if (ch > 0) tr("%1\$s %% more than your usual month.", ch) else tr("The same as your usual month.") },
            up?.let { tr("%1\$s went up %2\$s %%.", it.category.name, it.changePct ?: 0) }
        ).joinToString(" ").ifBlank { null }
        out += StoryCard(if (now) tr("%1\$s is your biggest spend so far", t.category.name) else tr("%1\$s was your biggest spend", t.category.name), fmt.small(t.cents), p.cat(t.category.color), line) {
            CatBars(r.top.take(4), fmt, r.top.any { it.changePct != null })
            if (r.top.any { it.changePct != null }) EvenText(if (now) tr("Change against the same days of the 3 months before.") else tr("Change against your usual month (the 3 months before)."), color = p.muted, fontSize = 12.sp)
        }
    }
    r.biggest?.let { b -> out += StoryCard(tr("Your biggest buy"), fmt.small(b.cents), p.text, tr("%1\$s on %2\$s.", sysTitle(b.title).ifBlank { tr("Spent") }, shortDate(b.date))) }
    if (r.goals.isNotEmpty()) out += StoryCard(tr("You set aside for your goals"), fmt.small(r.goals.sumOf { it.cents }), p.pos, null) {
        r.goals.take(4).forEach { g ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("flag", p.cat(g.goal.color).copy(alpha = 0.16f), p.cat(g.goal.color), 34.dp, 18.dp, 11.dp)
                Column(Modifier.weight(1f)) {
                    Text(g.goal.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    if (g.pct != null) Text(tr("now %1\$s %%", g.pct), color = p.muted, fontSize = 12.sp)
                }
                Text("+" + fmt.small(g.cents), style = num(14.sp, FontWeight.SemiBold, p.pos))
            }
        }
    }
    if (r.limitCents > 0) {
        val left = r.limitCents - r.countedCents
        out += if (left >= 0) StoryCard(if (now) tr("Still left of your limit") else tr("You stayed under your limit"), fmt.small(left), p.pos, tr("left of %1\$s.", fmt.small(r.limitCents)))
            else StoryCard(tr("You went over your limit by"), fmt.small(-left), p.warn, tr("Your limit was %1\$s.", fmt.small(r.limitCents)))
    }
    return out
}

private fun yearCards(r: Review.Year, fmt: Fmt, p: Palette, vm: WalletViewModel): List<StoryCard> {
    if (r.empty) return listOf(StoryCard(tr("Nothing logged in %1\$s", r.year), null, null, tr("Add entries with + and the review fills itself.")))
    val out = ArrayList<StoryCard>()
    out += StoryCard(tr("Your %1\$s in money", r.year), fmt.small(r.inCents), p.pos, tr("came in. Here is where it went.")) { InOutKept(r.inCents, r.outCents, fmt) }
    val points = r.worthByMonth.filterNotNull()
    out += StoryCard(if (r.grewCents >= 0) tr("You grew your money by") else tr("Your money went down by"), signed(r.grewCents, fmt), if (r.grewCents >= 0) p.pos else p.warn,
        if (r.year < vm.today.year) tr("From %1\$s at the start of the year to %2\$s at the end of %3\$s.", fmt.small(r.worthStart), fmt.small(r.worthEnd), r.year)
        else tr("From %1\$s at the start of the year to %2\$s now.", fmt.small(r.worthStart), fmt.small(r.worthEnd))) {
        WorthLine(listOf(r.worthStart) + points, if (r.grewCents >= 0) p.pos else p.warn)
    }
    if (r.top.isNotEmpty()) out += StoryCard(tr("Where it went"), null, null, tr("Your top categories of the year.")) {
        CatBars(r.top.take(5), fmt, r.top.any { it.changePct != null })
        if (r.top.any { it.changePct != null }) EvenText(tr("Change against the same months last year."), color = p.muted, fontSize = 12.sp)
    }
    r.dearestMonth?.let { dm ->
        val ym = YearMonth.of(r.year, dm)
        out += StoryCard(tr("%1\$s cost the most", monthName(ym)), fmt.small(r.outByMonth[dm - 1] ?: 0), p.warn, tr("Month by month, everything that went out:")) {
            MonthBars(r.outByMonth, dm)
        }
    }
    if (r.limitMonths > 0) out += StoryCard(tr("Under your limit in"), tr("%1\$s of %2\$s", r.underMonths, r.limitMonths), if (r.underMonths * 2 >= r.limitMonths) p.pos else p.warn, tr("months with a limit."))
    if (r.goals.isNotEmpty()) out += StoryCard(if (r.reached.isNotEmpty()) tr("Goals you reached") else tr("You set aside for your goals"),
        fmt.small(r.goals.sumOf { it.cents }), p.pos, tr("went into your goals this year.")) {
        r.goals.take(5).forEach { g ->
            val done = r.reached.any { it.id == g.goal.id }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip(if (done) "check" else "flag", p.cat(g.goal.color).copy(alpha = 0.16f), p.cat(g.goal.color), 34.dp, 18.dp, 11.dp)
                Text(g.goal.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                Text("+" + fmt.small(g.cents), style = num(14.sp, FontWeight.SemiBold, p.pos))
            }
        }
    }
    r.biggest?.let { b -> out += StoryCard(tr("Your biggest buy of the year"), fmt.small(b.cents), p.text, tr("%1\$s on %2\$s.", sysTitle(b.title).ifBlank { tr("Spent") }, shortDate(b.date, b.date.year != vm.today.year))) }
    return out
}

/** Net worth at the start of the year and at the end of each month: a line with a soft fill. */
@Composable
private fun WorthLine(values: List<Long>, color: Color) {
    if (values.size < 2) return
    val mn = values.min(); val mx = values.max()
    Canvas(Modifier.fillMaxWidth().height(90.dp).semantics { contentDescription = tr("Net worth through the year") }) {
        val span = (mx - mn).coerceAtLeast(1L).toFloat()
        val pts = values.mapIndexed { i, v -> Offset(size.width * i / (values.size - 1), size.height - 6f - (v - mn) / span * (size.height - 12f)) }
        val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
        val fill = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, color.copy(alpha = 0.14f))
        drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
        drawCircle(color, 4.dp.toPx(), pts.first()); drawCircle(color, 4.dp.toPx(), pts.last())
    }
}

/** What went out each month, the dearest in the warning colour. */
@Composable
private fun MonthBars(outs: List<Long?>, dearest: Int) {
    val p = P
    val max = outs.maxOfOrNull { it ?: 0 }?.coerceAtLeast(1L) ?: 1L
    val letters = (1..12).map { java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.NARROW, appLocale()) }
    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
        outs.forEachIndexed { k, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                val f = ((v ?: 0).toFloat() / max).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().weight(1f, fill = true), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(f.coerceAtLeast(if (v == null) 0f else 0.02f)).clip(RoundedCornerShape(4.dp))
                        .background(if (v == null) Color.Transparent else if (k + 1 == dearest) p.warn else p.acc))
                }
                Spacer(Modifier.height(3.dp))
                Text(letters[k], color = p.muted, fontSize = 10.sp)
            }
        }
    }
}
