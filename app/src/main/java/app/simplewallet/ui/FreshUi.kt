package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Fresh
import app.simplewallet.core.FreshStart
import app.simplewallet.core.Ledger
import app.simplewallet.core.LimitMode

/** The question before a fresh start, or the sheet behind the small line afterwards. */
enum class FreshAsk { START, SEE }

/** The round arrow on the Budget card (28 Dec pick 2A). */
internal fun askFresh(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val l = vm.ledger
    val left = l.barStats.leftCents
    val keep = vm.data.settings.limitMode == LimitMode.KEEP
    when {
        // Nothing left to start with: say why, and where to change it (pick 7A).
        left <= 0 -> vm.ask(tr("Nothing left to start with"),
            if (left == 0L) tr("You have spent all you can this month. Change the amount first, then you can start fresh.")
            else if (keep) tr("You're %1\$s below what you want to keep. Keep a little less, then you can start fresh.", fmt.small(-left))
            else tr("You're %1\$s over your limit. Raise it a little, then you can start fresh.", fmt.small(-left)),
            if (keep) tr("Change what I keep") else tr("Change the limit"), danger = false) { ui.entry = Entry.Limit }
        // Already full again: only the way back is of use.
        !Fresh.useful(l) -> ui.fresh = FreshAsk.SEE
        else -> ui.fresh = FreshAsk.START
    }
}

private fun startFresh(vm: WalletViewModel, fmt: Fmt) {
    vm.update(tr("Fresh start with %1\$s", fmt.small(vm.ledger.barStats.leftCents))) { Fresh.start(it, vm.today) }
}

/** "Since 28 Dec · 1.864 € spent before" on the Budget card (pick 1A); tap for the whole month (5B). */
@Composable
internal fun FreshLine(l: Ledger, from: FreshStart, fmt: Fmt, onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).tap(onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LineIcon("restart", p.muted, 14.dp)
        EvenText(tr("Since %1\$s · %2\$s spent before", shortDate(from.date), fmt.small(Fresh.spentBefore(l))), color = p.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        LineIcon("chevron", p.muted, 13.dp)
    }
}

/** One number before and after. */
@Composable
private fun ChangeLine(label: String, before: String, after: String) {
    val p = P
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(before, style = num(13.sp, FontWeight.Normal, p.muted), maxLines = 1, softWrap = false)
            Text("→ $after", style = num(14.sp, FontWeight.SemiBold, p.text), maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun FreshRow(icon: String, title: String, sub: String, onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).tap(onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(icon, p.surface2, p.text, 38.dp, 19.dp, 12.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            EvenText(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            EvenText(sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
internal fun FreshSheet(vm: WalletViewModel, ui: Ui, fmt: Fmt, ask: FreshAsk, onClose: () -> Unit) {
    val p = P
    val l = vm.ledger
    val st = l.barStats
    val left = fmt.small(st.leftCents)
    if (ask == FreshAsk.START) {
        BottomPanel(tr("Fresh start with %1\$s?", left), onClose) {
            EvenText(tr("How your bar looks from now on"), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
            ProgressBar(1f, p.acc, p.track, Modifier.padding(horizontal = 4.dp), height = 12.dp)
            Card {
                val day = "≈ " + fmt.small(l.pace(vm.today).perDayCents)
                ChangeLine(tr("Still left"), tr("%1\$s of %2\$s", left, fmt.small(st.wholeCents)), tr("%1\$s of %2\$s", left, left))
                Divider()
                ChangeLine(tr("Spent"), fmt.small(st.spentCents), fmt.small(0))
                Divider()
                ChangeLine(tr("Per day"), day, day)
            }
            EvenText(tr("Your entries stay. Next month starts normally again."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            BigButton(tr("Fresh start")) { onClose(); startFresh(vm, fmt) }
            SoftButton(tr("Not now"), Modifier.fillMaxWidth()) { onClose() }
        }
        return
    }
    val from = Fresh.of(l) ?: return
    BottomPanel(tr("Fresh start of %1\$s", shortDate(from.date)), onClose) {
        Card {
            SumLine(tr("Spent before"), fmt.small(Fresh.spentBefore(l)), p.text)
            SumLine(tr("Spent since"), fmt.small(st.spentCents), p.text)
            Divider()
            SumLine(tr("Whole %1\$s", monthName(l.curMonth)), fmt.small(l.monthStats(l.curMonth).spentCents), p.text)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface)) {
            if (st.leftCents > 0 && Fresh.useful(l)) {
                FreshRow("restart", tr("Start again from today"), tr("%1\$s becomes the new full bar", left)) { onClose(); startFresh(vm, fmt) }
                Divider()
            }
            FreshRow("undo", tr("Take the fresh start back"),
                tr("The whole month counts again. Everything you spent and received since stays in.") + if (st.leftCents > 0) " " + tr("You still have %1\$s left.", left) else "") {
                onClose(); vm.update(tr("The whole month counts again")) { Fresh.back(it) }
            }
        }
    }
}
