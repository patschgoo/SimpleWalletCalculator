package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import app.simplewallet.core.Goal
import app.simplewallet.core.Goals
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Owed
import app.simplewallet.core.Planned
import app.simplewallet.core.Recognition
import app.simplewallet.core.Recurring
import app.simplewallet.core.RepeatUnit
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import app.simplewallet.core.Typed
import java.time.LocalDate

/** What the entry being typed probably is ([Typed]); one line on + says so, switched on (25 Dec picks 10 to 15). */
internal sealed class TypedHint(val key: String) {
    class Rec(val r: Recurring) : TypedHint("r:${r.id}")
    class Plan(val p: Planned) : TypedHint("p:${p.id}")
    class FromGoal(val g: Goal, val held: Long) : TypedHint("g:${g.id}")
    /** A deposit being paid. */
    object Deposit : TypedHint("deposit")
    /** A deposit that comes back; [left] is what is still to come. */
    class Back(val o: Owed, val left: Long, val paid: Long) : TypedHint("o:${o.id}")
}

/** The one thing a new entry with this name, amount and day most likely is, or null. Never for later days or splits. */
internal fun typedHint(vm: WalletViewModel, e: Entry, f: Form, amt: Long): TypedHint? {
    if (e !is Entry.New || f.note.isBlank() || (f.kind != TxKind.OUT && f.kind != TxKind.IN) || f.refundOf != null) return null
    if (f.noDate || f.date.isAfter(vm.today) || f.split.any { (Money.parse(it.second) ?: 0L) > 0 } || f.people.isNotEmpty() || f.parts > 1) return null
    val d = vm.data
    if (f.kind == TxKind.IN) {
        if (f.payFrom != null) return null
        if (f.foreign == null) Typed.deposit(d, f.note, amt, vm.today)?.let { return TypedHint.Back(it, vm.ledger.owedLeft(it), it.amountCents) }
        return if (f.refund) null else Typed.recurring(d, f.note, amt, f.date, true, vm.today)?.let { TypedHint.Rec(it) }
    }
    Typed.recurring(d, f.note, amt, f.date, false, vm.today)?.let { return TypedHint.Rec(it) }
    Typed.planned(d, f.note, amt)?.let { return TypedHint.Plan(it) }
    if (Ops.borrowedFor(d, f.note) != null) return null
    if (Typed.isDeposit(f.note)) return TypedHint.Deposit
    return Typed.goal(d, f.note, amt, vm.today)?.let { TypedHint.FromGoal(it, Goals.held(vm.ledger, it)) }
}

@Composable
internal fun TypedCard(vm: WalletViewModel, f: Form, h: TypedHint, amt: Long, fmt: Fmt) {
    val p = P
    val on = h.key !in f.hintOff
    val flip = { f.hintOff = if (on) f.hintOff + h.key else f.hintOff - h.key }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp)) {
        when (h) {
            is TypedHint.Rec -> {
                val next = Typed.nextOf(h.r)
                val due = tr("Due %1\$s.", dateText(h.r.nextDate, vm.today))
                ToggleRow(tr("This is your %1\$s from Recurring", h.r.name),
                    if (!on) tr("Booked as an extra one; the app still books its own")
                    else due + " " + (if (next != null) (if (h.r.income) tr("Marks it as received, next one %1\$s.", dateText(next, vm.today)) else tr("Marks it as paid, next one %1\$s.", dateText(next, vm.today)))
                        else if (h.r.income) tr("Marks it as received. It was the last one.") else tr("Marks it as paid. It was the last one.")), on, flip)
            }
            is TypedHint.Plan -> ToggleRow(tr("This is your planned “%1\$s”", h.p.name),
                if (!on) tr("Booked on its own; the plan stays open")
                else tr("Planned %1\$s.", fmt.small(h.p.amountCents)) + if (amt > 0) " " + tr("Closes the plan with %1\$s.", Money.format(amt)) else "", on, flip)
            is TypedHint.FromGoal -> {
                val rest = h.held - amt
                ToggleRow(tr("Use the money from your goal “%1\$s”", goalName(h.g)),
                    if (!on) tr("Paid from free money; the goal keeps its %1\$s", fmt.small(h.held))
                    else tr("%1\$s set aside.", fmt.small(h.held)) + when { rest > 0 -> " " + tr("%1\$s become free again.", fmt.small(rest)); rest < 0 -> " " + tr("%1\$s more come from %2\$s.", fmt.small(-rest), vm.ledger.account(f.acct)?.name ?: ""); else -> "" }, on, flip)
            }
            TypedHint.Deposit -> {
                ToggleRow(tr("I get this back"), if (on) tr("Not spending. Waits under “To get” until it's back.") else tr("Counts as spending"), on, flip)
                if (on) {
                    InputField(f.depFrom, { f.depFrom = it }, tr("Who has it? e.g. landlord (optional)"), icon = "user", bg = p.surface2)
                    var pick by remember { mutableStateOf(false) }
                    Row(Modifier.padding(top = 8.dp, bottom = 12.dp)) { Pill(tr("Back: %1\$s", f.depBack?.let { dateText(it, vm.today) } ?: tr("No date yet")), f.depBack != null, "calendar") { pick = true } }
                    if (pick) DayList(vm, tr("When do you get it back?"), f.depBack, { f.depBack = it; pick = false }, { f.depBack = null; pick = false }) { pick = false }
                }
            }
            is TypedHint.Back -> {
                ToggleRow(tr("From the deposit of %1\$s", shortDate(h.o.since, true)),
                    if (!on) tr("Booked as money in; the deposit stays open") else tr("“%1\$s”, %2\$s paid. Not income.", h.o.name, fmt.small(h.paid)), on, flip)
                val missing = h.left - amt
                if (on && amt > 0 && missing > 0) {
                    EvenText(tr("%1\$s are missing:", fmt.small(missing)), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Gap(8.dp)
                    Segmented(listOf(false to tr("Still coming"), true to tr("They kept it")), f.depKept, { f.depKept = it }, height = 40.dp, fontSize = 13.sp)
                    Gap(6.dp)
                    EvenText(if (f.depKept) tr("%1\$s count as spending, the deposit is closed.", fmt.small(missing)) else tr("Waits under “To get”."), color = p.muted, fontSize = 12.sp)
                    Gap(12.dp)
                }
            }
        }
    }
}

/** The category it already has in Recurring or in the plan: used unless another one is picked by hand. */
internal fun hintCat(h: TypedHint?): String? = when (h) { is TypedHint.Rec -> h.r.categoryId; is TypedHint.Plan -> h.p.categoryId; else -> null }

/** What Save says while the app's line is on; null = as usual. */
internal fun hintLabel(h: TypedHint, amt: Long): String? = when (h) {
    is TypedHint.Rec -> if (h.r.income) tr("Mark %1\$s as received", h.r.name) else tr("Mark %1\$s as paid", h.r.name)
    is TypedHint.Plan, is TypedHint.FromGoal -> null
    TypedHint.Deposit -> tr("Add deposit")
    is TypedHint.Back -> if (amt >= h.left) tr("Close the deposit") else null
}

/** Books [t] as what the line on + said. */
internal fun saveHint(vm: WalletViewModel, f: Form, h: TypedHint, t: Tx) {
    val today = vm.today
    val money = Money.format(t.amountCents)
    val learned = { d: app.simplewallet.core.WalletData ->
        if (f.note.isNotBlank() && (if (t.kind == TxKind.IN) f.inCatTouched else f.catTouched)) Ops.learn(d, f.note.trim(), if (t.kind == TxKind.IN) f.inCat else f.cat) else d
    }
    val cat = if (t.kind == TxKind.IN) f.inCat.takeIf { f.inCatTouched } else f.cat.takeIf { f.catTouched }
    when (h) {
        is TypedHint.Rec -> vm.update((if (h.r.income) tr("Received %1\$s", h.r.name) else tr("Paid %1\$s", h.r.name)) + (Typed.nextOf(h.r)?.let { " · " + tr("next %1\$s", dateText(it, today)) } ?: "")) { Ops.withExtras(it, learned(Typed.payRecurring(it, h.r.id, t, today, cat)), t) }
        is TypedHint.Plan -> vm.update(tr("Paid %1\$s", h.p.name) + " · " + tr("the plan is done")) { Ops.withExtras(it, learned(Typed.payPlanned(it, h.p.id, t, cat)), t) }
        is TypedHint.FromGoal -> vm.update(tr("%1\$s spent from %2\$s", money, goalName(h.g))) { Ops.withExtras(it, learned(Goals.buy(it, h.g.id, t)), t) }
        TypedHint.Deposit -> vm.update(tr("Deposit %1\$s paid · waits under Coming up", money)) { Ops.withExtras(it, Typed.payDeposit(it, t, f.depFrom, f.depBack), t) }
        is TypedHint.Back -> {
            val d = vm.data
            val cats = d.categories.filter { !it.isIncome }.map { it.id }.toSet()
            val cat = Recognition.guess(h.o.name, d.learned, cats)?.categoryId ?: "home".takeIf { it in cats } ?: "other"
            val less = h.left - t.amountCents
            val msg = if (less > 0 && f.depKept) tr("Deposit back · %1\$s kept, now spent", Money.format(less)) else if (less > 0) tr("Deposit back · %1\$s still coming", Money.format(less)) else tr("Deposit back · closed")
            vm.update(msg) { Ops.withExtras(it, Typed.depositBack(it, h.o.id, t, f.depKept, tr("%1\$s (kept)", h.o.name), cat), t) }
        }
    }
}

/** "That's still your own money" (25 Dec pick 16A): one tap turns the entry into the right kind. */
@Composable
internal fun OwnMoneyCard(vm: WalletViewModel, f: Form, own: Typed.Own) {
    val from = vm.ledger.account(f.acct)?.name ?: ""
    val to = vm.ledger.account(own.accountId)?.name ?: ""
    HintCard(tr("That's still your own money"), when (own.how) {
        Typed.OwnHow.CARD -> tr("Pay off %1\$s from %2\$s instead? The card's spending is already counted.", to, from)
        Typed.OwnHow.CASH -> tr("Take it out of %1\$s into %2\$s instead?", from, to)
        Typed.OwnHow.SAVINGS -> tr("Move it from %1\$s to %2\$s instead?", from, to)
    }, tr("No, spending"), { f.ownNo = f.note.trim() }, when (own.how) {
        Typed.OwnHow.CARD -> tr("Pay off %1\$s", to)
        Typed.OwnHow.CASH -> tr("Take out cash")
        Typed.OwnHow.SAVINGS -> tr("Move to %1\$s", to)
    }) { f.kind = TxKind.MOVE; f.to = own.accountId; f.note = "" }
}

/** "For Zalando, 12 Dec, 79,90 €?" (25 Dec pick 13A). */
@Composable
internal fun RefundFound(vm: WalletViewModel, t: Tx, amt: Long, fmt: Fmt, onOther: () -> Unit, onYes: () -> Unit) {
    val left = refundLeft(vm.ledger, t)
    HintCard(tr("For %1\$s, %2\$s, %3\$s?", sysTitle(t.title), dateText(t.date, vm.today), fmt.small(t.amountCents)), when {
        amt <= 0 -> tr("Then it lowers what you spent there.")
        amt >= left -> tr("All of it came back.")
        else -> tr("%1\$s of it came back, the rest stays spent.", fmt.small(amt))
    }, tr("Another one"), onOther, tr("Yes"), onYes)
}

@Composable
private fun HintCard(title: String, sub: String, no: String, onNo: () -> Unit, yes: String, onYes: () -> Unit) {
    val p = P
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.accSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EvenText(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        EvenText(sub, color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
        Gap(6.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(no, Modifier.weight(1f), bg = p.surface2, height = 44.dp, onClick = onNo)
            SoftButton(yes, Modifier.weight(1f), bg = p.acc, fg = p.accInk, height = 44.dp, onClick = onYes)
        }
    }
}

/** The orange line over Save: this is already there, or the amount is far from the usual one (25 Dec picks 17B, 18A). */
internal fun doubtText(vm: WalletViewModel, f: Form, amt: Long): String? {
    val d = vm.data
    val name = f.note.trim()
    Typed.twice(d, f.kind, name, amt, f.date)?.let { t ->
        if (d.recurring.any { it.id == t.sourceId }) return tr("Recurring already booked %1\$s %2\$s on %3\$s.", name, Money.format(amt), dateText(t.date, vm.today))
        return if (t.date == vm.today) tr("You already added %1\$s %2\$s today.", name, Money.format(amt)) else tr("You already added %1\$s %2\$s on %3\$s.", name, Money.format(amt), dateText(t.date, vm.today))
    }
    return Typed.usually(d, f.kind, name, amt)?.let { tr("%1\$s? Usually about %2\$s here.", Money.format(amt), Money.format(it)) }
}

/** "Netflix isn't in your recurring payments" (25 Dec pick 9A): asked once after it was saved; that entry stays as it is. */
@Composable
internal fun RecAskSheet(vm: WalletViewModel, ui: Ui) {
    val id = ui.recAsk ?: return
    if (ui.entry != null) return
    val t = vm.data.txs.firstOrNull { it.id == id }
    if (t == null) { androidx.compose.runtime.LaunchedEffect(id) { ui.recAsk = null }; return }
    val p = P
    var unit by remember(id) { mutableStateOf(RepeatUnit.MONTH) }
    var picked by remember(id) { mutableStateOf<LocalDate?>(null) }
    var days by remember(id) { mutableStateOf(false) }
    val next = picked ?: Typed.nextAfter(t, unit, vm.today)
    val close = { ui.recAsk = null }
    BottomForm(close) {
        SheetHeader(tr("%1\$s isn't in your recurring payments", t.title), onClose = close)
        Gap(8.dp)
        EvenText(tr("Add it, and the app books it by itself from the next time on. This payment stays as it is."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp)
        Gap(14.dp)
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                AskRow(tr("Amount")) { Text(t.fx?.takeIf { it.code != Money.currency.code }?.let { Money.format(it.cents, c = app.simplewallet.core.Currency.of(it.code)) } ?: Money.format(t.amountCents), style = num(16.sp, FontWeight.SemiBold, p.text)) }
                Divider()
                AskRow(tr("Next")) { Pill(dateText(next, vm.today) + " ▾", false) { days = true } }
            }
        }
        Gap(10.dp)
        Segmented(listOf(RepeatUnit.WEEK to tr("Every week"), RepeatUnit.MONTH to tr("Every month"), RepeatUnit.YEAR to tr("Every year")), unit, { unit = it; picked = null }, height = 44.dp, fontSize = 13.sp, onSheet = true)
        if (days) DayList(vm, tr("Next"), next, { x -> if (x.isAfter(t.date)) picked = x; days = false }, null) { days = false }
        FormFooter {
            ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("Not now"), Modifier.weight(1f), height = 52.dp, onClick = close)
                SoftButton(tr("Add it"), Modifier.weight(1f), bg = p.acc, fg = p.accInk, height = 52.dp) {
                    vm.update(tr("%1\$s added to Recurring · next %2\$s", t.title, dateText(next, vm.today))) { Typed.toRecurring(it, t, unit, picked, REC_COLORS[2], vm.today) }
                    close()
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButtonSmall(tr("Never ask for %1\$s", t.title), p.muted) { vm.update(tr("I won't ask for %1\$s again", t.title)) { Typed.neverAsk(it, t.title) }; close() }
            }
        }
    }
}

@Composable
private fun AskRow(label: String, value: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    EvenText(label, color = P.muted, fontSize = 15.sp, modifier = Modifier.weight(1f))
    value()
}

/** On top of the Recurring page (25 Dec pick 9B): the same name for about the same amount, three months in a row. */
@Composable
internal fun LooksRecurringCard(vm: WalletViewModel, fmt: Fmt) {
    val d = vm.data
    val found = remember(d, vm.today) { Typed.looksRecurring(d, vm.today) }
    if (found.isEmpty()) return
    val p = P
    var all by remember { mutableStateOf(false) }
    Card {
        EvenText(tr("Looks recurring"), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        (if (all) found else found.take(3)).forEach { x ->
            Gap(12.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val c = vm.ledger.category(x.last.categoryId)
                val col = p.cat(c?.color ?: 0xFF64748B)
                Chip(c?.let { catIcon(it) } ?: "repeat", col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 38.dp, 19.dp, 12.dp)
                Column(Modifier.weight(1f)) {
                    Text(x.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    EvenText(tr("3 months, about day %1\$s", x.day), color = p.muted, fontSize = 13.sp)
                }
                Text((if (x.income) "+" else "−") + fmt.small(x.cents), style = num(15.sp, FontWeight.SemiBold, if (x.income) p.moneyIn else p.text), maxLines = 1, softWrap = false)
            }
            Gap(8.dp)
            ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("No"), Modifier.weight(1f), height = 40.dp) { vm.update(tr("I won't ask for %1\$s again", x.name)) { Typed.neverAsk(it, x.name) } }
                SoftButton(tr("Add"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc, height = 40.dp) {
                    val next = Typed.nextAfter(x.last, RepeatUnit.MONTH, vm.today)
                    vm.update(tr("%1\$s added to Recurring · next %2\$s", x.name, dateText(next, vm.today))) { Typed.toRecurring(it, x.last, RepeatUnit.MONTH, null, if (x.income) REC_COLORS[5] else REC_COLORS[2], vm.today) }
                }
            }
        }
        if (!all && found.size > 3) { Gap(6.dp); TextButtonSmall(tr("%1\$s more", found.size - 3)) { all = true } }
    }
}
