package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.draw.clip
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

fun currencyName(code: String): String = when (Tr.lang) {
    Lang.EN -> NAMES[code]?.first
    Lang.DE -> NAMES[code]?.second
    // Other languages: Java's own name ("dólar estadounidense"), first letter up (15 Dec pick 13A).
    else -> runCatching { java.util.Currency.getInstance(code).getDisplayName(appLocale()) }.getOrNull()?.replaceFirstChar { it.uppercase(appLocale()) }
} ?: NAMES[code]?.first ?: code

fun curLabel(c: CurrencyInfo): String = Currency.label(c)
fun curLabel(code: String): String = Currency.label(Currency.of(code))

/** A rate as text, "1,0825" or "1.0825" like the other amounts; [Money.parseRate] reads both. */
fun rateText(r: Double): String =
    java.math.BigDecimal(r).round(java.math.MathContext(6)).setScale(minOf(6, maxOf(2, java.math.BigDecimal(r).round(java.math.MathContext(6)).scale())), java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString().replace('.', Money.currency.decimal)

/** An amount in [code], hidden like other amounts when "Hide amounts" is on. */
fun Fmt.inCur(cents: Long, code: String?): String {
    val c = code?.let { Currency.of(it) } ?: Money.currency
    return if (hidden) Money.withSymbol("••••", c) else Money.format(cents, c = c)
}

/** An account's balance as shown on tiles and lists: in its own currency when it is kept in another one. */
fun Fmt.acctShown(l: app.simplewallet.core.Ledger, a: app.simplewallet.core.Account): String {
    val code = l.curOf(a)
    // Showing amounts in another currency: the account's balance in it (exact when the account is kept in it).
    if (showing) return if (code == view?.code) inCur(l.nativeShown(a.id), code) else big(l.shown(a.id))
    return code?.let { inCur(l.nativeShown(a.id), it) } ?: big(l.shown(a.id))
}

/** What the account really holds, small under the shown amount; null when that is already what's shown. */
fun Fmt.acctReal(l: app.simplewallet.core.Ledger, a: app.simplewallet.core.Account): String? {
    if (!showing) return null
    val code = l.curOf(a) ?: Money.currency.code
    return if (code == view?.code) null else inCur(l.nativeShown(a.id), code)
}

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
                            // In a list you edit, each currency is added with + and taken off with −.
                            if (multi) EvenText(if (on) tr("− Remove") else tr("+ Add"), color = if (on) p.warn else p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(if (on) p.warnSoft else p.accSoft).padding(horizontal = 12.dp, vertical = 6.dp))
                            else if (on) Text("✓", color = p.acc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (shown.isEmpty()) EvenText(tr("No currency found"), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = { TextButtonSmall(if (multi) tr("Done") else tr("Cancel"), if (multi) P.acc else P.muted, onClose) },
        containerColor = P.surface
    )
}

/**
 * Asks for the rate of [code] ("1 € = ? $", or flipped), with a Live button and the "keep my rate" pin. Used on the
 * rates page and when an account, recurring payment or trip gets a currency without a rate. [onDone] gets the rate,
 * or null when cancelled.
 */
@Composable
fun RateDialog(vm: WalletViewModel, code: String, onDone: (Double?) -> Unit) {
    val p = P
    val s = vm.data.settings
    var flip by remember(code) { mutableStateOf(false) }
    var text by remember(code) { mutableStateOf(s.rates[code]?.let { rateText(it) } ?: "") }
    var pin by remember(code) { mutableStateOf(code in s.pinnedRates) }
    val c = Currency.of(code)
    val rate = Money.parseRate(text)?.let { if (flip) 1.0 / it else it }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { EvenText(tr("Rate for %1\$s", curLabel(c))) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EvenText(tr("How much %1\$s do you get for %2\$s? Amounts in it are converted with this rate. It's saved and used everywhere.", c.code, Money.withSymbol("1")), color = p.muted, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((if (flip) Money.withSymbol("1", c) else Money.withSymbol("1")) + " =", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    InputField(text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("Rate, e.g. 1,08"), numeric = true, modifier = Modifier.weight(1f), bg = p.surface2)
                    Text(if (flip) Money.currency.symbol else c.symbol, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Pill("⇄", flip) { text = Money.parseRate(text)?.let { rateText(1.0 / it) } ?: text; flip = !flip }
                }
                Pill(tr("Get today's rate"), false) { vm.updateRatesNow(code) { got -> got?.get(code)?.let { text = rateText(if (flip) 1.0 / it else it) } } }
                ToggleRow(tr("Keep my rate"), tr("Live rates won't replace it"), pin, { pin = !pin })
            }
        },
        confirmButton = { TextButtonSmall(tr("Save"), if (rate != null) P.acc else P.muted) { rate?.let { r -> vm.remember { app.simplewallet.core.Ops.setRate(it, code, r, vm.nowText(), pin) }; onDone(r) } } },
        dismissButton = { TextButtonSmall(tr("Cancel"), P.muted) { onDone(null) } },
        containerColor = P.surface
    )
}

/** Orange note for a currency without a rate, with buttons to type one or fetch today's. */
@Composable
fun NoRateNote(vm: WalletViewModel, code: String, extra: String? = null, onType: () -> Unit) {
    val p = P
    Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(p.warnSoft).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EvenText("⚠ " + tr("No rate for %1\$s yet", curLabel(code)) + (extra?.let { " · $it" } ?: ""), color = p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(tr("Type rate"), false) { onType() }
            Pill(tr("Get live rate"), false) { vm.updateRatesNow(code) }
        }
    }
}

/** Settings › Exchange rates: every currency in use with its rate, where it came from, and Edit. */
@Composable
fun RatesScreen(vm: WalletViewModel, ui: Ui) {
    val p = P
    val d = vm.data
    val s = d.settings
    var editing by remember { mutableStateOf<String?>(null) }
    val used = ((if (s.multiCurrency) s.currencies else emptySet()) + d.accounts.mapNotNull { it.currency } + d.recurring.mapNotNull { it.currency } + listOfNotNull(s.tripCurrency) + s.rates.keys)
        .filter { it != s.currency && Currency.known(it) }.distinct().sortedBy { if (s.rates[it] == null) "0$it" else "1" + currencyName(it) }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(tr("Exchange rates")) { ui.page = null }
        EvenText(tr("How much of each currency one %1\$s buys. Tap one to type your own rate.", Money.currency.code), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (used.isEmpty()) EvenText(tr("No other currencies in use yet."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp))
                used.forEachIndexed { i, code ->
                    if (i > 0) Divider()
                    val r = s.rates[code]
                    val src = when {
                        r == null -> tr("No rate yet")
                        code in s.ratesTyped -> (if (code in s.pinnedRates) "📌 " else "") + tr("Typed by you %1\$s", fetchedText(s.ratesTyped[code])) + if (code in s.pinnedRates) tr(" · kept") else ""
                        else -> tr("Fetched %1\$s", fetchedText(s.ratesFetched))
                    }
                    Row(Modifier.fillMaxWidth().tap { editing = code }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(curLabel(code) + " · " + currencyName(code), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Text(src, color = if (r == null) p.warn else p.muted, fontSize = 12.sp)
                        }
                        Text(r?.let { Money.withSymbol("1") + " = " + rateText(it) + " " + Currency.of(code).symbol } ?: "–", style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
                        EvenText(tr("Edit"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                NavRow(tr("Update rates now"), sub = tr("Last fetched %1\$s · tap to get them again", fetchedText(s.ratesFetched)) + (if (s.pinnedRates.isNotEmpty()) "\n" + tr("Rates you keep stay as you typed them") else "")) { vm.updateRatesNow() }
            }
        }
    }
    editing?.let { c -> RateDialog(vm, c) { editing = null } }
}

/** Chips in a single row: as many as fit, then a "+N" chip for the rest. No "+N" when all fit. */
@Composable
fun OneRowChips(count: Int, chip: @Composable (Int) -> Unit, more: @Composable (Int) -> Unit) {
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    androidx.compose.ui.layout.SubcomposeLayout(Modifier.fillMaxWidth()) { c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val chips = (0 until count).map { i -> subcompose("c$i") { chip(i) }.map { it.measure(loose) } }
        val widths = chips.map { ps -> ps.maxOfOrNull { it.width } ?: 0 }
        fun widthOf(k: Int) = widths.take(k).sum() + gap * maxOf(0, k - 1)
        var shown = count
        var morePl: List<androidx.compose.ui.layout.Placeable> = emptyList()
        if (widthOf(count) > c.maxWidth) {
            // Leave room for "+N" (measured with the widest N we could show).
            val probe = subcompose("probe") { more(count) }.map { it.measure(loose) }
            val mw = probe.maxOfOrNull { it.width } ?: 0
            shown = (count - 1 downTo 1).firstOrNull { k -> widthOf(k) + gap + mw <= c.maxWidth } ?: 1
            morePl = subcompose("more") { more(count - shown) }.map { it.measure(loose) }
        }
        val all = chips.take(shown) + listOfNotNull(morePl.takeIf { it.isNotEmpty() })
        val h = all.maxOfOrNull { ps -> ps.maxOfOrNull { it.height } ?: 0 } ?: 0
        layout(c.maxWidth, h) {
            var x = 0
            all.forEach { ps -> ps.forEach { it.place(x, (h - it.height) / 2) }; x += (ps.maxOfOrNull { it.width } ?: 0) + gap }
        }
    }
}

/** A short list of the currencies you picked; tapping one hands it on. */
@Composable
fun PickedListDialog(title: String, codes: List<String>, checked: Set<String>, onPick: (String) -> Unit, onClose: () -> Unit) {
    val p = P
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                codes.forEachIndexed { i, code ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().tap { onPick(code); onClose() }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Currency.of(code).symbol, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 44.dp))
                        Column(Modifier.weight(1f)) {
                            Text(currencyName(code), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(code, color = p.muted, fontSize = 12.sp)
                        }
                        if (code in checked) Text("✓", color = p.acc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = { TextButtonSmall(tr("Close"), P.acc, onClose) },
        containerColor = P.surface
    )
}
