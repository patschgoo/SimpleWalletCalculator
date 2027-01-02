package app.simplewallet.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.core.Cents
import app.simplewallet.core.Goal
import app.simplewallet.core.KeepSaving
import app.simplewallet.core.Ledger
import app.simplewallet.core.LimitMode
import app.simplewallet.core.Money

/** Where the money saved through "Keep at least" is and which goal it counts for, as picked on the sheet (28 Dec picks 1A, 2B, 3B). */
internal class KeepPick {
    /** null: on, unless nothing was kept before (then it is the first amount, not a raise). */
    var on by mutableStateOf<Boolean?>(null)
    var from by mutableStateOf<String?>(null)
    var to by mutableStateOf<String?>(null)
    var goal by mutableStateOf<String?>(null)
    var goalTouched by mutableStateOf(false)
    fun clear() { on = null; from = null; to = null; goal = null; goalTouched = false }

    fun isOn(l: Ledger): Boolean = on ?: (KeepSaving.shown(l) > 0)
    fun fromId(l: Ledger, wanted: Cents): String? = KeepSaving.sources(l, wanted).let { s -> s.firstOrNull { it.id == from } ?: s.firstOrNull() }?.id
    fun toId(l: Ledger): String? = to?.takeIf { id -> KeepSaving.targets(l).any { it.id == id } }
    /** The goal for every month is chosen already; any other one only by hand. */
    fun goalOf(l: Ledger): Goal? = KeepSaving.goals(l).let { gs -> if (goalTouched) gs.firstOrNull { it.id == goal } else gs.firstOrNull { it.monthly } }
    fun snap(): List<Any?> = listOf(on, from, to, goal, goalTouched)
}

/** What saving will say: "1.000 € saved for “Sparen”". */
internal fun keepSavedText(l: Ledger, pick: KeepPick, amount: Cents): String {
    val g = pick.goalOf(l)
    val to = l.account(pick.toId(l))
    return if (g != null) tr("%1\$s saved for “%2\$s”", Money.format(amount), g.name)
        else if (to != null) tr("%1\$s moved to %2\$s", Money.format(amount), to.name)
        else tr("%1\$s set aside", Money.format(amount))
}

/** The line in the sheet while you type more than before: "1.000 € more. I saved this", on by itself (pick 1A). */
@Composable
internal fun KeepRaiseCard(l: Ledger, pick: KeepPick, more: Cents) {
    val p = P
    val on = pick.isOn(l)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) p.posSoft else p.surface).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = ToggleableState(on) }.tap { pick.on = !on },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LineIcon("piggy", if (on) p.pos else p.muted, 22.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                EvenText(tr("%1\$s more. I saved this", Money.format(more)), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
                EvenText(if (on) keepGoalText(l, pick, more) else tr("Off: you only keep more, nothing counts as saved."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Switch(on)
        }
        if (on) KeepPicks(l, pick, more)
    }
}

/** What [amount] does for the goal, in one line. */
private fun keepGoalText(l: Ledger, pick: KeepPick, amount: Cents): String {
    val from = pick.fromId(l, amount)
    val g = pick.goalOf(l)
    val plan = KeepSaving.plan(l, amount, from, g?.id)
    val text = when {
        g == null -> tr("Set aside without a goal.")
        plan.toGoal >= plan.saved -> tr("Counts for your goal “%1\$s”.", g.name)
        else -> tr("%1\$s for “%2\$s”, then it's full. %3\$s without a goal.", Money.format(plan.toGoal), g.name, Money.format(plan.saved - plan.toGoal))
    }
    return if (plan.saved < amount) tr("Only %1\$s is free in %2\$s, the rest is just kept.", Money.format(plan.saved), l.account(from)?.name ?: "") + " " + text else text
}

/** "What is it for?" and "Where is it?" (picks 3B, 2B). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeepPicks(l: Ledger, pick: KeepPick, amount: Cents) {
    val p = P
    val goals = KeepSaving.goals(l)
    val sources = KeepSaving.sources(l, amount)
    val targets = KeepSaving.targets(l)
    val g = pick.goalOf(l)
    val from = l.account(pick.fromId(l, amount))
    val to = l.account(pick.toId(l))
    if (goals.isNotEmpty()) {
        EvenText(tr("What is it for?"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            goals.forEach { x -> Pill(x.name, x.id == g?.id, icon = "target") { pick.goal = x.id; pick.goalTouched = true } }
            Pill(tr("No goal"), g == null) { pick.goal = null; pick.goalTouched = true }
        }
    }
    if (from == null || (sources.size < 2 && targets.isEmpty())) return
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(p.surface2).tap { open = !open }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Where is it?"), color = p.muted, fontSize = 13.sp)
        Text(if (to != null) tr("Moved to %1\$s", to.name) else tr("Still in %1\$s", from.name), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(if (open) "▴" else "▾", color = p.acc, fontSize = 13.sp)
    }
    if (open) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        sources.forEach { a -> Pill(tr("Still in %1\$s", a.name), to == null && a.id == from.id) { pick.from = a.id; pick.to = null; open = false } }
        // Moved, and it can have come from more than one account: that one is asked too.
        targets.forEach { a -> Pill(tr("Moved to %1\$s", a.name), a.id == to?.id) { pick.to = a.id; if (sources.size < 2) open = false } }
    }
    if (open && to != null && sources.size > 1) {
        EvenText(tr("Moved from"), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            sources.forEach { a -> Pill(a.name, a.id == from.id) { pick.from = a.id; open = false } }
        }
    }
}

/** "Part of this is saved already" (pick 4A): for a raise that wasn't marked. */
@Composable
internal fun KeepAlreadyRow(onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).tap(onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LineIcon("piggy", p.pos, 20.dp)
        EvenText(tr("Part of this is saved already"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        LineIcon("chevron", p.muted, 14.dp)
    }
}

/** "16.000 € = 15.000 € kept + 1.000 € set aside" (pick 5B); null when nothing is set aside. */
internal fun keepMadeOf(l: Ledger, fmt: Fmt): String? {
    val aside = KeepSaving.aside(l)
    return if (aside <= 0 || l.data.settings.limitMode != LimitMode.KEEP) null
        else tr("%1\$s = %2\$s kept + %3\$s set aside", fmt.plain(KeepSaving.shown(l)), fmt.plain(l.data.settings.keepCents), fmt.plain(aside))
}

/** The month bar with left and saved in their own colours; the grey rest is spent (pick 6A). */
@Composable
internal fun SavedBar(left: Float, saved: Float, height: Dp, modifier: Modifier = Modifier, leftColor: Color = P.acc) {
    val p = P
    val green = p.pos
    Canvas(modifier.fillMaxWidth().height(height).clip(CircleShape).background(p.track)) {
        val gap = 2.dp.toPx()
        val h = size.height
        // A little left still shows as a dot.
        val lw = if (left > 0f) (left.coerceIn(0f, 1f) * size.width).coerceAtLeast(h) else 0f
        if (lw > 0f) drawRoundRect(leftColor, Offset.Zero, Size(lw, h), CornerRadius(h / 2))
        val x = if (lw > 0f) lw + gap else 0f
        val sw = (saved.coerceIn(0f, 1f) * size.width).coerceAtMost(size.width - x)
        if (sw > 0f) drawRoundRect(green, Offset(x, 0f), Size(sw, h), CornerRadius(h / 2))
    }
}

/** Under [SavedBar]: which colour is which. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavedLegend(st: Ledger.MonthStats, fmt: Fmt) {
    val p = P
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(p.acc to tr("%1\$s left", fmt.small(st.leftCents.coerceAtLeast(0))), p.pos to trAs("bar.saved %1\$s", "%1\$s saved").format(fmt.small(st.asideCents)), p.track to tr("%1\$s spent", fmt.small(st.spentCents))).forEach { (c, t) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(c))
                Text(t.replace(' ', '\u00A0'), color = p.muted, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

/** An everyday account's free and set-aside money as a thin bar (pick 7A), with the words when the grey line is about its card. */
@Composable
internal fun AsideBar(l: Ledger, id: String, fmt: Fmt, words: Boolean) {
    val p = P
    val aside = l.savingsOf(id)
    val free = l.freeAfterCards(id).coerceAtLeast(0)
    val all = (aside + free).coerceAtLeast(1).toFloat()
    Column(Modifier.padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SavedBar(free / all, aside / all, 6.dp)
        if (words) Text(tr("%1\$s set aside · %2\$s free", fmt.big(aside), fmt.big(l.freeAfterCards(id))), color = p.text, fontSize = 13.sp, maxLines = 2, lineHeight = 17.sp)
    }
}
