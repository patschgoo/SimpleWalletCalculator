package app.simplewallet.ui

import androidx.compose.foundation.layout.fillMaxHeight
import app.simplewallet.core.MoneyListStyle
import app.simplewallet.core.MoneySummaryStyle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.SavingsMode
import app.simplewallet.core.Trip
import java.time.YearMonth

@Composable
fun MoneyScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val today = vm.today
    if (startTripOpen) StartTripDialog(vm, fmt) { startTripOpen = false }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        EvenText(tr("Money"), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))

        // Three parts, one at a time: Accounts, Goals, Coming up (remembered as Settings › Screens says).
        var part by rememberView(vm, app.simplewallet.core.Views.MONEY)
        Segmented(listOf(0 to tr("Accounts"), 1 to tr("Goals"), 2 to tr("Coming up")), part, { part = it }, fitLabels = true)
        if (part == 1) { GoalsSection(vm, fmt); return@Column }
        if (part == 2) { MoneyComingUp(vm, ui, fmt); return@Column }

        // A trip on: the full Travel card on top. Off: a small Trip chip on the net worth card.
        if (d.settings.travelMode) TravelCard(vm, ui)

        val after = l.afterAll(d.settings.showOwed)
        val afterLabel = if (d.settings.showOwed) tr("After planned & owed") else tr("After planned payments")
        Card(padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Net worth today"), color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (!d.settings.travelMode) Pill(tr("Trip"), false, icon = "plane") { askStartTrip(vm) }
            }
            val big = fmt.big(l.total)
            FitLine(big, num(fitSize(big, 40.sp, 11), FontWeight.SemiBold, p.text))
            if (fmt.showing) Text("= " + fmt.main(l.total) + " · " + tr("1 %1\$s = %2\$s %3\$s", Money.currency.code, d.settings.rates[fmt.view?.code]?.let { rateText(it) } ?: "?", fmt.view?.code ?: ""), color = p.muted, fontSize = 13.sp)
            EvenText(tr("Accounts, cash and stocks. Money owed to you counts when it arrives."), color = p.muted, fontSize = 13.sp)
            Gap(14.dp)
            if (d.settings.moneySummaryStyle == MoneySummaryStyle.TILES) {
                val stocks = d.accounts.filter { it.kind == AccountKind.DEPOT }.sumOf { l.balance(it.id) }
                val hasStocks = d.accounts.any { it.kind == AccountKind.DEPOT }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(tr("Savings"), fmt.big(l.savingsTotal), p.pos, Modifier.weight(1f))
                    if (hasStocks) StatTile(tr("Stocks"), fmt.big(stocks), p.text, Modifier.weight(1f))
                }
                Gap(8.dp)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(afterLabel, color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(fmt.big(after), style = num(16.sp, FontWeight.SemiBold, p.acc))
                }
            } else {
                val parts = d.accounts.map { it to l.balance(it.id) }.filter { it.second > 0 }
                val sum = parts.sumOf { it.second }.coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    parts.forEach { (a, v) -> Box(Modifier.weight(v.toFloat().coerceAtLeast(sum / 60f)).fillMaxHeight().background(p.accountColor(d, a.id))) }
                }
                Gap(12.dp)
                // One account per line; percentages are rounded so they always add up to 100.
                val pcts = percentsTo100(parts.map { it.second })
                parts.forEachIndexed { i, (a, _) ->
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val col = p.accountColor(d, a.id)
                        Chip(a.icon, col.copy(alpha = if (p.dark) 0.2f else 0.14f), col, 26.dp, 15.dp, 8.dp)
                        Text(a.name, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(pct(pcts[i]), style = num(13.sp, FontWeight.SemiBold, p.text))
                    }
                }
                Gap(10.dp)
                Divider()
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(afterLabel, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(fmt.big(after), style = num(16.sp, FontWeight.SemiBold, p.acc))
                }
            }
        }

        var cashPick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        var cashRate by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        if (cashPick) CurrencyListDialog(tr("Cash in"), emptySet(), multi = false, exclude = d.settings.currency,
            first = (d.settings.quickCurrencies + d.settings.currencies + listOfNotNull(d.settings.tripCurrency, d.settings.showIn)).distinct(),
            onPick = { code ->
                val name = tr("Cash") + " " + app.simplewallet.core.Currency.of(code).symbol
                vm.update(tr("%1\$s added", name)) { Ops.addAccount(it, name, AccountKind.CASH, app.simplewallet.core.SavingsMode.PART, code) }
                if (d.settings.rates[code] == null) vm.updateRatesNow(code) { if (vm.data.settings.rates[code] == null) cashRate = code }
            }, onClose = { cashPick = false })
        cashRate?.let { rc -> RateDialog(vm, rc) { cashRate = null } }
        SectionLabel(tr("Accounts")) { TextButtonSmall(tr("Manage")) { ui.page = Page.ACCOUNTS } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                d.accounts.filter { !it.archived }.forEachIndexed { i, a ->
                    if (i > 0) Divider()
                    val bal = l.shown(a.id)
                    Row(Modifier.fillMaxWidth().tap { ui.accountOpen = a.id }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chip(a.icon, p.surface2, p.text)
                        // Name and balance share the top line; the grey line under them gets the full width.
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(a.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (a.locked && a.kind != AccountKind.CARD && !d.settings.travelMode) LineIcon("lock", p.muted, 13.dp)
                                Text(fmt.acctShown(l, a), style = num(16.sp, FontWeight.SemiBold, if (bal < 0) p.minus else p.text), maxLines = 1, softWrap = false)
                            }
                            fmt.acctReal(l, a)?.let { Text(tr("Holds %1\$s", it), color = p.muted, fontSize = 13.sp, maxLines = 1) }
                            Text(accountSub(l, a.id, fmt), color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
                        }
                    }
                }
                // Cash in another currency: its own account with that currency's bills and coins.
                Divider()
                Row(Modifier.fillMaxWidth().tap { cashPick = true }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    EvenText(tr("+ Cash in another currency"), color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // ---- Pay button and loyalty cards (Settings switch, off by default) ----
        if (d.settings.payCards) PayCardsSection(vm, ui)

        // ---- money in: each job or source on its own (salary, Kindergeld, rent you get…) ----
        val incomes = d.recurring.filter { it.income }.sortedBy { it.nextDate }
        SectionLabel(tr("Money in")) { if (incomes.isNotEmpty()) Text("+" + fmt.small(l.incomePerMonth) + tr(" a month"), style = num(13.sp, FontWeight.SemiBold, p.moneyIn)) }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (incomes.isEmpty()) EvenText(tr("Add your paycheck and any other money that comes regularly, like Kindergeld. Each one is booked on its day."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 14.dp))
                incomes.forEach { r ->
                    Row(Modifier.fillMaxWidth().tap { ui.recurringOpen = r.id }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val cat = recCategory(d, r)
                        if (cat != null) p.cat(cat.color).let { col -> Chip(cat.icon, col.copy(alpha = if (p.dark) 0.18f else 0.12f), col) } else Chip("arrowIn", p.posSoft, p.pos)
                        Column(Modifier.weight(1f)) {
                            Text(r.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((cat?.let { it.name + " · " } ?: "") + shortEvery(r.every, r.unit) + " · " + dateText(r.nextDate, today), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("+" + fmt.small(r.amountCents), style = num(16.sp, FontWeight.SemiBold, p.moneyIn))
                    }
                    Divider()
                }
                Box(Modifier.fillMaxWidth().tap {
                    ui.recurringForm = RecurringForm.new(d.settings.defaultAccountId, today).copy(income = true, color = REC_COLORS[5])
                }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    EvenText(if (incomes.isEmpty()) tr("+ Add money in") else tr("+ Add more money in"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }

        Card(onClick = { openRecurring(ui, vm.data.settings) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("repeat", p.surface2, p.text)
                Column(Modifier.weight(1f)) {
                    Text(tr("Recurring"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = p.text, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
                        append(fmt.small(l.recurringPerMonth)); pop()
                        append(tr(" a month"))
                    }, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    EvenText(tr("Subscriptions, rent, paychecks"), color = p.muted, fontSize = 13.sp)
                }
                LineIcon("chevron", p.muted, 16.dp)
            }
        }
    }
}

/**
 * Money › Coming up: everything ahead in one date list (as on the Coming up page), then planned payments and
 * money owed to you with their Paid / Got it buttons. Each has its own "+ Add" (the big + always logs spending).
 */
@Composable
private fun MoneyComingUp(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val today = vm.today
    val month = YearMonth.from(today)
    val showOwed = d.settings.showOwed || ui.owedPeek
    SectionLabel(tr("Coming up")) { ComingUpAdd(vm, ui) }
    ComingUpBody(vm, ui, fmt, showOwed)

        // ---- planned ----
        val planned = d.planned.filter { !it.done || (it.done && d.txs.any { t -> t.sourceId == it.id && YearMonth.from(t.date) == month }) }
        val plannedShown = planned.filter { ui.showHidden || "p:${it.id}" !in d.hidden }
        val plannedHidden = planned.count { "p:${it.id}" in d.hidden }
        SectionLabel(tr("Planned one-time payments")) { TextButtonSmall(tr("+ Add")) { ui.itemForm = ItemForm.new(d.settings.defaultAccountId) } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (plannedShown.isEmpty()) EvenText(if (plannedHidden > 0) tr("All hidden.") else tr("Nothing planned. Add something you'll buy or pay later."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                plannedShown.forEachIndexed { i, pl ->
                    if (i > 0) Divider()
                    val hidden = "p:${pl.id}" in d.hidden
                    ItemRow(
                        icon = "gift", chipBg = p.surface2, chipFg = p.muted, name = pl.name,
                        sub = (if (hidden) tr("Hidden · ") else "") + when {
                            pl.done -> tr("Paid from %1\$s", l.account(pl.accountId)?.name ?: "")
                            pl.date != null -> tr("Planned for ") + dayLabel(pl.date!!, today)
                            else -> tr("Planned · from %1\$s", l.account(pl.accountId)?.name ?: "")
                        },
                        amount = "−" + fmt.small(pl.amountCents), amountColor = p.moneyOut, faded = pl.done || hidden, tick = d.settings.moneyListStyle == MoneyListStyle.TICK,
                        button = if (pl.done) tr("Undo") else tr("Paid"), hidden = hidden,
                        onHide = { vm.update(if (hidden) tr("Showing %1\$s again", pl.name) else tr("%1\$s hidden · still counted", pl.name)) { Ops.toggleHidden(it, "p:${pl.id}") } },
                        onButton = {
                            if (pl.done) vm.update(tr("Marked as not paid")) { Ops.unpayPlanned(it, pl.id) }
                            else vm.update(tr("Paid −%1\$s · %2\$s", fmt.plain(pl.amountCents), l.account(pl.accountId)?.name)) { Ops.payPlanned(it, pl.id, today) }
                        },
                        onOpen = { ui.itemForm = ItemForm.edit(pl) }
                    )
                }
                if (plannedHidden > 0) HiddenToggle(plannedHidden, ui)
            }
        }

        // ---- owed ----
        val owed = d.owed.filter { !it.done || (it.done && d.txs.any { t -> t.sourceId == it.id && YearMonth.from(t.date) == month }) }
        if (!showOwed) {
            val n = d.owed.count { !it.done }
            SoftButton(tr("Show money owed to you (%1\$s)", n), Modifier.fillMaxWidth(), fg = p.muted) { ui.owedPeek = true }
        } else {
            val owedShown = owed.filter { ui.showHidden || "o:${it.id}" !in d.hidden }
            val owedHidden = owed.count { "o:${it.id}" in d.hidden }
            SectionLabel(tr("Money coming to you")) { TextButtonSmall(tr("+ Add")) { ui.itemForm = ItemForm.new(d.settings.defaultAccountId).copy(owed = true) } }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    if (owedShown.isEmpty()) EvenText(if (owedHidden > 0) tr("All hidden.") else tr("Nobody owes you anything. Use “Lent” when you lend money."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                    owedShown.forEachIndexed { i, o ->
                        if (i > 0) Divider()
                        val hidden = "o:${o.id}" in d.hidden
                        val acct = l.account(o.accountId)?.name ?: ""
                        val back = l.owedPaid(o)
                        val left = l.owedLeft(o)
                        ItemRow(
                            icon = if (o.lent) "user" else "receipt", chipBg = p.posSoft, chipFg = p.pos,
                            name = if (o.lent) tr("%1\$s owes you", o.name) else o.name,
                            sub = (if (hidden) tr("Hidden · ") else "") + when {
                                o.done -> tr("Received on %1\$s", acct)
                                back > 0 -> tr("%1\$s of %2\$s back · tap to add more", fmt.small(back), fmt.small(o.amountCents))
                                // Their part of a shared payment (Spotify Family): the payment's name and day.
                                o.lent && o.note.isNotBlank() -> tr("Their part of %1\$s · %2\$s", o.note, dateText(o.since, today))
                                o.lent -> tr("Lent %1\$s from %2\$s", dateText(o.since, today), acct)
                                else -> (o.expected?.let { tr("Expected ") + dateText(it, today) + " · " } ?: "") + o.note.ifBlank { tr("Into %1\$s", acct) }
                            },
                            amount = "+" + fmt.small(if (o.done) o.amountCents else left), amountColor = p.moneyIn, faded = o.done || hidden, tick = d.settings.moneyListStyle == MoneyListStyle.TICK,
                            button = if (o.done) tr("Undo") else trAs("btn.gotit", "Got it"), hidden = hidden,
                            onHide = { vm.update(if (hidden) tr("Showing %1\$s again", o.name) else tr("%1\$s hidden · still counted", o.name)) { Ops.toggleHidden(it, "o:${o.id}") } },
                            onButton = {
                                if (o.done) vm.update(tr("Marked as not received")) { Ops.unsettleOwed(it, o.id) }
                                else vm.update(tr("Got +%1\$s · %2\$s", fmt.plain(left), acct)) { Ops.settleOwed(it, o.id, today) }
                            },
                            onOpen = { ui.itemForm = ItemForm.edit(o) }
                        )
                    }
                    if (owedHidden > 0) HiddenToggle(owedHidden, ui)
                }
            }
        }
}

fun accountSub(l: Ledger, id: String, fmt: Fmt): String {
    val a = l.account(id) ?: return ""
    val debt = l.cardDebtOf(id)
    val lock = if (a.locked && a.kind != AccountKind.CARD) tr(" · locked") else ""
    // Kept in another currency: what it's worth in the main one.
    l.curOf(a)?.let { return tr("≈ %1\$s · in %2\$s", fmt.big(l.balance(id)), it) + lock }
    if (debt < 0) return tr("%1\$s on it · %2\$s on the card%3\$s", fmt.big(l.balance(id)), fmt.big(-debt), lock)
    return when {
        a.kind == AccountKind.CARD -> tr("Credit card · paid from %1\$s", l.account(a.payFromId)?.name ?: "–") + if (a.payDay > 0) tr(" on the %1\$s", dayOrd(a.payDay)) else ""
        a.kind == AccountKind.DEPOT -> tr("%1\$s cash · %2\$s in stocks%3\$s", fmt.big(l.cashBalance(id)), fmt.big(l.stocksValue(a)), lock)
        a.kind == AccountKind.CASH -> tr("In your wallet")
        a.savings == SavingsMode.WHOLE -> tr("Savings account")
        a.savings == SavingsMode.PART && l.savingsOf(id) > 0 -> tr("%1\$s set aside · %2\$s free", fmt.big(l.savingsOf(id)), fmt.big(l.free(id)))
        else -> tr("Everyday account")
    }
}

@Composable
private fun HiddenToggle(n: Int, ui: Ui) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButtonSmall(if (ui.showHidden) tr("Hide the %1\$s again", n) else tr("%1\$s hidden · Show", n), color = P.muted) { ui.showHidden = !ui.showHidden }
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(P.surface2).padding(horizontal = 12.dp, vertical = 10.dp)) {
        WholeWordText(label, color = P.muted, fontSize = 12.sp)
        FitLine(value, num(16.sp, FontWeight.SemiBold, color))
    }
}

/** A planned payment or money owed. Two looks, chosen in Settings: buttons under the text, or a tick on the left. */
@Composable
private fun ItemRow(
    icon: String, chipBg: Color, chipFg: Color, name: String, sub: String, amount: String, amountColor: Color,
    faded: Boolean, button: String, hidden: Boolean, onHide: () -> Unit, onButton: () -> Unit, onOpen: () -> Unit, tick: Boolean = false
) {
    val p = P
    val done = button == tr("Undo")
    val eye = @Composable {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).tap(onHide).semanticsLabel(if (hidden) tr("Unhide %1\$s", name) else tr("Hide %1\$s", name)), contentAlignment = Alignment.Center) {
            LineIcon(if (hidden) "eye" else "eyeOff", p.muted, 18.dp)
        }
    }
    val text = @Composable { m: Modifier ->
        Column(m.alpha(if (faded) 0.55f else 1f).tap(onOpen), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = p.muted, fontSize = 13.sp)
            if (tick) Text(amount, style = num(15.sp, FontWeight.SemiBold, amountColor))
        }
    }
    if (tick) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).tap(onButton).semanticsLabel(if (done) tr("Mark %1\$s as not done", name) else "${button}: ${name}"), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(if (done) p.acc else Color.Transparent)
                        .then(if (done) Modifier else Modifier.border(2.dp, if (p.dark) p.dash else Color(0xFF9AA1AD), CircleShape)),
                    contentAlignment = Alignment.Center
                ) { if (done) LineIcon("check", p.accInk, 16.dp) }
            }
            text(Modifier.weight(1f))
            eye()
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.alpha(if (faded) 0.55f else 1f)) { Chip(icon, chipBg, chipFg) }
            Column(Modifier.weight(1f)) {
                text(Modifier.fillMaxWidth())
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(amount, style = num(16.sp, FontWeight.SemiBold, amountColor), maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).alpha(if (faded) 0.55f else 1f))
                    eye()
                    Box(Modifier.touch48().height(40.dp).clip(CircleShape).background(p.accSoft).tap(onButton).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(button, color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}


/** The Start a trip dialog is open (Money › Trip). */
private var startTripOpen by androidx.compose.runtime.mutableStateOf(false)

/** Starting a trip asks first, and which set-aside money the trip may use (decision 12 A). */
@Suppress("UNUSED_PARAMETER")
private fun askStartTrip(vm: WalletViewModel) { startTripOpen = true }

/**
 * "Start a trip?": tick the set-aside money the trip uses (each goal with money, and set-aside money not in a
 * goal). Ticked money counts as spendable and becomes the trip budget; the rest stays protected. A goal named
 * like a trip is ticked to start with ([Trip.defaultOn]).
 */
@Composable
private fun StartTripDialog(vm: WalletViewModel, fmt: Fmt, onClose: () -> Unit) {
    val p = P
    val l = vm.ledger
    val sources = Trip.sources(l)
    var picked by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(sources.filter { Trip.defaultOn(it) }.map { it.key }.toSet()) }
    val chosen = sources.filter { it.key in picked }
    val sum = chosen.sumOf { it.cents }
    fun label(s: Trip.Source): String = s.goal?.let { goalName(it) } ?: tr("Set aside, not in a goal")
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("Start a trip?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EvenText(if (sources.isEmpty()) tr("Trip spending starts at 0. Your free money counts as usual.") else tr("Trip spending starts at 0. Use money set aside for:"), color = p.muted, fontSize = 14.sp, lineHeight = 20.sp)
                sources.forEach { s ->
                    val on = s.key in picked
                    val names = s.accountIds.mapNotNull { id -> l.account(id)?.name }.joinToString(", ")
                    val sub = when {
                        on -> tr("%1\$s · spends down as you go", fmt.main(s.cents))
                        s.goal == null -> tr("%1\$s in %2\$s", fmt.main(s.cents), names)
                        else -> tr("%1\$s · stays protected", fmt.main(s.cents))
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).tap { picked = if (on) picked - s.key else picked + s.key }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).then(if (on) Modifier.background(p.acc) else Modifier.border(2.dp, p.dash, RoundedCornerShape(6.dp))), contentAlignment = Alignment.Center) {
                            if (on) LineIcon("check", p.accInk, 16.dp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(label(s), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }
                if (sum > 0) EvenText(tr("Trip budget: %1\$s (from %2\$s)", fmt.main(sum), chosen.joinToString(", ") { label(it) }), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                else if (sources.isNotEmpty()) EvenText(tr("Nothing ticked: only free money counts, set-aside money stays protected."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = {
            TextButtonSmall(tr("Start trip"), p.acc) {
                val keys = picked
                onClose()
                vm.update(if (sum > 0) tr("Travel mode on · trip budget %1\$s", fmt.main(sum)) else tr("Travel mode on")) { Trip.start(it, keys, vm.today) }
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted) { onClose() } },
        containerColor = p.surface
    )
}

/** Travel mode switch: savings and locked accounts count as spendable while it is on. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TravelCard(vm: WalletViewModel, ui: Ui) {
    val p = P
    val on = vm.data.settings.travelMode
    val l = vm.ledger
    if (!on) {
        // Off: one slim row. Starting a trip asks first, since it makes savings spendable.
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { askStartTrip(vm) }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LineIcon("plane", p.muted, 18.dp)
            EvenText(tr("Travel mode · off"), color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            EvenText(tr("Start trip ›"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    // Only the top row switches travel mode, so a tap near the trip budget field can't turn it off.
    Card {
        Row(Modifier.clip(RoundedCornerShape(14.dp)).tap { askEndTrip(vm, Fmt(vm.data.settings)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("plane", if (on) TRAVEL.copy(alpha = 0.18f) else p.surface2, if (on) TRAVEL else p.muted)
            Column(Modifier.weight(1f)) {
                EvenText(tr("Travel mode"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                EvenText(if (!on) tr("Make your savings spendable for a while")
                    else if (vm.data.settings.tripUses == null) tr("On · savings and locked accounts count as spendable")
                    else Trip.used(l).map { s -> s.goal?.let { goalName(it) } ?: tr("Set aside, not in a goal") }.takeIf { it.isNotEmpty() }?.let { tr("On · the trip uses %1\$s", it.joinToString(", ")) }
                        ?: tr("On · only free money counts, set-aside money stays protected"), color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
            }
            Switch(on)
        }
        if (on) {
            // Optional budget for the whole trip; the Home card then counts down from it.
            // The budget is kept in the trip currency (main currency when there is none).
            val budget = vm.data.settings.travelBudgetCents
            val tc = app.simplewallet.core.Currency.of(l.tripCur ?: vm.data.settings.currency)
            fun tf(x: Long) = Money.format(x, c = tc)
            val budgetOn = vm.data.settings.tripBudgetOn
            ToggleRow(tr("Trip budget"), tr("A budget in %1\$s for this trip. Your monthly budget stays as it is.", tc.code), budgetOn, {
                vm.update { it.copy(settings = it.settings.copy(tripBudgetOn = !it.settings.tripBudgetOn)) }
            }, Modifier.padding(top = 6.dp))
            var text by androidx.compose.runtime.saveable.rememberSaveable(budget, tc.code) { androidx.compose.runtime.mutableStateOf(if (budget > 0) Money.toInput(budget) else "") }
            EvenText(maskAmounts(if (budgetOn && budget > 0) tr("Trip: %1\$s of %2\$s spent · %3\$s left", tf(l.tripSpentNative), tf(budget), tf(maxOf(0, l.tripLeftNative))) else tr("Trip so far: %1\$s", tf(l.tripSpentNative)) + if (budgetOn) tr(" · set a trip budget to count down from it") else "", vm.data.settings.hideAmounts),
                color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            if (budgetOn) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("Trip budget (%1\$s)", tc.symbol), icon = "plane", numeric = true, modifier = Modifier.weight(1f), bg = p.surface2)
                val cents = if (text.isBlank()) 0L else Money.parse(text)
                SoftButton(tr("Set"), bg = p.accSoft, fg = p.acc) {
                    if (cents == null || cents < 0) return@SoftButton
                    vm.update(if (cents > 0) tr("Trip budget %1\$s", tf(cents)) else tr("Trip budget removed")) { Ops.setTripBudget(it, cents) }
                }
            }
            // Trip currency: + opens in it while travel mode is on, and the trip shows in it too.
            val s = vm.data.settings
            val trip = s.tripCurrency?.takeIf { it != s.currency }
            var pick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            var rateFor by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            var noRate by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            var typeRate by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            fun applyTrip(code: String?) {
                vm.update(code?.let { tr("Trip currency %1\$s · + opens in it", curLabel(it)) } ?: tr("No trip currency")) {
                    // A trip budget moves to the new trip currency at the saved rates.
                    val lt = Ledger(it, vm.today)
                    val b = it.settings.travelBudgetCents
                    val nb = if (b > 0) lt.fromMain(lt.toMain(b, lt.tripCur), code?.takeIf { c -> c != it.settings.currency }) else b
                    it.copy(settings = it.settings.copy(tripCurrency = code, travelBudgetCents = nb))
                }
            }
            // A currency without a saved rate isn't switched to yet: the budget would lose its value. Ask how to get a rate first.
            fun setTrip(code: String?) {
                if (code != null && code != s.currency && vm.data.settings.rates[code] == null) noRate = code
                else { applyTrip(code); if (code != null && code != s.currency) vm.updateRatesNow(code) }
            }
            EvenText(tr("Trip currency"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(tr("None"), trip == null) { setTrip(null) }
                (s.currencies.filter { it != s.currency } + listOfNotNull(trip)).distinct().sorted().forEach { c -> Pill(curLabel(c), trip == c) { setTrip(c) } }
                Pill(tr("More…"), false) { pick = true }
            }
            if (trip != null) Text(
                (s.rates[trip]?.let { r -> Money.withSymbol("1") + " = " + rateText(r) + "\u00A0" + app.simplewallet.core.Currency.of(trip).symbol + " · " + tr("fetched %1\$s", fetchedText(s.ratesFetched)) } ?: tr("No rate yet")) +
                    (if (s.travelBudgetCents > 0) " · " + tr("≈ %1\$s left", app.simplewallet.core.Money.format(l.fromMain(maxOf(0, l.tripLeft), trip), c = app.simplewallet.core.Currency.of(trip))) else ""),
                color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
            )
            if (pick) CurrencyListDialog(tr("Trip currency"), setOfNotNull(trip), multi = false, exclude = s.currency, first = s.currencies.sorted(),
                extra = tr("None"), onExtra = { setTrip(null) }, onPick = { setTrip(it) }, onClose = { pick = false })
            rateFor?.let { rc -> RateDialog(vm, rc) { rateFor = null } }
            noRate?.let { rc ->
                NoRateDialog(curLabel(rc), if (s.travelBudgetCents > 0 && budgetOn) tf(s.travelBudgetCents) else null, onClose = { noRate = null },
                    onLater = {
                        noRate = null
                        vm.showToast(tr("Set a rate for %1\$s in Settings › Currency › Exchange rates", rc), action = tr("Open") to { ui.page = Page.RATES })
                    },
                    onType = { noRate = null; typeRate = rc },
                    onFetch = {
                        noRate = null
                        vm.updateRatesNow(rc) { got ->
                            if (got?.get(rc) != null) applyTrip(rc)
                            else vm.showToast(tr("No internet · set the rate in Settings › Currency › Exchange rates"), action = tr("Open") to { ui.page = Page.RATES })
                        }
                    })
            }
            typeRate?.let { rc -> RateDialog(vm, rc) { r -> typeRate = null; if (r != null) applyTrip(rc) } }
            if (s.calcTravel) Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp).clip(RoundedCornerShape(12.dp)).background(TRAVEL.copy(alpha = 0.14f)).tap { ui.page = Page.CALC },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                LineIcon("calc", TRAVEL, 18.dp)
                Text(tr("Currency calculator"), color = TRAVEL, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** Whole percentages of [values] that always add up to 100 (largest remainders get the leftover points). */
fun percentsTo100(values: List<Long>): List<Int> {
    val sum = values.sum()
    if (sum <= 0L) return values.map { 0 }
    val exact = values.map { it * 100.0 / sum }
    val out = exact.map { it.toInt() }.toMutableList()
    var left = 100 - out.sum()
    exact.indices.sortedByDescending { exact[it] - out[it] }.forEach { i -> if (left > 0) { out[i]++; left-- } }
    return out
}

/** No rate yet for a picked trip currency: fetch it, type it, or later (one row of three equal buttons). */
@Composable
private fun NoRateDialog(cur: String, budget: String?, onClose: () -> Unit, onLater: () -> Unit, onType: () -> Unit, onFetch: () -> Unit) {
    val p = P
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("No rate for %1\$s yet", cur)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EvenText(tr("Load today's rate online?") + (budget?.let { " " + tr("Your trip budget stays %1\$s until then.", it) } ?: ""), color = p.muted, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DialogChoice(tr("Later"), Modifier.weight(1f), p.surface2, p.text, onLater)
                    DialogChoice(trAs("rate.type", "Type it in"), Modifier.weight(1f), p.accSoft, p.acc, onType)
                    DialogChoice(trAs("rate.fetch", "Load online"), Modifier.weight(1f), p.acc, p.accInk, onFetch)
                }
                EvenText(tr("Also later in Settings › Currency › Exchange rates."), color = p.muted, fontSize = 12.sp)
            }
        },
        confirmButton = {},
        containerColor = p.surface
    )
}

/** An equal-width dialog button whose label may wrap to two lines (never cut). */
@Composable
internal fun DialogChoice(label: String, modifier: Modifier, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(bg).tap(onClick).padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 15.sp)
    }
}

/** Ending a trip asks first (like starting one), with what the trip used. */
internal fun askEndTrip(vm: WalletViewModel, fmt: Fmt) {
    val l0 = Ledger(vm.data, vm.today)
    val spent = l0.tripSpent
    val used = Trip.end(vm.data, vm.today).second
    // A trip that picked its set-aside money (12 A) says which money it used; an older trip talks about savings.
    val picked = vm.data.settings.tripUses != null
    val names = Trip.used(l0).joinToString(", ") { s -> s.goal?.let { goalName(it) } ?: tr("Set aside, not in a goal") }
    vm.ask(tr("End trip?"),
        tr("Trip so far %1\$s", fmt.plain(spent)) + (if (used > 0) (if (picked) tr(" · %1\$s of it from %2\$s", fmt.plain(used), names) else tr(" · %1\$s of it from savings", fmt.plain(used))) else "") + ". " +
            (if (picked) tr("Set-aside money is protected again afterwards.") else tr("Savings are locked again afterwards.")),
        tr("End trip")) {
        val (next, u) = Trip.end(vm.data, vm.today)
        vm.update(tr("Travel mode off · trip spending %1\$s", fmt.plain(spent)) + (if (u > 0) (if (picked) tr(" · %1\$s from %2\$s", fmt.plain(u), names) else tr(" · used %1\$s of savings", fmt.plain(u))) else if (picked) "" else tr(" · savings locked again"))) { next }
    }
}
