package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import app.simplewallet.core.Category
import app.simplewallet.core.Fx
import app.simplewallet.core.Later
import app.simplewallet.core.Money
import app.simplewallet.core.MoneyIn
import app.simplewallet.core.Ops
import app.simplewallet.core.Owed
import app.simplewallet.core.Stocks
import app.simplewallet.core.Trade
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind

/**
 * What a later day means for the entry in the form (25 Dec picks 7A, 8A).
 * [can]: this kind can wait for later at all. [later]: its day hasn't come (or there is none yet).
 * [canAuto]: it may book itself on its day. [asks]: it waits under Coming up until you say it's done.
 */
internal class LaterPlan(val can: Boolean, val later: Boolean, val canAuto: Boolean, val asks: Boolean)

private val LATER_KINDS = listOf(TxKind.OUT, TxKind.IN, TxKind.MOVE, TxKind.LEND)

internal fun laterPlan(vm: WalletViewModel, e: Entry, f: Form, editTx: Tx?): LaterPlan {
    val d = vm.data
    val open = e is Entry.New || e is Entry.Later || e is Entry.Edit
    // A saved entry that belongs to something (a recurring payment, a split, money already paid back) keeps its own ways.
    val free = editTx == null || (editTx.group == null && (editTx.sourceId == null ||
        (editTx.kind == TxKind.LEND && d.owed.firstOrNull { it.id == editTx.sourceId }?.let { !it.done && vm.ledger.owedPaid(it) == 0L } == true)))
    val can = open && f.kind in LATER_KINDS && !(f.kind == TxKind.LEND && f.borrow) && free
    // An overdue planned payment keeps waiting until its day is changed.
    val waits = e is Entry.Later && !f.dayTouched
    val later = can && (f.noDate || f.date.isAfter(vm.today) || waits)
    val part = e is Entry.Later && d.planned.firstOrNull { it.id == e.id }?.let { it.totalCents > 0 } == true
    val canAuto = later && !f.noDate && f.date.isAfter(vm.today) && !part
    val auto = f.auto ?: when {
        e is Entry.Later -> false
        editTx != null && editTx.date.isAfter(vm.today) -> true
        else -> d.settings.laterAuto
    }
    return LaterPlan(can, later, canAuto, later && !(canAuto && auto))
}

/** "On 28 Dec": ask me, or book it by itself; what happens then, and whether it counts in the budget. */
@Composable
internal fun LaterCard(vm: WalletViewModel, e: Entry, f: Form, plan: LaterPlan) {
    val p = P
    val day = dateText(f.date, vm.today)
    val acct = vm.data.accounts.firstOrNull { it.id == f.acct }?.name ?: ""
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val overdue = !f.noDate && f.date.isBefore(vm.today)
        EvenText(if (f.noDate) tr("No day yet") else if (overdue) tr("Was planned for %1\$s", day) else tr("On %1\$s", day), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (plan.canAuto) Segmented(listOf(true to tr("Ask me"), false to tr("Book it by itself")), plan.asks, { f.auto = !it }, height = 40.dp, fontSize = 13.sp)
        EvenText(
            if (!plan.asks) (if (f.kind == TxKind.IN) tr("Lands in %1\$s by itself that day.", acct) else tr("Comes off %1\$s by itself that day.", acct))
            else when (f.kind) {
                TxKind.IN -> tr("Waits under Coming up until you tap Received. Your balance stays as it is.")
                else -> tr("Waits under Coming up until you tap Paid. Your balance stays as it is.")
            },
            color = p.muted, fontSize = 13.sp, lineHeight = 17.sp
        )
        if (f.kind == TxKind.OUT && plan.asks) ToggleRow(tr("Counts in the budget"), if (f.noBudget) tr("A bill: only taken off the account") else tr("As spending, once it's paid"), !f.noBudget, { f.noBudget = !f.noBudget })
        // Held back: off what is left until it's paid (30 Dec pick 1B).
        val l = vm.ledger
        if (plan.asks && f.kind != TxKind.IN && l.leaves(f.kind, f.acct, f.to)) {
            val on = f.hold ?: l.holdDefault((e as? Entry.Later)?.id, if (f.noDate) null else f.date)
            val month = l.period.monthOf(f.date)
            ToggleRow(tr("Hold the money back"), when {
                !on -> if (f.noDate) tr("Counts once it has a date or is paid") else tr("Counts once it's paid")
                !f.noDate && month > l.curMonth -> tr("Taken off your free money from %1\$s on", monthName(month))
                else -> tr("Taken off your free money until it's paid")
            }, on, { f.hold = !on })
        }
    }
}

/** Who pays you back with the money typed on Received: the one picked, else the one the name says. */
internal fun payer(vm: WalletViewModel, f: Form): Owed? =
    f.payFrom?.let { id -> vm.data.owed.firstOrNull { it.id == id && !it.done } } ?: Ops.owedFor(vm.data, f.note, vm.today)

/** Everything open with the person of [o], when it is more than this one thing (25 Dec pick 42A). */
internal fun payerAll(vm: WalletViewModel, o: Owed): app.simplewallet.core.People.Person? =
    if (!o.lent || o.deposit) null else app.simplewallet.core.People.of(vm.ledger, o.name)?.takeIf { it.owes.size > 1 }

/** Saves an entry that waits for its day ([done] false), or books a planned one from the form as done on the day in it. */
internal fun saveLater(vm: WalletViewModel, e: Entry, f: Form, editTx: Tx?, amt: Long, title: String, fx: Fx?, done: Boolean) {
    val today = vm.today
    val d = vm.data
    val bill = f.kind == TxKind.OUT && f.noBudget
    val t = Tx(
        0, if (bill) TxKind.BILL else f.kind, amt, title, f.acct, if (f.noDate) today else f.date,
        categoryId = when (f.kind) { TxKind.OUT -> if (bill) null else f.cat; TxKind.IN -> f.inCat; else -> null },
        toAccountId = if (f.kind == TxKind.MOVE) f.to else null, fx = fx,
        trade = f.stock?.takeIf { f.kind == TxKind.IN && f.inCat == Stocks.DIVIDEND_CAT && Stocks.stock(d, f.acct, it) != null }?.let { Trade(it) },
        memo = f.memo.trim(), tags = f.tags, photo = f.photo, care = f.care(), refundOf = f.refundOf?.takeIf { f.kind == TxKind.IN && f.refund }
    )
    val name = when (f.kind) {
        TxKind.MOVE -> title.ifBlank { tr("Move to %1\$s", d.accounts.firstOrNull { it.id == f.to }?.name ?: "") }
        TxKind.LEND -> tr("Lend to %1\$s", title)
        TxKind.IN -> title.ifBlank { tr("Money coming in") }
        else -> title.ifBlank { d.categories.firstOrNull { it.id == f.cat && !bill }?.name ?: tr("Payment") }
    }
    val day = if (f.noDate) null else f.date
    val hold = f.hold?.takeIf { it != vm.ledger.holdDefault((e as? Entry.Later)?.id, day) }
    val split = if (f.kind == TxKind.OUT && !bill && f.foreign == null) f.split.mapNotNull { (c, a) -> Money.parse(a)?.takeIf { it > 0 }?.let { c to it } } else emptyList()
    val msg = when {
        done && f.kind == TxKind.IN -> tr("Received %1\$s", name)
        done -> tr("Paid %1\$s", name)
        e is Entry.Later -> trAs("toast.saved", "Saved")
        else -> tr("Added to Coming up · %1\$s", name) + (day?.let { " · ${dateText(it, today)}" } ?: "")
    }
    vm.update(msg) { d0 ->
        var d1 = when {
            e is Entry.Later && done -> Later.done(d0, e.id, t, name, split, today, f.date)
            e is Entry.Later -> Later.change(d0, e.id, t, name, day, split, today, hold)
            else -> Later.ask(if (editTx != null) Ops.deleteTx(d0, editTx.id) else d0, t, name, day, split, today, hold)
        }
        if (title.isNotBlank() && f.kind == TxKind.OUT && f.catTouched && !bill) d1 = Ops.learn(d1, title, f.cat)
        if (title.isNotBlank() && f.kind == TxKind.IN && f.inCatTouched) d1 = Ops.learn(d1, title, f.inCat)
        d1
    }
}

/**
 * Received from a name the app doesn't know yet (25 Dec pick 3B): four plain choices. The answer is remembered for the
 * name when it's saved, so it isn't asked again.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewNameCard(vm: WalletViewModel, f: Form, cats: List<Category>, onPurchase: () -> Unit, onMore: () -> Unit) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    var who by remember { mutableStateOf(false) }
    fun pick(id: String) { f.setInCat(d, id); f.inCatTouched = true; f.guess = null }
    val name = f.note.trim()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(tr("“%1\$s” is new. What is it?", name), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 8.dp))
        @Composable fun choice(icon: String, text: String, onClick: () -> Unit) = Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LineIcon(icon, p.acc, 20.dp)
            Text(text, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            LineIcon("chevron", p.muted, 16.dp)
        }
        choice("cash", tr("Pay or income")) { pick(MoneyIn.SALARY) }
        choice("undo", tr("Back from a purchase"), onPurchase)
        val open = l.openOwed.filter { l.owedLeft(it) > 0 }
        choice("user", tr("Someone pays me back")) {
            // Nobody owes you anything in the app: money from a person, not income.
            if (open.isEmpty()) pick(cats.firstOrNull { it.id == MoneyIn.FAMILY }?.id ?: "in_gift") else who = !who
        }
        if (who && open.isNotEmpty()) FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // One pill per person; their items are paid together.
            open.distinctBy { if (it.lent && !it.deposit) it.name.trim().lowercase() else it.id }.take(8).forEach { o -> Pill("${o.name} · ${Money.format(payerAll(vm, o)?.theirCents ?: l.owedLeft(o))}", false, "user") { f.payFrom = o.id; f.payback = true } }
            Pill(tr("Someone else"), false) { pick(cats.firstOrNull { it.id == MoneyIn.FAMILY }?.id ?: "in_gift") }
        }
        choice("gift", tr("Gift or something else")) { cats.firstOrNull { it.id == "in_gift" }?.let { pick(it.id) }; onMore() }
    }
}
