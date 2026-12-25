package app.simplewallet.ui

import app.simplewallet.core.Lang
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.SavingsMode

/** The kinds of account you can pick when starting. */
private enum class SetupType(private val labelEn: String, val icon: String, val kind: AccountKind, val savings: SavingsMode, private val subEn: String, private val baseEn: String) {
    EVERYDAY("Everyday", "card", AccountKind.BANK, SavingsMode.PART, "For paying and daily spending. Counts for spending.", "Konto"),
    SAVINGS("Savings", "piggy", AccountKind.BANK, SavingsMode.WHOLE, "The whole account is savings. Locked: not for spending.", "Konto"),
    CASH("Cash", "cash", AccountKind.CASH, SavingsMode.PART, "Money in your wallet. Counts for spending.", "Cash"),
    STOCKS("Stocks", "trend", AccountKind.DEPOT, SavingsMode.NONE, "Depot cash. Add single stocks later under Money. Locked.", "Stocks"),
    CARD("Card", "card", AccountKind.CARD, SavingsMode.NONE, "Credit card. What you owe is taken off your everyday account right away.", "Credit card")
    ;
    val label get() = if (this == SAVINGS) trAs("setup.savings", labelEn) else tr(labelEn)
    val sub get() = tr(subEn)
    // Bank accounts are "Konto 1" in German and "Account 1" in English.
    val base get() = if (baseEn == "Konto") trAs("setup.bankBase", "Account") else tr(baseEn)
}

private class SetupRow(type: SetupType) {
    /** Typed name; empty means the automatic one (Konto 1, Cash 1, Stocks 1…). */
    var name by mutableStateOf("")
    var edited by mutableStateOf(false)
    var type by mutableStateOf(type)
    var balance by mutableStateOf("")
}

/** Konto 1, Konto 2, Cash 1, Stocks 1…: numbered within the same kind of account. */
private fun autoName(rows: List<SetupRow>, r: SetupRow): String {
    // Only numbered when there are two or more of a kind: "Stocks", or "Stocks 1" and "Stocks 2".
    val same = rows.filter { it.type.base == r.type.base }
    return if (same.size == 1) r.type.base else "${r.type.base} ${same.indexOf(r) + 1}"
}

/** A line in step 3: something that comes in or goes out every month on a day. */
private class MonthlyRow(name: String = "", amount: String = "", day: String = "") {
    var name by mutableStateOf(name)
    var amount by mutableStateOf(amount)
    var day by mutableStateOf(day)
    val filled get() = name.isNotBlank() || amount.isNotBlank() || day.isNotBlank()
    val cents get() = Money.parse(amount)?.takeIf { it > 0 }
    val dayOfMonth get() = day.toIntOrNull()?.takeIf { it in 1..31 }
}

private val monthlySaver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<MonthlyRow>, String>(
    save = { list -> list.map { r -> listOf(r.name, r.amount, r.day).joinToString("\u0000") } },
    restore = { saved -> mutableStateListOf<MonthlyRow>().apply {
        saved.forEach { line -> val x = line.split("\u0000"); if (x.size == 3) add(MonthlyRow(x[0], x[1], x[2])) }
    } }
)

private fun SetupRow.finalName(rows: List<SetupRow>) = if (edited) name else autoName(rows, this)

private fun SetupRow.cents(): Long? {
    val v = if (balance.isBlank()) 0L else Money.parse(balance) ?: return null
    // A card is typed as what you owe.
    return if (type == SetupType.CARD) -kotlin.math.abs(v) else v
}

/** First start: which accounts you have, what is on them, and how you want to budget. */
@Composable
fun SetupScreen(vm: WalletViewModel) {
    val p = P
    var step by rememberSaveable { mutableStateOf(0) }
    // Kept through Android closing the app (e.g. while you look up balances in your banking app).
    val rows = rememberSaveable(saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<SetupRow>, String>(
        save = { list -> list.map { r -> listOf(r.type.name, if (r.edited) "1" else "0", r.name, r.balance).joinToString("\u0000") } },
        restore = { saved -> mutableStateListOf<SetupRow>().apply {
            saved.forEach { line -> val x = line.split("\u0000"); if (x.size == 4) add(SetupRow(SetupType.valueOf(x[0])).apply { edited = x[1] == "1"; name = x[2]; balance = x[3] }) }
            if (isEmpty()) add(SetupRow(SetupType.EVERYDAY))
        } }
    )) { mutableStateListOf(SetupRow(SetupType.EVERYDAY)) }
    var mode by rememberSaveable { mutableStateOf(LimitMode.SPEND) }
    var amount by rememberSaveable { mutableStateOf("") }
    // Step 3 (optional): pay, and rent / bills / subscriptions.
    val pay = rememberSaveable(saver = monthlySaver) { mutableStateListOf(MonthlyRow()) }
    val bills = rememberSaveable(saver = monthlySaver) { mutableStateListOf(MonthlyRow(), MonthlyRow(), MonthlyRow()) }
    var payInto by rememberSaveable { mutableStateOf(-1) }
    // Already spent this month (25 Dec pick 122 A): follows the bills typed here until you type your own; null = not typed.
    var spentTyped by rememberSaveable { mutableStateOf<String?>(null) }

    if (step == 1) BackHandler { step = 0 }
    if (step == 2) BackHandler { step = 1 }
    // Nothing is in the app yet, so a backup is restored straight away without asking.
    val restore = rememberBackupPicker(vm) { t, _ -> if (!vm.importText(t, fromSetup = true)) vm.showToast(tr("That file isn't a SimpleWallet backup")) }

    val balances = rows.map { it.cents() }
    val names = rows.map { it.finalName(rows) }
    val rowsOk = names.all { it.isNotBlank() } && balances.all { it != null } && rows.any { it.type != SetupType.CARD }
    val total = balances.sumOf { it ?: 0L }
    // What counts for spending at the start: everyday accounts and cash, minus what cards owe.
    val spendable = rows.zip(balances).filter { (r, _) -> r.type == SetupType.EVERYDAY || r.type == SetupType.CASH || r.type == SetupType.CARD }.sumOf { it.second ?: 0L }
    val amt = Money.parse(amount)
    // Pay can go into an everyday, savings or cash account; payments come from the everyday one.
    val payTargets = rows.indices.filter { rows[it].type != SetupType.CARD && rows[it].type != SetupType.STOCKS }
    val payIdx = payInto.takeIf { it in payTargets } ?: payTargets.firstOrNull { rows[it].type == SetupType.EVERYDAY } ?: payTargets.firstOrNull() ?: -1
    val billsFrom = rows.indices.firstOrNull { rows[it].type == SetupType.EVERYDAY } ?: payTargets.firstOrNull()
    val monthlyOk = (pay + bills).filter { it.filled }.all { (it.name.isNotBlank() || it in pay) && it.cents != null && it.dayOfMonth != null }
    val passed = Ops.setupPassed(bills.filter { it.cents != null && it.dayOfMonth != null }.map { Ops.SetupMonthly(it.name.trim(), it.cents ?: 0L, it.dayOfMonth ?: 1, false) }, vm.today)
    val asksSpent = mode == LimitMode.SPEND && vm.today.dayOfMonth > 1
    val spentText = spentTyped ?: passed.sumOf { it.amountCents }.takeIf { it > 0 }?.let { Money.toInput(it) } ?: ""
    val spent = if (spentText.isBlank()) 0L else Money.parse(spentText)?.takeIf { it >= 0 }
    fun finish(monthly: List<Ops.SetupMonthly>, already: Long = 0L) {
        val list = rows.mapIndexed { i, r -> Ops.SetupAccount(names[i], r.type.kind, r.type.savings, balances[i] ?: 0L) }
        vm.update(undoable = false) { Ops.finishSetup(it, list, mode, amt ?: 0L, monthly, vm.today, already, tr("Already spent")) }
    }

    Box(Modifier.fillMaxSize().background(p.bg), contentAlignment = Alignment.TopCenter) {
      Column(Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            EvenText(if (step == 2) tr("Step %1\$s of %2\$s · optional", 3, 3) else tr("Step %1\$s of %2\$s", step + 1, 3), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (step == 0) {
                // Language and main currency first, so everything below is already in the right words and money.
                val st = vm.data.settings
                var curPick by remember { mutableStateOf(false) }
                LangPicker(st.language) { l -> if (l != st.language) vm.update(undoable = false) { withCategoryLanguage(it.copy(settings = it.settings.copy(language = l)), l) } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EvenText(tr("Main currency"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Pill(curLabel(st.currency), true) { curPick = true }
                }
                if (curPick) CurrencyListDialog(tr("Main currency"), setOf(st.currency), multi = false, first = (listOf(app.simplewallet.core.Region.phoneCurrency()) + listOf("EUR", "USD", "GBP", "CHF")).distinct(),
                    onPick = { code -> vm.update(undoable = false) { it.copy(settings = it.settings.copy(currency = code, currencies = it.settings.currencies - code)) }; curPick = false },
                    onClose = { curPick = false })
                // Guessed from the phone; the German tax helpers only show for Germany (15 Dec pick 1A).
                CountryRow(st) { c -> vm.update(undoable = false) { it.copy(settings = it.settings.copy(country = c)) } }
                EvenText(tr("Which accounts do you have?"), color = p.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp)
                EvenText(tr("Add each bank account, your cash, your stock account and credit cards if you have them. Type what is on them right now. You can change all of this later."), color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)

                Card(onClick = restore) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(p.accSoft), contentAlignment = Alignment.Center) {
                            LineIcon("up", p.acc, 20.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            EvenText(tr("Restore from a backup"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            EvenText(tr("Used SimpleWallet before? Load your backup file and skip setup."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        LineIcon("chevron", p.muted, 18.dp)
                    }
                }

                rows.forEachIndexed { i, r ->
                    val bad = balances.getOrNull(i) == null
                    Card {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(p.accSoft), contentAlignment = Alignment.Center) {
                                    LineIcon(r.type.icon, p.acc, 20.dp)
                                }
                                Text(names[i], color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (rows.size > 1) IconButtonBox("close", tr("Remove account %1\$s", i + 1), bg = p.surface2, size = 36.dp) { rows.removeAt(i) }
                            }
                            InputFieldOn(if (r.edited) r.name else "", { r.name = it; r.edited = it.isNotBlank() }, tr("%1\$s (or type a name)", autoName(rows, r)))
                            Segmented(SetupType.entries.map { it to it.label }, r.type, { r.type = it }, height = 36.dp, fontSize = 11.sp, fitLabels = true)
                            Text(r.type.sub, color = p.muted, fontSize = 12.sp)
                            InputFieldOn(r.balance, { r.balance = it }, when (r.type) { SetupType.STOCKS -> tr("Cash in the stock account, e.g. 1.442"); SetupType.CARD -> tr("Owed on the card now, e.g. 500"); else -> tr("Balance now, e.g. 1.240,50") }, numeric = true)
                            if (bad) EvenText(tr("Type an amount like 1.240,50 (a minus for overdrawn)"), color = p.warn, fontSize = 12.sp)
                        }
                    }
                }
                // Each account goes with its own ✕ (25 Dec pick 124 A); here one more comes.
                if (rows.size < 12) TextButtonSmall(tr("+ Another account")) { rows.add(SetupRow(if (rows.none { it.type == SetupType.SAVINGS }) SetupType.SAVINGS else SetupType.EVERYDAY)) }
                EvenText(tr("All together: %1\$s", Money.format(total)), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
                if (rows.all { it.type == SetupType.CARD }) EvenText(tr("Add the account that pays your card too."), color = p.warn, fontSize = 13.sp)
                BigButton(trAs("btn.next", "Next"), rowsOk) { step = 1 }
            } else if (step == 1) {
                EvenText(tr("How do you want to budget?"), color = p.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp)
                EvenText(tr("Pick one. You can switch any time in Settings."), color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)
                ModeCard(
                    tr("Spend up to"), tr("A fixed amount you may spend each month. Recurring payments like rent count in this amount."),
                    mode == LimitMode.SPEND
                ) { mode = LimitMode.SPEND }
                ModeCard(
                    tr("Keep at least"), tr("Only accounts that count for spending (everyday and cash) are used; savings and stocks are locked. Say how much of it should always stay: the rest is yours to spend. 0 means spend what's there."),
                    mode == LimitMode.KEEP
                ) { mode = LimitMode.KEEP }
                InputFieldOn(amount, { amount = it }, if (mode == LimitMode.SPEND) tr("Per month, e.g. 800") else tr("Keep at least, e.g. 30.000"), numeric = true)
                val hint = when {
                    amount.isNotBlank() && (amt == null || amt < 0) -> tr("Type an amount like 800 or 30.000")
                    mode == LimitMode.KEEP && amt != null -> {
                        val room = spendable - amt
                        if (room >= 0) tr("You have %1\$s for spending. Keeping %2\$s leaves %3\$s you can spend.", Money.format(spendable), Money.format(amt), Money.format(room))
                        else tr("That is %1\$s more than you have for spending now (%2\$s). You would start over budget.", Money.format(-room), Money.format(spendable))
                    }
                    mode == LimitMode.KEEP -> tr("You have %1\$s for spending, after cards.", Money.format(spendable))
                    else -> null
                }
                if (hint != null) Text(hint, color = if (amt == null && amount.isNotBlank()) p.warn else p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
                val ok = amt != null && (amt > 0 || (mode == LimitMode.KEEP && amt == 0L))
                // No limit yet (25 Dec pick 123 A): Home says so, and a tap there sets one.
                if (!ok) TextButtonSmall(tr("Not sure yet? Decide later")) { amount = ""; step = 2 }
                ButtonRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(tr("Back"), Modifier.weight(1f), height = 56.dp) { step = 0 }
                    BigButton(trAs("btn.next", "Next"), ok, Modifier.weight(1f)) { step = 2 }
                }
            } else {
                EvenText(tr("Money that comes and goes every month"), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp)
                EvenText(tr("Type it once and your numbers are right from day one. You can skip this."), color = p.muted, fontSize = 14.sp, lineHeight = 20.sp)
                Card {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EvenText(tr("Your pay"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        MonthlyLine(pay[0], tr("Salary"))
                        if (payTargets.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            payTargets.forEach { i ->
                                Pill(if (i == payIdx) tr("Into %1\$s", names[i]) else names[i], i == payIdx, rows[i].type.icon) { payInto = i }
                            }
                        }
                    }
                }
                Card {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EvenText(tr("Rent, bills, subscriptions"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        bills.forEachIndexed { i, r -> MonthlyLine(r, when (i) { 0 -> tr("Rent"); 1 -> "Netflix"; 2 -> "Spotify"; else -> tr("Name") }) }
                        if (billsFrom != null) EvenText(tr("Paid from %1\$s. Change them any time under Recurring.", names[billsFrom]), color = p.muted, fontSize = 12.sp)
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButtonSmall(tr("+ Add another")) { if (bills.size < 20) bills.add(MonthlyRow()) }
                        }
                    }
                }
                if (!monthlyOk) EvenText(tr("Each line needs a name, an amount and a day from 1 to 31."), color = p.warn, fontSize = 13.sp)
                if (asksSpent) Card {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EvenText(tr("Already spent in %1\$s?", monthName(java.time.YearMonth.from(vm.today))), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        EvenText(if (spentTyped == null && passed.isNotEmpty()) tr("Rough is fine. Already in it: %1\$s.", passed.joinToString(", ") { it.name.ifBlank { tr("Rent") } })
                            else tr("Rough is fine. With rent and bills that are paid."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
                        InputFieldOn(spentText, { spentTyped = it }, tr("Amount, e.g. 850"), numeric = true)
                        if (spent == null) EvenText(tr("Type an amount like 800 or 30.000"), color = p.warn, fontSize = 13.sp)
                        else EvenText(tr("Your balances stay as you typed them."), color = p.muted, fontSize = 12.sp)
                    }
                }
                // The limit counts rent and bills (audit 4 pick 13A): show what is left of it, and offer to raise it.
                val billsSum = bills.filter { it.filled }.sumOf { it.cents ?: 0L }
                if (mode == LimitMode.SPEND && amt != null && amt > 0 && billsSum > 0) Card {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val left = amt - billsSum
                        EvenText(if (left < 0) tr("Your %1\$s a month includes these %2\$s: you'd be %3\$s over.", Money.format(amt), Money.format(billsSum), Money.format(-left))
                            else tr("Your %1\$s a month includes these %2\$s: %3\$s left for everything else.", Money.format(amt), Money.format(billsSum), Money.format(left)),
                            color = if (left < 0) p.warn else p.text, fontSize = 14.sp)
                        SoftButton(tr("Raise to %1\$s", Money.format(amt + billsSum)), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc) {
                            amount = Money.format(amt + billsSum).replace(Money.currency.symbol, "").trim()
                        }
                    }
                }
            }
        }
        // Step 3 is optional: Skip and Start stay in view however many lines there are.
        if (step == 2) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton(tr("Skip"), Modifier.weight(1f), height = 56.dp) { finish(emptyList()) }
            BigButton(tr("Start"), monthlyOk && (!asksSpent || spent != null), Modifier.weight(1f)) {
                val p0 = pay[0]
                val monthly = buildList {
                    if (p0.filled) add(Ops.SetupMonthly(p0.name.ifBlank { tr("Salary") }, p0.cents ?: 0L, p0.dayOfMonth ?: 1, income = true, accountIndex = payIdx))
                    bills.filter { it.filled }.forEach { add(Ops.SetupMonthly(it.name, it.cents ?: 0L, it.dayOfMonth ?: 1, income = false, accountIndex = billsFrom ?: -1)) }
                }
                finish(monthly, if (asksSpent) spent ?: 0L else 0L)
            }
        }
      }
    }
}

/** One step-3 line: name, amount and day of the month, side by side. */
@Composable
private fun MonthlyLine(r: MonthlyRow, namePlaceholder: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InputFieldOn(r.name, { r.name = it }, namePlaceholder, modifier = Modifier.weight(1.3f))
        InputFieldOn(r.amount, { v -> r.amount = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("Amount"), numeric = true, modifier = Modifier.weight(1f))
        InputFieldOn(r.day, { v -> r.day = v.filter { it.isDigit() }.take(2) }, tr("Day"), numeric = true, modifier = Modifier.weight(0.8f))
    }
}

@Composable
private fun ModeCard(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    val p = P
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(11.dp)).background(if (on) p.acc else Color.Transparent)
                .then(if (on) Modifier else Modifier.border(2.dp, p.dash, RoundedCornerShape(11.dp))), contentAlignment = Alignment.Center) {
                if (on) Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(p.accInk))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(sub, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

/** Input field on a card: uses the darker fill so it stands out from the card. */
@Composable
private fun InputFieldOn(value: String, onChange: (String) -> Unit, placeholder: String, numeric: Boolean = false, modifier: Modifier = Modifier) {
    InputField(value, onChange, placeholder, modifier, numeric = numeric, bg = P.surface2)
}
