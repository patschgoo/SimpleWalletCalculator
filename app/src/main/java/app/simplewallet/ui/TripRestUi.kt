@file:OptIn(ExperimentalLayoutApi::class)

package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Goal
import app.simplewallet.core.Goals
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.MonthRest
import app.simplewallet.core.Ops
import app.simplewallet.core.PastTrip
import app.simplewallet.core.Trip
import java.time.LocalDate
import java.time.YearMonth

// ---------------- what is left when a month ends (25 Dec picks 75 A and B) ----------------

internal fun restName(vm: WalletViewModel, to: String?): String = when (to) {
    null -> tr("Ask me")
    MonthRest.SAVE -> tr("Just savings")
    else -> vm.data.goals.firstOrNull { it.id == to }?.let { goalName(it) } ?: tr("Ask me")
}

@Composable
private fun RestPill(vm: WalletViewModel, to: String, on: Boolean, onPick: () -> Unit) {
    val g = vm.data.goals.firstOrNull { it.id == to }
    if (g == null) Pill(tr("Just savings"), on, "piggy") { onPick() } else Pill(goalName(g), on, GOAL_TAG_ICON, P.cat(g.color)) { onPick() }
}

/** The month-end card: how it went, and what is left goes where you tap. */
@Composable
internal fun WrapUpCard(vm: WalletViewModel, w: Ops.WrapUp, fmt: Fmt) {
    val p = P
    val d = vm.data
    val to = MonthRest.targets(d, w, vm.today)
    var pick by remember { mutableStateOf<String?>(null) }
    var always by remember { mutableStateOf(false) }
    // One choice only: it is picked. Otherwise yours to tap.
    val on = pick?.takeIf { it in to } ?: to.singleOrNull() ?: MonthRest.SAVE.takeIf { it in to && d.settings.limitMode == app.simplewallet.core.LimitMode.KEEP }
    val most = on?.let { MonthRest.room(d, w, it, vm.today) } ?: 0L
    // "Keep at least": what is left counts as saved, all of it or the part you type (2 Jan pick 1A).
    val keep = d.settings.limitMode == app.simplewallet.core.LimitMode.KEEP
    var typed by remember { mutableStateOf<String?>(null) }
    val c = typed?.let { (Money.parse(it) ?: 0L).coerceIn(0L, most) } ?: most
    Card {
        EvenText(tr("%1\$s is done", monthName(w.month)), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        // A payday month start: say which days the month ran (audit 4 pick 12B).
        val per = vm.ledger.period
        if (per.custom) EvenText(shortDate(per.start(w.month)) + " – " + shortDate(per.end(w.month)), color = p.muted, fontSize = 12.sp)
        Gap(4.dp)
        if (w.stats.limitCents > 0) LimitSum(w.stats, fmt) else SumLine(tr("Everyday spending"), fmt.small(w.stats.spentCents), p.text)
        Gap(6.dp)
        if (to.isEmpty()) {
            // Bills with no pay expected in time can still need it: then say so instead of "still free to spend".
            val needed = keep && w.leftover > 0 && vm.ledger.barStats.leftCents <= 0 && vm.ledger.stillDueThisMonth() > 0
            EvenText(if (needed) tr("%1\$s were left, but this month's bills still need them.", fmt.plain(w.leftover)) else if (keep) tr("A new month has started. You keep the same amount as before, and what was left is still free to spend.") else tr("A new month has started: your limit is back to full. Balances and savings stay as they are."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            Gap(12.dp)
            SoftButton(tr("Got it"), Modifier.fillMaxWidth(), bg = p.acc, fg = p.accInk) { vm.update { Ops.dismissWrapUp(it, vm.today) } }
            return@Card
        }
        EvenText(if (keep) tr("%1\$s are left. Count them as saved?", fmt.plain(w.leftover)) else tr("%1\$s left over. Put it into:", fmt.plain(w.leftover)), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(8.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            to.forEach { t -> RestPill(vm, t, t == on) { pick = t } }
        }
        if (on != null && most < w.leftover) { Gap(6.dp); EvenText(if (on == MonthRest.SAVE || most < Goals.room(vm.ledger, d.goals.first { it.id == on })) tr("Only %1\$s is free in your account now.", fmt.plain(most)) else tr("Only %1\$s is missing there.", fmt.plain(most)), color = p.muted, fontSize = 12.sp) }
        if (keep && on != null) {
            Gap(4.dp)
            if (typed == null) TextButtonSmall(tr("Only a part of it")) { typed = Money.toInput(most) }
            else AmountField(typed ?: "", { typed = it }, tr("Amount"), bg = p.surface2)
        }
        if (on != null) ToggleRow(tr("Always do this by itself"), null, always, { always = !always }) else Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(if (keep) tr("Keep to spend") else tr("Skip"), Modifier.weight(1f)) { vm.update { Ops.dismissWrapUp(it, vm.today) } }
            if (on != null) SoftButton(if (keep) trAs("btn.saveMoney %1\$s", "Save %1\$s").format(fmt.plain(c)) else tr("Set aside %1\$s", fmt.plain(c)), Modifier.weight(1f), bg = p.acc, fg = p.accInk) {
                if (c <= 0) return@SoftButton
                val auto = always
                vm.update(tr("%1\$s into %2\$s", fmt.plain(c), restName(vm, on))) { x -> MonthRest.apply(x, w, on, vm.today, c).let { if (auto) it.copy(settings = it.settings.copy(restTo = on)) else it } }
            }
        }
    }
}

/** The app did it by itself: says so once, with Undo. */
@Composable
internal fun RestDoneCard(vm: WalletViewModel, fmt: Fmt) {
    val p = P
    val r = vm.data.restDone ?: return
    val month = runCatching { YearMonth.parse(r.month) }.getOrNull() ?: return
    Card {
        EvenText(tr("%1\$s is done", monthName(month)), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Gap(4.dp)
        val name = if (vm.data.goals.any { it.id == r.to }) restName(vm, r.to) else tr("your goal")
        EvenText(if (r.to == MonthRest.SAVE) tr("%1\$s were left. They are set aside now, as you set it.", fmt.plain(r.cents)) else tr("%1\$s were left. They went into %2\$s, as you set it.", fmt.plain(r.cents), name), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (MonthRest.canUndo(vm.data, vm.today)) SoftButton(tr("Undo"), Modifier.weight(1f)) { vm.update(tr("%1\$s are free again", fmt.plain(r.cents))) { MonthRest.undo(it, vm.today) } }
            SoftButton(tr("OK"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { vm.remember { it.copy(restDone = null) } }
        }
    }
}

/** A planned payment that never got a date: still planned, a day, or gone (2 Jan pick 3A). */
@Composable
internal fun NoDateCard(vm: WalletViewModel, fmt: Fmt, x: app.simplewallet.core.Planned) {
    val p = P
    var pick by remember { mutableStateOf(false) }
    val name = x.name.ifBlank { vm.data.categories.firstOrNull { it.id == x.categoryId }?.name ?: tr("Payment") }
    Card {
        EvenText(tr("Still planning “%1\$s”?", name), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Gap(4.dp)
        EvenText(tr("%1\$s, without a date for %2\$s months.", fmt.plain(x.amountCents), app.simplewallet.core.NoDate.months(x, vm.today)), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Delete"), Modifier.weight(1f)) { vm.update(tr("%1\$s deleted", name)) { Ops.deletePlanned(it, x.id) } }
            SoftButton(tr("Still planned"), Modifier.weight(1f)) { vm.update(tr("I'll ask again in two months")) { app.simplewallet.core.NoDate.still(it, x.id, vm.today) } }
            SoftButton(tr("Pick a day"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { pick = true }
        }
    }
    if (pick) DatePickDialog(vm.today, { day -> pick = false; vm.update(tr("%1\$s is planned for %2\$s", name, dateText(maxOf(day, vm.today), vm.today))) { app.simplewallet.core.NoDate.setDay(it, x.id, maxOf(day, vm.today)) } }) { pick = false }
}

/** Settings › Budget: where a month's rest goes. */
@Composable
internal fun RestSheet(vm: WalletViewModel, onClose: () -> Unit) {
    val s = vm.data.settings
    BottomPanel(tr("What's left at the month's end"), onClose) {
        EvenText(tr("Asked on Home, or always put into the same place by itself. You can undo it there."), color = P.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fun set(to: String?) { vm.update(if (to == null) tr("Home asks each month") else tr("What's left goes into %1\$s", restName(vm, to))) { it.copy(settings = it.settings.copy(restTo = to)) }; onClose() }
            Pill(tr("Ask me"), s.restTo == null) { set(null) }
            (MonthRest.goals(vm.data).map { it.id } + MonthRest.SAVE).forEach { t -> RestPill(vm, t, s.restTo == t) { set(t) } }
        }
    }
}

// ---------------- will the goal work out (25 Dec pick 74 A) ----------------

/** "With 120 € it's done in May, not March", and the two ways out. */
@Composable
internal fun LateGoal(x: Goals.Late, pay: Long, by: LocalDate, onMove: () -> Unit, onUse: (Long) -> Unit) {
    val p = P
    // The same month: say the days.
    val same = YearMonth.from(x.doneOn) == YearMonth.from(by)
    fun name(d: LocalDate) = if (same) shortDate(d) else monthName(YearMonth.from(d)).let { if (it.any { c -> c.isDigit() } || d.year == LocalDate.now().year || YearMonth.from(x.doneOn).year == by.year) it else it + " " + d.year }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.accSoft).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LineIcon("flag", p.acc, 18.dp)
            EvenText(if (same) tr("With %1\$s it's done on %2\$s, not %3\$s", Money.format(pay), name(x.doneOn), name(by)) else tr("With %1\$s it's done in %2\$s, not %3\$s", Money.format(pay), name(x.doneOn), name(by)), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Change to %1\$s", name(x.doneOn)), Modifier.weight(1f), bg = p.surface2) { onMove() }
            x.enough?.let { c -> SoftButton(tr("Use %1\$s", Money.format(c)), Modifier.weight(1f), bg = p.surface2, fg = p.acc) { onUse(c) } }
        }
    }
}

// ---------------- trips (25 Dec picks 77 A, 78 A) ----------------

/** On the last day you gave: are you back? */
@Composable
internal fun BackHomeCard(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val until = vm.data.settings.tripUntil ?: return
    Card {
        EvenText(tr("Back from your trip?"), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Gap(4.dp)
        EvenText(tr("It was planned until %1\$s · so far %2\$s", rowDate(until, vm.today), fmt.plain(vm.ledger.tripSpent)), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Still away"), Modifier.weight(1f)) { vm.update(tr("Travel mode stays on until you end it")) { it.copy(settings = it.settings.copy(tripUntil = null)) } }
            SoftButton(tr("End trip"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { askEndTrip(vm, ui, fmt) }
        }
    }
}

internal fun tripTitle(t: PastTrip): String = t.name.ifBlank { tr("Trip") }

private fun tripDays(t: PastTrip, today: LocalDate): String = if (t.from == t.to) rowDate(t.from, today) else rowDate(t.from, today) + " – " + rowDate(t.to, today)

/** Every trip that is over, and what the picked one cost by category. */
@Composable
internal fun PastTripsScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    var open by remember { mutableStateOf<String?>(null) }
    var change by remember { mutableStateOf(false) }
    val t = d.trips.firstOrNull { it.id == open } ?: d.trips.firstOrNull()
    if (change && t != null) {
        var name by remember(t.id) { mutableStateOf(t.name) }
        BottomPanel(tripTitle(t), { change = false }) {
            InputField(name, { name = it.take(40) }, tr("Name, e.g. Rome"), icon = "pencil")
            FormFooter { BigButton(tr("Save")) { vm.update(tr("Saved")) { Trip.rename(it, t.id, name) }; change = false } }
            DeleteLine {
                vm.ask(tr("Delete %1\$s?", tripTitle(t)), tr("Its entries stay."), tr("Delete")) { vm.update(tr("%1\$s deleted", tripTitle(t))) { Trip.delete(it, t.id) }; change = false }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader(tr("Past trips")) { ui.page = null }
        if (t == null) { EvenText(tr("Trips you end show up here, with what they cost."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp)); return@Column }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                d.trips.forEachIndexed { i, x ->
                    if (i > 0) Divider()
                    MoneyRow("plane", tripTitle(x), fmt.big(x.cents), tripDays(x, vm.today) + " · " + tr("%1\$s a day", fmt.plain(x.perDay)), if (x.id == t.id && d.trips.size > 1) p.acc else null) { open = x.id }
                }
            }
        }
        SectionLabel(tripTitle(t)) { TextButtonSmall(tr("Change")) { change = true } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                t.parts.forEachIndexed { i, (id, c) ->
                    if (i > 0) Divider()
                    val cat = d.categories.firstOrNull { it.id == id }
                    val col = p.cat(cat?.color ?: 0xFF64748B)
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chip(cat?.let { catIcon(it) } ?: "grid", col.copy(alpha = if (p.dark) 0.18f else 0.12f), col)
                        Text(cat?.name ?: tr("Other"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(fmt.big(c), style = num(16.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
