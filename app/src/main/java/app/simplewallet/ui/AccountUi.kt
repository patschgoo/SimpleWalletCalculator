package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.AccountKind
import app.simplewallet.core.BalanceCheck
import app.simplewallet.core.BankRule
import app.simplewallet.core.CloseAccount
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.SavingsMode

/** What "+ Add account" offers (25 Dec pick 58 A), the same kinds as at the first start. */
private class AddKind(val label: String, val icon: String, val kind: AccountKind, val savings: SavingsMode, val sub: String, val base: String, val crypto: Boolean = false)

private fun addKinds(): List<AddKind> = listOf(
    AddKind(tr("Everyday"), "card", AccountKind.BANK, SavingsMode.PART, tr("For paying and daily spending. Counts for spending."), if (Tr.lang == app.simplewallet.core.Lang.DE) "Konto" else tr("Bank account")),
    AddKind(tr("Savings"), "piggy", AccountKind.BANK, SavingsMode.WHOLE, tr("The whole account is savings. Locked: not for spending."), tr("Savings")),
    AddKind(tr("Cash"), "cash", AccountKind.CASH, SavingsMode.PART, tr("Money in your wallet. Counts for spending."), tr("Cash")),
    AddKind(tr("Credit card"), "card", AccountKind.CARD, SavingsMode.NONE, tr("Credit card. What you owe is taken off your everyday account right away."), tr("Credit card")),
    AddKind(tr("Stocks"), "trend", AccountKind.DEPOT, SavingsMode.NONE, tr("Depot cash. Add single stocks later under Money. Locked."), tr("Stocks")),
    AddKind(tr("Crypto"), "coin", AccountKind.DEPOT, SavingsMode.NONE, tr("Money on the exchange plus your coins. Add the coins after this; nothing logs in to the exchange."), tr("Crypto"), crypto = true)
)

/** "+ Add account": kind, name, balance now and currency. [onAdded] gets the new account's id. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddAccountSheet(vm: WalletViewModel, onClose: () -> Unit, more: Boolean = false, onAdded: (String) -> Unit = {}) {
    val p = P
    val d = vm.data
    // A loan and a thing you own have their own short forms (25 Dec picks 66 A, 70 A).
    var other by remember { mutableStateOf("") }
    if (other == "loan") { LoanForm(vm, null, onClose); return }
    if (other == "thing") { ThingForm(vm, null, onClose); return }
    val kinds = addKinds()
    var pick by remember { mutableStateOf(0) }
    var own by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var bal by remember { mutableStateOf("") }
    var cur by remember { mutableStateOf(d.settings.currency) }
    var curPick by remember { mutableStateOf(false) }
    val k = kinds[pick]
    val wallet = k.crypto && own
    if (curPick) CurrencyListDialog(tr("Currency"), setOf(cur), multi = false, onPick = { cur = it; curPick = false }, onClose = { curPick = false }, first = (d.settings.currencies + d.settings.currency).sorted())
    BottomPanel(tr("Add account"), guarded(vm, name, bal, onClose = onClose)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEachIndexed { i, x -> Pill(x.label, i == pick, icon = x.icon) { pick = i } }
            if (more) { Pill(tr("Loan"), false, icon = "bank") { other = "loan" }; Pill(tr("Something you own"), false, icon = "tag") { other = "thing" } }
        }
        if (k.crypto) Segmented(listOf(false to tr("Exchange · %1\$s + coins", Money.currency.symbol), true to tr("Own wallet · coins only")), own, { own = it }, fontSize = 12.sp, fitLabels = true, onSheet = true)
        EvenText(if (wallet) tr("Add your coins after this. Nothing connects to the wallet; no keys or seed phrase are ever asked for.") else k.sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 4.dp))
        InputField(name, { name = it }, tr("Name, e.g. Savings"), icon = "pencil")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!wallet) AmountField(bal, { bal = it }, if (k.kind == AccountKind.CARD) tr("Owed now") else if (k.crypto) tr("Money on it now") else tr("Balance now"), Modifier.weight(1f),
                cur = app.simplewallet.core.Currency.of(cur), signed = k.kind == AccountKind.BANK)
            else Box(Modifier.weight(1f))
            Pill(curLabel(cur) + " ▾", false) { curPick = true }
        }
        BigButton(tr("Add account")) {
            // Plain name for the first of a kind; numbers once there are two ("Stocks" becomes "Stocks 1").
            fun same(a: Account) = a.kind == k.kind && a.crypto == k.crypto && (!k.crypto || a.coinsOnly == own) && (a.savings == SavingsMode.WHOLE) == (k.savings == SavingsMode.WHOLE)
            val kindName = if (wallet) tr("Wallet") else k.base
            val foreign = cur != d.settings.currency
            val like = d.accounts.filter { same(it) }
            val auto = name.isBlank()
            val new = if (!auto) name.trim() else if (foreign) kindName + " " + app.simplewallet.core.Currency.of(cur).symbol else if (like.isEmpty()) kindName else "$kindName ${like.size + 1}"
            val first = like.singleOrNull()?.takeIf { auto && !foreign && it.name == kindName }?.id
            val start = if (wallet) 0L else Money.parse(bal)?.let { if (k.kind == AccountKind.CARD) -kotlin.math.abs(it) else it } ?: 0L
            var id = ""
            vm.update(tr("Added %1\$s", new)) { d0 ->
                val d1 = if (first != null) d0.copy(accounts = d0.accounts.map { if (it.id == first) it.copy(name = "$kindName 1") else it }) else d0
                val d2 = Ops.addAccount(d1, new, k.kind, k.savings, cur)
                id = d2.accounts.last().id
                d2.copy(accounts = d2.accounts.map { if (it.id == id) it.copy(openingCents = start, crypto = k.crypto, coinsOnly = wallet) else it })
            }
            if (foreign && d.settings.rates[cur] == null) vm.updateRatesNow(cur)
            onClose(); onAdded(id)
        }
    }
}

/** The pencil on an account (25 Dec pick 93 A): its name, whether new entries use it, and Delete (or Close) as the last line. */
@Composable
internal fun AccountEditSheet(vm: WalletViewModel, fmt: Fmt, a: Account, onClose: () -> Unit, onGone: () -> Unit) {
    val d = vm.data
    var name by remember(a.id) { mutableStateOf(a.name) }
    val isDefault = a.id == d.settings.defaultAccountId
    var usual by remember(a.id) { mutableStateOf(isDefault) }
    var closing by remember(a.id) { mutableStateOf(false) }
    if (closing) { CloseAccountSheet(vm, fmt, a, { closing = false }, onGone); return }
    BottomPanel(a.name, guarded(vm, name, usual, onClose = onClose)) {
        InputField(name, { name = it }, tr("Account name"), icon = "pencil")
        // The one in use stays on: another account takes over by being switched on itself.
        if (!isDefault) Card(padding = 0.dp) { Box(Modifier.padding(horizontal = 16.dp)) { ToggleRow(tr("Use for new entries"), null, usual, { usual = !usual }) } }
        if (Ops.canDeleteAccount(d, a.id)) DeleteLine(tr("Delete account")) {
            vm.ask(tr("Delete %1\$s?", a.name), null, tr("Delete")) { vm.update(tr("%1\$s deleted", a.name)) { Ops.deleteAccount(it, a.id) }; onGone() }
        } else if (d.accounts.count { !it.archived } > 1) DeleteLine(tr("Close account")) { closing = true }
        BigButton(tr("Save"), name.isNotBlank()) {
            vm.update(trAs("toast.saved", "Saved")) { x -> Ops.updateAccount(x, a.copy(name = name.trim())).let { if (usual && !isDefault) it.copy(settings = it.settings.copy(defaultAccountId = a.id)) else it } }
            onClose()
        }
    }
}

/** "Close Konto 1": what is still attached, where it goes, and one button (25 Dec pick 59 A). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CloseAccountSheet(vm: WalletViewModel, fmt: Fmt, a: Account, onClose: () -> Unit, onClosed: () -> Unit) {
    val p = P
    val d = vm.data
    val at = CloseAccount.attached(d, a.id, vm.today)
    val to = CloseAccount.targets(d, a.id)
    var pick by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    if (adding) AddAccountSheet(vm, { adding = false }) { id -> if (CloseAccount.targets(vm.data, a.id).any { it.id == id }) pick = id }
    val target = to.firstOrNull { it.id == pick } ?: to.firstOrNull { it.id == a.payFromId } ?: to.firstOrNull { it.id == d.settings.defaultAccountId } ?: to.firstOrNull()
    fun names(l: List<String>) = l.take(2).joinToString(", ") + if (l.size > 2) ", …" else ""
    BottomPanel(tr("Close %1\$s", a.name), onClose) {
        if (at.stocks > 0) {
            EvenText(if (a.crypto) tr("There are still coins in it. Send or sell them first, then you can close it.") else tr("There are still stocks in it. Sell them first, then you can close it."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp)
            SoftButton(tr("OK"), Modifier.fillMaxWidth(), onClick = onClose)
            return@BottomPanel
        }
        if (at.nothing) EvenText(tr("Nothing is attached to it any more."), color = p.muted, fontSize = 14.sp)
        else {
            EvenText(tr("Everything goes to:"), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                to.forEach { x -> Pill(x.name, x.id == target?.id, icon = x.icon) { pick = x.id } }
                Pill(tr("+ New account"), false) { adding = true }
            }
            val rows = ArrayList<Pair<String, String?>>()
            if (at.balance > 0) rows += tr("%1\$s left on it", fmt.inCur(at.balance, vm.ledger.curOf(a))) to tr("gets moved")
            if (at.balance < 0) rows += (if (a.kind == AccountKind.CARD) tr("%1\$s still owed", fmt.inCur(-at.balance, vm.ledger.curOf(a))) else tr("%1\$s below 0", fmt.inCur(-at.balance, vm.ledger.curOf(a)))) to tr("gets paid off")
            if (at.recurring.isNotEmpty()) rows += tr("Recurring payments: %1\$s", at.recurring.size) to names(at.recurring.map { it.name })
            if (at.planned.isNotEmpty()) rows += tr("Planned payments: %1\$s", at.planned.size) to names(at.planned.map { it.name })
            if (at.ahead > 0) rows += trN(at.ahead, "%1\$s entries dated later", at.ahead) to null
            if (at.owed.isNotEmpty()) rows += tr("Money you still get: %1\$s", at.owed.size) to names(at.owed.map { it.name })
            if (at.goals.isNotEmpty()) rows += tr("Money for goals") to names(at.goals.map { goalName(it) })
            at.cards.forEach { c -> rows += tr("%1\$s is paid from it", c.name) to null }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                    rows.forEachIndexed { i, (t, s) ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(t, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                if (s != null) Text(s, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            LineIcon("check", p.acc, 18.dp)
                        }
                    }
                }
            }
        }
        EvenText(tr("Old entries stay under %1\$s. You find it in Settings › Accounts.", a.name), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 4.dp))
        BigButton(if (at.nothing) tr("Close account") else tr("Move all and close"), target != null) {
            vm.update(if (at.nothing) tr("%1\$s closed", a.name) else tr("%1\$s closed · all moved to %2\$s", a.name, target!!.name)) { CloseAccount.close(it, a.id, target!!.id, vm.today) }
            onClosed()
        }
    }
}

/** "Does Konto 1 still match?" on Home, once a month per account (25 Dec pick 60 A). */
@Composable
internal fun MatchCard(vm: WalletViewModel, ui: Ui, fmt: Fmt, a: Account) {
    val p = P
    val x = vm.ledger.nativeBalance(a.id)
    val says = fmt.inCur(kotlin.math.abs(x), vm.ledger.curOf(a))
    Card {
        EvenText(tr("Does %1\$s still match?", a.name), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Gap(2.dp)
        EvenText(if (a.kind == AccountKind.CARD && x <= 0) tr("The app says you owe %1\$s. What does your bank say?", says) else tr("The app says %1\$s. What does your bank say?", (if (x < 0) "−" else "") + says), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Different"), Modifier.weight(1f)) { ui.entry = Entry.SetBalance(a.id) }
            SoftButton(tr("It matches"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { vm.update(tr("Good. I'll ask again in a month")) { BalanceCheck.matches(it, a.id, vm.today) } }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButtonSmall(tr("Don't ask for %1\$s", a.name), color = p.muted) { vm.update(tr("I won't ask for %1\$s any more", a.name)) { BalanceCheck.never(it, a.id, false) } }
        }
    }
}

/** Change a line from the bank before it is added: name, category, or "It's a move to…" (25 Dec picks 63 A, 64 A). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BankLineSheet(vm: WalletViewModel, bankName: String, sub: String, out: Boolean, start: BankRule, accountId: String?, onClose: () -> Unit, extra: (@Composable () -> Unit)? = null, onOk: (BankRule) -> Unit) {
    val p = P
    val d = vm.data
    var name by remember { mutableStateOf(start.name) }
    var cat by remember { mutableStateOf(start.categoryId) }
    var move by remember { mutableStateOf(start.moveTo) }
    var moving by remember { mutableStateOf(start.moveTo != null) }
    val cats = d.categories.filter { if (out) !it.isIncome && it.onSpent || it.id == cat else it.isIncome && it.onReceived || it.id == cat }
    val accounts = d.accounts.filter { it.id != accountId && !it.archived }
    BottomPanel(bankName, onClose) {
        EvenText(sub, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        InputField(name, { name = it }, tr("Name"), icon = "pencil")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEach { c -> Pill(c.name, !moving && c.id == cat, icon = catIcon(c), iconColor = catColor(d, c)) { cat = c.id; moving = false } }
            if (accounts.isNotEmpty()) Pill(if (out) tr("It's a move to…") else tr("It's a move from…"), moving, icon = "move") { moving = !moving; if (moving && move == null) move = accounts.first().id }
        }
        if (moving) AccountPills(if (out) tr("To") else tr("From"), accounts.map { it.id to it.name }, move) { move = it }
        extra?.invoke()
        EvenText(tr("SimpleWallet remembers it for next time."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        BigButton(tr("OK")) { onOk(BankRule(name.trim().ifBlank { bankName }, if (moving) null else cat, if (moving) move else null)) }
    }
}
