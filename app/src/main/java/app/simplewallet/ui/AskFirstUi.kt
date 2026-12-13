package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import app.simplewallet.core.AskFirst
import app.simplewallet.core.Money

/**
 * "Did Lohn arrive?" on Home: one card for each recurring payment with "Ask me first" that is due and not
 * booked yet (at most 3, then "N more"). Yes books it, Different amount asks for the amount first, Not yet
 * asks again tomorrow.
 */
@Composable
fun AskFirstCards(vm: WalletViewModel, fmt: Fmt) {
    val list = AskFirst.toAsk(vm.data, vm.today)
    if (list.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (if (all) list else list.take(3)).forEach { w -> AskCard(vm, w, fmt) { other = w.id } }
        if (!all && list.size > 3) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButtonSmall(tr("%1\$s more waiting", list.size - 3)) { all = true }
        }
    }
    val w = other?.let { id -> list.firstOrNull { it.id == id } }
    if (w != null) OtherAmountDialog(vm, w, fmt) { other = null }
}

@Composable
private fun AskCard(vm: WalletViewModel, w: AskFirst.Waiting, fmt: Fmt, onOther: () -> Unit) {
    val p = P
    val d = vm.data
    val r = w.rec
    val acct = vm.ledger.account(r.accountId)?.name ?: ""
    val cat = recCategory(d, r)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (r.income) p.posSoft else p.surface2), contentAlignment = Alignment.Center) {
                if (cat != null) LineIcon(catIcon(cat), if (r.income) p.pos else p.text, 20.dp)
                else Text(r.name.take(1).uppercase(), color = if (r.income) p.pos else p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                EvenText(if (r.income) tr("Did %1\$s arrive?", r.name) else tr("Was %1\$s paid?", r.name), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                val due = if (w.date == vm.today) tr("Expected today") else tr("Expected %1\$s", dateText(w.date, vm.today))
                EvenText(due + " · " + (if (r.income) tr("into %1\$s", acct) else tr("from %1\$s", acct)), color = p.muted, fontSize = 13.sp)
            }
        }
        Gap(12.dp)
        BigButton(tr("Yes, %1\$s", recAmount(r, fmt)), bg = p.pos, fg = inkOn(p.pos)) {
            vm.update(tr("%1\$s booked", r.name)) { AskFirst.confirm(it, r.id, vm.today) }
        }
        Gap(8.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Different amount"), Modifier.weight(1f), onClick = onOther)
            SoftButton(tr("Not yet"), Modifier.weight(1f)) {
                vm.update(tr("I'll ask again tomorrow")) { AskFirst.notYet(it, r.id, vm.today) }
            }
        }
    }
}

/** "Different amount": the usual amount, ready to change; booking uses it only this time. */
@Composable
private fun OtherAmountDialog(vm: WalletViewModel, w: AskFirst.Waiting, fmt: Fmt, onClose: () -> Unit) {
    val p = P
    val r = w.rec
    val cur = r.currency?.takeIf { it != Money.currency.code }
    var text by remember(r.id) { mutableStateOf(Money.toInput(r.amountCents)) }
    val cents = Money.parse(text)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(if (r.income) tr("How much did %1\$s bring?", r.name) else tr("How much was %1\$s?", r.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    tr("Amount in %1\$s", cur?.let { app.simplewallet.core.Currency.of(it).symbol } ?: Money.currency.symbol), icon = "cash", numeric = true, bg = p.surface2)
                EvenText(tr("Only for this time. Next time it's %1\$s again.", recAmount(r, fmt)), color = p.muted, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButtonSmall(tr("Book it"), if (cents != null && cents > 0) p.acc else p.muted) {
                val c = cents
                if (c != null && c > 0) {
                    vm.update(tr("%1\$s booked", r.name)) { AskFirst.confirm(it, r.id, vm.today, c) }
                    onClose()
                }
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted, onClose) },
        containerColor = p.surface
    )
}
