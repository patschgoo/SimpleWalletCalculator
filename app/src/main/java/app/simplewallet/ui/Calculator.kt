package app.simplewallet.ui

import app.simplewallet.core.TxKind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import app.simplewallet.core.Currency
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Settings

/** The currency the calculator starts from: last used, else the trip currency, else the first other one on +. */
fun calcFromOf(s: Settings): String =
    s.calcFrom?.takeIf { Currency.known(it) }
        ?: s.tripCurrency?.takeIf { it != s.currency }
        ?: s.currencies.filter { it != s.currency }.sorted().firstOrNull()
        ?: if (s.currency == "USD") "EUR" else "USD"

/** The currency the calculator shows the result in: last picked, else the main currency. */
fun calcToOf(s: Settings): String = s.calcTo?.takeIf { Currency.known(it) } ?: s.currency

/** Currency calculator: type a price, see it in the currency you know. Uses the app's saved or live rates. */
@Composable
fun CalculatorScreen(vm: WalletViewModel, ui: Ui) {
    val p = P
    val d = vm.data
    val s = d.settings
    val from = calcFromOf(s)
    val to = calcToOf(s)
    var input by rememberSaveable { mutableStateOf("") }
    var pick by rememberSaveable { mutableStateOf<String?>(null) }
    var rateFor by rememberSaveable { mutableStateOf<String?>(null) }
    fun setCur(f: String, t: String) = vm.update { it.copy(settings = it.settings.copy(calcFrom = f, calcTo = t)) }
    val fromC = Currency.of(from)
    val toC = Currency.of(to)
    val cents = Money.parse(input) ?: 0L
    val result = Ops.convertBetween(d, cents, from, to)
    val missing = listOf(from, to).filter { it != s.currency && Ops.rateBetween(d, it, s.currency) == null }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader(tr("Currency calculator")) { ui.page = null }
        Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(curLabel(from) + " ▾", Modifier.weight(1f)) { pick = "from" }
                SoftButton("⇄", bg = p.surface2) {
                    // Swap, keeping the converted price as the new amount so the numbers stay put.
                    if (result != null && cents != 0L) input = Money.toInput(result)
                    setCur(to, from)
                }
                SoftButton(curLabel(to) + " ▾", Modifier.weight(1f), bg = p.accSoft, fg = p.acc) { pick = "to" }
            }
            Gap(14.dp)
            Text(
                (if (input.isEmpty()) "0" else inputDisplay(input)) + " " + fromC.symbol,
                style = num(40.sp, FontWeight.SemiBold, p.text), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 1
            )
            Text(
                if (result != null) "≈ " + Money.format(result, c = toC) else "–",
                style = num(26.sp, FontWeight.SemiBold, p.acc), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 1
            )
            Gap(4.dp)
            val r = Ops.rateBetween(d, to, from)
            if (r != null) Text(
                Money.withSymbol("1", toC) + " = " + rateText(r) + " " + fromC.symbol + " · " +
                    (if (listOf(from, to).any { it in s.ratesTyped }) tr("typed by you") else tr("fetched %1\$s", fetchedText(s.ratesFetched))),
                color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
        missing.forEach { code -> NoRateNote(vm, code) { rateFor = code } }

        // Price list that folds away; the app remembers if it was left open.
        Card(padding = 0.dp) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap { vm.update { it.copy(settings = it.settings.copy(calcList = !it.settings.calcList)) } }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Price list"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                EvenText(if (s.calcList) tr("Hide") + " ▴" else tr("Show") + " ▾", color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            if (s.calcList) {
                val per = Ops.rateBetween(d, to, from)
                if (per == null) EvenText(tr("Needs a rate first"), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                else Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    priceSteps(per).forEach { units ->
                        Divider()
                        val c = units * 100
                        Row(Modifier.fillMaxWidth().tap { input = Money.toInput(c) }.padding(vertical = 9.dp)) {
                            Text(Money.format(c, c = fromC), style = num(15.sp, FontWeight.Medium, p.text), modifier = Modifier.weight(1f))
                            Text(Ops.convertBetween(d, c, from, to)?.let { Money.format(it, c = toC) } ?: "–", style = num(15.sp, FontWeight.SemiBold, p.acc))
                        }
                    }
                }
            }
        }

        // Keypad.
        Column(Modifier.fillMaxWidth().height(232.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'), listOf(',', '0', '<')).forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { k ->
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(p.surface)
                                .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(16.dp)) else Modifier)
                                .tap { input = Money.press(input, k).removePrefix("-") }
                                .semanticsLabel(if (k == '<') tr("Delete digit") else k.toString()),
                            contentAlignment = Alignment.Center
                        ) {
                            if (k == '<') LineIcon("backspace", p.text, 24.dp)
                            else Text(if (k == ',') Money.currency.decimal.toString() else k.toString(), style = num(24.sp, FontWeight.Medium, p.text))
                        }
                    }
                }
            }
        }
        // 25 Dec pick 22A: checked a price and bought it: + opens with it already typed.
        if (input.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Clear"), Modifier.weight(if (cents > 0) 1f else 3f)) { input = "" }
            if (cents > 0) SoftButton(tr("Log %1\$s as spent", if (to == s.currency && result != null) Money.format(result, c = toC) else Money.format(cents, c = fromC)),
                Modifier.weight(2f), bg = p.acc, fg = p.accInk) {
                ui.entry = Entry.New(TxKind.OUT, amountCents = cents, currency = from)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    pick?.let { which ->
        CurrencyListDialog(
            if (which == "from") tr("Price in") else tr("Show in"), setOf(if (which == "from") from else to), multi = false,
            first = (listOf(s.currency) + s.quickCurrencies + s.currencies + listOfNotNull(s.tripCurrency)).distinct(),
            onPick = { code ->
                if (which == "from") setCur(code, if (code == to) from else to) else setCur(if (code == from) to else from, code)
                if (code != s.currency && s.rates[code] == null) vm.updateRatesNow(code) { got -> if (got == null && vm.data.settings.rates[code] == null) rateFor = code }
            },
            onClose = { pick = null }
        )
    }
    rateFor?.let { rc -> RateDialog(vm, rc) { rateFor = null } }
}

/** Round prices for the list, sized to the currency: 10, 50, 100… baht for euros, 1, 5, 10… dollars. */
private fun priceSteps(perUnit: Double): List<Long> {
    var m = 1L
    while (perUnit / m >= 10 && m < 1_000_000L) m *= 10
    return listOf(1L, 5L, 10L, 20L, 50L, 100L, 500L).map { it * m }
}
