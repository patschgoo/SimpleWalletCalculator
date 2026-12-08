package app.simplewallet.ui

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
import java.time.YearMonth

@Composable
fun MoneyScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = Ledger(d)
    val today = vm.today
    val month = YearMonth.from(today)
    val showOwed = d.settings.showOwed || ui.owedPeek

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Money", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))

        TravelCard(vm)

        Card(padding = 18.dp) {
            Text("Ready · if you cashed out everything today", color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(fmt.big(l.total), style = num(30.sp, FontWeight.Medium, p.text), maxLines = 1)
            Text("Accounts, cash and stocks. Money owed to you isn't counted until it arrives.", color = p.muted, fontSize = 12.sp)
            Gap(12.dp)
            Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Savings", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    val from = d.accounts.filter { l.savingsOf(it.id) > 0 }.joinToString(" + ") { (if (it.savings == SavingsMode.PART) "part of " else "") + it.name }
                    if (from.isNotEmpty()) Text(from, color = p.muted, fontSize = 12.sp)
                }
                Text(fmt.big(l.savingsTotal), style = num(16.sp, FontWeight.SemiBold, p.pos))
            }
            Divider()
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (d.settings.showOwed) "After planned payments and money owed come in" else "After planned payments", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(fmt.big(l.afterAll(d.settings.showOwed)), style = num(16.sp, FontWeight.SemiBold, p.acc))
            }
        }

        SectionLabel("Accounts") { TextButtonSmall("Manage") { ui.page = Page.ACCOUNTS } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                d.accounts.forEachIndexed { i, a ->
                    if (i > 0) Divider()
                    val bal = l.shown(a.id)
                    Row(Modifier.fillMaxWidth().tap { ui.accountOpen = a.id }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chip(a.icon, p.accSoft, p.acc)
                        Column(Modifier.weight(1f)) {
                            Text(a.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(accountSub(l, a.id, fmt), color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(fmt.big(bal), style = num(16.sp, FontWeight.SemiBold, if (bal < 0) p.warn else p.text))
                            if (a.locked && a.kind != AccountKind.CARD && !d.settings.travelMode) LineIcon("lock", p.muted, 13.dp)
                        }
                        LineIcon("chevron", p.muted, 16.dp)
                    }
                }
            }
        }

        // ---- income: each job or source on its own ----
        val incomes = d.recurring.filter { it.income }.sortedBy { it.nextDate }
        SectionLabel("Income") { if (incomes.isNotEmpty()) Text("+" + fmt.small(l.incomePerMonth) + " a month", style = num(13.sp, FontWeight.SemiBold, p.pos)) }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (incomes.isEmpty()) Text("Add your paycheck and any other income, like a second job. Each one is booked on its day.", color = p.muted, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 14.dp))
                incomes.forEach { r ->
                    Row(Modifier.fillMaxWidth().tap { ui.recurringOpen = r.id }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Chip("arrowIn", p.posSoft, p.pos)
                        Column(Modifier.weight(1f)) {
                            Text(r.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.simplewallet.core.Recur.everyText(r.every, r.unit).replaceFirstChar { it.uppercase() } + " · next " + dateText(r.nextDate, today) + " · " + (l.account(r.accountId)?.name ?: ""), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("+" + fmt.small(r.amountCents), style = num(16.sp, FontWeight.SemiBold, p.pos))
                    }
                    Divider()
                }
                Box(Modifier.fillMaxWidth().tap {
                    ui.recurringForm = RecurringForm.new(d.settings.defaultAccountId, today).copy(income = true, color = REC_COLORS[5])
                }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text(if (incomes.isEmpty()) "+ Add income" else "+ Add another income, e.g. second job", color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Card(onClick = { openRecurring(ui, vm.data.settings) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("repeat", p.accSoft, p.acc)
                Column(Modifier.weight(1f)) {
                    Text("Recurring payments & income", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("Subscriptions, rent, paychecks", color = p.muted, fontSize = 13.sp)
                }
                Text(fmt.small(l.recurringPerMonth) + "/mo", style = num(15.sp, FontWeight.SemiBold, p.text))
                LineIcon("chevron", p.muted, 16.dp)
            }
        }

        // ---- planned ----
        val planned = d.planned.filter { !it.done || (it.done && d.txs.any { t -> t.sourceId == it.id && YearMonth.from(t.date) == month }) }
        val plannedShown = planned.filter { ui.showHidden || "p:${it.id}" !in d.hidden }
        val plannedHidden = planned.count { "p:${it.id}" in d.hidden }
        SectionLabel("Planned one-time payments")
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (plannedShown.isEmpty()) Text(if (plannedHidden > 0) "All hidden." else "Nothing planned. Add something you'll buy or pay later.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                plannedShown.forEachIndexed { i, pl ->
                    if (i > 0) Divider()
                    val hidden = "p:${pl.id}" in d.hidden
                    ItemRow(
                        icon = "gift", chipBg = p.surface2, chipFg = p.muted, name = pl.name,
                        sub = (if (hidden) "Hidden · " else "") + when {
                            pl.done -> "Paid from ${l.account(pl.accountId)?.name ?: ""}"
                            pl.date != null -> "Planned for " + dayLabel(pl.date!!, today)
                            else -> "Planned · from ${l.account(pl.accountId)?.name ?: ""}"
                        },
                        amount = "−" + fmt.small(pl.amountCents), amountColor = p.text, faded = pl.done || hidden,
                        button = if (pl.done) "Undo" else "Paid", hidden = hidden,
                        onHide = { vm.update(if (hidden) "Showing ${pl.name} again" else "${pl.name} hidden · still counted") { Ops.toggleHidden(it, "p:${pl.id}") } },
                        onButton = {
                            if (pl.done) vm.update("Marked as not paid") { Ops.unpayPlanned(it, pl.id) }
                            else vm.update("Paid −${fmt.plain(pl.amountCents)} · ${l.account(pl.accountId)?.name}") { Ops.payPlanned(it, pl.id, today) }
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
            SoftButton("Show money owed to you ($n)", Modifier.fillMaxWidth(), fg = p.muted) { ui.owedPeek = true }
        } else {
            val owedShown = owed.filter { ui.showHidden || "o:${it.id}" !in d.hidden }
            val owedHidden = owed.count { "o:${it.id}" in d.hidden }
            SectionLabel("Money coming to you")
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    if (owedShown.isEmpty()) Text(if (owedHidden > 0) "All hidden." else "Nobody owes you anything. Use “Lent” when you lend money.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                    owedShown.forEachIndexed { i, o ->
                        if (i > 0) Divider()
                        val hidden = "o:${o.id}" in d.hidden
                        val acct = l.account(o.accountId)?.name ?: ""
                        val back = l.owedPaid(o)
                        val left = l.owedLeft(o)
                        ItemRow(
                            icon = if (o.lent) "user" else "receipt", chipBg = p.posSoft, chipFg = p.pos,
                            name = if (o.lent) "${o.name} owes you" else o.name,
                            sub = (if (hidden) "Hidden · " else "") + when {
                                o.done -> "Received on $acct"
                                back > 0 -> "${fmt.small(back)} of ${fmt.small(o.amountCents)} back · tap to add more"
                                o.lent -> "Lent ${dateText(o.since, today)} from $acct"
                                else -> (o.expected?.let { "Expected " + dateText(it, today) + " · " } ?: "") + o.note.ifBlank { "Into $acct" }
                            },
                            amount = "+" + fmt.small(if (o.done) o.amountCents else left), amountColor = p.pos, faded = o.done || hidden,
                            button = if (o.done) "Undo" else "Got it", hidden = hidden,
                            onHide = { vm.update(if (hidden) "Showing ${o.name} again" else "${o.name} hidden · still counted") { Ops.toggleHidden(it, "o:${o.id}") } },
                            onButton = {
                                if (o.done) vm.update("Marked as not received") { Ops.unsettleOwed(it, o.id) }
                                else vm.update("Got +${fmt.plain(left)} · $acct") { Ops.settleOwed(it, o.id, today) }
                            },
                            onOpen = { ui.itemForm = ItemForm.edit(o) }
                        )
                    }
                    if (owedHidden > 0) HiddenToggle(owedHidden, ui)
                }
            }
        }

        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                .border(1.5.dp, p.dash, RoundedCornerShape(14.dp)).tap { ui.itemForm = ItemForm.new(d.settings.defaultAccountId) }.padding(12.dp),
            contentAlignment = Alignment.Center
        ) { Text("+ Add a planned payment or money owed to you", color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

fun accountSub(l: Ledger, id: String, fmt: Fmt): String {
    val a = l.account(id) ?: return ""
    val debt = l.cardDebtOf(id)
    val lock = if (a.locked && a.kind != AccountKind.CARD) " · locked" else ""
    if (debt < 0) return "${fmt.big(l.balance(id))} on it · ${fmt.big(-debt)} on the card$lock"
    return when {
        a.kind == AccountKind.CARD -> "Credit card · paid from ${l.account(a.payFromId)?.name ?: "–"}" + if (a.payDay > 0) " on the ${a.payDay}." else ""
        a.kind == AccountKind.DEPOT -> "${fmt.big(l.cashBalance(id))} cash · ${fmt.big(l.stocksValue(a))} in stocks$lock"
        a.kind == AccountKind.CASH -> "In your wallet"
        a.savings == SavingsMode.WHOLE -> "Savings account$lock"
        a.savings == SavingsMode.PART && l.savingsOf(id) > 0 -> "${fmt.big(l.savingsOf(id))} saved · ${fmt.big(l.free(id))} free$lock"
        else -> "Everyday account$lock"
    }
}

@Composable
private fun HiddenToggle(n: Int, ui: Ui) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButtonSmall(if (ui.showHidden) "Hide $n hidden again" else "$n hidden · Show", color = P.muted) { ui.showHidden = !ui.showHidden }
    }
}

@Composable
private fun ItemRow(
    icon: String, chipBg: Color, chipFg: Color, name: String, sub: String, amount: String, amountColor: Color,
    faded: Boolean, button: String, hidden: Boolean, onHide: () -> Unit, onButton: () -> Unit, onOpen: () -> Unit
) {
    val p = P
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).alpha(if (faded) 0.55f else 1f).tap(onOpen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(icon, chipBg, chipFg)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(amount, style = num(15.sp, FontWeight.SemiBold, amountColor))
            }
        }
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).tap(onHide).semanticsLabel(if (hidden) "Unhide $name" else "Hide $name"), contentAlignment = Alignment.Center) {
            LineIcon(if (hidden) "eye" else "eyeOff", p.muted, 18.dp)
        }
        Box(Modifier.height(40.dp).clip(CircleShape).background(p.accSoft).tap(onButton).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(button, color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Travel mode switch: savings and locked accounts count as spendable while it is on. */
@Composable
fun TravelCard(vm: WalletViewModel) {
    val p = P
    val on = vm.data.settings.travelMode
    val l = Ledger(vm.data, vm.today)
    Card(onClick = {
        val spent = l.tripSpent
        val (next, used) = Ops.setTravel(vm.data, !on, vm.today)
        vm.update(if (!on) "Travel mode on · your savings count as spendable" else "Travel mode off · trip spending ${Money.format(spent)}" + (if (used > 0) " · used ${Money.format(used)} of savings" else " · savings locked again")) { next }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("plane", if (on) TRAVEL.copy(alpha = 0.18f) else p.surface2, if (on) TRAVEL else p.muted)
            Column(Modifier.weight(1f)) {
                Text("Travel mode", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(if (on) "On · savings and locked accounts count as spendable" else "Make your savings spendable for a while", color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
            }
            Switch(on)
        }
        if (on) {
            // Optional budget for the whole trip; the Home card then counts down from it.
            val budget = vm.data.settings.travelBudgetCents
            var text by androidx.compose.runtime.saveable.rememberSaveable(budget) { androidx.compose.runtime.mutableStateOf(if (budget > 0) Money.toInput(budget) else "") }
            Text(if (budget > 0) "Trip: ${Money.format(l.tripSpent)} of ${Money.format(budget)} spent · ${Money.format(maxOf(0, l.tripLeft))} left" else "Trip so far: ${Money.format(l.tripSpent)} spent · set a trip budget to count down from it",
                color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } }, "Trip budget in € (optional)", icon = "plane", numeric = true, modifier = Modifier.weight(1f))
                val cents = if (text.isBlank()) 0L else Money.parse(text)
                SoftButton("Set", bg = p.accSoft, fg = p.acc) {
                    if (cents == null || cents < 0) return@SoftButton
                    vm.update(if (cents > 0) "Trip budget ${Money.format(cents)}" else "Trip budget removed") { Ops.setTripBudget(it, cents) }
                }
            }
        }
    }
}
