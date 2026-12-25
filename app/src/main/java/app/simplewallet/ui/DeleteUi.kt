package app.simplewallet.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Linked
import app.simplewallet.core.Money
import app.simplewallet.core.Stocks
import app.simplewallet.core.Trash
import app.simplewallet.core.Trashed
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import app.simplewallet.core.WalletData

/** Deletes something that can be brought back for 30 days (25 Dec pick 109 B). */
internal fun WalletViewModel.delete(message: String, change: (WalletData) -> WalletData) = update(message) { Trash.keep(it, change(it), today) }

/**
 * Asks before [t] is deleted, and says what belongs to it: the rest of a split receipt, what friends still owe for it,
 * a refund (25 Dec pick 110 A). Then everything goes, or only this one.
 */
internal fun askDelete(vm: WalletViewModel, t: Tx, onDone: () -> Unit = {}) {
    val d = vm.data
    if (t.ro) { vm.showToast(tr("Only %1\$s can change this entry", partnerName(vm))); return }
    if (Stocks.blocksDelete(d, t)) { vm.showToast(tr("These shares were sold since. Delete the sale first.")); return }
    val name = sysTitle(t.title).ifBlank { d.categories.firstOrNull { it.id == t.categoryId }?.name ?: tr("Entry") }
    val x = Linked.of(d, t)
    fun go(all: Boolean) {
        vm.delete(if (t.bills?.paid?.isNotEmpty() == true) tr("Deleted · its bills are back in your count") else deletedText(t)) { Linked.delete(it, t.id, all) }
        onDone()
    }
    if (!x.any) {
        // Goes along by itself: say so.
        val also = when {
            t.kind == TxKind.LEND && t.sourceId != null -> if (d.txs.any { it.sourceId == t.sourceId && it.kind == TxKind.REPAY }) tr("What was paid back goes too.") else null
            t.kind == TxKind.IN && d.txs.any { it.sourceId == "in:${t.id}" } -> tr("Its part in your savings goes back too.")
            else -> null
        }
        vm.ask(tr("Delete this entry?"), listOfNotNull("$name, ${Money.format(t.amountCents)}", also).joinToString(". "), tr("Delete")) { go(true) }
        return
    }
    val whole = t.amountCents + x.parts.sumOf { it.amountCents }
    val says = listOfNotNull(
        if (x.parts.isNotEmpty()) tr("%1\$s, %2\$s. It's part of a %3\$s receipt you split.", name, Money.format(t.amountCents), Money.format(whole)) else "$name, ${Money.format(t.amountCents)}.",
        x.owes.takeIf { it.isNotEmpty() }?.joinToString(" ") { o -> tr("%1\$s still owes you %2\$s for it.", o.name, Money.format(vm.ledger.owedLeft(o))) },
        x.back.takeIf { it.isNotEmpty() }?.let { b -> tr("%1\$s came back for it.", Money.format(b.sumOf { it.amountCents })) }
    ).joinToString(" ")
    vm.confirm = WalletViewModel.Confirm(tr("Delete this entry?"), says,
        if (x.parts.isNotEmpty() && x.owes.isEmpty() && x.back.isEmpty()) tr("Delete the whole %1\$s", Money.format(whole)) else tr("Delete everything"), { go(true) },
        danger = true, more = (if (x.parts.isNotEmpty()) tr("Only these %1\$s", Money.format(t.amountCents)) else tr("Only this entry")) to { go(false) })
}

/** What a deleted thing was, for the list: name, amount with its sign. */
private fun trashText(d: WalletData, x: Trashed): Pair<String, String> {
    val t = x.txs.firstOrNull { it.kind != TxKind.SAVE } ?: x.txs.firstOrNull()
    if (t != null) {
        val more = x.txs.size - 1
        val name = sysTitle(t.title).ifBlank { d.categories.firstOrNull { it.id == t.categoryId }?.name ?: tr("Entry") }
        val sum = x.txs.filter { it.kind == t.kind }.sumOf { it.amountCents }
        val sign = when (t.kind) { TxKind.OUT, TxKind.BILL, TxKind.LEND -> "−"; TxKind.IN, TxKind.REPAY -> "+"; else -> "" }
        return (if (more > 0) tr("%1\$s and %2\$s more", name, more) else name) to sign + Money.format(kotlin.math.abs(sum))
    }
    x.recurring.firstOrNull()?.let { return it.name to (if (it.income) "+" else "−") + Money.format(it.amountCents, c = app.simplewallet.core.Currency.of(it.currency ?: d.settings.currency)) }
    x.planned.firstOrNull()?.let { return it.name to "−" + Money.format(it.amountCents) }
    x.owed.firstOrNull()?.let { return it.name to "+" + Money.format(it.amountCents) }
    return tr("Entry") to ""
}

/** Settings › Backup & about › Recently deleted (25 Dec pick 109 B). */
@Composable
fun TrashScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val list = Trash.prune(d, vm.today).trash.sortedByDescending { it.on }
    SettingsPage(tr("Recently deleted"), ui) {
        EvenText(tr("Kept for 30 days. Not counted anywhere."), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (list.isEmpty()) Card { EvenText(tr("Nothing was deleted lately."), color = p.muted, fontSize = 14.sp) }
        else Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp)) {
                list.forEachIndexed { i, x ->
                    if (i > 0) Divider()
                    val (name, amount) = trashText(d, x)
                    val stuck = Trash.blocked(d, x)
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            EvenText(if (stuck) tr("Can't come back: its account or shares are gone") else if (x.on == vm.today) tr("Deleted today") else tr("Deleted on %1\$s", dateText(x.on, vm.today)), color = p.muted, fontSize = 12.sp)
                        }
                        Text(maskAmounts(amount, fmt.hidden), style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp))
                        if (!stuck) TextButtonSmall(tr("Bring back")) { vm.update(tr("%1\$s is back", name)) { Trash.restore(it, x) } }
                    }
                }
            }
        }
    }
}
