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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign

internal val PIECE_COLORS = mapOf(
    500 to 0xFF64748BL, 1000 to 0xFFDC2626L, 2000 to 0xFF2563EBL, 5000 to 0xFFEA580CL,
    10000 to 0xFF16A34AL, 20000 to 0xFFCA8A04L, 50000 to 0xFF7C3AEDL,
    200 to 0xFFA8A29EL, 100 to 0xFFA8A29EL, 50 to 0xFFCA8A04L, 20 to 0xFFCA8A04L, 10 to 0xFFCA8A04L,
    5 to 0xFFB45309L, 2 to 0xFFB45309L, 1 to 0xFFB45309L
)

internal fun pieceLabel(v: Int, c: app.simplewallet.core.CurrencyInfo): String {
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

/** A count with something changed, not saved yet. [editing]: on the bills card itself, not in Count my cash. */
internal data class CountKept(val account: String, val spend: Map<Int, Int>, val saved: Map<Int, Int>, val editing: Boolean)

/**
 * Cash in two pockets, "To spend" and "Set aside", each counted bill by bill and coin by coin.
 * The account balance and its saved part follow the counts.
 */
@Composable
fun CashPockets(vm: WalletViewModel, a: Account, l: Ledger, fmt: Fmt, ui: Ui? = null) {
    // A cash account kept in another currency is counted in its bills and coins.
    val cc = Cash.currencyOf(a)
    fun cf(x: Long) = Money.format(x, c = cc)
    val p = P
    // "Keep my last count" off: every count starts at 0 (the last one is still kept for moving between pockets).
    val keep = a.cashKeepCount
    val baseSpend = if (keep) a.cashSpend else emptyMap()
    val baseSaved = if (keep) a.cashSaved else emptyMap()
    // A count kept while the app was locked goes on where it was (25 Dec picks 104 A, 107 A).
    val kept = ui?.countKept?.takeIf { it.account == a.id }
    var spend by remember(a.id, baseSpend) { mutableStateOf(kept?.spend ?: baseSpend) }
    var saved by remember(a.id, baseSaved) { mutableStateOf(kept?.saved ?: baseSaved) }
    val both = a.savings == SavingsMode.PART
    var pocketSaved by remember(a.id, a.savings) { mutableStateOf(a.savings == SavingsMode.WHOLE) }
    var coinsView by rememberView(vm, app.simplewallet.core.Views.CASH, a.id)
    val coins = coinsView == 1
    var moving by remember(a.id) { mutableStateOf(false) }
    var toSaved by remember(a.id) { mutableStateOf(true) }
    var picked by remember(a.id) { mutableStateOf(mapOf<Int, Int>()) }
    val changed = spend != baseSpend || saved != baseSaved
    val bal = l.nativeBalance(a.id)
    val countedNow = Cash.counted(a)
    val wasCounted = keep && a.cashCountedOn != null
    var askDiff by remember(a.id) { mutableStateOf<Long?>(null) }
    var askShort by remember(a.id) { mutableStateOf<Long?>(null) }

    val hideAll = vm.data.settings.hideAmounts
    // 19 Dec pick 2B: the bills card's own edit mode (− / + on each chip), saved like a count.
    var editing by remember(a.id) { mutableStateOf(kept?.editing == true) }
    // Cash works like any account: spending on + just lowers it. Counting is a tool you open when you want.
    var counting by remember(a.id) { mutableStateOf(kept?.editing == false) }
    val open = (counting && changed) || (editing && (spend != a.cashSpend || saved != a.cashSaved))
    if (ui != null) androidx.compose.runtime.SideEffect { ui.countKept = if (open) CountKept(a.id, spend, saved, editing) else null }
    var swapping by remember(a.id) { mutableStateOf(false) }
    // An adjusted count that doesn't match your cash asks what the difference was (a first count just sets it).
    fun proceed() {
        val d = Cash.total(spend) + Cash.total(saved) - vm.ledger.nativeBalance(a.id)
        if ((wasCounted || editing) && d != 0L) askDiff = d else {
            vm.update(tr("Cash counted · %1\$s", cf(Cash.total(spend) + Cash.total(saved)))) { Cash.setCounts(it, a.id, spend, saved, vm.today) }
            counting = false; editing = false
        }
    }
    // Save from the full count or from the card's edit mode: less in Set aside than goals hold asks which goal first (pick 1B).
    fun saveNow() {
        val short = if (wasCounted || editing) Cash.goalShort(vm.data, a.id, saved, vm.today) else 0L
        if (short > 0) askShort = short else proceed()
    }
    askShort?.let { short ->
        val ll = vm.ledger
        val goalsHere = vm.data.goals.filter { !it.done }.mapNotNull { g -> app.simplewallet.core.Goals.heldIn(ll, g, a.id).takeIf { it > 0 }?.let { g to it } }
        fun settle(g: app.simplewallet.core.Goal, spent: Boolean) {
            val amt = kotlin.math.min(short, app.simplewallet.core.Goals.heldIn(ll, g, a.id))
            vm.update(if (spent) tr("%1\$s spent for %2\$s", cf(amt), goalName(g)) else tr("%1\$s released from %2\$s", cf(amt), goalName(g))) {
                app.simplewallet.core.Goals.settleCashShort(it, g.id, a.id, amt, spent, vm.today)
            }
            val left = Cash.goalShort(vm.data, a.id, saved, vm.today)
            askShort = if (left > 0) left else null
            if (left <= 0) proceed()
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askShort = null },
            title = { EvenText(maskAmounts(tr("%1\$s less in Set aside. What was it?", cf(short)), hideAll)) },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EvenText(maskAmounts(tr("Goals hold %1\$s in Set aside, you counted %2\$s.", cf(goalsHere.sumOf { it.second }), cf(Cash.total(saved))), hideAll), color = p.muted, fontSize = 13.sp)
                    goalsHere.forEach { (g, _) ->
                        if (app.simplewallet.core.Goals.isBuy(g)) DialogChoice(tr("Spent for %1\$s", goalName(g)), Modifier.fillMaxWidth(), p.surface2, p.text) { settle(g, true) }
                        DialogChoice(tr("Released from %1\$s", goalName(g)), Modifier.fillMaxWidth(), p.surface2, p.text) { settle(g, false) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DialogChoice(tr("Go back"), Modifier.weight(1f), p.surface2, p.text) { askShort = null }
                        DialogChoice(tr("Counted wrong"), Modifier.weight(1f), p.acc, p.accInk) { askShort = null }
                    }
                    EvenText(tr("Counted wrong takes you back to the count. Goals never lose money without you saying so."), color = p.muted, fontSize = 12.sp)
                }
            },
            confirmButton = {},
            containerColor = p.surface
        )
    }
    askDiff?.let { d ->
        // What the difference was for: Other / Income until you pick one.
        var cat by remember(d) { mutableStateOf(if (d < 0) "other" else app.simplewallet.core.MoneyIn.SALARY) }
        fun save(asEntry: Boolean) {
            val msg = when { !asEntry -> tr("Cash counted · %1\$s", cf(Cash.total(spend) + Cash.total(saved))); d < 0 -> tr("%1\$s cash spent · count saved", cf(-d)); else -> tr("%1\$s cash received · count saved", cf(d)) }
            vm.update(msg) { Cash.saveCount(it, a.id, spend, saved, asEntry, vm.today, cat) }
            askDiff = null; counting = false; editing = false
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askDiff = null },
            title = { EvenText(maskAmounts(if (d < 0) tr("%1\$s less than your cash. What was it?", cf(-d)) else tr("%1\$s more than your cash. Where from?", cf(d)), hideAll)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val dd = vm.data
                    EvenText(if (d < 0) tr("Spent on") else tr("Money in as"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    if (d < 0) CatPills(dd, app.simplewallet.core.Cats.spent(dd, cat), app.simplewallet.core.Cats.spentOff(dd, cat), cat, { cat = it })
                    else CatPills(dd, app.simplewallet.core.Cats.received(dd, cat), app.simplewallet.core.Cats.receivedOff(dd, cat), cat, { cat = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DialogChoice(tr("Go back"), Modifier.weight(1f), p.surface2, p.text) { askDiff = null }
                        DialogChoice(tr("Counted wrong"), Modifier.weight(1f), p.accSoft, p.acc) { save(false) }
                        DialogChoice(if (d < 0) tr("Spent it") else tr("Received it"), Modifier.weight(1f), p.acc, p.accInk) { save(true) }
                    }
                    EvenText(if (d < 0) tr("Spent it adds it as spending in the category you picked, so your budget sees it. Counted wrong only corrects your cash.")
                        else tr("Received it adds it as money in. Counted wrong only corrects your cash."), color = p.muted, fontSize = 12.sp)
                }
            },
            confirmButton = {},
            containerColor = p.surface
        )
    }
    // What this cash is for: one pocket (spending or savings) or both.
    EvenText(tr("This cash is for"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Segmented(listOf(SavingsMode.NONE to tr("Spending"), SavingsMode.WHOLE to trAs("cash.savings", "Savings"), SavingsMode.PART to tr("Both")), a.savings, { v ->
        vm.update(when (v) { SavingsMode.NONE -> tr("Cash is for spending"); SavingsMode.WHOLE -> tr("Cash is savings"); else -> tr("Cash has two parts: free and set aside") }) { Cash.setUse(it, a.id, v, vm.today) }
    })

    // Cash works like any account: spending on + just lowers it. Counting is a tool you open when you want.
    // "Count now" on Home's nudge (pick 9A) opens the count right away.
    androidx.compose.runtime.LaunchedEffect(ui?.countCash) { if (ui != null && ui.countCash == a.id) { counting = true; spend = baseSpend; saved = baseSaved; ui.countCash = null } }
    if (!counting) {
        // Goal money kept in this cash is in the Set aside pocket too (pick 1B).
        val savedNow = when (a.savings) { SavingsMode.WHOLE -> bal; SavingsMode.PART -> l.nativeSavedPart(a.id) + l.nativeGoalIn(a.id); SavingsMode.NONE -> 0L }
        val hide = vm.data.settings.hideAmounts
        if (a.savings == SavingsMode.PART) EvenText(maskAmounts(tr("Free %1\$s · Set aside %2\$s", cf(bal - savedNow), cf(savedNow)), hide), color = p.muted, fontSize = 13.sp)
        // 19 Dec pick 1A: the bills and coins you hold, as chips per pocket; 2B: − / + right on them; 4A: Swap bills.
        if (a.cashCountedOn != null) {
            val status = if (editing) tr("Tap − or + on any bill or coin.") else maskAmounts(when {
                countedNow > bal -> tr("Counted %1\$s · %2\$s spent since", cf(countedNow), cf(countedNow - bal))
                countedNow < bal -> tr("Counted %1\$s · %2\$s more since", cf(countedNow), cf(bal - countedNow))
                a.cashGuessed -> tr("Counted %1\$s · I guessed the bills", cf(countedNow))
                else -> tr("Counted %1\$s · bills match your cash", cf(countedNow))
            }, hide) + (if (editing) "" else " · " + tr("Tap a bill or coin to change it."))
            fun startEdit() { spend = a.cashSpend; saved = a.cashSaved; editing = true }
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EvenText(tr("Bills and coins"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (editing) TextButtonSmall(tr("Cancel"), p.muted) { vm.close(open) { editing = false; spend = baseSpend; saved = baseSaved } }
                        else {
                            TextButtonSmall(tr("Edit")) { startEdit() }
                            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(p.accSoft).tap { counting = true; spend = baseSpend; saved = baseSaved }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(tr("Adjust"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                    EvenText(status, color = p.muted, fontSize = 12.sp)
                    listOf(false, true).filter { sv -> both || sv == (a.savings == SavingsMode.WHOLE) }.forEach { sv ->
                        val m = if (editing) (if (sv) saved else spend) else Cash.pocket(a, sv)
                        val orig = Cash.pocket(a, sv)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (both) Row(verticalAlignment = Alignment.CenterVertically) {
                                EvenText(if (sv) tr("Set aside") else tr("To spend"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Text(maskAmounts(cf(Cash.total(m)), hide), style = num(14.sp, FontWeight.SemiBold, if (sv) p.pos else p.text), maxLines = 1)
                            }
                            PocketChips(m, cc, hide, editing, orig, onTap = { startEdit() }) { v, n ->
                                val next = (m + (v to maxOf(0, n))).filterValues { it > 0 }
                                if (sv) saved = next else spend = next
                            }
                        }
                    }
                    if (editing) {
                        val edited = spend != a.cashSpend || saved != a.cashSaved
                        BigButton(maskAmounts(tr("Save count · cash is %1\$s", cf(Cash.total(spend) + Cash.total(saved))), hide), edited) { if (edited) saveNow() }
                    } else if (a.cashSpend.isNotEmpty() || a.cashSaved.isNotEmpty()) SoftButton(tr("⇄ Swap bills"), Modifier.fillMaxWidth(), height = 44.dp, bg = p.accSoft, fg = p.acc) { swapping = true }
                }
            }
            if (swapping) SwapBillsDialog(vm, a) { swapping = false }
        }
        // Which goal owns which part of the Set aside pocket.
        val here = vm.data.goals.filter { !it.done }.mapNotNull { g -> app.simplewallet.core.Goals.heldIn(l, g, a.id).takeIf { it > 0 }?.let { g to it } }
        if (a.savings == SavingsMode.PART && here.isNotEmpty()) Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EvenText(tr("In Set aside"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                val linked = here.any { (g, _) -> app.simplewallet.core.Goals.isAccount(g) }
                val plain = if (linked) 0L else kotlin.math.max(0L, kotlin.math.min(l.nativeSavedPart(a.id), bal))
                (here.map { (g, c) -> Triple(goalName(g), p.cat(g.color), c) } + listOfNotNull(if (plain > 0) Triple(tr("Just set aside"), p.muted, plain) else null)).forEach { (name, c, v) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { LineIcon("flag", c, 14.dp) }
                        Text(name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(maskAmounts(cf(v), hide), style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1)
                    }
                }
            }
        }
        // Cash entries that still need their bills (skipped on +, or guessed for a payment the app booked).
        val unsure = Cash.unsure(vm.data, a.id)
        var pickTx by remember(a.id) { mutableStateOf<Long?>(null) }
        if (unsure.isNotEmpty()) Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(p.warnSoft), contentAlignment = Alignment.Center) { LineIcon("adjust", p.warn, 16.dp) }
                    EvenText(unsureTitle(unsure.size), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                unsure.take(5).forEach { t -> UnsureRow(vm, t) { pickTx = it } }
            }
        }
        // 19 Dec pick 6A: which entries took or brought which bills lately; tap one to fix its bills.
        if (a.cashCountedOn != null && !editing) BillsLately(vm, a, hide) { pickTx = it }
        BillsDialogHost(vm, pickTx) { pickTx = null }
        ToggleRow(tr("Keep my last count"), if (keep) tr("Adjust starts from it") else tr("Counting starts at 0 each time"), keep, {
            vm.update(if (keep) tr("Counting starts at 0") else tr("Last count kept")) { Cash.setKeepCount(it, a.id, !keep) }
        })
        // Never counted: the row that starts the first count. Once counted, the bills card above shows them.
        if (a.cashCountedOn == null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { counting = true; spend = baseSpend; saved = baseSaved }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // Once counted, the counts are kept: the row says how far your cash moved since, and Adjust starts from them.
                EvenText(if (wasCounted) tr("Bills and coins") else tr("Count my cash"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                EvenText(if (!wasCounted) tr("Tap the bills and coins you have; Save sets your cash to it.") else maskAmounts(when {
                    countedNow > bal -> tr("Counted %1\$s · %2\$s spent since", cf(countedNow), cf(countedNow - bal))
                    countedNow < bal -> tr("Counted %1\$s · %2\$s more since", cf(countedNow), cf(bal - countedNow))
                    // The app fixed the count by guessing after a change (audit 4 pick 18B).
                    a.cashGuessed -> tr("Counted %1\$s · I guessed the bills", cf(countedNow))
                    else -> tr("Counted %1\$s · bills match your cash", cf(countedNow))
                }, hide), color = p.muted, fontSize = 13.sp)
            }
            if (wasCounted) Box(Modifier.clip(RoundedCornerShape(10.dp)).background(p.accSoft).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(tr("Adjust"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            } else LineIcon("chevron", p.muted, 16.dp)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        EvenText(if (wasCounted) tr("Adjust bills and coins") else tr("Count my cash"), color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButtonSmall(tr("Cancel"), p.muted) { vm.close(changed) { counting = false; moving = false; picked = emptyMap(); spend = baseSpend; saved = baseSaved } }
    }
    // The count next to your cash, live: tap only what changed until it matches.
    val countNow = Cash.total(spend) + Cash.total(saved)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(tr("Count"), color = p.muted, fontSize = 12.sp)
            Text(maskAmounts(cf(countNow), hideAll), style = num(16.sp, FontWeight.SemiBold, p.text), maxLines = 1)
        }
        Column {
            Text(tr("Your cash"), color = p.muted, fontSize = 12.sp)
            Text(maskAmounts(cf(bal), hideAll), style = num(16.sp, FontWeight.SemiBold, p.text), maxLines = 1)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            val d = countNow - bal
            EvenText(when { d == 0L -> tr("✓ Matches"); d < 0 -> maskAmounts(tr("%1\$s less", cf(-d)), hideAll); else -> maskAmounts(tr("%1\$s more", cf(d)), hideAll) },
                color = if (d == 0L) p.pos else p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    if (wasCounted) EvenText(tr("Starts at your last count. Tap only what changed."), color = p.muted, fontSize = 13.sp)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false to spend, true to saved).filter { (isSaved, _) -> both || isSaved == (a.savings == SavingsMode.WHOLE) }.forEach { (isSaved, m) ->
            val on = pocketSaved == isSaved && !moving
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(p.surface)
                    .border(2.dp, if (on) p.acc else p.line, RoundedCornerShape(18.dp))
                    .tap { pocketSaved = isSaved; moving = false; picked = emptyMap() }.padding(14.dp)
            ) {
                EvenText(if (isSaved) tr("Set aside") else tr("To spend"), color = p.muted, fontSize = 13.sp)
                val total = if (fmt.hidden) Money.withSymbol("••••", cc) else cf(Cash.total(m))
                FitLine(total, num(fitSize(total, 22.sp, 9), FontWeight.SemiBold, if (isSaved) p.pos else p.text))
                Text(piecesText(m, cc), color = p.muted, fontSize = 12.sp)
            }
        }
    }

    if (!moving) {
        val m = if (pocketSaved) saved else spend
        val last = if (pocketSaved) a.cashSaved else a.cashSpend
        fun set(v: Int, n: Int) {
            val next = (m + (v to maxOf(0, n))).filterValues { it > 0 }
            if (pocketSaved) saved = next else spend = next
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(if (pocketSaved) tr("Count: set aside") else tr("Count: to spend"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(Modifier.widthIn(max = 190.dp)) { Segmented(listOf(false to tr("Bills · %1\$s", cc.bills.sumOf { m[it] ?: 0 }), true to tr("Coins · %1\$s", cc.coins.sumOf { m[it] ?: 0 })), coins, { coinsView = if (it) 1 else 0 }) }
        }
        EvenText(tr("Tap a number to type it, or use − and +."), color = p.muted, fontSize = 13.sp)
        val list = if (coins) cc.coins else cc.bills
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                list.forEach { v ->
                    val n = m[v] ?: 0
                    PieceRow(v, if (n > 0) maskAmounts("= ${cf(v.toLong() * n)}", vm.data.settings.hideAmounts) else "–", n, { set(v, n - 1) }, { set(v, n + 1) }, cc,
                        chg = if (wasCounted) deltaText(n - (last[v] ?: 0)) else null, onSet = { set(v, it) })
                }
            }
        }
        // Changes on the other tab stay visible, so nothing is forgotten.
        val other = if (coins) cc.bills else cc.coins
        val otherChg = other.mapNotNull { v -> deltaText((m[v] ?: 0) - (last[v] ?: 0))?.let { "${pieceLabel(v, cc)} $it" } }
        if (wasCounted && otherChg.isNotEmpty()) Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EvenText(if (coins) tr("Bills changed") else tr("Coins changed"), color = p.muted, fontSize = 13.sp)
            EvenText(otherChg.joinToString(" · "), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        Row(Modifier.padding(horizontal = 4.dp)) {
            EvenText(if (coins) tr("Coins in this pocket") else tr("Bills in this pocket"), color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(maskAmounts(cf(list.sumOf { v -> v.toLong() * (m[v] ?: 0) }), vm.data.settings.hideAmounts), style = num(13.sp, FontWeight.SemiBold, p.text))
        }
        if (changed) BigButton(maskAmounts(tr("Save count · cash is %1\$s", cf(Cash.total(spend) + Cash.total(saved))), vm.data.settings.hideAmounts)) { saveNow() }
        val canMove = both && !changed && (a.cashSpend.isNotEmpty() || a.cashSaved.isNotEmpty())
        if (canMove) SoftButton(tr("Move between pockets"), Modifier.fillMaxWidth(), bg = p.accSoft, fg = p.acc) {
            toSaved = !pocketSaved || a.cashSaved.isEmpty(); moving = true; picked = emptyMap()
        }
    } else {
        val from = if (toSaved) a.cashSpend else a.cashSaved
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvenText(if (toSaved) tr("Set aside") else tr("Release"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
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
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftButton(tr("Cancel"), Modifier.weight(1f), height = 56.dp) { moving = false; picked = emptyMap() }
            BigButton(if (sum > 0) trAs("Move (button)", "Move") else tr("Pick something"), sum > 0, Modifier.weight(1f), sub = if (sum > 0) maskAmounts(cf(sum), vm.data.settings.hideAmounts) else null) {
                vm.update(if (toSaved) tr("%1\$s cash set aside", cf(sum)) else tr("%1\$s cash released", cf(sum))) { Cash.move(it, a.id, picked, toSaved, vm.today) }
                pocketSaved = toSaved; moving = false; picked = emptyMap()
            }
        }
    }
}

/** "+1" / "−1" for a change since the last count, null when unchanged. */
private fun deltaText(d: Int): String? = when { d > 0 -> "+$d"; d < 0 -> "−${-d}"; else -> null }

@Composable
internal fun PieceRow(v: Int, sub: String, n: Int, dec: () -> Unit, inc: () -> Unit, c: app.simplewallet.core.CurrencyInfo = Money.currency, chg: String? = null, onSet: ((Int) -> Unit)? = null) {
    val p = P
    val col = p.cat(PIECE_COLORS[v] ?: 0xFF64748BL)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(58.dp).height(32.dp).clip(if (v >= 500) RoundedCornerShape(8.dp) else CircleShape).background(col.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Text(pieceLabel(v, c), color = col, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f)) {
            Text(sub, color = p.muted, fontSize = 13.sp, maxLines = 1)
            // What changed since the last count, e.g. "−1".
            if (chg != null) Text(chg, color = p.acc, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        IconButtonBox("minus", tr("One less"), bg = p.surface2, size = 48.dp, onClick = dec)
        if (onSet != null) CountField(n, tr("Number of %1\$s", pieceLabel(v, c)), onSet)
        else Text("${n}", style = num(16.sp, color = p.text), modifier = Modifier.widthIn(min = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, softWrap = false)
        IconButtonBox("plus", tr("One more"), bg = p.surface2, size = 48.dp, onClick = inc)
    }
}

/** The count of one bill or coin: tap it to type the number (all of it selected, so typing replaces it); − / + still work. */
@Composable
private fun CountField(n: Int, label: String, onSet: (Int) -> Unit) {
    val p = P
    val focus = LocalFocusManager.current
    var tf by remember { mutableStateOf(TextFieldValue(n.toString())) }
    var focused by remember { mutableStateOf(false) }
    // − / + (or another pocket) changed the number: show it, unless it's what is being typed.
    LaunchedEffect(n) { if ((tf.text.toIntOrNull() ?: 0) != n) tf = TextFieldValue(n.toString()) }
    BasicTextField(
        value = tf,
        onValueChange = { nv ->
            val digits = nv.text.filter { it.isDigit() }.take(4)
            tf = if (digits == nv.text) nv else TextFieldValue(digits, TextRange(digits.length))
            onSet(digits.toIntOrNull() ?: 0)
        },
        singleLine = true,
        textStyle = num(if (focused) 18.sp else 16.sp, color = p.text).copy(textAlign = TextAlign.Center),
        cursorBrush = SolidColor(p.acc),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier.width(64.dp).height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (focused) p.accSoft else p.surface2)
            .onFocusChanged { st ->
                if (st.isFocused && !focused) tf = tf.copy(selection = TextRange(0, tf.text.length))
                if (!st.isFocused && tf.text.isEmpty()) tf = TextFieldValue("0")
                focused = st.isFocused
            }
            .semanticsLabel(label),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
                inner()
                if (focused) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(p.acc))
            }
        }
    )
}


/**
 * The bills and coins of one pocket as chips, biggest first: "20 € ×2". [editing]: each chip gets − and +, pieces you
 * had stay visible at 0, and "+ Add" offers the rest of the currency's pieces. Tap a chip outside editing = [onTap].
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PocketChips(m: Map<Int, Int>, cc: app.simplewallet.core.CurrencyInfo, hide: Boolean, editing: Boolean = false, orig: Map<Int, Int> = m,
                         onTap: (() -> Unit)? = null, onSet: (Int, Int) -> Unit = { _, _ -> }) {
    val p = P
    val all = (cc.bills + cc.coins).sortedDescending()
    val shown = all.filter { (m[it] ?: 0) > 0 || (editing && (orig[it] ?: 0) > 0) } + m.keys.filter { it !in all && (m[it] ?: 0) > 0 }
    if (shown.isEmpty() && !editing) { EvenText(tr("Nothing in this pocket yet."), color = p.muted, fontSize = 13.sp); return }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shown.forEach { v ->
            val n = m[v] ?: 0
            val col = p.cat(PIECE_COLORS[v] ?: 0xFF64748BL)
            val shape = if (v >= 500) RoundedCornerShape(8.dp) else RoundedCornerShape(50)
            Row(Modifier.height(if (editing) 38.dp else 32.dp).clip(shape).background(col.copy(alpha = 0.15f))
                .then(if (!editing && onTap != null) Modifier.tap(onTap) else Modifier)
                .padding(horizontal = if (editing) 4.dp else 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (editing) SmallStep("minus", tr("One less")) { onSet(v, n - 1) }
                Text(pieceLabel(v, cc), color = col, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                Text(if (hide) "×•" else "×$n", style = num(13.sp, FontWeight.SemiBold, if (n == 0) p.muted else p.text), maxLines = 1, softWrap = false)
                if (editing) SmallStep("plus", tr("One more")) { onSet(v, n + 1) }
            }
        }
        if (editing) {
            val rest = all.filter { it !in shown }
            if (rest.isNotEmpty()) Box {
                var open by remember { mutableStateOf(false) }
                Box(Modifier.heightIn(min = 38.dp).clip(RoundedCornerShape(8.dp)).background(p.surface2).tap { open = true }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(tr("+ Add"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(p.surface2)) {
                    rest.forEach { v ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(pieceLabel(v, cc), color = p.cat(PIECE_COLORS[v] ?: 0xFF64748BL), fontWeight = FontWeight.SemiBold) }, onClick = { open = false; onSet(v, 1) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallStep(icon: String, label: String, onClick: () -> Unit) {
    val p = P
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(p.surface2).tap(onClick).semanticsLabel(label), contentAlignment = Alignment.Center) { LineIcon(icon, p.text, 14.dp) }
}

/**
 * 19 Dec pick 4A: breaking a bill. Pick what you gave from one pocket; the app guesses what you got (fewest smaller
 * pieces, changeable). Swap only works when both sides add up to the same; the cash amount never changes.
 */
@Composable
internal fun SwapBillsDialog(vm: WalletViewModel, a: Account, onClose: () -> Unit) {
    val p = P
    val cc = Cash.currencyOf(a)
    val hide = vm.data.settings.hideAmounts
    fun cf(x: Long) = Money.format(x, c = cc)
    var fromSaved by remember { mutableStateOf(a.savings == SavingsMode.WHOLE || (a.savings == SavingsMode.PART && a.cashSpend.isEmpty())) }
    var gave by remember { mutableStateOf(mapOf<Int, Int>()) }
    var gotOwn by remember { mutableStateOf<Map<Int, Int>?>(null) }
    var showAll by remember { mutableStateOf(false) }
    val from = Cash.pocket(a, fromSaved)
    val got = gotOwn ?: Cash.swapGuess(a, gave)
    val gs = Cash.total(gave)
    val ns = Cash.total(got)
    val ok = gs > 0 && gs == ns
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(tr("Swap bills"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (a.savings == SavingsMode.PART) Segmented(listOf(false to tr("To spend"), true to tr("Set aside")), fromSaved, { fromSaved = it; gave = emptyMap(); gotOwn = null })
                EvenText(tr("You gave"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                val avail = (cc.bills + cc.coins).sortedDescending().filter { (from[it] ?: 0) > 0 }
                if (avail.isEmpty()) EvenText(tr("Nothing in this pocket yet."), color = p.muted, fontSize = 13.sp)
                avail.forEach { v ->
                    val n = gave[v] ?: 0
                    val max = from[v] ?: 0
                    PieceRow(v, if (hide) "" else tr("of %1\$s", max), n, { gave = (gave + (v to maxOf(0, n - 1))).filterValues { it > 0 }; gotOwn = null },
                        { gave = (gave + (v to minOf(max, n + 1))).filterValues { it > 0 }; gotOwn = null }, cc)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvenText(tr("You got"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (gs > 0) TextButtonSmall(if (showAll) tr("Done") else tr("Change")) { if (!showAll) gotOwn = got; showAll = !showAll }
                }
                if (showAll) (cc.bills + cc.coins).sortedDescending().forEach { v ->
                    val n = got[v] ?: 0
                    PieceRow(v, "", n, { gotOwn = (got + (v to maxOf(0, n - 1))).filterValues { it > 0 } }, { gotOwn = (got + (v to n + 1)).filterValues { it > 0 } }, cc,
                        onSet = { k -> gotOwn = (got + (v to k)).filterValues { it > 0 } })
                } else if (got.isNotEmpty()) PocketChips(got, cc, false)
                if (gs > 0) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (ok) p.posSoft else p.warnSoft).padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineIcon(if (ok) "check" else "adjust", if (ok) p.pos else p.warn, 16.dp)
                    EvenText(maskAmounts(if (ok) tr("%1\$s = %2\$s · your cash stays the same", cf(gs), cf(ns)) else tr("Gave %1\$s, got %2\$s", cf(gs), cf(ns)), hide),
                        color = if (ok) p.pos else p.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                ButtonRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogChoice(tr("Cancel"), Modifier.weight(1f), p.surface2, p.text, onClose)
                    DialogChoice(tr("Swap"), Modifier.weight(1f), if (ok) p.acc else p.surface2, if (ok) p.accInk else p.muted) {
                        if (ok) { vm.update(tr("Bills swapped")) { Cash.swap(it, a.id, fromSaved, gave, got) }; onClose() }
                    }
                }
            }
        },
        confirmButton = {},
        containerColor = p.surface
    )
}

/** 19 Dec pick 6A: the latest cash entries that moved bills, with their bill chips. Tap one to fix its bills. */
@Composable
private fun BillsLately(vm: WalletViewModel, a: Account, hide: Boolean, onPick: (Long) -> Unit) {
    val p = P
    val moves = Cash.recentMoves(vm.data, a.id)
    if (moves.isEmpty()) return
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            EvenText(tr("Bills lately"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            moves.forEachIndexed { i, mv ->
                if (i > 0) Divider()
                Column(Modifier.fillMaxWidth().tap { onPick(mv.tx.id) }.padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(maskAmounts(entryLabel(mv.tx, a), hide), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(dateText(mv.tx.date, vm.today), color = p.muted, fontSize = 12.sp, maxLines = 1)
                    }
                    if (!hide) mv.tx.bills?.let { BillChips(it, a, mv.dir, Modifier.padding(top = 4.dp)) }
                }
            }
        }
    }
}

/** 19 Dec pick 5B: hold the Cash row on Money to see its bills and coins without opening it. */
@Composable
internal fun CashPeekDialog(vm: WalletViewModel, ui: Ui, accountId: String, onClose: () -> Unit) {
    val p = P
    val a = vm.data.accounts.firstOrNull { it.id == accountId } ?: run { onClose(); return }
    val cc = Cash.currencyOf(a)
    val hide = vm.data.settings.hideAmounts
    val both = a.savings == SavingsMode.PART
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(maskAmounts(a.name + " · " + Money.format(vm.ledger.nativeBalance(a.id), c = cc), hide), fontSize = 20.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (a.cashCountedOn == null) EvenText(tr("Tap the bills and coins you have; Save sets your cash to it."), color = p.muted, fontSize = 13.sp)
                else listOf(false, true).filter { sv -> both || sv == (a.savings == SavingsMode.WHOLE) }.forEach { sv ->
                    val m = Cash.pocket(a, sv)
                    if (both) Row(verticalAlignment = Alignment.CenterVertically) {
                        EvenText(if (sv) tr("Set aside") else tr("To spend"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(maskAmounts(Money.format(Cash.total(m), c = cc), hide), style = num(14.sp, FontWeight.SemiBold, if (sv) p.pos else p.text), maxLines = 1)
                    }
                    PocketChips(m, cc, hide)
                }
                ButtonRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogChoice(tr("Close"), Modifier.weight(1f), p.surface2, p.text, onClose)
                    DialogChoice(if (a.cashCountedOn == null) tr("Count my cash") else tr("Open"), Modifier.weight(1f), p.acc, p.accInk) {
                        onClose(); if (a.cashCountedOn == null) ui.countCash = a.id; ui.accountOpen = a.id
                    }
                }
            }
        },
        confirmButton = {},
        containerColor = p.surface
    )
}
