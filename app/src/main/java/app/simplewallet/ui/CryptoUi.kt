package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.Cash
import app.simplewallet.core.Crypto
import app.simplewallet.core.CryptoMode
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Stock
import app.simplewallet.core.Stocks
import app.simplewallet.core.TxKind
import kotlin.math.abs

/*
 * Crypto (15 Dec 2026 picks 1C 2B 3A+note 4A 5A 6A 7A 8A 9A 10A 11A 12A 13A 14A): the coin page, Send, Swap, Reward,
 * price alerts, the price row of an account and the German 1-year rule card.
 */

/** How the account's coins get prices: "update when you open the app", a ↻ button, or "typed by you" (pick 3 note). */
@Composable
fun CoinPricesRow(vm: WalletViewModel, a: Account) {
    val p = P
    val mode = Crypto.mode(vm.data)
    val at = Crypto.lastUpdate(a)
    val linked = a.stocks.any { it.coin && it.symbol != null }
    var busy by remember(a.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val fresh = at?.let { runCatching { java.time.LocalDateTime.parse(it) }.getOrNull() }?.isAfter(java.time.LocalDateTime.now().minusMinutes(30)) == true
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (fresh) p.pos else p.muted))
        Spacer(Modifier.width(8.dp))
        EvenText(when {
            mode == CryptoMode.OFF || !linked -> tr("Coin prices are typed by you")
            mode == CryptoMode.AUTO -> tr("Prices update when you open the app · last %1\$s", fetchedText(at))
            else -> tr("Prices update when you tap ↻ · last %1\$s", fetchedText(at))
        }, color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (mode != CryptoMode.OFF && linked) Text(if (busy) "…" else "↻", color = p.acc, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.touch48().clip(RoundedCornerShape(10.dp)).tap { if (!busy) { busy = true; vm.refreshCoins(force = true) { busy = false } } }.padding(horizontal = 10.dp).semanticsLabel(tr("Update prices")))
    }
}

/** Taxable gains from coins sold within a year against the 1.000 € limit, and rewards against 256 € (pick 10A). */
@Composable
fun CryptoTaxCard(vm: WalletViewModel, fmt: Fmt) {
    val d = vm.data
    if (!Crypto.germanRules(d.settings)) return
    val p = P
    val year = vm.today.year
    val gains = Crypto.taxableGains(d, year)
    val rewards = Crypto.rewardsIn(d, year)
    if (gains == 0L && rewards == 0L && d.txs.none { it.kind == TxKind.TRADE && it.date.year == year && it.trade?.shares?.let { s -> s < 0 } == true }) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val over = gains >= Crypto.GAINS_LIMIT
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(tr("Crypto gains %1\$s, taxable", year.toString()), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text((if (gains < 0) "−" else "") + fmt.small(abs(gains)) + " / " + fmt.small(Crypto.GAINS_LIMIT), style = num(14.sp, FontWeight.SemiBold, if (over) p.warn else p.text), maxLines = 1, softWrap = false)
        }
        ProgressBar((gains.toFloat() / Crypto.GAINS_LIMIT).coerceIn(0f, 1f), if (over) p.warn else p.acc, p.track)
        EvenText(if (over) tr("At 1.000 € or more all of it is taxed.") else tr("Only coins sold within a year count. Below 1.000 € a year they're tax-free."), color = if (over) p.warn else p.muted, fontSize = 12.sp)
        if (rewards > 0) EvenText(tr("Rewards %1\$s of %2\$s tax-free", fmt.small(rewards), fmt.small(Crypto.REWARDS_LIMIT)), color = if (rewards >= Crypto.REWARDS_LIMIT) p.warn else p.muted, fontSize = 12.sp)
    }
}

/** The coin's page (pick 5A): value, gain, the last day's change, Buy · Sell · Send · ⋯, the 1-year rule and its history. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoinPage(vm: WalletViewModel, ui: Ui, fmt: Fmt, a: Account, s: Stock) {
    val p = P
    val d = vm.data
    val dc = Cash.currencyOf(a)
    fun money(c: Long) = if (fmt.hidden) Money.withSymbol("••••", dc) else Money.format(c, c = dc)
    val unit = Crypto.unit(s)
    val mode = Crypto.mode(d)
    var menu by remember(s.id) { mutableStateOf(false) }
    SheetHeader(s.name, sub = tr("%1\$s · %2\$s", a.name, coinAmt(s, s.shares)), icon = "coin", onClose = { ui.stockPage = null }) {
        Box {
            Box(Modifier.touch48().size(48.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).tap { menu = true }.semanticsLabel(tr("More")), contentAlignment = Alignment.Center) {
                Text("⋮", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(p.surface2)) {
                @Composable fun item(label: String, go: () -> Unit) = DropdownMenuItem(text = { Text(label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }, onClick = { menu = false; go() })
                item(tr("Swap for another coin")) { if (s.shares > 0) ui.trade = tradeForm(TradeKind.SWAP, a, s).copy(price = "") else vm.showToast(tr("You have no %1\$s here", unit)) }
                item(tr("Reward (staking, airdrop)")) { ui.trade = tradeForm(TradeKind.REWARD, a, s) }
                item(if (s.alertAbove > 0 || s.alertBelow > 0) tr("Price alert · on") else tr("Price alert")) {
                    ui.trade = tradeForm(TradeKind.ALERT, a, s).copy(alertUp = if (s.alertAbove > 0) Money.toInput(s.alertAbove) else "", alertDown = if (s.alertBelow > 0) Money.toInput(s.alertBelow) else "")
                }
                if (mode != CryptoMode.OFF && s.symbol != null) item(tr("Update price now")) { vm.refreshCoins(force = true) }
                item(tr("Correct amount by hand")) { ui.stockForm = stockForm(a.id, s) }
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
    }
    // Price, when it's from and the change over the last day (pick 4A).
    val priceAt = s.priceAt?.takeIf { s.symbol != null && !s.priceTyped }
    Row(verticalAlignment = Alignment.CenterVertically) {
        EvenText(tr("1 %1\$s = %2\$s", unit, if (fmt.hidden) money(0) else Money.formatPrice(s.price, dc)) + " · " + (priceAt?.let { tr("price %1\$s", fetchedText(it)) } ?: tr("your price")), color = p.muted, fontSize = 12.5.sp, modifier = Modifier.weight(1f, fill = false))
        s.change24?.let { ch -> Text("  " + signedPct(ch) + " " + tr("24 h"), color = if (ch >= 0) p.pos else p.warn, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
    ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftButton(tr("Buy"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) { ui.trade = tradeForm(TradeKind.BUY, a, s) }
        SoftButton(tr("Sell"), Modifier.weight(1f), fg = if (s.shares > 0) p.text else p.muted) {
            if (s.shares > 0) ui.trade = tradeForm(TradeKind.SELL, a, s) else vm.showToast(tr("You have no %1\$s here", unit))
        }
        SoftButton(tr("Send"), Modifier.weight(1f), fg = if (s.shares > 0) p.text else p.muted) {
            if (s.shares > 0) ui.trade = tradeForm(TradeKind.SEND, a, s).copy(price = "") else vm.showToast(tr("You have no %1\$s here", unit))
        }
    }
    if (s.alertAbove > 0 || s.alertBelow > 0) EvenText(listOfNotNull(s.alertAbove.takeIf { it > 0 }?.let { tr("Alert above %1\$s", money(it)) }, s.alertBelow.takeIf { it > 0 }?.let { tr("below %1\$s", money(it)) }).joinToString(" · "),
        color = p.acc, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    val rewards = Stocks.dividendsIn(d, s.id, vm.today.year)
    if (rewards > 0) EvenText(tr("Rewards this year: %1\$s", fmt.small(rewards)), color = p.pos, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    // German 1-year rule, first in first out, all your coins of this kind together (pick 10A).
    if (Crypto.germanRules(d.settings) && s.shares > 0) {
        val tax = Crypto.coinTax(d, Crypto.key(s))
        val free = tax.freeNow(vm.today)
        val next = tax.coming(vm.today).firstOrNull()
        if (free > 0 || next != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            EvenText(tr("Tax-free now: %1\$s", coinAmt(s, free)), color = if (free > 0) p.pos else p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (next != null) EvenText(tr("%1\$s from %2\$s: tax-free from %3\$s", coinAmt(s, next.coins), shortDate(next.date, true), shortDate(next.freeFrom, true)), color = p.muted, fontSize = 12.sp)
            EvenText(tr("Held over a year: selling is tax-free. First bought, first sold; moves between your accounts don't count."), color = p.muted, fontSize = 12.sp)
        }
    }
    val hist = Stocks.history(d, s.id).filter { !(it.kind == TxKind.IN && it.trade?.move == "reward") }
    var all by remember(s.id) { mutableStateOf(false) }
    EvenText(tr("History"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    if (hist.isEmpty()) EvenText(tr("Nothing yet. What you buy and sell shows here, and the money follows by itself."), color = p.muted, fontSize = 13.sp)
    else Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) {
            hist.take(if (all) hist.size else 12).forEachIndexed { i, t ->
                if (i > 0) Divider()
                val r = t.trade!!
                val native = Stocks.nativeAmount(d, t)
                val label = tradeName(t, vm.ledger) ?: t.title
                Row(Modifier.fillMaxWidth().tap {
                    if (t.kind == TxKind.IN) ui.entry = Entry.Edit(t.id)
                    else if (Stocks.canEdit(t)) ui.tradeEdit = t.id  // 19 Dec pick 3A: change it, Delete is in there too
                    else if (Stocks.blocksDelete(vm.data, t)) vm.showToast(tr("These coins left since. Delete that entry first."))
                    else vm.ask(tr("Delete this entry?"), tr("The coins and the money go back to how they were before it."), tr("Delete")) {
                        vm.delete(deletedText(t)) { Ops.deleteTx(it, t.id) }
                    }
                }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(rowDate(t.date, vm.today), color = p.muted, fontSize = 12.5.sp, maxLines = 1, modifier = Modifier.width(DATE_COL))
                    Column(Modifier.weight(1f)) {
                        Text(label, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val extra = listOfNotNull(
                            r.priceCents.takeIf { it > 0 && r.move == null && r.split <= 0 }?.let { tr("at %1\$s", money(it)) },
                            if (r.feeCoins > 0) tr("fee %1\$s", coinAmt(s, r.feeCoins)) else r.feeCents.takeIf { it > 0 }?.let { tr("fee %1\$s", money(it)) },
                            r.taxCents.takeIf { it > 0 }?.let { tr("tax %1\$s", money(it)) },
                            r.valueCents.takeIf { it > 0 && (r.move == "swap" || r.move == "gift") }?.let { tr("worth %1\$s", money(it)) })
                        if (extra.isNotEmpty()) Text(extra.joinToString(" · "), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (native == 0L) Text((if (r.shares >= 0) "+" else "−") + sharesText(abs(r.shares)), style = num(14.sp, color = p.muted))
                    else Text((if (native >= 0) "+" else "−") + money(abs(native)), style = num(14.sp, color = if (native >= 0) p.pos else p.text))
                }
            }
            if (hist.size > 12) HistoryMore(if (all) tr("Show less") else tr("See all %1\$s", hist.size)) { all = !all }
        }
    }
}

/** Send, Swap, Reward and Price alert sheets for one coin. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun androidx.compose.foundation.layout.ColumnScope.CoinActionSheet(vm: WalletViewModel, ui: Ui, f: TradeForm, a: Account, s: Stock) {
    val p = P
    val d = vm.data
    val dc = Cash.currencyOf(a)
    fun money(c: Long) = Money.format(c, c = dc)
    fun set(ch: (TradeForm) -> TradeForm) { ui.trade = ui.trade?.let(ch) }
    fun nums(v: String) = v.filter { c -> c.isDigit() || c == ',' || c == '.' }
    val on = minOf(f.day ?: vm.today, vm.today)
    val unit = Crypto.unit(s)
    val title = when (f.kind) {
        TradeKind.SEND -> tr("Send · %1\$s", s.name)
        TradeKind.SWAP -> tr("Swap · %1\$s", s.name)
        TradeKind.REWARD -> tr("Reward · %1\$s", s.name)
        else -> tr("Price alert · %1\$s", s.name)
    }
    SheetHeader(title, sub = tr("%1\$s · you have %2\$s", a.name, coinAmt(s, s.shares)), icon = if (f.kind == TradeKind.ALERT) "bell" else "coin", onClose = { vm.close(ui.tradeSlot.typed) { ui.trade = null } })
    @Composable fun dayRow() = PastDay(vm, on) { x -> set { it.copy(day = x) } }
    when (f.kind) {
        TradeKind.SEND -> {
            InputField(f.shares, { v -> set { it.copy(shares = nums(v)) } }, tr("Amount of %1\$s, e.g. 0,01", unit), icon = "grid", numeric = true)
            Segmented(listOf(false to tr("My account"), true to tr("Someone else")), f.toOther, { v -> set { it.copy(toOther = v) } }, fontSize = 12.5.sp, fitLabels = true)
            val targets = d.accounts.filter { it.kind == app.simplewallet.core.AccountKind.DEPOT && !it.archived && it.id != a.id }.sortedByDescending { it.crypto }
            val to = targets.firstOrNull { it.id == f.toAcct } ?: targets.firstOrNull()
            if (!f.toOther) {
                if (targets.isEmpty()) EvenText(tr("Add your other wallet or exchange under Money first (Accounts › + Add › Crypto)."), color = p.warn, fontSize = 12.5.sp)
                else WhereWhen(vm, tr("To"), targets, to?.id, { id -> set { it.copy(toAcct = id) } })
            } else InputField(f.title, { v -> set { it.copy(title = v) } }, tr("To whom or what for, e.g. Anna"), icon = "user")
            InputField(f.fee, { v -> set { it.copy(fee = nums(v)) } }, tr("Network fee in %1\$s (optional)", unit), icon = "percent", numeric = true)
            dayRow()
            val coins = parseShares(f.shares)
            val fee = parseShares(f.fee) ?: 0.0
            val notes = listOfNotNull(
                coins?.let { c -> if (f.toOther) tr("Worth %1\$s today. Counts as spending (Gifts given).", money(Math.round(c * s.price))) else tr("Not spending. The coins keep what they cost.") },
                fee.takeIf { it > 0 }?.let { tr("Fee ≈ %1\$s goes to Fees & bank.", money(Math.round(it * s.price))) },
                if (coins != null && coins + fee > s.shares + 1e-10) tr("That's more than the %1\$s you have.", coinAmt(s, s.shares)) else null)
            if (notes.isNotEmpty()) EvenText(notes.joinToString(" "), color = if (coins != null && coins + fee > s.shares + 1e-10) p.warn else p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            val ok = coins != null && coins > 0 && coins + fee <= s.shares + 1e-10 && (f.toOther || to != null)
            FormFooter {
                BigButton(if (coins == null || coins <= 0) tr("Enter an amount") else if (coins + fee > s.shares + 1e-10) tr("More than you have") else if (!ok) tr("Pick an account") else tr("Send %1\$s", coinAmt(s, coins)), enabled = ok, sub = if (f.toOther) f.title.trim().ifBlank { null } else to?.name?.let { tr("to %1\$s", it) }) {
                    if (!ok) return@BigButton
                    vm.update(tr("Sent %1\$s", coinAmt(s, coins!!))) { Crypto.send(it, a.id, s.id, coins, fee, if (f.toOther) null else to?.id, on, f.title.trim()) }
                    ui.trade = null
                }
            }
        }
        TradeKind.SWAP -> {
            val others = a.stocks.filter { it.coin && it.id != s.id }
            InputField(f.shares, { v -> set { it.copy(shares = nums(v)) } }, tr("You give %1\$s, up to %2\$s", unit, sharesText(s.shares)), icon = "grid", numeric = true)
            if (others.isEmpty()) EvenText(tr("Add the coin you get first (+ Add a coin on %1\$s), then swap.", a.name), color = p.warn, fontSize = 12.5.sp)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                others.forEach { o -> Pill(o.name, o.id == f.getId) { set { it.copy(getId = o.id) } } }
            }
            val g = others.firstOrNull { it.id == f.getId }
            val give = parseShares(f.shares)
            if (g != null) {
                val gu = Crypto.unit(g)
                InputField(f.getCoins, { v -> set { it.copy(getCoins = nums(v)) } }, tr("You get %1\$s", gu), icon = "grid", numeric = true)
                InputField(f.fee, { v -> set { it.copy(fee = nums(v)) } }, tr("Fee in %1\$s (optional)", gu), icon = "percent", numeric = true)
            }
            dayRow()
            val get = parseShares(f.getCoins)
            val fee = parseShares(f.fee) ?: 0.0
            if (g != null && give != null && give > 0) {
                val value = Crypto.swapValue(s, give, g, get ?: 0.0)
                val cost = if (s.costCents > 0 && s.shares > 0) Math.round(s.costCents * (give / s.shares).coerceAtMost(1.0)) else null
                EvenText(tr("Worth %1\$s", money(value)) + (cost?.let { c -> " · " + tr("gain on the %1\$s given: %2\$s", unit, (if (value >= c) "+" else "−") + money(abs(value - c))) } ?: ""),
                    color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            val ok = g != null && give != null && give > 0 && give <= s.shares + 1e-10 && get != null && get > fee
            FormFooter {
                BigButton(if (ok) tr("Swap") else if (g == null) tr("Pick the coin you get") else if (give != null && give > s.shares + 1e-10) tr("More than you have") else tr("Enter an amount"), enabled = ok, sub = tr("Not spending · kept for the tax year")) {
                    if (!ok) return@BigButton
                    vm.update(tr("Swapped %1\$s", coinAmt(s, give!!))) { Crypto.swap(it, a.id, s.id, give, g!!.id, get!!, fee, on) }
                    ui.trade = null
                }
            }
        }
        TradeKind.REWARD -> {
            InputField(f.shares, { v -> set { it.copy(shares = nums(v)) } }, tr("%1\$s received, e.g. 0,0021", unit), icon = "grid", numeric = true)
            InputField(f.price, { v -> set { it.copy(price = nums(v)) } }, tr("Price per %1\$s in %2\$s", unit, dc.symbol), icon = "cash", numeric = true)
            val coins = parseShares(f.shares)
            val price = Money.parse(f.price) ?: 0L
            dayRow()
            val value = coins?.let { Math.round(it * price) }
            EvenText((value?.takeIf { it > 0 }?.let { tr("Worth %1\$s today.", money(it)) + " " } ?: "") + tr("Counts as other money in, like a dividend."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            val ok = coins != null && coins > 0
            FormFooter {
                BigButton(if (ok) tr("Add %1\$s", coinAmt(s, coins!!)) else tr("Enter an amount"), enabled = ok, sub = tr("Interest & dividends · into %1\$s", a.name)) {
                    if (!ok) return@BigButton
                    vm.update(tr("Added %1\$s", coinAmt(s, coins!!))) { Crypto.reward(it, a.id, s.id, coins, price, on, tr("Reward · %1\$s", s.name)) }
                    ui.trade = null
                }
            }
        }
        else -> {
            EvenText(tr("Now %1\$s for 1 %2\$s. You get one note when the price gets there; then the alert turns off.", Money.formatPrice(s.price, dc), unit), color = p.muted, fontSize = 13.sp)
            InputField(f.alertUp, { v -> set { it.copy(alertUp = nums(v)) } }, tr("Tell me above, e.g. %1\$s", Money.toInput(s.priceCents * 11 / 10)), icon = "up", numeric = true)
            InputField(f.alertDown, { v -> set { it.copy(alertDown = nums(v)) } }, tr("Tell me below, e.g. %1\$s", Money.toInput(s.priceCents * 9 / 10)), icon = "down", numeric = true)
            val mode = Crypto.mode(d)
            EvenText(when {
                mode == CryptoMode.OFF || s.symbol == null -> tr("Prices of this coin are typed by you, so it goes off when you type one.")
                mode == CryptoMode.TAP -> tr("Checked when prices update: when you tap ↻. For checks by themselves: Settings › Live data › Coin prices.")
                else -> tr("Checked when prices update: each morning and when you open the app.")
            }, color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            val up = Money.parse(f.alertUp)?.coerceAtLeast(0) ?: 0L
            val down = Money.parse(f.alertDown)?.coerceAtLeast(0) ?: 0L
            FormFooter {
                BigButton(if (up == 0L && down == 0L) tr("Turn alert off") else tr("Save alert")) {
                    vm.update(if (up == 0L && down == 0L) tr("Alert off") else tr("Alert saved")) { dd ->
                        Stocks.stock(dd, a.id, s.id)?.let { cur -> Ops.upsertStock(dd, a.id, cur.copy(alertAbove = up, alertBelow = down)) } ?: dd
                    }
                    ui.trade = null
                }
            }
        }
    }
}

/** Settings › Live data: how coins get their prices (pick 3 note): by themselves, on tap, or typed. */
@Composable
fun CoinPricesSetting(vm: WalletViewModel) {
    val p = P
    val mode = Crypto.mode(vm.data)
    EvenText(tr("Coin prices"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Segmented(listOf(CryptoMode.AUTO to tr("By themselves"), CryptoMode.TAP to tr("When I tap ↻"), CryptoMode.OFF to tr("Typed by me")), mode, { m ->
        vm.update { it.copy(settings = it.settings.copy(cryptoMode = m)) }
        app.simplewallet.StockPrices.schedule(vm.getApplication<android.app.Application>(), app.simplewallet.core.StockQuotes.autoSymbols(vm.data).isNotEmpty())
        if (m == CryptoMode.AUTO) vm.refreshCoins(force = true)
    }, fontSize = 12.sp, fitLabels = true)
    EvenText(when (mode) {
        CryptoMode.AUTO -> tr("When you open the app (at most every 15 minutes) and each morning. Yahoo Finance, CoinGecko for coins Yahoo doesn't have. Only the coin's name is sent.")
        CryptoMode.TAP -> tr("Only when you tap ↻ on a crypto account or coin. Nothing goes online by itself.")
        CryptoMode.OFF -> tr("Nothing goes online for coins. You type prices yourself; works without internet.")
    }, color = p.muted, fontSize = 12.sp)
}
