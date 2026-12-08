package app.simplewallet.ui

import app.simplewallet.core.SavingsMode
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.Cash
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money

private val PIECE_COLORS = mapOf(
    500 to 0xFF64748BL, 1000 to 0xFFDC2626L, 2000 to 0xFF2563EBL, 5000 to 0xFFEA580CL,
    10000 to 0xFF16A34AL, 20000 to 0xFFCA8A04L, 50000 to 0xFF7C3AEDL,
    200 to 0xFFA8A29EL, 100 to 0xFFA8A29EL, 50 to 0xFFCA8A04L, 20 to 0xFFCA8A04L, 10 to 0xFFCA8A04L,
    5 to 0xFFB45309L, 2 to 0xFFB45309L, 1 to 0xFFB45309L
)

private fun pieceLabel(v: Int, c: app.simplewallet.core.CurrencyInfo): String {
    return when {
        v % 100 == 0 -> Money.withSymbol("%,d".format(java.util.Locale.GERMANY, v / 100).replace('.', if (c.group == ' ') '\u00A0' else c.group), c)
        c.minor != null -> "$v\u00A0${c.minor}"
        else -> Money.format(v.toLong(), c = c)
    }
}

private fun piecesText(m: Map<Int, Int>, c: app.simplewallet.core.CurrencyInfo): String {
    val bills = m.filterKeys { it in c.bills }.values.sum()
    val coins = m.filterKeys { it in c.coins }.values.sum()
    return (if (bills == 1) tr("1 bill") else tr("%1\$s bills", bills)) + " · " + (if (coins == 1) tr("1 coin") else tr("%1\$s coins", coins))
}

/**
 * Cash in two pockets, "To spend" and "Saved", each counted bill by bill and coin by coin.
 * The account balance and its saved part follow the counts.
 */
@Composable
fun CashPockets(vm: WalletViewModel, a: Account, l: Ledger, fmt: Fmt) {
    // A cash account kept in another currency is counted in its bills and coins.
    val cc = Cash.currencyOf(a)
    fun cf(x: Long) = Money.format(x, c = cc)
    val p = P
    var spend by remember(a.id, a.cashSpend) { mutableStateOf(a.cashSpend) }
    var saved by remember(a.id, a.cashSaved) { mutableStateOf(a.cashSaved) }
    val both = a.savings == SavingsMode.PART
    var pocketSaved by remember(a.id, a.savings) { mutableStateOf(a.savings == SavingsMode.WHOLE) }
    var coinsView by rememberView(vm, app.simplewallet.core.Views.CASH, a.id)
    val coins = coinsView == 1
    var moving by remember(a.id) { mutableStateOf(false) }
    var toSaved by remember(a.id) { mutableStateOf(true) }
    var picked by remember(a.id) { mutableStateOf(mapOf<Int, Int>()) }
    val changed = spend != a.cashSpend || saved != a.cashSaved
    val bal = l.nativeBalance(a.id)
    val countedNow = Cash.total(a.cashSpend) + Cash.total(a.cashSaved)

    // What this cash is for: one pocket (spending or savings) or both.
    EvenText(tr("This cash is for"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Segmented(listOf(SavingsMode.NONE to tr("Spending"), SavingsMode.WHOLE to trAs("cash.savings", "Savings"), SavingsMode.PART to tr("Both")), a.savings, { v ->
        vm.update(when (v) { SavingsMode.NONE -> tr("Cash is for spending"); SavingsMode.WHOLE -> tr("Cash is savings"); else -> tr("Cash has two pockets: to spend and saved") }) { Cash.setUse(it, a.id, v, vm.today) }
    })

    // Cash works like any account: spending on + just lowers it. Counting is a tool you open when you want.
    var counting by remember(a.id) { mutableStateOf(false) }
    if (!counting) {
        val savedNow = when (a.savings) { SavingsMode.WHOLE -> bal; SavingsMode.PART -> l.nativeSavedPart(a.id); SavingsMode.NONE -> 0L }
        val hide = vm.data.settings.hideAmounts
        if (a.savings == SavingsMode.PART) EvenText(maskAmounts(tr("To spend %1\$s · Saved %2\$s", cf(bal - savedNow), cf(savedNow)), hide), color = p.muted, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { counting = true; spend = a.cashSpend; saved = a.cashSaved }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                EvenText(tr("Count my cash"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                EvenText(a.cashCountedOn?.let { maskAmounts(tr("Last counted %1\$s · %2\$s", dateText(it, vm.today), cf(countedNow)), hide) } ?: tr("Tap the bills and coins you have; Save sets your cash to it."),
                    color = p.muted, fontSize = 13.sp)
            }
            LineIcon("chevron", p.muted, 16.dp)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        EvenText(tr("Count my cash"), color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButtonSmall(tr("Done"), p.acc) { counting = false; moving = false; picked = emptyMap(); spend = a.cashSpend; saved = a.cashSaved }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false to spend, true to saved).filter { (isSaved, _) -> both || isSaved == (a.savings == SavingsMode.WHOLE) }.forEach { (isSaved, m) ->
            val on = pocketSaved == isSaved && !moving
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(p.surface)
                    .border(2.dp, if (on) p.acc else p.line, RoundedCornerShape(18.dp))
                    .tap { pocketSaved = isSaved; moving = false; picked = emptyMap() }.padding(14.dp)
            ) {
                EvenText(if (isSaved) tr("Saved") else tr("To spend"), color = p.muted, fontSize = 13.sp)
                val total = if (fmt.hidden) Money.withSymbol("••••", cc) else cf(Cash.total(m))
                Text(total, style = num(fitSize(total, 22.sp, 9), FontWeight.SemiBold, if (isSaved) p.pos else p.text), maxLines = 1, softWrap = false)
                Text(piecesText(m, cc), color = p.muted, fontSize = 12.sp)
            }
        }
    }

    if (!moving) {
        val m = if (pocketSaved) saved else spend
        fun set(v: Int, n: Int) {
            val next = (m + (v to maxOf(0, n))).filterValues { it > 0 }
            if (pocketSaved) saved = next else spend = next
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(if (pocketSaved) tr("Count: saved") else tr("Count: to spend"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(Modifier.widthIn(max = 170.dp)) { Segmented(listOf(false to tr("Bills"), true to tr("Coins")), coins, { coinsView = if (it) 1 else 0 }) }
        }
        val list = if (coins) cc.coins else cc.bills
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                list.forEach { v ->
                    val n = m[v] ?: 0
                    PieceRow(v, if (n > 0) maskAmounts("= ${cf(v.toLong() * n)}", vm.data.settings.hideAmounts) else "–", n, { set(v, n - 1) }, { set(v, n + 1) }, cc)
                }
            }
        }
        Row(Modifier.padding(horizontal = 4.dp)) {
            EvenText(if (coins) tr("Coins in this pocket") else tr("Bills in this pocket"), color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(maskAmounts(cf(list.sumOf { v -> v.toLong() * (m[v] ?: 0) }), vm.data.settings.hideAmounts), style = num(13.sp, FontWeight.SemiBold, p.text))
        }
        if (changed) BigButton(maskAmounts(tr("Save count · cash is %1\$s", cf(Cash.total(spend) + Cash.total(saved))), vm.data.settings.hideAmounts)) {
            vm.update(tr("Cash counted · %1\$s", cf(Cash.total(spend) + Cash.total(saved)))) { Cash.setCounts(it, a.id, spend, saved, vm.today) }
            counting = false
        }
        val canMove = both && !changed && (a.cashSpend.isNotEmpty() || a.cashSaved.isNotEmpty())
        if (canMove) SoftButton(tr("Move between pockets"), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc) {
            toSaved = !pocketSaved || a.cashSaved.isEmpty(); moving = true; picked = emptyMap()
        }
    } else {
        val from = if (toSaved) a.cashSpend else a.cashSaved
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(if (toSaved) tr("Put aside into savings") else tr("Take out of savings"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            SoftButton(tr("⇄ Other way"), height = 40.dp, fg = p.acc) { toSaved = !toSaved; picked = emptyMap() }
        }
        EvenText(tr("Pick which bills and coins go over. You can only move what's there."), color = p.muted, fontSize = 13.sp)
        val avail = Cash.ALL.filter { (from[it] ?: 0) > 0 }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                if (avail.isEmpty()) EvenText(tr("Nothing in this pocket yet."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                avail.forEach { v ->
                    val n = picked[v] ?: 0
                    val max = from[v] ?: 0
                    PieceRow(v, tr("of %1\$s", max), n, { picked = picked + (v to maxOf(0, n - 1)) }, { picked = picked + (v to minOf(max, n + 1)) }, cc)
                }
            }
        }
        val sum = Cash.total(picked)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftButton(tr("Cancel"), Modifier.weight(1f), height = 56.dp) { moving = false; picked = emptyMap() }
            BigButton(if (sum > 0) trAs("Move (button)", "Move") else tr("Pick something"), sum > 0, Modifier.weight(1f), sub = if (sum > 0) maskAmounts(cf(sum), vm.data.settings.hideAmounts) else null) {
                vm.update(if (toSaved) tr("%1\$s cash put aside", cf(sum)) else tr("%1\$s cash taken from savings", cf(sum))) { Cash.move(it, a.id, picked, toSaved, vm.today) }
                pocketSaved = toSaved; moving = false; picked = emptyMap()
            }
        }
    }
}

@Composable
private fun PieceRow(v: Int, sub: String, n: Int, dec: () -> Unit, inc: () -> Unit, c: app.simplewallet.core.CurrencyInfo = Money.currency) {
    val p = P
    val col = p.cat(PIECE_COLORS[v] ?: 0xFF64748BL)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(58.dp).height(32.dp).clip(if (v >= 500) RoundedCornerShape(8.dp) else CircleShape).background(col.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Text(pieceLabel(v, c), color = col, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(sub, color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        IconButtonBox("minus", tr("One less"), bg = p.surface2, size = 40.dp, onClick = dec)
        Text("${n}", style = num(16.sp, color = p.text), modifier = Modifier.widthIn(min = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, softWrap = false)
        IconButtonBox("plus", tr("One more"), bg = p.surface2, size = 40.dp, onClick = inc)
    }
}
