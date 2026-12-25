@file:OptIn(ExperimentalLayoutApi::class)

package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.SavingsMode
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import app.simplewallet.core.CardBill
import app.simplewallet.core.Instalments
import app.simplewallet.core.Life
import app.simplewallet.core.Loan
import app.simplewallet.core.Loans
import app.simplewallet.core.Recurring
import app.simplewallet.core.RepeatUnit
import app.simplewallet.core.Stock
import app.simplewallet.core.StockQuotes
import app.simplewallet.core.Thing
import app.simplewallet.core.Things
import app.simplewallet.core.TxKind
import java.time.LocalDate

// ---------------- the card's statement (25 Dec pick 65 A) ----------------

/** What is taken next and what comes a month later, then the two days it depends on. */
@Composable
internal fun CardBillPart(vm: WalletViewModel, fmt: Fmt, a: Account) {
    val p = P
    val b = CardBill.of(vm.data, a, vm.today)
    var pick by remember(a.id) { mutableStateOf<String?>(null) }
    @Composable fun line(title: String, sub: String, amount: Long, main: Boolean) =
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = if (main) p.text else p.muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(sub, color = p.muted, fontSize = 12.sp)
            }
            Text(fmt.big(amount), style = num(16.sp, FontWeight.SemiBold, if (main) p.text else p.muted))
        }
    if (b != null && (b.cents > 0 || b.nextCents > 0)) Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
            if (b.cents > 0) line(tr("Will be taken on %1\$s", rowDate(b.takeOn, vm.today)), b.until?.let { tr("Purchases until %1\$s", rowDate(it, vm.today)) } ?: tr("Everything on the card"), b.cents, true)
            if (b.nextCents > 0 && b.until != null) {
                if (b.cents > 0) Divider()
                line(tr("Comes on %1\$s", rowDate(b.nextOn, vm.today)), tr("Purchases since %1\$s", rowDate(b.until!!.plusDays(1), vm.today)), b.nextCents, false)
            }
        }
    }
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            NavRow(if (a.payDay > 0) tr("Pays itself on the %1\$s", dayOrd(a.payDay)) else tr("Pays itself"), if (a.payDay > 0) "" else tr("Off")) { pick = "pay" }
            if (a.payDay > 0) {
                Divider()
                NavRow(if (a.statementDay > 0) tr("Statement ends on the %1\$s", dayOrd(a.statementDay)) else tr("Statement ends"), if (a.statementDay > 0) "" else tr("Not set"),
                    sub = if (a.statementDay > 0) null else tr("Until then, everything on the card is taken")) { pick = "stmt" }
            }
        }
    }
    pick?.let { w ->
        val pay = w == "pay"
        BottomPanel(if (pay) tr("Which day is it paid off?") else tr("Which day does the statement end?"), { pick = null }) {
            EvenText(if (pay) tr("The day your bank takes the money. A shorter month uses its last day.") else tr("It's on your card statement. What you buy after that day is taken a month later."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
            DayGrid(if (pay) a.payDay else a.statementDay) { day ->
                pick = null
                if (pay) vm.update(tr("Paid off on the %1\$s each month", dayOrd(day))) { Ops.setPayDay(it, a.id, day, vm.today) }
                else vm.update(tr("Statement ends on the %1\$s", dayOrd(day))) { CardBill.setStatement(it, a.id, day) }
            }
            if ((if (pay) a.payDay else a.statementDay) > 0) SoftButton(if (pay) tr("Pay off by hand") else tr("Take everything each time"), Modifier.fillMaxWidth()) {
                pick = null
                if (pay) vm.update(tr("Pay off by hand")) { Ops.setPayDay(it, a.id, 0, vm.today) } else vm.update(tr("Saved")) { CardBill.setStatement(it, a.id, 0) }
            }
        }
    }
}

// ---------------- loans (25 Dec pick 66 A) ----------------

private fun rate(t: String): Double? = t.trim().replace(',', '.').ifEmpty { "0" }.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..100.0 }

/** The form of a loan: a new one, or [old] to change (what is open now is under "Correct"). */
@Composable
internal fun LoanForm(vm: WalletViewModel, old: Loan?, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    var name by remember { mutableStateOf(old?.name ?: "") }
    var open by remember { mutableStateOf("") }
    var total by remember { mutableStateOf(old?.let { Money.toInput(it.totalCents) } ?: "") }
    var rateText by remember { mutableStateOf(old?.rate?.takeIf { it > 0 }?.let { rateText(it) } ?: "") }
    /** "new", "none" or the id of a recurring payment. */
    var pay by remember { mutableStateOf(old?.recId?.takeIf { id -> d.recurring.any { it.id == id } } ?: if (old == null) "new" else "none") }
    var each by remember { mutableStateOf("") }
    var first by remember { mutableStateOf(vm.today.plusMonths(1).withDayOfMonth(1)) }
    var acct by remember { mutableStateOf(d.settings.defaultAccountId) }
    val have = d.recurring.filter { r -> !r.income && !r.isMove && r.stockId == null && (!Life.isOver(r) || r.id == old?.recId) && d.loans.none { it.recId == r.id && it.id != old?.id } }
    BottomPanel(if (old == null) tr("Add a loan") else tr("Change %1\$s", old.name), guarded(vm, name, open, total, rateText, pay, each, first, acct, onClose = onClose)) {
        InputField(name, { name = it }, tr("Name, e.g. Car loan"), icon = "pencil")
        if (old == null) AmountField(open, { open = it }, tr("Still owed now"))
        AmountField(total, { total = it }, tr("Borrowed in all (optional)"))
        InputField(rateText, { v -> rateText = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("Interest per year, e.g. 4,5 (optional)"), icon = "percent", numeric = true)
        EvenText(tr("Which payment pays it back?"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(tr("+ New payment"), pay == "new") { pay = "new" }
            have.take(8).forEach { r -> Pill(r.name + " · " + Money.format(vm.ledger.mainAmount(r)), pay == r.id, "repeat") { pay = r.id } }
            Pill(tr("None yet"), pay == "none") { pay = "none" }
        }
        if (pay == "new") {
            AmountField(each, { each = it }, tr("Payment each month"))
            WhereWhen(vm, tr("From"), payAccounts(vm).filter { it.kind != AccountKind.CARD }, acct, { acct = it }, first, { first = it }, dayLabel = tr("First payment"))
        }
        val left = if (old == null) Money.parse(open) else Loans.state(vm.ledger, old).left
        val all = Money.parse(total) ?: 0L
        val pr = rate(rateText)
        val e = Money.parse(each)
        val problem = when {
            name.isBlank() -> tr("Type a name")
            old == null && (left == null || left <= 0) -> tr("Type what you still owe")
            pr == null -> tr("Check the interest")
            pay == "new" && (e == null || e <= 0) -> tr("Type the monthly payment")
            else -> null
        }
        FormFooter {
            BigButton(problem ?: if (old == null) tr("Add loan") else tr("Save"), problem == null) {
                val rec = if (pay == "new") Recurring("", name.trim(), e!!, 1, RepeatUnit.MONTH, first, acct, REC_COLORS[0]) else null
                val id = pay.takeIf { it != "new" && it != "none" }
                vm.update(if (old == null) tr("Added %1\$s", name.trim()) else tr("Saved")) { d0 ->
                    if (old == null) Loans.add(d0, name, all, left!!, pr!!, id, rec, vm.today)
                    else {
                        val d1 = if (rec != null) Ops.addRecurring(d0, rec) else d0
                        // Another payment counts from now on: what is open today stays.
                        val rid = if (rec != null) d1.recurring.last().id else id
                        val x = old.copy(name = name.trim(), totalCents = maxOf(all, left!!), rate = pr!!, recId = rid)
                        val same = rid == old.recId && pr == old.rate
                        Ops.processRecurring(Loans.edit(d1, if (same) x else x.copy(openCents = left, afterId = d1.nextId - 1), vm.today), vm.today)
                    }
                }
                onClose()
            }
        }
        if (old != null) SoftButton(tr("Delete"), Modifier.fillMaxWidth(), fg = p.warn) {
            vm.ask(tr("Delete %1\$s?", old.name), tr("Its payments stay, and the recurring payment goes on."), tr("Delete")) { vm.update(tr("%1\$s deleted", old.name)) { Loans.delete(it, old.id) }; onClose() }
        }
    }
}

/** A loan like an account: what is open, how far it is, what the next payment does, and its payments. */
@Composable
internal fun LoanSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt, id: String, onClose: () -> Unit) {
    val p = P
    val x = vm.data.loans.firstOrNull { it.id == id } ?: return
    val s = Loans.state(vm.ledger, x)
    val r = Loans.payment(vm.data, x)
    var form by remember { mutableStateOf<String?>(null) }
    if (form == "edit") LoanForm(vm, x) { form = null }
    if (form == "extra" || form == "correct") LoanAmount(vm, x, s.left, form == "extra") { form = null }
    BottomPanel(x.name, onClose) {
        EvenText(loanSub(vm, x), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Text((if (s.left > 0) "−" else "") + fmt.big(s.left), style = num(34.sp, FontWeight.Medium, p.text), modifier = Modifier.padding(horizontal = 4.dp))
        Card {
            val back = (x.totalCents - s.left).coerceAtLeast(0)
            ProgressBar(if (x.totalCents > 0) (back.toFloat() / x.totalCents).coerceIn(0f, 1f) else 1f, p.pos, p.surface2, height = 8.dp)
            Gap(8.dp)
            EvenText(tr("%1\$s of %2\$s paid back", fmt.big(back), fmt.big(x.totalCents)) + when {
                s.left == 0L -> " · " + tr("done")
                s.doneOn != null -> " · " + tr("done in %1\$s", s.doneOn!!.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, appLocale()) + " " + s.doneOn!!.year)
                else -> ""
            }, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            if (s.left > 0 && s.payCents > 0) {
                Gap(8.dp); Divider(); Gap(8.dp)
                SumLine(tr("Next payment, %1\$s", rowDate(r!!.nextDate, vm.today)), fmt.small(s.payCents), p.text)
                if (x.rate > 0) {
                    SumLine(tr("of it lowers the debt"), fmt.small(s.lowers), p.text)
                    SumLine(tr("of it interest (%1\$s)", pct(rateText(x.rate))), fmt.small(s.interest), p.text)
                }
                if (s.doneOn == null && r.currency == null) EvenText(tr("This payment only covers the interest, so the loan never gets smaller."), color = p.warn, fontSize = 13.sp)
            } else if (s.left > 0) {
                Gap(8.dp)
                EvenText(tr("No payment pays it back yet. Tap Change to pick one."), color = p.muted, fontSize = 13.sp)
            }
        }
        if (s.paid.isNotEmpty()) {
            var all by remember { mutableStateOf(false) }
            HistoryCard(tr("Payments")) {
                s.paid.take(if (all) s.paid.size else 5).forEachIndexed { i, y ->
                    if (i > 0) Divider()
                    HistoryRow(rowDate(y.tx.date, vm.today), if (Loans.isExtra(y.tx)) tr("Paid extra") else tr("Payment"), tr("%1\$s left after it", fmt.small(y.left)), "−" + fmt.small(y.tx.amountCents), p.text, action = tr("Change")) { onClose(); ui.entry = Entry.Edit(y.tx.id) }
                }
                if (s.paid.size > 5) HistoryMore(if (all) tr("Show less") else tr("See all %1\$s", s.paid.size)) { all = !all }
            }
        }
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.left > 0) SoftButton(tr("Paid extra"), Modifier.weight(1f)) { form = "extra" }
            SoftButton(tr("Correct"), Modifier.weight(1f)) { form = "correct" }
            SoftButton(tr("Change"), Modifier.weight(1f)) { form = "edit" }
        }
        EvenText(tr("Counts in your net worth, not in what you can spend."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

internal fun loanSub(vm: WalletViewModel, x: Loan): String = Loans.payment(vm.data, x)?.let { tr("Loan · paid from %1\$s", vm.ledger.account(it.accountId)?.name ?: "–") } ?: tr("Loan")

/** "Paid extra" (books it) or "Correct" (what the bank says is open). */
@Composable
private fun LoanAmount(vm: WalletViewModel, x: Loan, left: Long, extra: Boolean, onClose: () -> Unit) {
    val p = P
    var amount by remember { mutableStateOf(if (extra) "" else Money.toInput(left)) }
    var acct by remember { mutableStateOf(Loans.payment(vm.data, x)?.accountId ?: vm.data.settings.defaultAccountId) }
    var day by remember { mutableStateOf(vm.today) }
    val c = Money.parse(amount)
    BottomPanel(if (extra) tr("Paid extra") else tr("Correct"), guarded(vm, amount, acct, day, onClose = onClose)) {
        EvenText(if (extra) tr("All of it lowers the loan, so it's done sooner. It leaves the account, but not your monthly limit.") else tr("Type what your bank says is still open."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
        AmountField(amount, { amount = it }, if (extra) tr("Amount") else tr("Still owed now"))
        if (extra) WhereWhen(vm, tr("From"), payAccounts(vm).filter { it.kind != AccountKind.CARD }, acct, { acct = it }, day, { day = minOf(it, vm.today) })
        val more = extra && c != null && c > left
        FormFooter {
            BigButton(if (c == null || (extra && c <= 0)) tr("Enter an amount") else if (more) tr("Only %1\$s is still open", Money.format(left)) else if (extra) tr("Pay %1\$s extra", Money.format(c)) else tr("Set to %1\$s", Money.format(c)), c != null && (!extra || c > 0) && !more) {
                if (extra) vm.update(tr("Paid %1\$s extra", Money.format(c!!))) { Loans.extra(it, x.id, c, acct, day, vm.today) }
                else vm.update(tr("Saved")) { Loans.correct(it, x.id, c!!, vm.today) }
                onClose()
            }
        }
    }
}

// ---------------- things you own (25 Dec pick 70 A) ----------------

private val THING_ICONS = listOf("tag", "car", "home", "cash", "star", "phone", "gamepad", "music")

@Composable
internal fun ThingForm(vm: WalletViewModel, old: Thing?, onClose: () -> Unit) {
    val p = P
    var name by remember { mutableStateOf(old?.name ?: "") }
    var value by remember { mutableStateOf(old?.let { Money.toInput(it.valueCents) } ?: "") }
    var icon by remember { mutableStateOf(old?.icon ?: "tag") }
    val c = Money.parse(value)
    BottomPanel(old?.name ?: tr("Something you own"), guarded(vm, name, value, icon, onClose = onClose)) {
        if (old != null) EvenText(tr("You typed it on %1\$s", dateText(old.valuedOn, vm.today)), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
        InputField(name, { name = it }, tr("Name, e.g. Car or Gold"), icon = "pencil")
        AmountField(value, { value = it }, tr("Worth now"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            THING_ICONS.forEach { i -> Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).tap { icon = i }) { Chip(i, if (i == icon) p.acc else p.surface2, if (i == icon) p.accInk else p.text, 44.dp, 20.dp) } }
        }
        EvenText(tr("Counts in your net worth. Never as free money or savings."), color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
        val ok = name.isNotBlank() && c != null && c >= 0
        FormFooter {
            BigButton(if (name.isBlank()) tr("Type a name") else if (c == null) tr("Type what it's worth") else if (old == null) tr("Add") else tr("Save"), ok) {
                vm.update(if (old == null) tr("Added %1\$s", name.trim()) else tr("Saved")) { if (old == null) Things.add(it, name, c!!, vm.today, icon) else Things.edit(it, old.id, name, c!!, vm.today, icon) }
                onClose()
            }
        }
        if (old != null) SoftButton(tr("Delete"), Modifier.fillMaxWidth(), fg = p.warn) {
            vm.ask(tr("Delete %1\$s?", old.name), null, tr("Delete")) { vm.update(tr("%1\$s deleted", old.name)) { Things.delete(it, old.id) }; onClose() }
        }
    }
}

/** "Things you own" under the accounts on Money; only there once you added one. */
@Composable
internal fun ThingsPart(vm: WalletViewModel, fmt: Fmt) {
    val p = P
    val d = vm.data
    var open by remember { mutableStateOf<String?>(null) }
    if (open == "+") ThingForm(vm, null) { open = null }
    open?.let { id -> d.things.firstOrNull { it.id == id }?.let { x -> ThingForm(vm, x) { open = null } } }
    if (d.things.isEmpty()) return
    SectionLabel(tr("Things you own")) { TextButtonSmall(tr("+ Add")) { open = "+" } }
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            d.things.forEachIndexed { i, x ->
                if (i > 0) Divider()
                MoneyRow(x.icon, x.name, fmt.big(x.valueCents), tr("You typed it · %1\$s", x.valuedOn.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, appLocale()) + if (x.valuedOn.year != vm.today.year) " " + x.valuedOn.year else "")) { open = x.id }
            }
        }
    }
}

/** A row like an account's: picture, name, amount, one grey line. */
@Composable
internal fun MoneyRow(icon: String, name: String, amount: String, sub: String, amountColor: androidx.compose.ui.graphics.Color? = null, onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().tap(onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(icon, p.surface2, p.text)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(amount, style = num(16.sp, FontWeight.SemiBold, amountColor ?: p.text), maxLines = 1, softWrap = false)
            }
            Text(sub, color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
        }
    }
}

// ---------------- stocks (25 Dec picks 71 A, 72 A) ----------------

private val SHARE_COLORS = listOf(0xFFA78BFA, 0xFF38BDF8, 0xFFFBBF24, 0xFF34D399, 0xFFF472B6, 0xFFFB923C)

/** The colour of a stock's part, the same on the bar and at its row. */
@Composable
internal fun shareColor(a: Account, s: Stock) = P.cat(SHARE_COLORS[a.stocks.filter { it.valueCents > 0 }.sortedByDescending { it.valueCents }.indexOfFirst { it.id == s.id }.coerceAtLeast(0) % SHARE_COLORS.size])

/** What part of the account each stock is, in whole percent; the cash is under "". */
internal fun shareParts(a: Account, cash: Long): Map<String, Int> {
    val parts = a.stocks.filter { it.valueCents > 0 }.map { it.id to it.valueCents } + listOf("" to cash.coerceAtLeast(0))
    if (parts.sumOf { it.second } <= 0) return emptyMap()
    return parts.map { it.first }.zip(percentsTo100(parts.map { it.second })).toMap()
}

/** One bar with a part for each stock; says so when more than half is in one. */
@Composable
internal fun DepotBar(vm: WalletViewModel, a: Account) {
    val p = P
    val own = a.stocks.filter { it.valueCents > 0 }.sortedByDescending { it.valueCents }
    val cash = if (a.coinsOnly) 0L else vm.ledger.nativeCash(a.id).coerceAtLeast(0)
    val sum = own.sumOf { it.valueCents } + cash
    if (own.isEmpty() || (own.size == 1 && cash == 0L)) return
    Card {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(7.dp)).background(p.surface2), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            own.forEach { s -> Box(Modifier.weight((s.valueCents.toFloat() / sum).coerceAtLeast(0.01f)).height(14.dp).background(shareColor(a, s))) }
            if (cash > 0) Box(Modifier.weight((cash.toFloat() / sum).coerceAtLeast(0.01f)).height(14.dp).background(p.muted))
        }
        own.first().takeIf { own.size > 1 && it.valueCents * 2 > sum }?.let { Gap(8.dp); EvenText(tr("More than half is in %1\$s.", it.name), color = p.muted, fontSize = 13.sp) }
    }
}

/** How the price went, with a circle for each time you bought. Goes online by itself only with Live data on. */
@Composable
internal fun PriceLine(vm: WalletViewModel, s: Stock) {
    val sym = s.symbol ?: return
    val p = P
    var span by remember(s.id) { mutableStateOf(StockQuotes.Span.YEAR) }
    var asked by remember(s.id) { mutableStateOf(false) }
    val live = vm.data.settings.liveRates || asked
    LaunchedEffect(sym, span, live) { if (live) vm.loadHistory(sym, span) }
    val line = vm.histories[sym + span.name]
    if (!live && line == null) { SoftButton(tr("Show how the price went"), Modifier.fillMaxWidth(), fg = p.acc) { asked = true }; return }
    Card {
        if (line == null || line.size < 2) Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
            EvenText(if (line == null) tr("Getting the prices…") else tr("No prices right now. Are you online?"), color = p.muted, fontSize = 13.sp)
        } else {
            val up = line.last().price >= line.first().price
            val col = if (up) p.pos else p.warn
            // Bought shares that count: no splits, sales or dividends.
            val buys = vm.data.txs.filter { t -> t.kind == TxKind.TRADE && t.trade?.stockId == s.id && t.trade!!.shares > 0 && t.trade!!.split <= 0 }.map { it.date }.distinct().mapNotNull { StockQuotes.spot(line, it) }
            val change = (line.last().price / line.first().price - 1) * 100
            val dot = p.acc; val inside = p.surface
            Canvas(Modifier.fillMaxWidth().height(110.dp).semanticsLabel(tr("Price: %1\$s", signedPct(change)))) {
                val pad = 7.dp.toPx()
                val lo = line.minOf { it.price }; val hi = line.maxOf { it.price }
                val a = line.first().day.toEpochDay(); val b = line.last().day.toEpochDay()
                fun at(x: Float, price: Double) = Offset(pad + x * (size.width - 2 * pad), pad + ((hi - price) / (hi - lo).coerceAtLeast(1e-9)).toFloat() * (size.height - 2 * pad))
                val pts = line.map { at((it.day.toEpochDay() - a).toFloat() / (b - a), it.price) }
                val path = Path().apply { pts.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                val fill = Path().apply { addPath(path); lineTo(pts.last().x, size.height); lineTo(pts.first().x, size.height); close() }
                drawPath(fill, Brush.verticalGradient(listOf(col.copy(alpha = 0.28f), col.copy(alpha = 0.04f))))
                drawPath(path, col, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                buys.forEach { (x, y) -> val o = at(x, y); drawCircle(inside, 5.dp.toPx(), o); drawCircle(dot, 5.dp.toPx(), o, style = Stroke(2.dp.toPx())) }
            }
            Gap(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (buys.isNotEmpty()) { Canvas(Modifier.size(10.dp)) { drawCircle(dot, 4.dp.toPx(), style = Stroke(2.dp.toPx())) }; EvenText(tr("your purchases"), color = p.muted, fontSize = 12.sp) }
                Box(Modifier.weight(1f))
                Text(signedPct(change), color = col, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Gap(8.dp)
        Segmented(listOf(StockQuotes.Span.MONTH to tr("1 month"), StockQuotes.Span.YEAR to tr("1 year"), StockQuotes.Span.TWO to tr("2 years")), span, { span = it }, height = 40.dp, fontSize = 13.sp)
    }
}

// ---------------- the day it happened (25 Dec pick 73 A) ----------------

/** "Today | Yesterday | Fri 18 Dec ▾": never a day ahead. */
@Composable
internal fun PastDay(vm: WalletViewModel, day: LocalDate, onDay: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val t = vm.today
    val other = day != t && day != t.minusDays(1)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(tr("Today"), day == t) { onDay(t) }
        Pill(tr("Yesterday"), day == t.minusDays(1)) { onDay(t.minusDays(1)) }
        Pill((if (other) dateText(day, t) else tr("Other day")) + " ▾", other) { picking = true }
    }
    if (picking) DatePickDialog(day, { onDay(minOf(it, t)); picking = false }) { picking = false }
}

// ---------------- instalments (25 Dec pick 67 A) ----------------

/** Only a new purchase in your own currency, paid from an account, and not split. */
internal fun canPart(vm: WalletViewModel, e: Entry, f: Form): Boolean =
    e is Entry.New && f.kind == TxKind.OUT && f.foreign == null && !f.noBudget && f.inBudget == null && f.split.isEmpty() && f.people.isEmpty() &&
        !f.noDate && !f.date.isAfter(vm.today) && vm.data.accounts.firstOrNull { it.id == f.acct }.let { it != null && it.kind != AccountKind.CASH && it.currency == null }

internal fun partsOn(vm: WalletViewModel, e: Entry, f: Form): Boolean = f.parts > 1 && canPart(vm, e, f)

internal fun instalmentText(amt: Long, n: Int): String = "$n × " + Money.format(Instalments.each(amt, n))

@Composable
internal fun InstalmentCard(f: Form, amt: Long) {
    val p = P
    var pick by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(p.surface).padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
        ToggleRow(tr("Paid in instalments"), null, true, { f.parts = 0 })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(tr("%1\$s months", f.parts) + " ▾", true) { pick = true }
            if (amt >= f.parts) Text(tr("%1\$s each", Money.format(Instalments.each(amt, f.parts))), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Gap(8.dp)
        EvenText(tr("The first part is paid now, then one each month. It stops by itself after the last one."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
    }
    if (pick) BottomPanel(tr("In how many months?"), { pick = false }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf(2, 3, 4, 5, 6, 8, 9, 10, 12, 18, 20, 24, 30, 36, 48, 60, 72)).forEach { n -> Pill("$n", n == f.parts) { f.parts = n; pick = false } }
        }
    }
}
