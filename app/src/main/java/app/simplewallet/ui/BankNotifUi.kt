package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    val shown = remember(d, list) { BankNotif.waiting(d, list) }
    if (shown.isEmpty()) return
    val p = P
    val open = d.accounts.filter { !it.archived && it.kind != app.simplewallet.core.AccountKind.DEPOT }
    if (open.isEmpty()) return
    // Each bank app remembers its account (audit 4 pick 11A): the first Add from an app asks which one it is.
    var pickFor by remember { mutableStateOf<BankNotif.Pending?>(null) }
    var picks by remember { mutableStateOf(0) }
    var pickAdds by remember { mutableStateOf(false) }
    fun acctOf(app: String) = picks.let { BankNotifs.accountFor(ctx, app)?.let { id -> open.firstOrNull { it.id == id } } }
    // A payment in a currency without a rate asks for it first, so 20 $ are never booked as 20 €.
    var rateFor by remember { mutableStateOf<Pair<BankNotif.Pending, String>?>(null) }
    fun change(l: List<BankNotif.Pending>) { BankNotifs.save(ctx, l); list = l }
    fun addIt(it: BankNotif.Pending, accountId: String) {
        if (BankNotif.needsRate(vm.data, it) || !vm.ledger.hasRate(vm.ledger.curOf(vm.ledger.account(accountId)))) { rateFor = it to accountId; return }
        val before = BankNotifs.load(ctx)
        change(BankNotif.afterAdd(before, it))
        // Undo brings the message back too.
        vm.update(tr("Added %1\$s", it.name), onUndo = { change(before) }) { data -> BankNotif.add(data, it, accountId, vm.today) }
    }
    fun skip(it: BankNotif.Pending) {
        val before = BankNotifs.load(ctx)
        change(before.filter { x -> x.key != it.key })
        vm.showToast(tr("Skipped %1\$s", it.name), undo = { change(before) })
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
            val real = remember(d, it, acct) { BankNotif.match(d, it, acct?.id) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (cat != null) Chip(catIcon(cat), p.cat(cat.color).copy(alpha = if (p.dark) 0.18f else 0.12f), p.cat(cat.color), 32.dp, 16.dp, 10.dp)
                else Chip("arrowIn", p.posSoft, p.pos, 32.dp, 16.dp, 10.dp)
                Column(Modifier.weight(1f)) {
                    Text(it.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(it.app, dayLabel(it.date, vm.today), if (real != null) null else cat?.name ?: if (!it.out) tr("Other money in") else null).joinToString(" · "), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (real != null) Text(matchText(real, !it.out, fmt, it.cur), color = p.acc, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tr(if (it.out) "from %1\$s ▾" else "into %1\$s ▾", acct?.name ?: tr("which account?")), color = p.acc, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.tap { pickAdds = false; pickFor = it })
                }
                Text((if (it.out) "−" else "+") + (if (it.cur == null || it.cur == d.settings.currency) fmt.small(Math.abs(it.cents)) else fmt.inCur(Math.abs(it.cents), it.cur)), style = num(15.sp, FontWeight.SemiBold, if (it.out) p.moneyOut else p.moneyIn))
            }
            ButtonRow(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("Skip"), Modifier.weight(1f), height = 40.dp) { skip(it) }
                SoftButton(tr("Add"), Modifier.weight(1f), bg = p.acc, fg = p.accInk, height = 40.dp) {
                    if (acct == null) { pickAdds = true; pickFor = it } else addIt(it, acct.id)
                }
            }
        }
        if (shown.size > 5) EvenText(tr("and %1\$s more", shown.size - 5), color = p.muted, fontSize = 12.sp)
    }
    }
    rateFor?.let { (pn, id) ->
        val code = pn.cur?.takeIf { !vm.ledger.hasRate(it) } ?: vm.ledger.curOf(vm.ledger.account(id))
        if (code == null) rateFor = null else RateDialog(vm, code) { r -> rateFor = null; if (r != null) addIt(pn, id) }
    }
    pickFor?.let { pn ->
        BottomPanel(tr("Which account is %1\$s?", pn.app), onClose = { pickFor = null }) {
            EvenText(tr("Payments from %1\$s go there from now on. You can change it on any of them.", pn.app), color = p.muted, fontSize = 13.sp)
            AccountPills(if (pn.out) tr("From") else tr("Into"), open.map { it.id to it.name }, acctOf(pn.app)?.id) { id ->
                BankNotifs.setAccountFor(ctx, pn.app, id); picks++
                pickFor = null
                if (pickAdds) addIt(pn, id)
            }
        }
    }
}

/**
 * The apps whose notifications are read (15 Dec pick 8A): known banks found on this phone (German ones and banks
 * elsewhere) plus any app the user added, with "+ Add an app".
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BankAppsRow() {
    val ctx = LocalContext.current
    val p = P
    var extra by remember { mutableStateOf(BankNotifs.extra(ctx)) }
    var off by remember { mutableStateOf(BankNotifs.off(ctx)) }
    var adding by remember { mutableStateOf(false) }
    val all by androidx.compose.runtime.produceState<List<PayApp>?>(null) { value = withContext(Dispatchers.IO) { allApps(ctx) } }
    val found = all.orEmpty().filter { BankNotif.known(it.pkg) != null }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EvenText(tr("Apps it reads"), color = p.muted, fontSize = 12.sp)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            found.forEach { a -> Pill(BankNotif.known(a.pkg) ?: a.label, a.pkg !in off) { off = if (a.pkg in off) off - a.pkg else off + a.pkg; BankNotifs.setOff(ctx, off) } }
            extra.forEach { (pkg, name) ->
                Pill("$name ×", true) { extra = extra - pkg; BankNotifs.setExtra(ctx, extra) }
            }
            Pill(tr("+ Add an app"), false) { adding = true }
        }
        if (found.isNotEmpty()) EvenText(tr("Tap a bank to switch it off or on."), color = p.muted, fontSize = 12.sp)
        if (found.isEmpty() && extra.isEmpty()) EvenText(tr("No known banking app on this phone yet. Add yours."), color = p.muted, fontSize = 12.sp)
    }
    if (adding) {
        var query by remember { mutableStateOf("") }
        val list = all.orEmpty().filter { BankNotif.known(it.pkg) == null && it.pkg !in extra }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(tr("Add an app")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EvenText(tr("Pick your banking or wallet app. Only its notifications with an amount are read."), color = p.muted, fontSize = 13.sp)
                    InputField(query, { query = it }, tr("Search"), icon = "search", bg = p.surface2)
                    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                        list.filter { query.isBlank() || it.label.contains(query.trim(), true) }.forEachIndexed { i, a ->
                            if (i > 0) Divider()
                            Row(Modifier.fillMaxWidth().tap { extra = extra + (a.pkg to a.label); BankNotifs.setExtra(ctx, extra); adding = false }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppIcon(a.pkg, 28.dp, a.label)
                                Text(a.label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButtonSmall(tr("Cancel"), P.muted) { adding = false } },
            containerColor = P.surface
        )
    }
}
