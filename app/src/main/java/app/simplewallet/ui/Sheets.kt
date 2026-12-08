package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Owed
import app.simplewallet.core.Planned
import app.simplewallet.core.SavingsMode
import app.simplewallet.core.Stock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// ---------------- date picking ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) { DatePicker(state = state) }
}

/** "Today · Yesterday · 3 Dec" pills. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun DateRow(date: LocalDate, today: LocalDate, noDate: Boolean = false, onNoDate: (() -> Unit)? = null, onPick: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("When", color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(52.dp).padding(top = 12.dp))
        androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("Today", !noDate && date == today) { onPick(today) }
            Pill("Yesterday", !noDate && date == today.minusDays(1)) { onPick(today.minusDays(1)) }
            val other = !noDate && date != today && date != today.minusDays(1)
            Pill(if (other) dateText(date, today) else "Other day", other) { picking = true }
            if (onNoDate != null) Pill("Later, no date", noDate) { onNoDate() }
        }
    }
    if (picking) DatePickDialog(date, onPick) { picking = false }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun AccountPills(label: String, accounts: List<Pair<String, String>>, selected: String?, onPick: (String) -> Unit) {
    // All accounts stay visible: the buttons wrap onto more lines instead of running off the edge.
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(52.dp).padding(top = 12.dp))
        androidx.compose.foundation.layout.FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            accounts.forEach { (id, name) -> Pill(name, id == selected) { onPick(id) } }
        }
    }
}

// ---------------- planned payment / money owed form ----------------

data class ItemForm(
    val owed: Boolean, val editId: String?, val name: String, val amount: String,
    val accountId: String, val date: LocalDate?, val note: String,
    /** A partial payback being typed in. */
    val part: String = ""
) {
    companion object {
        fun new(acct: String) = ItemForm(false, null, "", "", acct, null, "")
        fun edit(p: Planned) = ItemForm(false, p.id, p.name, Money.toInput(p.amountCents), p.accountId, p.date, "")
        fun edit(o: Owed) = ItemForm(true, o.id, o.name, Money.toInput(o.amountCents), o.accountId, o.expected, o.note)
    }
}

@Composable
fun ItemFormSheet(vm: WalletViewModel, ui: Ui) {
    val f = ui.itemForm
    var picking by remember { mutableStateOf(false) }
    Sheet(f != null, onClose = { ui.itemForm = null }) {
        if (f == null) return@Sheet
        val d = vm.data
        SheetHeader(if (f.editId != null) (if (f.owed) "Money owed to you" else "Planned payment") else "Add", onClose = { ui.itemForm = null })
        if (f.editId == null) Segmented(listOf(false to "I'll pay", true to "I'll get money"), f.owed, { ui.itemForm = f.copy(owed = it) })
        InputField(f.name, { ui.itemForm = f.copy(name = it) }, if (f.owed) "Who or what? e.g. Hans, Tax refund" else "What for? e.g. Something for Papa", icon = "pencil")
        InputField(f.amount, { v -> ui.itemForm = f.copy(amount = v.filter { it.isDigit() || it == ',' || it == '.' }) }, "Amount in €", icon = "cash", numeric = true)
        AccountPills(if (f.owed) "To" else "From", d.accounts.filter { it.kind != AccountKind.DEPOT }.map { it.id to it.name }, f.accountId) { ui.itemForm = f.copy(accountId = it) }
        if (f.owed) InputField(f.note, { ui.itemForm = f.copy(note = it) }, "Note (optional), e.g. Return 1 of 3", icon = "pencil")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (f.owed) "Expected" else "When", color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(52.dp))
            Pill("No date", f.date == null) { ui.itemForm = f.copy(date = null) }
            Pill(f.date?.let { dateText(it, vm.today) } ?: "Pick a date", f.date != null) { picking = true }
        }
        val amt = Money.parse(f.amount)
        val ok = f.name.isNotBlank() && amt != null && amt > 0
        BigButton(if (f.editId != null) "Save" else if (f.owed) "Add money owed" else "Add planned payment", ok) {
            val cents = amt ?: return@BigButton
            vm.update(if (f.editId == null) "Added ${f.name.trim()}" else "Saved") { data -> saveItem(f, data, cents, vm.today) }
            ui.itemForm = null
        }
        val open = f.editId != null && (if (f.owed) d.owed.any { it.id == f.editId && !it.done } else d.planned.any { it.id == f.editId && !it.done })
        if (open && f.editId != null) {
            // Edits made in the form (amount, account) are saved first, so the booked amount is the one shown.
            val paid = if (f.owed) d.owed.firstOrNull { it.id == f.editId }?.let { app.simplewallet.core.Ledger(d, vm.today).owedPaid(it) } ?: 0L else 0L
            val left = maxOf(0L, (amt ?: 0L) - paid)
            if (f.owed && paid > 0) Text("${Money.format(paid)} of ${Money.format(amt ?: 0)} paid back so far · ${Money.format(left)} left", color = P.muted, fontSize = 13.sp)
            SoftButton(if (f.owed) "Got it all · add +${Money.format(left)} now" else "Paid · take −${Money.format(amt ?: 0)} off now", Modifier.fillMaxWidth(), bg = P.accSoft, fg = P.acc) {
                val cents = amt?.takeIf { f.name.isNotBlank() && it > 0 }
                vm.update(if (f.owed) "Received ${f.name}" else "Paid ${f.name}") { d0 ->
                    val d1 = if (cents != null) saveItem(f, d0, cents, vm.today) else d0
                    if (f.owed) Ops.settleOwed(d1, f.editId, vm.today) else Ops.payPlanned(d1, f.editId, vm.today)
                }
                ui.itemForm = null
            }
            if (f.owed) {
                // Partial payback: books what came in, the rest stays open.
                val part = Money.parse(f.part)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InputField(f.part, { v -> ui.itemForm = f.copy(part = v.filter { it.isDigit() || it == ',' || it == '.' }) }, "Got part of it? €", icon = "cash", numeric = true, modifier = Modifier.weight(1f))
                    val okPart = part != null && part > 0 && part < left && amt != null && f.name.isNotBlank()
                    SoftButton("Add part", bg = if (okPart) P.accSoft else P.surface2, fg = if (okPart) P.acc else P.muted) {
                        if (!okPart || part == null || amt == null) return@SoftButton
                        vm.update("Got +${Money.format(part)} from ${f.name.trim()} · ${Money.format(left - part)} left") { d0 ->
                            Ops.settleOwed(saveItem(f, d0, amt, vm.today), f.editId, vm.today, part)
                        }
                        ui.itemForm = null
                    }
                }
            }
        }
        if (f.editId != null) {
            SoftButton("Delete", Modifier.fillMaxWidth(), fg = P.warn) {
                vm.update("Deleted ${f.name}") { if (f.owed) Ops.deleteOwed(it, f.editId) else Ops.deletePlanned(it, f.editId) }
                ui.itemForm = null
            }
        }
    }
    if (picking && f != null) DatePickDialog(f.date ?: vm.today, { ui.itemForm = ui.itemForm?.copy(date = it) }) { picking = false }
}

/** Adds or saves a planned payment / money owed from the form. */
private fun saveItem(f: ItemForm, data: app.simplewallet.core.WalletData, cents: Long, today: java.time.LocalDate): app.simplewallet.core.WalletData =
                when {
                    f.editId == null && f.owed -> Ops.addOwed(data, f.name, cents, f.accountId, f.note.trim(), today, f.date)
                    f.editId == null -> Ops.addPlanned(data, f.name, cents, f.accountId, f.date)
                    f.owed -> {
                        val old = data.owed.firstOrNull { it.id == f.editId }
                        var nd = data.copy(owed = data.owed.map { if (it.id == f.editId) it.copy(name = f.name.trim(), amountCents = cents, accountId = f.accountId, note = f.note.trim(), expected = f.date) else it })
                        // Lent money: the lend entry follows the new amount (paybacks keep what really came back).
                        if (old != null && old.lent) nd = nd.copy(txs = nd.txs.map { t ->
                            if (t.sourceId == old.id && t.kind == app.simplewallet.core.TxKind.LEND)
                                t.copy(amountCents = cents, accountId = f.accountId, title = "Lent to ${f.name.trim()}")
                            else t
                        })
                        nd
                    }
                    else -> data.copy(planned = data.planned.map { if (it.id == f.editId) it.copy(name = f.name.trim(), amountCents = cents, accountId = f.accountId, date = f.date) else it })
                }

// ---------------- stocks ----------------

data class StockForm(val accountId: String, val id: String?, val name: String, val shares: String, val price: String)

@Composable
fun StockFormSheet(vm: WalletViewModel, ui: Ui) {
    val f = ui.stockForm
    Sheet(f != null, onClose = { ui.stockForm = null }) {
        if (f == null) return@Sheet
        SheetHeader(if (f.id == null) "Add a stock" else f.name, sub = "Update the price whenever you like", onClose = { ui.stockForm = null })
        InputField(f.name, { ui.stockForm = f.copy(name = it) }, "Name, e.g. Microsoft", icon = "trend")
        InputField(f.shares, { v -> ui.stockForm = f.copy(shares = v.filter { it.isDigit() || it == ',' || it == '.' }) }, "Shares, e.g. 3 or 0,5", icon = "grid", numeric = true)
        InputField(f.price, { v -> ui.stockForm = f.copy(price = v.filter { it.isDigit() || it == ',' || it == '.' }) }, "Price per share in €", icon = "cash", numeric = true)
        val shares = f.shares.replace(',', '.').toDoubleOrNull()
        val price = Money.parse(f.price)
        val ok = f.name.isNotBlank() && shares != null && shares >= 0 && price != null
        if (ok) Text("Worth ${Money.format(Math.round(shares!! * price!!))}", color = P.muted, fontSize = 14.sp)
        BigButton("Save", ok) {
            vm.update("Saved ${f.name.trim()}") { d ->
                val (id, d1) = if (f.id != null) f.id to d else Ops.newStockId(d)
                Ops.upsertStock(d1, f.accountId, Stock(id, f.name.trim(), shares!!, price!!))
            }
            ui.stockForm = null
        }
        if (f.id != null) SoftButton("Remove stock", Modifier.fillMaxWidth(), fg = P.warn) {
            vm.update("Removed ${f.name}") { Ops.deleteStock(it, f.accountId, f.id) }
            ui.stockForm = null
        }
    }
}

// ---------------- account sheet ----------------

private val NOTES = listOf(5, 10, 20, 50, 100, 200)
private val NOTE_COLORS = mapOf(5 to 0xFF64748BL, 10 to 0xFFDC2626L, 20 to 0xFF2563EBL, 50 to 0xFFEA580CL, 100 to 0xFF16A34AL, 200 to 0xFFA16207L)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AccountSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val id = ui.accountOpen
    val counts = remember(id) { mutableStateOf(NOTES.associateWith { 0 }) }
    Sheet(id != null, onClose = { ui.accountOpen = null }) {
        val d = vm.data
        val l = Ledger(d)
        val a = l.account(id) ?: return@Sheet
        val p = P
        val bal = l.shown(a.id)
        val isCard = a.kind == AccountKind.CARD
        SheetHeader(a.name, accountSub(l, a.id, fmt), a.icon, onClose = { ui.accountOpen = null })
        Text(fmt.big(bal), style = num(40.sp, androidx.compose.ui.text.font.FontWeight.Medium, if (bal < 0) p.warn else p.text))
        if (!isCard && l.cardDebtOf(a.id) < 0) Text(
            "${fmt.big(l.balance(a.id))} are on the account. ${fmt.big(-l.cardDebtOf(a.id))} of it is owed on your card, so it's already taken off.",
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp
        )
        if (isCard) {
            val payers = d.accounts.filter { it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT }
            Text(if (bal < 0) "You owe ${fmt.big(-bal)} on this card. It's already taken off ${l.account(a.payFromId)?.name ?: "the paying account"}." else "Nothing owed on this card.", color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            AccountPills("Paid from", payers.map { it.id to it.name }, a.payFromId) { pid -> vm.update { Ops.updateAccount(it, a.copy(payFromId = pid)) } }
            BigButton(if (bal < 0) "Pay off card" else "Nothing to pay off", bal < 0 && a.payFromId != null) { ui.entry = Entry.PayCard(a.id) }
            Text("Pay off in full by itself each month", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 1, 5, 10, 15, 20, 25, 28).forEach { day ->
                    Pill(if (day == 0) "Off" else "On the $day.", a.payDay == day) {
                        vm.update(if (day == 0) "Pay off by hand" else "Paid off on the $day. each month") { Ops.setPayDay(it, a.id, day, vm.today) }
                    }
                }
            }
        }
        if (bal < 0 && !isCard) Text(
            if (a.kind == AccountKind.CASH) "Cash can't be below 0. You probably took money from an ATM without logging it: use Move money from your bank, or correct the balance."
            else "This account is below 0. If that's not right, correct the balance.",
            color = p.warn, fontSize = 13.sp, lineHeight = 18.sp
        )

        if (a.kind == AccountKind.BANK) {
            Segmented(listOf(SavingsMode.PART to "Partly savings", SavingsMode.WHOLE to "All savings"), a.savings, { m ->
                vm.update { Ops.updateAccount(it, a.copy(savings = m, locked = m == SavingsMode.WHOLE)) }
            })
        }
        if (a.savings == SavingsMode.PART && a.kind != AccountKind.DEPOT) {
            val (room, saved) = Ops.asideRoom(d, a.id)
            Card {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("Saved in this account", color = p.muted, fontSize = 13.sp)
                        Text(fmt.big(saved), style = num(20.sp, color = p.pos))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Free to use", color = p.muted, fontSize = 13.sp)
                        Text(fmt.big(room), style = num(20.sp, color = p.text))
                    }
                }
                Gap(12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton("Put aside", Modifier.weight(1f), bg = p.posSoft, fg = p.pos) { ui.entry = Entry.Aside(a.id, false) }
                    SoftButton("Take out", Modifier.weight(1f)) { ui.entry = Entry.Aside(a.id, true) }
                }
            }
        }
        if (a.kind == AccountKind.DEPOT) {
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth().tap { ui.entry = Entry.SetBalance(a.id) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Cash in depot", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text("Not invested · tap to correct", color = p.muted, fontSize = 13.sp)
                        }
                        Text(fmt.big(l.cashBalance(a.id)), style = num(16.sp, color = p.text))
                    }
                    a.stocks.forEach { s ->
                        Divider()
                        Row(Modifier.fillMaxWidth().tap { ui.stockForm = StockForm(a.id, s.id, s.name, s.shares.toString().removeSuffix(".0").replace('.', ','), Money.toInput(s.priceCents)) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Text("${s.shares.toString().removeSuffix(".0").replace('.', ',')} shares × ${Money.format(s.priceCents)} · tap to update price", color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(fmt.big(s.valueCents), style = num(16.sp, color = p.text))
                        }
                    }
                    Divider()
                    Box(Modifier.fillMaxWidth().tap { ui.stockForm = StockForm(a.id, null, "", "", "") }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("+ Add a stock", color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (a.kind == AccountKind.CASH) {
            val c = counts.value
            val counted = c.entries.sumOf { (note, n) -> note * n * 100L }
            Row(Modifier.padding(horizontal = 4.dp)) {
                Text("Count your cash", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(Money.format(counted), style = num(15.sp, color = p.text))
            }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    NOTES.forEach { note ->
                        val col = p.cat(NOTE_COLORS.getValue(note))
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.width(56.dp).height(30.dp).clip(RoundedCornerShape(8.dp)).background(col.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                Text("$note €", color = col, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(if (c.getValue(note) > 0) Money.format(note * c.getValue(note) * 100L) else "–", color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            IconButtonBox("minus", "One less", bg = p.surface2, size = 40.dp) { counts.value = c + (note to maxOf(0, c.getValue(note) - 1)) }
                            Text("${c.getValue(note)}", style = num(16.sp, color = p.text), modifier = Modifier.width(24.dp))
                            IconButtonBox("plus", "One more", bg = p.surface2, size = 40.dp) { counts.value = c + (note to c.getValue(note) + 1) }
                        }
                    }
                }
            }
            Text("Coins aren't counted: add them with Correct balance if you like.", color = p.muted, fontSize = 12.sp)
            if (counted > 0) BigButton("Set cash to ${Money.format(counted)}") {
                vm.update("Cash set to ${Money.format(counted)}") { Ops.setBalance(it, a.id, counted, vm.today) }
                counts.value = NOTES.associateWith { 0 }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("Correct balance", Modifier.weight(1f)) { ui.entry = Entry.SetBalance(a.id) }
            SoftButton("Move money", Modifier.weight(1f)) { ui.entry = Entry.New(app.simplewallet.core.TxKind.MOVE, a.id, d.accounts.firstOrNull { it.id != a.id }?.id) }
        }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (!isCard) {
                    ToggleRow("Counts for spending", if (a.locked) "Locked: not part of what you can spend (travel mode still uses it)" else "Part of what you can spend each month", !a.locked, {
                        vm.update(if (a.locked) "${a.name} counts for spending" else "${a.name} locked") { Ops.updateAccount(it, a.copy(locked = !a.locked)) }
                    })
                    Divider()
                }
                ToggleRow("Show on Home", "Off: hidden from the Home screen, still counted in the total", a.showOnHome, {
                    vm.update { Ops.updateAccount(it, a.copy(showOnHome = !a.showOnHome)) }
                })
            }
        }
    }
}

// ---------------- manage accounts ----------------

@Composable
fun AccountsScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    var renaming by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf(AccountKind.BANK) }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader("Accounts") { ui.page = null }
        Text("Tap an account to rename it, use it for new entries, or remove it. Use the arrows to sort: Home shows them in this order.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                d.accounts.forEachIndexed { i, a ->
                    if (i > 0) Divider()
                    if (renaming == a.id) {
                        var name by remember(a.id) { mutableStateOf(a.name) }
                        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            InputField(name, { name = it }, "Account name")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoftButton("Cancel", Modifier.weight(1f)) { renaming = null }
                                SoftButton("Save name", Modifier.weight(1f), bg = p.accSoft, fg = p.acc) {
                                    if (name.isNotBlank()) vm.update { Ops.updateAccount(it, a.copy(name = name.trim())) }
                                    renaming = null
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (a.id != d.settings.defaultAccountId) SoftButton("Use for new entries", Modifier.weight(1f)) {
                                    vm.update("New entries use ${a.name}") { it.copy(settings = it.settings.copy(defaultAccountId = a.id)) }; renaming = null
                                }
                                if (Ops.canDeleteAccount(d, a.id)) SoftButton("Remove", Modifier.weight(1f), fg = p.warn) {
                                    vm.update("Removed ${a.name}") { Ops.deleteAccount(it, a.id) }; renaming = null
                                }
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().tap { renaming = a.id }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Chip(a.icon, p.accSoft, p.acc)
                            Column(Modifier.weight(1f)) {
                                Text(a.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Text(when (a.kind) { AccountKind.BANK -> "Bank account"; AccountKind.CASH -> "Cash"; AccountKind.DEPOT -> "Depot (cash + stocks)"; AccountKind.CARD -> "Credit card" } + if (a.id == d.settings.defaultAccountId) " · used for new entries" else "", color = p.muted, fontSize = 13.sp)
                            }
                            if (i > 0) IconButtonBox("up", "Move ${a.name} up", bg = p.surface2, size = 36.dp) { vm.update { Ops.moveAccount(it, a.id, -1) } }
                            if (i < d.accounts.lastIndex) IconButtonBox("down", "Move ${a.name} down", bg = p.surface2, size = 36.dp) { vm.update { Ops.moveAccount(it, a.id, 1) } }
                        }
                    }
                }
            }
        }
        Text("Accounts with entries can't be removed, so your history stays right.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        SectionLabel("Add an account")
        Card {
            InputField(newName, { newName = it }, "Name (optional), e.g. Tagesgeld")
            Gap(10.dp)
            Segmented(listOf(AccountKind.BANK to "Bank", AccountKind.CASH to "Cash", AccountKind.DEPOT to "Depot", AccountKind.CARD to "Card"), newKind, { newKind = it })
            Gap(10.dp)
            BigButton("Add account") {
                val kindName = when (newKind) { AccountKind.BANK -> "Konto"; AccountKind.CASH -> "Cash"; AccountKind.DEPOT -> "Stocks"; AccountKind.CARD -> "Credit card" }
                // Plain name for the first of a kind; numbers once there are two ("Stocks" becomes "Stocks 1").
                val sameKind = d.accounts.count { it.kind == newKind }
                val auto = newName.isBlank()
                if (auto) newName = if (sameKind == 0) kindName else "$kindName ${sameKind + 1}"
                val renameFirst = auto && sameKind == 1 && d.accounts.firstOrNull { it.kind == newKind }?.name == kindName
                val savings = when (newKind) { AccountKind.DEPOT, AccountKind.CARD -> SavingsMode.NONE; else -> SavingsMode.PART }
                val firstId = d.accounts.firstOrNull { it.kind == newKind }?.id
                vm.update("Added ${newName.trim()}") { dd ->
                    val renamed = if (renameFirst && firstId != null) dd.copy(accounts = dd.accounts.map { if (it.id == firstId) it.copy(name = "$kindName 1") else it }) else dd
                    Ops.addAccount(renamed, newName, newKind, savings)
                }
                newName = ""
            }
        }
    }
}

@Composable
fun PageHeader(title: String, trailing: (@Composable () -> Unit)? = null, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButtonBox("back", "Back", onClick = onBack)
        Text(title, color = P.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}
