package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.BillsMark
import app.simplewallet.core.Cash
import app.simplewallet.core.CashBills
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind

/*
 * Bills and coins on every cash entry (12 Dec picks 1-7): after Add, a short "Which bills?" step with the app's
 * guess filled in; Skip leaves the entry "without bills" (shown in Bargeld and on Home); cash that was never
 * counted offers Count my cash first.
 */

/** The bills of one cash entry as small chips: "−20 €", "+50 ct" (paid with / change for money going out). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BillChips(b: CashBills, a: Account, dir: Int, modifier: Modifier = Modifier) {
    val cc = Cash.currencyOf(a)
    val out = dir < 0
    val list = b.paid.entries.sortedByDescending { it.key }.map { Triple(it.key, it.value, if (out) "−" else "+") } +
        b.change.entries.sortedByDescending { it.key }.map { Triple(it.key, it.value, if (out) "+" else "−") }
    if (list.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        list.forEach { (v, k, sign) ->
            val col = P.cat(PIECE_COLORS[v] ?: 0xFF64748BL)
            Box(Modifier.clip(if (v >= 500) RoundedCornerShape(6.dp) else CircleShape).background(col.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                Text(sign + (if (k > 1) "$k × " else "") + pieceLabel(v, cc), color = col, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** What the step asks, from the entry's kind and which way the money goes. */
internal fun billsQuestion(kind: TxKind, dir: Int): String = when {
    dir > 0 && kind == TxKind.MOVE -> tr("Which bills did you take out?")
    dir > 0 -> tr("Which bills did you get?")
    kind == TxKind.MOVE -> tr("Which bills did you pay in?")
    kind == TxKind.LEND -> tr("Which bills did you lend?")
    else -> tr("What did you pay with?")
}

/**
 * The "Which bills?" step for [amount] (in [a]'s own currency) going [dir] (+1 in, -1 out). [initial]: bills already
 * picked (an edit) — else the app's guess. [onDone] gets the bills you confirmed; [onSkip] (null = no Skip) saves
 * without them; [onCount] opens Count my cash (only offered while the cash was never counted).
 */
@Composable
internal fun CashBillsDialog(
    a: Account, amount: Long, dir: Int, kind: TxKind, sub: String, button: String, initial: CashBills?,
    onDone: (CashBills) -> Unit, onSkip: (() -> Unit)?, onCount: (() -> Unit)?, onClose: () -> Unit
) {
    val p = P
    val cc = Cash.currencyOf(a)
    fun cf(x: Long) = Money.format(x, c = cc)
    BottomForm(onClose) {
        SheetHeader(if (!a.cashCounted) tr("Count your cash once first") else billsQuestion(kind, dir), sub = sub, onClose = onClose)
        Gap(12.dp)
        if (!a.cashCounted) {
            EvenText(tr("%1\$s was never counted, so the app doesn't know which bills you have yet. Count it once and every cash entry keeps your bills right.", a.name), color = p.muted, fontSize = 14.sp)
            Gap(16.dp)
            if (onCount != null) BigButton(tr("Count my cash now"), sub = tr("Your entry is added first")) { onCount() }
            if (onSkip != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextButtonSmall(tr("Skip, add without bills")) { onSkip() } }
            return@BottomForm
        }
        val start = remember(a.id, amount, dir) {
            initial?.takeIf { it.paid.isNotEmpty() && Cash.total(it.paid) - Cash.total(it.change) == amount } ?: Cash.guess(a, amount, dir) ?: CashBills()
        }
        var paid by remember(a.id, amount, dir) { mutableStateOf(start.paid) }
        var change by remember(a.id, amount, dir) { mutableStateOf(start.change) }
        // The change is guessed from what you paid with until you change it yourself.
        var changeEdited by remember(a.id, amount, dir) { mutableStateOf(initial != null && initial.change.isNotEmpty()) }
        var showChange by remember(a.id, amount, dir) { mutableStateOf(false) }
        var coins by remember(a.id, amount, dir) { mutableStateOf(dir > 0 && start.paid.keys.any { it in cc.coins }) }
        val have = if (a.savings == app.simplewallet.core.SavingsMode.WHOLE) a.cashSaved else a.cashSpend
        fun autoChange(ps: Map<Int, Int>) {
            if (dir > 0 || changeEdited) return
            val over = Cash.total(ps) - amount
            change = if (over > 0) Cash.pick(a, null, over) ?: emptyMap() else emptyMap()
        }
        // Money going out: only what is in To spend. Coming in: any bill (coins on request).
        val list = if (dir < 0) (cc.bills + cc.coins).filter { (have[it] ?: 0) > 0 }.sortedDescending()
            else (cc.bills + if (coins) cc.coins else emptyList()).sortedDescending()
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                if (list.isEmpty()) EvenText(tr("Nothing in To spend. Count your cash first."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                list.forEach { v ->
                    val k = paid[v] ?: 0
                    val most = if (dir < 0) have[v] ?: 0 else 9_999
                    fun set(x: Int) { paid = Cash.clean(paid + (v to x.coerceIn(0, most))); autoChange(paid) }
                    PieceRow(v, if (dir < 0) tr("of %1\$s", most) else "", k, { set(k - 1) }, { set(k + 1) }, cc, onSet = { set(it) })
                }
            }
        }
        if (dir > 0 && !coins) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { TextButtonSmall(tr("+ Coins")) { coins = true } }
        // Change back (money going out): guessed in the fewest coins, Change edits it.
        if (dir < 0 && (change.isNotEmpty() || showChange)) {
            Gap(8.dp)
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Change back %1\$s", cf(Cash.total(change))), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            if (!showChange) BillChips(CashBills(paid = change), a, 1, Modifier.padding(top = 4.dp))
                        }
                        if (!showChange) TextButtonSmall(tr("Change")) { showChange = true }
                    }
                    if (showChange) (cc.bills + cc.coins).filter { it <= kotlin.math.max(Cash.total(paid) - amount, change.keys.maxOrNull()?.toLong() ?: 0L) || (change[it] ?: 0) > 0 }.sortedDescending().forEach { v ->
                        val k = change[v] ?: 0
                        fun set(x: Int) { change = Cash.clean(change + (v to x.coerceIn(0, 9_999))); changeEdited = true }
                        PieceRow(v, "", k, { set(k - 1) }, { set(k + 1) }, cc)
                    }
                }
            }
        }
        Gap(10.dp)
        val net = Cash.total(paid) - Cash.total(change)
        val ok = net == amount && paid.isNotEmpty()
        val msg = when {
            ok && change.isNotEmpty() -> tr("Paid %1\$s · %2\$s back · comes to %3\$s", cf(Cash.total(paid)), cf(Cash.total(change)), cf(amount))
            ok -> tr("%1\$s · matches the amount", cf(amount))
            net < amount -> tr("%1\$s of %2\$s · %3\$s still to pick", cf(net), cf(amount), cf(amount - net))
            else -> tr("%1\$s too much · take some off or fix the change", cf(net - amount))
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (ok) p.posSoft else p.warnSoft).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineIcon(if (ok) "check" else "adjust", if (ok) p.pos else p.warn, 18.dp)
            Text(msg, color = if (ok) p.pos else p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
        }
        Gap(8.dp)
        if (onSkip != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextButtonSmall(tr("Skip, I'll count later")) { onSkip() } }
        BigButton(button, ok, sub = tr("Your count stays right")) { if (ok) onDone(CashBills(Cash.clean(paid), Cash.clean(change), BillsMark.OK)) }
    }
}

/** Pick (or check) the bills of an entry that is already saved: from Bargeld, Home or the entry itself. */
@Composable
internal fun TxBillsDialog(vm: WalletViewModel, txId: Long, onClose: () -> Unit) {
    val d = vm.data
    val t = d.txs.firstOrNull { it.id == txId } ?: run { onClose(); return }
    val (a, dir) = Cash.sideOf(d, t) ?: run { onClose(); return }
    val amount = Cash.nativeAmount(d, t, a)
    val cc = Cash.currencyOf(a)
    CashBillsDialog(a, amount, dir, t.kind, entryLabel(t, a), tr("Save bills"), t.bills,
        onDone = { b -> vm.update(tr("Bills saved · your count stays right")) { Ops.setBills(it, t.id, b) }; onClose() },
        onSkip = null, onCount = null, onClose = onClose)
}

/** "Haircut · −25 €": an entry as one short line. */
internal fun entryLabel(t: Tx, a: Account): String {
    val dir = if (t.kind == TxKind.IN || t.kind == TxKind.REPAY || (t.kind == TxKind.MOVE && t.toAccountId == a.id)) 1 else -1
    val name = sysTitle(t.title).ifBlank { tr("Cash") }
    return name + " · " + (if (dir > 0) "+" else "−") + Money.format(kotlin.math.abs(t.fx?.takeIf { it.code == a.currency }?.cents ?: t.amountCents), c = Cash.currencyOf(a))
}

/** One entry that still needs its bills: guessed ones get Looks right / Change, missing ones Pick. */
@Composable
internal fun UnsureRow(vm: WalletViewModel, t: Tx, onPick: (Long) -> Unit) {
    val p = P
    val d = vm.data
    val (a, dir) = Cash.sideOf(d, t) ?: return
    val b = t.bills ?: return
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entryLabel(t, a), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(if (b.mark == BillsMark.GUESS) tr("%1\$s · bills guessed", dateText(t.date, vm.today)) else tr("%1\$s · no bills yet", dateText(t.date, vm.today)), color = p.muted, fontSize = 12.sp)
            }
            if (b.mark != BillsMark.GUESS) TextButtonSmall(tr("Pick")) { onPick(t.id) }
        }
        if (b.mark == BillsMark.GUESS) {
            BillChips(b, a, dir, Modifier.padding(top = 4.dp))
            Gap(8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogChoice(tr("Looks right"), Modifier.weight(1f), p.accSoft, p.acc) { vm.update(tr("Bills checked")) { Ops.setBills(it, t.id, b.copy(mark = BillsMark.OK)) } }
                DialogChoice(tr("Change"), Modifier.weight(1f), p.surface2, p.text) { onPick(t.id) }
            }
        }
    }
}

/** "1 entry without bills", or "Bills match your cash". */
internal fun unsureTitle(n: Int): String = if (n == 1) tr("1 cash entry needs its bills") else tr("%1\$s cash entries need their bills", n)

@Composable
internal fun BillsDialogHost(vm: WalletViewModel, txId: Long?, onClose: () -> Unit) {
    if (txId != null) TxBillsDialog(vm, txId, onClose)
}
