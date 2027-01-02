package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AsidePay
import app.simplewallet.core.Money
import app.simplewallet.core.Ops
import app.simplewallet.core.TxKind

// ---------------- paying with money you set aside (2 Jan pick 2B) ----------------

/** [Form.aside]: book it as typed and change nothing that is set aside. */
internal const val ASIDE_KEEP = "-"

/** A goal's name, or "your set-aside money" for the part in no goal. */
internal fun asideName(vm: WalletViewModel, goalId: String?): String = vm.data.goals.firstOrNull { it.id == goalId }?.let { goalName(it) } ?: tr("your set-aside money")

/** Only for a plain purchase that counts today; anything the app books in its own way (a goal's purchase, paying back) is left alone. */
internal fun asideAsk(vm: WalletViewModel, e: Entry, f: Form, amt: Long): AsidePay.Ask? {
    if (e !is Entry.New || f.kind != TxKind.OUT || amt <= 0 || f.noDate || f.date.isAfter(vm.today) || partsOn(vm, e, f)) return null
    if (typedHint(vm, e, f, amt)?.takeIf { it.key !in f.hintOff } != null) return null
    if (f.payOff && f.foreign == null && f.split.isEmpty() && f.people.isEmpty() && Ops.borrowedFor(vm.data, f.note) != null) return null
    return AsidePay.ask(vm.ledger, f.acct, amt)
}

/** The picked part, the first one until something is picked; null = leave it. */
internal fun Form.asidePart(a: AsidePay.Ask): AsidePay.Part? =
    if (aside == ASIDE_KEEP) null else a.parts.firstOrNull { (it.goalId ?: "") == aside } ?: a.parts.first()

@Composable
private fun AsideChoice(text: String, on: Boolean, onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) { selected = on; role = Role.RadioButton }.tap(onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(20.dp).clip(CircleShape).border(if (on) 6.dp else 2.dp, if (on) p.acc else p.dash, CircleShape))
        EvenText(text, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

/** "Konto 1 has 50 € free. 40 € come from what you set aside for Holiday.", and the ways to go on. */
@Composable
internal fun AsideCard(vm: WalletViewModel, f: Form, a: AsidePay.Ask) {
    val p = P
    val name = { id: String -> vm.data.accounts.firstOrNull { it.id == id }?.name ?: "" }
    val on = f.asidePart(a)
    val only = a.parts.singleOrNull()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.warnSoft).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)) {
        EvenText(tr("%1\$s has %2\$s free.", name(a.accountId), Money.format(a.free)) + " " +
            (if (only?.goalId != null) tr("%1\$s come from what you set aside for %2\$s.", Money.format(a.short), asideName(vm, only.goalId)) else tr("%1\$s come from what you set aside.", Money.format(a.short))),
            color = p.text, fontSize = 14.sp, lineHeight = 19.sp)
        a.parts.take(3).forEach { x -> AsideChoice(tr("Take %1\$s from %2\$s", Money.format(a.short), asideName(vm, x.goalId)), x == on) { f.aside = x.goalId ?: "" } }
        a.other?.let { o -> AsideChoice(tr("Pay from %1\$s", name(o)), false) { f.aside = null; f.acct = o } }
        AsideChoice(tr("Leave it, I'll top it up"), on == null) { f.aside = ASIDE_KEEP }
    }
}
