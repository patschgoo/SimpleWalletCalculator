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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.AccountKind
import app.simplewallet.core.Goal
import app.simplewallet.core.Goals
import app.simplewallet.core.Ledger
import app.simplewallet.core.Money
import app.simplewallet.core.SavingsMode
import java.time.LocalDate

private val GOAL_COLORS = listOf(0xFFF472B6L, 0xFF60A5FAL, 0xFF4ADE80L, 0xFFFBBF24L, 0xFFA78BFAL, 0xFF2DD4BFL)

/** Money › Goals: each goal with a ring and its buttons; + New goal; finished and bought ones under Done goals. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GoalsSection(vm: WalletViewModel, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    var sheet by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var money by remember { mutableStateOf<Pair<Goal, Boolean>?>(null) }
    var spending by remember { mutableStateOf<Goal?>(null) }
    var showDone by remember { mutableStateOf(false) }
    // An Every month goal kept in full rests under Done goals until the next month.
    val open = d.goals.filter { !it.done && !Goals.doneThisMonth(l, it) }
    val done = d.goals.filter { it.done || Goals.doneThisMonth(l, it) }
    SectionLabel(tr("Goals")) { AddLink { creating = true } }
    if (open.isEmpty()) {
        Card(onClick = { creating = true }) {
            EvenText(tr("Saving for something? Add a goal and set money aside for it: something to buy, every month, or a savings account."), color = p.muted, fontSize = 14.sp)
        }
    } else Card(padding = 0.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            open.forEachIndexed { i, g ->
                if (i > 0) Divider()
                GoalRow(vm, fmt, l, g, onOpen = { sheet = g.id }, onMoney = { money = g to it }, onSpend = { spending = g })
            }
        }
    }
    if (done.isNotEmpty()) {
        SectionLabel(tr("Done goals (%1\$s)", done.size)) { TextButtonSmall(if (showDone) tr("Hide") else tr("Show")) { showDone = !showDone } }
        if (showDone) Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                done.forEachIndexed { i, g ->
                    if (i > 0) Divider()
                    // The pencil and Delete are in its sheet, like for every goal.
                    Row(Modifier.fillMaxWidth().tap { sheet = g.id }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(p.cat(g.color)))
                        Column(Modifier.weight(1f)) {
                            Text(goalName(g), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if (g.monthly) tr("Set aside this month") else if (Goals.isBuy(g)) tr("Bought") else tr("Finished")) + " · " + fmt.inCur(g.targetCents, Goals.currencyOf(l, g)), color = p.muted, fontSize = 12.sp)
                        }
                        if (!g.monthly || g.done) {
                        if (Goals.isAccount(g)) SmallButton(tr("Back"), filled = false) { vm.update { Goals.finish(it, g.id, false) } }
                        }
                    }
                }
            }
        }
    }
    if (creating) GoalDialog(vm, null) { creating = false }
    sheet?.let { id -> GoalSheet(vm, fmt, id) { sheet = null } }
    money?.let { (g, inn) -> GoalMoneyDialog(vm, fmt, g, inn, null) { money = null } }
    spending?.let { g -> GoalSpendDialog(vm, fmt, g) { spending = null } }
}

/** One goal: ring, name (+ Reached), "X of Y", its account and its buttons. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GoalRow(vm: WalletViewModel, fmt: Fmt, l: Ledger, g: Goal, onOpen: () -> Unit, onMoney: (Boolean) -> Unit, onSpend: () -> Unit) {
    val p = P
    val cur = Goals.currencyOf(l, g)
    val have = Goals.shown(l, g)
    val reached = Goals.reached(l, g)
    val target = if (reached) g.targetCents else Goals.shownTarget(l, g)
    val frac = if (target > 0) (have.toFloat() / target).coerceIn(0f, 1f) else 0f
    val held = Goals.held(l, g)
    val col = p.cat(g.color)
    Row(Modifier.fillMaxWidth().tap(onOpen).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            val track = p.surface2
            Canvas(Modifier.size(44.dp)) {
                val w = 5.dp.toPx()
                val arc = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
                if (frac > 0) drawArc(col, -90f, 360f * frac, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Text(pct(fullPct(frac)), style = num(11.sp, FontWeight.SemiBold, p.text))
        }
        // The goal's actions sit in one "Money ▾" menu beside its name, so the row needs no extra button line (14 Dec "less space" pick 7D).
        val room = Goals.room(l, g)
        val accountOk = !Goals.isAccount(g) || l.account(g.accountId) != null
        val actions = buildList<GoalAction> {
            if (room > 0 && accountOk) add(GoalAction("piggy", tr("Set aside"), tr("Put money into this goal")) { onMoney(true) })
            if (Goals.isBuy(g) && held > 0) add(GoalAction("bag", tr("Spent"), tr("You bought it")) { onSpend() })
            if (g.monthly && held > 0) add(GoalAction("check", tr("Keep"), tr("Keep this month's money")) {
                val inAcct = g.accountId?.let { id -> l.account(id)?.name }
                vm.update(if (inAcct != null) tr("%1\$s kept in %2\$s", fmt.main(held), inAcct) else tr("%1\$s kept set aside", fmt.main(held)), watchMoves = true) { Goals.keep(it, g.id, vm.today) }
            })
            if (Goals.isAccount(g) && reached) add(GoalAction("flag", tr("Finish"), tr("Mark the goal as done")) { vm.update(tr("Goal finished")) { Goals.finish(it, g.id) } })
            if (!g.done && accountOk && Goals.maxTakeOut(l, g) > 0) add(GoalAction("back", tr("Release"), tr("Money becomes free again")) { onMoney(false) })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(goalName(g), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = actions.isNotEmpty()))
                if ((g.monthly || Goals.isAccount(g)) && g.autoKeep) Text(tr("Auto"), color = p.acc, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.clip(CircleShape).background(p.accSoft).padding(horizontal = 8.dp, vertical = 2.dp))
                // Shared with the partner (audit 4 pick 6B).
                if (g.sid != null) PartnerTag(tr("with %1\$s", partnerName(vm)))
                if (reached) Text(tr("Reached"), color = p.pos, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.clip(CircleShape).background(p.posSoft).padding(horizontal = 8.dp, vertical = 2.dp))
                if (actions.isNotEmpty()) GoalMoneyMenu(actions)
            }
            Text(tr("%1\$s of %2\$s", fmt.inCur(have, cur), fmt.inCur(target, cur)), style = num(14.sp, FontWeight.Medium, p.text))
            val kept = Goals.keptThisMonth(l, g)
            val where = when {
                g.monthly && kept > 0 && kept < g.targetCents -> tr("%1\$s set aside · %2\$s again next month", fmt.main(kept), fmt.main(g.targetCents))
                g.monthly && kept > 0 -> tr("Set aside · again next month")
                g.monthly -> g.accountId?.let { id -> l.account(id)?.name } ?: tr("Every month")
                Goals.isAccount(g) -> l.account(g.accountId)?.name ?: tr("Its account was removed")
                else -> null
            }
            val pace = Goals.perMonth(l, g)?.let { tr("≈ %1\$s a month", fmt.inCur(it, cur)) }
            val payday = g.payCents.takeIf { it > 0 }?.let { tr("+ %1\$s on payday", fmt.main(it)) }
            // Goal money kept in cash shows where it is (pick 1B), e.g. "Bargeld 40 €".
            val inCash = if (Goals.holdsMoney(g)) Goals.heldBy(l.data, g).mapNotNull { (id, c) -> l.account(id)?.takeIf { it.kind == AccountKind.CASH }?.let { it.name + " " + fmt.main(c) } }.joinToString(" · ").takeIf { it.isNotEmpty() } else null
            val fromPartner = if (g.sid != null) tr("+%1\$s from you, +%2\$s from %3\$s", fmt.main(Goals.ownProgress(l, g)), fmt.main(g.partnerCents), partnerName(vm)) else null
            listOfNotNull(fromPartner, where, inCash, pace, payday).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { EvenText(it, color = p.muted, fontSize = 12.sp) }
        }
    }
}

/** One entry of a goal's Money menu. */
private class GoalAction(val icon: String, val label: String, val hint: String, val go: () -> Unit)

/** "Money ▾": a small filled button that opens the goal's actions, each with a short line on what it does. */
@Composable
private fun GoalMoneyMenu(actions: List<GoalAction>) {
    val p = P
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).background(p.acc).tap { open = true }.semantics { role = Role.Button }.heightIn(min = 30.dp).padding(start = 10.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(tr("Money"), color = p.accInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            LineIcon("down", p.accInk, 14.dp)
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(p.surface2)) {
            actions.forEach { a ->
                androidx.compose.material3.DropdownMenuItem(
                    leadingIcon = { LineIcon(a.icon, p.text, 20.dp) },
                    text = {
                        Column {
                            Text(a.label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(a.hint, color = p.muted, fontSize = 12.sp, maxLines = 1)
                        }
                    },
                    onClick = { open = false; a.go() }
                )
            }
        }
    }
}

@Composable
private fun SmallButton(text: String, filled: Boolean, onClick: () -> Unit) {
    val p = P
    Box(
        Modifier.touch48().clip(RoundedCornerShape(10.dp)).background(if (filled) p.acc else p.surface2).tap(onClick).heightIn(min = 32.dp).padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (filled) p.accInk else p.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** A form that comes up from the bottom like every other form in the app (+, recurring, accounts). */
@Composable
internal fun BottomForm(onClose: () -> Unit, footer: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val p = P
    // Wide screens: a floating panel on the right, like every other sheet there.
    val side = isWideLayout()
    SheetDialog(onDismissRequest = onClose) {
        // Clear of the status bar on top and the gesture bar / keyboard at the bottom, scrolling when it's taller.
        Box(Modifier.fillMaxSize().tap(onClose).dialogBars(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).padding(top = if (side) 0.dp else 24.dp).sheetArea(side),
            contentAlignment = if (side) Alignment.CenterEnd else Alignment.BottomCenter) {
            Column(
                Modifier.then(if (side) Modifier.sidePanel(tall = true) else Modifier.widthIn(max = 560.dp).fillMaxWidth()).pullClose(!side, onClose).clip(sheetShape(side, 24.dp)).background(p.bg)
                    .tap { }.dialogBars(WindowInsetsSides.Bottom).imePadding()
            ) {
                // Taller than the screen: it scrolls, "More below" says so, and [footer] (Save) stays pinned under it.
                val scroll = rememberScrollState()
                val slot = remember { FooterSlot() }
                Box(Modifier.weight(1f, fill = false)) {
                    Column(Modifier.verticalScroll(scroll).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = if (footer != null) 10.dp else 18.dp)) {
                        if (!side) { Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(p.muted.copy(alpha = 0.35f)).align(Alignment.CenterHorizontally)); Gap(8.dp) }
                        androidx.compose.runtime.CompositionLocalProvider(LocalFooterSlot provides slot) { content() }
                    }
                    MoreBelow(scroll)
                }
                if (footer != null) PinnedFooter(footer) else FooterOf(slot)
            }
        }
    }
}

/** The Delete question's text: what happens to the money, and that the goal's Set aside entries go too (3 A, 13 Dec). */
internal fun deleteGoalText(vm: WalletViewModel, g: app.simplewallet.core.Goal): String {
    val money = if (Goals.held(vm.ledger, g) > 0) tr("Its money becomes free again in its accounts.") else tr("Money stays where it is; only the goal goes.")
    val n = Goals.markerCount(vm.data, g.id)
    return when {
        n == 0 -> money
        n == 1 -> money + " " + tr("Its set-aside entry goes too. It only marked money for the goal, so no balance changes.")
        else -> money + " " + tr("Its %1\$s set-aside entries go too. They only marked money for the goal, so no balance changes.", n)
    }
}

/** New goal, or edit / delete one. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GoalDialog(vm: WalletViewModel, g: Goal?, inAccount: String? = null, onCreated: (String) -> Unit = {}, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    var name by remember { mutableStateOf(g?.let { goalName(it) } ?: "") }
    var target by remember { mutableStateOf(g?.let { Money.toInput(it.targetCents) } ?: "") }
    var by by remember { mutableStateOf(g?.by) }
    val savers = d.accounts.filter { !it.archived && it.kind != AccountKind.CARD && (it.savings != SavingsMode.NONE || it.kind == AccountKind.DEPOT) }.ifEmpty { d.accounts.filter { it.kind != AccountKind.CARD } }
    // "+ New goal in this account" from a savings account (or depot) starts as that account's savings account goal.
    val fromSaver = inAccount?.takeIf { id -> g == null && savers.any { it.id == id && (it.savings == SavingsMode.WHOLE || it.kind == AccountKind.DEPOT) } }
    // 0 something to buy, 1 savings account, 2 every month
    var mode by remember { mutableStateOf(if (g?.monthly == true) 2 else if (g?.accountId != null || fromSaver != null) 1 else 0) }
    val linked = mode == 1
    var acct by remember { mutableStateOf(g?.accountId?.takeIf { g.monthly != true } ?: fromSaver ?: savers.firstOrNull()?.id) }
    // Every month: where the money is kept (null = the accounts it came from).
    val monthAccts = d.accounts.filter { !it.archived && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT }
    var macct by remember { mutableStateOf(g?.accountId?.takeIf { g.monthly }) }
    var color by remember { mutableStateOf(g?.color ?: GOAL_COLORS[d.goals.size % GOAL_COLORS.size]) }
    // Payday filling: amount, which income (null = any), from which account (null = where it arrives).
    var pay by remember { mutableStateOf(g?.payCents?.takeIf { it > 0 }?.let { Money.toInput(it) } ?: "") }
    var payIncome by remember { mutableStateOf(g?.payIncome) }
    var payFrom by remember { mutableStateOf(g?.payFrom) }
    // New savings account goals finish by themselves; new Every month goals wait for the button.
    var autoKeepSet by remember { mutableStateOf(g?.autoKeep) }
    val autoKeep = autoKeepSet ?: (mode == 1)
    val incomes = d.recurring.filter { it.income && (!app.simplewallet.core.Life.isOver(it) || it.id == g?.payIncome) }
    var pickDate by remember { mutableStateOf(false) }
    // Payday amount and colour sit under "More options" (open when the goal already fills on payday).
    var more by remember { mutableStateOf((g?.payCents ?: 0L) > 0L) }
    // "With Anna" (audit 4 pick 6B): only while paired, and not for a savings account goal (its money is the account).
    var shared by remember { mutableStateOf(g?.sid != null) }
    val canShare = d.share != null && mode != 1
    val amount = Money.parse(target)
    val ok = name.isNotBlank() && amount != null && amount > 0 && (!linked || acct != null)
    // Decision 1 C (13 Dec): compact so it fits without scrolling, and Save pinned at the bottom.
    val leave = guarded(vm, name, target, by, mode, acct, macct, color, pay, payIncome, payFrom, autoKeepSet, shared, onClose = onClose)
    BottomForm(leave, footer = {
        SaveButton(if (name.isBlank()) tr("Enter a name") else if (!ok) tr("Enter an amount") else if (g == null) tr("Add goal") else tr("Save"), ok) {
            if (!ok) return@SaveButton
            val a = if (linked) acct else if (mode == 2) macct else null
            val monthly = mode == 2
            // The default name stays untranslated in the data, so it follows the language.
            val saveName = if (monthly && name.trim() == tr(Goals.MONTHLY_NAME)) Goals.MONTHLY_NAME else name
            val payCents = Money.parse(pay) ?: 0L
            val inc = payIncome?.takeIf { id -> incomes.any { it.id == id } }
            fun extras(data: app.simplewallet.core.WalletData, id: String) = Goals.setPayday(data, id, payCents, if (payCents > 0) inc else null, if (payCents > 0) payFrom else null)
                .let { x -> x.copy(goals = x.goals.map { if (it.id == id) it.copy(autoKeep = (monthly || linked) && autoKeep) else it }) }
            fun share(data: app.simplewallet.core.WalletData, id: String) =
                if (d.share == null) data else app.simplewallet.core.Partner.setGoalShared(data, id, shared && canShare)
            if (g == null) { val newId = "g${vm.data.nextId}"; vm.update { val id = "g${it.nextId}"; share(extras(Goals.add(it, saveName, amount!!, by, a, color, monthly), id), id) }; onCreated(newId) }
            else vm.update { share(extras(Goals.update(it, g.copy(name = saveName.trim(), targetCents = amount!!, by = if (monthly) null else by, accountId = a, color = color, monthly = monthly, protect = false), vm.today), g.id), g.id) }
            onClose()
        }
    }) {
        run {
            SheetHeader(if (g == null) tr("New goal") else goalName(g), onClose = leave)
            Gap(12.dp)
            InputField(name, { name = it }, tr("Name, e.g. Japan trip"), bg = p.surface)
            Gap(10.dp)
            val goalCur = if (linked) d.accounts.firstOrNull { it.id == acct }?.currency?.takeIf { it != d.settings.currency } else null
            // Target and "by" date share one row.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField(target, { target = it }, tr("Target amount"), Modifier.weight(1f), app.simplewallet.core.Currency.of(goalCur ?: d.settings.currency))
                if (mode != 2) Row(
                    Modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).tap { pickDate = true }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LineIcon("calendar", p.acc, 18.dp)
                    Text(by?.let { shortDate(it, withYear = true) } ?: tr("By date"), color = p.acc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    if (by != null) Box(Modifier.size(48.dp).clip(CircleShape).tap { by = null }.semanticsLabel(tr("Remove the date")), contentAlignment = Alignment.Center) { LineIcon("close", p.muted, 16.dp) }
                }
            }
            // The payday amount misses the date: both ways out (25 Dec pick 74 A).
            val payNow = Money.parse(pay) ?: 0L
            val goalBy = by
            if (mode != 2 && goalCur == null && goalBy != null && amount != null) Goals.late(d, amount - (g?.let { Goals.progress(vm.ledger, it.copy(targetCents = Long.MAX_VALUE)) } ?: 0L), payNow, goalBy, payIncome?.takeIf { id -> incomes.any { it.id == id } }, vm.today)?.let { x ->
                Gap(10.dp)
                LateGoal(x, payNow, goalBy, onMove = { by = x.doneOn }) { c -> pay = Money.toInput(c); more = true }
            }
            Gap(12.dp)
            EvenText(tr("How it fills"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Gap(8.dp)
            // The three kinds as one switch; only the picked one explains itself.
            Segmented(listOf(0 to tr("To buy"), 1 to tr("Savings account"), 2 to tr("Every month")), mode, { mode = it }, fontSize = 12.5.sp, onSheet = true, fitLabels = true)
            Gap(6.dp)
            EvenText(when (mode) {
                0 -> tr("Set money aside for it in an account. It stays there, in your total, until you spend it.")
                1 -> tr("Progress is what is set aside in that account. Set aside moves money there.")
                else -> tr("Set money aside for it. Reached, it stays set aside in the account. Starts again each month.")
            }, color = p.muted, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
            if (linked) {
                Gap(10.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    savers.forEach { a -> Pill(a.name, acct == a.id, a.icon, acctColors(d)(a.id)) { acct = a.id } }
                }
            }
            if (mode == 2) {
                Gap(10.dp)
                EvenText(tr("Keep it set aside in"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Gap(8.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(tr("Where it came from"), macct == null) { macct = null }
                    monthAccts.forEach { a -> Pill(a.name, macct == a.id, a.icon, acctColors(d)(a.id)) { macct = a.id } }
                }
                Gap(6.dp)
                val an = monthAccts.firstOrNull { it.id == macct }?.name
                EvenText(if (an == null) tr("When kept, it stays set aside in the accounts it is in.") else tr("When kept, it moves to %1\$s and stays set aside there.", an), color = p.muted, fontSize = 12.sp)
            }
            if (mode == 2 || mode == 1) {
                Gap(10.dp)
                Row(Modifier.fillMaxWidth().tap { autoKeepSet = !autoKeep }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        EvenText(if (mode == 1) tr("Finish by itself when reached") else tr("Keep it by itself when full"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        EvenText(if (mode == 1) tr("Moves to Done goals once it's full. Off: it waits for your Finish.") else tr("Stays set aside by itself once it's full."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    Switch(autoKeep)
                }
            }
            if (canShare) {
                Gap(10.dp)
                Row(Modifier.fillMaxWidth().tap { shared = !shared }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        EvenText(tr("With %1\$s", partnerName(vm)), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        EvenText(tr("Both phones see this goal and both can set aside for it. Each one's money stays in their own accounts."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    Switch(shared)
                }
            }
            Gap(12.dp)
            // Colour sits in the form now; More options keeps only the payday amount.
            EvenText(tr("Colour"), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Gap(8.dp)
            Row {
                GOAL_COLORS.forEach { c ->
                    Box(Modifier.size(48.dp).clip(CircleShape).tap { color = c }.semantics { selected = c == color; role = Role.RadioButton }, contentAlignment = Alignment.Center) { Box(Modifier.size(32.dp).clip(CircleShape).background(p.cat(c)).then(if (c == color) Modifier.padding(3.dp).clip(CircleShape).background(p.bg).padding(3.dp).clip(CircleShape).background(p.cat(c)) else Modifier)) }
                }
            }
            Gap(4.dp)
            Row(Modifier.fillMaxWidth().tap { more = !more }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("More options"), color = p.acc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(tr("payday amount"), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                LineIcon(if (more) "down" else "chevron", p.muted, 16.dp)
            }
            if (more) {
            Gap(4.dp)
            EvenText(tr("On payday, set aside"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Gap(8.dp)
            InputField(pay, { v -> pay = v.filter { it.isDigit() || it == ',' || it == '.' } }, tr("Amount (optional)"), numeric = true, bg = p.surface)
            if ((Money.parse(pay) ?: 0L) > 0) {
                Gap(8.dp)
                EvenText(tr("When this arrives"), color = p.muted, fontSize = 13.sp)
                Gap(6.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    incomes.forEach { r -> Pill(r.name, payIncome == r.id) { payIncome = r.id } }
                    Pill(tr("Any income"), payIncome == null || incomes.none { it.id == payIncome }) { payIncome = null }
                }
                Gap(8.dp)
                EvenText(tr("From"), color = p.muted, fontSize = 13.sp)
                Gap(6.dp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(tr("Where it arrives"), payFrom == null) { payFrom = null }
                    d.accounts.filter { !it.archived && it.kind != AccountKind.CARD && it.kind != AccountKind.DEPOT && it.kind != AccountKind.CASH && (it.currency == null || it.currency == d.settings.currency) }.forEach { a -> Pill(a.name, payFrom == a.id, a.icon, acctColors(d)(a.id)) { payFrom = a.id } }
                }
            }
            }
            if (g != null) { Gap(12.dp); DeleteLine { vm.ask(tr("Delete %1\$s?", goalName(g)), deleteGoalText(vm, g), tr("Delete")) { vm.update(tr("Goal deleted")) { Goals.delete(it, g.id, vm.today) }; onClose() } } }
        }
    }
    if (pickDate) DatePickDialog(by ?: vm.today.plusMonths(6), { by = it }) { pickDate = false }
}

/** "+ New goal in this account": the new goal form ([inAccount]: the account sheet it came from); [onCreated] gets the new goal's id. */
@Composable
internal fun NewGoalDialog(vm: WalletViewModel, inAccount: String?, onCreated: (String) -> Unit, onClose: () -> Unit) = GoalDialog(vm, null, inAccount = inAccount, onCreated = onCreated, onClose = onClose)

/**
 * The goal sheet (decision 1 A), the same from every goal row (account sheet, Money › Goals) and from the goal's
 * entries in Recent and Entries (8 A): how far it is, where its money is, Set aside / Release / Spent (Keep for
 * Every month, Finish for a reached savings account goal) as one row of equal buttons, and Edit goal.
 * [from]: the account sheet it was opened from (Set aside takes from there). [entryId]: the entry it was opened
 * from ("This entry … · Undo it").
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GoalSheet(vm: WalletViewModel, fmt: Fmt, goalId: String, from: String? = null, entryId: Long? = null, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val g = d.goals.firstOrNull { it.id == goalId }
    if (g == null) { androidx.compose.runtime.LaunchedEffect(goalId) { onClose() }; return }
    var money by remember { mutableStateOf<Boolean?>(null) }
    var spending by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    /** The place tapped under "Where it is": Release starts there. */
    var relFrom by remember { mutableStateOf<String?>(null) }
    val cur = Goals.currencyOf(l, g)
    val have = Goals.shown(l, g)
    val reached = Goals.reached(l, g)
    val target = if (reached) g.targetCents else Goals.shownTarget(l, g)
    val frac = if (target > 0) (have.toFloat() / target).coerceIn(0f, 1f) else 0f
    val held = Goals.held(l, g)
    val col = p.cat(g.color)
    BottomForm(onClose) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                val track = p.surface2
                Canvas(Modifier.size(56.dp)) {
                    val w = 6.dp.toPx()
                    val arc = Size(size.width - w, size.height - w)
                    drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
                    if (frac > 0) drawArc(col, -90f, 360f * frac, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
                }
                Text(pct(fullPct(frac)), style = num(12.sp, FontWeight.SemiBold, p.text))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(goalName(g), color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(tr("%1\$s of %2\$s", fmt.inCur(have, cur), fmt.inCur(target, cur)), style = num(14.sp, FontWeight.Medium, p.text))
            }
            IconButtonBox("pencil", tr("Edit goal")) { editing = true }
            IconButtonBox("close", tr("Close"), onClick = onClose)
        }
        Gap(10.dp)
        // Where the money is: "In Girokonto 500 € · Tagesgeld 300 €".
        val parts = if (Goals.holdsMoney(g)) Goals.heldBy(d, g).mapNotNull { (id, c) -> l.account(id)?.let { it.name + " " + fmt.main(c) } } +
            (if (Goals.isBuy(g) && g.potCents > 0) listOf(tr("older savings %1\$s", fmt.main(g.potCents))) else emptyList())
        else listOfNotNull(l.account(g.accountId)?.let { a -> Goals.maxTakeOut(l, g).takeIf { it > 0 }?.let { a.name + " " + fmt.inCur(it, cur) } })
        // 19 Dec pick 1A: "Where it is" as one chip per account (tap = Release), instead of one grey line.
        val heldIn = if (Goals.holdsMoney(g)) Goals.heldBy(d, g).mapNotNull { (id, c) -> l.account(id)?.let { Triple(id, it.name, c) } } else emptyList()
        val relOk = !g.done && (!Goals.isAccount(g) || l.account(g.accountId) != null) && Goals.maxTakeOut(l, g) > 0
        if (heldIn.isEmpty()) EvenText(if (parts.isEmpty()) tr("Nothing set aside for it yet") else tr("In %1\$s", parts.joinToString(" · ")), color = p.muted, fontSize = 13.sp, lineHeight = 17.sp)
        else Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvenText(tr("Where it is"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (relOk) Text(tr("tap one to release"), color = p.muted, fontSize = 12.sp, maxLines = 1)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    heldIn.forEach { (id, name, c) -> DotChip(name, fmt.main(c), p.accountColor(d, id), if (relOk) ({ relFrom = id; money = false }) else null) }
                    if (Goals.isBuy(g) && g.potCents > 0) DotChip(tr("older savings"), fmt.main(g.potCents), p.muted)
                }
            }
        }
        Gap(2.dp)
        val kind = when { g.monthly -> tr("Every month"); Goals.isAccount(g) -> tr("Savings account"); else -> tr("Something to buy") }
        val kept = Goals.keptThisMonth(l, g)
        val keptLine = if (g.monthly && kept > 0) tr("%1\$s set aside · %2\$s again next month", fmt.main(kept), fmt.main(g.targetCents)) else null
        val byLine = g.by?.takeIf { !g.monthly }?.let { tr("by %1\$s", shortDate(it, withYear = true)) }
        val pace = Goals.perMonth(l, g)?.let { tr("≈ %1\$s a month", fmt.inCur(it, cur)) }
        val payday = g.payCents.takeIf { it > 0 }?.let { tr("+ %1\$s on payday", fmt.main(it)) }
        EvenText(listOfNotNull(kind, keptLine, byLine, pace, payday).joinToString(" · "), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
        // Opened from one of its entries: what that entry did, and a way to take it back.
        val entry = entryId?.let { id -> d.txs.firstOrNull { it.id == id && Goals.ofEntry(d, it)?.id == g.id } }
        if (entry != null) {
            Gap(12.dp)
            val amt = fmt.main(kotlin.math.abs(entry.amountCents))
            val today = entry.date == vm.today
            val what = if (entry.amountCents >= 0) { if (today) tr("This entry: %1\$s set aside today", amt) else tr("This entry: %1\$s set aside on %2\$s", amt, dateText(entry.date, vm.today)) }
                else { if (today) tr("This entry: %1\$s released today", amt) else tr("This entry: %1\$s released on %2\$s", amt, dateText(entry.date, vm.today)) }
            val acctName = l.account(entry.accountId)?.name ?: ""
            val canUndo = Goals.canUndo(d, entry, vm.today)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineIcon("flag", col, 18.dp)
                Column(Modifier.weight(1f)) {
                    EvenText(what, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    EvenText(if (canUndo) (if (entry.amountCents >= 0) tr("from %1\$s", acctName) else tr("free again in %1\$s", acctName))
                        else tr("Can't be undone now: the money has moved on since."), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
                }
                if (canUndo) TextButtonSmall(tr("Undo it")) {
                    vm.update(tr("Entry undone")) { Goals.undo(it, entry.id, vm.today) }
                }
            }
        }
        // 19 Dec pick 1A: what went in or out lately, each with Undo while it can still be taken back.
        GoalLately(vm, fmt, g)
        // Set aside / Release / Spent (or Keep, Finish): one row, equal buttons, only those that can do something.
        val accountOk = !Goals.isAccount(g) || l.account(g.accountId) != null
        val canPut = !g.done && accountOk && Goals.room(l, g) > 0
        val canRelease = !g.done && accountOk && Goals.maxTakeOut(l, g) > 0
        // The third button fits the goal's kind: Spent (something to buy), Keep (every month), Finish (savings account, reached).
        val third: String? = when {
            g.done -> null
            Goals.isBuy(g) && held > 0 -> tr("Spent")
            g.monthly && held > 0 -> tr("Keep")
            Goals.isAccount(g) && reached -> tr("Finish")
            else -> null
        }
        fun onThird() {
            when {
                Goals.isBuy(g) -> { spending = true }
                g.monthly -> {
                    val inAcct = g.accountId?.let { id -> l.account(id)?.name }
                    vm.update(if (inAcct != null) tr("%1\$s kept in %2\$s", fmt.main(held), inAcct) else tr("%1\$s kept set aside", fmt.main(held)), watchMoves = true) { Goals.keep(it, g.id, vm.today) }
                }
                else -> { vm.update(tr("Goal finished")) { Goals.finish(it, g.id) }; onClose() }
            }
        }
        if (canPut || canRelease || third != null) {
            Gap(14.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canRelease) DialogChoice(tr("Release"), Modifier.weight(1f), p.surface2, p.text) { relFrom = null; money = false }
                if (third != null) DialogChoice(third, Modifier.weight(1f), p.surface2, p.text) { onThird() }
                if (canPut) DialogChoice(tr("Set aside"), Modifier.weight(1f), p.acc, p.accInk) { money = true }
            }
        }
    }
    money?.let { inn -> GoalMoneyDialog(vm, fmt, g, inn, if (inn) from else relFrom) { money = null } }
    if (spending) GoalSpendDialog(vm, fmt, g) { spending = false; if (vm.data.goals.firstOrNull { it.id == goalId }?.done != false) onClose() }
    if (editing) GoalDialog(vm, g) { editing = false }
}

/** What a source account can give to a goal: "500,00 € free · 2.500,00 € set aside" (mockup 05 A). */
private fun sourceSub(l: Ledger, fmt: Fmt, accountId: String, cur: String?): String {
    val a = l.account(accountId) ?: return ""
    val give = Goals.canGive(l, accountId)
    if (a.savings != SavingsMode.PART || a.kind == AccountKind.DEPOT) return tr("%1\$s set aside, not in a goal yet", fmt.inCur(give, cur))
    val nb = l.nativeBalance(accountId)
    val aside = kotlin.math.max(0L, kotlin.math.min(l.nativeSavedPart(accountId), nb)) + l.nativeGoalIn(accountId)
    return if (aside > 0) tr("%1\$s free · %2\$s set aside", fmt.inCur(give, cur), fmt.inCur(aside, cur)) else tr("%1\$s free", fmt.inCur(give, cur))
}

/** One account to take money from, with what it can give and (picked) a one-tap Max chip. */
/** 19 Dec pick 1A: a goal's last set-asides, releases and its purchase, newest first; Undo while [Goals.canUndo]. */
@Composable
private fun GoalLately(vm: WalletViewModel, fmt: Fmt, g: Goal) {
    val p = P
    val d = vm.data
    val moves = Goals.moves(d, g.id)
    if (moves.isEmpty()) return
    var all by remember(g.id) { mutableStateOf(false) }
    Gap(12.dp)
    HistoryCard(tr("Lately")) {
        moves.take(if (all) moves.size else 3).forEachIndexed { i, t ->
            if (i > 0) Divider()
            val acct = vm.ledger.account(t.accountId)?.name ?: ""
            val (label, sign, col) = when {
                Goals.isGoalSpend(t) -> Triple(tr("Spent"), "−", p.text)
                t.amountCents >= 0 -> Triple(tr("Set aside"), "+", p.pos)
                else -> Triple(tr("Released"), "−", p.text)
            }
            val undo = t.kind == app.simplewallet.core.TxKind.GOAL && Goals.canUndo(d, t, vm.today)
            HistoryRow(rowDate(t.date, vm.today), label, acct, sign + fmt.main(kotlin.math.abs(t.amountCents)), col,
                if (undo) tr("Undo") else null, {
                    // It moves money back, so it asks first (25 Dec pick 93 A).
                    vm.ask(tr("Undo this?"), tr("%1\$s goes back to where it came from.", fmt.inCur(kotlin.math.abs(t.amountCents), Goals.currencyOf(vm.ledger, g))), tr("Undo"), danger = false) { vm.update(tr("Entry undone")) { Goals.undo(it, t.id, vm.today) } }
                })
        }
        if (moves.size > 3) HistoryMore(if (all) tr("Show less") else tr("See all %1\$s", moves.size)) { all = !all }
    }
}

@Composable
private fun SourceRow(name: String, sub: String, on: Boolean, maxLabel: String?, onMax: () -> Unit, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) p.accSoft else p.surface)
            .then(if (on) Modifier.border(1.5.dp, p.acc, RoundedCornerShape(14.dp)) else Modifier)
            .semantics { selected = on; role = Role.RadioButton }
            .tap(onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = if (on) p.acc else p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        if (maxLabel != null) Box(Modifier.touch48().clip(RoundedCornerShape(99.dp)).background(p.acc).tap(onMax).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(maxLabel, color = p.accInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/**
 * Set aside money for a goal, or release it. Set aside shows each source with its free money, never takes more
 * than the picked account can give ([Goals.maxPutIn]), and offers Max (mockup 05 A).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GoalMoneyDialog(vm: WalletViewModel, fmt: Fmt, g: Goal, putIn: Boolean, from: String? = null, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    var amount by remember { mutableStateOf("") }
    val holds = Goals.holdsMoney(g)
    val others = Goals.sources(d, g)
    val linkedAcct = l.account(g.accountId)
    // A savings account goal on an everyday account can also set aside (or release) money already there.
    val canStay = !holds && linkedAcct?.savings == SavingsMode.PART && linkedAcct.kind != AccountKind.DEPOT
    // Where the money comes from (Set aside) or, for a savings account goal, goes to; null = already there / stays there.
    var other by remember { mutableStateOf(when {
        from != null && others.any { it.id == from } -> from
        from != null && from == g.accountId && canStay -> null
        putIn || !holds -> others.firstOrNull()?.id
        else -> null
    }) }
    // Release: which account's slice becomes free (the one tapped, else where most of it is).
    val slices = if (!putIn && holds) Goals.heldBy(d, g).filterKeys { l.account(it) != null } else emptyMap()
    var out by remember { mutableStateOf(if (putIn || !holds) null else from?.takeIf { it in slices } ?: slices.maxByOrNull { it.value }?.key) }
    var pieces by remember(other, out) { mutableStateOf(mapOf<Int, Int>()) }
    val leave = guarded(vm, amount, onClose = onClose)
    BottomForm(leave) {
        run {
            SheetHeader((if (putIn) tr("Set aside") else tr("Release")) + " · " + goalName(g), onClose = leave)
            Gap(14.dp)
            val cur = Goals.currencyOf(l, g)
            AmountField(amount, { amount = it }, tr("Amount"), cur = app.simplewallet.core.Currency.of(cur ?: d.settings.currency))
            Gap(8.dp)
            val cents = Money.parse(amount)
            val acctName = linkedAcct?.name ?: ""
            if (putIn) {
                if (other == null && !canStay) other = others.firstOrNull()?.id
                val max = Goals.maxPutIn(d, g.id, other, vm.today)
                EvenText(tr("From"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Gap(8.dp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { a ->
                        val on = other == a.id
                        SourceRow(a.name, sourceSub(l, fmt, a.id, cur), on, if (on && max > 0) tr("Max %1\$s", fmt.inCur(max, cur)) else null, { amount = Money.toInput(max) }) { other = a.id }
                    }
                    if (canStay && linkedAcct != null) {
                        val on = other == null
                        SourceRow(tr("Already in %1\$s", acctName), sourceSub(l, fmt, linkedAcct.id, cur), on, if (on && max > 0) tr("Max %1\$s", fmt.inCur(max, cur)) else null, { amount = Money.toInput(max) }) { other = null }
                    }
                }
                // Cash (pick 1B): pick the bills, so the counted pockets keep matching. From cash they leave To spend
                // (and land in Set aside when the goal keeps them there); into a cash goal account they are the bills you got.
                val cashAcct = when {
                    other != null && l.account(other)?.kind == AccountKind.CASH -> l.account(other)
                    other == null && canStay && linkedAcct?.kind == AccountKind.CASH -> linkedAcct
                    other != null && !holds && linkedAcct?.kind == AccountKind.CASH -> linkedAcct
                    else -> null
                }?.takeIf { it.cashCounted }
                val incoming = cashAcct != null && other != null && cashAcct.id == g.accountId
                if (cashAcct != null) {
                    val cc = app.simplewallet.core.Cash.currencyOf(cashAcct)
                    val have = cashAcct.cashSpend
                    val list = if (incoming) cc.bills.sortedDescending() else (cc.bills + cc.coins).filter { (have[it] ?: 0) > 0 }.sortedDescending()
                    Gap(10.dp)
                    EvenText(if (incoming) tr("Which bills did you get?") else tr("Which bills go in?"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Gap(6.dp)
                    Card(padding = 0.dp) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                            if (list.isEmpty()) EvenText(tr("Nothing in To spend. Count your cash first."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                            list.forEach { v ->
                                val k = pieces[v] ?: 0
                                val most = if (incoming) 999 else have[v] ?: 0
                                fun set(x: Int) { pieces = (pieces + (v to x.coerceIn(0, most))).filterValues { it > 0 }; amount = Money.toInput(app.simplewallet.core.Cash.total(pieces)) }
                                PieceRow(v, if (incoming) "" else tr("of %1\$s", most), k, { set(k - 1) }, { set(k + 1) }, cc)
                            }
                        }
                    }
                }
                Gap(6.dp)
                Text(when {
                    cashAcct != null && incoming -> tr("They go into the Set aside pocket of %1\$s, so your count stays right.", cashAcct.name)
                    cashAcct != null && (holds || other == null) -> tr("The bills move from To spend to Set aside, so your count stays right.")
                    cashAcct != null -> tr("The bills leave To spend in %1\$s.", cashAcct.name)
                    holds -> tr("Stays in the account and in your total, set aside for this goal: no longer free to spend.")
                    other == null -> tr("Sets aside free money already in %1\$s.", acctName)
                    else -> tr("Saved as a move to %1\$s, like moving money yourself.", acctName)
                }, color = p.muted, fontSize = 12.sp)
                Gap(16.dp)
                // Never more than the account can give or the goal still needs: the amount is capped and the note says why.
                val capped = if (cents != null && cents > 0) kotlin.math.min(cents, max) else null
                if (cents != null && cents > max) {
                    val room = Goals.room(l, g)
                    val srcName = (if (other == null) linkedAcct else l.account(other))?.name ?: ""
                    val note = when {
                        room <= 0 -> tr("This goal is full.")
                        max >= room -> tr("The goal needs only %1\$s more.", fmt.inCur(room, cur))
                        else -> tr("You typed %1\$s. %2\$s can give %3\$s without touching what you set aside.", fmt.inCur(cents, cur), srcName, fmt.inCur(max, cur))
                    }
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.accSoft).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        EvenText(note, color = p.acc, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Gap(8.dp)
                }
                val ok = capped != null && capped > 0
                FormFooter {
                    BigButton(if (ok) tr("Set aside %1\$s", fmt.inCur(capped!!, cur)) else if (cents != null && cents > 0) tr("Nothing free to set aside") else tr("Enter an amount"), ok) {
                        val c = capped ?: return@BigButton
                        if (!ok) return@BigButton
                        val ps = pieces.takeIf { app.simplewallet.core.Cash.total(it) == c }
                        vm.update(tr("Set aside %1\$s", fmt.inCur(c, cur))) { Goals.putIn(it, g.id, c, other, vm.today, ps) }
                        onClose()
                    }
                }
            } else {
                if (holds) {
                    val pot = Goals.isBuy(g) && g.potCents > 0
                    if (slices.size + (if (pot) 1 else 0) > 1) {
                        EvenText(tr("From"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Gap(8.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            slices.forEach { (id, c) -> l.account(id)?.let { a -> Pill(a.name + " · " + fmt.inCur(c, cur), out == id, a.icon, acctColors(d)(id)) { out = id } } }
                            if (pot) Pill(tr("older savings") + " · " + fmt.inCur(g.potCents, cur), out == null) { out = null }
                        }
                        Gap(6.dp)
                    }
                    val inn = out?.let { l.account(it)?.name }
                    EvenText(if (inn != null) tr("Free again in %1\$s.", inn) else tr("Becomes free again in the account it is in."), color = p.muted, fontSize = 12.sp)
                } else {
                    EvenText(tr("To"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Gap(8.dp)
                    if (other == null && !canStay) other = others.firstOrNull()?.id
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        others.forEach { a -> Pill(a.name, other == a.id, a.icon, acctColors(d)(a.id)) { other = a.id } }
                        if (canStay) Pill(tr("Stays in the account"), other == null) { other = null }
                    }
                    Gap(6.dp)
                    Text(if (other == null) tr("Stays in %1\$s, free again.", acctName) else tr("Saved as a move from %1\$s.", acctName), color = p.muted, fontSize = 12.sp)
                }
                // Cash (pick 6A): which bills come out of Set aside. Staying in the cash, a bigger bill is fine: the
                // difference comes back from To spend (a 50 € out for 30 € brings a 20 € back).
                val held = Goals.heldBy(d, g)
                val relCash = (if (holds) (out ?: held.keys.singleOrNull())?.let { l.account(it) } else linkedAcct?.takeIf { it.savings == SavingsMode.PART })
                    ?.takeIf { it.kind == AccountKind.CASH && it.cashCounted }
                val swapOk = relCash != null && (holds || other == null)
                if (relCash != null) {
                    val cc = app.simplewallet.core.Cash.currencyOf(relCash)
                    val have = relCash.cashSaved
                    Gap(10.dp)
                    EvenText(tr("Which bills come out?"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Gap(6.dp)
                    Card(padding = 0.dp) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                            val list = (cc.bills + cc.coins).filter { (have[it] ?: 0) > 0 }.sortedDescending()
                            if (list.isEmpty()) EvenText(tr("Nothing counted in Set aside yet."), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                            list.forEach { v ->
                                val k = pieces[v] ?: 0
                                val most = have[v] ?: 0
                                fun set(x: Int) { pieces = (pieces + (v to x.coerceIn(0, most))).filterValues { it > 0 }; if (amount.isBlank() || !swapOk) amount = Money.toInput(app.simplewallet.core.Cash.total(pieces)) }
                                PieceRow(v, tr("of %1\$s in Set aside", most), k, { set(k - 1) }, { set(k + 1) }, cc)
                            }
                        }
                    }
                    val sum = app.simplewallet.core.Cash.total(pieces)
                    val over = if (cents != null) sum - cents else 0L
                    if (sum > 0 && cents != null && over > 0) {
                        Gap(6.dp)
                        val back = if (swapOk) app.simplewallet.core.Cash.pick(relCash, relCash.cashSpend + pieces.mapValues { (v, k) -> (relCash.cashSpend[v] ?: 0) + k }, over) else null
                        EvenText(if (back != null) tr("%1\$s comes back from To spend into Set aside, so your count stays right.", fmt.inCur(over, Goals.currencyOf(l, g)))
                            else tr("Pick bills that add up to the amount."), color = if (back != null) p.muted else p.warn, fontSize = 12.sp)
                    }
                }
                Gap(16.dp)
                // A goal never gives back more than it holds: say so instead of quietly capping.
                val room = out?.let { slices[it] } ?: Goals.maxTakeOut(l, g)
                val tooMuch = cents != null && cents > room
                if (tooMuch) {
                    EvenText(tr("Only %1\$s possible · use %1\$s", fmt.inCur(room, cur)), color = p.warn, fontSize = 13.sp, modifier = Modifier.tap { amount = Money.toInput(room) })
                    Gap(8.dp)
                }
                val ok = cents != null && cents > 0 && !tooMuch
                FormFooter {
                    BigButton(if (ok) tr("Release %1\$s", fmt.inCur(cents!!, cur)) else if (tooMuch) tr("Only %1\$s possible", fmt.inCur(room, cur)) else tr("Enter an amount"), ok) {
                        if (!ok) return@BigButton
                        val ps = pieces.takeIf { it.isNotEmpty() && app.simplewallet.core.Cash.total(it) >= cents!! }
                        vm.update(tr("Released %1\$s", fmt.inCur(cents!!, cur))) { Goals.takeOut(it, g.id, cents, other, vm.today, ps, out) }
                        onClose()
                    }
                }
            }
        }
    }
}

/** Something to buy: you bought it. Logged once as spending (marked as from the goal); the goal is done. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GoalSpendDialog(vm: WalletViewModel, fmt: Fmt, g: Goal, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    val held = Goals.held(vm.ledger, g)
    var cost by remember { mutableStateOf(Money.toInput(held)) }
    val cents = Money.parse(cost)
    val cats = d.categories.filter { !it.isIncome }
    var cat by remember { mutableStateOf(app.simplewallet.core.Recognition.guess(g.name, d.learned, cats.map { it.id }.toSet())?.categoryId ?: "shop".takeIf { id -> cats.any { it.id == id } } ?: cats.firstOrNull()?.id) }
    val leave = guarded(vm, cost, cat, onClose = onClose)
    BottomForm(leave) {
        SheetHeader(tr("Spent") + " · " + goalName(g), onClose = leave)
        Gap(14.dp)
        // It rarely costs exactly what you saved (25 Dec pick 76 A).
        EvenText(tr("What did it cost?"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Gap(8.dp)
        AmountField(cost, { cost = it }, tr("Amount"))
        Gap(8.dp)
        Card {
            SumLine(tr("Set aside"), fmt.main(held), p.text)
            if (cents != null && cents < held) SumLine(tr("Left over, free again"), fmt.main(held - cents), p.pos)
            if (cents != null && cents > held) SumLine(tr("The rest from %1\$s", vm.ledger.account(Goals.heldBy(d, g).keys.firstOrNull())?.name ?: tr("your account")), fmt.main(cents - held), p.text)
        }
        Gap(14.dp)
        EvenText(tr("Category"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Gap(8.dp)
        // The same picker as on +: categories you switched off are behind "More…".
        CatPills(d, cats.filter { it.onSpent || it.id == cat }, cats.filter { !it.onSpent && it.id != cat }, cat, { cat = it })
        // Paid with goal cash (pick 6A): which bills left Set aside; the change goes to To spend.
        val src = Goals.heldBy(d, g).entries.singleOrNull()
        val payCash = src?.let { vm.ledger.account(it.key) }?.takeIf { it.kind == AccountKind.CASH && it.cashCounted }
        var paid by remember { mutableStateOf(payCash?.let { app.simplewallet.core.Cash.pick(it, it.cashSaved, src.value) } ?: emptyMap()) }
        val need = if (src != null && cents != null) minOf(cents, src.value) else src?.value ?: 0L
        LaunchedEffect(need) { if (payCash != null && need != src.value) app.simplewallet.core.Cash.pick(payCash, payCash.cashSaved, need)?.let { paid = it } }
        if (payCash != null) {
            val cc = app.simplewallet.core.Cash.currencyOf(payCash)
            Gap(12.dp)
            EvenText(tr("What did you pay with?"), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Gap(6.dp)
            Card(padding = 0.dp) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    (cc.bills + cc.coins).filter { (payCash.cashSaved[it] ?: 0) > 0 }.sortedDescending().forEach { v ->
                        val k = paid[v] ?: 0
                        val most = payCash.cashSaved[v] ?: 0
                        PieceRow(v, tr("of %1\$s in Set aside", most), k, { paid = (paid + (v to (k - 1).coerceIn(0, most))).filterValues { it > 0 } }, { paid = (paid + (v to (k + 1).coerceIn(0, most))).filterValues { it > 0 } }, cc)
                    }
                }
            }
            val over = app.simplewallet.core.Cash.total(paid) - need
            if (over > 0) { Gap(6.dp); EvenText(tr("%1\$s change goes to To spend.", Money.format(over, c = cc)), color = p.muted, fontSize = 12.sp) }
        }
        Gap(8.dp)
        EvenText(tr("Shows in your spending once, marked as from this goal. The goal moves to Done goals."), color = p.muted, fontSize = 12.sp)
        Gap(16.dp)
        FormFooter {
            BigButton(if (cents == null || cents <= 0) tr("Enter an amount") else tr("Spent %1\$s", fmt.main(cents)), cents != null && cents > 0) {
                val ps = paid.takeIf { payCash != null && src != null && app.simplewallet.core.Cash.total(it) >= need }
                vm.update(tr("%1\$s spent from %2\$s", fmt.main(cents!!), goalName(g))) { Goals.spendFor(it, g.id, cents, cat, vm.today, ps) }
                onClose()
            }
        }
    }
}

/** 99 % until it is really full, like the goal widgets. */
private fun fullPct(f: Float): Int = if (f >= 1f) 100 else Math.floor(f * 100.0).toInt().coerceIn(0, 99)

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
