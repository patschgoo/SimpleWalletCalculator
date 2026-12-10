package app.simplewallet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Goal
import app.simplewallet.core.Goals
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.SavingsMode
import java.time.LocalDate

private val GOAL_COLORS = listOf(0xFFF472B6L, 0xFF60A5FAL, 0xFF4ADE80L, 0xFFFBBF24L, 0xFFA78BFAL, 0xFF2DD4BFL)

/** Money › Goals: each goal with a ring, Put in and Take out; + New goal. */
@Composable
fun GoalsSection(vm: WalletViewModel, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    var edit by remember { mutableStateOf<Goal?>(null) }
    var creating by remember { mutableStateOf(false) }
    var money by remember { mutableStateOf<Pair<Goal, Boolean>?>(null) }
    SectionLabel(tr("Goals")) { TextButtonSmall(tr("+ New goal")) { creating = true } }
    if (d.goals.isEmpty()) {
        Card(onClick = { creating = true }) {
            EvenText(tr("Saving for something? Add a goal: a pot of your savings, or one that follows an account."), color = p.muted, fontSize = 14.sp)
        }
    } else Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            d.goals.forEachIndexed { i, g ->
                if (i > 0) Divider()
                val have = Goals.progress(l, g)
                val cur = Goals.currencyOf(l, g)
                val frac = if (g.targetCents > 0) (have.toFloat() / g.targetCents).coerceIn(0f, 1f) else 0f
                val col = p.cat(g.color)
                Row(Modifier.fillMaxWidth().tap { edit = g }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        val track = p.surface2
                        Canvas(Modifier.size(56.dp)) {
                            val w = 6.dp.toPx()
                            val arc = Size(size.width - w, size.height - w)
                            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
                            if (frac > 0) drawArc(col, -90f, 360f * frac, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
                        }
                        Text(pct(Math.round(frac * 100)), style = num(12.sp, FontWeight.SemiBold, p.text))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val reached = have >= g.targetCents && g.targetCents > 0
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(goalName(g), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (reached) Text(tr("Reached"), color = p.pos, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.clip(CircleShape).background(p.posSoft).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                        Text(tr("%1\$s of %2\$s", fmt.inCur(have, cur), fmt.inCur(g.targetCents, cur)), style = num(14.sp, FontWeight.Medium, p.text))
                        // Short: just the account (the edit sheet says how it fills); "Reached" is the green tag by the name.
                        val where = if (g.monthly) (g.accountId?.let { id -> l.account(id)?.name } ?: tr("Resets each month")) else g.accountId?.let { id -> l.account(id)?.let { tr("Follows %1\$s", it.name) } ?: tr("Its account was removed") } ?: tr("Pot")
                        val pace = Goals.perMonth(l, g)?.let { tr("≈ %1\$s a month", fmt.inCur(it, cur)) }
                        EvenText(listOfNotNull(where, pace).joinToString(" · "), color = p.muted, fontSize = 12.sp)
                        Goals.potShort(l, g).takeIf { it > 0 }?.let { EvenText(tr("%1\$s of it was spent from your savings", fmt.inCur(it, cur)), color = p.muted, fontSize = 12.sp) }
                        val canMove = !g.monthly && (g.accountId == null || l.account(g.accountId) != null)
                        if (canMove) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallButton(tr("+ Put in"), filled = true) { money = g to true }
                            SmallButton(tr("Take out"), filled = false) { money = g to false }
                        }
                    }
                }
            }
        }
    }
    if (creating) GoalDialog(vm, null) { creating = false }
    edit?.let { g -> GoalDialog(vm, g) { edit = null } }
    money?.let { (g, inn) -> GoalMoneyDialog(vm, fmt, g, inn) { money = null } }
}

@Composable
private fun SmallButton(text: String, filled: Boolean, onClick: () -> Unit) {
    val p = P
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(if (filled) p.acc else p.surface2).tap(onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (filled) p.accInk else p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** A form that comes up from the bottom like every other form in the app (+, recurring, accounts). */
@Composable
private fun BottomForm(onClose: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val p = P
    Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().tap(onClose), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(p.bg)
                    .tap { }.navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 18.dp),
                content = content
            )
        }
    }
}

/** New goal, or edit / delete one. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GoalDialog(vm: WalletViewModel, g: Goal?, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    var name by remember { mutableStateOf(g?.let { goalName(it) } ?: "") }
    var target by remember { mutableStateOf(g?.let { Money.toInput(it.targetCents) } ?: "") }
    var by by remember { mutableStateOf(g?.by) }
    // 0 own pot, 1 follows an account, 2 every month
    var mode by remember { mutableStateOf(if (g?.monthly == true) 2 else if (g?.accountId != null) 1 else 0) }
    val linked = mode == 1
    val savers = d.accounts.filter { !it.archived && it.kind != AccountKind.CARD && (it.savings != SavingsMode.NONE || it.kind == AccountKind.DEPOT) }.ifEmpty { d.accounts.filter { it.kind != AccountKind.CARD } }
    var acct by remember { mutableStateOf(g?.accountId?.takeIf { g.monthly != true } ?: savers.firstOrNull()?.id) }
    // Every month: all accounts (null) or one account, and whether a reached month is set aside there.
    val monthAccts = d.accounts.filter { !it.archived && it.kind != AccountKind.CARD }
    var macct by remember { mutableStateOf(g?.accountId?.takeIf { g.monthly }) }
    var protect by remember { mutableStateOf(g?.protect ?: true) }
    var color by remember { mutableStateOf(g?.color ?: GOAL_COLORS[d.goals.size % GOAL_COLORS.size]) }
    var pickDate by remember { mutableStateOf(false) }
    BottomForm(onClose) {
        run {
            SheetHeader(if (g == null) tr("New goal") else goalName(g), onClose = onClose)
            Gap(14.dp)
            InputField(name, { name = it }, tr("Name, e.g. Japan trip"), bg = p.surface)
            Gap(10.dp)
            val goalCur = if (linked || mode == 2) d.accounts.firstOrNull { it.id == (if (linked) acct else macct) }?.currency?.takeIf { it != d.settings.currency } else null
            InputField(target, { target = it }, tr("Target amount") + " (" + app.simplewallet.core.Currency.of(goalCur ?: d.settings.currency).symbol + ")", numeric = true, bg = p.surface)
            Gap(10.dp)
            if (mode != 2) Row(verticalAlignment = Alignment.CenterVertically) {
                EvenText(tr("By (optional)"), color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                TextButtonSmall(by?.let { shortDate(it, withYear = true) } ?: tr("Pick a date")) { pickDate = true }
                if (by != null) TextButtonSmall("✕", p.muted) { by = null }
            }
            Gap(6.dp)
            EvenText(tr("How it fills"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Gap(8.dp)
            listOf(
                Triple(0, tr("Own pot"), tr("Part of the money you've saved. Nothing moves.")),
                Triple(1, tr("Follows an account"), tr("Progress is that account's savings. Put in moves money there.")),
                Triple(2, tr("Every month"), tr("What you save this month. Starts again each month."))
            ).forEach { (m, title, sub) -> FillChoice(title, sub, mode == m) { mode = m }; Gap(6.dp) }
            if (linked) {
                Gap(8.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    savers.forEach { a -> Pill(a.name, acct == a.id, a.icon, acctColors(d)(a.id)) { acct = a.id } }
                }
            }
            if (mode == 2) {
                Gap(4.dp)
                EvenText(tr("Counts savings in"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Gap(8.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(tr("All accounts"), macct == null) { macct = null }
                    monthAccts.forEach { a -> Pill(a.name, macct == a.id, a.icon, acctColors(d)(a.id)) { macct = a.id } }
                }
                Gap(6.dp)
                val an = monthAccts.firstOrNull { it.id == macct }?.name
                EvenText(if (an == null) tr("Money put aside or moved to savings this month.") else tr("How much %1\$s grows this month.", an), color = p.muted, fontSize = 12.sp)
                if (Goals.canProtect(d, macct)) {
                    Gap(10.dp)
                    Row(Modifier.fillMaxWidth().tap { protect = !protect }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            EvenText(tr("Protect it in my budget"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            EvenText(tr("Once reached, it's set aside in %1\$s and can't be spent.", an ?: ""), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                        Switch(protect)
                    }
                }
            }
            Gap(12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GOAL_COLORS.forEach { c ->
                    Box(Modifier.size(32.dp).clip(CircleShape).background(p.cat(c)).then(if (c == color) Modifier.padding(3.dp).clip(CircleShape).background(p.bg).padding(3.dp).clip(CircleShape).background(p.cat(c)) else Modifier).tap { color = c })
                }
            }
            Gap(16.dp)
            val amount = Money.parse(target)
            val ok = name.isNotBlank() && amount != null && amount > 0 && (!linked || acct != null)
            val keep = mode == 2 && protect && Goals.canProtect(d, macct)
            run {
                BigButton(tr("Save"), ok) {
                    if (!ok) return@BigButton
                    val a = if (linked) acct else if (mode == 2) macct else null
                    val monthly = mode == 2
                    // The default name stays untranslated in the data, so it follows the language.
                    val saveName = if (monthly && name.trim() == tr(Goals.MONTHLY_NAME)) Goals.MONTHLY_NAME else name
                    if (g == null) vm.update { Goals.add(it, saveName, amount!!, by, a, color, monthly, keep) }
                    else vm.update { Goals.update(it, g.copy(name = saveName.trim(), targetCents = amount!!, by = if (monthly) null else by, accountId = a, color = color, monthly = monthly, protect = keep)) }
                    onClose()
                }
                if (g != null) { Gap(8.dp); SoftButton(tr("Delete"), Modifier.fillMaxWidth(), fg = p.warn) { vm.ask(tr("Delete %1\$s?", goalName(g)), tr("Money stays where it is; only the goal goes."), tr("Delete")) { vm.update(tr("Goal deleted")) { Goals.delete(it, g.id) }; onClose() } } }
            }
        }
    }
    if (pickDate) DatePickDialog(by ?: vm.today.plusMonths(6), { by = it }) { pickDate = false }
}

/** Put in or take out money for a goal. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GoalMoneyDialog(vm: WalletViewModel, fmt: Fmt, g: Goal, putIn: Boolean, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    var amount by remember { mutableStateOf("") }
    val others = Goals.sources(d, g)
    // Linked goals: where the money comes from or goes to; null = it's already in (or stays in) the goal's account.
    var other by remember { mutableStateOf<String?>(if (putIn) others.firstOrNull()?.id else null) }
    BottomForm(onClose) {
        run {
            SheetHeader((if (putIn) tr("Put in") else tr("Take out")) + " · " + goalName(g), onClose = onClose)
            Gap(14.dp)
            val cur = Goals.currencyOf(l, g)
            InputField(amount, { amount = it }, tr("Amount") + " (" + app.simplewallet.core.Currency.of(cur ?: d.settings.currency).symbol + ")", numeric = true, bg = p.surface)
            Gap(8.dp)
            if (g.accountId == null) {
                EvenText(if (putIn) tr("Saved and not in a goal yet: %1\$s", fmt.main(Goals.potRoom(l))) else tr("In this pot: %1\$s", fmt.main(g.potCents)), color = p.muted, fontSize = 12.sp)
            } else {
                EvenText(if (putIn) tr("From") else tr("To"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Gap(8.dp)
                // "Stays in the account" only frees a saved part, so it's offered only where there is one.
                val linkedAcct = l.account(g.accountId)
                val canStay = putIn || linkedAcct?.savings == SavingsMode.PART
                if (!canStay && other == null) other = others.firstOrNull()?.id
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { a -> Pill(a.name, other == a.id, a.icon, acctColors(d)(a.id)) { other = a.id } }
                    if (canStay) Pill(if (putIn) tr("Already there") else tr("Stays in the account"), other == null) { other = null }
                }
                Gap(6.dp)
                val acctName = l.account(g.accountId)?.name ?: ""
                Text(when {
                    other == null && putIn -> tr("Counts money already in %1\$s.", acctName)
                    other == null -> tr("Stays in %1\$s but is no longer saved for the goal.", acctName)
                    putIn -> tr("Saved as a move to %1\$s, like moving money yourself.", acctName)
                    else -> tr("Saved as a move from %1\$s.", acctName)
                }, color = p.muted, fontSize = 12.sp)
            }
            Gap(16.dp)
            val cents = Money.parse(amount)
            // A pot can only take what is saved and free (or give back what it holds): say so instead of quietly capping.
            val room = if (g.accountId == null) (if (putIn) Goals.potRoom(l) else g.potCents) else null
            val tooMuch = room != null && cents != null && cents > room
            if (tooMuch) {
                EvenText(tr("Only %1\$s possible · use %1\$s", fmt.main(room!!)), color = p.warn, fontSize = 13.sp, modifier = Modifier.tap { amount = Money.toInput(room) })
                Gap(8.dp)
            }
            val ok = cents != null && cents > 0 && !tooMuch
            run {
                BigButton(if (putIn) tr("Put in") else tr("Take out"), ok) {
                    if (!ok) return@BigButton
                    vm.update(if (putIn) tr("Put in %1\$s", fmt.inCur(cents!!, cur)) else tr("Took out %1\$s", fmt.inCur(cents!!, cur))) {
                        if (putIn) Goals.putIn(it, g.id, cents, other, vm.today) else Goals.takeOut(it, g.id, cents, other, vm.today)
                    }
                    onClose()
                }
            }
        }
    }
}

/** The goal's name; the one made from the old monthly savings goal follows the app language. */
internal fun goalName(g: Goal): String = if (g.monthly && g.name == Goals.MONTHLY_NAME) tr(Goals.MONTHLY_NAME) else g.name

/** One way a goal fills: a full-width choice with its own short explanation. */
@Composable
private fun FillChoice(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) p.accSoft else p.surface)
            .then(if (on) Modifier.border(1.5.dp, p.acc, RoundedCornerShape(14.dp)) else Modifier)
            .semantics(mergeDescendants = true) { selected = on; role = Role.RadioButton }
            .tap(onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.padding(top = 1.dp).size(20.dp).clip(CircleShape).border(if (on) 6.dp else 2.dp, if (on) p.acc else p.dash, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (on) p.acc else p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}
