package app.simplewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Currency
import app.simplewallet.core.CurrencyInfo
import app.simplewallet.core.Lang
import app.simplewallet.core.Money

/** English and German names of the currencies, for the list where you pick them. */
private val NAMES = mapOf(
    "EUR" to ("Euro" to "Euro"), "USD" to ("US dollar" to "US-Dollar"), "GBP" to ("British pound" to "Britisches Pfund"),
    "CHF" to ("Swiss franc" to "Schweizer Franken"), "JPY" to ("Japanese yen" to "Japanischer Yen"), "CNY" to ("Chinese yuan" to "Chinesischer Yuan"),
    "PLN" to ("Polish złoty" to "Polnischer Złoty"), "SEK" to ("Swedish krona" to "Schwedische Krone"), "TRY" to ("Turkish lira" to "Türkische Lira"),
    "INR" to ("Indian rupee" to "Indische Rupie"), "AUD" to ("Australian dollar" to "Australischer Dollar"), "BRL" to ("Brazilian real" to "Brasilianischer Real"),
    "CAD" to ("Canadian dollar" to "Kanadischer Dollar"), "CZK" to ("Czech koruna" to "Tschechische Krone"), "DKK" to ("Danish krone" to "Dänische Krone"),
    "HKD" to ("Hong Kong dollar" to "Hongkong-Dollar"), "HUF" to ("Hungarian forint" to "Ungarischer Forint"), "IDR" to ("Indonesian rupiah" to "Indonesische Rupiah"),
    "ILS" to ("Israeli shekel" to "Israelischer Schekel"), "ISK" to ("Icelandic króna" to "Isländische Krone"), "KRW" to ("South Korean won" to "Südkoreanischer Won"),
    "MXN" to ("Mexican peso" to "Mexikanischer Peso"), "MYR" to ("Malaysian ringgit" to "Malaysischer Ringgit"), "NOK" to ("Norwegian krone" to "Norwegische Krone"),
    "NZD" to ("New Zealand dollar" to "Neuseeland-Dollar"), "PHP" to ("Philippine peso" to "Philippinischer Peso"), "RON" to ("Romanian leu" to "Rumänischer Leu"),
    "SGD" to ("Singapore dollar" to "Singapur-Dollar"), "THB" to ("Thai baht" to "Thailändischer Baht"), "ZAR" to ("South African rand" to "Südafrikanischer Rand")
)

fun currencyName(code: String): String = NAMES[code]?.let { if (Tr.lang == Lang.DE) it.second else it.first } ?: code

fun curLabel(c: CurrencyInfo): String = Currency.label(c)
fun curLabel(code: String): String = Currency.label(Currency.of(code))

/** A rate as typed text: "1,0825". */
fun rateText(r: Double): String =
    java.math.BigDecimal(r).round(java.math.MathContext(6)).setScale(minOf(6, maxOf(2, java.math.BigDecimal(r).round(java.math.MathContext(6)).scale())), java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString().replace('.', ',')

/** An amount in [code], hidden like other amounts when "Hide amounts" is on. */
fun Fmt.inCur(cents: Long, code: String?): String {
    val c = code?.let { Currency.of(it) } ?: Money.currency
    return if (hidden) Money.withSymbol("••••", c) else Money.format(cents, c = c)
}

/** An account's balance as shown on tiles and lists: in its own currency when it is kept in another one. */
fun Fmt.acctShown(l: app.simplewallet.core.Ledger, a: app.simplewallet.core.Account): String =
    l.curOf(a)?.let { inCur(l.nativeShown(a.id), it) } ?: big(l.shown(a.id))

/**
 * The list of all currencies. With [multi], each row ticks on and off (your favourites); otherwise a tap picks
 * one and closes. [first] are shown on top (e.g. your favourites when picking one).
 */
@Composable
fun CurrencyListDialog(
    title: String, selected: Set<String>, multi: Boolean, onPick: (String) -> Unit, onClose: () -> Unit,
    exclude: String? = null, first: List<String> = emptyList(), extra: String? = null, onExtra: (() -> Unit)? = null
) {
    val p = P
    var query by remember { mutableStateOf("") }
    val all = Currency.ALL.filter { it.code != exclude }
    val ordered = all.filter { it.code in first } + all.filter { it.code !in first }.sortedBy { currencyName(it.code) }
    val shown = ordered.filter { c -> query.isBlank() || c.code.contains(query.trim(), true) || currencyName(c.code).contains(query.trim(), true) || c.symbol == query.trim() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(query, { query = it }, tr("Search, e.g. dollar or CZK"), icon = "search", bg = p.surface2)
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    if (extra != null && onExtra != null && query.isBlank()) {
                        Row(Modifier.fillMaxWidth().tap { onExtra(); onClose() }.padding(vertical = 12.dp)) {
                            Text(extra, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            if (selected.isEmpty()) Text("✓", color = p.acc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Divider()
                    }
                    shown.forEachIndexed { i, c ->
                        if (i > 0) Divider()
                        val on = c.code in selected
                        Row(
                            Modifier.fillMaxWidth().tap { onPick(c.code); if (!multi) onClose() }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(c.symbol, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 44.dp))
                            Column(Modifier.weight(1f)) {
                                Text(currencyName(c.code), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(c.code, color = p.muted, fontSize = 12.sp)
                            }
                            if (multi) Switch(on) else if (on) Text("✓", color = p.acc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (shown.isEmpty()) Text(tr("No currency found"), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(if (multi) tr("Done") else tr("Cancel")) } }
    )
}

/**
 * Asks for the rate of [code] ("1 € = ? $"), with a Live button. Used when an account, a recurring payment or a
 * trip gets a currency that has no saved rate yet. [onDone] gets the rate, or null when cancelled.
 */
@Composable
fun RateDialog(vm: WalletViewModel, code: String, onDone: (Double?) -> Unit) {
    val p = P
    var text by remember(code) { mutableStateOf(vm.data.settings.rates[code]?.let { rateText(it) } ?: "") }
    val c = Currency.of(code)
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(tr("Rate for %1\$s", curLabel(c))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("How much %1\$s do you get for %2\$s? Amounts in it are converted with this rate. It's saved and used everywhere.", c.code, Money.withSymbol("1")), color = p.muted, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Money.withSymbol("1") + " =", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    InputField(text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("Rate, e.g. 1,08"), numeric = true, modifier = Modifier.weight(1f), bg = p.surface2)
                    Text(c.symbol, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Pill(tr("Get today's rate"), false) { vm.updateRatesNow(code) { got -> got?.get(code)?.let { text = rateText(it) } } }
            }
        },
        confirmButton = { TextButton(onClick = { Money.parseRate(text)?.let { r -> vm.remember { it.copy(settings = it.settings.copy(rates = it.settings.rates + (code to r))) }; onDone(r) } }, enabled = Money.parseRate(text) != null) { Text(tr("Save")) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text(tr("Cancel")) } }
    )
}
