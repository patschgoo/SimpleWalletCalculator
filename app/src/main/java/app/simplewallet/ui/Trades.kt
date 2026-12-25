package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Cash
import app.simplewallet.core.CurrencyInfo
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Stock
import app.simplewallet.core.Stocks
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import kotlin.math.abs

/** A stock's own page (pick 4C): which depot and stock. */
data class StockRef(val accountId: String, val stockId: String)

enum class TradeKind { BUY, SELL, DIVIDEND, SPLIT, SEND, SWAP, REWARD, ALERT }

/**
 * The Buy, Sell or Dividend sheet. [total] is what arrived on a sale (prefilled from shares × price until typed);
 * [priceAt] when the price is from and [live] whether it was just fetched.
 */
data class TradeForm(
    val kind: TradeKind, val accountId: String, val stockId: String,
    val shares: String = "", val price: String = "", val total: String = "", val totalTyped: Boolean = false,
    val fee: String = "", val tax: String = "", val more: Boolean = false,
    val into: String? = null, val pickInto: Boolean = false,
    val priceAt: String? = null, val live: Boolean = false, val topUp: Boolean = false,
    /** Dividend: buy more of the stock with it (pick 3A). Split: how many shares one old share becomes (pick 4A). */
    val reinvest: Boolean = false, val ratio: String = "",
    /** Coins (15 Dec picks 6A 7A 8A 14A): fee in coins; Send to one of your accounts or to someone else (with a name); Swap's coin and amount; alert prices. */
    val feeCoin: Boolean = false, val toAcct: String? = null, val toOther: Boolean = false, val title: String = "",
    val getId: String? = null, val getCoins: String = "", val alertUp: String = "", val alertDown: String = "",
    /** The day it happened; null: today (25 Dec pick 73 A). */
    val day: java.time.LocalDate? = null
)

/** "0,0123 BTC". */
internal fun coinAmt(s: Stock, x: Double): String = sharesText(x) + " " + app.simplewallet.core.Crypto.unit(s)

/** Where a depot's money sits: "Cash in depot", or "Money on Bitpanda" for a crypto account. */
internal fun cashName(a: Account): String = if (a.crypto) tr("Money on %1\$s", a.name) else tr("Cash in depot")

/** The Dividend sheet filled in from the dividend expected from last year (pick 2A): what arrives, and the guessed tax. */
internal fun expectedForm(a: Account, s: Stock, e: Stocks.Expected) = tradeForm(TradeKind.DIVIDEND, a, s, Money.toInput(e.netCents))
    .copy(tax = if (e.taxCents > 0) Money.toInput(e.taxCents) else "", more = e.taxCents > 0)

/** "1:4" for a split where one share became 4, "4:1" for a reverse split. */
internal fun splitText(r: Double): String {
    fun n(x: Double) = if (abs(x - Math.round(x)) < 1e-9) Math.round(x).toString() else String.format(appLocale(), "%.2f", x).trimEnd('0').trimEnd(',', '.')
    return if (r >= 1) "1:" + n(r) else n(1 / r) + ":1"
}

/** A ratio typed as "4", "1:4", "4:1" or "0,25": how many shares one old share becomes. */
internal fun parseRatio(t: String): Double? {
    val x = t.trim().replace(',', '.')
    if (':' in x) {
        val (a, b) = x.split(':', limit = 2).map { it.trim().toDoubleOrNull() ?: return null }
        return if (a > 0 && b > 0) b / a else null
    }
    return x.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
}

internal fun tradeForm(kind: TradeKind, a: Account, s: Stock, total: String = "") = TradeForm(
    kind, a.id, s.id, price = if (s.price > 0) Money.fineInput(s.price) else "", total = total, totalTyped = total.isNotEmpty(),
    priceAt = s.priceAt, into = a.id
)

/** The price when it has parts of a cent (0,1249 € = 12.49), else null. */
internal fun finePart(price: Double?): Double? = price?.takeIf { it != Math.rint(it) }

private fun depotCur(a: Account): CurrencyInfo = Cash.currencyOf(a)

/** "Sold 5 × Apple", "Bought 10 × Apple", "Dividend · Apple": names for linked entries. */
fun tradeName(t: Tx, l: app.simplewallet.core.Ledger): String? {
    val r = t.trade ?: return null
    val name = l.data.accounts.flatMap { it.stocks }.firstOrNull { it.id == r.stockId }?.name ?: t.title
    val s = l.data.accounts.flatMap { it.stocks }.firstOrNull { it.id == r.stockId }
    // Coins (15 Dec crypto picks).
    if (s != null && s.coin) return when {
        r.move == "send" -> tr("Sent %1\$s", coinAmt(s, -r.shares - r.feeCoins))
        r.move == "recv" -> tr("Received %1\$s", coinAmt(s, r.shares))
        r.move == "gift" -> tr("Sent %1\$s · %2\$s", coinAmt(s, -r.shares - r.feeCoins), t.title)
        r.move == "swap" -> tr("Swapped %1\$s", coinAmt(s, -r.shares))
        r.move == "swapin" -> tr("Got %1\$s by swap", coinAmt(s, r.shares))
        r.move == "reward" -> tr("Reward %1\$s", if (t.kind == TxKind.IN) name else coinAmt(s, r.shares))
        t.kind == TxKind.TRADE && r.shares < 0 -> tr("Sold %1\$s", coinAmt(s, -r.shares))
        t.kind == TxKind.TRADE -> tr("Bought %1\$s", coinAmt(s, r.shares))
        else -> null
    }
    return when {
        t.kind == TxKind.TRADE && r.split > 0 -> tr("Split %1\$s · %2\$s", splitText(r.split), name)
        t.kind == TxKind.TRADE && r.shares < 0 -> tr("Sold %1\$s × %2\$s", sharesText(-r.shares), name)
        t.kind == TxKind.TRADE -> tr("Bought %1\$s × %2\$s", sharesText(r.shares), name)
        t.kind == TxKind.IN -> tr("Dividend · %1\$s", name)
        else -> null
    }
}

/** The stock's page: value, gain, Buy · Sell · Dividend, and its history. */
@Composable
fun StockPageSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val ref = ui.stockPage
    val d = vm.data
    val a = ref?.let { Stocks.depot(d, it.accountId) }
    val s = a?.stocks?.firstOrNull { it.id == ref.stockId }
    Sheet(ref != null && s != null, onClose = { ui.stockPage = null }, dim = ui.accountOpen == null) {
        if (a == null || s == null) return@Sheet
        // A coin has its own page (15 Dec pick 5A).
        if (s.coin) { CoinPage(vm, ui, fmt, a, s); return@Sheet }
        val p = P
        val dc = depotCur(a)
        fun money(c: Long) = if (fmt.hidden) Money.withSymbol("••••", dc) else Money.format(c, c = dc)
        var menu by remember(s.id) { mutableStateOf(false) }
        SheetHeader(s.name, sub = tr("%1\$s · %2\$s shares × %3\$s", a.name, sharesText(s.shares), if (fmt.hidden) money(0) else Money.formatPrice(s.price, dc)), icon = "trend", onClose = { ui.stockPage = null }) {
            // ⋮: Split (pick 4A) and Correct shares by hand.
            Box {
                Box(Modifier.touch48().size(48.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).tap { menu = true }.semanticsLabel(tr("More")), contentAlignment = Alignment.Center) {
                    Text("⋮", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(p.surface2)) {
                    DropdownMenuItem(text = { Text(tr("Stock split"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }, onClick = {
                        menu = false
                        if (s.shares > 0) ui.trade = tradeForm(TradeKind.SPLIT, a, s).copy(ratio = "") else vm.showToast(tr("You hold no shares of %1\$s", s.name))
                    })
                    DropdownMenuItem(text = { Text(tr("Correct shares by hand"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }, onClick = { menu = false; ui.stockForm = stockForm(a.id, s) })
                }
            }
        }
        Text(money(s.valueCents), style = num(34.sp, FontWeight.Medium, p.text))
        val g = Stocks.gain(s)
        if (g != null) {
            val pc = Stocks.gainPercent(s) ?: 0.0
            Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Bought for %1\$s · avg %2\$s", money(s.costCents), money(Stocks.avgPrice(s) ?: 0)) + " · ", color = p.muted, fontSize = 13.sp)
                Text((if (g >= 0) "+" else "−") + money(abs(g)) + " (" + (if (g >= 0) "+" else "−") + pct(String.format(appLocale(), "%.1f", abs(pc))) + ")",
                    color = if (g >= 0) p.pos else p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        } else if (s.shares > 0) EvenText(tr("Type what you paid under Correct shares to see your gain."), color = p.muted, fontSize = 13.sp)
        PriceLine(vm, s)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Buy"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) { ui.trade = tradeForm(TradeKind.BUY, a, s) }
            SoftButton(tr("Sell"), Modifier.weight(1f), fg = if (s.shares > 0) p.text else p.muted) {
                if (s.shares > 0) ui.trade = tradeForm(TradeKind.SELL, a, s) else vm.showToast(tr("You hold no shares of %1\$s", s.name))
            }
            SoftButton(tr("Dividend"), Modifier.weight(1f)) { ui.trade = tradeForm(TradeKind.DIVIDEND, a, s) }
        }
        val year = Stocks.dividendsIn(d, s.id, vm.today.year)
        if (year > 0) EvenText(tr("Dividends this year: %1\$s", fmt.small(year)), color = p.pos, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        // The next dividend, guessed from last year's payments (pick 2A).
        Stocks.expected(d, a, s, vm.today)?.let { e ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { ui.trade = expectedForm(a, s, e) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineIcon("calendar", p.acc, 18.dp)
                    Column(Modifier.weight(1f)) {
                        val month = e.date.month.getDisplayName(java.time.format.TextStyle.FULL, appLocale()) + if (e.date.year != vm.today.year) " " + e.date.year else ""
                        EvenText(tr("Next ≈ %1\$s around %2\$s", money(e.grossCents), month), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        EvenText(tr("Last time %1\$s per share · before tax", money(s.divPerShare)), color = p.muted, fontSize = 12.sp)
                    }
                }
                EvenText(tr("Shows in Coming up when it's due. Tap Add there and check the amount."), color = p.muted, fontSize = 12.sp)
            }
        }
        val hist = Stocks.history(d, s.id)
        var all by remember(s.id) { mutableStateOf(false) }
        EvenText(tr("History"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (hist.isEmpty()) EvenText(tr("Nothing yet. What you buy and sell shows here, and the money follows by itself."), color = p.muted, fontSize = 13.sp)
        else Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) {
                hist.take(if (all) hist.size else 12).forEachIndexed { i, t ->
                    if (i > 0) Divider()
                    val r = t.trade!!
                    val native = Stocks.nativeAmount(d, t)
                    val label = when {
                        t.kind == TxKind.IN -> tr("Dividend")
                        r.split > 0 -> tr("Split %1\$s", splitText(r.split))
                        r.shares < 0 -> tr("Sold %1\$s × %2\$s", sharesText(-r.shares), money(r.priceCents))
                        else -> tr("Bought %1\$s × %2\$s", sharesText(r.shares), money(r.priceCents))
                    }
                    Row(Modifier.fillMaxWidth().tap {
                        if (t.kind == TxKind.IN) ui.entry = Entry.Edit(t.id)
                        else if (Stocks.canEdit(t)) ui.tradeEdit = t.id  // 19 Dec pick 3A: change it, Delete is in there too
                        else if (app.simplewallet.core.Stocks.blocksDelete(vm.data, t)) vm.showToast(tr("These shares were sold since. Delete the sale first."))
                        else vm.ask(tr("Delete this entry?"), tr("The shares and the cash go back to how they were before it."), tr("Delete")) {
                            vm.delete(deletedText(t)) { Ops.deleteTx(it, t.id) }
                        }
                    }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(rowDate(t.date, vm.today), color = p.muted, fontSize = 12.5.sp, maxLines = 1, modifier = Modifier.width(DATE_COL))
                        Column(Modifier.weight(1f)) {
                            Text(label, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val extra = listOfNotNull(r.feeCents.takeIf { it > 0 }?.let { tr("fee %1\$s", money(it)) }, r.taxCents.takeIf { it > 0 }?.let { tr("tax %1\$s", money(it)) })
                            if (extra.isNotEmpty()) Text(extra.joinToString(" · "), color = p.muted, fontSize = 12.sp)
                        }
                        if (r.split > 0) Text((if (r.shares >= 0) "+" else "−") + sharesText(abs(r.shares)), style = num(14.sp, color = p.muted))
                        else Text((if (native >= 0) "+" else "−") + money(abs(native)), style = num(14.sp, color = if (native >= 0) p.pos else p.text))
                    }
                }
                if (hist.size > 12) HistoryMore(if (all) tr("Show less") else tr("See all %1\$s", hist.size)) { all = !all }
            }
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tap { ui.stockForm = stockForm(a.id, s) }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            EvenText(tr("Correct shares by hand"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A small coloured tag: "live · 17:24" (green) or "last price · 12.12." (orange). */
@Composable
private fun PriceTag(text: String, c: Color) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(text, color = c, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun shortAt(iso: String?): String? = iso?.let { runCatching { java.time.LocalDateTime.parse(it) }.getOrNull() }?.let { t ->
    if (t.toLocalDate() == java.time.LocalDate.now()) app.simplewallet.core.Region.time(t.toLocalTime()) else shortDate(t.toLocalDate())
}

/** Buy, Sell or Dividend for one stock (picks 6A, 7B, 9A). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradeSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val f = ui.trade
    val d = vm.data
    val a = f?.let { Stocks.depot(d, it.accountId) }
    val s = a?.stocks?.firstOrNull { it.id == f.stockId }
    Sheet(f != null && s != null, onClose = { vm.close(ui.tradeSlot.typed) { ui.trade = null } }, dim = ui.accountOpen == null && ui.stockPage == null) {
        if (f == null || a == null || s == null) return@Sheet
        // Send, Swap, Reward and price alerts for coins (15 Dec picks 7A 8A 9A 14A).
        if (f.kind == TradeKind.SEND || f.kind == TradeKind.SWAP || f.kind == TradeKind.REWARD || f.kind == TradeKind.ALERT) { CoinActionSheet(vm, ui, f, a, s); return@Sheet }
        val p = P
        val dc = depotCur(a)
        fun set(ch: (TradeForm) -> TradeForm) { ui.trade = ui.trade?.let(ch) }
        fun money(c: Long) = Money.format(c, c = dc)
        val on = minOf(f.day ?: vm.today, vm.today)
        @Composable fun dayRow() = PastDay(vm, on) { x -> set { it.copy(day = x) } }
        val coin = s.coin
        val unit = app.simplewallet.core.Crypto.unit(s)
        val cmode = app.simplewallet.core.Crypto.mode(d)
        val title = when (f.kind) { TradeKind.BUY -> tr("Buy %1\$s", s.name); TradeKind.SELL -> tr("Sell %1\$s", s.name); TradeKind.DIVIDEND -> tr("Dividend · %1\$s", s.name); TradeKind.SPLIT -> tr("Split · %1\$s", s.name); else -> s.name }
        SheetHeader(title, sub = if (coin) tr("%1\$s · you have %2\$s", a.name, coinAmt(s, s.shares)) else tr("%1\$s · you hold %2\$s", a.name, sharesText(s.shares)), icon = if (coin) "coin" else "trend", onClose = { vm.close(ui.tradeSlot.typed) { ui.trade = null } })
        val shares = parseShares(f.shares)
        val price = Money.parseFine(f.price)
        val worth = if (shares != null && price != null) Math.round(shares * price) else null
        // Live data on: today's price as the sheet opens. Off: nothing goes online unless you tap Pull current price.
        var pulling by remember(f.stockId, f.kind) { mutableStateOf(false) }
        fun pull() {
            if (pulling) return
            pulling = true
            vm.pullPrice(s.symbol, s.exchange, s.name, dc.code, always = { pulling = false }) { _, cents ->
                set { it.copy(price = Money.toInput(cents), priceAt = vm.nowText(), live = true) }
            }
        }
        // Coins (pick 3 note): by themselves only in the automatic mode; typed coins never go online.
        val autoPull = if (coin) cmode == app.simplewallet.core.CryptoMode.AUTO else d.settings.liveRates
        val canPull = !coin || (cmode != app.simplewallet.core.CryptoMode.OFF && s.symbol != null)
        LaunchedEffect(f.stockId, f.kind) { if ((f.kind == TradeKind.BUY || f.kind == TradeKind.SELL) && autoPull && s.symbol != null) pull() }
        @Composable fun priceLine(prefix: String?) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
                if (prefix != null) Text(prefix, color = p.muted, fontSize = 12.5.sp)
                if (f.live) PriceTag(tr("live · %1\$s", shortAt(f.priceAt) ?: ""), p.pos)
                else PriceTag(shortAt(f.priceAt)?.let { tr("last price · %1\$s", it) } ?: tr("your price"), p.warn)
            }
            if (!f.live && canPull) SoftButton(if (pulling) tr("Getting the price…") else "↻  " + tr("Pull current price"), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc, height = 40.dp) { pull() }
        }
        val noShares = if (coin) tr("Enter an amount") else tr("Enter the shares")
        when (f.kind) {
            TradeKind.BUY -> {
                InputField(f.shares, { v -> set { it.copy(shares = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) } }, if (coin) tr("Amount of %1\$s, e.g. 0,01", unit) else tr("Shares, e.g. 3 or 0,5"), icon = "grid", numeric = true)
                InputField(f.price, { v -> set { it.copy(price = v.filter { c -> c.isDigit() || c == ',' || c == '.' }, live = false, priceAt = null) } }, if (coin) tr("Price per %1\$s in %2\$s", unit, dc.symbol) else tr("Price per share in %1\$s", dc.symbol), icon = "cash", numeric = true)
                priceLine(null)
                // A coin's fee can be taken in coins (pick 6A).
                if (coin) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InputField(f.fee, { v -> set { it.copy(fee = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) } }, if (f.feeCoin) tr("Fee in %1\$s", unit) else tr("Fee, e.g. 1,00"), icon = "percent", numeric = true, modifier = Modifier.weight(1f))
                    Segmented(listOf(false to dc.symbol, true to unit), f.feeCoin, { v -> set { it.copy(feeCoin = v, fee = "") } }, modifier = Modifier.width(120.dp), fitLabels = true)
                }
                else InputField(f.fee, { v -> set { it.copy(fee = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) } }, tr("Fee, e.g. 1,00"), icon = "percent", numeric = true)
                val feeCoins = if (coin && f.feeCoin) (parseShares(f.fee) ?: 0.0) else 0.0
                val fee = if (coin && f.feeCoin) 0L else Money.parse(f.fee) ?: 0L
                if (feeCoins > 0 && shares != null && price != null) EvenText(tr("%1\$s arrive · fee ≈ %2\$s goes to Fees & bank", coinAmt(s, shares - feeCoins), money(Math.round(feeCoins * price))),
                    color = if (feeCoins >= shares) p.warn else p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
                dayRow()
                val total = worth?.let { it + fee }
                if (total != null) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Total"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(money(total), style = num(20.sp, FontWeight.Bold, p.text))
                }
                val cash = vm.ledger.nativeCash(a.id)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("From"), color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(if (a.crypto) cashName(a) + " · " + money(cash) else tr("Cash in depot · %1\$s", money(cash)), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                val short = if (total != null) total - cash else 0L
                // Short in the depot: one tap moves the rest from your everyday account first (pick 6A).
                val payer = d.accounts.firstOrNull { it.kind == AccountKind.BANK && !it.archived && !it.locked } ?: d.accounts.firstOrNull { it.kind == AccountKind.BANK && !it.archived }
                val topUpMain = if (short > 0) vm.ledger.toMain(short, a.currency?.takeIf { it != d.settings.currency }) else 0L
                if (short > 0) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.warnSoft).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EvenText(tr("%1\$s short in the depot.", money(short)), color = p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (payer != null) SoftButton(if (f.topUp) "✓  " + tr("Moves %1\$s from %2\$s first", Money.format(topUpMain), payer.name) else tr("Top up %1\$s from %2\$s", Money.format(topUpMain), payer.name),
                        Modifier.fillMaxWidth(), bg = if (f.topUp) p.accSoft else p.surface2, fg = p.acc, height = 40.dp) { set { it.copy(topUp = !it.topUp) } }
                }
                val ok = shares != null && shares > 0 && price != null && price > 0 && (short <= 0 || (f.topUp && payer != null)) && feeCoins < (shares ?: 0.0)
                FormFooter {
                    BigButton(if (shares == null || shares <= 0) noShares else if (price == null || price <= 0) tr("Enter a price") else if (feeCoins >= shares) tr("The fee is more than you buy") else if (!ok) tr("Not enough money in the depot") else if (coin) tr("Buy %1\$s", shares?.let { coinAmt(s, it) } ?: unit) else tr("Buy %1\$s %2\$s", shares?.let { sharesText(it) } ?: "", s.name), enabled = ok,
                        sub = total?.let { if (short > 0 && f.topUp) tr("Moves %1\$s first, then buys", Money.format(topUpMain)) else if (a.crypto) tr("−%1\$s from %2\$s", money(it), cashName(a)) else tr("−%1\$s from Cash in depot", money(it)) }) {
                        if (!ok) return@BigButton
                        vm.update(if (coin) tr("Bought %1\$s", coinAmt(s, shares!! - feeCoins)) else tr("Bought %1\$s × %2\$s", sharesText(shares!!), s.name)) {
                            if (feeCoins > 0) app.simplewallet.core.Crypto.buyFeeInCoins(it, a.id, s.id, shares!!, Math.round(price!!), feeCoins, on, f.priceAt ?: vm.nowText(), topUpFrom = if (short > 0 && f.topUp) payer?.id else null, topUpCents = topUpMain, fine = finePart(price))
                            else Stocks.buy(it, a.id, s.id, shares!!, Math.round(price!!), fee, on, f.priceAt ?: vm.nowText(), topUpFrom = if (short > 0 && f.topUp) payer?.id else null, topUpCents = topUpMain, fine = finePart(price))
                        }
                        ui.trade = null
                    }
                }
            }
            TradeKind.SELL -> {
                InputField(f.shares, { v ->
                    set { cur ->
                        val sh = v.filter { c -> c.isDigit() || c == ',' || c == '.' }
                        val w = parseShares(sh)?.let { x -> Money.parseFine(cur.price)?.let { Math.round(x * it) } }
                        cur.copy(shares = sh, total = if (cur.totalTyped) cur.total else w?.let { Money.toInput(it) } ?: "")
                    }
                }, if (coin) tr("%1\$s sold, up to %2\$s", unit, sharesText(s.shares)) else tr("Shares sold, up to %1\$s", sharesText(s.shares)), icon = "grid", numeric = true)
                AmountField(f.total, { v -> set { it.copy(total = v, totalTyped = true) } }, tr("Got in total"), cur = dc)
                priceLine(price?.let { pr -> "= " + (shares?.let { sharesText(it) } ?: "…") + " × " + Money.formatPrice(pr, dc) })
                // Keep the total in step with a pulled price until you type your own.
                LaunchedEffect(f.price) { if (!f.totalTyped && worth != null) set { it.copy(total = Money.toInput(worth)) } }
                EvenText(tr("Change it to what your broker shows."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
                Text(if (f.more) tr("Hide fee and tax") else tr("+ Fee and tax"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap { set { it.copy(more = !it.more) } }.padding(horizontal = 4.dp, vertical = 8.dp))
                if (f.more) {
                    InputField(f.fee, { v -> set { it.copy(fee = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) } }, tr("Fee, e.g. 1,00"), icon = "percent", numeric = true)
                    InputField(f.tax, { v -> set { it.copy(tax = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) } }, tr("Tax withheld"), icon = "receipt", numeric = true)
                    EvenText(tr("Fee goes to Fees & bank, tax to Taxes paid. Both count as spending."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
                }
                dayRow()
                val net = Money.parse(f.total)
                val ok = shares != null && shares > 0 && shares <= s.shares + 1e-9 && net != null && net >= 0
                FormFooter {
                    BigButton(if (shares == null || shares <= 0) noShares else if (shares > s.shares + 1e-9) tr("More than you have") else if (net == null) tr("Enter what you got") else if (coin) tr("Sell %1\$s", shares?.let { coinAmt(s, it) } ?: unit) else tr("Sell %1\$s %2\$s", shares?.let { sharesText(it) } ?: "", s.name), enabled = ok,
                        sub = net?.let { if (a.crypto) tr("+%1\$s into %2\$s", money(it), cashName(a)) else tr("+%1\$s into Cash in depot", money(it)) }) {
                        if (!ok) return@BigButton
                        vm.update(if (coin) tr("Sold %1\$s", coinAmt(s, shares!!)) else tr("Sold %1\$s × %2\$s", sharesText(shares!!), s.name)) {
                            Stocks.sell(it, a.id, s.id, shares, net!!, Money.parse(f.fee) ?: 0L, Money.parse(f.tax) ?: 0L, on, vm.nowText())
                        }
                        ui.trade = null
                    }
                }
            }
            TradeKind.DIVIDEND -> {
                AmountField(f.total, { v -> set { it.copy(total = v) } }, tr("Amount"), cur = if (f.into != null && f.into != a.id) Money.currency else dc)
                // Into the depot's cash by default, like Trade Republic; Change if your broker pays elsewhere (pick 9A).
                val into = d.accounts.firstOrNull { it.id == f.into } ?: a
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Into"), color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(if (into.id == a.id) tr("Cash in depot") else into.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("Change"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp).tap { set { it.copy(pickInto = !it.pickInto) } })
                }
                if (f.pickInto) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf(a) + d.accounts.filter { it.kind == AccountKind.BANK && !it.archived }).forEach { acc ->
                        Pill(if (acc.id == a.id) tr("Cash in depot") else acc.name, acc.id == into.id) { set { it.copy(into = acc.id, pickInto = false) } }
                    }
                }
                dayRow()
                val amt = Money.parse(f.total)
                val inMain = into.id != a.id
                fun inCur(c: Long) = if (inMain) Money.format(c) else money(c)
                // Tax taken off before it arrived (pick 1A), folded like on Sell.
                Text(if (f.more) tr("Hide tax") else tr("+ Tax withheld"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap { set { it.copy(more = !it.more) } }.padding(horizontal = 4.dp, vertical = 8.dp))
                val tax = if (f.more) Money.parse(f.tax) ?: 0L else 0L
                if (f.more) {
                    InputField(f.tax, { v -> set { it.copy(tax = v.filter { c -> c.isDigit() || c == ',' || c == '.' }) } }, tr("Tax withheld"), icon = "receipt", numeric = true)
                    EvenText(tr("Tax goes to Taxes paid and counts as spending.") + (if (amt != null && tax > 0) " " + tr("Before tax: %1\$s.", inCur(amt + tax)) else ""),
                        color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
                }
                // Buy more of the stock with it, right away (pick 3A): only when it goes into the depot.
                val canReinvest = !inMain && s.price > 0
                val reinvest = canReinvest && f.reinvest
                if (canReinvest) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp)) {
                    ToggleRow(tr("Buy more %1\$s with it", s.name), amt?.let { tr("≈ %1\$s shares at %2\$s", sharesText(Stocks.reinvestShares(it, s.price)), Money.formatPrice(s.price, dc)) },
                        f.reinvest, { set { it.copy(reinvest = !it.reinvest) } })
                }
                EvenText(tr("Counts as other money in, not income."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
                val ok = amt != null && amt > 0 && (!reinvest || Stocks.reinvestShares(amt, s.price) > 0)
                FormFooter {
                    BigButton(amt?.let { if (reinvest) tr("Add +%1\$s and buy", inCur(it)) else tr("Add +%1\$s", inCur(it)) } ?: tr("Enter an amount"), enabled = ok,
                        sub = tr("Interest & dividends · into %1\$s", if (into.id == a.id) tr("Cash in depot") else into.name)) {
                        if (!ok) return@BigButton
                        vm.update(tr("Added +%1\$s", inCur(amt!!))) { Stocks.dividend(it, a.id, s.id, amt, into.id, on, s.name, taxCents = tax, reinvest = reinvest) }
                        ui.trade = null
                    }
                }
            }
            TradeKind.SPLIT -> {
                // Each old share becomes more shares (pick 4A); what you paid stays.
                InputField(f.ratio, { v -> set { it.copy(ratio = v.filter { c -> c.isDigit() || c == ',' || c == '.' || c == ':' }) } }, tr("1 old share becomes, e.g. 4"), icon = "grid", numeric = true)
                val r = parseRatio(f.ratio)?.takeIf { abs(it - 1) > 1e-9 }
                if (r != null) EvenText(tr("%1\$s → %2\$s shares · price %3\$s → %4\$s · what you paid stays %5\$s. History gets a “Split %6\$s” line.",
                    sharesText(s.shares), sharesText(s.shares * r), money(s.priceCents), money(Math.round(s.priceCents / r)), money(s.costCents), splitText(r)),
                    color = p.muted, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 4.dp))
                else EvenText(tr("For a reverse split (4 old shares become 1) type 4:1."), color = p.muted, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 4.dp))
                FormFooter {
                    BigButton(r?.let { tr("Split %1\$s", splitText(it)) } ?: tr("Enter the split"), enabled = r != null) {
                        if (r == null) return@BigButton
                        vm.update(tr("Split %1\$s · %2\$s", splitText(r), s.name)) { Stocks.split(it, a.id, s.id, r, vm.today) }
                        ui.trade = null
                    }
                }
            }
            else -> Unit
        }
    }
}

/**
 * Change a buy or a sale from a stock's or coin's History (19 Dec pick 3A): shares, price (a sale: what you got),
 * fee (and a sale's tax) and the date. The depot's cash, the shares and what you paid follow. Delete stays here.
 */
@Composable
fun TradeEditSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val id = ui.tradeEdit
    val d = vm.data
    val t = id?.let { x -> d.txs.firstOrNull { it.id == x } }?.takeIf { Stocks.canEdit(it) }
    val a = t?.trade?.let { Stocks.depotOf(d, it.stockId) }
    val s = a?.stocks?.firstOrNull { it.id == t.trade?.stockId }
    var changed by remember(id) { mutableStateOf(false) }
    val leave = { vm.close(changed) { ui.tradeEdit = null } }
    Sheet(t != null && s != null, onClose = leave, dim = false) {
        if (t == null || a == null || s == null) return@Sheet
        val p = P
        val r = t.trade!!
        val buy = r.shares > 0
        val dc = depotCur(a)
        fun money(c: Long) = Money.format(c, c = dc)
        val native = abs(Stocks.nativeAmount(d, t))
        var shares by remember(t.id) { mutableStateOf(sharesInput(abs(r.shares))) }
        var price by remember(t.id) { mutableStateOf(Money.toInput(r.priceCents)) }
        var total by remember(t.id) { mutableStateOf(Money.toInput(native)) }
        var fee by remember(t.id) { mutableStateOf(if (r.feeCents > 0) Money.toInput(r.feeCents) else "") }
        var tax by remember(t.id) { mutableStateOf(if (r.taxCents > 0) Money.toInput(r.taxCents) else "") }
        var date by remember(t.id) { mutableStateOf(t.date) }
        val typed = listOf(shares, price, total, fee, tax, date)
        val first = remember(t.id) { typed }
        androidx.compose.runtime.SideEffect { changed = typed != first }
        val unit = if (s.coin) app.simplewallet.core.Crypto.unit(s) else null
        SheetHeader(if (buy) tr("Bought · %1\$s", s.name) else tr("Sold · %1\$s", s.name), sub = tr("Change what was typed wrong"),
            icon = if (s.coin) "coin" else "trend", onClose = leave)
        fun clean(v: String) = v.filter { c -> c.isDigit() || c == ',' || c == '.' }
        @Composable fun field(label: String, v: String, set: (String) -> Unit, ic: String) {
            EvenText(label, color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp))
            InputField(v, { set(clean(it)) }, label, icon = ic, numeric = true)
        }
        field(if (unit != null) tr("Amount of %1\$s", unit) else if (buy) tr("Shares") else tr("Shares sold"), shares, { shares = it }, "grid")
        if (buy) field(if (unit != null) tr("Price per %1\$s in %2\$s", unit, dc.symbol) else tr("Price per share in %1\$s", dc.symbol), price, { price = it }, "cash")
        else AmountField(total, { total = it }, tr("Got in total"), cur = dc)
        field(tr("Fee"), fee, { fee = it }, "percent")
        if (!buy) field(tr("Tax withheld"), tax, { tax = it }, "receipt")
        Row { DayButton(vm, date) { date = it } }
        val sh = parseShares(shares)
        val pr = Money.parse(price)
        val tot = Money.parse(total)
        val fe = Money.parse(fee) ?: 0L
        val tx = Money.parse(tax) ?: 0L
        val maxSell = s.shares - r.shares // a sale's shares come back first
        val ok = sh != null && sh > 0 && (if (buy) pr != null && pr >= 0 && s.shares - r.shares + sh >= -1e-9 else tot != null && tot >= 0 && sh <= maxSell + 1e-9)
        val newAmt = if (buy) (if (sh != null && pr != null) Math.round(sh * pr) + fe else null) else tot
        if (buy && sh != null && s.shares - r.shares + sh < -1e-9) EvenText(tr("%1\$s were sold since. Change the sale first.", sharesText(r.shares - sh)), color = p.warn, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        EvenText(tr("Depot cash, your gain and later sales follow by themselves."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        FormFooter {
            BigButton(if (ok) tr("Save · %1\$s", (if (buy) "−" else "+") + money(newAmt ?: 0)) else if (sh == null || sh <= 0) (if (unit != null) tr("Enter an amount") else tr("Enter the shares")) else if (buy && pr == null) tr("Enter a price") else if (!buy && tot == null) tr("Enter what you got") else tr("More than you have"), enabled = ok) {
                if (!ok) return@BigButton
                val out = if (buy) Stocks.editBuy(d, t.id, sh!!, pr!!, fe, date) else Stocks.editSale(d, t.id, sh!!, tot!!, fe, tx, date)
                if (out == null) { vm.showToast(tr("That doesn't fit the shares you hold.")); return@BigButton }
                vm.update(tr("Saved")) { cur -> (if (buy) Stocks.editBuy(cur, t.id, sh!!, pr!!, fe, date) else Stocks.editSale(cur, t.id, sh!!, tot!!, fe, tx, date)) ?: cur }
                ui.tradeEdit = null
            }
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tap {
            if (Stocks.blocksDelete(vm.data, t)) vm.showToast(if (s.coin) tr("These coins left since. Delete that entry first.") else tr("These shares were sold since. Delete the sale first."))
            else vm.ask(tr("Delete this entry?"), if (s.coin) tr("The coins and the money go back to how they were before it.") else tr("The shares and the cash go back to how they were before it."), tr("Delete")) {
                vm.delete(deletedText(t)) { Ops.deleteTx(it, t.id) }
                ui.tradeEdit = null
            }
        }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            EvenText(if (buy) tr("Delete this buy") else tr("Delete this sale"), color = p.warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
