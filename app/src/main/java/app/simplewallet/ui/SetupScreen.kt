package app.simplewallet.ui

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

/** The four kinds of account you can pick when starting. */
private enum class SetupType(val label: String, val icon: String, val kind: AccountKind, val savings: SavingsMode, val sub: String) {
    EVERYDAY("Everyday", "card", AccountKind.BANK, SavingsMode.PART, "For daily spending. You can set part of it aside later."),
    SAVINGS("Savings", "piggy", AccountKind.BANK, SavingsMode.WHOLE, "The whole account counts as savings."),
    CASH("Cash", "cash", AccountKind.CASH, SavingsMode.PART, "Money in your wallet."),
    STOCKS("Stocks", "trend", AccountKind.DEPOT, SavingsMode.NONE, "Depot cash. Add single stocks later under Money.")
}

private class SetupRow(name: String, type: SetupType) {
    var name by mutableStateOf(name)
    var type by mutableStateOf(type)
    var balance by mutableStateOf("")
}

/** First start: which accounts you have, what is on them, and how you want to budget. */
@Composable
fun SetupScreen(vm: WalletViewModel) {
    val p = P
    var step by rememberSaveable { mutableStateOf(0) }
    val rows = remember { mutableStateListOf(SetupRow("Girokonto", SetupType.EVERYDAY)) }
    var mode by rememberSaveable { mutableStateOf(LimitMode.SPEND) }
    var amount by rememberSaveable { mutableStateOf("") }

    if (step == 1) BackHandler { step = 0 }

    val balances = rows.map { if (it.balance.isBlank()) 0L else Money.parse(it.balance) }
    val rowsOk = rows.any { it.name.isNotBlank() } && balances.all { it != null }
    val total = rows.zip(balances).filter { it.first.name.isNotBlank() }.sumOf { it.second ?: 0L }
    val amt = Money.parse(amount)

    Box(Modifier.fillMaxSize().background(p.bg), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Step ${step + 1} of 2", color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (step == 0) {
                Text("Which accounts do you have?", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp)
                Text("Add each bank account, your cash and your depot if you have one. Type what is on them right now. You can change all of this later.", color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)

                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Number of accounts", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text("Including cash and depot", color = p.muted, fontSize = 12.sp)
                        }
                        IconButtonBox("minus", "One account less", bg = p.surface2, size = 40.dp) { if (rows.size > 1) rows.removeAt(rows.lastIndex) }
                        Text("${rows.size}", style = num(22.sp, FontWeight.SemiBold, p.text), textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 44.dp))
                        IconButtonBox("plus", "One account more", bg = p.surface2, size = 40.dp) {
                            if (rows.size < 12) rows.add(SetupRow("Konto ${rows.size + 1}", if (rows.none { it.type == SetupType.SAVINGS }) SetupType.SAVINGS else SetupType.EVERYDAY))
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
                                Text("Account ${i + 1}", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (rows.size > 1) IconButtonBox("close", "Remove account ${i + 1}", bg = p.surface2, size = 36.dp) { rows.removeAt(i) }
                            }
                            InputFieldOn(r.name, { r.name = it }, "Name, e.g. Sparkasse")
                            Segmented(SetupType.entries.map { it to it.label }, r.type, { r.type = it }, height = 36.dp, fontSize = 12.sp)
                            Text(r.type.sub, color = p.muted, fontSize = 12.sp)
                            InputFieldOn(r.balance, { r.balance = it }, if (r.type == SetupType.STOCKS) "Cash in the depot, e.g. 1.442" else "Balance now, e.g. 1.240,50", numeric = true)
                            if (bad) Text("Type an amount like 1.240,50 (a minus for overdrawn)", color = p.warn, fontSize = 12.sp)
                        }
                    }
                }
                Text("All together: ${Money.format(total)}", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
                BigButton(if (rowsOk) "Next" else "Name at least one account", rowsOk) { step = 1 }
            } else {
                Text("How do you want to budget?", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp)
                Text("Pick one. You can switch any time in Settings.", color = p.muted, fontSize = 15.sp, lineHeight = 21.sp)
                ModeCard(
                    "Spend up to", "A fixed amount you may spend each month. Recurring payments are not counted.",
                    mode == LimitMode.SPEND
                ) { mode = LimitMode.SPEND }
                ModeCard(
                    "Keep at least", "Of all your money, how much should always stay. What is above it is what you can spend.",
                    mode == LimitMode.KEEP
                ) { mode = LimitMode.KEEP }
                InputFieldOn(amount, { amount = it }, if (mode == LimitMode.SPEND) "Per month, e.g. 800" else "Keep at least, e.g. 30.000", numeric = true)
                val hint = when {
                    amount.isNotBlank() && (amt == null || amt < 0) -> "Type an amount like 800 or 30.000"
                    mode == LimitMode.KEEP && amt != null -> {
                        val room = total - amt
                        if (room >= 0) "You have ${Money.format(total)}. Keeping ${Money.format(amt)} leaves ${Money.format(room)} you can spend."
                        else "That is ${Money.format(-room)} more than you have now (${Money.format(total)}). You would start over budget."
                    }
                    mode == LimitMode.KEEP -> "You have ${Money.format(total)} in total."
                    else -> null
                }
                if (hint != null) Text(hint, color = if (amt == null && amount.isNotBlank()) p.warn else p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
                val ok = amt != null && (amt > 0 || (mode == LimitMode.KEEP && amt == 0L))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton("Back", Modifier.weight(1f), height = 52.dp) { step = 0 }
                    BigButton("Start", ok, Modifier.weight(2f)) {
                        val list = rows.zip(balances).map { (r, b) -> Ops.SetupAccount(r.name, r.type.kind, r.type.savings, b ?: 0L) }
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
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(11.dp)).background(if (on) p.acc else p.surface2), contentAlignment = Alignment.Center) {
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
