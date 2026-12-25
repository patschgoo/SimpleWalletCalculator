package app.simplewallet.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import app.simplewallet.core.Coming
import app.simplewallet.core.Favs
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.Owed
import app.simplewallet.core.Partner
import app.simplewallet.core.People
import app.simplewallet.core.Share
import app.simplewallet.core.Upcoming
import app.simplewallet.core.UpcomingFilter
import app.simplewallet.core.UpcomingKind
import app.simplewallet.core.WalletData
import java.time.LocalDate

// ---------- paying for several people (25 Dec pick 41A) ----------

/** One other person in the payment being typed; an empty [amount] is an equal part. */
internal data class PersonPart(val name: String, val amount: String = "")

/** What an untouched person pays: what is left after the typed ones, split equally with you. */
internal fun equalPart(parts: List<PersonPart>, amt: Long): Long {
    val typed = parts.mapNotNull { Money.parse(it.amount) }
    return People.equal(amt - typed.sum(), parts.size - typed.size)
}

internal fun Form.shares(amt: Long): List<Share> {
    val eq = equalPart(people, amt)
    return people.map { Share(it.name.trim(), Money.parse(it.amount) ?: eq) }
}

/** The people part of Split: you with your category, then everyone else with their part. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeopleSplit(vm: WalletViewModel, f: Form, amt: Long) {
    val p = P
    val d = vm.data
    val eq = equalPart(f.people, amt)
    val mine = amt - f.shares(amt).sumOf { it.amountCents }
    val used = f.people.map { it.name.trim().lowercase() }.toSet()
    val known = remember(d) { (People.all(vm.ledger).map { it.name } + Favs.recentPeople(d, vm.today)).distinctBy { it.lowercase() } }.filter { it.lowercase() !in used }.take(5)
    @Composable fun face(text: String, on: Boolean) = Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) p.accSoft else p.surface2), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) p.acc else p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(min = 44.dp)) {
        face(tr("Me").take(1).uppercase(), true)
        Column(Modifier.weight(1f)) {
            EvenText(tr("Me"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(d.categories.firstOrNull { it.id == f.cat }?.name ?: "", color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(Money.format(mine), style = num(15.sp, color = if (mine < 0) p.warn else p.text))
    }
    f.people.forEachIndexed { i, x ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InputField(x.name, { v -> f.people = f.people.mapIndexed { j, y -> if (j == i) y.copy(name = v.take(40)) else y } }, tr("Name"), Modifier.weight(1f), bg = p.surface2)
            InputField(x.amount, { v -> f.people = f.people.mapIndexed { j, y -> if (j == i) y.copy(amount = v) else y } }, Money.toInput(eq).ifEmpty { "0,00" }, Modifier.width(96.dp), numeric = true, bg = p.surface2)
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).tap { f.people = f.people.filterIndexed { j, _ -> j != i } }.semanticsLabel(tr("Remove")), contentAlignment = Alignment.Center) { LineIcon("close", p.muted, 16.dp) }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        known.forEach { n ->
            Pill("+ $n", false) { f.people = f.people.indexOfFirst { it.name.isBlank() }.let { i -> if (i >= 0) f.people.mapIndexed { j, y -> if (j == i) y.copy(name = n) else y } else f.people + PersonPart(n) } }
        }
        Pill(tr("+ Person"), false) { f.people = f.people + PersonPart("") }
    }
    EvenText(if (mine < 0) tr("The parts are more than the payment.") else tr("Equal parts, unless you type an amount. The others appear under “To get”."), color = if (mine < 0) p.warn else p.muted, fontSize = 12.sp)
}

// ---------- everyone in Coming up (pick 43A) ----------

/** One row per person with the difference; tap for the single items, the button settles both ways at once. */
@Composable
internal fun PeopleCard(vm: WalletViewModel, ui: Ui, fmt: Fmt, people: List<People.Person>) {
    val p = P
    var open by remember { mutableStateOf<String?>(null) }
    Card(padding = 0.dp) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)) {
            EvenText(tr("People"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
            people.forEachIndexed { i, x ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).tap { open = x.name }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(p.accSoft), contentAlignment = Alignment.Center) {
                        Text(x.name.take(1).uppercase(), color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(x.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        EvenText(personLine(vm, x, fmt), color = p.muted, fontSize = 12.sp, lineHeight = 15.sp)
                    }
                    Text((if (x.net > 0) "+" else if (x.net < 0) "−" else "") + fmt.small(kotlin.math.abs(x.net)), style = num(15.sp, FontWeight.SemiBold, if (x.net >= 0) p.moneyIn else p.moneyOut), maxLines = 1, softWrap = false)
                    Box(Modifier.touch48().height(36.dp).clip(CircleShape).background(p.accSoft).tap { settle(vm, x) }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(if (x.net > 0) trAs("btn.gotit", "Got it") else if (x.net < 0) tr("Paid") else tr("Done"), color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
    open?.let { n ->
        val x = People.of(vm.ledger, n)
        if (x == null || ui.itemForm != null || ui.entry != null) { androidx.compose.runtime.LaunchedEffect(n) { open = null } } else PersonSheet(vm, ui, fmt, x) { open = null }
    }
}

private fun personLine(vm: WalletViewModel, x: People.Person, fmt: Fmt): String = when {
    x.owes.isNotEmpty() && x.youOwe.isNotEmpty() -> tr("gets %1\$s, owes you %2\$s", fmt.small(x.yourCents), fmt.small(x.theirCents))
    x.count > 1 -> tr("%1\$s items", x.count)
    x.owes.isNotEmpty() -> x.owes[0].let { o -> listOfNotNull(o.note.takeIf { it.isNotBlank() } ?: tr("Lent %1\$s", dateText(o.since, vm.today)), o.expected?.takeIf { it.isAfter(o.since) }?.let { tr("back by %1\$s", dateText(it, vm.today)) },
        extraText(vm.data.txs.firstOrNull { it.kind == app.simplewallet.core.TxKind.LEND && it.sourceId == o.id }).ifBlank { null }).joinToString(" · ") }
    else -> tr("You owe this")
}

private fun settle(vm: WalletViewModel, x: People.Person) {
    val into = vm.ledger.account(People.accountOf(x))?.name ?: ""
    val money = Money.format(kotlin.math.abs(x.net))
    vm.update(if (x.net > 0) tr("%1\$s is even · +%2\$s · %3\$s", x.name, money, into) else if (x.net < 0) tr("%1\$s is even · −%2\$s · %3\$s", x.name, money, into) else tr("%1\$s is even", x.name)) { People.settle(it, x.name, vm.today) }
}

/** Every open item with one person, both ways. */
@Composable
private fun PersonSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt, x: People.Person, onClose: () -> Unit) {
    val p = P
    val l = vm.ledger
    BottomForm(onClose, footer = {
        SaveButton(if (x.net > 0) tr("Got all of it · +%1\$s", Money.format(x.net)) else if (x.net < 0) tr("Paid the difference · −%1\$s", Money.format(-x.net)) else tr("Done")) { settle(vm, x); onClose() }
    }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SheetHeader(x.name, onClose = onClose)
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val rows = x.owes.map { Upcoming(UpcomingKind.OWED, it.id, it.note.ifBlank { tr("Lent") }, it.since, l.owedLeft(it), true, it.accountId) } +
                        x.youOwe.map { Upcoming(UpcomingKind.PLANNED, it.planned.id, it.planned.name, it.planned.date, it.planned.amountCents, false, it.planned.accountId) }
                    rows.forEachIndexed { i, u -> if (i > 0) Divider(); UpcomingRow(u, vm, ui, fmt, person = true) }
                }
            }
            if (x.owes.isNotEmpty() && x.youOwe.isNotEmpty()) EvenText(tr("%1\$s owes you %2\$s, you owe %3\$s.", x.name, fmt.small(x.theirCents), fmt.small(x.yourCents)), color = p.muted, fontSize = 13.sp)
        }
    }
}

// ---------- the partner's payments ahead (pick 46A) ----------

@Composable
internal fun PartnerAheadCard(vm: WalletViewModel, fmt: Fmt, filter: UpcomingFilter) {
    val p = P
    val today = vm.today
    val until = Coming.until(today)
    val rows = Partner.ahead(vm.data, today).filter { (a, _) -> !a.date.isAfter(until) && (filter == UpcomingFilter.ALL || (filter == UpcomingFilter.GET) == a.income) }
    if (rows.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    Card(padding = 0.dp) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) {
            EvenText(tr("%1\$s's phone", partnerName(vm)), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
            (if (all) rows else rows.take(4)).forEachIndexed { i, (a, acct) ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip(if (a.income) "arrowIn" else "calendar", p.surface2, p.muted, 36.dp, 18.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(dateText(a.date, today) + " · " + acct.name, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text((if (a.income) "+" else "−") + fmt.small(a.cents), style = num(15.sp, FontWeight.SemiBold, if (a.income) p.moneyIn else p.moneyOut), maxLines = 1, softWrap = false)
                }
            }
            if (!all && rows.size > 4) TextButtonSmall(tr("%1\$s more", rows.size - 4)) { all = true }
            EvenText(tr("From %1\$s's phone. Only %1\$s can change them.", partnerName(vm)), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// ---------- letting it go (pick 44A) ----------

@Composable
internal fun LetGoSheet(vm: WalletViewModel, o: Owed, before: (WalletData) -> WalletData, onClose: () -> Unit, onDone: () -> Unit) {
    val p = P
    val left = Money.format(vm.ledger.owedLeft(o))
    fun go(how: People.LetGo, text: String) { vm.update(text) { People.letGo(before(it), o.id, how, vm.today) }; onClose(); onDone() }
    BottomPanel(tr("Let it go?"), onClose) {
        EvenText(tr("%1\$s won't pay the %2\$s back. How should it count?", o.name, left), color = p.text, fontSize = 15.sp, lineHeight = 20.sp)
        @Composable fun choice(icon: String, title: String, sub: String, onClick: () -> Unit) = Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).tap(onClick).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineIcon(icon, p.acc, 20.dp)
            Column(Modifier.weight(1f)) {
                EvenText(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                EvenText(sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        choice("gift", tr("As a gift"), tr("Counts as spent today, in Gifts given")) { go(People.LetGo.GIFT, tr("%1\$s to %2\$s · counted as a gift", left, o.name)) }
        choice("grid", tr("As other spending"), tr("Counts as spent today, in Other")) { go(People.LetGo.SPENT, tr("%1\$s from %2\$s · counted as spent", left, o.name)) }
        choice("close", tr("Don't count it"), tr("Only comes off the list")) { go(People.LetGo.NOT, tr("%1\$s is off the list", o.name)) }
        EvenText(tr("Your balance stays the same: the money left when you lent it."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

// ---------- lent until a day (pick 45A+B) ----------

/** A friendly text to send, copied for any chat app. */
fun paybackText(name: String, money: String, since: String): String = tr("Hi %1\$s, could you send me back the %2\$s from %3\$s? Thanks!", name, money, since)

fun copyText(ctx: Context, text: String) { ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("SimpleWallet", text)) }

@Composable
internal fun LateCard(vm: WalletViewModel, fmt: Fmt, o: Owed) {
    val p = P
    val ctx = LocalContext.current
    val left = vm.ledger.owedLeft(o)
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("user", p.accSoft, p.acc)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                EvenText(tr("%1\$s owes you %2\$s", o.name, fmt.small(left)), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                EvenText(tr("Lent on %1\$s, back by %2\$s.", shortDate(o.since), shortDate(o.expected ?: vm.today)), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Gap(12.dp)
        ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(tr("Later"), Modifier.weight(1f)) { vm.remember { People.lateSeen(it, o.id) } }
            SoftButton(tr("Copy a text"), Modifier.weight(1f), bg = p.accSoft, fg = p.acc) {
                copyText(ctx, paybackText(o.name, Money.format(left), shortDate(o.since)))
                vm.remember { People.lateSeen(it, o.id) }
                vm.showToast(tr("Copied. Paste it into a message."))
            }
        }
    }
}

/** "Back by" when lending; without a day nothing reminds you. */
@Composable
internal fun BackByRow(vm: WalletViewModel, f: Form) {
    val p = P
    var pick by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).tap { pick = true }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LineIcon("calendar", p.muted, 18.dp)
        Column(Modifier.weight(1f)) {
            EvenText(tr("Back by"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            EvenText(if (f.depBack == null) tr("No day, no reminder") else tr("You hear once if it's not back by then"), color = p.muted, fontSize = 12.sp)
        }
        Text((f.depBack?.let { dateText(it, vm.today) } ?: tr("No date")) + " ▾", color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    if (pick) DayList(vm, tr("Back by"), f.depBack, { x: LocalDate -> f.depBack = x.takeIf { it.isAfter(f.date) }; pick = false }, { f.depBack = null; pick = false }) { pick = false }
}
