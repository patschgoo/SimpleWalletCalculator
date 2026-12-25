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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Life
import app.simplewallet.core.Money
import app.simplewallet.core.MoneyIn
import app.simplewallet.core.Recur
import app.simplewallet.core.Recurring
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

// Ending, pausing and restarting recurring payments and income (22 Dec picks 1C 2A 3A 4A 5B 6A 7A+B 8A).

private fun shortMonth(m: Int): String = java.time.Month.of(m).getDisplayName(TextStyle.SHORT_STANDALONE, appLocale()).removeSuffix(".").replaceFirstChar { it.uppercase() }

/** "Mar 2027". */
fun monthYear(m: YearMonth): String = shortMonth(m.monthValue) + " " + m.year

/** Twelve months of a year to tap; months before [min] can't be picked. */
@Composable
fun MonthGrid(selected: YearMonth?, min: YearMonth, onPick: (YearMonth) -> Unit) {
    val p = P
    var year by remember { mutableIntStateOf((selected ?: min).year.coerceAtLeast(min.year)) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButtonBox("back", tr("One year back"), bg = p.surface2, tint = if (year > min.year) p.text else p.dash, size = 40.dp) { if (year > min.year) year-- }
            Text("$year", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            IconButtonBox("chevron", tr("One year on"), bg = p.surface2, size = 40.dp) { if (year < min.year + 50) year++ }
        }
        (0 until 3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..4).forEach { col ->
                    val m = YearMonth.of(year, row * 4 + col)
                    val on = m == selected
                    val ok = !m.isBefore(min)
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) p.acc else p.surface2)
                            .then(if (ok) Modifier.tap { onPick(m) } else Modifier),
                        contentAlignment = Alignment.Center
                    ) { Text(shortMonth(m.monthValue), color = if (on) p.accInk else if (ok) p.text else p.dash, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

/** "Last one: 1 Mar 2027 · 3 more, 7.950 € in total" for [r] with its end set. */
fun lastLine(r: Recurring, fmt: Fmt, today: LocalDate): String {
    val all = Life.dates(r).toList()
    val last = all.lastOrNull() ?: return tr("Nothing more comes before then.")
    return if (all.size == 1) tr("Last one: %1\$s", dateText(last, today))
    else tr("Last one: %1\$s · %2\$s more, %3\$s in total", dateText(last, today), all.size, recAmount(r.copy(amountCents = r.amountCents * all.size), fmt))
}

/** The form's "Ends" row under More options (pick 1C). [r] is the payment as typed so far. */
@Composable
fun EndsRow(end: YearMonth?, r: Recurring, fmt: Fmt, today: LocalDate, onPick: (YearMonth?) -> Unit) {
    val p = P
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Ends"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(LABEL_W))
        Pill(tr("Never"), end == null) { onPick(null) }
        Pill(end?.let { tr("After %1\$s", monthYear(it)) } ?: tr("Pick a month"), end != null, "calendar") { picking = true }
    }
    if (end != null) EvenText(lastLine(r.copy(endDate = end.atEndOfMonth()), fmt, today), color = p.muted, fontSize = 12.sp)
    if (picking) MonthDialog(tr("Last month"), end, YearMonth.from(r.nextDate), { picking = false }) { onPick(it) }
}

@Composable
internal fun MonthDialog(title: String, selected: YearMonth?, min: YearMonth, onClose: () -> Unit, onPick: (YearMonth) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(title) },
        text = { MonthGrid(selected, min) { onPick(it); onClose() } },
        confirmButton = {},
        dismissButton = { TextButtonSmall(tr("Cancel"), P.muted, onClose) },
        containerColor = P.surface
    )
}

/** "When does Salary end?": now, or after a month you pick (pick 2A). With an end already set it can be taken off again. */
@Composable
fun EndDialog(vm: WalletViewModel, r: Recurring, fmt: Fmt, onClose: () -> Unit, onEnded: () -> Unit = {}) {
    val p = P
    val had = r.endDate?.let { YearMonth.from(it) }
    var mode by remember(r.id) { mutableIntStateOf(2) } // 0 never, 1 now, 2 after a month
    // While paused with no restart date there is no next one, so the pick starts from this month.
    val min = maxOf(YearMonth.from(r.nextDate), YearMonth.from(vm.today))
    var month by remember(r.id) { mutableStateOf(maxOf(had ?: min, min)) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("When does %1\$s end?", r.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (had != null) Segmented(listOf(0 to tr("Never"), 1 to tr("Now"), 2 to tr("Month")), mode, { mode = it })
                else Segmented(listOf(1 to tr("Now"), 2 to tr("After a month")), mode, { mode = it })
                if (mode == 2) MonthGrid(month, min) { month = it }
                EvenText(
                    when (mode) {
                        0 -> tr("It goes on until you end it.")
                        1 -> tr("Nothing more from today. It moves to “Ended”, where you can restart it.")
                        else -> if (Life.isOpenPause(r)) tr("It is paused. If it's still paused then, it just ends.") else lastLine(r.copy(endDate = month.atEndOfMonth()), fmt, vm.today)
                    }, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
        },
        confirmButton = {
            TextButtonSmall(if (mode == 1) trAs("rec.endYes", "End") else tr("Save"), if (mode == 1) p.warn else p.acc) {
                when (mode) {
                    0 -> vm.update(tr("%1\$s goes on", r.name)) { Life.setEnd(it, r.id, null) }
                    1 -> { vm.update(tr("%1\$s ended · past payments stay", r.name)) { Life.endNow(it, r.id, vm.today) }; onEnded() }
                    else -> vm.update(tr("%1\$s ends after %2\$s", r.name, monthYear(month))) { Life.setEnd(it, r.id, month) }
                }
                onClose()
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted, onClose) },
        containerColor = p.surface
    )
}

/** Pause from now or a later month, for a set time or until you restart it (pick 4A). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PauseDialog(vm: WalletViewModel, r: Recurring, onClose: () -> Unit) {
    val p = P
    val today = vm.today
    var fromMonth by remember(r.id) { mutableStateOf<YearMonth?>(null) }
    var months by remember(r.id) { mutableStateOf<Int?>(1) }
    var picking by remember { mutableStateOf(false) }
    val from = fromMonth?.atDay(1) ?: today
    val after = Life.paused(r, from, months, today)
    AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("Pause %1\$s", r.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(trAs("pause.from", "From"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(tr("Now"), fromMonth == null) { fromMonth = null }
                    Pill(fromMonth?.let { monthYear(it) } ?: tr("Later"), fromMonth != null, "calendar") { picking = true }
                }
                Text(trAs("pause.for", "For"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 6, 12).forEach { m -> Pill(if (m == 1) tr("1 month") else tr("%1\$s months", m), months == m) { months = m } }
                    Pill(tr("Until I restart it"), months == null) { months = null }
                }
                val last = if (fromMonth == null) null else Life.dates(Life.noPause(r).copy(nextDate = r.pausedNext ?: r.nextDate)).takeWhile { it.isBefore(from) }.lastOrNull()
                val back = if (months == null) null else Life.dates(after).firstOrNull { !it.isBefore(from) }
                listOfNotNull(
                    last?.let { if (r.income) tr("Last one before the pause: %1\$s", dateText(it, today)) else tr("Last payment before the pause: %1\$s", dateText(it, today)) },
                    back?.let { tr("Starts again %1\$s", dateText(it, today)) }
                ).forEach { EvenText(it, color = p.muted, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButtonSmall(trAs("rec.pause", "Pause"), p.acc) {
                val m = months
                val msg = fromMonth?.let { tr("%1\$s pauses from %2\$s", r.name, monthYear(it)) } ?: tr("%1\$s paused", r.name)
                vm.update(msg) { Life.pause(it, r.id, from, m, vm.today) }
                onClose()
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted, onClose) },
        containerColor = p.surface
    )
    if (picking) MonthDialog(tr("Pause from"), fromMonth, YearMonth.from(today).plusMonths(1), { picking = false }) { fromMonth = it }
}

/** Restart asks only for the first date; everything else is kept (pick 3A). */
@Composable
fun RestartDialog(vm: WalletViewModel, r: Recurring, onClose: () -> Unit) {
    DatePickDialog(Life.nextStart(r, vm.today), { day ->
        vm.update(tr("%1\$s restarted", r.name)) { Life.restart(it, r.id, day, vm.today) }
    }, onClose)
}

/** "Back on 3 Apr" or "Until you restart it". */
fun pauseText(r: Recurring, today: LocalDate): String =
    if (Life.isOpenPause(r) || (r.pausedNext == null && r.pauseUntil == null)) tr("Until you restart it")
    else tr("Back on %1\$s", dateText(if (r.pausedNext != null) r.nextDate else Life.dates(r).firstOrNull { d -> r.pauseUntil?.let { !d.isBefore(it) } == true } ?: r.nextDate, today))

/** Under the totals (pick 6A): what isn't counted because it is paused, and the first month the totals change. */
@Composable
fun OutlookLines(vm: WalletViewModel, fmt: Fmt) {
    val p = P
    val l = vm.ledger
    val paused = vm.data.recurring.filter { Life.isPaused(it, vm.today) }
    val next = Life.nextChange(l, vm.today)
    if (paused.isEmpty() && next == null) return
    Gap(10.dp)
    Divider()
    Gap(10.dp)
    if (paused.size == 1) EvenText(tr("%1\$s is paused, %2\$s not counted", paused[0].name, fmt.small(l.perMonth(paused[0]))), color = p.muted, fontSize = 13.sp)
    else if (paused.isNotEmpty()) EvenText(tr("%1\$s are paused and not counted", paused.size), color = p.muted, fontSize = 13.sp)
    if (next != null) {
        val m = monthName(next.month)
        val worse = next.inCents - next.outCents < l.incomePerMonth - l.recurringPerMonth
        EvenText(
            when {
                next.inCents == l.incomePerMonth -> tr("From %1\$s: %2\$s to pay a month", m, fmt.small(next.outCents))
                next.inCents == 0L -> tr("From %1\$s: no money in, %2\$s to pay a month", m, fmt.small(next.outCents))
                else -> tr("From %1\$s: %2\$s in, %3\$s to pay a month", m, fmt.small(next.inCents), fmt.small(next.outCents))
            }, color = if (worse) p.warn else p.muted, fontSize = 13.sp, fontWeight = if (worse) FontWeight.SemiBold else FontWeight.Normal)
    }
}

fun endingTitle(e: Life.Ending, day: String): String = tr("Last %1\$s on %2\$s", e.rec.name, day)

/** What changes after the last one; [amount] writes an amount the way the place shows it. */
fun endingBody(d: app.simplewallet.core.WalletData, l: app.simplewallet.core.Ledger, r: Recurring, amount: (Long) -> String): String {
    val goals = Life.goalsFrom(d, r)
    val next = d.recurring.firstOrNull { it.follows == r.id && !Life.isOver(it) }
    return when {
        next != null -> tr("After that comes %1\$s.", next.name)
        !r.income -> tr("After that you pay %1\$s a month less.", amount(l.perMonth(r)))
        goals > 0 -> tr("After that %1\$s a month less comes in, and the %2\$s for your goals stops too.", amount(l.perMonth(r)), amount(goals))
        else -> tr("After that %1\$s a month less comes in.", amount(l.perMonth(r)))
    }
}

/** Home, two weeks before the last one (pick 7A): what stops, and Extend / Add new / OK. */
@Composable
fun EndingCards(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    var extend by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Life.headsUp(vm.data, vm.today).take(3).forEach { e ->
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip("calendar", p.warnSoft, p.warn)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        EvenText(endingTitle(e, dateText(e.last, vm.today)), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        EvenText(endingBody(vm.data, vm.ledger, e.rec) { fmt.small(it) }, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
                Gap(12.dp)
                ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(tr("Extend"), Modifier.weight(1f)) { extend = e.rec.id }
                    if (vm.data.recurring.none { it.follows == e.rec.id }) SoftButton(tr("Add new"), Modifier.weight(1f)) { ui.recurringForm = followForm(vm, e.rec) }
                    SoftButton(tr("OK"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) { vm.remember { Life.seen(it, e.rec.id) } }
                }
            }
        }
    }
    extend?.let { id -> vm.data.recurring.firstOrNull { it.id == id } }?.let { r -> EndDialog(vm, r, fmt, { extend = null }) }
}

/** "Add new" (pick 8A): the form filled in from [r], starting after its last one, with its goal amounts. */
fun followForm(vm: WalletViewModel, r: Recurring): RecurringForm {
    val job = r.income && (r.categoryId == null || r.categoryId == MoneyIn.SALARY)
    val goals = vm.data.goals.filter { !it.done && it.payIncome == r.id && it.payCents > 0 }.associate { it.id to Money.toInput(it.payCents) }
    return RecurringForm.edit(r).copy(editId = null, name = if (job) tr("New job") else r.name, first = Life.nextStart(r, vm.today),
        end = null, contractEnd = null, note = "", goalPay = if (r.income) goals else null, follows = r.id)
}
