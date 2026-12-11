package app.simplewallet.ui

import app.simplewallet.core.Lang
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

    if (step == 1) BackHandler { step = 0 }
    // Nothing is in the app yet, so a backup is restored straight away without asking.
    val restore = rememberBackupPicker(vm) { if (!vm.importText(it, fromSetup = true)) vm.showToast(tr("That file isn't a SimpleWallet backup")) }

    val balances = rows.map { it.cents() }
    val names = rows.map { it.finalName(rows) }
    val rowsOk = names.all { it.isNotBlank() } && balances.all { it != null } && rows.any { it.type != SetupType.CARD }
    val total = balances.sumOf { it ?: 0L }
    // What counts for spending at the start: everyday accounts and cash, minus what cards owe.
    val spendable = rows.zip(balances).filter { (r, _) -> r.type == SetupType.EVERYDAY || r.type == SetupType.CASH || r.type == SetupType.CARD }.sumOf { it.second ?: 0L }
    val amt = Money.parse(amount)

    Box(Modifier.fillMaxSize().background(p.bg), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            EvenText(tr("Step %1\$s of 2", step + 1), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (step == 0) {
                // Language and main currency first, so everything below is already in the right words and money.
                val st = vm.data.settings
                var curPick by remember { mutableStateOf(false) }
                Segmented(listOf(Lang.EN to "English", Lang.DE to "Deutsch"), st.language, { l ->
                    if (l != st.language) vm.update(undoable = false) { withCategoryLanguage(it.copy(settings = it.settings.copy(language = l)), l) }
                })
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EvenText(tr("Main currency"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Pill(curLabel(st.currency), true) { curPick = true }
                }
                if (curPick) CurrencyListDialog(tr("Main currency"), setOf(st.currency), multi = false, first = listOf("EUR", "USD", "GBP", "CHF"),
                    onPick = { code -> vm.update(undoable = false) { it.copy(settings = it.settings.copy(currency = code, currencies = it.settings.currencies - code)) }; curPick = false },
                    onClose = { curPick = false })
                EvenText(tr("Which accounts do you have?"), color = p.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp)
                EvenText(tr("Add each bank account, your cash, your depot and credit cards if you have them. Type what is on them right now. You can change all of this later."), color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)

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

                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            EvenText(tr("Number of accounts"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            EvenText(tr("Including cash, depot and cards"), color = p.muted, fontSize = 12.sp)
                        }
                        IconButtonBox("minus", tr("One account less"), bg = p.surface2, size = 40.dp) { if (rows.size > 1) rows.removeAt(rows.lastIndex) }
                        Text("${rows.size}", style = num(22.sp, FontWeight.SemiBold, p.text), textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 44.dp))
                        IconButtonBox("plus", tr("One account more"), bg = p.surface2, size = 40.dp) {
                            if (rows.size < 12) rows.add(SetupRow(if (rows.none { it.type == SetupType.SAVINGS }) SetupType.SAVINGS else SetupType.EVERYDAY))
                        }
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
                            InputFieldOn(r.balance, { r.balance = it }, when (r.type) { SetupType.STOCKS -> tr("Cash in the depot, e.g. 1.442"); SetupType.CARD -> tr("Owed on the card now, e.g. 500"); else -> tr("Balance now, e.g. 1.240,50") }, numeric = true)
                            if (bad) EvenText(tr("Type an amount like 1.240,50 (a minus for overdrawn)"), color = p.warn, fontSize = 12.sp)
                        }
                    }
                }
                EvenText(tr("All together: %1\$s", Money.format(total)), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
                if (rows.all { it.type == SetupType.CARD }) EvenText(tr("Add the account that pays your card too."), color = p.warn, fontSize = 13.sp)
                BigButton(trAs("btn.next", "Next"), rowsOk) { step = 1 }
            } else {
                EvenText(tr("How do you want to budget?"), color = p.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp)
                EvenText(tr("Pick one. You can switch any time in Settings."), color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)
                ModeCard(
                    tr("Spend up to"), tr("A fixed amount you may spend each month. Recurring payments are not counted."),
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
                ButtonRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(tr("Back"), Modifier.weight(1f), height = 56.dp) { step = 0 }
                    BigButton(tr("Start"), ok, Modifier.weight(1f)) {
                        val list = rows.mapIndexed { i, r -> Ops.SetupAccount(names[i], r.type.kind, r.type.savings, balances[i] ?: 0L) }
                        vm.update(undoable = false) { Ops.finishSetup(it, list, mode, amt ?: 0L) }
                    }
                }
            }
        }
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
private fun InputFieldOn(value: String, onChange: (String) -> Unit, placeholder: String, numeric: Boolean = false) {
    InputField(value, onChange, placeholder, numeric = numeric, bg = P.surface2)
}
