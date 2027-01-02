package app.simplewallet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Account
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Goals
import app.simplewallet.core.Saving
import kotlin.math.max
import kotlin.math.min

/**
 * Account sheet, "Free vs. set aside" (mockup 03 A): the one switch Everyday | Savings, what is free to spend and
 * what is set aside, the goals inside this account (named parts of what is set aside; a tap opens the goal sheet),
 * "+ New goal in this account" and Set aside / Release. Shown for bank accounts; a depot shows only its goals.
 */
@Composable
fun SetAsidePart(vm: WalletViewModel, ui: Ui, fmt: Fmt, a: Account) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val code = l.curOf(a)
    fun own(x: Long): String = code?.let { fmt.inCur(x, it) } ?: fmt.big(x)
    val savings = Saving.isSavings(a)
    var newGoal by remember(a.id) { mutableStateOf(false) }
    var openGoal by remember(a.id) { mutableStateOf<String?>(null) }

    if (a.kind == AccountKind.BANK) {
        Segmented(listOf(false to trAs("acct.everyday", "Everyday"), true to trAs("acct.savings", "Savings")), savings, { s ->
            vm.update(if (s) tr("%1\$s is a savings account: all of it is set aside", a.name) else tr("%1\$s is an everyday account", a.name)) { Saving.setSavings(it, a.id, s) }
        })
        EvenText(
            if (savings) tr("All of it is set aside: in your total, not for spending (travel mode still uses it).")
            else tr("Free money counts for spending. Set-aside money stays yours and in your total, just not to spend."),
            color = p.muted, fontSize = 12.sp, lineHeight = 16.sp
        )
    }
    // Goals inside this account: buy and Every month goals with money here, and savings account goals on it.
    val goals = d.goals.filter { g -> !g.done && (((Goals.heldBy(d, g)[a.id] ?: 0L) > 0L) || (Goals.isAccount(g) && g.accountId == a.id)) }
    val canGoal = a.kind != AccountKind.CASH && a.kind != AccountKind.CARD && (code == null)
    val parts = a.kind == AccountKind.BANK
    if (!parts && goals.isEmpty()) return
    Card {
        if (parts) {
            val nb = l.nativeBalance(a.id)
            val aside = if (savings) max(0L, nb) else max(0L, min(l.nativeSavedPart(a.id), nb)) + l.nativeGoalIn(a.id)
            // What the cards paid from here owe is as good as gone: it comes off Free to spend (decision 11 A).
            val owed = -l.nativeCardDebtOf(a.id)
            val owing = l.cardsOf(a.id).filter { l.balance(it.id) < 0 }
            val free = nb - aside - owed
            Row {
                Column(Modifier.weight(1f)) {
                    EvenText(tr("Free to spend"), color = p.muted, fontSize = 13.sp)
                    Text(own(free), style = num(20.sp, color = if (free < 0) p.warn else p.text))
                    if (owed > 0) EvenText(tr("after %1\$s for %2\$s", own(owed), owing.joinToString(", ") { it.name }), color = p.muted, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    EvenText(trAs("label.aside", "Set aside"), color = p.muted, fontSize = 13.sp)
                    Text(own(aside), style = num(20.sp, color = p.pos))
                }
            }
            Gap(10.dp)
            if (owed > 0) {
                CardPartBar(if (nb > 0) aside.toFloat() / nb else 0f, if (nb > 0) owed.toFloat() / nb else 1f)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End)) {
                    owing.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(p.warn))
                            Text(c.name + " " + own(-l.fromMain(l.balance(c.id), code)), color = p.muted, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            } else if (code == null && goals.isNotEmpty() && aside > 0) {
                // 19 Dec pick 2B: the bar split by the goals the set-aside money belongs to, with a legend; tap one to open it.
                val inGoals = goals.map { g -> Triple(goalName(g), Goals.heldIn(l, g, a.id).coerceAtLeast(0), p.cat(g.color)) }
                val loose = aside - inGoals.sumOf { it.second }
                val bars = inGoals + if (loose > 0) listOf(Triple(tr("Not in a goal"), loose, p.pos)) else emptyList()
                SplitBar(max(nb, aside), bars, tr("Free") to max(0L, free), { own(it) }) { i -> goals.getOrNull(i)?.let { openGoal = it.id } }
            } else ProgressBar(if (nb > 0) aside.toFloat() / nb else 0f, p.pos, p.surface2, height = 12.dp)
            if (free < 0 && aside > 0) { Gap(6.dp); EvenText(tr("%1\$s more was spent than is free here: it came out of what you set aside.", own(-free)), color = p.warn, fontSize = 12.sp, lineHeight = 16.sp) }
        }
        goals.forEachIndexed { i, g ->
            if (parts || i > 0) Divider()
            val cur = Goals.currencyOf(l, g)
            val here = if (Goals.isAccount(g)) Goals.shown(l, g) else Goals.heldBy(d, g)[a.id] ?: 0L
            val frac = if (g.targetCents > 0) (Goals.progress(l, g).toFloat() / g.targetCents).coerceIn(0f, 1f) else 0f
            val col = p.cat(g.color)
            Row(Modifier.fillMaxWidth().tap { openGoal = g.id }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    val track = p.surface2
                    Canvas(Modifier.size(40.dp)) {
                        val w = 4.dp.toPx()
                        val arc = Size(size.width - w, size.height - w)
                        drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
                        if (frac > 0) drawArc(col, -90f, 360f * frac, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Text(pct(Math.round(frac * 100)), style = num(10.sp, FontWeight.SemiBold, p.text))
                }
                Column(Modifier.weight(1f)) {
                    Text(goalName(g), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tr("of %1\$s", fmt.inCur(g.targetCents, cur)), color = p.muted, fontSize = 13.sp, maxLines = 1)
                }
                Text(fmt.inCur(here, cur), style = num(16.sp, FontWeight.SemiBold, p.text))
            }
        }
        if (canGoal) {
            if (parts || goals.isNotEmpty()) Divider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("Goals in this account"), color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                AddLink { newGoal = true }
            }
        }
        if (parts && !savings) {
            Gap(4.dp)
            ButtonRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("Release"), Modifier.weight(1f)) {
                    // Release here frees the set-aside money not in a goal. When all of it is in goals, say where it
                    // is: one goal opens its sheet (Release is there), several ask you to pick one.
                    val plain = app.simplewallet.core.Ops.asideRoom(vm.data, a.id).second
                    val withMoney = goals.filter { g -> Goals.holdsMoney(g) && (Goals.heldBy(d, g)[a.id] ?: 0L) > 0L }
                    if (plain > 0L || withMoney.isEmpty()) { ui.entry = Entry.Aside(a.id, true) }
                    else if (withMoney.size == 1) { openGoal = withMoney[0].id }
                    else { vm.showToast(tr("All set-aside money here is in goals: tap a goal to release it.")) }
                }
                SoftButton(tr("Set aside"), Modifier.weight(1f), bg = p.acc, fg = p.accInk) { ui.entry = Entry.Aside(a.id, false) }
            }
        }
    }
    if (newGoal) NewGoalDialog(vm, a.id, onCreated = { id -> openGoal = id }) { newGoal = false }
    openGoal?.let { id -> GoalSheet(vm, fmt, id, from = a.id) { openGoal = null } }
}

/** Free vs. set aside bar with the card part: set aside in green from the left, what cards owe in orange from the right. */
@Composable
private fun CardPartBar(aside: Float, owed: Float) {
    val p = P
    val a = aside.coerceIn(0f, 1f)
    val o = owed.coerceIn(0f, 1f - a)
    Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(p.surface2)) {
        if (a > 0f) Box(Modifier.weight(a).fillMaxHeight().background(p.pos))
        if (1f - a - o > 0f) Spacer(Modifier.weight(1f - a - o))
        if (o > 0f) Box(Modifier.weight(o).fillMaxHeight().background(p.warn))
    }
}
