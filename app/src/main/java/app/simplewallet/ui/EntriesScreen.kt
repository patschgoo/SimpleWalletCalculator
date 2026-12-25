package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simplewallet.WalletViewModel
import app.simplewallet.core.Ledger
import app.simplewallet.core.Tx
import app.simplewallet.core.TxKind
import java.time.LocalDate
import java.time.YearMonth

/**
 * What the entries page lists: spending in one category, everything in one account, or one day.
 * [from]..[to] limits the dates (a month for a category, one day for a day).
 */
data class EntryFilter(val title: String, val accountId: String? = null, val categoryId: String? = null, val from: LocalDate? = null, val to: LocalDate? = null, val txIds: Set<Long>? = null,
    /** A category's number in this budget month: its fees and taxes of trades are listed too, and the days are named. */
    val month: java.time.YearMonth? = null,
    /** All entries, or an account's: with the search and the filters on top (25 Dec picks 80 A, 83 A, 84 A). */
    val free: Boolean = false, val query: String = "", val tag: String? = null, val minCents: Long? = null, val maxCents: Long? = null) {
    val filtered: Boolean get() = accountId != null || categoryId != null || from != null || to != null || tag != null || minCents != null || maxCents != null || query.isNotBlank()
    fun matches(t: Tx): Boolean =
        (tag == null || t.tags.any { it.equals(tag, true) }) && (minCents == null || kotlin.math.abs(t.amountCents) >= minCents) && (maxCents == null || kotlin.math.abs(t.amountCents) <= maxCents) &&
        (txIds == null || t.id in txIds) &&
        (accountId == null || t.accountId == accountId || (t.kind == TxKind.MOVE && t.toAccountId == accountId)) &&
            // A category lists its spending and its refunds (money back into it), like the Budget number.
            (categoryId == null || ((t.kind == TxKind.OUT || t.kind == TxKind.IN) && (t.categoryId ?: if (t.kind == TxKind.OUT) "other" else null) == categoryId)) &&
            (from == null || !t.date.isBefore(from)) && (to == null || !t.date.isAfter(to))
}

/** The entries behind an account, a category or a calendar day; tap one to change it. */
@Composable
fun EntriesScreen(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val f = ui.entriesFilter ?: run { ui.page = null; return }
    val d = vm.data
    val l = vm.ledger
    val list = if (f.month != null && f.categoryId != null) l.costEntries(f.month, f.categoryId).filter { ui.showHidden || "t:${it.id}" !in d.hidden }
        else sortedTxs(l, ui.showHidden).filter { f.matches(it) && !it.date.isAfter(vm.today) &&
            (f.query.isBlank() || app.simplewallet.core.Find.matches(it, f.query, shownTexts(it, l))) }
    // Fees and taxes of a trade stand in as "Fee · 10 × Apple"; a tap opens the trade.
    val trades = d.txs.filter { it.trade != null }.associateBy { it.id }
    // A goal entry opens its goal sheet with "This entry … · Undo it" (decision 8 A).
    var year by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var goalEntry by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Tx?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)
    ) {
        item { PageHeader(f.title) { ui.page = null; ui.entriesFilter = null } }
        if (f.free) item(key = "filters") { EntryFilters(vm, ui, fmt, f) }
        val cat = f.month?.let { l.category(f.categoryId) }
        if (cat != null && f.month != null) item {
            // The month, or the last 12 next to each other (25 Dec pick 57 A).
            Column(Modifier.padding(top = 8.dp)) {
                Segmented(listOf(false to monthName(f.month), true to tr("12 months")), year, { year = it })
                if (year) { Gap(10.dp); CategoryYear(vm, fmt, cat, f.month) { m -> ui.entriesFilter = categoryEntries(l, cat, m) } }
                else if (l.recurringOut(f.month).any { it.categoryId == cat.id }) { Gap(10.dp); CategoryBills(vm, ui, fmt, cat.id, f.month) }
                Gap(4.dp)
            }
        }
        item {
            if (f.free) {
                if (list.isNotEmpty()) EvenText((if (list.size == 1) tr("1 entry") else tr("%1\$s entries", list.size)) + (if (f.filtered) togetherText(l, list, fmt) else ""),
                    color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp))
                return@item
            }
            val spent = list.sumOf { if (it.kind == TxKind.OUT || it.kind == TxKind.BILL) it.myCents else if (f.categoryId != null && it.kind == TxKind.IN) -it.amountCents else 0L }
            EvenText(
                (if (f.month != null && l.period.custom) shortDate(l.period.start(f.month)) + " – " + shortDate(l.period.end(f.month)) + " · " else "") +
                (if (list.size == 1) tr("1 entry") else tr("%1\$s entries", list.size)) + if (f.categoryId != null && spent > 0) " · " + fmt.small(spent) else "",
                color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp)
            )
        }
        if (list.isEmpty()) item { Card(Modifier.padding(top = if (f.free) 8.dp else 0.dp)) { EvenText(if (f.free && f.query.isNotBlank()) tr("Nothing matches “%1\$s”.", f.query.trim()) else if (f.free && f.filtered) tr("Nothing fits these filters.") else tr("No entries here yet."), color = p.muted, fontSize = 14.sp) } }
        itemsIndexed(list, key = { i, t -> if (t.id in trades) "c$i" else t.id }) { i, t0 ->
            val trade = if (f.month != null) trades[t0.id]?.trade else null
            val t = if (trade == null) t0 else t0.copy(title = (if (trade.move == "gift" && t0.categoryId != "fees") t0.title else (if (t0.categoryId == "taxpaid") tr("Tax") else tr("Fee")) + " · " +
                (if (trade.shares != 0.0) sharesText(kotlin.math.abs(trade.shares)) + " × " else "") + t0.title))
            val top = if (i == 0) 20.dp else 0.dp
            val bottom = if (i == list.lastIndex) 20.dp else 0.dp
            Box(Modifier.clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)).background(p.surface).padding(horizontal = 16.dp)) {
                Column {
                    val newDay = i == 0 || list[i - 1].date != t.date
                    if (newDay && (f.from == null || f.from != f.to)) DayHeader(dayLabel(t.date, vm.today), l, if (f.free && !f.filtered) l.dayEntries(t.date) else list.filter { it.date == t.date }, fmt, i == 0)
                    else if (i > 0) Divider()
                    TxRowCompact(t, l, fmt, vm.today, "t:${t.id}" in d.hidden, f.accountId == null && d.settings.recentAccount, selected = t.id in ui.selTx, selecting = ui.selTx.isNotEmpty(), onLongClick = { if (trade == null) selTap(vm, ui, t) }) { if (ui.selTx.isNotEmpty()) { if (trade == null) selTap(vm, ui, t) } else if (trade != null && app.simplewallet.core.Stocks.canEdit(trades.getValue(t.id))) ui.tradeEdit = t.id else if (t.kind != TxKind.GOAL) { ui.entry = Entry.Edit(t.id) } else { goalEntry = t } }
                }
            }
        }
        val hiddenTx = if (f.free) d.txs.count { "t:${it.id}" in d.hidden } else 0
        if (hiddenTx > 0) item { Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            TextButtonSmall(if (ui.showHidden) tr("Hide the %1\$s again", hiddenTx) else tr("%1\$s hidden · Show", hiddenTx), color = p.muted) { ui.showHidden = !ui.showHidden }
        } }
    }
    goalEntry?.let { t -> t.sourceId?.let { gid -> GoalSheet(vm, fmt, gid, entryId = t.id) { goalEntry = null } } }
}

/** Everything shown for an entry, to search in: its name as you see it, category, both accounts of a move, note and tags (pick 83 A). */
private fun shownTexts(t: Tx, l: Ledger): List<String> = listOfNotNull(txName(t, l), t.title, l.category(t.categoryId ?: if (t.kind == TxKind.OUT) "other" else null)?.name,
    l.account(t.accountId)?.name, l.account(t.toAccountId)?.name, t.memo) + t.tags + t.shares.map { it.name }

/** " · 412,60 € together", or what was spent and what came in. Only moves: what was moved. */
private fun togetherText(l: Ledger, list: List<Tx>, fmt: Fmt): String {
    if (list.all { it.kind == TxKind.MOVE }) return " · " + tr("%1\$s together", fmt.small(list.sumOf { it.amountCents }))
    val out = list.sumOf { if (it.kind == TxKind.OUT || it.kind == TxKind.BILL) it.myCents else if (l.isRefund(it)) -it.amountCents else 0L }
    val new = list.sumOf { if (it.kind == TxKind.IN && !l.isRefund(it)) it.amountCents else 0L }
    return when {
        out != 0L && new != 0L -> " · " + tr("Spent %1\$s", fmt.small(out)) + " · " + tr("received %1\$s", fmt.small(new))
        out != 0L || new != 0L -> " · " + tr("%1\$s together", fmt.small(if (out != 0L) out else new))
        else -> ""
    }
}

/** "Dec", "Oct – Dec" for whole months, else the days. */
private fun spanText(l: Ledger, from: LocalDate?, to: LocalDate?, today: LocalDate): String {
    fun name(m: YearMonth, short: Boolean) = (if (short) m.month.getDisplayName(java.time.format.TextStyle.SHORT, appLocale()).removeSuffix(".") else monthName(m)) + if (m.year != today.year) " ${m.year}" else ""
    val a = from?.let { l.period.monthOf(it) }?.takeIf { l.period.start(it) == from }
    val b = to?.let { l.period.monthOf(it) }?.takeIf { l.period.end(it) == to }
    return when {
        a != null && b != null -> if (a == b) name(a, false) else name(a, true) + " – " + name(b, true)
        from != null && to != null -> if (from == to) shortDate(from) else shortDate(from) + " – " + shortDate(to)
        from != null -> tr("since %1\$s", if (a != null) name(a, true) else shortDate(from))
        to != null -> tr("until %1\$s", if (b != null) name(b, true) else shortDate(to))
        else -> ""
    }
}

/** The search field and the filters: time, account, category, amount and tag work together. A picked one shows ✕ and a tap clears it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryFilters(vm: WalletViewModel, ui: Ui, fmt: Fmt, f: EntryFilter) {
    val d = vm.data
    val l = vm.ledger
    var pick by remember { mutableStateOf<String?>(null) }
    fun set(n: EntryFilter) { ui.entriesFilter = n }
    val tags = app.simplewallet.core.Tags.all(d)
    Column(Modifier.padding(top = 10.dp)) {
        InputField(f.query, { set(f.copy(query = it)) }, tr("Search a name or an amount"), icon = "search")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable fun one(id: String, name: String, value: String?, clear: () -> Unit) =
                Pill(if (value != null) "$value ✕" else "$name ▾", value != null) { if (value != null) clear() else pick = id }
            one("time", tr("Time"), if (f.from != null || f.to != null) spanText(l, f.from, f.to, vm.today) else null) { set(f.copy(from = null, to = null)) }
            one("acct", tr("Account"), f.accountId?.let { l.account(it)?.name }) { set(f.copy(accountId = null)) }
            one("cat", tr("Category"), f.categoryId?.let { l.category(it)?.name }) { set(f.copy(categoryId = null)) }
            one("amt", tr("Amount"), when {
                f.minCents != null && f.maxCents != null -> fmt.plain(f.minCents) + " – " + fmt.plain(f.maxCents)
                f.minCents != null -> tr("at least %1\$s", fmt.plain(f.minCents)); f.maxCents != null -> tr("up to %1\$s", fmt.plain(f.maxCents)); else -> null
            }) { set(f.copy(minCents = null, maxCents = null)) }
            if (tags.isNotEmpty() || f.tag != null) one("tag", tr("Tag"), f.tag) { set(f.copy(tag = null)) }
        }
    }
    when (pick) {
        "time" -> TimePanel(vm, f, { a, b -> set(f.copy(from = a, to = b)) }) { pick = null }
        "acct" -> {
            val list = d.accounts.filter { a -> !a.archived || d.txs.any { it.accountId == a.id || it.toAccountId == a.id } }
            BottomChoices(tr("Account"), list.map { it.name to false }, { set(f.copy(accountId = list[it].id)); pick = null }) { pick = null }
        }
        "cat" -> {
            // Only categories your entries use, most used first.
            val list = d.txs.mapNotNull { it.categoryId ?: if (it.kind == TxKind.OUT) "other" else null }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { l.category(it.key) }
            BottomPanel(tr("Category"), { pick = null }) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { list.forEach { c -> Pill(c.name, false, catIcon(c), P.cat(c.color)) { set(f.copy(categoryId = c.id)); pick = null } } }
            }
        }
        "tag" -> BottomPanel(tr("Tag"), { pick = null }) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { tags.forEach { t -> Pill(t, false, "tag") { set(f.copy(tag = t)); pick = null } } }
        }
        "amt" -> AmountPanel({ a, b -> set(f.copy(minCents = a, maxCents = b)); pick = null }) { pick = null }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimePanel(vm: WalletViewModel, f: EntryFilter, onPick: (LocalDate?, LocalDate?) -> Unit, onClose: () -> Unit) {
    val p = P
    val l = vm.ledger
    val now = l.curMonth
    val months = l.monthsWithData(now).reversed()
    var day by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableStateOf(f.from) }
    var to by remember { mutableStateOf(f.to) }
    fun span(a: YearMonth, b: YearMonth) { onPick(l.period.start(a), l.period.end(b)); onClose() }
    BottomPanel(tr("Time"), onClose) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(tr("Last 3 months"), false) { span(now.minusMonths(2), now) }
            Pill(tr("This year"), false) { span(YearMonth.of(now.year, 1), now) }
            if (months.any { it.year == now.year - 1 }) Pill("${now.year - 1}", false) { span(YearMonth.of(now.year - 1, 1), YearMonth.of(now.year - 1, 12)) }
        }
        EvenText(tr("One month"), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            months.take(36).forEach { m -> Pill(monthName(m) + if (m.year != now.year) " ${m.year}" else "", false) { span(m, m) } }
        }
        EvenText(tr("From a day to a day"), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(from?.let { dateText(it, vm.today) } ?: tr("First day"), Modifier.weight(1f)) { day = "from" }
            SoftButton(to?.let { dateText(it, vm.today) } ?: tr("Last day"), Modifier.weight(1f)) { day = "to" }
        }
        BigButton(tr("Show"), from != null || to != null) { onPick(from, to); onClose() }
    }
    if (day == "from") DatePickDialog(from ?: vm.today, { x -> from = x; if (to?.isBefore(x) == true) to = null }) { day = null }
    if (day == "to") DatePickDialog(to ?: vm.today, { x -> to = x; if (from?.isAfter(x) == true) from = null }) { day = null }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountPanel(onPick: (Long?, Long?) -> Unit, onClose: () -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val min = app.simplewallet.core.Money.parse(a)
    val max = app.simplewallet.core.Money.parse(b)
    BottomPanel(tr("Amount"), onClose) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(2000L, 5000L, 10000L, 50000L).forEach { c -> Pill(tr("at least %1\$s", app.simplewallet.core.Money.format(c)), false) { onPick(c, null) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InputField(a, { a = it }, tr("At least"), Modifier.weight(1f), numeric = true)
            InputField(b, { b = it }, tr("Up to"), Modifier.weight(1f), numeric = true)
        }
        BigButton(tr("Show"), (min != null || max != null) && (min == null || max == null || min <= max)) { onPick(min, max) }
    }
}
