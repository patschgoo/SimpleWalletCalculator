package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Category
import app.simplewallet.core.CatYear
import app.simplewallet.core.Flow
import app.simplewallet.core.Ledger
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Recurring
import app.simplewallet.core.Sums
import app.simplewallet.core.Tx
import app.simplewallet.core.Worth
import java.time.YearMonth

/** A number whose sum was asked for (25 Dec pick 48 A). */
data class SumAsk(val of: Sums.Of, val month: YearMonth? = null, val trip: Boolean = false)

@Composable
private fun sumTitle(l: Ledger, a: SumAsk): String = when (a.of) {
    Sums.Of.LEFT -> if (a.trip) tr("Left of trip budget") else tr("Left to spend")
    Sums.Of.FREE_BILLS -> tr("Free after bills")
    Sums.Of.TOTAL -> tr("Total balance")
    Sums.Of.NET -> tr("Net worth today")
    Sums.Of.FREE -> tr("Free to spend")
    Sums.Of.SAVED -> tr("Set aside, goals and savings")
    Sums.Of.STOCKS -> worthStocks(l)
    Sums.Of.SPENT -> tr("Everyday spending")
}

private fun lineName(l: Ledger, x: Sums.Line, a: SumAsk): String = when (x.what) {
    Sums.What.LIMIT -> tr("Your limit for %1\$s", monthName(a.month ?: l.curMonth))
    Sums.What.EVERYDAY -> tr("Everyday spending")
    Sums.What.PAID -> tr("Recurring, already paid")
    Sums.What.DUE -> if (a.of == Sums.Of.LEFT && l.data.settings.limitMode == LimitMode.SPEND && !l.data.settings.travelMode) tr("Recurring, still due") else tr("Bills still due this month")
    Sums.What.PAY -> tr("Bills your next pay covers")
    Sums.What.SPENDABLE -> tr("Free in your accounts, after cards")
    Sums.What.KEEP -> tr("What you keep")
    Sums.What.ACCOUNT, Sums.What.CARD -> l.account(x.id)?.name ?: "?"
    Sums.What.SET_ASIDE -> tr("Set aside")
    Sums.What.TRIP_BUDGET -> tr("Trip budget")
    Sums.What.TRIP_SPENT -> tr("Spent on this trip")
    Sums.What.CATEGORY -> l.category(x.id)?.name ?: tr("Other")
    Sums.What.THING -> l.data.things.firstOrNull { it.id == x.id }?.name ?: "?"
    Sums.What.LOAN -> l.data.loans.firstOrNull { it.id == x.id }?.name ?: "?"
    Sums.What.ROUND -> tr("Everything else")
}

/** "How this number is made": its lines, the result, and what the number means. */
@Composable
fun SumSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt, ask: SumAsk, onClose: () -> Unit) {
    val p = P
    val l = vm.ledger
    val lines = Sums.of(l, ask.of, ask.month ?: l.curMonth, ask.trip)
    val sum = lines.sumOf { it.cents }
    fun money(c: Long) = (if (c < 0) "−" else "") + fmt.small(kotlin.math.abs(c))
    BottomPanel(sumTitle(l, ask), onClose) {
        EvenText(tr("How this number is made"), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Card {
            lines.forEach {
                SumLine(lineName(l, it, ask), money(it.cents), p.text)
                if (it.what == Sums.What.DUE) AheadLines(vm, fmt, Sums.due(l, ask.of, ask.month ?: l.curMonth, ask.trip))
            }
            if (lines.isEmpty()) EvenText(tr("Nothing yet"), color = p.muted, fontSize = 14.sp)
            Gap(6.dp); Divider(); Gap(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sumTitle(l, ask), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(money(sum), style = num(16.sp, FontWeight.SemiBold, if (sum < 0) p.over else p.text), maxLines = 1, softWrap = false)
            }
        }
        val notYet = Sums.notYet(l, ask.of, ask.month ?: l.curMonth, ask.trip)
        if (notYet.isNotEmpty()) Card {
            EvenText(tr("Not counted yet"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Gap(4.dp)
            AheadLines(vm, fmt, notYet)
        }
        val s = vm.data.settings
        val note = when (ask.of) {
            Sums.Of.LEFT -> if (ask.trip || s.travelMode || s.limitMode != LimitMode.SPEND) null else l.freeAfterBills().let { could ->
                if (could < sum) tr("Careful: your accounts only have %1\$s free after bills.", money(could))
                else tr("Your accounts could cover %1\$s. The limit is what you want to spend, not what you have.", money(could))
            }
            Sums.Of.FREE_BILLS -> tr("What is free in your accounts, without money you set aside, minus cards and the bills still due this month.")
            Sums.Of.TOTAL -> tr("Accounts, cash and stocks. Money owed to you counts when it arrives.")
            Sums.Of.NET -> tr("Your accounts and the things you own, minus loans. Money owed to you counts when it arrives.")
            Sums.Of.FREE -> tr("Money in your accounts that isn't set aside, after what your cards owe.")
            Sums.Of.SAVED -> tr("Savings accounts, locked accounts, and what you set aside for goals or just so.")
            Sums.Of.STOCKS -> null
            Sums.Of.SPENT -> tr("What you buy day to day, minus money back. Recurring payments are counted on their own.")
        }
        if (note != null) EvenText(note, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (ui.tab != Tab.BUDGET && (ask.of == Sums.Of.LEFT || ask.of == Sums.Of.FREE_BILLS)) SoftButton(tr("Open Budget"), Modifier.fillMaxWidth(), fg = p.acc) { onClose(); ui.go(Tab.BUDGET) }
        if (ui.tab == Tab.HOME && ask.of == Sums.Of.TOTAL) SoftButton(tr("Open Money"), Modifier.fillMaxWidth(), fg = p.acc) { onClose(); ui.go(Tab.MONEY) }
    }
}

/** Payments and expected money by name and day, small under a line of the sum (30 Dec pick 3A). */
@Composable
private fun AheadLines(vm: WalletViewModel, fmt: Fmt, items: List<Ledger.Ahead>) {
    val p = P
    items.forEach { x ->
        val name = if (x.hidden) tr("Hidden") else x.name.ifBlank { tr("Payment") }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(name + " · " + (x.date?.let { dateText(it, vm.today) } ?: tr("No date")), color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text((if (x.income) "+" else "−") + fmt.small(x.cents), style = num(13.sp, FontWeight.Medium, if (x.income) p.moneyIn else p.muted), maxLines = 1, softWrap = false)
        }
    }
}

/** "+280 € expected on 20 Dec, not counted yet" under Home's bar; null when nothing is expected this month (30 Dec pick 2A). */
internal fun expectedText(l: Ledger, fmt: Fmt, today: java.time.LocalDate): String? {
    val xs = l.expectedIn
    if (xs.isEmpty()) return null
    val sum = "+" + fmt.small(xs.sumOf { it.cents })
    val last = xs.last().date
    return when {
        last == null || last.isBefore(today) -> tr("%1\$s expected, not counted yet", sum)
        // Its pay already covers the month's bills in what is left (2 Jan).
        l.payCovers > 0 -> tr("%1\$s expected by %2\$s, pays this month's bills first", sum, dateText(last, today))
        xs.size == 1 -> tr("%1\$s expected on %2\$s, not counted yet", sum, dateText(last, today))
        else -> tr("%1\$s expected by %2\$s, not counted yet", sum, dateText(last, today))
    }
}

private fun worthStocks(l: Ledger): String {
    val depots = l.data.accounts.filter { it.kind == app.simplewallet.core.AccountKind.DEPOT }
    return if (depots.isNotEmpty() && depots.all { it.crypto }) tr("Crypto") else if (depots.any { app.simplewallet.core.Crypto.hasCoins(it) }) tr("Stocks & crypto") else tr("Stocks")
}

/** Net worth as one bar with names (25 Dec pick 47 B): the parts always add up to the number above. */
@Composable
internal fun WorthBar(ui: Ui, l: Ledger, fmt: Fmt) {
    val p = P
    val parts = listOfNotNull(
        Sums.Of.FREE to Triple(tr("Free to spend"), Worth.free(l), p.text),
        Sums.Of.SAVED to Triple(tr("Set aside, goals and savings"), Worth.saved(l), p.cat(0xFFFBBF24)),
        (Sums.Of.STOCKS to Triple(worthStocks(l), Worth.stocks(l), p.cat(0xFFA78BFA))).takeIf { l.data.accounts.any { a -> a.kind == app.simplewallet.core.AccountKind.DEPOT } },
        (Sums.Of.NET to Triple(tr("Things you own"), l.data.things.sumOf { it.valueCents }, p.cat(0xFF38BDF8))).takeIf { l.data.things.isNotEmpty() },
        (Sums.Of.NET to Triple(tr("Loans"), -app.simplewallet.core.Loans.openTotal(l), p.warn)).takeIf { l.data.loans.isNotEmpty() }
    )
    val sum = parts.sumOf { it.second.second.coerceAtLeast(0) }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(p.surface2), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            parts.forEach { (_, x) -> if (x.second > 0) Box(Modifier.weight((x.second.toFloat() / sum).coerceAtLeast(0.01f)).height(14.dp).background(x.third)) }
        }
        Gap(4.dp)
        parts.forEach { (of, x) ->
            Row(Modifier.fillMaxWidth().tap { ui.sum = SumAsk(of) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(x.third))
                Text(x.first, color = p.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text((if (x.second < 0) "−" else "") + fmt.big(kotlin.math.abs(x.second)), style = num(15.sp, FontWeight.SemiBold, if (x.second < 0) p.over else p.text), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A recurring payment's picture, the same everywhere (25 Dec pick 52 A): its category's, a letter only without one. */
@Composable
internal fun RecPicture(d: app.simplewallet.core.WalletData, r: Recurring, size: androidx.compose.ui.unit.Dp) {
    val p = P
    val cat = recCategory(d, r)
    if (cat != null) p.cat(cat.color).let { col -> Chip(catIcon(cat), col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, size, size / 2, size / 3) }
    else if (r.isMove) Chip("move", p.surface2, p.muted, size, size / 2, size / 3)
    else p.tone(androidx.compose.ui.graphics.Color(r.color)).let { c ->
        Box(Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(c), contentAlignment = Alignment.Center) {
            Text(r.name.take(1).uppercase(), color = inkOn(c), fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** A day's name with what it cost and brought (25 Dec pick 51 A); lent, moved and set-aside money isn't in it. */
@Composable
internal fun DayHeader(name: String, l: Ledger, txs: List<Tx>, fmt: Fmt, first: Boolean) {
    val p = P
    val (out, new) = Flow.sums(l, txs)
    val sum = listOfNotNull(
        if (out > 0) tr("Spent %1\$s", fmt.small(out)) else if (out < 0) tr("%1\$s back", fmt.small(-out)) else null,
        if (new > 0) (if (out != 0L) tr("received %1\$s", fmt.small(new)) else tr("Received %1\$s", fmt.small(new))) else null
    ).joinToString(" · ")
    Row(Modifier.fillMaxWidth().padding(top = if (first) 12.dp else 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
        if (sum.isNotEmpty()) Text(sum, style = num(12.sp, FontWeight.Medium, p.muted), maxLines = 1, softWrap = false)
    }
}

/** The day a month starts, tapped instead of counted up (25 Dec pick 56 A). */
@Composable
internal fun DayGrid(day: Int, onPick: (Int) -> Unit) {
    val p = P
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..31).chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { n ->
                    val on = n == day
                    Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) p.acc else p.surface2).tap { onPick(n) }, contentAlignment = Alignment.Center) {
                        Text("$n", style = num(14.sp, if (on) FontWeight.Bold else FontWeight.Medium, if (on) p.accInk else p.text))
                    }
                }
                repeat(7 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** A category's bills in a month, above its entries (25 Dec pick 53 A). */
@Composable
internal fun CategoryBills(vm: WalletViewModel, ui: Ui, fmt: Fmt, categoryId: String, month: YearMonth) {
    val l = vm.ledger
    val items = l.recurringOut(month).filter { it.categoryId == categoryId }
    if (items.isEmpty()) return
    val p = P
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            EvenText(if (app.simplewallet.core.Limits.billsInCategories(vm.data, month)) tr("↻ Recurring · counted in your limit") else tr("↻ Recurring · not in your limit"),
                color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
            items.forEachIndexed { i, x ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().tap { x.sourceId?.let { id -> if (vm.data.recurring.any { it.id == id }) ui.recurringOpen = id } }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(x.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (x.done) tr("Paid %1\$s", shortDate(x.date)) else tr("Comes on %1\$s", shortDate(x.date)), color = p.muted, fontSize = 12.sp)
                    }
                    Text(fmt.small(x.amountCents), style = num(15.sp, FontWeight.SemiBold, if (x.done) p.text else p.muted), maxLines = 1)
                }
            }
        }
    }
}

private fun span(x: Pair<YearMonth, YearMonth>): String = monthName(x.first).take(3) + "–" + monthName(x.second).take(3)

/** A category's last 12 months next to each other, with the average and one tap to make it the limit (25 Dec pick 57 A). */
@Composable
internal fun CategoryYear(vm: WalletViewModel, fmt: Fmt, cat: Category, month: YearMonth, onMonth: (YearMonth) -> Unit) {
    val p = P
    val y = remember(vm.data, cat.id) { CatYear.of(vm.ledger, cat.id) }
    val col = p.cat(cat.color)
    val top = maxOf(y.months.maxOf { it.second }, y.averageCents ?: 0, 1L)
    Card {
        EvenText(tr("On average a month"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(y.averageCents?.let { fmt.small(it) } ?: "–", style = num(30.sp, FontWeight.SemiBold, p.text), maxLines = 1)
        Gap(12.dp)
        Box(Modifier.fillMaxWidth().height(110.dp)) {
            Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                y.months.forEach { (m, c) ->
                    Box(Modifier.weight(1f).height(110.dp).tap { onMonth(m) }.semanticsLabel(monthName(m) + ", " + fmt.small(c)), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().height((108f * c / top).coerceAtLeast(2f).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (c == 0L) p.track else if (m == month) col else col.copy(alpha = 0.5f)))
                    }
                }
            }
            y.averageCents?.takeIf { it > 0 }?.let { a ->
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                    val h = size.height - 108.dp.toPx() * a / top
                    drawLine(p.muted, androidx.compose.ui.geometry.Offset(0f, h), androidx.compose.ui.geometry.Offset(size.width, h), 1.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                }
            }
        }
        Gap(4.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            y.months.forEach { (m, _) -> Text(monthName(m).take(1).uppercase(), color = if (m == month) p.text else p.muted, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        Gap(10.dp)
        val t = y.trend
        EvenText(when {
            y.averageCents == null -> tr("The average comes once your first month is over.")
            t == null -> tr("After six months you see here whether it goes up or down.")
            t.up == null -> tr("Quite steady over the year.")
            t.up == true -> tr("Going up: %1\$s a month in %2\$s, %3\$s in %4\$s.", fmt.small(t.fromCents), span(t.from), fmt.small(t.toCents), span(t.to))
            else -> tr("Going down: %1\$s a month in %2\$s, %3\$s in %4\$s.", fmt.small(t.fromCents), span(t.from), fmt.small(t.toCents), span(t.to))
        }, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
    if (y.limitCents > 0 && y.limitCents != cat.limitCents) {
        Gap(10.dp)
        SoftButton(tr("Set a limit of %1\$s", fmt.plain(y.limitCents)), Modifier.fillMaxWidth(), fg = p.acc) {
            vm.update(tr("Limit set to %1\$s", app.simplewallet.core.Money.format(y.limitCents))) { app.simplewallet.core.Ops.updateCategory(it, cat.copy(limitCents = y.limitCents)) }
        }
    }
}
