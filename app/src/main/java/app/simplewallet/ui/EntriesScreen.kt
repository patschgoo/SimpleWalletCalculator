package app.simplewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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

/**
 * What the entries page lists: spending in one category, everything in one account, or one day.
 * [from]..[to] limits the dates (a month for a category, one day for a day).
 */
data class EntryFilter(val title: String, val accountId: String? = null, val categoryId: String? = null, val from: LocalDate? = null, val to: LocalDate? = null, val txIds: Set<Long>? = null,
    /** A category's number in this budget month: its fees and taxes of trades are listed too, and the days are named. */
    val month: java.time.YearMonth? = null) {
    fun matches(t: Tx): Boolean =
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
        else sortedTxs(l, ui.showHidden).filter { f.matches(it) && !it.date.isAfter(vm.today) }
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
            val spent = list.sumOf { if (it.kind == TxKind.OUT || it.kind == TxKind.BILL) it.myCents else if (f.categoryId != null && it.kind == TxKind.IN) -it.amountCents else 0L }
            EvenText(
                (if (f.month != null && l.period.custom) shortDate(l.period.start(f.month)) + " – " + shortDate(l.period.end(f.month)) + " · " else "") +
                (if (list.size == 1) tr("1 entry") else tr("%1\$s entries", list.size)) + if (f.categoryId != null && spent > 0) " · " + fmt.small(spent) else "",
                color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp)
            )
        }
        if (list.isEmpty()) item { Card { EvenText(tr("No entries here yet."), color = p.muted, fontSize = 14.sp) } }
        itemsIndexed(list, key = { i, t -> if (t.id in trades) "c$i" else t.id }) { i, t0 ->
            val trade = if (f.month != null) trades[t0.id]?.trade else null
            val t = if (trade == null) t0 else t0.copy(title = (if (trade.move == "gift" && t0.categoryId != "fees") t0.title else (if (t0.categoryId == "taxpaid") tr("Tax") else tr("Fee")) + " · " +
                (if (trade.shares != 0.0) sharesText(kotlin.math.abs(trade.shares)) + " × " else "") + t0.title))
            val top = if (i == 0) 20.dp else 0.dp
            val bottom = if (i == list.lastIndex) 20.dp else 0.dp
            Box(Modifier.clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)).background(p.surface).padding(horizontal = 16.dp)) {
                Column {
                    val newDay = i == 0 || list[i - 1].date != t.date
                    if (newDay && f.from != f.to) DayHeader(dayLabel(t.date, vm.today), l, list.filter { it.date == t.date }, fmt, i == 0)
                    else if (i > 0) Divider()
                    TxRowCompact(t, l, fmt, vm.today, "t:${t.id}" in d.hidden, f.accountId == null && d.settings.recentAccount, selected = t.id in ui.selTx, selecting = ui.selTx.isNotEmpty(), onLongClick = { if (trade == null) selTap(vm, ui, t) }) { if (ui.selTx.isNotEmpty()) { if (trade == null) selTap(vm, ui, t) } else if (trade != null && app.simplewallet.core.Stocks.canEdit(trades.getValue(t.id))) ui.tradeEdit = t.id else if (t.kind != TxKind.GOAL) { ui.entry = Entry.Edit(t.id) } else { goalEntry = t } }
                }
            }
        }
    }
    goalEntry?.let { t -> t.sourceId?.let { gid -> GoalSheet(vm, fmt, gid, entryId = t.id) { goalEntry = null } } }
}
