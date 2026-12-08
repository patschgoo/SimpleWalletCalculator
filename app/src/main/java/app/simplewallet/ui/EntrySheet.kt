package app.simplewallet.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Ledger
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Recognition
import app.simplewallet.core.SavingsMode
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import app.simplewallet.core.WalletData
import java.time.LocalDate
import java.time.YearMonth

/** Everything typed into the sheet. Reset each time it opens. */
private class Form {
    var kind by mutableStateOf(TxKind.OUT)
    var amount by mutableStateOf("")
    var note by mutableStateOf("")
    var cat by mutableStateOf("groc")
    var catTouched by mutableStateOf(false)
    var guess by mutableStateOf<Recognition.Guess?>(null)
    var acct by mutableStateOf("k1")
    var to by mutableStateOf("k2")
    var date by mutableStateOf(LocalDate.now())
    var moreCats by mutableStateOf(false)
    var limitMode by mutableStateOf(LimitMode.SPEND)
    /** Part of received money that goes to savings, typed like an amount. */
    var save by mutableStateOf("")
    var saveTo by mutableStateOf<String?>(null)
    /** The number pad can be folded away to see every option at once. */
    var keypad by mutableStateOf(true)
    /** "Later, no date": goes to Coming up without a day. */
    var noDate by mutableStateOf(false)
}

@Composable
fun EntrySheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val e = ui.entry
    val f = remember { Form() }
    val d = vm.data
    // Fill the form whenever a new request opens the sheet.
    LaunchedEffect(e) {
        if (e == null) return@LaunchedEffect
        vm.refreshDay()
        val def = d.settings.defaultAccountId
        f.amount = ""; f.note = ""; f.catTouched = false; f.guess = null; f.moreCats = false; f.date = vm.today
        f.cat = d.categories.firstOrNull { !it.isIncome }?.id ?: "other"
        f.acct = def; f.to = d.accounts.firstOrNull { it.id != def }?.id ?: def
        f.keypad = true; f.noDate = false; f.save = ""; f.saveTo = d.settings.lastSaveTo?.takeIf { id -> d.accounts.any { it.id == id } }
        when (e) {
            is Entry.New -> {
                f.kind = if (e.fromPlus && d.settings.plusRemembers) d.settings.lastKind else e.kind
                e.accountId?.let { f.acct = it }
                e.toAccountId?.let { f.to = it }
            }
            is Entry.Edit -> {
                val t = d.txs.firstOrNull { it.id == e.txId }
                if (t == null) { ui.entry = null; return@LaunchedEffect }
                // Corrections and savings changes can be negative: keep the sign.
                f.kind = t.kind; f.amount = Money.toInput(t.amountCents, signed = t.kind == TxKind.ADJ || t.kind == TxKind.SAVE)
                f.note = t.title; f.acct = t.accountId; f.to = t.toAccountId ?: f.to; f.date = t.date
                if (t.kind == TxKind.OUT) {
                    f.cat = t.categoryId ?: "other"; f.catTouched = true
                    f.moreCats = d.categories.filter { !it.isIncome }.indexOfFirst { it.id == f.cat } >= 7
                }
            }
            is Entry.SetBalance -> { f.acct = e.accountId; f.kind = TxKind.ADJ }
            is Entry.Aside -> { f.acct = e.accountId; f.kind = TxKind.SAVE }
            Entry.Limit -> { f.kind = TxKind.OUT; f.limitMode = d.settings.limitMode }
            Entry.Goal -> f.kind = TxKind.OUT
            is Entry.PayCard -> {
                f.kind = TxKind.MOVE; f.acct = e.cardId
                val owed = -Ledger(d).balance(e.cardId)
                if (owed > 0) f.amount = Money.toInput(owed)
            }
            is Entry.CategoryLimit -> f.kind = TxKind.OUT
        }
    }
    Sheet(e != null, onClose = { ui.entry = null }, full = true, dim = ui.accountOpen == null && ui.recurringOpen == null) {
        if (e == null) return@Sheet
        EntryContent(vm, ui, fmt, e, f)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.EntryContent(vm: WalletViewModel, ui: Ui, fmt: Fmt, e: Entry, f: Form) {
    val p = P
    val d = vm.data
    val l = Ledger(d)
    val editTx = (e as? Entry.Edit)?.let { ed -> d.txs.firstOrNull { it.id == ed.txId } }
    val isNewOrEdit = e is Entry.New || e is Entry.Edit
    // Kinds you can switch between. Special entries (lend, bill…) keep their kind when edited.
    val switchable = e is Entry.New || (editTx != null && editTx.kind in listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE))
    val amt = Money.parse(f.amount)
    val validCats = d.categories.filter { !it.isIncome }

    val title: String? = when (e) {
        is Entry.SetBalance -> "Correct " + (l.account(e.accountId)?.name ?: "")
        is Entry.Aside -> (if (e.takeOut) "Take out of savings in " else "Put aside in ") + (l.account(e.accountId)?.name ?: "")
        Entry.Limit -> "Monthly budget"
        Entry.Goal -> "Monthly savings goal"
        is Entry.PayCard -> "Pay off " + (l.account(e.cardId)?.name ?: "card")
        is Entry.CategoryLimit -> "Limit for " + (l.category(e.categoryId)?.name ?: "")
        is Entry.Edit -> if (!switchable) kindName(f.kind) else null
        else -> null
    }

    // ---- header ----
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (switchable) {
            Box(Modifier.weight(1f)) {
                Segmented(
                    listOf(TxKind.OUT to "Spent", TxKind.IN to "Received", TxKind.MOVE to "Move") + if (e is Entry.New) listOf(TxKind.LEND to "Lent") else emptyList(),
                    f.kind, { f.kind = it }, height = 40.dp, fontSize = 13.sp
                )
            }
        } else {
            Text(title ?: "", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2)
        }
        IconButtonBox("close", "Close") { ui.entry = null }
    }

    // Everything between the header and the keypad scrolls, so Save never gets pushed off small screens.
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // ---- amount ----
    val hint: String? = when (e) {
        is Entry.SetBalance -> if (l.account(e.accountId)?.kind == AccountKind.DEPOT) "Cash in the depot now: ${fmt.plain(l.cashBalance(e.accountId))}. Stocks keep their own prices."
            else "Now ${fmt.plain(l.balance(e.accountId))}. Type the real balance. Use ± for an overdrawn account."
        is Entry.Aside -> { val (room, saved) = Ops.asideRoom(d, e.accountId); if (e.takeOut) "${fmt.plain(saved)} saved here" else "${fmt.plain(room)} free to put aside" }
        Entry.Limit -> if (f.limitMode == LimitMode.KEEP) {
            val keep = amt ?: d.settings.keepCents
            val room = Ledger(d.copy(settings = d.settings.copy(keepCents = keep))).keepRoom()
            "Spendable now (unlocked accounts, after cards): ${fmt.plain(l.spendable)}. Keeping ${fmt.plain(keep)} leaves ${fmt.plain(room)} to spend this month, after payments still due."
        } else {
            val m = YearMonth.from(vm.today)
            val past = (1..3).map { l.monthStats(m.minusMonths(it.toLong())) }.filter { it.txCount > 0 }
            if (past.isEmpty()) "Now ${fmt.plain(d.settings.monthlyLimitCents)}. Recurring payments are not counted."
            else "Now ${fmt.plain(d.settings.monthlyLimitCents)}. You spent about ${fmt.plain(past.sumOf { it.spentCents } / past.size)} a month lately."
        }
        Entry.Goal -> "Now ${fmt.plain(d.settings.savingsGoalCents)}. 0 means no goal."
        is Entry.PayCard -> "You owe ${fmt.plain(-l.balance(e.cardId))}. It's taken from ${l.account(l.account(e.cardId)?.payFromId)?.name ?: "the paying account"}; your totals stay the same."
        is Entry.CategoryLimit -> "Now ${l.category(e.categoryId)?.limitCents?.takeIf { it > 0 }?.let { fmt.plain(it) } ?: "no limit"}. 0 means no limit."
        else -> if (f.kind == TxKind.LEND) "Lending isn't spending. It goes to money owed to you." else null
    }
    if (e is Entry.Limit) {
        Segmented(listOf(LimitMode.SPEND to "Spend up to", LimitMode.KEEP to "Keep at least"), f.limitMode, { f.limitMode = it }, height = 40.dp, fontSize = 13.sp, onSheet = true)
        Text(
            if (f.limitMode == LimitMode.KEEP) "Of all your money, how much should always stay? The rest is what you can spend."
            else "How much you may spend each month. Recurring payments are not counted.",
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).tap { f.keypad = true }) {
        // Shown like everywhere else (1.234,50 and a real minus), and smaller as it gets longer so the € always fits.
        val shownAmount = if (f.amount.isEmpty()) "0" else inputDisplay(f.amount)
        val bigSize = fitSize(shownAmount, 56.sp, 7)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(shownAmount, style = num(bigSize, FontWeight.SemiBold, if (f.kind == TxKind.IN) p.moneyIn else p.text), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
            Text("€", style = num((bigSize.value / 2).sp, FontWeight.Medium, p.muted), modifier = Modifier.alignByBaseline())
        }
        if (hint != null) Text(hint, color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        if (e is Entry.SetBalance || (editTx != null && (editTx.kind == TxKind.ADJ || editTx.kind == TxKind.SAVE))) {
            Gap(6.dp)
            SoftButton("± Plus / minus", bg = p.surface) { f.amount = Money.press(f.amount, '-') }
        }
    }

    // ---- category grid (spending only) ----
    if (isNewOrEdit && f.kind == TxKind.OUT) {
        val shown = if (f.moreCats) validCats else validCats.take(7)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (shown.map { it.id } + if (!f.moreCats) listOf("__more") else emptyList()).chunked(4).forEach { rowIds ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rowIds.forEach { id ->
                        val c = validCats.firstOrNull { it.id == id }
                        val on = c != null && f.cat == c.id
                        val col = if (c != null) p.cat(c.color) else p.muted
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .tap { if (c == null) f.moreCats = true else { f.cat = c.id; f.catTouched = true; f.guess = null } }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(Modifier.size(46.dp).then(if (on) Modifier.border(2.dp, col, RoundedCornerShape(16.dp)) else Modifier).padding(3.dp)
                                .clip(RoundedCornerShape(13.dp)).background(if (c != null) col.copy(alpha = if (p.dark) 0.2f else 0.13f) else p.surface2), contentAlignment = Alignment.Center) {
                                LineIcon(c?.icon ?: "grid", col, 21.dp)
                            }
                            // Up to two lines, and every tile keeps room for two, so all tiles are the same height.
                            Text(c?.name ?: "More", color = if (on) p.text else p.muted, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(4 - rowIds.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }

    // ---- note ----
    if (isNewOrEdit) {
        InputField(
            f.note,
            { v ->
                f.note = v
                if (d.settings.recognise && f.kind == TxKind.OUT && !f.catTouched) {
                    val g = Recognition.guess(v, d.learned, validCats.map { it.id }.toSet())
                    if (g != null) {
                        f.cat = g.categoryId; f.guess = g
                        if (validCats.indexOfFirst { it.id == g.categoryId } >= 7) f.moreCats = true
                    } else f.guess = null
                }
            },
            if (f.kind == TxKind.LEND) "Who? e.g. Hans" else if (f.kind == TxKind.MOVE) "Note (optional)" else "What for? e.g. Lidl, Amazon",
            icon = "pencil"
        )
        val g = f.guess
        if (g != null && f.kind == TxKind.OUT) {
            val c = validCats.firstOrNull { it.id == g.categoryId }
            if (c != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
                LineIcon("sparkle", p.cat(c.color), 14.dp)
                Text((if (g.learned) "Remembered from last time: " else "Recognised: ") + c.name + " · tap another to change", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        val canLater = e is Entry.New && (f.kind == TxKind.OUT || f.kind == TxKind.IN)
        DateRow(f.date, vm.today, noDate = canLater && f.noDate, onNoDate = if (canLater) ({ f.noDate = true }) else null) { f.date = it; f.noDate = false }
    }

    // ---- accounts ----
    val usable = d.accounts.filter { it.kind != AccountKind.DEPOT || f.kind == TxKind.MOVE || f.kind == TxKind.IN }
    if (isNewOrEdit) {
        AccountPills(if (f.kind == TxKind.IN) "To" else "From", usable.map { it.id to it.name }, f.acct) { f.acct = it }
        if (f.kind == TxKind.MOVE) {
            AccountPills("To", d.accounts.filter { it.id != f.acct }.map { it.id to it.name }, f.to) { f.to = it }
            Text("Moving money between your accounts never counts as spending.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 2.dp))
        }
    }

    if (e is Entry.New && f.kind == TxKind.IN) {
        Text("Repeats, like a paycheck? Make it recurring income →", color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).tap {
                ui.recurringForm = RecurringForm.new(f.acct, if (f.noDate) vm.today else f.date).copy(
                    income = true, name = f.note.trim(), amount = f.amount, color = REC_COLORS[5], save = f.save
                )
                ui.entry = null
            }.padding(vertical = 8.dp, horizontal = 4.dp))
    }

    // ---- received money: how much goes to savings ----
    if (e is Entry.New && f.kind == TxKind.IN && !f.noDate && !f.date.isAfter(vm.today)) {
        val got = amt ?: 0L
        val targets = d.accounts.filter { a ->
            (a.id == f.acct && a.savings == SavingsMode.PART && a.kind != AccountKind.DEPOT && a.kind != AccountKind.CARD) ||
                (a.id != f.acct && (a.savings == SavingsMode.WHOLE || a.locked) && a.kind != AccountKind.CARD)
        }
        val saveTo = f.saveTo?.takeIf { id -> targets.any { it.id == id } } ?: targets.firstOrNull { it.id != f.acct }?.id ?: targets.firstOrNull()?.id
        val saveAmt = (Money.parse(f.save) ?: 0L).coerceIn(0, got)
        if (targets.isNotEmpty()) Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("How much goes to savings?", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (got > 0) {
                val frac = (saveAmt.toFloat() / got).coerceIn(0f, 1f)
                Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.surface2)) {
                    if (frac < 1f) Box(Modifier.weight(1f - frac).fillMaxHeight().background(p.acc))
                    if (frac > 0f) Box(Modifier.weight(frac).fillMaxHeight().background(p.pos))
                }
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("To spend", color = p.muted, fontSize = 12.sp)
                        Text(Money.format(got - saveAmt), style = num(18.sp, color = p.acc))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("To savings", color = p.muted, fontSize = 12.sp)
                        Text(Money.format(saveAmt), style = num(18.sp, color = p.pos))
                    }
                }
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("None", saveAmt == 0L) { f.save = "" }
                listOf(10, 25, 50).forEach { pct ->
                    val v = got * pct / 100
                    Pill("$pct %", got > 0 && saveAmt == v && v > 0) { f.save = if (v > 0) Money.toInput(v) else "" }
                }
                val last = d.settings.lastSaveCents
                if (last > 0) Pill("Last: ${Money.format(last)}", saveAmt == last) { f.save = Money.toInput(last); d.settings.lastSaveTo?.let { f.saveTo = it } }
            }
            InputField(f.save, { f.save = it }, "Or type an amount", numeric = true, bg = p.surface2)
            if (saveAmt > 0) AccountPills("Into", targets.map { it.id to (if (it.id == f.acct) "Savings in ${it.name}" else it.name) }, saveTo) { f.saveTo = it }
        }
    }

    if (editTx != null) {
        val key = "t:${editTx.id}"
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(if (key in d.hidden) "Unhide" else "Hide from lists", Modifier.weight(1f), bg = p.surface) {
                vm.update(if (key in d.hidden) "Showing it again" else "Hidden · still counted") { Ops.toggleHidden(it, key) }
                ui.entry = null
            }
            SoftButton("Delete", Modifier.weight(1f), bg = p.surface, fg = p.warn) {
                vm.update("Deleted") { Ops.deleteTx(it, editTx.id) }
                ui.entry = null
            }
        }
    }
    }

    // ---- keypad ----
    val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    if (!imeOpen && f.keypad) Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).tap { f.keypad = false }, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line))
        Text("Hide number pad to see all options", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
    if (!imeOpen && !f.keypad) SoftButton("Show number pad", Modifier.fillMaxWidth(), bg = p.surface) { f.keypad = true }
    // Shorter keys on short phones, so the first row of categories stays in view.
    val padHeight = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 720) 180.dp else 224.dp
    if (!imeOpen && f.keypad) Column(Modifier.fillMaxWidth().height(padHeight), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'), listOf(',', '0', '<')).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(p.surface)
                            .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(16.dp)) else Modifier)
                            .tap { f.amount = Money.press(f.amount, k) }
                            .semanticsLabel(if (k == '<') "Delete digit" else k.toString()),
                        contentAlignment = Alignment.Center
                    ) {
                        if (k == '<') LineIcon("backspace", p.text, 24.dp)
                        else Text(k.toString(), style = num(24.sp, FontWeight.Medium, p.text))
                    }
                }
            }
        }
    }

    // ---- save ----
    val ok = when (e) {
        is Entry.SetBalance -> amt != null
        Entry.Goal -> true
        Entry.Limit, is Entry.Aside, is Entry.PayCard -> amt != null && amt > 0
        is Entry.CategoryLimit -> amt != null && amt >= 0
        else -> if (editTx != null && (editTx.kind == TxKind.ADJ || editTx.kind == TxKind.SAVE)) amt != null && amt != 0L else amt != null && amt > 0 &&
            !(f.kind == TxKind.MOVE && f.acct == f.to) &&
            !(f.kind == TxKind.LEND && f.note.isBlank())
    }
    val label = when {
        e is Entry.SetBalance -> if (amt != null) "Set to ${Money.format(amt)}" else "Type the real balance"
        e is Entry.Aside -> if (amt != null && amt > 0) (if (e.takeOut) "Take out ${Money.format(amt)}" else "Put aside ${Money.format(amt)}") else "Enter an amount"
        e is Entry.Limit && f.limitMode == LimitMode.KEEP -> if (amt != null && amt > 0) "Keep at least ${Money.format(amt)}" else "Enter what you want to keep"
        e is Entry.Limit -> if (amt != null && amt > 0) "Spend up to ${Money.format(amt)} a month" else "Enter your monthly limit"
        e is Entry.PayCard -> if (amt != null && amt > 0) "Pay off ${Money.format(amt)}" else "Enter an amount"
        e is Entry.Goal -> if (amt != null && amt > 0) "Set goal to ${Money.format(amt)}" else "No goal"
        e is Entry.CategoryLimit -> if (amt != null && amt > 0) "Set limit to ${Money.format(amt)}" else "No limit"
        e is Entry.Edit && amt != null && amt != 0L -> "Save changes"
        amt == null || amt <= 0 -> "Enter an amount"
        f.kind == TxKind.LEND -> if (f.note.isBlank()) "Type who you lent it to" else "Lend ${Money.format(amt)}"
        f.kind == TxKind.MOVE -> if (f.acct == f.to) "Pick two different accounts" else "Move ${Money.format(amt)}"
        f.kind == TxKind.IN -> "Add +${Money.format(amt)}"
        else -> "Add −${Money.format(amt)}"
    }
    // Who or what goes on a small second line, so the button never wraps.
    val labelSub = when {
        e !is Entry.New || amt == null || amt <= 0 -> null
        f.kind == TxKind.LEND -> f.note.trim().takeIf { it.isNotEmpty() }?.let { "to $it" }
        f.kind == TxKind.OUT -> validCats.firstOrNull { it.id == f.cat }?.name
        else -> null
    }
    // New spending or income for a later day (or no day yet) goes to Coming up, like on the Money tab.
    val toComingUp = e is Entry.New && (f.kind == TxKind.OUT || f.kind == TxKind.IN) && (f.noDate || f.date.isAfter(vm.today))
    val laterEdit = editTx != null && f.date.isAfter(vm.today)
    BigButton(if (toComingUp && amt != null && amt > 0) "Add to Coming up · " + (if (f.kind == TxKind.IN) "+" else "−") + Money.format(amt) else label, ok, sub = if (toComingUp) null else labelSub) { save(vm, ui, e, f, editTx, amt ?: 0) }
    if (toComingUp) Text(
        (if (f.noDate) "No date yet." else "Due ${dateText(f.date, vm.today)}.") + " It waits under Coming up and doesn't touch your balance until you mark it " + (if (f.kind == TxKind.IN) "received." else "paid."),
        color = p.muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
    )
    if (laterEdit) Text("Counts on ${dateText(f.date, vm.today)}. Until then it waits under Coming up.", color = p.muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}

private fun save(vm: WalletViewModel, ui: Ui, e: Entry, f: Form, editTx: Tx?, amt: Long) {
    val today = vm.today
    if (e is Entry.New && f.kind != vm.data.settings.lastKind) vm.remember { it.copy(settings = it.settings.copy(lastKind = f.kind)) }
    val acctName = { d: WalletData, id: String -> d.accounts.firstOrNull { it.id == id }?.name ?: "" }
    when (e) {
        is Entry.SetBalance -> vm.update("${acctName(vm.data, e.accountId)} set to ${Money.format(amt)}") { Ops.setBalance(it, e.accountId, amt, today) }
        is Entry.Aside -> {
            val (room, saved) = Ops.asideRoom(vm.data, e.accountId)
            val v = if (e.takeOut) -minOf(amt, saved) else minOf(amt, room)
            if (v == 0L) { vm.showToast(if (e.takeOut) "Nothing saved here to take out" else "No free money to put aside"); return }
            vm.update(if (v > 0) "Put aside ${Money.format(v)}" else "Took ${Money.format(-v)} out of savings") { Ops.putAside(it, e.accountId, v, today) }
        }
        Entry.Limit -> if (f.limitMode == LimitMode.KEEP)
            vm.update("Keeping at least ${Money.format(amt)}") { it.copy(settings = it.settings.copy(limitMode = LimitMode.KEEP, keepCents = amt)) }
        else vm.update("Spending limit set to ${Money.format(amt)}") { it.copy(settings = it.settings.copy(limitMode = LimitMode.SPEND, monthlyLimitCents = amt)) }
        is Entry.CategoryLimit -> vm.update(if (amt > 0) "Limit set to ${Money.format(amt)}" else "Limit removed") { dd ->
            dd.copy(categories = dd.categories.map { if (it.id == e.categoryId) it.copy(limitCents = amt) else it })
        }
        is Entry.PayCard -> vm.update("Paid ${Money.format(amt)} off the card") { Ops.payCard(it, e.cardId, amt, f.date) }
        Entry.Goal -> vm.update(if (amt > 0) "Savings goal set to ${Money.format(amt)}" else "Savings goal removed") { it.copy(settings = it.settings.copy(savingsGoalCents = amt)) }
        is Entry.New, is Entry.Edit -> {
            val title = f.note.trim()
            when {
                e is Entry.New && f.kind == TxKind.LEND ->
                    vm.update("Lent ${Money.format(amt)} to $title · added to money owed to you") { Ops.lend(it, title, amt, f.acct, f.date) }
                e is Entry.Edit && editTx == null -> Unit // it was removed meanwhile (e.g. by Undo): nothing to save
                editTx != null -> vm.update("Saved") { d0 ->
                    var d1 = d0
                    val changed = editTx.copy(
                        kind = f.kind, amountCents = amt, title = title, accountId = f.acct, date = f.date,
                        categoryId = when (f.kind) { TxKind.OUT -> f.cat; TxKind.IN -> "income"; else -> editTx.categoryId?.takeIf { f.kind == editTx.kind } },
                        toAccountId = if (f.kind == TxKind.MOVE) f.to else null
                    )
                    d1 = Ops.updateTx(d1, changed)
                    // Keep a lend and its "owes you" entry in step.
                    if (editTx.kind == TxKind.LEND && editTx.sourceId != null) {
                        d1 = d1.copy(owed = d1.owed.map { o -> if (o.id == editTx.sourceId && !o.done) o.copy(amountCents = amt, accountId = f.acct, name = title.removePrefix("Lent to ").ifBlank { o.name }) else o })
                    }
                    if (f.kind == TxKind.OUT && title.isNotEmpty() && f.catTouched) d1 = Ops.learn(d1, title, f.cat)
                    d1
                }
                e is Entry.New && (f.kind == TxKind.OUT || f.kind == TxKind.IN) && (f.noDate || f.date.isAfter(today)) -> {
                    val day = if (f.noDate) null else f.date
                    val name = title.ifBlank { if (f.kind == TxKind.IN) "Money coming in" else vm.data.categories.firstOrNull { it.id == f.cat }?.name ?: "Payment" }
                    vm.update("Added to Coming up · ${name}" + (day?.let { " · ${dateText(it, today)}" } ?: "")) { d0 ->
                        if (f.kind == TxKind.IN) Ops.addOwed(d0, name, amt, f.acct, "", today, day)
                        else Ops.addPlanned(d0, name, amt, f.acct, day, f.cat)
                    }
                }
                else -> {
                    val tx = Tx(
                        0, f.kind, amt, title, f.acct, f.date,
                        categoryId = when (f.kind) { TxKind.OUT -> f.cat; TxKind.IN -> "income"; else -> null },
                        toAccountId = if (f.kind == TxKind.MOVE) f.to else null
                    )
                    val laterNote = if (f.date.isAfter(today)) " · counts on ${dateText(f.date, today)}" else ""
                    val msg = when (f.kind) {
                        TxKind.IN -> "Added +${Money.format(amt)}"
                        TxKind.MOVE -> "Moved ${Money.format(amt)}"
                        else -> "Added −${Money.format(amt)}" + (title.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "")
                    } + laterNote
                    val saveTargetOk = f.kind == TxKind.IN && e is Entry.New
                    val saveAmt = if (saveTargetOk) (Money.parse(f.save) ?: 0L).coerceIn(0, amt) else 0L
                    val d00 = vm.data
                    val saveTo = if (saveAmt > 0) f.saveTo?.takeIf { id -> d00.accounts.any { it.id == id } }
                        ?: d00.accounts.firstOrNull { it.id != f.acct && (it.savings == SavingsMode.WHOLE || it.locked) && it.kind != AccountKind.CARD }?.id
                        ?: f.acct.takeIf { d00.accounts.firstOrNull { a -> a.id == it }?.savings == SavingsMode.PART } else null
                    if (saveAmt > 0 && saveTo != null) {
                        vm.update("Added +${Money.format(amt)} · ${Money.format(saveAmt)} to savings" + if (f.date.isAfter(today)) " · counts on ${dateText(f.date, today)}" else "") { Ops.receive(it, tx, saveAmt, saveTo) }
                        ui.entry = null
                        return
                    }
                    vm.update(msg) { d0 ->
                        var d1 = if (f.kind == TxKind.IN && e is Entry.New) Ops.receive(d0, tx, 0, null) else Ops.addTx(d0, tx).first
                        if (f.kind == TxKind.OUT && title.isNotEmpty() && f.catTouched) d1 = Ops.learn(d1, title, f.cat)
                        d1
                    }
                }
            }
        }
    }
    ui.entry = null
}

/** Keypad input as the app shows amounts: "-12277,5" becomes "−12.277,5". */
fun inputDisplay(raw: String): String {
    val neg = raw.startsWith("-") || raw.startsWith("−")
    val body = raw.removePrefix("-").removePrefix("−")
    val whole = body.substringBefore(',')
    val dec = if (body.contains(',')) "," + body.substringAfter(',') else ""
    val grouped = whole.reversed().chunked(3).joinToString(".").reversed()
    return (if (neg) "−" else "") + grouped + dec
}
