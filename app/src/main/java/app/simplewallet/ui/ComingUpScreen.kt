package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Coming
import app.simplewallet.core.TxKind
import app.simplewallet.core.Upcoming
import app.simplewallet.core.UpcomingGroup
import app.simplewallet.core.UpcomingKind
import app.simplewallet.core.upcoming
import java.time.LocalDate
import java.time.YearMonth

/** How far ahead recurring payments are repeated in the list (each one's next day always shows). */
private const val AHEAD_MONTHS = 2L

/** Its own page: everything ahead in date order, opened from Home's "See all". */
@Composable
fun ComingUpScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(tr("Coming up"), trailing = { ComingUpAdd(vm, ui) }) { ui.page = null }
        ComingUpBody(vm, ui, fmt, vm.data.settings.showOwed)
    }
}

/** "+ Add": asks which kind, then opens that kind's own form. */
@Composable
fun ComingUpAdd(vm: WalletViewModel, ui: Ui) {
    val p = P
    var open by remember { mutableStateOf(false) }
    Box {
        Pill(tr("+ Add"), true) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(p.surface2)) {
            val acct = vm.data.settings.defaultAccountId
            val choices = listOf<Triple<String, String, () -> Unit>>(
                Triple(tr("Planned payment"), tr("I'll pay"), { ui.itemForm = ItemForm.new(acct) }),
                Triple(tr("Expected money"), tr("I'll get"), { ui.itemForm = ItemForm.new(acct).copy(owed = true) }),
                Triple(tr("Recurring"), tr("every month…"), { ui.recurringForm = RecurringForm.new(acct, vm.today) }),
                Triple(tr("Owed to you"), tr("I lent"), { ui.entry = Entry.New(TxKind.LEND) })
            )
            choices.forEach { (label, hint, go) ->
                DropdownMenuItem(
                    text = { Text(label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
                    trailingIcon = { Text(hint, color = p.muted, fontSize = 13.sp, maxLines = 1) },
                    onClick = { open = false; go() }
                )
            }
        }
    }
}

/**
 * The Coming up list: the next 30 days in one line, then everything ahead grouped by This week, Later this month,
 * month and No date. Used on its own page and in the Money tab. [owed]: list money owed to you too.
 */
@Composable
fun ComingUpBody(vm: WalletViewModel, ui: Ui, fmt: Fmt, owed: Boolean) {
    val p = P
    val today = vm.today
    val items = vm.ledger.upcoming(today.plusMonths(AHEAD_MONTHS), owed, ui.showHidden)
    if (items.isEmpty()) {
        Card { EvenText(tr("Nothing coming up. Use + Add for a planned payment, money you expect or a recurring payment."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp) }
        return
    }
    val (outSum, inSum) = Coming.totals(items, today)
    Card(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Next 30 days"), color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("−" + fmt.small(outSum), style = num(14.sp, FontWeight.SemiBold, p.moneyOut), maxLines = 1, softWrap = false)
            Text(" · ", color = p.muted, fontSize = 14.sp)
            Text("+" + fmt.small(inSum), style = num(14.sp, FontWeight.SemiBold, p.moneyIn), maxLines = 1, softWrap = false)
        }
    }
    Card(padding = 0.dp) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)) {
            Coming.grouped(items, today).forEach { (g, rows) ->
                Text(groupName(g, today), color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                rows.forEachIndexed { i, u ->
                    if (i > 0) Divider()
                    UpcomingRow(u, vm, ui, fmt)
                }
            }
        }
    }
}

private fun groupName(g: UpcomingGroup, today: LocalDate): String = when (g) {
    UpcomingGroup.Overdue -> tr("Overdue")
    UpcomingGroup.ThisWeek -> tr("This week")
    UpcomingGroup.LaterThisMonth -> tr("Later this month")
    UpcomingGroup.NoDate -> tr("No date")
    is UpcomingGroup.Month -> {
        val name = g.month.month.getDisplayName(java.time.format.TextStyle.FULL, appLocale()).replaceFirstChar { it.uppercase() }
        // The year only when the same month name could mean this year's.
        if (g.month.isAfter(YearMonth.from(today).plusMonths(10))) "$name ${g.month.year}" else name
    }
}

private fun kindLabel(k: UpcomingKind): String = when (k) {
    UpcomingKind.PLANNED -> tr("Planned")
    UpcomingKind.RECURRING -> tr("Recurring")
    UpcomingKind.EXPECTED -> tr("Expected")
    UpcomingKind.OWED -> tr("Owed to you")
    UpcomingKind.ENTRY -> tr("Entry")
}

/** One thing ahead: icon, name, day and a small kind label, amount. Tapping opens its own sheet. */
@Composable
private fun UpcomingRow(u: Upcoming, vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val today = vm.today
    val rec = if (u.kind == UpcomingKind.RECURRING) d.recurring.firstOrNull { it.id == u.id } else null
    fun openIt() {
        when (u.kind) {
            UpcomingKind.ENTRY -> u.id.toLongOrNull()?.let { ui.entry = Entry.Edit(it) }
            UpcomingKind.RECURRING -> ui.recurringOpen = u.id
            UpcomingKind.PLANNED -> d.planned.firstOrNull { it.id == u.id }?.let { ui.itemForm = ItemForm.edit(it) }
            UpcomingKind.EXPECTED, UpcomingKind.OWED -> d.owed.firstOrNull { it.id == u.id }?.let { ui.itemForm = ItemForm.edit(it) }
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).tap { openIt() }.padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val cat = l.category(u.categoryId)
        when {
            rec != null -> {
                val c = p.tone(Color(rec.color))
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c).border(1.dp, p.line, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Text(rec.name.take(1).uppercase(), color = inkOn(c), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            u.kind == UpcomingKind.ENTRY && cat != null -> p.cat(cat.color).let { col -> Chip(cat.icon, col.copy(alpha = if (p.dark) 0.18f else 0.12f), col, 36.dp, 18.dp) }
            u.kind == UpcomingKind.ENTRY -> Chip("calendar", p.surface2, p.muted, 36.dp, 18.dp)
            u.kind == UpcomingKind.PLANNED -> Chip("gift", p.surface2, p.muted, 36.dp, 18.dp)
            else -> Chip(if (u.kind == UpcomingKind.OWED) "user" else "receipt", p.posSoft, p.pos, 36.dp, 18.dp, 18.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(u.name.ifBlank { tr("Entry") }, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                u.date?.let { day ->
                    val wd = day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, appLocale()).removeSuffix(".")
                    Text("$wd " + dateText(day, today), color = p.muted, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                KindTag(u.kind)
            }
        }
        val amount = rec?.let { recAmount(it, fmt) } ?: fmt.small(u.cents)
        // Moves and savings that are only dated later are neither in nor out.
        val sign = if (!u.counts) "" else if (u.income) "+" else "−"
        val tone = if (!u.counts) p.muted else if (u.income) p.moneyIn else p.moneyOut
        Text(sign + amount, style = num(15.sp, FontWeight.SemiBold, tone), maxLines = 1, softWrap = false)
    }
}

/** The small coloured label saying what kind of thing it is. */
@Composable
private fun KindTag(k: UpcomingKind) {
    val p = P
    val (bg, fg) = when (k) {
        UpcomingKind.RECURRING -> p.cat(0xFFDB2777).let { it.copy(alpha = if (p.dark) 0.18f else 0.12f) to it }
        UpcomingKind.EXPECTED -> p.posSoft to p.pos
        UpcomingKind.OWED -> p.accSoft to p.acc
        UpcomingKind.PLANNED, UpcomingKind.ENTRY -> p.surface2 to p.muted
    }
    Box(Modifier.clip(CircleShape).background(bg).padding(horizontal = 7.dp, vertical = 1.dp)) {
        Text(kindLabel(k), color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}
