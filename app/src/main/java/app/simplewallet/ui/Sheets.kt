package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Owed
import app.simplewallet.core.Planned
import app.simplewallet.core.SavingsMode
import app.simplewallet.core.Stock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// ---------------- date picking ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    // Month and day names follow the app language, not the phone's.
    val baseCfg = androidx.compose.ui.platform.LocalConfiguration.current
    val cfg = remember(Tr.lang, baseCfg) { android.content.res.Configuration(baseCfg).apply { setLocale(appLocale()) } }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides cfg) {
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButtonSmall(tr("OK"), P.acc) {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), P.muted, onDismiss) }
    ) { DatePicker(state = state) }
    }
}

/** Width of the small label in front of a row of pills, the same in every form. */
val LABEL_W = 72.dp

/** "Today · Yesterday · 3 Dec" pills. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun DateRow(date: LocalDate, today: LocalDate, noDate: Boolean = false, onNoDate: (() -> Unit)? = null, onPick: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("When"), color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(LABEL_W).padding(top = 16.dp))
        androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(tr("Today"), !noDate && date == today) { onPick(today) }
            Pill(tr("Yesterday"), !noDate && date == today.minusDays(1)) { onPick(today.minusDays(1)) }
            val other = !noDate && date != today && date != today.minusDays(1)
            Pill(if (other) dateText(date, today) else tr("Other day"), other) { picking = true }
            if (onNoDate != null) Pill(tr("Later, no date"), noDate) { onNoDate() }
        }
    }
    if (picking) DatePickDialog(date, onPick) { picking = false }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun AccountPills(label: String, accounts: List<Pair<String, String>>, selected: String?, icons: (String) -> String? = { null }, colors: (String) -> Color? = { null }, onPick: (String) -> Unit) {
    // All accounts stay visible: the buttons wrap onto more lines instead of running off the edge.
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(LABEL_W).padding(top = 16.dp))
        androidx.compose.foundation.layout.FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            accounts.forEach { (id, name) -> Pill(name, id == selected, icons(id), colors(id)) { onPick(id) } }
        }
    }
}

// ---------------- planned payment / money owed form ----------------

data class ItemForm(
    val owed: Boolean, val editId: String?, val name: String, val amount: String,
    val accountId: String, val date: LocalDate?, val note: String,
    /** A partial payback being typed in. */
    val part: String = "",
    /** Category picked by hand for a planned payment: null = guess from the name, "" = none (a bill). */
    val cat: String? = null
) {
    companion object {
        fun new(acct: String) = ItemForm(false, null, "", "", acct, null, "")
        fun edit(p: Planned) = ItemForm(false, p.id, p.name, Money.toInput(p.amountCents), p.accountId, p.date, "", cat = p.categoryId ?: "")
        fun edit(o: Owed) = ItemForm(true, o.id, o.name, Money.toInput(o.amountCents), o.accountId, o.expected, o.note)
    }
}

@Composable
fun ItemFormSheet(vm: WalletViewModel, ui: Ui) {
    val f = ui.itemForm
    var picking by remember { mutableStateOf(false) }
    Sheet(f != null, onClose = { ui.itemForm = null }, dim = ui.accountOpen == null && ui.recurringOpen == null) {
        if (f == null) return@Sheet
        val d = vm.data
        SheetHeader(if (f.editId != null) (if (f.owed) tr("Money owed to you") else tr("Planned payment")) else tr("Add"), onClose = { ui.itemForm = null })
        if (f.editId == null) Segmented(listOf(false to tr("I'll pay"), true to tr("I'll get money")), f.owed, { ui.itemForm = f.copy(owed = it) })
        InputField(f.name, { ui.itemForm = f.copy(name = it) }, if (f.owed) tr("Who or what? e.g. Hans") else tr("What for? e.g. Gift for Papa"), icon = "pencil")
        InputField(f.amount, { v -> ui.itemForm = f.copy(amount = v.filter { it.isDigit() || it == ',' || it == '.' }) }, tr("Amount in %1\$s", Money.currency.symbol), icon = "cash", numeric = true)
        AccountPills(if (f.owed) tr("To") else tr("From"), d.accounts.filter { it.kind != AccountKind.DEPOT && (!it.archived || it.id == f.accountId) }.map { it.id to it.name }, f.accountId, { id -> d.accounts.firstOrNull { it.id == id }?.icon }, acctColors(d)) { ui.itemForm = f.copy(accountId = it) }
        if (f.owed) InputField(f.note, { ui.itemForm = f.copy(note = it) }, tr("Note, e.g. Return 1 of 3"), icon = "pencil")
        if (!f.owed) PlannedCategoryRow(d, f.name, f.cat) { ui.itemForm = f.copy(cat = it) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (f.owed) tr("Expected") else tr("When"), color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(LABEL_W))
            Pill(tr("No date"), f.date == null) { ui.itemForm = f.copy(date = null) }
            Pill(f.date?.let { dateText(it, vm.today) } ?: tr("Pick a date"), f.date != null) { picking = true }
        }
        val amt = Money.parse(f.amount)
        val ok = f.name.isNotBlank() && amt != null && amt > 0
        SaveButton(if (f.editId != null) tr("Save") else if (f.owed) tr("Add money owed") else tr("Add planned payment"), ok) {
            val cents = amt ?: return@SaveButton
            vm.update(if (f.editId == null) tr("Added %1\$s", f.name.trim()) else trAs("toast.saved", "Saved")) { data -> saveItem(f, data, cents, vm.today) }
            ui.itemForm = null
        }
        val open = f.editId != null && (if (f.owed) d.owed.any { it.id == f.editId && !it.done } else d.planned.any { it.id == f.editId && !it.done })
        if (open && f.editId != null) {
            // Edits made in the form (amount, account) are saved first, so the booked amount is the one shown.
            val paid = if (f.owed) d.owed.firstOrNull { it.id == f.editId }?.let { vm.ledger.owedPaid(it) } ?: 0L else 0L
            val left = maxOf(0L, (amt ?: 0L) - paid)
            val hide = d.settings.hideAmounts
            if (f.owed && paid > 0) EvenText(maskAmounts(tr("%1\$s of %2\$s paid back so far · %3\$s left", Money.format(paid), Money.format(amt ?: 0), Money.format(left)), hide), color = P.muted, fontSize = 13.sp)
            // 19 Dec pick 6A: a bar and each part paid back (date, account), with Undo.
            val owedItem = if (f.owed) d.owed.firstOrNull { it.id == f.editId } else null
            if (owedItem != null && paid > 0) {
                ProgressBar(if ((amt ?: 0L) > 0) (paid.toFloat() / amt!!).coerceIn(0f, 1f) else 0f, P.pos, P.surface2, height = 8.dp)
                HistoryCard(tr("Paid back")) {
                    vm.ledger.owedPayments(owedItem).forEachIndexed { i, t ->
                        if (i > 0) Divider()
                        HistoryRow(rowDate(t.date, vm.today), vm.ledger.account(t.accountId)?.name ?: "", null, maskAmounts("+" + Money.format(t.amountCents), hide), P.pos,
                            tr("Undo"), { vm.update(tr("Payback taken back")) { Ops.deleteTx(it, t.id) } })
                    }
                }
            }
            val acctName = d.accounts.firstOrNull { it.id == f.accountId }?.name ?: ""
            val money = if (f.owed) "+${Money.format(left)}" else "−${Money.format(amt ?: 0)}"
            // Two looks, chosen in Settings: amount in brackets, or a small second line saying what happens.
            val twoLines = d.settings.paidStyle == app.simplewallet.core.PaidStyle.TWO_LINES
            val main = if (twoLines) (if (f.owed) tr("Received") else tr("Paid")) else maskAmounts(if (f.owed) tr("Received (%1\$s)", money) else tr("Paid (%1\$s)", money), hide)
            val sub = if (!twoLines) null else maskAmounts(if (f.owed) tr("adds %1\$s to %2\$s now", money, acctName) else tr("takes %1\$s off %2\$s now", money, acctName), hide)
            BigButton(main, true, Modifier.fillMaxWidth(), bg = P.accSoft, fg = P.acc, sub = sub) {
                val cents = amt?.takeIf { f.name.isNotBlank() && it > 0 }
                vm.update(if (f.owed) tr("Received %1\$s", f.name) else tr("Paid %1\$s", f.name)) { d0 ->
                    val d1 = if (cents != null) saveItem(f, d0, cents, vm.today) else d0
                    if (f.owed) Ops.settleOwed(d1, f.editId, vm.today) else Ops.payPlanned(d1, f.editId, vm.today)
                }
                ui.itemForm = null
            }
            if (f.owed) {
                // Partial payback: books what came in, the rest stays open.
                val part = Money.parse(f.part)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InputField(f.part, { v -> ui.itemForm = f.copy(part = v.filter { it.isDigit() || it == ',' || it == '.' }) }, tr("Got part of it? %1\$s", Money.currency.symbol), icon = "cash", numeric = true, modifier = Modifier.weight(1f))
                    val okPart = part != null && part > 0 && part < left && amt != null && f.name.isNotBlank()
                    SoftButton(tr("Add part"), bg = if (okPart) P.accSoft else P.surface2, fg = if (okPart) P.acc else P.muted) {
                        if (!okPart || part == null || amt == null) return@SoftButton
                        vm.update(tr("Got +%1\$s from %2\$s · %3\$s left", Money.format(part), f.name.trim(), Money.format(left - part))) { d0 ->
                            Ops.settleOwed(saveItem(f, d0, amt, vm.today), f.editId, vm.today, part)
                        }
                        ui.itemForm = null
                    }
                }
            }
        }
        if (f.editId != null) {
            SoftButton(tr("Delete"), Modifier.fillMaxWidth(), fg = P.warn) {
                // Lent money: deleting the item keeps the lending booked; say so, and how to undo the lending instead.
                val lentItem = f.owed && vm.data.owed.firstOrNull { it.id == f.editId }?.lent == true
                vm.ask(tr("Delete %1\$s?", f.name), if (lentItem) tr("The lent amount stays booked as gone and nothing is expected back. To undo the lending itself, delete the “Lent to” entry instead.") else null, tr("Delete")) {
                    vm.update(tr("%1\$s deleted", f.name)) { if (f.owed) Ops.deleteOwed(it, f.editId) else Ops.deletePlanned(it, f.editId) }
                    ui.itemForm = null
                }
            }
        }
    }
    if (picking && f != null) DatePickDialog(f.date ?: vm.today, { ui.itemForm = ui.itemForm?.copy(date = it) }) { picking = false }
}

/**
 * The category a planned payment gets: the one picked by hand ("" = none, a bill outside the budget),
 * else guessed from its name like on +. With a category it counts as spending once paid.
 */
fun plannedCategory(d: app.simplewallet.core.WalletData, name: String, picked: String?): String? {
    val spend = d.categories.filter { !it.isIncome }
    if (picked != null) return picked.takeIf { id -> spend.any { it.id == id } }
    return app.simplewallet.core.Recognition.guess(name, d.learned, app.simplewallet.core.Cats.guessIds(d, received = false), app.simplewallet.core.Recognition.peopleOf(d))?.categoryId
}

/** Category row for planned payments: guessed from the name until one is picked; "None" makes it a bill. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PlannedCategoryRow(d: app.simplewallet.core.WalletData, name: String, picked: String?, onPick: (String?) -> Unit) {
    val now = plannedCategory(d, name, picked)
    EvenText(if (picked == null && now != null) tr("Category · guessed from the name") else tr("Category (optional)"), color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    CatPills(d, app.simplewallet.core.Cats.spent(d, now), app.simplewallet.core.Cats.spentOff(d, now), now, { id -> onPick(if (now == id && picked != null) null else id) }) {
        Pill(tr("None"), now == null) { onPick("") }
    }
    EvenText(if (now == null) tr("No category: a bill, not counted in the budget.") else tr("Counts in the budget once paid."), color = P.muted, fontSize = 12.sp)
}

/** Adds or saves a planned payment / money owed from the form. */
private fun saveItem(f: ItemForm, data: app.simplewallet.core.WalletData, cents: Long, today: java.time.LocalDate): app.simplewallet.core.WalletData =
                when {
                    f.editId == null && f.owed -> Ops.addOwed(data, f.name, cents, f.accountId, f.note.trim(), today, f.date)
                    f.editId == null -> Ops.addPlanned(data, f.name, cents, f.accountId, f.date, plannedCategory(data, f.name, f.cat))
                    f.owed -> {
                        val old = data.owed.firstOrNull { it.id == f.editId }
                        var nd = data.copy(owed = data.owed.map { if (it.id == f.editId) it.copy(name = f.name.trim(), amountCents = cents, accountId = f.accountId, note = f.note.trim(), expected = f.date,
                            fx = it.fx?.let { x -> if (it.amountCents == cents || it.amountCents <= 0) x else x.copy(cents = Math.round(x.cents.toDouble() * cents / it.amountCents)) }) else it })
                        // Lent money: the lend entry follows the new amount (paybacks keep what really came back).
                        // Through the normal entry update, so an account kept in another currency gets its amount recalculated.
                        if (old != null && old.lent) nd.txs.firstOrNull { t -> t.sourceId == old.id && t.kind == app.simplewallet.core.TxKind.LEND }?.let { t ->
                            val same = t.amountCents == cents && t.accountId == f.accountId
                            nd = Ops.updateTx(nd, t.copy(amountCents = cents, accountId = f.accountId, title = "Lent to ${f.name.trim()}", fx = if (same) t.fx else null, toFx = if (same) t.toFx else null))
                        }
                        nd
                    }
                    else -> data.copy(planned = data.planned.map { if (it.id == f.editId) it.copy(name = f.name.trim(), amountCents = cents, accountId = f.accountId, date = f.date, categoryId = plannedCategory(data, f.name, f.cat),
                        // The field holds what is still open; what was paid already stays paid.
                        totalCents = if (it.totalCents > 0) cents + (it.totalCents - it.amountCents) else 0) else it })
                }

// ---------------- stocks ----------------

data class StockForm(
    val accountId: String, val id: String?, val name: String, val shares: String, val price: String,
    /** Linked listing for search and live prices, e.g. "MSF.DE" on "XETRA". */
    val symbol: String? = null, val exchange: String? = null,
    /** Set when "Pull current price" filled the price; cleared as soon as you type your own. */
    val pulledAt: String? = null,
    /** The stock as it was when the sheet opened, to tell a typed price from an untouched one. */
    val orig: Stock? = null,
    /** What you paid for the shares in total (for the gain); empty = not known. */
    val cost: String = "",
    /** A coin (15 Dec crypto picks) and its short name, e.g. "BTC". */
    val coin: Boolean = false, val ticker: String = ""
)

internal fun stockForm(accountId: String, s: Stock) = StockForm(accountId, s.id, s.name, sharesInput(s.shares), Money.fineInput(s.price), s.symbol, s.exchange, orig = s,
    cost = if (s.costCents > 0) Money.toInput(s.costCents) else "", coin = s.coin, ticker = s.ticker ?: "")

/** Share counts the German way, never as 1.0E-4: 0,0001 · 2,5 · 1.500. Coins go to 8 decimals (0,00012345). */
internal fun sharesText(x: Double): String {
    val bd = java.math.BigDecimal(x).setScale(8, java.math.RoundingMode.HALF_UP).stripTrailingZeros()
    val whole = bd.toBigInteger().toString().reversed().chunked(3).joinToString(".").reversed()
    val frac = bd.remainder(java.math.BigDecimal.ONE).abs().toPlainString().removePrefix("0").removePrefix(".")
    return if (frac.isEmpty() || frac == "0") whole else "$whole,$frac"
}

/** A share count for a typing field: no thousands dots, so "1500" is never read back as 1,5. */
internal fun sharesInput(x: Double): String = sharesText(x).replace(".", "")

/** Reads a share count: "2,5", "1.500,25", "1.500" (thousands) or "0.5". */
internal fun parseShares(t: String): Double? {
    val v = t.trim()
    val plain = when {
        ',' in v -> v.replace(".", "").replace(',', '.')
        // A single dot is a decimal point ("0.125", "2.500" from a broker app; audit RED-107); two or more group thousands.
        Regex("^\\d{1,3}(\\.\\d{3}){2,}$").matches(v) -> v.replace(".", "")
        else -> v
    }
    return plain.toDoubleOrNull()?.takeIf { it.isFinite() }
}

@Composable
fun StockFormSheet(vm: WalletViewModel, ui: Ui) {
    val f = ui.stockForm
    Sheet(f != null, onClose = { ui.stockForm = null }, dim = ui.accountOpen == null && ui.recurringOpen == null) {
        if (f == null) return@Sheet
        val p = P
        val acct = vm.data.accounts.firstOrNull { it.id == f.accountId }
        // Coins (15 Dec pick 3 + note): search and prices unless you type them yourself; in a crypto account only coins come up.
        val mode = app.simplewallet.core.Crypto.mode(vm.data)
        val coinsOnly = acct?.crypto == true
        val live = if (coinsOnly || f.coin) mode != app.simplewallet.core.CryptoMode.OFF else vm.data.settings.liveRates
        val unit = f.ticker.ifBlank { tr("coins") }
        SheetHeader(if (f.id == null) (if (coinsOnly) tr("Add a coin") else tr("Add a stock")) else f.name,
            sub = when {
                f.coin && f.symbol != null && mode == app.simplewallet.core.CryptoMode.AUTO -> tr("Price updates when you open the app")
                f.coin && f.symbol != null && mode == app.simplewallet.core.CryptoMode.TAP -> tr("Price updates when you tap ↻")
                !f.coin && live && f.symbol != null -> tr("Price updates every morning")
                else -> tr("Update the price whenever you like")
            }, onClose = { ui.stockForm = null })
        // Prices are in the depot's own currency (it can differ from the main one, e.g. after switching it).
        val dc = vm.data.accounts.firstOrNull { it.id == f.accountId }?.currency?.let { app.simplewallet.core.Currency.of(it) } ?: Money.currency
        InputField(f.name, { v -> ui.stockForm = ui.stockForm?.copy(name = v, symbol = if (v.isBlank()) null else ui.stockForm?.symbol) }, if (coinsOnly || f.coin) tr("Name, e.g. Bitcoin") else tr("Name, e.g. Microsoft"), icon = if (coinsOnly || f.coin) "coin" else "trend")
        // Suggestions while typing (Settings › Live data). Tapping one links the stock; ignoring them keeps your own name.
        var found by remember { mutableStateOf<List<WalletViewModel.StockFound>?>(null) }
        val query = f.name.trim()
        val searching = live && f.symbol == null && query.length >= 2
        LaunchedEffect(query, searching) {
            found = null
            if (!searching) return@LaunchedEffect
            kotlinx.coroutines.delay(400)
            vm.searchStocks(query, dc.code, coinsOnly) { r -> if (ui.stockForm?.name?.trim() == query) found = r }
        }
        val hits = found
        if (searching && !hits.isNullOrEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(vertical = 4.dp)) {
                hits.forEach { h ->
                    Row(Modifier.fillMaxWidth().tap {
                        ui.stockForm = ui.stockForm?.copy(name = h.hit.name, symbol = h.hit.symbol, exchange = h.hit.exchange, coin = h.hit.coin || coinsOnly,
                            ticker = h.hit.ticker.ifBlank { ui.stockForm?.ticker ?: "" }, price = h.cents?.let { Money.toInput(it) } ?: ui.stockForm?.price ?: "", pulledAt = if (h.cents != null) vm.nowText() else ui.stockForm?.pulledAt)
                        found = null
                    }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.hit.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (h.hit.coin) listOf(h.hit.ticker, tr("Crypto"), if (app.simplewallet.core.StockQuotes.isGecko(h.hit.symbol)) "CoinGecko" else "Yahoo").filter { it.isNotBlank() }.joinToString(" · ")
                                else h.hit.symbol + if (h.hit.exchange.isNotBlank()) " · " + h.hit.exchange else ""), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            h.cents?.let { Text(Money.format(it, c = dc), style = num(14.sp, color = p.text)) }
                            h.quote?.takeIf { it.currency != dc.code }?.let { q ->
                                Text(if (app.simplewallet.core.Currency.known(q.currency)) Money.format(Math.round(q.price * 100), c = app.simplewallet.core.Currency.of(q.currency)) else "${rateText(q.price)} ${q.currency}", color = p.muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
                EvenText(tr("Not listed? Just keep typing your own name."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        if (f.symbol != null) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(f.symbol + (f.exchange?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (live) Text(tr("Change"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap { ui.stockForm = ui.stockForm?.copy(symbol = null, exchange = null) }.padding(horizontal = 8.dp, vertical = 6.dp))
        }
        // Coins: their short name for amounts ("BTC"); typed by hand when the coin isn't linked.
        if ((coinsOnly || f.coin) && f.symbol == null) InputField(f.ticker, { v -> ui.stockForm = ui.stockForm?.copy(ticker = v.filter { it.isLetterOrDigit() }.take(10).uppercase(), coin = true) }, tr("Short name, e.g. BTC"), icon = "grid")
        if (coinsOnly || f.coin) InputField(f.shares, { v -> ui.stockForm = ui.stockForm?.copy(shares = v.filter { it.isDigit() || it == ',' || it == '.' }) }, tr("Amount of %1\$s, e.g. 0,0123", unit), icon = "grid", numeric = true)
        else InputField(f.shares, { v -> ui.stockForm = ui.stockForm?.copy(shares = v.filter { it.isDigit() || it == ',' || it == '.' }) }, tr("Shares, e.g. 3 or 0,5"), icon = "grid", numeric = true)
        InputField(f.price, { v -> ui.stockForm = ui.stockForm?.copy(price = v.filter { it.isDigit() || it == ',' || it == '.' }, pulledAt = null) },
            if (coinsOnly || f.coin) tr("Price per %1\$s in %2\$s", unit, dc.symbol) else tr("Price per share in %1\$s", dc.symbol), icon = "cash", numeric = true)
        if (live) {
            var pulling by remember { mutableStateOf(false) }
            // Always overwrites the price, also one you typed yourself.
            SoftButton(if (pulling) tr("Getting the price…") else "↻  " + tr("Pull current price"), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc) {
                if (pulling) return@SoftButton
                if (f.symbol == null && f.name.isBlank()) { vm.showToast(tr("Type the stock's name first")); return@SoftButton }
                pulling = true
                vm.pullPrice(f.symbol, f.exchange, f.name, dc.code, always = { pulling = false }) { hit, cents ->
                    ui.stockForm = ui.stockForm?.let { cur -> cur.copy(price = Money.toInput(cents), symbol = hit.symbol, exchange = hit.exchange.ifBlank { cur.exchange }, pulledAt = vm.nowText(), name = cur.name.ifBlank { hit.name }) }
                }
            }
            f.pulledAt?.let { at ->
                EvenText(listOfNotNull(f.exchange?.takeIf { it.isNotBlank() }, tr("fetched %1\$s", fetchedText(at))).joinToString(" · "), color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        } else EvenText(if (coinsOnly || f.coin) tr("Coin prices are typed by you. Change it in Settings › Live data.") else tr("Stock search and current prices: Settings › Live data"), color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        InputField(f.cost, { v -> ui.stockForm = ui.stockForm?.copy(cost = v.filter { it.isDigit() || it == ',' || it == '.' }) }, tr("What you paid in total (optional, for your gain)"), icon = "receipt", numeric = true)
        val shares = parseShares(f.shares)
        val fine = Money.parseFine(f.price)
        val price = fine?.let { Math.round(it) }
        val ok = f.name.isNotBlank() && shares != null && shares >= 0 && price != null
        // What the app understood, so a slipped dot or comma shows before saving.
        if (ok) EvenText((if (coinsOnly || f.coin) sharesText(shares!!) + " " + unit else tr("%1\$s shares", sharesText(shares!!))) + " · " + tr("worth %1\$s", Money.format(Math.round(shares * fine!!), c = dc)), color = P.muted, fontSize = 14.sp)
        SaveButton(tr("Save"), ok) {
            val o = f.orig
            // Pulled now: an online price. Untouched: as before. Otherwise typed by you (the next morning price replaces it).
            val (at, typed) = when {
                f.pulledAt != null -> f.pulledAt to false
                o != null && Math.abs(o.price - fine!!) < 1e-6 -> o.priceAt to o.priceTyped
                else -> vm.nowText() to true
            }
            vm.update(tr("%1\$s saved", f.name.trim())) { d ->
                val (id, d1) = if (f.id != null) f.id to d else Ops.newStockId(d)
                // Keeps what the form doesn't show (dividends, alerts, the last day's change).
                val base = f.orig ?: Stock(id, "", 0.0, 0)
                Ops.upsertStock(d1, f.accountId, base.copy(id = id, name = f.name.trim(), shares = shares!!, priceCents = price!!, priceFine = finePart(fine), symbol = f.symbol, exchange = f.exchange?.takeIf { f.symbol != null },
                    priceAt = at, priceTyped = typed, costCents = Money.parse(f.cost)?.coerceAtLeast(0) ?: 0,
                    coin = f.coin || coinsOnly, ticker = f.ticker.ifBlank { null }))
            }
            app.simplewallet.StockPrices.schedule(vm.getApplication<android.app.Application>(), app.simplewallet.core.StockQuotes.autoSymbols(vm.data).isNotEmpty())
            ui.stockForm = null
        }
        if (f.id != null) SoftButton(if (f.coin) tr("Remove coin") else tr("Remove stock"), Modifier.fillMaxWidth(), fg = P.warn) {
            vm.ask(tr("Remove %1\$s?", f.name), null, tr("Remove")) {
                vm.update(tr("%1\$s deleted", f.name)) { Ops.deleteStock(it, f.accountId, f.id) }
                ui.stockForm = null
            }
        }
    }
}

// ---------------- account sheet ----------------


@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AccountSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val id = ui.accountOpen
    var curPick by remember(id) { mutableStateOf(false) }
    var rateFor by remember(id) { mutableStateOf<String?>(null) }
    var feeEdit by remember(id) { mutableStateOf(false) }
    var feeText by remember(id) { mutableStateOf("") }
    Sheet(id != null, onClose = { ui.accountOpen = null }) {
        val d = vm.data
        val l = vm.ledger
        val a = l.account(id) ?: return@Sheet
        val p = P
        val bal = l.shown(a.id)
        val isCard = a.kind == AccountKind.CARD
        SheetHeader(a.name, accountSub(l, a.id, fmt), a.icon, onClose = { ui.accountOpen = null })
        val code = l.curOf(a)
        // Amounts of an account kept in another currency are shown in it.
        fun own(x: Long): String = code?.let { fmt.inCur(x, it) } ?: fmt.big(x)
        val balText = fmt.acctShown(l, a)
        FitLine(balText, num(fitSize(balText, 40.sp, 11), androidx.compose.ui.text.font.FontWeight.Medium, if (bal < 0) p.minus else p.text))
        fmt.acctReal(l, a)?.let { EvenText(tr("Holds %1\$s", it), color = p.muted, fontSize = 14.sp) }
        // A shared account: what the partner set aside in it on their phone is not free here (audit 4 pick 7A).
        val held = l.partnerHeld(a)
        if (held > 0) EvenText(maskAmounts(tr("Free %1\$s · %2\$s set aside %3\$s", fmt.big(l.free(a.id)), partnerName(vm), fmt.big(held)), d.settings.hideAmounts), color = p.muted, fontSize = 13.sp)
        // Everything booked in or out of this account, on its own page.
        if (d.txs.any { it.accountId == a.id || it.toAccountId == a.id }) TextButtonSmall(tr("See entries")) { ui.showEntries(EntryFilter(a.name, accountId = a.id)) }
        if (code != null && d.settings.rates[code] == null) NoRateNote(vm, code, tr("left out of totals until it has one")) { rateFor = code }
        else if (code != null) Text(
            tr("≈ %1\$s at 1 %2\$s = %3\$s %4\$s. Totals and your budget count it like this.", fmt.big(bal), Money.currency.code, d.settings.rates[code]?.let { rateText(it) } ?: "?", code),
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp
        )
        if (!isCard && l.cardDebtOf(a.id) < 0) EvenText(
            tr("%1\$s are on the account. %2\$s of it is owed on your card, so it's already taken off.", fmt.big(l.balance(a.id)), fmt.big(-l.cardDebtOf(a.id))),
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp
        )
        if (isCard) {
            val payers = d.accounts.filter { it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT && !it.archived }
            EvenText(if (bal < 0) tr("You owe %1\$s on this card. It's already taken off %2\$s.", fmt.big(-bal), l.account(a.payFromId)?.name ?: tr("the paying account")) else tr("Nothing owed on this card."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            // 19 Dec pick 7A: what makes up what you owe, newest first, to tick off against the card statement.
            val (lastPay, since) = l.sinceLastPayOff(a.id)
            // What isn't explained by the entries (they were left out of a backup): one line, so the list adds up.
            val before = -bal + since.sumOf { l.effect(it, a.id) }
            if (since.isNotEmpty() || before > 0) {
                var allCard by remember(a.id) { mutableStateOf(false) }
                HistoryCard(lastPay?.let { tr("Since last pay-off (%1\$s)", dateText(it.date, vm.today)) } ?: tr("On the card so far"), if (since.size > 1) tr("%1\$s entries", since.size) else null) {
                    since.take(if (allCard) since.size else 3).forEachIndexed { i, t ->
                        if (i > 0) Divider()
                        TxRowCompact(t, l, fmt, vm.today, hidden = false, showAccount = false) { ui.entry = Entry.Edit(t.id) }
                    }
                    if (since.size > 3) HistoryMore(if (allCard) tr("Show less") else tr("+ %1\$s more · see all %2\$s", since.size - 3, since.size)) { allCard = !allCard }
                    if (before > 0) {
                        if (since.isNotEmpty()) Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            EvenText(tr("%1\$s from before", fmt.small(before)), color = p.muted, fontSize = 14.sp)
                        }
                    }
                }
            }
            AccountPills(tr("Paid from"), payers.map { it.id to it.name }, a.payFromId) { pid -> vm.update { Ops.updateAccount(it, a.copy(payFromId = pid)) } }
            BigButton(if (bal < 0) tr("Pay off card") else tr("Nothing to pay off"), bal < 0 && a.payFromId != null) { ui.entry = Entry.PayCard(a.id) }
            EvenText(tr("Pay off in full by itself each month"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 1, 5, 10, 15, 20, 25, 28).forEach { day ->
                    Pill(if (day == 0) tr("Off") else tr("On the %1\$s", dayOrd(day)), a.payDay == day) {
                        vm.update(if (day == 0) tr("Pay off by hand") else tr("Paid off on the %1\$s each month", dayOrd(day))) { Ops.setPayDay(it, a.id, day, vm.today) }
                    }
                }
            }
        }
        if (bal < 0 && !isCard) EvenText(
            if (a.kind == AccountKind.CASH) tr("Cash can't be below 0. You probably took money from an ATM without logging it: use Move money from your bank, or correct the balance.")
            else tr("This account is below 0. If that's not right, correct the balance."),
            color = p.warn, fontSize = 13.sp, lineHeight = 18.sp
        )

        if (a.kind == AccountKind.DEPOT) {
            // This year's dividends and sales (pick 5A); a crypto account's rewards (15 Dec pick 9A).
            val yr = app.simplewallet.core.Stocks.year(vm.data, a, vm.today.year)
            if (yr.dividendsCents > 0 || yr.soldCents > 0) EvenText(
                (if (a.crypto) tr("This year: rewards %1\$s · sold %2\$s", fmt.small(yr.dividendsCents), fmt.small(yr.soldCents))
                else tr("This year: dividends %1\$s · sold %2\$s", fmt.small(yr.dividendsCents), fmt.small(yr.soldCents))) +
                    // The gain (or loss) on what was sold, after it (pick 6B).
                    (yr.gainCents?.let { g -> " " + tr("(gain %1\$s)", (if (g >= 0) "+" else "−") + fmt.small(kotlin.math.abs(g))) } ?: ""),
                color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp)
            )
            if (!a.crypto) AllowanceCard(vm, a, fmt)
            // German 1-year rule and the 1.000 € limit (pick 10A).
            if (app.simplewallet.core.Crypto.hasCoins(a)) CryptoTaxCard(vm, fmt)
            val dcur = a.currency?.let { app.simplewallet.core.Currency.of(it) } ?: Money.currency
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    // An own wallet holds only coins (pick 2B): no money line.
                    var first = true
                    if (!a.coinsOnly) {
                        first = false
                        Row(Modifier.fillMaxWidth().tap { ui.entry = Entry.SetBalance(a.id) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                EvenText(if (a.crypto) tr("Money on %1\$s", a.name) else tr("Cash in it"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                EvenText(if (a.crypto) tr("Ready to buy · tap to correct") else tr("Not invested · tap to correct"), color = p.muted, fontSize = 13.sp)
                            }
                            Text(fmt.big(l.cashBalance(a.id)), style = num(16.sp, color = p.text))
                        }
                    }
                    val stocksAt = app.simplewallet.core.StockQuotes.lastUpdate(a.copy(stocks = a.stocks.filter { !it.coin }))
                    if (vm.data.settings.liveRates && a.stocks.any { it.symbol != null && !it.coin }) {
                        if (!first) Divider()
                        first = false
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (stocksAt?.take(10) == java.time.LocalDate.now().toString()) p.pos else p.muted))
                            androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                            EvenText(tr("Prices update every morning · last %1\$s", fetchedText(stocksAt)), color = p.muted, fontSize = 13.sp)
                        }
                    }
                    // Coin prices (15 Dec pick 3 note): by themselves, on tap, or typed.
                    if (a.stocks.any { it.coin }) {
                        if (!first) Divider()
                        first = false
                        CoinPricesRow(vm, a)
                    }
                    a.stocks.forEach { s ->
                        if (!first) Divider()
                        first = false
                        Row(Modifier.fillMaxWidth().tap { ui.stockPage = StockRef(a.id, s.id) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                // Gain and this year's dividends (pick 5A); the stock's page opens on tap.
                                val g = app.simplewallet.core.Stocks.gain(s)
                                val dv = app.simplewallet.core.Stocks.dividendsIn(vm.data, s.id, vm.today.year)
                                if (!fmt.hidden && (g != null || dv > 0)) Text(listOfNotNull(
                                    g?.let { (if (it >= 0) "+" else "−") + Money.format(kotlin.math.abs(it), c = dcur) + " (" + (if (it >= 0) "+" else "−") + pct(String.format(appLocale(), "%.1f", kotlin.math.abs(app.simplewallet.core.Stocks.gainPercent(s) ?: 0.0))) + ")" },
                                    dv.takeIf { it > 0 }?.let { if (s.coin) tr("rewards %1\$s", fmt.small(it)) else tr("dividends %1\$s", fmt.small(it)) }
                                ).joinToString(" · "), color = if ((g ?: 0) >= 0) p.pos else p.warn, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                val priceTxt = if (fmt.hidden) Money.withSymbol("••••", dcur) else Money.formatPrice(s.price, dcur)
                                Text(if (s.coin) sharesText(s.shares) + " " + app.simplewallet.core.Crypto.unit(s) + " × " + priceTxt + (s.change24?.let { " · " + signedPct(it) } ?: "")
                                    else tr("%1\$s shares × %2\$s", sharesText(s.shares), priceTxt), color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(fmt.big(s.valueCents), style = num(16.sp, color = p.text))
                        }
                    }
                    if (!first) Divider()
                    Box(Modifier.fillMaxWidth().tap { ui.stockForm = StockForm(a.id, null, "", "", "", coin = a.crypto) }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        EvenText(if (a.crypto) tr("+ Add a coin") else tr("+ Add a stock"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        // Free vs. set aside, and the goals inside this account (mockup 03 A).
        if (a.kind == AccountKind.BANK || a.kind == AccountKind.DEPOT) SetAsidePart(vm, ui, fmt, a)
        if (a.kind == AccountKind.CASH) CashPockets(vm, a, l, fmt, ui)

        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Correct balance"), Modifier.weight(1f)) { ui.entry = Entry.SetBalance(a.id) }
            SoftButton(tr("Move money"), Modifier.weight(1f)) { ui.entry = Entry.New(app.simplewallet.core.TxKind.MOVE, a.id, d.accounts.firstOrNull { it.id != a.id && !it.archived }?.id) }
        }
        // An empty account you no longer use: hidden from lists, its history stays.
        if (!a.archived && Ops.canArchive(d, a.id, vm.today)) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap {
            vm.update(tr("%1\$s archived · history kept", a.name)) { Ops.setArchived(it, a.id, true) }
            ui.accountOpen = null
        }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                EvenText(tr("Archive account"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                EvenText(tr("Hidden from lists; history kept; bring it back in Settings › Accounts"), color = p.muted, fontSize = 12.sp)
            }
            LineIcon("chevron", p.muted, 16.dp)
        }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ToggleRow(tr("Show on Home"), tr("Off: hidden from the Home screen, still counted in the total"), a.showOnHome, {
                    vm.update { Ops.updateAccount(it, a.copy(showOnHome = !a.showOnHome)) }
                })
                if (a.kind != AccountKind.DEPOT) {
                    Divider()
                    val empty = d.txs.none { it.accountId == a.id || it.toAccountId == a.id }
                    NavRow(tr("Currency"), curLabel(code ?: Money.currency.code),
                        sub = if (empty) tr("For money kept in another currency, e.g. dollar cash") else tr("Can only be changed while the account has no entries")) {
                        if (empty) curPick = true else vm.showToast(tr("Can only be changed while the account has no entries"))
                    }
                }
                if (a.kind == AccountKind.BANK || a.kind == AccountKind.CARD) {
                    Divider()
                    NavRow(tr("Fee on other currencies"), if (a.feePercent > 0) pct(rateText(a.feePercent)) else tr("None"),
                        sub = tr("What your bank or card adds when you pay in another currency")) { feeText = if (a.feePercent > 0) rateText(a.feePercent) else ""; feeEdit = true }
                }
            }
        }
        if (curPick) CurrencyListDialog(tr("Currency of %1\$s", a.name), setOf(code ?: Money.currency.code), multi = false, first = listOf(Money.currency.code) + d.settings.currencies.sorted(), onPick = { c ->
            val newCur = c.takeIf { it != Money.currency.code }
            vm.update(tr("%1\$s is now in %2\$s · correct the balance if needed", a.name, c)) { Ops.updateAccount(it, a.copy(currency = newCur)) }
            if (newCur != null && d.settings.rates[newCur] == null) rateFor = newCur
        }, onClose = { curPick = false })
        rateFor?.let { rc -> RateDialog(vm, rc) { rateFor = null } }
        if (feeEdit) androidx.compose.material3.AlertDialog(
            onDismissRequest = { feeEdit = false },
            title = { EvenText(tr("Fee on other currencies")) },
            text = {
                Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EvenText(tr("Many bank cards add 1 to 2 %% when you pay in another currency. It's added to what you pay in other currencies from %1\$s, unless you type what the bank charged. 0 = no fee.", a.name), color = p.muted, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InputField(feeText, { v -> feeText = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("e.g. 1,75"), numeric = true, modifier = Modifier.weight(1f), bg = p.surface2)
                        Text("%", color = p.text, fontSize = 15.sp)
                    }
                }
            },
            confirmButton = { TextButtonSmall(tr("Save"), P.acc) {
                val v = feeText.trim().replace(',', '.').ifEmpty { "0" }.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..20.0 }
                if (v != null) { vm.update(if (v > 0) tr("Fee set") else tr("No fee")) { Ops.updateAccount(it, a.copy(feePercent = v)) }; feeEdit = false }
            } },
            dismissButton = { TextButtonSmall(tr("Cancel"), P.muted) { feeEdit = false } },
            containerColor = P.surface
        )
    }
}

// ---------------- manage accounts ----------------

@Composable
fun AccountsScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    var renaming by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf(AccountKind.BANK) }
    // Crypto (15 Dec picks 1C + 2B): a depot with coins; an exchange holds money and coins, your own wallet only coins.
    var newCrypto by remember { mutableStateOf(false) }
    var newOwn by remember { mutableStateOf(false) }
    var newBal by remember { mutableStateOf("") }
    var newCur by remember { mutableStateOf<String?>(null) }
    var newCurPick by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(tr("Accounts")) { ui.page = null }
        EvenText(tr("Tap an account to rename it, use it for new entries, or remove it. Use the arrows to sort: Home shows them in this order."), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val live = d.accounts.filter { !it.archived }
                live.forEachIndexed { i, a ->
                    if (i > 0) Divider()
                    if (renaming == a.id) {
                        var name by remember(a.id) { mutableStateOf(a.name) }
                        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            InputField(name, { name = it }, tr("Account name"), bg = p.surface2)
                            ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoftButton(tr("Cancel"), Modifier.weight(1f)) { renaming = null }
                                SoftButton(tr("Save name"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) {
                                    if (name.isNotBlank()) vm.update { Ops.updateAccount(it, a.copy(name = name.trim())) }
                                    renaming = null
                                }
                            }
                            ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (a.id != d.settings.defaultAccountId) SoftButton(tr("Make default"), Modifier.weight(1f)) {
                                    vm.update(tr("New entries use %1\$s", a.name)) { it.copy(settings = it.settings.copy(defaultAccountId = a.id)) }; renaming = null
                                }
                                if (!Ops.canDeleteAccount(d, a.id) && Ops.canArchive(d, a.id, vm.today)) SoftButton(tr("Archive"), Modifier.weight(1f)) {
                                    vm.update(tr("%1\$s archived · history kept", a.name)) { Ops.setArchived(it, a.id, true) }; renaming = null
                                }
                                if (Ops.canDeleteAccount(d, a.id)) SoftButton(tr("Remove"), Modifier.weight(1f), fg = p.warn) {
                                    vm.ask(tr("Remove %1\$s?", a.name), null, tr("Remove")) { vm.update(tr("%1\$s deleted", a.name)) { Ops.deleteAccount(it, a.id) }; renaming = null }
                                }
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().tap { renaming = a.id }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Chip(a.icon, p.accSoft, p.acc)
                            Column(Modifier.weight(1f)) {
                                Text(a.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Text(when (a.kind) { AccountKind.BANK -> tr("Bank account"); AccountKind.CASH -> tr("Cash"); AccountKind.DEPOT -> if (a.crypto && a.coinsOnly) tr("Own crypto wallet") else if (a.crypto) tr("Crypto (money + coins)") else tr("Depot (cash + stocks)"); AccountKind.CARD -> tr("Credit card") } + if (a.id == d.settings.defaultAccountId) tr(" · used for new entries") else "", color = p.muted, fontSize = 13.sp)
                            }
                            // An empty space stands in for a missing arrow, so the arrows stay in two straight columns.
                            if (i > 0) IconButtonBox("up", tr("Move %1\$s up", a.name), bg = p.surface2, size = 36.dp) { vm.update { Ops.moveAccount(it, a.id, -1) } }
                            else Spacer(Modifier.size(48.dp))
                            if (i < live.lastIndex) IconButtonBox("down", tr("Move %1\$s down", a.name), bg = p.surface2, size = 36.dp) { vm.update { Ops.moveAccount(it, a.id, 1) } }
                            else Spacer(Modifier.size(48.dp))
                        }
                    }
                }
            }
        }
        EvenText(tr("Accounts with entries can't be removed, so your history stays right. An empty one can be archived instead."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        val archived = d.accounts.filter { it.archived }
        if (archived.isNotEmpty()) {
            SectionLabel(tr("Archived"))
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    archived.forEachIndexed { i, a ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Chip(a.icon, p.surface2, p.muted)
                            Column(Modifier.weight(1f)) {
                                Text(a.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                EvenText(tr("Hidden from lists · history kept"), color = p.muted, fontSize = 13.sp)
                            }
                            TextButtonSmall(tr("Bring back"), p.acc) { vm.update(tr("%1\$s is back", a.name)) { Ops.setArchived(it, a.id, false) } }
                        }
                    }
                }
            }
        }
        SectionLabel(tr("Add an account"))
        Card {
            InputField(newName, { newName = it }, tr("Name, e.g. Savings"), bg = p.surface2)
            Gap(10.dp)
            Segmented(listOf("B" to tr("Bank"), "C" to tr("Cash"), "D" to tr("Depot"), "K" to tr("Card"), "X" to tr("Crypto")),
                if (newCrypto) "X" else when (newKind) { AccountKind.CASH -> "C"; AccountKind.DEPOT -> "D"; AccountKind.CARD -> "K"; else -> "B" },
                { k -> newCrypto = k == "X"; newKind = when (k) { "C" -> AccountKind.CASH; "D", "X" -> AccountKind.DEPOT; "K" -> AccountKind.CARD; else -> AccountKind.BANK } }, fitLabels = true)
            if (newCrypto) {
                Gap(10.dp)
                Segmented(listOf(false to tr("Exchange · %1\$s + coins", Money.currency.symbol), true to tr("Own wallet · coins only")), newOwn, { newOwn = it }, fontSize = 12.sp, fitLabels = true)
                EvenText(if (newOwn) tr("Add your coins after this. Nothing connects to the wallet; no keys or seed phrase are ever asked for.")
                    else tr("Money on the exchange plus your coins. Add the coins after this; nothing logs in to the exchange."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp))
            }
            Gap(10.dp)
            // Balance and currency in one go (afterwards the currency is fixed once the account has entries).
            val curNow = newCur ?: d.settings.currency
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!(newCrypto && newOwn)) InputField(newBal, { v -> newBal = v.filter { it.isDigit() || it == ',' || it == '.' } }, if (newKind == AccountKind.CARD) tr("Owed now") else if (newCrypto) tr("Money on it now") else tr("Balance now"), numeric = true, modifier = Modifier.weight(1f), bg = p.surface2)
                else Spacer(Modifier.weight(1f))
                Pill(curLabel(curNow) + " ›", false) { newCurPick = true }
            }
            if (newCurPick) CurrencyListDialog(tr("Currency"), setOf(curNow), multi = false, onPick = { newCur = it; newCurPick = false }, onClose = { newCurPick = false }, first = (d.settings.currencies + d.settings.currency).sorted())
            Gap(10.dp)
            BigButton(tr("Add account")) {
                val crypto = newCrypto && newKind == AccountKind.DEPOT
                val own = crypto && newOwn
                val kindName = if (crypto) (if (own) tr("Wallet") else tr("Crypto")) else when (newKind) { AccountKind.BANK -> if (Tr.lang == app.simplewallet.core.Lang.DE) "Konto" else tr("Bank account"); AccountKind.CASH -> tr("Cash"); AccountKind.DEPOT -> tr("Stocks"); AccountKind.CARD -> tr("Credit card") }
                // Plain name for the first of a kind; numbers once there are two ("Stocks" becomes "Stocks 1").
                fun same(a: app.simplewallet.core.Account) = a.kind == newKind && a.crypto == crypto && (!crypto || a.coinsOnly == own)
                val sameKind = d.accounts.count { same(it) }
                val auto = newName.isBlank()
                if (auto) newName = if (sameKind == 0) kindName else "${kindName} ${sameKind + 1}"
                val renameFirst = auto && sameKind == 1 && d.accounts.firstOrNull { same(it) }?.name == kindName
                val savings = when (newKind) { AccountKind.DEPOT, AccountKind.CARD -> SavingsMode.NONE; else -> SavingsMode.PART }
                val firstId = d.accounts.firstOrNull { same(it) }?.id
                val bal = if (own) 0L else Money.parse(newBal)?.let { if (newKind == AccountKind.CARD) -kotlin.math.abs(it) else it } ?: 0L
                val cur = newCur
                vm.update(tr("Added %1\$s", newName.trim())) { dd ->
                    val renamed = if (renameFirst && firstId != null) dd.copy(accounts = dd.accounts.map { if (it.id == firstId) it.copy(name = "${kindName} 1") else it }) else dd
                    val added = Ops.addAccount(renamed, newName, newKind, savings, cur)
                    added.copy(accounts = added.accounts.mapIndexed { i, a -> if (i == added.accounts.lastIndex) a.copy(openingCents = bal, crypto = crypto, coinsOnly = own) else a })
                }
                newName = ""; newBal = ""; newCur = null; newCrypto = false; newOwn = false
            }
        }
    }
}

@Composable
fun PageHeader(title: String, trailing: (@Composable () -> Unit)? = null, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButtonBox("back", tr("Back"), onClick = onBack)
        EvenText(title, Modifier.weight(1f), color = P.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        trailing?.invoke()
    }
}

/** Colours for account icons on chips when "Coloured account icons" is on; otherwise none (grey). */
@Composable
fun acctColors(d: app.simplewallet.core.WalletData): (String) -> Color? {
    val p = P
    return if (d.settings.colorAcctIcons) { id -> p.accountColor(d, id) } else { _ -> null }
}

/** A category's icon colour on chips when "Coloured category icons" is on; otherwise none (grey). */
@Composable
fun catColor(d: app.simplewallet.core.WalletData, c: app.simplewallet.core.Category): Color? = if (d.settings.colorCatIcons) P.cat(c.color) else null

/**
 * The tax-free allowance (Sparerpauschbetrag, pick 5A): how much of it this year's dividends, interest and gains
 * from sales used. Tap to change the amount (2.000 € for a couple, 0 hides it). Outside Germany only a
 * "+ Tax-free amount" link until the user types their own (15 Dec pick 2A).
 */
@Composable
private fun AllowanceCard(vm: WalletViewModel, a: app.simplewallet.core.Account, fmt: Fmt) {
    val p = P
    val al = app.simplewallet.core.Stocks.allowanceUsed(vm.data, a, vm.today.year)
    var edit by remember(a.id) { mutableStateOf(false) }
    var text by remember(a.id) { mutableStateOf("") }
    val german = app.simplewallet.core.Region.germanRules(vm.data.settings)
    if (al.limitCents <= 0 && !edit) {
        // Outside Germany there is no bar until the user adds their own amount (15 Dec pick 2A).
        if (!german && a.allowanceCents == null) EvenText(tr("+ Tax-free amount"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).tap { text = ""; edit = true }.padding(horizontal = 4.dp, vertical = 6.dp))
        if (!edit) return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { if (!edit) { text = Money.toInput(al.limitCents); edit = true } }
        .padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(if (german) tr("Tax-free allowance") else tr("Tax-free amount"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(fmt.small(al.usedCents) + " / " + fmt.small(al.limitCents), style = num(14.sp, FontWeight.SemiBold, if (al.usedCents > al.limitCents) p.warn else p.text), maxLines = 1, softWrap = false)
        }
        if (al.limitCents > 0) ProgressBar((al.usedCents.toFloat() / al.limitCents).coerceIn(0f, 1f), if (al.usedCents > al.limitCents) p.warn else p.acc, p.track)
        EvenText(tr("Dividends and interest %1\$s · gains %2\$s", fmt.small(al.dividendsCents), fmt.small(al.gainsCents)) +
            if (al.usedCents > al.limitCents) " · " + tr("%1\$s above it is taxed", fmt.small(al.usedCents - al.limitCents)) else "", color = p.muted, fontSize = 12.sp)
        if (edit) {
            InputField(text, { v -> text = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, tr("Allowance per year, e.g. 1000"), icon = "cash", numeric = true)
            EvenText(if (german) tr("1.000 € alone, 2.000 € for a married couple. 0 hides this.") else tr("Your country's yearly tax-free amount for dividends, interest and gains, if it has one. 0 hides this."), color = p.muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("Cancel"), Modifier.weight(1f)) { edit = false }
                SoftButton(tr("Save"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) {
                    val c = Money.parse(text) ?: 0L
                    vm.update(tr("Saved")) { d -> app.simplewallet.core.Ops.updateAccount(d, a.copy(allowanceCents = c.coerceAtLeast(0))) }
                    edit = false
                }
            }
        }
    }
}
