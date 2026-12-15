package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.BankNotifs
import app.simplewallet.WalletViewModel
import app.simplewallet.core.BankNotif
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Payments from your bank app's notifications waiting on Home with Skip / Add (pick 11A). */
@Composable
fun BankNotifCard(vm: WalletViewModel, fmt: Fmt) {
    val ctx = LocalContext.current
    val d = vm.data
    if (!d.settings.bankNotifs) return
    var list by remember { mutableStateOf<List<BankNotif.Pending>>(emptyList()) }
    // The listener writes the file in the background: look again every few seconds while Home is open.
    LaunchedEffect(Unit) {
        while (true) {
            list = withContext(Dispatchers.IO) { BankNotifs.load(ctx) }
            delay(4000)
        }
    }
    // Ones you already typed yourself drop out without asking.
    val shown = list.filter { !BankNotif.alreadyIn(d, it) }
    if (shown.isEmpty()) return
    val p = P
    val open = d.accounts.filter { !it.archived && it.kind != app.simplewallet.core.AccountKind.DEPOT }
    if (open.isEmpty()) return
    // Each bank app remembers its account (audit 4 pick 11A): the first Add from an app asks which one it is.
    var pickFor by remember { mutableStateOf<BankNotif.Pending?>(null) }
    var picks by remember { mutableStateOf(0) }
    var pickAdds by remember { mutableStateOf(false) }
    fun acctOf(app: String) = picks.let { BankNotifs.accountFor(ctx, app)?.let { id -> open.firstOrNull { it.id == id } } }
    fun addIt(it: BankNotif.Pending, accountId: String) {
        BankNotifs.remove(ctx, it.key); list = list.filter { x -> x.key != it.key }
        vm.update(tr("Added %1\$s", it.name)) { data -> BankNotif.add(data, it, accountId) }
    }
    // The gap above sits here, so Home has no empty band when nothing waits (audit 4 PROD-207).
    Box(Modifier.padding(top = 16.dp)) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip("bank", p.accSoft, p.acc, 32.dp, 16.dp, 10.dp)
            EvenText(tr("From your bank app · %1\$s new", shown.size), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        }
        shown.sortedByDescending { it.date }.take(5).forEachIndexed { i, it ->
            if (i > 0) Divider()
            val acct = acctOf(it.app)
            val tx = BankNotif.toTx(d, it, acct?.id ?: open.first().id)
            val cat = vm.ledger.category(tx.categoryId)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (cat != null) Chip(catIcon(cat), p.cat(cat.color).copy(alpha = if (p.dark) 0.18f else 0.12f), p.cat(cat.color), 32.dp, 16.dp, 10.dp)
                else Chip("arrowIn", p.posSoft, p.pos, 32.dp, 16.dp, 10.dp)
                Column(Modifier.weight(1f)) {
                    Text(it.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(it.app, dayLabel(it.date, vm.today), cat?.name ?: if (!it.out) tr("Other money in") else null).joinToString(" · "), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tr("into %1\$s ▾", acct?.name ?: tr("which account?")), color = p.acc, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.tap { pickAdds = false; pickFor = it })
                }
                Text((if (it.out) "−" else "+") + fmt.small(Math.abs(it.cents)), style = num(15.sp, FontWeight.SemiBold, if (it.out) p.moneyOut else p.moneyIn))
            }
            ButtonRow(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("Skip"), Modifier.weight(1f), height = 40.dp) {
                    BankNotifs.remove(ctx, it.key); list = list.filter { x -> x.key != it.key }
                }
                SoftButton(tr("Add"), Modifier.weight(1f), bg = p.acc, fg = p.accInk, height = 40.dp) {
                    if (acct == null) { pickAdds = true; pickFor = it } else addIt(it, acct.id)
                }
            }
        }
        if (shown.size > 5) EvenText(tr("and %1\$s more", shown.size - 5), color = p.muted, fontSize = 12.sp)
    }
    }
    pickFor?.let { pn ->
        BottomPanel(tr("Which account is %1\$s?", pn.app), onClose = { pickFor = null }) {
            EvenText(tr("Payments from %1\$s go there from now on. You can change it on any of them.", pn.app), color = p.muted, fontSize = 13.sp)
            AccountPills(tr("Into"), open.map { it.id to it.name }, acctOf(pn.app)?.id) { id ->
                BankNotifs.setAccountFor(ctx, pn.app, id); picks++
                pickFor = null
                if (pickAdds) addIt(pn, id)
            }
        }
    }
}
