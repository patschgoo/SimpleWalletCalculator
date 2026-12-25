package app.simplewallet.ui

import app.simplewallet.core.Goals
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import app.simplewallet.core.RecurringTotalStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.AskFirst
import app.simplewallet.core.Contracts
import app.simplewallet.core.Ledger
import app.simplewallet.core.Life
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Recur
import app.simplewallet.core.SavingsMode
import app.simplewallet.core.Recurring
import app.simplewallet.core.RepeatUnit
import java.time.LocalDate

val REC_COLORS = listOf(0xFF7FCBC2, 0xFFFFFFFF, 0xFFE91E63, 0xFFFF9800, 0xFF3447D4, 0xFF16A34A, 0xFF7C3AED, 0xFF1F2937)

@Composable
fun RecurringScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Its own "+ Add" (the big + always logs spending).
        PageHeader(tr("Recurring"), trailing = { Pill(tr("+ Add"), true) { ui.recurringForm = RecurringForm.new(vm.data.settings.defaultAccountId, vm.today) } }) { ui.page = null }
        RecurringBody(vm, ui, fmt)
    }
}

/** Opens the recurring list where the user wants it: its own page, or the Budget tab. */
fun openRecurring(ui: Ui, s: app.simplewallet.core.Settings) {
    ui.page = Page.RECURRING
}

/** The recurring payments and income list, used on its own page and in the Budget tab. */
@Composable
fun ColumnScope.RecurringBody(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    var totalView by rememberView(vm, app.simplewallet.core.Views.REC_TOTAL)
    var sortView by rememberView(vm, app.simplewallet.core.Views.REC_SORT)
    val yearly = totalView == 1
    val byPrice = sortView == 1
    val list = if (byPrice) d.recurring.sortedByDescending { l.perMonth(it) } else d.recurring.sortedBy { it.nextDate }
    LooksRecurringCard(vm, fmt)
    run {
        val perMonth = l.recurringPerMonth
        val incomeLine = @Composable {
            if (l.incomePerMonth > 0) Text(tr("Money in: +") + fmt.small(if (yearly) l.incomePerMonth * 12 else l.incomePerMonth) + (if (yearly) tr(" a year") else tr(" a month")), style = num(14.sp, FontWeight.SemiBold, p.moneyIn))
        }
        val payments = d.recurring.filter { !it.income && !it.isMove && Life.counts(it, vm.today) }
        when (d.settings.recurringTotalStyle) {
            RecurringTotalStyle.TILES -> Card {
                // The switch has its own row, so the total gets the full width and never wraps.
                // Small Month / Year switch beside the label, no explanation line (14 Dec "less space" pick 8A).
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EvenText(if (yearly) tr("Per year") else tr("Per month"), color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Box(Modifier.width(150.dp)) { Segmented(listOf(false to tr("Month"), true to tr("Year")), yearly, { totalView = if (it) 1 else 0 }, height = 36.dp, fontSize = 12.sp) }
                }
                val total = fmt.small(if (yearly) perMonth * 12 else perMonth)
                FitLine(total, num(fitSize(total, 32.sp, 14), FontWeight.SemiBold, p.text))
                Gap(4.dp)
                incomeLine()
                OutlookLines(vm, fmt)
            }
            RecurringTotalStyle.SPLIT -> Card(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvenText(if (yearly) tr("Per year") else tr("Per month"), color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Box(Modifier.width(150.dp)) { Segmented(listOf(false to tr("Month"), true to tr("Year")), yearly, { totalView = if (it) 1 else 0 }) }
                }
                val total = fmt.small(if (yearly) perMonth * 12 else perMonth)
                FitLine(total, num(fitSize(total, 40.sp, 11), FontWeight.SemiBold, p.text))
                if (payments.isNotEmpty()) {
                    Gap(12.dp)
                    val shares = payments.sortedByDescending { l.perMonth(it) }
                    val sum = shares.sumOf { l.perMonth(it) }.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        shares.forEach { r -> Box(Modifier.weight(l.perMonth(r).toFloat().coerceAtLeast(sum / 80f)).fillMaxHeight().background(recTint(d, r, p))) }
                    }
                }
                Gap(10.dp)
                incomeLine()
                EvenText(if (vm.data.settings.limitCountsRecurring) tr("Counts in your spending limit.") else tr("Not part of your spending limit."), color = p.muted, fontSize = 13.sp)
                OutlookLines(vm, fmt)
            }
            RecurringTotalStyle.DAYS30 -> Card(padding = 18.dp) {
                val today = vm.today
                val end = today.plusDays(29)
                val hits = HashMap<Int, Recurring>()
                var due = 0L
                d.recurring.filter { !it.income && !it.isMove }.forEach { r ->
                    for (x in Life.dates(r).takeWhile { !it.isAfter(end) }.take(40)) {
                        val i = l.daysUntil(x, today).toInt()
                        if (i >= 0) { hits.putIfAbsent(i, r); due += l.yourPart(Life.on(r, x)) }
                    }
                }
                EvenText(tr("Next 30 days"), color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                val dueText = fmt.small(due)
                FitLine(dueText, num(fitSize(dueText, 40.sp, 11), FontWeight.SemiBold, p.text))
                Gap(12.dp)
                Row(Modifier.fillMaxWidth().height(26.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                    (0 until 30).forEach { i ->
                        val r = hits[i]
                        Box(Modifier.weight(1f).height(if (r != null) 26.dp else 12.dp).clip(RoundedCornerShape(3.dp)).background(if (r != null) recTint(d, r, p) else p.surface2))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    EvenText(tr("Today"), color = p.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(dateText(end, today), color = p.muted, fontSize = 12.sp)
                }
                Gap(8.dp)
                Text(tr("Per month %1\$s · per year %2\$s", fmt.small(perMonth), fmt.small(perMonth * 12)), style = num(13.sp, FontWeight.Medium, p.muted))
                incomeLine()
                OutlookLines(vm, fmt)
            }
        }
        if (d.recurring.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EvenText(tr("Sort"), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp))
            Pill(tr("Next payment"), !byPrice) { sortView = 0 }
            Pill(tr("Price"), byPrice) { sortView = 1 }
        }
        val today = vm.today
        val running = list.filter { !Life.isOver(it) && !Life.isPaused(it, today) }
        running.filter { !it.isMove }.forEach { r -> RecCard(vm, ui, fmt, r) }
        // Money that only changes accounts stands apart: it isn't in the totals (25 Dec pick 35A).
        val moves = running.filter { it.isMove }
        if (moves.isNotEmpty()) {
            SectionLabel(tr("Moves between your accounts"))
            moves.forEach { r -> RecCard(vm, ui, fmt, r) }
        }
        // Paused and ended ones have their own groups at the bottom (22 Dec picks 5B and 3A).
        val paused = list.filter { Life.isPaused(it, today) }
        if (paused.isNotEmpty()) {
            SectionLabel(tr("Paused"))
            paused.forEach { r -> RecCard(vm, ui, fmt, r, pauseText(r, today), tr("Resume")) { vm.update(tr("%1\$s resumed", r.name)) { Ops.resumeRecurring(it, r.id, today) } } }
        }
        val ended = list.filter { Life.isOver(it) }.sortedByDescending { it.endDate }
        var restart by remember { mutableStateOf<String?>(null) }
        if (ended.isNotEmpty()) {
            SectionLabel(tr("Ended"))
            ended.forEach { r -> RecCard(vm, ui, fmt, r, l.payments(r).firstOrNull()?.let { tr("Last on %1\$s", dateText(it.date, today)) } ?: tr("Ended"), tr("Restart")) { restart = r.id } }
        }
        restart?.let { id -> d.recurring.firstOrNull { it.id == id } }?.let { r -> RestartDialog(vm, r) { restart = null } }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).border(1.5.dp, p.dash, RoundedCornerShape(14.dp))
                .tap { ui.recurringForm = RecurringForm.new(d.settings.defaultAccountId, vm.today) }.padding(12.dp),
            contentAlignment = Alignment.Center
        ) { EvenText(tr("+ Add a payment, money in or a move"), color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

/** One recurring payment in the list. Paused and ended ones are grey: [quiet] is their line and [action] their button. */
@Composable
private fun RecCard(vm: WalletViewModel, ui: Ui, fmt: Fmt, r: Recurring, quiet: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    // With a category, the card takes its picture and colour.
    val cat = recCategory(d, r)
    val c = recBase(d, r, p)
    val tint = recTint(d, r, p)
    val days = l.daysUntil(r.nextDate, vm.today)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (quiet != null) p.surface else lerp(p.surface, tint, if (p.dark) 0.20f else 0.13f))
            .tap { ui.recurringOpen = r.id }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val box = if (quiet != null) p.surface2 else p.tone(c)
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(box)
            .then(p.edgeFor(box)?.let { Modifier.border(1.dp, it, RoundedCornerShape(13.dp)) } ?: Modifier), contentAlignment = Alignment.Center) {
            if (cat != null) LineIcon(catIcon(cat), if (quiet != null) p.muted else inkOn(box), 22.dp)
            else if (r.isMove) LineIcon("move", if (quiet != null) p.muted else inkOn(box), 22.dp)
            else Text(r.name.take(1).uppercase(), color = if (quiet != null) p.muted else inkOn(box), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(r.name, color = if (quiet != null) p.muted else p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // A shared one shows your part on the right, like every total, and the full price here (25 Dec pick 36A).
            Text(quiet ?: if (r.isMove) moveText(l, r) + " · " + shortEvery(r.every, r.unit) else (if (r.shares.isNotEmpty()) tr("Your part of %1\$s", recAmount(r, fmt)) + " · " else "") + (planText(d, r)?.let { "$it · " } ?: cat?.let { it.name + " · " } ?: if (r.income) tr("Money in · ") else "") + shortEvery(r.every, r.unit) + " · " + (l.account(r.accountId)?.name ?: ""), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (quiet == null) RecBadges(d, r, vm.today, fmt)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text((if (r.income) "+" else if (r.isMove) "" else "−") + if (r.shares.isEmpty()) recAmount(r, fmt) else fmt.small(l.yourPart(r)), style = num(17.sp, FontWeight.SemiBold, if (quiet != null || r.isMove) p.muted else if (r.income) p.moneyIn else p.moneyOut))
            if (action != null) Box(Modifier.touch48().clip(RoundedCornerShape(10.dp)).tap(onAction).padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(action, color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            } else Box(Modifier.clip(CircleShape).background(p.text.copy(alpha = 0.08f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text(inDays(days), color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RecurringDetailSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val id = ui.recurringOpen
    Sheet(id != null, onClose = { ui.recurringOpen = null }) {
        val d = vm.data
        val l = vm.ledger
        val r = d.recurring.firstOrNull { it.id == id } ?: return@Sheet
        val p = P
        val c = p.tone(recBase(d, r, p))
        val ink = inkOn(c)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c)
                .then(p.edgeFor(c)?.let { Modifier.border(1.dp, it, RoundedCornerShape(22.dp)) } ?: Modifier).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.name, color = ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButtonBox("close", tr("Close"), bg = ink.copy(alpha = 0.14f), tint = ink) { ui.recurringOpen = null }
            }
            Text(recAmount(r, fmt), style = num(34.sp, FontWeight.Medium, ink))
            Text(everyText(r.every, r.unit).replaceFirstChar { it.uppercase() } + " · " + fmt.small(l.perMonth(r)) + tr(" a month") + (if (r.shares.isNotEmpty()) " · " + tr("your part") else ""), color = ink.copy(alpha = 0.8f), fontSize = 13.sp)
        }
        val over = Life.isOver(r)
        val paused = Life.isPaused(r, vm.today)
        val planned = Life.plannedPause(r, vm.today)
        var restarting by remember(r.id) { mutableStateOf(false) }
        if (over) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                EvenText(tr("Ended"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                l.payments(r).firstOrNull()?.let { EvenText(tr("Last on %1\$s", dateText(it.date, vm.today)), color = p.muted, fontSize = 13.sp) }
            }
            TextButtonSmall(tr("Restart"), p.acc) { restarting = true }
        }
        if (planned != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                EvenText(tr("Pauses from %1\$s", dateText(planned, vm.today)), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                EvenText(pauseText(r, vm.today), color = p.muted, fontSize = 13.sp)
            }
            TextButtonSmall(tr("Remove"), p.acc) { vm.update(tr("%1\$s goes on", r.name)) { Ops.resumeRecurring(it, r.id, vm.today) } }
        }
        if (restarting) RestartDialog(vm, r) { restarting = false }
        if (paused) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                EvenText(tr("Paused"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                EvenText(if (Life.isOpenPause(r)) tr("Until you restart it") else tr("Starts again %1\$s", dateText(r.nextDate, vm.today)), color = p.muted, fontSize = 13.sp)
            }
            TextButtonSmall(tr("Resume now"), p.acc) { vm.update(tr("%1\$s resumed", r.name)) { Ops.resumeRecurring(it, r.id, vm.today) } }
        }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                listOfNotNull(
                    r.freeUntil?.takeIf { Life.isFree(r, vm.today) }?.let { tr("Free trial") to tr("Until %1\$s", dateText(it, vm.today)) },
                    if (over || Life.isOpenPause(r)) null else (if (r.income) tr("Next income") else if (r.isMove) tr("Next move") else tr("Next payment")) to (
                        // Due with Ask me first: not booked yet, waiting for your yes on Home.
                        if (AskFirst.isWaiting(r, vm.today)) tr("Waiting · %1\$s", if (r.nextDate == vm.today) tr("today") else dateText(r.nextDate, vm.today))
                        else inDays(l.daysUntil(r.nextDate, vm.today)).replaceFirstChar { it.uppercase() } + " (" + dateText(r.nextDate, vm.today) + ")"),
                    r.endDate?.takeIf { !over }?.let { e -> tr("Ends") to tr("After %1\$s", monthYear(java.time.YearMonth.from(e))) },
                    r.laterFrom?.takeIf { !over }?.let { tr("New amount") to tr("%1\$s from %2\$s", recAmount(r.copy(amountCents = r.laterCents), fmt), monthYear(java.time.YearMonth.from(it))) },
                    (if (r.income) tr("Paid into") else if (r.isMove) tr("From") else tr("Paid from")) to (l.account(r.accountId)?.name ?: ""),
                    if (r.isMove) tr("To") to (l.account(r.moveTo)?.name ?: "") else null,
                    if (r.shares.isNotEmpty()) tr("Shared with") to r.shares.joinToString(", ") { it.name + " " + fmt.small(it.amountCents) } + tr(" · you pay %1\$s", fmt.small(l.yourPart(r))) else null,
                    if (r.income && r.saveCents > 0) tr("To savings each time") to fmt.small(r.saveCents) + " → " + (l.account(r.saveTo)?.name ?: "") else null,
                    Contracts.status(r, vm.today)?.let { tr("Contract ends") to dateText(it.end, vm.today) },
                    Contracts.status(r, vm.today)?.let { tr("Cancel by") to dateText(it.cancelBy, vm.today) },
                    Contracts.priceRise(d, r, vm.today)?.let { tr("Price up") to "+" + fmt.small(it) },
                    // 19 Dec pick 5A: the total moved to the Payments list below; it stays here only before the first one.
                    if (l.payments(r).isEmpty() && !r.startDate.isAfter(vm.today)) (if (r.income) tr("Received so far") else if (r.isMove) tr("Moved so far") else tr("Paid so far")) to fmt.small(l.paidSoFar(r)) + tr(" since ") + dateText(r.startDate, vm.today) else null,
                    r.note.takeIf { it.isNotBlank() }?.let { tr("Note") to it }
                ).forEachIndexed { i, (k, v) ->
                    if (i > 0) Divider()
                    // Short values sit on the right; long ones (and notes) go under their label, left-aligned.
                    if (k == tr("Note") || k.length + v.length > 32) Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(k, color = p.muted, fontSize = 14.sp)
                        Text(v, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    } else Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(k, color = p.muted, fontSize = 14.sp, maxLines = 1)
                        Text(v, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        // Cancelled already (25 Dec pick 32A): it ends with its term and the warnings stop.
        if (!over) Contracts.status(r, vm.today)?.let { st ->
            SoftButton(tr("I've cancelled"), Modifier.fillMaxWidth()) {
                vm.update(tr("%1\$s ends on %2\$s · no more reminders to cancel", r.name, dateText(st.end, vm.today))) { Contracts.cancelled(it, r.id, vm.today) }
            }
        }
        if (Goals.canSpread(r) && (!paused || Goals.ofBill(d, r.id) != null)) BillPotCard(vm, fmt, r)
        RecurringPayments(vm, ui, fmt, r)
        // What comes after it: a new job, a new contract (22 Dec pick 8A).
        if (r.endDate != null && d.recurring.none { it.follows == r.id }) SoftButton(tr("Add what comes next"), Modifier.fillMaxWidth()) {
            ui.recurringForm = followForm(vm, r); ui.recurringOpen = null
        }
        if (over) {
            SoftButton(tr("Delete"), Modifier.fillMaxWidth(), fg = p.warn) {
                vm.ask(tr("Delete %1\$s?", r.name), tr("It leaves this list. Past payments stay in your history."), tr("Delete")) {
                    vm.delete(tr("%1\$s deleted · past payments stay", r.name)) { Ops.deleteRecurring(it, r.id) }
                    ui.recurringOpen = null
                }
            }
            return@Sheet
        }
        // Ask me first: books it only after you say it arrived (Home asks).
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ToggleRow(tr("Ask me first"), tr("Books it only after you say it arrived. On for money in, off for subscriptions."), r.ask, {
                    vm.update(if (r.ask) tr("%1\$s books by itself again", r.name) else tr("%1\$s asks first from now on", r.name)) { AskFirst.setAsk(it, r.id, !r.ask, vm.today) }
                })
            }
        }
        // It came before its day, or was paid already (25 Dec pick 29A).
        var early by remember(r.id) { mutableStateOf(false) }
        if (!paused) RecButton(if (r.income) tr("It's here already") else if (r.isMove) tr("Moved already") else tr("Paid already"), Modifier.fillMaxWidth()) { early = true }
        if (early) HowMuchDialog(vm, r, fmt, vm.today) { early = false }
        // Skip next · Pause; End and Edit underneath (End was the same as Delete, so there is one button).
        var pausing by remember(r.id) { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecButton(trAs("rec.skip", "Skip next"), Modifier.weight(1f)) {
                vm.update(tr("Skipped · next %1\$s", dateText(Recur.after(r, r.nextDate), vm.today))) { Ops.skipNext(it, r.id) }
            }
            if (paused) RecButton(tr("Resume"), Modifier.weight(1f)) { vm.update(tr("%1\$s resumed", r.name)) { Ops.resumeRecurring(it, r.id, vm.today) } }
            else RecButton(trAs("rec.pause", "Pause"), Modifier.weight(1f)) { pausing = true }
        }
        if (pausing) PauseDialog(vm, r) { pausing = false }
        var ending by remember(r.id) { mutableStateOf(false) }
        if (ending) EndDialog(vm, r, fmt, { ending = false }, { ui.recurringOpen = null })
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(trAs("rec.endYes", "End"), Modifier.weight(1f), fg = p.warn) {
                ending = true
            }
            SoftButton(tr("Edit"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) {
                ui.recurringForm = RecurringForm.edit(r); ui.recurringOpen = null
            }
        }
    }
}

private fun goalCents(pay: Map<String, String>?): Map<String, Long> = pay.orEmpty().mapValues { Money.parse(it.value) ?: 0L }.filterValues { it > 0 }

/** [r] with its last month; one that lies before its next date is dropped, so saving never ends it by accident. */
private fun withEnd(r: Recurring, end: java.time.YearMonth?): Recurring = end?.atEndOfMonth().let { e ->
    if (e == r.endDate) r.copy(endDate = e?.takeIf { !it.isBefore(r.nextDate) || Life.isOpenPause(r) })
    else r.copy(endDate = e?.takeIf { !it.isBefore(r.nextDate) || Life.isOpenPause(r) }, endSeen = null)
}

/** Saves the goal amounts typed in a money-in sheet: each goal with an amount fills from [incomeId]; cleared ones stop. */
private fun applyGoalPay(d: app.simplewallet.core.WalletData, incomeId: String, pay: Map<String, String>?): app.simplewallet.core.WalletData {
    if (pay == null) return d
    var out = d
    for ((gid, typed) in pay) {
        val g = out.goals.firstOrNull { it.id == gid } ?: continue
        val cents = Money.parse(typed) ?: 0L
        out = if (cents > 0) app.simplewallet.core.Goals.setPayday(out, gid, cents, incomeId, g.payFrom)
        else if (g.payIncome == incomeId) app.simplewallet.core.Goals.setPayday(out, gid, 0, null, null) else out
    }
    return out
}

data class RecurringForm(
    val editId: String?, val name: String, val amount: String, val every: Int, val unit: RepeatUnit,
    val first: LocalDate, val color: Long, val acct: String, val note: String,
    val income: Boolean = false, val save: String = "", val saveTo: String? = null,
    /** Billed in another currency (null = main). */
    val currency: String? = null,
    /** One-time payment: category picked by hand (null = guessed from the name, "" = none). */
    val cat: String? = null,
    /** Recurring: category picked by hand (null = guessed from the name, "" = none). */
    val category: String? = null,
    /** Money in: goal id -> amount put into it each time this arrives (typed; null = not touched). */
    val goalPay: Map<String, String>? = null,
    /** A payment shared with others: (name, their part as typed). */
    val shares: List<Pair<String, String>> = emptyList(),
    /** Ask me first (null = not touched: on for money in, off for payments). */
    val ask: Boolean? = null,
    /** A savings plan: the depot and the stock it buys each time (pick 10B); null = a plain payment. */
    val plan: Pair<String, String>? = null,
    /** Contract (pick 9B): minimum term end (null = none), notice period, runs on for this many months. */
    val contractEnd: LocalDate? = null,
    val notice: Pair<Int, RepeatUnit> = 1 to RepeatUnit.MONTH,
    val renew: Int = 12,
    /** Savings plan: the broker's fee per run as typed (pick 7A); empty = free. */
    val planFee: String = "",
    /** The last month it runs in (22 Dec pick 1C); null = no end. */
    val end: java.time.YearMonth? = null,
    /** "Add new" on an ending one: the one this comes after (pick 8A). */
    val follows: String? = null,
    /** A standing move (25 Dec pick 35A): the account it goes to; null = a payment or money in. */
    val moveTo: String? = null,
    /** "New amount later" (pick 28B): from this month, as typed; null = no change planned. */
    val later: Pair<java.time.YearMonth, String>? = null,
    /** Free trial (pick 33A): free up to this day; [first] is the day after it. */
    val freeUntil: LocalDate? = null
) {
    companion object {
        fun new(acct: String, today: LocalDate) = RecurringForm(null, "", "", 1, RepeatUnit.MONTH, today, REC_COLORS[2], acct, "")
        fun edit(r: Recurring) = RecurringForm(r.id, r.name, Money.toInput(r.amountCents), r.every, r.unit, r.nextDate, r.color, r.accountId, r.note,
            r.income, if (r.saveCents > 0) Money.toInput(r.saveCents) else "", r.saveTo, r.currency, category = r.categoryId,
            shares = r.shares.map { it.name to Money.toInput(it.amountCents) }, ask = r.ask,
            plan = r.depotId?.let { dp -> r.stockId?.let { dp to it } },
            contractEnd = r.contractEnd, notice = if (r.contractEnd != null) r.notice to r.noticeUnit else 1 to RepeatUnit.MONTH, renew = r.renewMonths,
            planFee = if (r.planFeeCents > 0) Money.toInput(r.planFeeCents) else "",
            end = r.endDate?.let { java.time.YearMonth.from(it) }, follows = r.follows, moveTo = r.moveTo,
            later = r.laterFrom?.let { java.time.YearMonth.from(it) to Money.toInput(r.laterCents) }, freeUntil = r.freeUntil)
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun RecurringFormSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val f = ui.recurringForm
    var rateFor by remember { mutableStateOf<String?>(null) }
    Sheet(f != null, onClose = { vm.close(ui.recurringFormSlot.typed) { ui.recurringForm = null } }, dim = ui.accountOpen == null && ui.recurringOpen == null) {
        if (f == null) return@Sheet
        val p = P
        val d = vm.data
        val move = f.moveTo != null
        SheetHeader(if (f.editId == null) (if (f.income) tr("New money in") else if (move) tr("New move") else tr("New payment")) else tr("Edit %1\$s", f.name), onClose = { vm.close(ui.recurringFormSlot.typed) { ui.recurringForm = null } })
        // Added from an ending one: say what it follows.
        if (f.editId == null) d.recurring.firstOrNull { it.id == f.follows }?.let { o ->
            EvenText(Life.last(o)?.let { tr("Follows %1\$s, which ends on %2\$s.", o.name, dateText(it, vm.today)) } ?: tr("Follows %1\$s, which has ended.", o.name), color = p.acc, fontSize = 13.sp)
        }
        // A move needs a second account to go to.
        val others = payAccounts(vm, f.moveTo).filter { it.id != f.acct }
        Segmented(listOfNotNull(0 to tr("Payment"), 1 to tr("Money in"), if (move || others.isNotEmpty()) 2 to tr("Move") else null), if (f.income) 1 else if (move) 2 else 0, { k ->
            ui.recurringForm = f.copy(income = k == 1, moveTo = if (k == 2) f.moveTo ?: (others.firstOrNull { it.savings != SavingsMode.NONE } ?: others.firstOrNull())?.id else null, category = null, plan = f.plan.takeIf { k == 0 },
                freeUntil = f.freeUntil.takeIf { k == 0 }, color = if (k == 1 && f.color == REC_COLORS[2]) REC_COLORS[5] else f.color)
        })
        if (f.editId == null && !f.income && f.follows == null) Segmented(listOf(false to tr("Recurring"), true to tr("One time")), false, { one ->
            // One time: the same + sheet as every planned payment (25 Dec pick 7A), with what was typed so far.
            if (one) {
                ui.recurringForm = null
                ui.entry = Entry.New(if (move) app.simplewallet.core.TxKind.MOVE else app.simplewallet.core.TxKind.OUT, f.acct, f.moveTo, amountCents = Money.parse(f.amount)?.takeIf { it > 0 }, currency = f.currency, name = f.name.trim(), later = true)
            }
        })
        InputField(f.name, { ui.recurringForm = f.copy(name = it) }, if (f.income) tr("Name, e.g. Main job") else if (move) tr("Name, e.g. Savings") else tr("Name, e.g. Netflix"), icon = "pencil")
        // Billed or paid out in another currency (25 Dec pick 27A: money in too).
        val fcur = f.currency?.takeIf { it != Money.currency.code }
        AmountField(f.amount, { v -> ui.recurringForm = f.copy(amount = v) }, tr("Amount"), cur = app.simplewallet.core.Currency.of(fcur ?: Money.currency.code),
            currencies = listOf(Money.currency.code) + d.settings.currencies.sorted(), onCurrency = ({ c ->
                val cur = c.takeIf { it != Money.currency.code }
                ui.recurringForm = f.copy(currency = cur)
                if (cur != null && d.settings.rates[cur] == null) rateFor = cur
            }))
        if (fcur != null) {
            val typed = Money.parse(f.amount)
            val r = d.settings.rates[fcur]
            EvenText(
                if (typed != null && r != null) tr("≈ %1\$s at today's rate. Booked with the rate of the day.", Money.format(Math.round(typed / r))) else "",
                color = p.muted, fontSize = 12.sp
            )
            if (r == null) NoRateNote(vm, fcur) { rateFor = fcur }
        }
        if (f.editId != null) LaterAmountRow(f, fmt, vm.today) { ui.recurringForm = it }
        // In the main currency: what goes to savings and what others pay are kept in it.
        val mainAmt = (Money.parse(f.amount) ?: 0L).let { a -> if (fcur == null) a else d.settings.rates[fcur]?.let { Math.round(a / it) } ?: 0L }
        run {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Every"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(LABEL_W))
                IconButtonBox("minus", tr("One less"), bg = p.surface2, size = 40.dp) { ui.recurringForm = f.copy(every = maxOf(1, f.every - 1)) }
                Text("${f.every}", style = num(18.sp, color = p.text), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 28.dp))
                IconButtonBox("plus", tr("One more"), bg = p.surface2, size = 40.dp) { ui.recurringForm = f.copy(every = minOf(99, f.every + 1)) }
            }
            Segmented(listOf(RepeatUnit.WEEK to (if (f.every == 1) tr("Week") else tr("Weeks")), RepeatUnit.MONTH to (if (f.every == 1) tr("Month") else tr("Months")), RepeatUnit.YEAR to (if (f.every == 1) tr("Year") else tr("Years"))), f.unit, { ui.recurringForm = f.copy(unit = it) })
        }
        // A free trial that still runs: its last free day is picked, and the first payment is the day after.
        val trial = f.freeUntil != null && !f.freeUntil.isBefore(vm.today)
        WhereWhen(vm, if (f.income) tr("To") else tr("From"), payAccounts(vm, f.acct), f.acct, { a -> ui.recurringForm = f.copy(acct = a, moveTo = if (move && a == f.moveTo) f.acct else f.moveTo) },
            if (trial) f.freeUntil else f.first, { ui.recurringForm = if (trial) f.copy(freeUntil = maxOf(it, vm.today), first = maxOf(it, vm.today).plusDays(1)) else f.copy(first = it) },
            dayLabel = if (trial) tr("Free until") else if (f.editId == null && !f.income && !move) tr("Started") else tr("Next"),
            to = f.moveTo, toAccounts = others, onTo = if (move) ({ ui.recurringForm = f.copy(moveTo = it) }) else null)
        if (move) EvenText(tr("Only changes accounts: never counted as spending."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        // Not for one still waiting for your yes (Ask me first): that one is booked when you confirm it.
        val waitingHere = f.editId != null && d.recurring.firstOrNull { it.id == f.editId }?.let { AskFirst.isWaiting(it, vm.today) && it.nextDate == f.first } == true
        // Today counts as due, so it is booked right away: say it before you save (25 Dec pick 31A).
        if (f.editId == null && f.first == vm.today && !(f.ask ?: f.income) && mainAmt > 0) {
            val from = d.accounts.firstOrNull { it.id == f.acct }?.name ?: ""
            EvenText((if (f.income) tr("Booked now: +%1\$s into %2\$s. Already got it this month? Pick the next date.", Money.format(mainAmt), from)
                else if (move) tr("Booked now: %1\$s from %2\$s. Already moved this month? Pick the next date.", Money.format(mainAmt), from)
                else tr("Booked now: −%1\$s from %2\$s. Already paid this month? Pick the next date.", Money.format(mainAmt), from)), color = p.text, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (f.first.isBefore(vm.today) && !waitingHere) {
            EvenText(tr("Payments before today aren't booked again: your balance already includes them."), color = p.muted, fontSize = 12.sp)
        }
        // Free trial (25 Dec pick 33A).
        if (!f.income && !move && f.plan == null && (f.editId == null || trial)) {
            val start = f.freeUntil?.plusDays(1)
            val note = start?.minusDays(Life.TRIAL_DAYS)
            ToggleRow(tr("Free trial"), if (!trial || start == null) tr("Free at first, then it costs.")
                else if (d.settings.remindOn && note != null && !note.isBefore(vm.today)) tr("Costs from %1\$s. Reminder on %2\$s.", dateText(start, vm.today), dateText(note, vm.today)) else tr("Costs from %1\$s.", dateText(start, vm.today)), trial, {
                ui.recurringForm = if (trial) f.copy(freeUntil = null, first = vm.today) else vm.today.plusDays(30).let { f.copy(freeUntil = it, first = it.plusDays(1)) }
            })
        }
        // Savings plan (Sparplan, pick 10B): each time the money moves to the depot and buys the stock.
        val planStocks = d.accounts.filter { it.kind == AccountKind.DEPOT && !it.archived }.flatMap { a -> a.stocks.map { a to it } }
        if (!f.income && !move && planStocks.isNotEmpty()) {
            Text(if (planStocks.any { it.second.coin }) tr("Savings plan: buys a stock or coin") else tr("Savings plan: buys a stock"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp))
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(tr("No"), f.plan == null) { ui.recurringForm = f.copy(plan = null) }
                planStocks.forEach { (a, st) -> Pill(st.name, f.plan == (a.id to st.id), if (st.coin) "coin" else "trend") { ui.recurringForm = f.copy(plan = a.id to st.id, category = "") } }
            }
            val pl = f.plan?.let { (aid, sid) -> planStocks.firstOrNull { it.first.id == aid && it.second.id == sid } }
            if (pl != null) EvenText(tr("Each time: moves the money to %1\$s and buys %2\$s at its latest price. Not spending.", pl.first.name, pl.second.name), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            // The broker's fee per run (pick 7A): it comes off first and goes to Fees & bank.
            if (pl != null) {
                InputField(f.planFee, { v -> ui.recurringForm = f.copy(planFee = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) }, tr("Fee per run, e.g. 1,50 (empty = free)"), icon = "percent", numeric = true)
                val fee = Money.parse(f.planFee) ?: 0L
                val amt = Money.parse(f.amount) ?: 0L
                if (fee > 0 && amt > 0) EvenText(tr(if (pl.second.coin) "%1\$s buys coins · %2\$s to Fees & bank" else "%1\$s buys shares · %2\$s to Fees & bank", Money.format((amt - fee).coerceAtLeast(0)), Money.format(fee)), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        val saveTargets = if (f.income) app.simplewallet.core.Ops.saveTargets(d, f.acct) else emptyList()
        if (f.income && saveTargets.isEmpty()) {
            // Nothing to save into from this account: no box that would silently save 0; say why and what to do.
            val a = d.accounts.firstOrNull { it.id == f.acct }
            val other = d.accounts.firstOrNull { it.id != f.acct && !it.archived && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT && it.savings == SavingsMode.PART }
            EvenText(
                when {
                    a?.savings == SavingsMode.WHOLE -> tr("%1\$s is all savings, so this money is saved anyway.", a.name)
                    other != null -> tr("Nothing can be saved from %1\$s. Pick “Into: %2\$s”, or set %1\$s to “Both” under Money.", a?.name ?: "", other.name)
                    else -> tr("Nothing can be saved from %1\$s. Add a savings account under Money › Accounts, or set it to “Both”.", a?.name ?: "")
                },
                color = p.muted, fontSize = 13.sp, lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(12.dp)
            )
        }
        if (f.income && saveTargets.isNotEmpty()) {
            InputField(f.save, { v -> ui.recurringForm = f.copy(save = v.filter { it.isDigit() || it == ',' || it == '.' }) }, tr("To savings each time (optional)"), icon = "piggy", numeric = true)
            val each = mainAmt
            if (each > 0) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val now = Money.parse(f.save) ?: 0L
                Pill(tr("None"), now == 0L) { ui.recurringForm = f.copy(save = "") }
                listOf(10, 25, 50).forEach { part ->
                    val v = each * part / 100
                    Pill(pct(part), v > 0 && now == v) { ui.recurringForm = f.copy(save = if (v > 0) Money.toInput(v) else "") }
                }
            }
            val targets = saveTargets
            if ((Money.parse(f.save) ?: 0L) > 0 && targets.isNotEmpty()) {
                val sel = app.simplewallet.core.Ops.saveTargetFor(d, f.acct, f.saveTo) ?: targets.first().id
                AccountPills(trAs("label.saveto", "Savings"), targets.map { it.id to (if (it.id == f.acct) tr("Savings in %1\$s", it.name) else it.name) }, sel) { ui.recurringForm = f.copy(saveTo = it) }
            }
        }
        // Money in: goals that get an amount each time it arrives (the same setting as in each goal's sheet).
        val openGoals = d.goals.filter { !it.done }
        val goalPay = f.goalPay ?: d.recurring.firstOrNull { it.id == f.editId }?.takeGoals?.takeIf { it.isNotEmpty() }?.mapValues { Money.toInput(it.value) } ?: openGoals.filter { f.editId != null && it.payIncome == f.editId && it.payCents > 0 }.associate { it.id to Money.toInput(it.payCents) }
        if (f.income && openGoals.isNotEmpty()) {
            EvenText(tr("Into goals when it arrives"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            openGoals.forEach { g ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(p.cat(g.color)))
                    Text(goalName(g), color = p.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    InputField(goalPay[g.id] ?: "", { v -> ui.recurringForm = f.copy(goalPay = goalPay + (g.id to v.filter { it.isDigit() || it == ',' || it == '.' })) }, "0", Modifier.width(110.dp), numeric = true)
                }
            }
        }
        val recCat = if (move) null else recurringCategory(d, f.income, f.name, f.category)
        if (!move) RecurringCategoryRow(d, f.income, f.name, f.category) { ui.recurringForm = f.copy(category = it) }
        // Decision 2 B (13 Dec): shared with, colour, note and Ask me first fold under More options, so Save is in reach.
        var more by remember(f.editId) { mutableStateOf(f.shares.isNotEmpty() || f.note.isNotBlank() || f.contractEnd != null || f.end != null) }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap { more = !more }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("More options"), color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(if (f.income || move) tr("end, colour, note, ask first") else tr("end, contract, shared, colour, note"), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            LineIcon(if (more) "down" else "chevron", p.muted, 16.dp)
        }
        if (more) {
        run {
            // From the next date the form would save, so "3 more" counts only what is still to come.
            val typed = Recurring("", "", Money.parse(f.amount) ?: 0L, f.every, f.unit, f.first, f.acct, f.color, currency = f.currency)
            val from = if (f.first.isBefore(vm.today) && d.recurring.none { it.id == f.editId && AskFirst.isWaiting(it, vm.today) }) Recur.after(typed, vm.today.minusDays(1)) else f.first
            EndsRow(f.end, typed.copy(nextDate = from), fmt, vm.today) { ui.recurringForm = f.copy(end = it) }
        }
        if (!f.income && !move) ContractFields(f, vm.today) { ui.recurringForm = it }
        // ---- shared with others (Spotify Family): their part is money they owe you each time ----
        if (!f.income && !move) {
            EvenText(tr("Shared with") + if (fcur != null) " (${Money.currency.symbol})" else "", color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            f.shares.forEachIndexed { i, (n, a) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InputField(n, { v -> ui.recurringForm = f.copy(shares = f.shares.mapIndexed { j, s -> if (j == i) v to s.second else s }) }, tr("Name, e.g. Max"), Modifier.weight(1f), icon = "user")
                    InputField(a, { v -> ui.recurringForm = f.copy(shares = f.shares.mapIndexed { j, s -> if (j == i) s.first to v.filter { it.isDigit() || it == ',' || it == '.' } else s }) }, tr("Their part"), Modifier.width(110.dp), numeric = true)
                    IconButtonBox("close", tr("Remove"), bg = p.surface2, size = 40.dp) { ui.recurringForm = f.copy(shares = f.shares.filterIndexed { j, _ -> j != i }) }
                }
            }
            TextButtonSmall(tr("+ Share with someone")) {
                // A new person gets an equal part to start with.
                val total = mainAmt
                val part = if (total > 0) total / (f.shares.size + 2) else 0L
                ui.recurringForm = f.copy(shares = f.shares + ("" to (if (part > 0) Money.toInput(part) else "")))
            }
            val total = mainAmt.takeIf { it > 0 }
            val theirs = f.shares.sumOf { Money.parse(it.second) ?: 0L }
            if (f.shares.isNotEmpty() && total != null) EvenText(tr("You pay %1\$s. Each time it's paid, their part shows under money owed to you.", Money.format(maxOf(0, total - theirs))), color = p.muted, fontSize = 12.sp)
        }
        if (recCat != null) {
            EvenText(tr("Colour: from the category"), color = p.muted, fontSize = 12.sp)
            InputField(f.note, { ui.recurringForm = f.copy(note = it) }, tr("Note, e.g. Cancel 1 month before"), icon = "pencil")
        } else {
            // Label above, so all colours fit on one row; each has a full-size tap area.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EvenText(tr("Colour"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    REC_COLORS.forEach { col ->
                        val on = col == f.color
                        Box(Modifier.width(36.dp).height(48.dp).clip(RoundedCornerShape(10.dp)).tap { ui.recurringForm = f.copy(color = col) }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(32.dp).clip(CircleShape).background(Color(col)).border(if (on) 3.dp else 1.dp, if (on) p.acc else p.line, CircleShape))
                        }
                    }
                }
            }
            InputField(f.note, { ui.recurringForm = f.copy(note = it) }, tr("Note, e.g. Cancel 1 month before"), icon = "pencil")
        }
        ToggleRow(tr("Ask me first"), tr("Books it only after you say it arrived. On for money in, off for subscriptions."), f.ask ?: f.income, {
            ui.recurringForm = f.copy(ask = !(f.ask ?: f.income))
        })
        }
        val amt = Money.parse(f.amount)
        // Income can stay unnamed: it becomes Income 1, Income 2…
        val autoIncome = tr("Income %1\$s", d.recurring.count { it.income && it.id != f.editId } + 1)
        val nm = f.name.trim().ifBlank { if (f.income) autoIncome else if (move) d.accounts.firstOrNull { it.id == f.moveTo }?.name ?: "" else "" }
        // Billed in another currency: needs a rate first.
        val ok = nm.isNotBlank() && amt != null && amt > 0 && (f.currency == null || f.currency == Money.currency.code || d.settings.rates[f.currency] != null)
        FormFooter {
            SaveButton(if (amt == null || amt <= 0) tr("Enter an amount") else if (nm.isBlank()) tr("Enter a name") else if (!ok) tr("Needs a rate first") else if (f.editId != null) tr("Save") else if (f.income) tr("Add recurring money in") else if (move) tr("Add recurring move") else tr("Add recurring payment"), ok) {
                val cents = amt ?: return@SaveButton
                val saveTo0 = if (f.income) app.simplewallet.core.Ops.saveTargetFor(d, f.acct, f.saveTo) else null
                val saveCents = if (f.income && saveTo0 != null) (Money.parse(f.save) ?: 0L).coerceIn(0, mainAmt) else 0L
                val saveTo = if (saveCents > 0) saveTo0 else null
                when {
                    // Dated today and not asked first: it is booked at once, so the message says so (25 Dec pick 31A).
                    f.editId == null -> vm.update(if (f.first == vm.today && !(f.ask ?: f.income)) tr("%1\$s added · %2\$s booked today", nm, Money.format(mainAmt)) else tr("Added %1\$s", nm)) { data0 ->
                        // Following a salary that still runs: the goals stay with the old one until its last pay (Life.handOver).
                        val old = data0.recurring.firstOrNull { it.id == f.follows }
                        val data = if (f.income && old == null) applyGoalPay(data0, "r${data0.nextId}", f.goalPay) else data0
                        // Payments before today are already in your balance, so only future ones get booked.
                        val r0 = Recurring("", nm, cents, f.every, f.unit, f.first, f.acct, f.color, f.note.trim(), f.first, f.income, saveCents, saveTo,
                            currency = f.currency?.takeIf { it != Money.currency.code }, categoryId = recCat, shares = shareList(f), ask = f.ask ?: f.income,
                            depotId = f.plan?.first?.takeIf { !f.income }, stockId = f.plan?.second?.takeIf { !f.income },
                            planFeeCents = if (f.plan != null && !f.income) Money.parse(f.planFee)?.coerceAtLeast(0) ?: 0L else 0L,
                            contractEnd = f.contractEnd.takeIf { !f.income && f.moveTo == null }, notice = f.notice.first, noticeUnit = f.notice.second, renewMonths = f.renew,
                            follows = old?.id, takeGoals = if (old != null && f.income) goalCents(f.goalPay) else emptyMap(), moveTo = f.moveTo, freeUntil = f.freeUntil)
                        val next = if (f.first.isBefore(vm.today)) Recur.after(r0, vm.today.minusDays(1)) else f.first
                        Ops.processRecurring(Ops.addRecurring(data, withEnd(r0.copy(nextDate = next), f.end)), vm.today)
                    }
                    else -> vm.update(tr("%1\$s saved", nm)) { data0 ->
                        val old = data0.recurring.firstOrNull { it.id == f.editId } ?: return@update data0
                        val waits = old.takeGoals.isNotEmpty() || data0.recurring.any { it.id == old.follows && !Life.isOver(it) }
                        val data = if (f.income && !waits) applyGoalPay(data0, f.editId, f.goalPay) else data0
                        // A changed schedule starts again from the chosen next date.
                        val scheduleChanged = old.every != f.every || old.unit != f.unit || old.nextDate != f.first
                        val updated = old.copy(
                            name = nm, amountCents = cents, every = f.every, unit = f.unit, nextDate = f.first,
                            accountId = f.acct, color = f.color, note = f.note.trim(), startDate = if (scheduleChanged) f.first else old.startDate,
                            income = f.income, saveCents = saveCents, saveTo = saveTo, currency = f.currency?.takeIf { it != Money.currency.code },
                            categoryId = recCat, shares = shareList(f), ask = f.ask ?: old.ask, askAgain = if ((f.ask ?: old.ask) && !scheduleChanged) old.askAgain else null,
                            depotId = f.plan?.first?.takeIf { !f.income }, stockId = f.plan?.second?.takeIf { !f.income },
                            planFeeCents = if (f.plan != null && !f.income) Money.parse(f.planFee)?.coerceAtLeast(0) ?: 0L else 0L,
                            contractEnd = f.contractEnd.takeIf { !f.income && f.moveTo == null }, notice = f.notice.first, noticeUnit = f.notice.second, renewMonths = f.renew,
                            takeGoals = if (waits && f.goalPay != null) goalCents(f.goalPay) else old.takeGoals, moveTo = f.moveTo, freeUntil = f.freeUntil,
                            laterFrom = laterOf(f)?.first, laterCents = laterOf(f)?.second ?: 0
                        ).let { u ->
                            // A change that already counts for the next one is its amount now.
                            Life.on(u, u.nextDate)
                        }.let { u ->
                            // A new next date picked while paused starts it again; a pause still ahead stays.
                            if (scheduleChanged && old.pausedNext != null) Life.noPause(u) else Life.settle(u)
                        }.let { u -> withEnd(u, f.end) }
                        // One waiting for your yes (Ask me first) keeps its date, so it isn't dropped by saving
                        // (switched off here, it is booked now like on its day).
                        val keepWaiting = !scheduleChanged && AskFirst.isWaiting(old, vm.today)
                        val safe = if (updated.nextDate.isBefore(vm.today) && !keepWaiting) updated.copy(nextDate = Recur.after(updated, vm.today.minusDays(1))) else updated
                        Ops.processRecurring(Ops.updateRecurring(data, safe), vm.today)
                    }
                }
                ui.recurringForm = null
                if (f.editId == null && !f.income && !move) offerBillPot(vm, fmt, nm)
            }
        }
    }
    rateFor?.let { rc -> RateDialog(vm, rc) { rateFor = null } }
}

/** A recurring payment's colour, softened for dark mode; white and near-white become grey so they still show. */
/** Very light colours are toned down in dark mode so they don't glare. */
fun Palette.tone(c: Color): Color = if (dark && c.luminance() > 0.85f) lerp(c, surface, 0.35f) else c

/** An edge for colours that would vanish into the background: near-black in dark mode, near-white in light mode. */
fun Palette.edgeFor(c: Color): Color? = when {
    dark && c.luminance() < 0.08f -> Color.White.copy(alpha = 0.22f)
    !dark && c.luminance() > 0.9f -> line
    else -> null
}

fun recColor(c: Long, p: Palette): Color {
    val col = Color(c)
    return if (col.luminance() > 0.85f) p.muted else p.cat(c)
}

/** One payment's amount, in the currency it is billed in. */
fun recAmount(r: app.simplewallet.core.Recurring, fmt: Fmt): String =
    r.currency?.takeIf { it != Money.currency.code }?.let { fmt.inCur(r.amountCents, it) } ?: fmt.small(r.amountCents)

/** An equal-width button whose label wraps to two lines instead of being cut off. */
@Composable
private fun RecButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    val p = P
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(p.surface2).tap(onClick).padding(horizontal = 6.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 17.sp)
    }
}


/** "New amount later" as typed: the first day it counts and the amount; null = none. */
private fun laterOf(f: RecurringForm): Pair<LocalDate, Long>? = f.later?.let { (m, a) -> Money.parse(a)?.takeIf { it > 0 }?.let { m.atDay(1) to it } }

/** "New amount later" (25 Dec pick 28B): the price from a month on; what was booked before keeps its amount. */
@Composable
private fun LaterAmountRow(f: RecurringForm, fmt: Fmt, today: LocalDate, set: (RecurringForm) -> Unit) {
    val p = P
    var picking by remember { mutableStateOf(false) }
    val first = java.time.YearMonth.from(maxOf(f.first, today)).plusMonths(1)
    val on = f.later
    if (on == null) { TextButtonSmall(tr("+ New amount later")) { set(f.copy(later = first to "")) }; return }
    EvenText(tr("New amount later"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InputField(on.second, { v -> set(f.copy(later = on.first to v.filter { it.isDigit() || it == ',' || it == '.' })) }, tr("New amount"), Modifier.weight(1f), numeric = true)
        Pill(tr("from %1\$s", monthYear(on.first)) + " ▾", true, "calendar") { picking = true }
        IconButtonBox("close", tr("Remove"), bg = p.surface2, size = 40.dp) { set(f.copy(later = null)) }
    }
    val now = Money.parse(f.amount); val then = Money.parse(on.second)
    if (now != null && then != null && then > 0) {
        val cur = f.currency?.takeIf { it != Money.currency.code }
        fun say(c: Long) = if (cur != null) fmt.inCur(c, cur) else fmt.small(c)
        EvenText(tr("%1\$s until %2\$s, %3\$s from %4\$s.", say(now), monthYear(on.first.minusMonths(1)), say(then), monthYear(on.first)), color = p.muted, fontSize = 12.sp)
    }
    if (picking) MonthDialog(tr("New amount from"), on.first, first.minusMonths(1), { picking = false }) { set(f.copy(later = it to on.second)) }
}

/** The form's people as shares: named ones with a part above 0 (kept in the main currency). */
private fun shareList(f: RecurringForm): List<app.simplewallet.core.Share> =
    if (f.income || f.moveTo != null) emptyList()
    else f.shares.mapNotNull { (n, a) -> Money.parse(a)?.takeIf { it > 0 && n.isNotBlank() }?.let { app.simplewallet.core.Share(n.trim(), it) } }

/** "Savings plan · Apple · ≈ 0,4612 shares" for a recurring payment that buys a stock (pick 10B). */
internal fun planText(d: app.simplewallet.core.WalletData, r: Recurring): String? {
    val st = app.simplewallet.core.Stocks.stock(d, r.depotId, r.stockId) ?: return null
    val n = app.simplewallet.core.Stocks.planShares(d, r)
    // Coins (15 Dec pick 11A): "≈ 0,000279 BTC".
    if (st.coin) return tr("Savings plan · %1\$s", st.name) + (n?.let { " · ≈ " + coinAmt(st, Math.floor(it * 1e8) / 1e8) } ?: "")
    return tr("Savings plan · %1\$s", st.name) + (n?.let { " · " + tr("≈ %1\$s shares", sharesText(Math.floor(it * 10000) / 10000)) } ?: "")
}

/** 19 Dec pick 5A: each past payment, newest first; tap one to change only that payment (it opens as an entry). */
@Composable
private fun RecurringPayments(vm: WalletViewModel, ui: Ui, fmt: Fmt, r: app.simplewallet.core.Recurring) {
    val p = P
    val l = vm.ledger
    val list = l.payments(r)
    if (list.isEmpty()) return
    var all by remember(r.id) { mutableStateOf(false) }
    HistoryCard(if (r.income) tr("Money in so far") else if (r.isMove) tr("Moves") else tr("Payments"), tr("%1\$s so far", fmt.small(l.paidSoFar(r)))) {
        list.take(if (all) list.size else 4).forEachIndexed { i, t ->
            if (i > 0) Divider()
            // A one-off: different from the usual amount and from the payments either side (a price rise isn't one).
            val near = listOfNotNull(list.getOrNull(i - 1)?.amountCents, list.getOrNull(i + 1)?.amountCents, r.amountCents)
            val odd = r.currency == null && list.size > 1 && near.none { it == t.amountCents }
            HistoryRow(rowDate(t.date, vm.today), l.account(t.accountId)?.name ?: "", if (odd) tr("not the usual amount") else null,
                (if (r.income) "+" else if (r.isMove) "" else "−") + fmt.small(t.amountCents), if (r.income) p.pos else p.text, onTap = { ui.entry = Entry.Edit(t.id) })
        }
        HistoryMore(if (all || list.size <= 4) tr("Tap one to change just that time") else tr("See all %1\$s · tap one to change just that time", list.size)) { if (list.size > 4) all = !all }
    }
}

/** "Cancel by" and "Price up" badges on a recurring card (pick 9B). */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun RecBadges(d: app.simplewallet.core.WalletData, r: Recurring, today: LocalDate, fmt: Fmt) {
    val p = P
    val cancel = Contracts.soon(r, today)
    val rise = Contracts.priceRise(d, r, today)
    val last = Life.last(r)
    val pause = Life.plannedPause(r, today)
    val free = r.freeUntil?.takeIf { Life.isFree(r, today) }
    val later = r.laterFrom
    if (cancel == null && rise == null && last == null && pause == null && free == null && later == null) return
    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (free != null) RecBadge(tr("Free until %1\$s", dateText(free, today)), p.pos, p.posSoft)
        if (later != null) RecBadge(tr("%1\$s from %2\$s", recAmount(r.copy(amountCents = r.laterCents), fmt), monthYear(java.time.YearMonth.from(later))), p.text, p.surface2)
        if (last != null) RecBadge(tr("Last on %1\$s", dateText(last, today)), p.warn, p.warnSoft)
        if (pause != null) RecBadge(tr("Pauses from %1\$s", dateText(pause, today)), p.text, p.surface2)
        if (cancel != null) RecBadge(if (cancel.daysLeft == 0L) tr("Cancel by today") else tr("Cancel by %1\$s", shortDate(cancel.cancelBy)), p.warn, p.warnSoft)
        if (rise != null) RecBadge(tr("Price up +%1\$s", fmt.small(rise)), p.over, p.overSoft)
    }
}

@Composable
private fun RecBadge(text: String, fg: Color, bg: Color) {
    Box(Modifier.clip(CircleShape).background(if (bg == Color.Transparent) fg.copy(alpha = 0.14f) else bg).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Contract end, notice period and what happens if it isn't cancelled (pick 9B). */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun ContractFields(f: RecurringForm, today: LocalDate, set: (RecurringForm) -> Unit) {
    val p = P
    var picking by remember { mutableStateOf(false) }
    EvenText(tr("Contract (optional)"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Ends"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(LABEL_W))
        Pill(f.contractEnd?.let { dateText(it, today) } ?: tr("No contract"), f.contractEnd != null, "calendar") { picking = true }
        if (f.contractEnd != null) IconButtonBox("close", tr("Remove"), bg = p.surface2, size = 40.dp) { set(f.copy(contractEnd = null)) }
    }
    if (picking) DatePickDialog(f.contractEnd ?: today.plusMonths(12), { set(f.copy(contractEnd = it)) }) { picking = false }
    val end = f.contractEnd ?: return
    EvenText(tr("Notice period"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Contracts.NOTICES.forEach { (n, u) ->
            val label = when {
                n == 0 -> tr("None")
                u == RepeatUnit.WEEK -> tr("%1\$s weeks", n)
                n == 1 -> tr("1 month")
                else -> tr("%1\$s months", n)
            }
            Pill(label, f.notice == (n to u)) { set(f.copy(notice = n to u)) }
        }
    }
    EvenText(tr("If not cancelled, it runs on for"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Segmented(listOf(1 to tr("1 month"), 12 to tr("12 months")), if (f.renew == 1) 1 else 12, { set(f.copy(renew = it)) })
    val r = Recurring("", "", 0, 1, RepeatUnit.MONTH, today, "", 0, contractEnd = end, notice = f.notice.first, noticeUnit = f.notice.second, renewMonths = f.renew)
    Contracts.status(r, today)?.let { s ->
        EvenText(tr("Cancel by %1\$s. A reminder comes 2 weeks before (with payment reminders on).", dateText(s.cancelBy, today)), color = p.muted, fontSize = 12.sp)
    }
}

/** "Konto 1 → Konto 2" for a standing move between your own accounts (25 Dec pick 35A). */
internal fun moveText(l: app.simplewallet.core.Ledger, r: Recurring): String = (l.account(r.accountId)?.name ?: "") + " → " + (l.account(r.moveTo)?.name ?: "")

/** Money aside for a yearly bill (25 Dec pick 34A): a part every month from its account, used when the bill is booked. */
@Composable
private fun BillPotCard(vm: WalletViewModel, fmt: Fmt, r: Recurring) {
    val p = P
    val l = vm.ledger
    val pot = Goals.ofBill(vm.data, r.id)
    val need = if (pot != null) Goals.billPerMonth(vm.data, pot, vm.today) else Goals.billPerMonth(l, r, vm.today)
    Card {
        ToggleRow(if (need > 0) tr("Put aside %1\$s a month", fmt.small(need)) else tr("Put aside for this bill"), tr("Then it's there when the bill comes."), pot != null, {
            if (pot != null) vm.update(tr("Stopped · the money is free again")) { Goals.stopSpread(it, r.id, vm.today) }
            else vm.update(tr("Putting money aside for %1\$s", r.name)) { Goals.spreadBill(it, r.id, vm.today) }
        })
        if (pot != null) {
            val held = Goals.held(l, pot)
            Gap(6.dp)
            ProgressBar(if (pot.targetCents > 0) (held.toFloat() / pot.targetCents).coerceIn(0f, 1f) else 0f, p.acc, p.surface2, Modifier.fillMaxWidth(), 8.dp)
            Gap(6.dp)
            EvenText(tr("%1\$s of %2\$s", fmt.small(held), fmt.small(pot.targetCents)), color = p.muted, fontSize = 13.sp)
        }
    }
}

/** Offered once, right after a bill like that is added. */
private fun offerBillPot(vm: WalletViewModel, fmt: Fmt, name: String) {
    val r = vm.data.recurring.lastOrNull { it.name == name } ?: return
    if (!Goals.canSpread(r) || Goals.ofBill(vm.data, r.id) != null) return
    val need = Goals.billPerMonth(vm.ledger, r, vm.today)
    if (need <= 0) return
    vm.choose(tr("Put aside %1\$s a month for %2\$s?", fmt.small(need), name), tr("Then it's there when the bill comes. You can switch it off in the payment."), tr("Put aside"), tr("Not now"), {}) {
        vm.update(tr("Putting money aside for %1\$s", name)) { Goals.spreadBill(it, r.id, vm.today) }
    }
}
