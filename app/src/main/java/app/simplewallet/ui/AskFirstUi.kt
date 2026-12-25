package app.simplewallet.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import app.simplewallet.core.Recurring
import app.simplewallet.core.Life
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AskFirst
import app.simplewallet.core.Money

/**
 * "Did Lohn arrive?" on Home: one card for each recurring payment with "Ask me first" that is due and not
 * booked yet (at most 3, then "N more"). Yes books it, Different amount asks for the amount first, Not yet
 * asks again tomorrow.
 */
@Composable
fun AskFirstCards(vm: WalletViewModel, fmt: Fmt) {
    val list = AskFirst.toAsk(vm.data, vm.today)
    if (list.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (if (all) list else list.take(3)).forEach { w -> AskCard(vm, w, fmt) { other = w.id } }
        if (!all && list.size > 3) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButtonSmall(tr("%1\$s more waiting", list.size - 3)) { all = true }
        }
    }
    val w = other?.let { id -> list.firstOrNull { it.id == id } }
    if (w != null) HowMuchDialog(vm, w.rec, fmt, w.date) { other = null }
}

@Composable
private fun AskCard(vm: WalletViewModel, w: AskFirst.Waiting, fmt: Fmt, onOther: () -> Unit) {
    val p = P
    val d = vm.data
    val r = w.rec
    val acct = vm.ledger.account(r.accountId)?.name ?: ""
    val cat = recCategory(d, r)
    // The amount on its day: a planned price change counts from then on (25 Dec pick 28B).
    val due = Life.on(r, w.date)
    // It came earlier or later than planned (pick 29A): booked on the day picked here.
    var day by remember(r.id, w.date) { mutableStateOf(w.date) }
    var picking by remember { mutableStateOf(false) }
    if (picking) DatePickDialog(day, { day = minOf(it, vm.today) }) { picking = false }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (r.income) p.posSoft else p.surface2), contentAlignment = Alignment.Center) {
                if (cat != null) LineIcon(catIcon(cat), if (r.income) p.pos else p.text, 20.dp)
                else Text(r.name.take(1).uppercase(), color = if (r.income) p.pos else p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                EvenText(if (r.income) tr("Did %1\$s arrive?", r.name) else if (r.isMove) tr("Was %1\$s moved?", r.name) else tr("Was %1\$s paid?", r.name), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                val whenDue = if (w.date == vm.today) tr("Expected today") else tr("Expected %1\$s", dateText(w.date, vm.today))
                EvenText(whenDue + " · " + (if (r.income) tr("into %1\$s", acct) else tr("from %1\$s", acct)), color = p.muted, fontSize = 13.sp)
            }
        }
        Gap(12.dp)
        BigButton(tr("Yes, %1\$s", recAmount(due, fmt)), bg = p.pos, fg = inkOn(p.pos)) {
            vm.update(tr("%1\$s booked", r.name)) { AskFirst.arrived(it, r.id, day, vm.today) }
        }
        Gap(8.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Different amount"), Modifier.weight(1f), onClick = onOther)
            SoftButton(tr("Not yet"), Modifier.weight(1f)) {
                vm.update(tr("I'll ask again tomorrow")) { AskFirst.notYet(it, r.id, vm.today) }
            }
        }
        Gap(4.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            AskLink((if (r.income) tr("Came on %1\$s", dateText(day, vm.today)) else tr("Paid on %1\$s", dateText(day, vm.today))) + " ▾", p.acc) { picking = true }
            Box(Modifier.weight(1f))
            AskLink(if (r.income) tr("Didn't come this time") else tr("Not this time"), p.muted) { skipThisTime(vm, r) }
        }
    }
}

/** "Didn't come this time" (25 Dec pick 29A): nothing is booked, and the next one is asked for on its day. */
internal fun skipThisTime(vm: WalletViewModel, r: Recurring) {
    val next = app.simplewallet.core.Recur.after(r, r.nextDate)
    vm.update(tr("Nothing booked · next %1\$s", dateText(next, vm.today))) { AskFirst.notThisTime(it, r.id) }
}

/**
 * "How much was it?": the usual amount ready to change, for this time or from now on (25 Dec pick 28A), and the day
 * it really came (pick 29A). Also for one that came before its day.
 */
@Composable
internal fun HowMuchDialog(vm: WalletViewModel, r: Recurring, fmt: Fmt, day0: java.time.LocalDate, onClose: () -> Unit) {
    val p = P
    val cur = r.currency?.takeIf { it != Money.currency.code }
    val usual = Life.on(r, r.nextDate)
    var text by remember(r.id) { mutableStateOf(Money.toInput(usual.amountCents)) }
    var forGood by remember(r.id) { mutableStateOf(false) }
    var day by remember(r.id) { mutableStateOf(minOf(day0, vm.today)) }
    var picking by remember { mutableStateOf(false) }
    val cents = Money.parse(text)
    val changed = cents != null && cents > 0 && cents != usual.amountCents
    if (picking) DatePickDialog(day, { day = minOf(it, vm.today) }) { picking = false }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { EvenText(if (r.income) tr("How much did %1\$s bring?", r.name) else tr("How much was %1\$s?", r.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InputField(text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    tr("Amount in %1\$s", cur?.let { app.simplewallet.core.Currency.of(it).symbol } ?: Money.currency.symbol), icon = "cash", numeric = true, bg = p.surface2)
                Pill((if (r.income) tr("Came on %1\$s", dateText(day, vm.today)) else tr("Paid on %1\$s", dateText(day, vm.today))) + " ▾", false, "calendar") { picking = true }
                if (changed) {
                    Segmented(listOf(false to tr("Only this time"), true to tr("From now on")), forGood, { forGood = it }, fitLabels = true)
                    EvenText(if (forGood) tr("Next time it's %1\$s too. What is booked already stays as it is.", recAmount(usual.copy(amountCents = cents!!), fmt))
                        else tr("Only for this time. Next time it's %1\$s again.", recAmount(usual, fmt)), color = p.muted, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButtonSmall(tr("Book it"), if (cents != null && cents > 0) p.acc else p.muted) {
                val c = cents
                if (c != null && c > 0) {
                    vm.update(tr("%1\$s booked", r.name)) { AskFirst.arrived(it, r.id, day, vm.today, c, forGood = forGood && changed) }
                    onClose()
                }
            }
        },
        dismissButton = { TextButtonSmall(tr("Cancel"), p.muted, onClose) },
        containerColor = p.surface
    )
}

/** The two small links under the buttons, narrow enough to share one line. */
@Composable
private fun AskLink(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).tap(onClick).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        EvenText(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
