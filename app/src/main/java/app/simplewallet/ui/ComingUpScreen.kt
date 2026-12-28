package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Coming
import app.simplewallet.core.MoneyListStyle
import app.simplewallet.core.Ops
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import app.simplewallet.core.Upcoming
import app.simplewallet.core.UpcomingGroup
import app.simplewallet.core.UpcomingFilter
import app.simplewallet.core.UpcomingKind
import app.simplewallet.core.upcoming
import java.time.LocalDate
import java.time.YearMonth

/** Its own page: everything ahead in date order, opened from Home's "See all". */
@Composable
fun ComingUpScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(tr("Coming up"), trailing = { ComingUpAdd(vm, ui) }) { ui.page = null }
        ComingUpBody(vm, ui, fmt, vm.data.settings.showOwed)
    }
}

/** "+ Add": asks which kind, then opens that kind's own form. */
@Composable
fun ComingUpAdd(vm: WalletViewModel, ui: Ui) {
    val p = P
    var open by remember { mutableStateOf(false) }
    Box {
        AddLink { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(p.surface2)) {
            val acct = vm.data.settings.defaultAccountId
            val choices = listOf<Triple<String, String, () -> Unit>>(
                Triple(tr("Planned payment"), tr("I'll pay"), { ui.entry = Entry.New(TxKind.OUT, later = true) }),
                Triple(tr("Expected money"), tr("I'll get"), { ui.entry = Entry.New(TxKind.IN, later = true) }),
                Triple(tr("Recurring"), tr("every month…"), { ui.recurringForm = RecurringForm.new(acct, vm.today) }),
                Triple(tr("Owed to you"), tr("I lent"), { ui.entry = Entry.New(TxKind.LEND) })
            )
            choices.forEach { (label, hint, go) ->
                DropdownMenuItem(
                    text = { Text(label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
                    trailingIcon = { Text(hint, color = p.muted, fontSize = 13.sp, maxLines = 1) },
                    onClick = { open = false; go() }
                )
            }
        }
    }
}

/**
 * The Coming up list: All / To pay / To get pills, the next 30 days in one line, then everything ahead grouped by
 * This week, Later this month, month and No date. Each thing shows once: planned payments carry their Paid button,
 * money owed or expected its Got it (UX-006). Used on its own page and in the Money tab. [owed]: list money owed
 * to you too. Holding a row shows what can be done with it: settle, edit, hide (still counted).
 */
@Composable
fun ComingUpBody(vm: WalletViewModel, ui: Ui, fmt: Fmt, owed: Boolean) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val today = vm.today
    var filter by rememberSaveable { mutableStateOf(UpcomingFilter.ALL) }
    val all = l.upcoming(Coming.until(today), owed, ui.showHidden)
    // Hidden things that would be in the list: "N hidden · Show" brings them back for a look.
    val hiddenN = d.hidden.count { k ->
        when {
            k.startsWith("p:") -> l.openPlanned.any { "p:${it.id}" == k }
            k.startsWith("o:") -> owed && l.openOwed.any { "o:${it.id}" == k && l.owedLeft(it) > 0 }
            k.startsWith("t:") -> l.scheduled.any { "t:${it.id}" == k }
            else -> false
        }
    }
    if (all.isEmpty() && app.simplewallet.core.Partner.ahead(d, today).isEmpty()) {
        Card { EvenText(tr("Nothing coming up. Use + Add for a planned payment, money you expect or a recurring payment."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp) }
        if (hiddenN > 0) ComingHiddenToggle(hiddenN, ui)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(tr("All"), filter == UpcomingFilter.ALL) { filter = UpcomingFilter.ALL }
        Pill(tr("To pay"), filter == UpcomingFilter.PAY) { filter = UpcomingFilter.PAY }
        Pill(tr("To get"), filter == UpcomingFilter.GET) { filter = UpcomingFilter.GET }
    }
    val (outSum, inSum) = Coming.totals(all, today)
    Card(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Next 30 days"), color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("−" + fmt.small(outSum), style = num(14.sp, FontWeight.SemiBold, p.moneyOut), maxLines = 1, softWrap = false)
            Text(" · ", color = p.muted, fontSize = 14.sp)
            Text("+" + fmt.small(inSum), style = num(14.sp, FontWeight.SemiBold, p.moneyIn), maxLines = 1, softWrap = false)
        }
    }
    // 25 Dec pick 43A: money between you and people is one row each, on top; the rest stays by date.
    val people = if (owed) app.simplewallet.core.People.all(l, ui.showHidden) else emptyList()
    val between = people.flatMap { x -> x.owes.map { it.id } + x.youOwe.map { it.planned.id } }.toSet()
    val items = Coming.filter(all, filter).filter { it.id !in between }
    val peopleShown = people.filter { filter == UpcomingFilter.ALL || (filter == UpcomingFilter.GET && it.net > 0) || (filter == UpcomingFilter.PAY && it.net < 0) }
    if (peopleShown.isNotEmpty()) PeopleCard(vm, ui, fmt, peopleShown)
    if (items.isEmpty()) {
        if (peopleShown.isEmpty()) 
        Card { EvenText(if (filter == UpcomingFilter.PAY) tr("Nothing to pay coming up.") else tr("Nothing coming in."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp) }
    } else Card(padding = 0.dp) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)) {
            Coming.grouped(items, today).forEach { (g, rows) ->
                Text(groupName(g, today), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                rows.forEachIndexed { i, u ->
                    if (i > 0) Divider()
                    UpcomingRow(u, vm, ui, fmt)
                }
            }
        }
    }
    PartnerAheadCard(vm, fmt, filter)
    if (hiddenN > 0) ComingHiddenToggle(hiddenN, ui)
    // Hiding used to be an eye on each row; it is now a long press, so say so once under the list.
    else if (items.any { it.kind != UpcomingKind.RECURRING }) Text(tr("Hold a row to hide it. It still counts."), color = p.muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
}

@Composable
private fun ComingHiddenToggle(n: Int, ui: Ui) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButtonSmall(if (ui.showHidden) tr("Hide the %1\$s again", n) else tr("%1\$s hidden · Show", n), color = P.muted) { ui.showHidden = !ui.showHidden }
    }
}

private fun groupName(g: UpcomingGroup, today: LocalDate): String = when (g) {
    UpcomingGroup.Overdue -> tr("Overdue")
    UpcomingGroup.ThisWeek -> tr("This week")
    UpcomingGroup.LaterThisMonth -> tr("Later this month")
    UpcomingGroup.NoDate -> tr("No date")
    is UpcomingGroup.Month -> {
        val name = g.month.month.getDisplayName(java.time.format.TextStyle.FULL, appLocale()).replaceFirstChar { it.uppercase() }
        // The year only when the same month name could mean this year's.
        if (g.month.isAfter(YearMonth.from(today).plusMonths(10))) "$name ${g.month.year}" else name
    }
}

private fun kindLabel(k: UpcomingKind): String = when (k) {
    UpcomingKind.PLANNED -> tr("Planned")
    UpcomingKind.RECURRING -> tr("Recurring")
    UpcomingKind.EXPECTED -> tr("Expected")
    UpcomingKind.OWED -> tr("Owed to you")
    UpcomingKind.ENTRY -> tr("Entry")
    UpcomingKind.DIVIDEND -> tr("Dividend")
}

/**
 * One thing ahead: icon, name, day and a small kind label, amount. Tapping opens its own sheet. A planned payment
 * has Paid next to its amount, money owed or expected Got it (with "Tick off" in Settings › Look: a tick on the
 * left instead). Holding a planned, owed or dated row hides or shows it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun UpcomingRow(u: Upcoming, vm: WalletViewModel, ui: Ui, fmt: Fmt, /** Under one person: named by what it was for. */ person: Boolean = false) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val today = vm.today
    val rec = if (u.kind == UpcomingKind.RECURRING) d.recurring.firstOrNull { it.id == u.id } else null
    val planned = if (u.kind == UpcomingKind.PLANNED) d.planned.firstOrNull { it.id == u.id } else null
    val owedItem = if (u.kind == UpcomingKind.OWED || u.kind == UpcomingKind.EXPECTED) d.owed.firstOrNull { it.id == u.id } else null
    val name = when {
        !person && owedItem != null && owedItem.lent && !owedItem.deposit -> tr("%1\$s owes you", owedItem.name)
        else -> u.name.ifBlank { tr("Entry") }
    }
    fun openIt() {
        when (u.kind) {
            UpcomingKind.ENTRY -> u.id.toLongOrNull()?.let { ui.entry = Entry.Edit(it) }
            UpcomingKind.RECURRING -> ui.recurringOpen = u.id
            UpcomingKind.PLANNED -> planned?.let { ui.entry = Entry.Later(it.id) }
            UpcomingKind.EXPECTED, UpcomingKind.OWED -> owedItem?.let { if (it.lent) ui.itemForm = ItemForm.edit(it) else ui.entry = Entry.Later(it.id) }
            UpcomingKind.DIVIDEND -> openExpectedDividend(vm, ui, u)
        }
    }
    // Paid / Got it, the same as the planned and owed rows had before.
    val settle: (() -> Unit)? = when {
        u.kind == UpcomingKind.DIVIDEND -> { { openExpectedDividend(vm, ui, u) } }
        planned != null -> { { payNow(vm, planned) } }
        // Money in that came before its day (25 Dec pick 29A); one that waits for your yes too.
        rec != null && rec.income && u.date == rec.nextDate && !rec.nextDate.isAfter(today.plusDays(7)) -> { { vm.update(tr("%1\$s booked", rec.name)) { app.simplewallet.core.AskFirst.arrived(it, rec.id, minOf(today, rec.nextDate), today) } } }
        owedItem != null -> { { vm.update(tr("Got +%1\$s · %2\$s", fmt.plain(l.owedLeft(owedItem)), l.account(owedItem.accountId)?.name ?: "")) { Ops.settleOwed(it, owedItem.id, today) } } }
        else -> null
    }
    val settleLabel = if (planned?.kind == TxKind.MOVE || planned?.kind == TxKind.LEND) tr("Done") else if (planned != null) tr("Paid") else if (u.kind == UpcomingKind.DIVIDEND) tr("Add") else trAs("btn.gotit", "Got it")
    val hideKey = when (u.kind) {
        UpcomingKind.PLANNED -> "p:${u.id}"
        UpcomingKind.OWED, UpcomingKind.EXPECTED -> "o:${u.id}"
        UpcomingKind.ENTRY -> "t:${u.id}"
        UpcomingKind.RECURRING -> null
        UpcomingKind.DIVIDEND -> "d:${u.id}"
    }
    val hidden = hideKey != null && hideKey in d.hidden
    val tick = settle != null && d.settings.moneyListStyle == MoneyListStyle.TICK
    var held by remember { mutableStateOf(false) }
    Box {
    HoldMenu(held, listOfNotNull(
        settle?.let { HoldItem(if (u.kind == UpcomingKind.DIVIDEND) "plus" else "check", settleLabel, go = it) },
        if (u.kind == UpcomingKind.DIVIDEND) null else HoldItem("pencil", if (u.kind == UpcomingKind.RECURRING) tr("Open") else tr("Edit")) { openIt() },
        hideKey?.let { k -> HoldItem(if (hidden) "eye" else "eyeOff", if (hidden) tr("Show again") else tr("Hide")) { val n = u.name.ifBlank { tr("Entry") }; vm.update(if (hidden) tr("Showing %1\$s again", n) else tr("%1\$s hidden · still counted", n)) { Ops.toggleHidden(it, k) } } }
    )) { held = false }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .combinedClickable(
                onClick = { openIt() },
                onLongClick = { held = true }
            )
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val cat = l.category(u.categoryId)
        Box(Modifier.alpha(if (hidden) 0.55f else 1f)) {
            when {
                tick -> Box(Modifier.size(48.dp).clip(CircleShape).tap { settle?.invoke() }.semanticsLabel("$settleLabel: $name"), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(26.dp).clip(CircleShape).border(2.dp, if (p.dark) p.dash else Color(0xFF9AA1AD), CircleShape))
                }
                rec != null -> RecPicture(d, rec, 36.dp)
                u.kind == UpcomingKind.ENTRY && cat != null -> p.cat(cat.color).let { col -> Chip(catIcon(cat), col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp) }
                u.kind == UpcomingKind.ENTRY -> Chip("calendar", p.surface2, p.muted, 36.dp, 18.dp)
                u.kind == UpcomingKind.PLANNED -> Chip(when (planned?.kind) { TxKind.MOVE -> "move"; TxKind.LEND -> "user"; else -> "gift" }, p.surface2, p.muted, 36.dp, 18.dp)
                else -> Chip(when (u.kind) { UpcomingKind.OWED -> "user"; UpcomingKind.DIVIDEND -> "trend"; else -> "receipt" }, p.posSoft, p.pos, 36.dp, 18.dp, 18.dp)
            }
        }
        Column(Modifier.weight(1f).alpha(if (hidden) 0.55f else 1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                u.date?.let { day ->
                    val wd = day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale()).removeSuffix(".")
                    Text("$wd " + dateText(day, today), color = p.muted, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                if (hidden) Text(tr("Hidden"), color = p.muted, fontSize = 12.sp, maxLines = 1, softWrap = false)
                // With "Paid" or "Got it" beside it there is no room for the word (28 Dec pick 9A); the button and the picture say it.
                else if (settle == null || tick) KindTag(u.kind)
            }
            // The note and the receipt typed with it stay with it (25 Dec pick 108 A).
            (planned?.draft ?: owedItem?.draft ?: owedItem?.takeIf { it.lent }?.let { o -> d.txs.firstOrNull { it.kind == TxKind.LEND && it.sourceId == o.id } })?.let { t ->
                val extra = extraText(t)
                if (extra.isNotEmpty()) Text(extra, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Part of a loan or a bigger bill is paid already.
            planned?.takeIf { it.totalCents > it.amountCents }?.let {
                Text(tr("%1\$s of %2\$s paid", fmt.plain(it.totalCents - it.amountCents), fmt.plain(it.totalCents)), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // A planned price change counts from its day (25 Dec pick 28B).
        val amount = rec?.let { recAmount(u.date?.let { x -> app.simplewallet.core.Life.on(it, x) } ?: it, fmt) } ?: fmt.small(u.cents)
        // Moves and savings that are only dated later are neither in nor out.
        val sign = if (!u.counts) "" else if (u.income) "+" else "−"
        val tone = if (!u.counts) p.muted else if (u.income) p.moneyIn else p.moneyOut
        Text(sign + amount, style = num(15.sp, FontWeight.SemiBold, tone), maxLines = 1, softWrap = false, modifier = Modifier.alpha(if (hidden) 0.55f else 1f))
        if (settle != null && !tick) {
            Box(Modifier.touch48().heightIn(min = 36.dp).clip(CircleShape).background(p.accSoft).tap(settle).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text(settleLabel, color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
    }
}

/** The small coloured label saying what kind of thing it is. */
@Composable
private fun KindTag(k: UpcomingKind) {
    val p = P
    val (bg, fg) = when (k) {
        UpcomingKind.RECURRING -> p.cat(0xFFDB2777).let { it.copy(alpha = if (p.dark) 0.18f else 0.12f) to it }
        UpcomingKind.EXPECTED, UpcomingKind.DIVIDEND -> p.posSoft to p.pos
        UpcomingKind.OWED -> p.accSoft to p.acc
        UpcomingKind.PLANNED, UpcomingKind.ENTRY -> p.surface2 to p.muted
    }
    Box(Modifier.clip(CircleShape).background(bg).padding(horizontal = 7.dp, vertical = 1.dp)) {
        Text(kindLabel(k), color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** An expected dividend (pick 2A): opens the Dividend sheet filled in with the guess, to check against the broker. */
internal fun openExpectedDividend(vm: WalletViewModel, ui: Ui, u: Upcoming) {
    val a = app.simplewallet.core.Stocks.depot(vm.data, u.accountId) ?: return
    val s = a.stocks.firstOrNull { it.id == u.id } ?: return
    val e = app.simplewallet.core.Stocks.expected(vm.data, a, s, vm.today) ?: return
    ui.trade = expectedForm(a, s, e)
}

/** "Paid" books at once; "Change" in the message is for the few times it was different (25 Dec pick 30B). */
internal fun payNow(vm: WalletViewModel, planned: app.simplewallet.core.Planned) {
    val had = vm.data.txs.map { it.id }.toSet()
    val text = if (planned.kind == TxKind.MOVE || planned.kind == TxKind.LEND) tr("Paid %1\$s", planned.name)
        else tr("Paid −%1\$s · %2\$s", app.simplewallet.core.Money.format(planned.amountCents), vm.ledger.account(planned.accountId)?.name)
    vm.update(text, action = tr("Change") to { vm.data.txs.lastOrNull { it.id !in had && it.sourceId == planned.id }?.let { vm.paidChange = it.id } }) { Ops.payPlanned(it, planned.id, vm.today) }
}

/** The small sheet behind "Change": amount, account and day of what was just booked. */
@Composable
internal fun PaidChangeSheet(vm: WalletViewModel, ui: Ui) {
    val t = vm.data.txs.firstOrNull { it.id == vm.paidChange } ?: return
    val close = { vm.paidChange = null }
    // Paid in another currency, split or with counted bills: those have more to them, so the full form opens.
    val simple = t.fx == null && t.group == null && t.bills == null && t.shares.isEmpty()
    if (!simple) { androidx.compose.runtime.LaunchedEffect(t.id) { close(); ui.entry = Entry.Edit(t.id) }; return }
    val p = P
    var amount by remember(t.id) { mutableStateOf(app.simplewallet.core.Money.toInput(t.amountCents)) }
    var acct by remember(t.id) { mutableStateOf(t.accountId) }
    var day by remember(t.id) { mutableStateOf(t.date) }
    // Only accounts it can move to without a rate.
    val home = vm.ledger.curOf(vm.ledger.account(t.accountId))
    val accounts = payAccounts(vm, t.accountId).filter { vm.ledger.curOf(it) == home && it.kind != app.simplewallet.core.AccountKind.CASH }
    val cents = app.simplewallet.core.Money.parse(amount)
    BottomForm(close, footer = {
        SaveButton(if (cents == null || cents <= 0) tr("Enter an amount") else tr("Save"), cents != null && cents > 0) {
            val c = cents ?: return@SaveButton
            vm.update(tr("%1\$s saved", t.title)) { Ops.updateTx(it, t.copy(amountCents = c, accountId = acct, date = minOf(day, vm.today))) }
            close()
        }
    }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                EvenText(tr("What was different?"), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                EvenText(t.title, color = p.muted, fontSize = 14.sp)
            }
            AmountField(amount, { amount = it }, tr("Amount"))
            WhereWhen(vm, tr("From"), accounts, acct, { acct = it }, day, { day = it })
        }
    }
}

/** "from Mr Kaya · 1 photo": what was typed along with an entry. */
internal fun extraText(t: Tx?): String = listOfNotNull(t?.memo?.trim()?.ifBlank { null }, if (t?.photo != null) tr("1 photo") else null).joinToString(" · ")
