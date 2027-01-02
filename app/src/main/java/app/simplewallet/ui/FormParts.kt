package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Currency
import app.simplewallet.core.CurrencyInfo
import app.simplewallet.core.Money
import app.simplewallet.core.PadSum
import java.time.LocalDate

/** Accounts everyday money can come from or go to: open ones that aren't a stock account ([keep] stays listed, even archived). */
internal fun payAccounts(vm: WalletViewModel, keep: String? = null): List<Account> =
    vm.data.accounts.filter { it.id == keep || (!it.archived && it.kind != AccountKind.DEPOT) }

/**
 * Which account and which day, the same in every form (25 Dec pick 2A): two buttons side by side, first the account,
 * then the day; a move has its "To" account underneath. The account list shows what's on each one.
 * [onDay] null: the form has no day here. [onNoDate] adds "Later, no date".
 */
@Composable
internal fun WhereWhen(
    vm: WalletViewModel, label: String, accounts: List<Account>, acct: String?, onAcct: (String) -> Unit,
    day: LocalDate? = null, onDay: ((LocalDate) -> Unit)? = null, onNoDate: (() -> Unit)? = null, dayLabel: String = tr("When"),
    to: String? = null, toAccounts: List<Account> = emptyList(), onTo: ((String) -> Unit)? = null,
    /** What the day button says instead (e.g. "from 1 Jan"). */ dayText: String? = null
) {
    var open by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val a = accounts.firstOrNull { it.id == acct } ?: vm.data.accounts.firstOrNull { it.id == acct }
            FormButton(label, a?.name ?: tr("Pick an account"), a?.icon ?: "bank", a?.let { P.accountColor(vm.data, it.id) }) { open = "from" }
            if (onDay != null) FormButton(dayLabel, dayText ?: if (day == null) tr("No date yet") else if (day == vm.today) tr("Today") else dateText(day, vm.today), "calendar", null) { open = "day" }
        }
        if (onTo != null) Row {
            val a = toAccounts.firstOrNull { it.id == to } ?: vm.data.accounts.firstOrNull { it.id == to }
            FormButton(tr("To"), a?.name ?: tr("Pick an account"), a?.icon ?: "bank", a?.let { P.accountColor(vm.data, it.id) }) { open = "to" }
        }
    }
    when (open) {
        "from" -> AccountList(vm, label, accounts, acct, onClose = { open = null }) { onAcct(it); open = null }
        "to" -> AccountList(vm, tr("To"), toAccounts, to, onClose = { open = null }) { onTo?.invoke(it); open = null }
        "day" -> DayList(vm, dayLabel, day, { onDay?.invoke(it) }, onNoDate) { open = null }
    }
}

/** Today, Yesterday, Tomorrow, another day, and "Later, no date" where a form can do without one ([onNoDate]). */
@Composable
internal fun DayList(vm: WalletViewModel, title: String, day: LocalDate?, onDay: (LocalDate) -> Unit, onNoDate: (() -> Unit)?, onClose: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val t = vm.today
    BottomPanel(title, onClose) {
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                listOf(tr("Today") to t, tr("Yesterday") to t.minusDays(1), tr("Tomorrow") to t.plusDays(1)).forEach { (name, x) ->
                    PickRow(name, rowDate(x, t).takeIf { it != name }, day == x) { onDay(x); onClose() }
                    Divider()
                }
                val other = day?.takeIf { it !in listOf(t, t.minusDays(1), t.plusDays(1)) }
                PickRow(tr("Other day"), other?.let { dateText(it, t) }, other != null) { picking = true }
                if (onNoDate != null) { Divider(); PickRow(tr("Later, no date"), null, day == null) { onNoDate(); onClose() } }
            }
        }
    }
    if (picking) DatePickDialog(day ?: t, { onDay(it); onClose() }) { picking = false }
}

/** One of the buttons of [WhereWhen]: a small label, then the pick with its picture and ▾. */
@Composable
internal fun RowScope.FormButton(label: String, value: String, icon: String, tint: androidx.compose.ui.graphics.Color?, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(p.surface)
            .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(14.dp)) else Modifier)
            .semantics(mergeDescendants = true) { role = Role.Button }.semanticsLabel("$label: $value, " + tr("tap to change")).tap(onClick)
            .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        LineIcon(icon, tint ?: p.muted, 20.dp)
        Column(Modifier.weight(1f)) {
            Text(label, color = p.muted, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LineIcon("down", p.muted, 14.dp)
    }
}

/** Only the day, for a form whose account is fixed: the same button and list as in [WhereWhen]. */
@Composable
internal fun RowScope.DayButton(vm: WalletViewModel, day: LocalDate, label: String = tr("When"), onDay: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FormButton(label, if (day == vm.today) tr("Today") else dateText(day, vm.today), "calendar", null) { open = true }
    if (open) DayList(vm, label, day, onDay, null) { open = false }
}

/** The accounts with what's on each of them; tap one and it closes. */
@Composable
internal fun AccountList(vm: WalletViewModel, title: String, accounts: List<Account>, picked: String?, onClose: () -> Unit, onPick: (String) -> Unit) {
    BottomPanel(title, onClose) { AccountRows(vm, accounts, picked, onPick) }
}

@Composable
internal fun AccountRows(vm: WalletViewModel, accounts: List<Account>, picked: String?, onPick: (String) -> Unit) {
    val p = P
    val l = vm.ledger
    Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
            accounts.forEachIndexed { i, a ->
                if (i > 0) Divider()
                val cur = l.curOf(a)?.let { Currency.of(it) } ?: Money.currency
                val x = l.nativeCash(a.id).takeIf { a.kind == AccountKind.DEPOT } ?: l.nativeBalance(a.id)
                PickRow(a.name, null, a.id == picked, icon = a.icon, tint = p.accountColor(vm.data, a.id),
                    end = maskAmounts((if (x < 0) "−" else "") + Money.format(kotlin.math.abs(x), c = cur), vm.data.settings.hideAmounts)) { onPick(a.id) }
            }
        }
    }
}

/** A row in a pick list: picture, name, something on the right, and a check on the picked one. */
@Composable
internal fun PickRow(title: String, sub: String?, on: Boolean, icon: String? = null, tint: androidx.compose.ui.graphics.Color? = null, end: String? = null, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) { selected = on; role = Role.RadioButton }.tap(onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) LineIcon(icon, tint ?: p.muted, 22.dp)
        Column(Modifier.weight(1f)) {
            Text(title, color = if (on) p.acc else p.text, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = p.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (end != null) Text(end, style = num(14.sp, FontWeight.Medium, p.muted), maxLines = 1, softWrap = false)
        if (on) LineIcon("check", p.acc, 18.dp) else Spacer(Modifier.size(18.dp))
    }
}

/** What was typed as a sum, "12,50 + 3,20", as the app shows numbers. */
internal fun sumDisplay(sum: String): String {
    val out = StringBuilder(); val num = StringBuilder()
    fun end() { if (num.isNotEmpty()) out.append(inputDisplay(num.toString())); num.clear() }
    for (c in sum) if (c == PadSum.PLUS || c == PadSum.MINUS) { end(); out.append(" ").append(c).append(" ") } else num.append(c)
    end()
    return out.toString().trim()
}

/**
 * The number pad of every form (25 Dec pick 5B): digits with ⌫, + and − down the right side, and 00 and = in the last
 * row. [onKey] gets the key for [PadSum.press]. [cents] false hides the decimal key (yen).
 */
@Composable
internal fun BigPad(height: Dp, cents: Boolean = Money.currency.cents, decimal: Char = Money.currency.decimal, onKey: (Char) -> Unit) {
    val p = P
    val rows = listOf(listOf('1', '2', '3', '<'), listOf('4', '5', '6', PadSum.PLUS), listOf('7', '8', '9', PadSum.MINUS), listOf(if (cents) ',' else ' ', '0', 'd', '='))
    Column(Modifier.fillMaxWidth().height(height), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    if (k == ' ') { Spacer(Modifier.weight(1f)); return@forEach }
                    val side = k == '<' || k == PadSum.PLUS || k == PadSum.MINUS || k == '='
                    val says = when (k) { '<' -> tr("Delete digit"); PadSum.PLUS -> tr("Plus"); PadSum.MINUS -> tr("Minus"); '=' -> tr("Equals"); 'd' -> "00"; ',' -> decimal.toString(); else -> k.toString() }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(if (side) p.surface2 else p.surface)
                            .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(16.dp)) else Modifier)
                            .semanticsLabel(says).tap { onKey(k) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (k == '<') LineIcon("backspace", p.text, 24.dp)
                        else Text(if (k == 'd') "00" else if (k == ',') decimal.toString() else k.toString(), style = num(24.sp, FontWeight.Medium, if (side) p.acc else p.text))
                    }
                }
            }
        }
    }
}

/** Pad height that fits the screen: shorter keys on short phones. */
@Composable
internal fun padHeight(): Dp = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 720) 180.dp else 224.dp

/**
 * A form's main amount (25 Dec pick 5B): looks like a field, but a tap opens the same big number and pad as on +, with
 * + and −. A tap on the currency sign changes the currency where the form can ([onCurrency] gets a code).
 */
@Composable
internal fun AmountField(
    value: String, onValue: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, cur: CurrencyInfo = Money.currency,
    /** Currencies to choose from, the shown one included. */ currencies: List<String> = emptyList(), onCurrency: ((String) -> Unit)? = null,
    bg: androidx.compose.ui.graphics.Color = P.surface, /** Minus amounts can be typed too. */ signed: Boolean = false
) {
    val p = P
    var open by remember { mutableStateOf(false) }
    var curOpen by remember { mutableStateOf(false) }
    val canCur = onCurrency != null
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(14.dp)) else Modifier)
            .semanticsLabel(placeholder + if (value.isNotEmpty()) ": " + inputDisplay(value) + " " + cur.symbol else "").tap { open = true }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LineIcon("cash", p.muted, 18.dp)
        if (value.isEmpty()) Text(placeholder, color = p.muted, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        else Text(inputDisplay(value), style = num(19.sp, FontWeight.SemiBold, p.text), maxLines = 1, modifier = Modifier.weight(1f))
        Box(
            (if (canCur) Modifier.touch48().clip(RoundedCornerShape(10.dp)).background(p.surface2).semanticsLabel(tr("Change currency")).tap { curOpen = true } else Modifier)
                .padding(horizontal = 9.dp, vertical = 5.dp)
        ) { Text(cur.symbol + if (canCur) " ▾" else "", color = if (canCur) p.acc else p.muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
    if (curOpen) CurrencyListDialog(tr("Currency"), setOf(cur.code), multi = false, first = currencies.ifEmpty { listOf(cur.code) }.distinct(),
        onPick = { c -> onCurrency?.invoke(c); curOpen = false }, onClose = { curOpen = false })
    if (open) {
        // What is on the pad, while it's open; the form gets its total with every key.
        var sum by remember { mutableStateOf(value) }
        fun key(k: Char) { sum = PadSum.press(sum, k); onValue(PadSum.total(sum)) }
        BottomPanel(placeholder, onClose = { open = false }) {
            val total = PadSum.total(sum)
            val shown = if (total.isEmpty()) "0" else inputDisplay(total)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val size = fitSize(shown, 48.sp, 8)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FitLine(shown, num(size, FontWeight.SemiBold, p.text), Modifier.alignByBaseline())
                    Text(cur.symbol + if (canCur) " ▾" else "", style = num((size.value / 2).sp, FontWeight.Medium, if (canCur) p.acc else p.muted),
                        modifier = Modifier.alignByBaseline().then(if (canCur) Modifier.touch48().clip(RoundedCornerShape(10.dp)).semanticsLabel(tr("Change currency")).tap { curOpen = true }.padding(horizontal = 6.dp) else Modifier))
                }
                if (PadSum.isSum(sum)) Text(sumDisplay(sum), color = p.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
                if (signed) SoftButton(tr("± Plus / minus"), bg = p.surface) { key('=');  sum = Money.press(sum, '-'); onValue(sum) }
            }
            BigPad(padHeight(), cur.cents, cur.decimal) { key(it) }
            BigButton(tr("Done")) { open = false }
        }
    }
}

/**
 * "Paid" or "Received" in the form of something that waits: books it now. Two looks, chosen in Settings: the amount in
 * brackets, or a small second line saying what happens.
 */
@Composable
internal fun PaidButton(vm: WalletViewModel, into: Boolean, money: String, account: String, label: String = if (into) tr("Received") else tr("Paid"), onClick: (java.time.LocalDate) -> Unit) {
    val hide = vm.data.settings.hideAmounts
    val two = vm.data.settings.paidStyle == app.simplewallet.core.PaidStyle.TWO_LINES
    var other by remember { mutableStateOf(false) }
    if (other) DatePickDialog(vm.today, { other = false; onClick(minOf(it, vm.today)) }) { other = false }
    BigButton(
        if (two) label else maskAmounts("$label ($money)", hide), true, Modifier.fillMaxWidth(), bg = P.accSoft, fg = P.acc,
        sub = if (!two) null else maskAmounts(if (into) tr("adds %1\$s to %2\$s now", money, account) else tr("takes %1\$s off %2\$s now", money, account), hide), onClick = { onClick(vm.today) }
    )
    // Paid on Friday, logged on Sunday (25 Dec pick 73 A).
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextButtonSmall(tr("It was on another day")) { other = true } }
}
