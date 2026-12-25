package app.simplewallet.ui

import androidx.compose.foundation.layout.fillMaxHeight
import app.simplewallet.core.MoneyListStyle
import app.simplewallet.core.MoneySummaryStyle
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        EvenText(tr("Money"), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))

        // Three parts, one at a time: Accounts, Goals, Coming up (remembered as Settings › Screens says).
        var part by rememberView(vm, app.simplewallet.core.Views.MONEY)
        Segmented(listOf(0 to tr("Accounts"), 1 to tr("Goals"), 2 to tr("Coming up")), part, { part = it }, fitLabels = true)
        if (part == 1) { GoalsSection(vm, fmt); return@Column }
        if (part == 2) { MoneyComingUp(vm, ui, fmt); return@Column }

        // A trip on: the full Travel card on top. Off: a small Trip chip on the net worth card.
        if (d.settings.travelMode) TravelCard(vm, ui)

        val after = l.afterAll(d.settings.showOwed) + app.simplewallet.core.Things.netWorth(l) - l.total
        val afterLabel = if (d.settings.showOwed) tr("After planned & owed") else tr("After planned payments")
        Card(padding = 18.dp) {
            // The explanation hides behind a small (i) (14 Dec "less space" pick 6B).
            var why by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Net worth today"), color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).tap { why = !why }.semanticsLabel(tr("What counts here")), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(18.dp).border(1.5.dp, if (why) p.acc else p.muted, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                            Text("i", color = if (why) p.acc else p.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (!d.settings.travelMode) Pill(tr("Trip"), false, icon = "plane") { askStartTrip(vm) }
            }
            val net = app.simplewallet.core.Things.netWorth(l)
            val more = d.things.isNotEmpty() || d.loans.isNotEmpty()
            val big = fmt.big(net)
            Box(Modifier.tap { ui.sum = SumAsk(if (more) app.simplewallet.core.Sums.Of.NET else app.simplewallet.core.Sums.Of.TOTAL) }) { FitLine(big, num(fitSize(big, 40.sp, 11), FontWeight.SemiBold, p.text)) }
            if (fmt.showing) Text("= " + fmt.main(net) + " · " + tr("1 %1\$s = %2\$s %3\$s", Money.currency.code, d.settings.rates[fmt.view?.code]?.let { rateText(it) } ?: "?", fmt.view?.code ?: ""), color = p.muted, fontSize = 13.sp)
            if (why) EvenText(if (more) tr("Your accounts and the things you own, minus loans. Money owed to you counts when it arrives.") else tr("Accounts, cash and stocks. Money owed to you counts when it arrives."), color = p.muted, fontSize = 13.sp)
            Gap(14.dp)
            if (d.settings.moneySummaryStyle == MoneySummaryStyle.TILES) {
                WorthBar(ui, l, fmt)
                Gap(8.dp)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(afterLabel, color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
                    Text(fmt.big(after), style = num(16.sp, FontWeight.SemiBold, p.acc))
                }
            } else {
                val parts = l.mine.map { it to l.balance(it.id) }.filter { it.second > 0 }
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
                if (d.things.isNotEmpty()) SumLine(tr("Things you own"), "+" + fmt.big(d.things.sumOf { it.valueCents }), p.text)
                if (d.loans.isNotEmpty()) SumLine(tr("Loans"), "−" + fmt.big(app.simplewallet.core.Loans.openTotal(l)), p.text)
                Gap(10.dp)
                Divider()
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(afterLabel, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(fmt.big(after), style = num(16.sp, FontWeight.SemiBold, p.acc))
                }
            }
        }

        var addAcct by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        if (addAcct) AddAccountSheet(vm, { addAcct = false }, more = true)
        var cashPeek by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        cashPeek?.let { id -> if (vm.data.accounts.firstOrNull { it.id == id }?.kind == AccountKind.DEPOT) DepotPeekDialog(vm, ui, fmt, id) { cashPeek = null } else CashPeekDialog(vm, ui, id) { cashPeek = null } }
        var loanOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        loanOpen?.let { LoanSheet(vm, ui, fmt, it) { loanOpen = null } }
        SectionLabel(tr("Accounts")) { TextButtonSmall(tr("Manage")) { ui.page = Page.ACCOUNTS } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                // Accounts that aren't your money stand last, under "Not counted" (25 Dec pick 68 A).
                val shown = d.accounts.filter { !it.archived }.sortedBy { it.notMine }
                @Composable fun loans() = d.loans.forEach { x ->
                    val open = app.simplewallet.core.Loans.state(l, x).left
                    MoneyRow(x.icon, x.name, (if (open > 0) "−" else "") + fmt.big(open), loanSub(vm, x), if (open > 0) p.minus else p.muted) { loanOpen = x.id }
                    Divider()
                }
                shown.forEachIndexed { i, a ->
                    if (i > 0) Divider()
                    if (a.notMine && shown.getOrNull(i - 1)?.notMine != true) { loans(); EvenText(tr("Not counted"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp)) }
                    val bal = l.shown(a.id)
                    // What the card owes is already off the account it is paid from: shown grey (25 Dec pick 49 A).
                    val taken = a.kind == AccountKind.CARD && bal < 0 && l.account(a.payFromId) != null
                    // Hold a cash row: its bills and coins in a small pop-up (19 Dec pick 5B).
                    Row(Modifier.fillMaxWidth().combinedClickable(onClick = { ui.accountOpen = a.id }, onLongClick = if (a.kind == AccountKind.CASH || (a.kind == AccountKind.DEPOT && a.stocks.isNotEmpty())) ({ cashPeek = a.id }) else null)
                        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chip(a.icon, p.surface2, p.text)
                        // Name and balance share the top line; the grey line under them gets the full width.
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(a.name, color = if (taken) p.muted else p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (a.locked && a.kind != AccountKind.CARD && !d.settings.travelMode) LineIcon("lock", p.muted, 13.dp)
                                // Cash entries whose bills still need a look (13 Dec pick 3A).
                                val toCheck = if (a.kind == AccountKind.CASH) app.simplewallet.core.Cash.unsure(d, a.id).size else 0
                                if (toCheck > 0) Text(tr("%1\$s to check", toCheck), color = p.warn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                                    modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(p.warnSoft).padding(horizontal = 8.dp, vertical = 2.dp))
                                Text(fmt.acctShown(l, a), style = num(16.sp, FontWeight.SemiBold, if (taken) p.muted else if (bal < 0) p.minus else p.text), maxLines = 1, softWrap = false)
                            }
                            fmt.acctReal(l, a)?.let { Text(tr("Holds %1\$s", it), color = p.muted, fontSize = 13.sp, maxLines = 1) }
                            Text(accountSub(l, a.id, fmt), color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
                        }
                    }
                }
                Divider()
                if (shown.none { it.notMine }) loans()
                Row(Modifier.fillMaxWidth().tap { addAcct = true }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    EvenText(tr("+ Add account"), color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        ThingsPart(vm, fmt)

        // ---- Pay button and loyalty cards (Settings switch, off by default) ----
        if (d.settings.payCards) PayCardsSection(vm, ui)
        // ---- Documents: passport / licence photos, encrypted on this phone only (Settings switch, off by default) ----
        if (d.settings.documents) DocumentsSection(vm, ui)

        // ---- money in: each job or source on its own (salary, Kindergeld, rent you get…) ----
        val incomes = d.recurring.filter { it.income && !app.simplewallet.core.Life.isOver(it) }.sortedBy { it.nextDate }
        SectionLabel(tr("Money in")) { if (incomes.isNotEmpty()) Text("+" + fmt.small(l.incomePerMonth) + tr(" a month"), style = num(13.sp, FontWeight.SemiBold, p.moneyIn)) }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (incomes.isEmpty()) EvenText(tr("Add your paycheck and any other money that comes regularly, like child benefit. Home asks you on its day."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 14.dp))
                incomes.forEach { r ->
                    Row(Modifier.fillMaxWidth().tap { ui.recurringOpen = r.id }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val cat = recCategory(d, r)
                        if (cat != null) p.cat(cat.color).let { col -> Chip(catIcon(cat), col.copy(alpha = if (p.dark) 0.18f else 0.12f), col) } else Chip("arrowIn", p.posSoft, p.pos)
                        Column(Modifier.weight(1f)) {
                            Text(r.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((cat?.let { it.name + " · " } ?: "") + shortEvery(r.every, r.unit) + " · " + if (app.simplewallet.core.Life.isPaused(r, today)) tr("Paused") else dateText(r.nextDate, today), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("+" + recAmount(r, fmt), style = num(16.sp, FontWeight.SemiBold, p.moneyIn))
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

        if (d.trips.isNotEmpty()) Card(onClick = { ui.page = Page.TRIPS }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("plane", p.surface2, p.text)
                Column(Modifier.weight(1f)) {
                    Text(tr("Past trips"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tripTitle(d.trips.first()) + " · " + fmt.big(d.trips.first().cents), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LineIcon("chevron", p.muted, 16.dp)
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
 * Money › Coming up: one list of everything ahead (as on the Coming up page) with All / To pay / To get pills;
 * planned payments and money owed carry their Paid / Got it button there. One "+ Add" in the header (the big +
 * always logs spending).
 */
@Composable
private fun MoneyComingUp(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val showOwed = d.settings.showOwed || ui.owedPeek
    SectionLabel(tr("Coming up")) { ComingUpAdd(vm, ui) }
    ComingUpBody(vm, ui, fmt, showOwed)
    if (!showOwed) {
        val n = d.owed.count { !it.done }
        if (n > 0) SoftButton(tr("Show money owed to you (%1\$s)", n), Modifier.fillMaxWidth(), fg = p.muted) { ui.owedPeek = true }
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
        a.kind == AccountKind.CARD && l.balance(id) < 0 && l.account(a.payFromId) != null -> tr("Already taken off %1\$s", l.account(a.payFromId)!!.name)
        a.kind == AccountKind.CARD -> tr("Credit card · paid from %1\$s", l.account(a.payFromId)?.name ?: "–") + if (a.payDay > 0) tr(" on the %1\$s", dayOrd(a.payDay)) else ""
        // Crypto (15 Dec picks 2B + 13A): own wallets show only coins; the change over the last day follows.
        a.crypto && a.coinsOnly -> tr("%1\$s in coins%2\$s", fmt.big(l.stocksValue(a)), lock) + change24Text(a)
        a.crypto -> tr("%1\$s cash · %2\$s in coins%3\$s", fmt.big(l.cashBalance(id)), fmt.big(l.stocksValue(a)), lock) + change24Text(a)
        a.kind == AccountKind.DEPOT -> tr("%1\$s cash · %2\$s in stocks%3\$s", fmt.big(l.cashBalance(id)), fmt.big(l.stocksValue(a)), lock)
        a.kind == AccountKind.CASH -> tr("In your wallet")
        a.savings == SavingsMode.WHOLE -> tr("Savings account")
        a.savings == SavingsMode.PART && l.savingsOf(id) > 0 -> tr("%1\$s set aside · %2\$s free", fmt.big(l.savingsOf(id)), fmt.big(l.freeAfterCards(id)))
        else -> tr("Everyday account")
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
    var name by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var until by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<java.time.LocalDate?>(null) }
    var pickDay by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (pickDay) DatePickDialog(until ?: vm.today.plusDays(7), { until = maxOf(it, vm.today); pickDay = false }) { pickDay = false }
    val chosen = sources.filter { it.key in picked }
    val sum = chosen.sumOf { it.cents }
    fun label(s: Trip.Source): String = s.goal?.let { goalName(it) } ?: tr("Set aside, not in a goal")
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("Start a trip?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InputField(name, { name = it.take(40) }, tr("Name, e.g. Rome"), icon = "plane", bg = p.surface2)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(until?.let { tr("Until %1\$s", dateText(it, vm.today)) } ?: tr("Last day (optional)"), until != null, "calendar") { pickDay = true }
                    if (until != null) Pill("✕", false) { until = null }
                }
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
                val keys = picked; val last = until; val called = name
                onClose()
                vm.update(if (sum > 0) tr("Travel mode on · trip budget %1\$s", fmt.main(sum)) else tr("Travel mode on")) { Trip.start(it, keys, vm.today, last, called) }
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
        Row(Modifier.clip(RoundedCornerShape(14.dp)).tap { askEndTrip(vm, ui, Fmt(vm.data.settings)) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
            // The last day, if you like: Home asks then whether you're back (25 Dec pick 77 A).
            var pickDay by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            val last = vm.data.settings.tripUntil
            if (pickDay) DatePickDialog(last ?: vm.today.plusDays(7), { x -> pickDay = false; vm.update(tr("Saved")) { it.copy(settings = it.settings.copy(tripUntil = maxOf(x, vm.today))) } }) { pickDay = false }
            NavRow(tr("Last day"), last?.let { dateText(it, vm.today) } ?: tr("Not set"), sub = tr("Home asks then if you're back")) { pickDay = true }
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
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
internal fun askEndTrip(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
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
        vm.update(tr("Travel mode off · trip spending %1\$s", fmt.plain(spent)) + (if (u > 0) (if (picked) tr(" · %1\$s from %2\$s", fmt.plain(u), names) else tr(" · used %1\$s of savings", fmt.plain(u))) else if (picked) "" else tr(" · savings locked again")),
            action = if (next.trips.size > vm.data.trips.size) tr("See it") to { ui.page = Page.TRIPS } else null) { next }
    }
}

/** " · −1,8 % 24 h": a crypto account's change over the last day (15 Dec pick 13A), or nothing. */
fun change24Text(a: app.simplewallet.core.Account): String = app.simplewallet.core.Crypto.change24(a)?.let { " · " + signedPct(it) + " " + tr("24 h") } ?: ""

/** "+2,4 %" / "−1,8 %". */
fun signedPct(x: Double): String = (if (x >= 0) "+" else "−") + pct(String.format(appLocale(), "%.1f", kotlin.math.abs(x)))
