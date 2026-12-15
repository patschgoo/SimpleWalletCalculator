package app.simplewallet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.CalItem
import app.simplewallet.core.CalSum
import app.simplewallet.core.Category
import app.simplewallet.core.Cents
import app.simplewallet.core.Ledger
import app.simplewallet.core.MoneyCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/** Colours for the calendar: your money in/out colours, softer for what is still coming. */
private class CalColors(val out: Color, val inn: Color) {
    val comingOut = out.copy(alpha = 0.55f)
    val comingIn = inn.copy(alpha = 0.6f)
}

/** Past spending and income, and what is still coming, by day, month and year (Budget › Calendar). */
@Composable
fun MoneyCalendarView(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val today = vm.today
    val cal = MoneyCalendar(Ledger(vm.data, today))
    val col = CalColors(p.moneyOut, p.moneyIn)
    // Week = 3 so saved choices (0 Day, 1 Month, 2 Year) keep their meaning.
    Segmented(listOf(0 to tr("Day"), 3 to tr("Week"), 1 to tr("Month"), 2 to tr("Year")), ui.calMode, { ui.calMode = it })
    when (ui.calMode) {
        0 -> DayView(cal, ui, fmt, col, today, vm.data.categories)
        3 -> WeekView(cal, ui, fmt, col, today, vm.data.categories)
        2 -> YearView(cal, ui, fmt, col, today)
        else -> MonthView(cal, ui, fmt, col, today, vm.data.categories)
    }
}

@Composable
internal fun StepHeader(title: String, sub: String?, onBack: () -> Unit, onNext: () -> Unit, extra: (@Composable () -> Unit)? = null) {
    val p = P
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).tap(onBack).semanticsLabel(tr("Earlier")), contentAlignment = Alignment.Center) { LineIcon("back", p.text, 16.dp) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (sub != null) Text(sub, color = p.muted, fontSize = 12.sp, maxLines = 1)
        }
        extra?.invoke()
        Box(Modifier.size(48.dp).clip(CircleShape).tap(onNext).semanticsLabel(tr("Later")), contentAlignment = Alignment.Center) { LineIcon("chevron", p.text, 16.dp) }
    }
}

@Composable
private fun Totals(s: CalSum, fmt: Fmt, col: CalColors, spentLabel: String) {
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(spentLabel, fmt.small(s.spent), col.out, Modifier.weight(1f), 14.sp)
            Stat(tr("Received"), fmt.small(s.received), col.inn, Modifier.weight(1f), 14.sp)
        }
        if (s.comingOut > 0 || s.comingIn > 0) {
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(tr("Still to pay"), fmt.small(s.comingOut), col.comingOut, Modifier.weight(1f), 14.sp)
                Stat(tr("Still coming in"), fmt.small(s.comingIn), col.comingIn, Modifier.weight(1f), 14.sp)
            }
        }
    }
}

@Composable
private fun Legend(col: CalColors) {
    val p = P
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun dot(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Text(" $t", color = p.muted, fontSize = 11.sp)
        }
        dot(col.out, tr("spent")); dot(col.inn, tr("in")); dot(col.comingOut, tr("to pay")); dot(col.comingIn, tr("coming in"))
    }
}

// ---------- month ----------

@Composable
private fun MonthView(cal: MoneyCalendar, ui: Ui, fmt: Fmt, col: CalColors, today: LocalDate, cats: List<Category>) {
    val p = P
    val m = ui.calMonth ?: YearMonth.from(today)
    val days = cal.days(m)
    // With a payday month start the calendar still shows calendar months, and says so (audit 4 pick 12B).
    val custom = cal.calendarLabel
    StepHeader(if (m.year == today.year) monthName(m) else "${monthName(m)} ${m.year}", if (custom) tr("Calendar month") else null,
        { ui.calMonth = m.minusMonths(1); ui.calPicked = null }, { ui.calMonth = m.plusMonths(1); ui.calPicked = null })
    Card(padding = 8.dp) {
        Row(Modifier.fillMaxWidth()) {
            (0L..6L).map { app.simplewallet.core.Region.firstDay.plus(it) }.forEach { w ->
                Text(w.getDisplayName(TextStyle.SHORT, appLocale()).take(2), color = p.muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        Gap(4.dp)
        val lead = (m.atDay(1).dayOfWeek.value - app.simplewallet.core.Region.firstDay.value + 7) % 7
        val cells = lead + m.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (c in 0 until 7) {
                    val n = r * 7 + c - lead + 1
                    if (n < 1 || n > m.lengthOfMonth()) { Box(Modifier.weight(1f)); continue }
                    val date = m.atDay(n)
                    DayCell(date, days[date], date == today, date == ui.calPicked, fmt, col, Modifier.weight(1f)) {
                        ui.calPicked = if (ui.calPicked == date) null else date
                    }
                }
            }
        }
    }
    Legend(col)
    ui.calPicked?.takeIf { YearMonth.from(it) == m }?.let { d ->
        DayList(cal.items(d, d), d, today, fmt, col, cats, header = true) { ui.showEntries(EntryFilter(dayTitle(d), from = d, to = d)) }
    }
    Totals(days.values.fold(CalSum()) { a, b -> a + b }, fmt, col, if (m == YearMonth.from(today)) tr("Paid so far, bills too") else tr("Paid, bills too"))
}

@Composable
private fun DayCell(date: LocalDate, s: CalSum?, isToday: Boolean, picked: Boolean, fmt: Fmt, col: CalColors, modifier: Modifier, onClick: () -> Unit) {
    val p = P
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier.height(58.dp).clip(shape).background(if (picked) p.accSoft else p.surface2)
            .then(if (isToday) Modifier.border(2.dp, p.acc, shape) else Modifier)
            .tap(onClick).semanticsLabel(
                date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d. MMMM", appLocale())) +
                    (s?.let { x -> listOfNotNull(x.spent.takeIf { it > 0 }?.let { tr("spent %1\$s", fmt.short(it)) }, x.received.takeIf { it > 0 }?.let { tr("received %1\$s", fmt.short(it)) }).joinToString(", ").takeIf { it.isNotEmpty() }?.let { ", $it" } } ?: "")
            ).padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("${date.dayOfMonth}", color = if (isToday) p.acc else p.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        if (s != null) {
            val lines = listOfNotNull(
                s.spent.takeIf { it > 0 }?.let { "−" + fmt.short(it) to col.out },
                s.received.takeIf { it > 0 }?.let { "+" + fmt.short(it) to col.inn },
                s.comingOut.takeIf { it > 0 }?.let { fmt.short(it) to col.comingOut },
                s.comingIn.takeIf { it > 0 }?.let { "+" + fmt.short(it) to col.comingIn }
            ).take(2)
            lines.forEach { (t, c) -> Text(t, style = num(11.sp, FontWeight.SemiBold, c), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) }
        }
    }
}

// ---------- week (14 Dec picks 1B, 2A) ----------

@Composable
private fun WeekView(cal: MoneyCalendar, ui: Ui, fmt: Fmt, col: CalColors, today: LocalDate, cats: List<Category>) {
    val p = P
    val start = ui.calWeek ?: cal.weekStart(today)
    val end = start.plusDays(6)
    val days = cal.week(start)
    val thisWeek = cal.weekStart(today)
    val sub = when (start) {
        thisWeek -> tr("This week")
        thisWeek.minusDays(7) -> tr("Last week")
        thisWeek.plusDays(7) -> tr("Next week")
        else -> null
    }
    val title = if (start.month == end.month) "${start.dayOfMonth}.–" + shortDate(end, end.year != today.year) else shortDate(start) + " – " + shortDate(end, end.year != today.year)
    StepHeader(title, sub, { ui.calWeek = start.minusDays(7); ui.calPicked = null }, { ui.calWeek = start.plusDays(7); ui.calPicked = null })
    // The picked day: tapped, else today in this week, else the last day with something.
    val picked = ui.calPicked?.takeIf { !it.isBefore(start) && !it.isAfter(end) }
        ?: today.takeIf { !it.isBefore(start) && !it.isAfter(end) }
        ?: (0L..6L).map { start.plusDays(it) }.lastOrNull { days[it]?.isEmpty == false } ?: start
    val max = (0L..6L).maxOf { i -> days[start.plusDays(i)]?.let { maxOf(it.spent, it.comingOut) } ?: 0L }.coerceAtLeast(1L)
    Card(padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (i in 0L..6L) {
                val d = start.plusDays(i)
                val s = days[d] ?: CalSum()
                val v = if (s.spent > 0) s.spent else s.comingOut
                val isPicked = d == picked
                val isToday = d == today
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (isPicked) p.accSoft else Color.Transparent)
                        .tap { ui.calPicked = d }.semanticsLabel(dayTitle(d) + if (v > 0) ", " + fmt.short(v) else "").padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(if (v > 0) fmt.short(v) else "", style = num(10.sp, FontWeight.Medium, p.muted), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                    Box(Modifier.height(110.dp).width(22.dp), contentAlignment = Alignment.BottomCenter) {
                        val h = if (v > 0) (110f * v / max).coerceAtLeast(4f) else 3f
                        Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(when { s.spent > 0 -> p.acc; s.comingOut > 0 -> col.comingOut; else -> p.track }))
                    }
                    Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, appLocale()).take(2), color = if (isToday || isPicked) p.acc else p.muted, fontSize = 11.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    Text("${d.dayOfMonth}", color = if (isToday || isPicked) p.acc else p.muted, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
    DayList(cal.items(picked, picked), picked, today, fmt, col, cats, header = true) { ui.showEntries(EntryFilter(dayTitle(picked), from = picked, to = picked)) }
    Legend(col)
    // Audit 4 pick 14C: everyday spending minus refunds, as on the week widget; bills on their own line.
    val (total, sp) = cal.weekTotal(start)
    Totals(total, fmt, col, tr("Spent this week"))
    if (sp.bills > 0) EvenText(billsLine(sp, fmt.small(sp.bills)), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
    // Compared with the same weekdays of the week before (pick 2A): green when less, orange when more.
    cal.vsLastWeek(start)?.takeIf { it != 0L }?.let { diff ->
        val running = !today.isAfter(end)
        EvenText(
            if (diff < 0) (if (running) tr("%1\$s less than last week by today", fmt.small(-diff)) else tr("%1\$s less than the week before", fmt.small(-diff)))
            else (if (running) tr("%1\$s more than last week by today", fmt.small(diff)) else tr("%1\$s more than the week before", fmt.small(diff))),
            color = if (diff < 0) p.pos else p.warn, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

// ---------- day ----------

@Composable
private fun DayView(cal: MoneyCalendar, ui: Ui, fmt: Fmt, col: CalColors, today: LocalDate, cats: List<Category>) {
    val d = ui.calDay ?: today
    val diff = java.time.temporal.ChronoUnit.DAYS.between(today, d)
    val sub = when {
        diff == 0L -> tr("Today")
        diff == 1L -> tr("Tomorrow")
        diff == -1L -> tr("Yesterday")
        diff > 0 -> tr("in %1\$s days", diff)
        else -> tr("%1\$s days ago", -diff)
    }
    StepHeader(dayTitle(d), sub, { ui.calDay = d.minusDays(1) }, { ui.calDay = d.plusDays(1) })
    val items = cal.items(d, d)
    DayList(items, d, today, fmt, col, cats, header = false)
    if (items.any { !it.coming }) TextButtonSmall(tr("See entries")) { ui.showEntries(EntryFilter(dayTitle(d), from = d, to = d)) }
    Legend(col)
}

private fun dayTitle(d: LocalDate): String =
    d.dayOfWeek.getDisplayName(TextStyle.SHORT, appLocale()) + " " + shortDate(d)

@Composable
private fun DayList(items: List<CalItem>, d: LocalDate, today: LocalDate, fmt: Fmt, col: CalColors, cats: List<Category>, header: Boolean, onOpen: (() -> Unit)? = null) {
    val p = P
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            if (header) Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(dayTitle(d) + if (d.isAfter(today)) " · " + tr("coming") else "", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                // Booked entries of the day open on their own page, where each can be changed.
                if (onOpen != null && items.any { !it.coming }) TextButtonSmall(tr("See entries"), onClick = onOpen)
            }
            if (items.isEmpty()) EvenText(if (d.isAfter(today)) tr("Nothing due on this day.") else tr("Nothing spent or received on this day."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp))
            items.forEachIndexed { i, it ->
                if (i > 0 || header) Divider()
                // Same icon tile as the List view; the category name goes under the entry's name.
                val cat = cats.firstOrNull { c -> c.id == it.categoryId }
                    ?: if (it.income && it.source == "tx") cats.firstOrNull { c -> c.isIncome } else null
                val (icon, tint) = when {
                    cat != null -> catIcon(cat) to p.cat(cat.color)
                    it.source == "recurring" -> "repeat" to p.cat(0xFF0D9488)
                    it.income -> "arrowIn" to p.cat(0xFF16A34A)
                    else -> "grid" to p.cat(0xFF64748B)
                }
                val title = it.title.ifBlank { tr("Entry") }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip(icon, tint.copy(alpha = if (p.dark) 0.18f else 0.12f), tint)
                    Column(Modifier.weight(1f)) {
                        Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val what = when (it.source) {
                            "recurring" -> tr("Recurring")
                            "planned" -> if (it.date == today && d == today) tr("Planned · due") else tr("Planned")
                            "owed" -> tr("Expected")
                            else -> if (it.coming) tr("Dated later") else null
                        }
                        val sub = listOfNotNull(cat?.name?.takeIf { n -> n != title }, what).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val c = when { it.coming && it.income -> col.comingIn; it.coming -> col.comingOut; it.income -> col.inn; else -> col.out }
                    Text((if (it.income) "+" else "−") + fmt.small(it.cents), style = num(15.sp, FontWeight.SemiBold, c), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// ---------- year ----------

@Composable
private fun YearView(cal: MoneyCalendar, ui: Ui, fmt: Fmt, col: CalColors, today: LocalDate) {
    val p = P
    val y = ui.calYear ?: today.year
    val months = cal.months(y)
    val total = months.values.fold(CalSum()) { a, b -> a + b }
    // Tiles | Bars is a small icon switch in the year header, so the calendar has no third selector row.
    StepHeader("$y", tr("Spent %1\$s", fmt.small(total.spent)), { ui.calYear = y - 1 }, { ui.calYear = y + 1 }) {
        TilesBarsSwitch(ui.calYearChart) { ui.calYearChart = it }
    }
    if (!ui.calYearChart) {
        for (r in 0 until 4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in 0 until 3) {
                    val m = YearMonth.of(y, r * 3 + c + 1)
                    MonthTile(m, months[m] ?: CalSum(), m == YearMonth.from(today), fmt, col, Modifier.weight(1f)) {
                        ui.calMonth = m; ui.calPicked = null; ui.calMode = 1
                    }
                }
            }
        }
    } else {
        YearChart(months, today, col)
        val past = months.filter { it.key <= YearMonth.from(today) && it.value.spent > 0 }
        if (past.isNotEmpty()) Card {
            val top = past.maxBy { it.value.spent }
            Row { EvenText(tr("Highest: %1\$s", monthName(top.key)), color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(fmt.small(top.value.spent), style = num(14.sp, FontWeight.SemiBold, col.out)) }
            Gap(6.dp)
            Row { EvenText(tr("Average month"), color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(fmt.small(past.values.sumOf { it.spent } / past.size), style = num(14.sp, FontWeight.SemiBold, p.text)) }
        }
    }
    Legend(col)
    Totals(total, fmt, col, tr("Paid, bills too"))
}

/** Two small icon buttons: tiles (a grid of months) or bars (a chart of the year). */
@Composable
private fun TilesBarsSwitch(bars: Boolean, onPick: (Boolean) -> Unit) {
    val p = P
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(p.surface2).padding(3.dp)) {
        listOf(false to "grid", true to "bars").forEach { (b, icon) ->
            val on = b == bars
            Box(
                Modifier.size(width = 40.dp, height = 42.dp).clip(RoundedCornerShape(8.dp)).background(if (on) p.accSoft else Color.Transparent)
                    .tap { onPick(b) }.semanticsLabel(if (b) tr("Bars") else tr("Tiles")),
                contentAlignment = Alignment.Center
            ) { LineIcon(icon, if (on) p.acc else p.muted, 18.dp) }
        }
    }
}

@Composable
private fun MonthTile(m: YearMonth, s: CalSum, now: Boolean, fmt: Fmt, col: CalColors, modifier: Modifier, onClick: () -> Unit) {
    val p = P
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(if (now) p.accSoft else p.surface).then(if (p.dark || now) Modifier.border(1.dp, if (now) p.acc else p.edge, shape) else Modifier)
            .tap(onClick).semanticsLabel(monthName(m)).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(m.month.getDisplayName(TextStyle.SHORT, appLocale()), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        @Composable fun line(t: String, c: Color, size: TextUnit = 13.sp) = Text(t, style = num(size, FontWeight.SemiBold, c), maxLines = 1, softWrap = false)
        if (s.isEmpty) line("–", p.muted)
        if (s.spent > 0) line("−" + fmt.short(s.spent), col.out)
        if (s.comingOut > 0) line(fmt.short(s.comingOut), col.comingOut, 12.sp)
        if (s.received + s.comingIn > 0) line("+" + fmt.short(s.received + s.comingIn), if (s.comingIn > s.received) col.comingIn else col.inn, 12.sp)
    }
}

@Composable
private fun YearChart(months: Map<YearMonth, CalSum>, today: LocalDate, col: CalColors) {
    val p = P
    val list = months.toList().sortedBy { it.first }
    val max = list.maxOf { it.second.spent + it.second.comingOut }.coerceAtLeast(1)
    Card {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val gap = 6.dp.toPx()
            val w = (size.width - gap * 11) / 12
            list.forEachIndexed { i, (_, s) ->
                val x = i * (w + gap)
                val hs = size.height * s.spent / max
                val hc = size.height * s.comingOut / max
                if (hs > 0) drawRoundRect(col.out, Offset(x, size.height - hs), Size(w, hs), CornerRadius(4.dp.toPx()))
                if (hc > 0) drawRoundRect(col.comingOut, Offset(x, size.height - hs - hc), Size(w, hc), CornerRadius(4.dp.toPx()))
            }
        }
        Gap(4.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { (m, _) ->
                Text(m.month.getDisplayName(TextStyle.NARROW, appLocale()), color = if (m == YearMonth.from(today)) p.acc else p.muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** "+ bills 900 € (Rent)": the week's recurring and planned payments, shown apart from everyday spending (pick 14C). */
internal fun billsLine(sp: app.simplewallet.core.Ledger.SpendIn, amount: String): String =
    if (sp.billNames.isEmpty()) tr("+ bills %1\$s", amount)
    else tr("+ bills %1\$s (%2\$s)", amount, sp.billNames.take(2).joinToString(", ") + if (sp.billNames.size > 2) " …" else "")
