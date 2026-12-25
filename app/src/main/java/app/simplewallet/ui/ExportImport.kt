package app.simplewallet.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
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
import app.simplewallet.core.AccountKind
import app.simplewallet.core.BankCsv
import app.simplewallet.core.Bulk
import app.simplewallet.core.Cats
import app.simplewallet.core.Export
import app.simplewallet.core.Lang
import app.simplewallet.core.Money
import java.time.LocalDate
import java.time.YearMonth

// ---------------------------------------------------------------- edit many at once (pick 16A)

/** A tick box for a list line (bank import). */
@Composable
internal fun TickBox(on: Boolean) {
    val p = P
    Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (on) p.acc else p.surface2).then(if (on) Modifier else Modifier.border(1.5.dp, p.muted, RoundedCornerShape(6.dp))), contentAlignment = Alignment.Center) {
        if (on) LineIcon("check", p.accInk, 15.dp)
    }
}

/** What a bank line really is: "Your Rent · marks it as paid", "Move to Savings", "Same as your split 60 € + 40 €". */
fun matchText(m: app.simplewallet.core.BankMatch.Match, income: Boolean, fmt: Fmt, cur: String?): String = when (m.how) {
    app.simplewallet.core.BankMatch.How.RECURRING -> if (income) tr("Your %1\$s · marks it as arrived", m.name) else tr("Your %1\$s · marks it as paid", m.name)
    app.simplewallet.core.BankMatch.How.PLANNED -> tr("Your %1\$s · marks it as paid", m.name)
    app.simplewallet.core.BankMatch.How.MOVE -> tr("Move between your accounts · %1\$s", m.name)
    app.simplewallet.core.BankMatch.How.SPLIT -> tr("Same as your entries %1\$s · skipped", m.parts.joinToString(" + ") { fmt.inCur(it, cur) })
}

/** Ticks or unticks an entry for editing many; a partner's locked correction can't be ticked (audit 4 pick 4A). */
fun selTap(vm: WalletViewModel, ui: Ui, t: app.simplewallet.core.Tx) {
    if (t.id !in ui.selTx && Bulk.locked(t)) { vm.showToast(tr("Entries from %1\$s's phone that you can't change here can't be picked", partnerName(vm))); return }
    ui.toggleSel(t.id)
}

/** Replaces the bottom bar while entries are selected: the count and sum, then Category, Account, Delete. */
@Composable
fun SelectBar(vm: WalletViewModel, ui: Ui, fmt: Fmt) {
    val p = P
    val d = vm.data
    // Entries that went away (deleted, undone) drop out of the selection.
    val ids = ui.selTx.filter { id -> d.txs.any { it.id == id } }.toSet()
    if (ids.isEmpty()) { androidx.compose.runtime.LaunchedEffect(Unit) { ui.selTx = emptySet() }; return }
    var catPick by remember { mutableStateOf(false) }
    var acctPick by remember { mutableStateOf(false) }
    val (out, inn) = Bulk.sums(d, ids)
    Column(Modifier.fillMaxWidth().background(p.bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).height(64.dp).padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButtonBox("close", tr("Clear selection"), bg = p.surface2, size = 40.dp) { ui.selTx = emptySet() }
            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                Text(tr("%1\$s selected", ids.size), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(listOfNotNull(if (out > 0) "−" + fmt.small(out) else null, if (inn > 0) "+" + fmt.small(inn) else null).joinToString(" · ").ifEmpty { " " },
                    color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SelAction("grid", tr("Category")) { catPick = true }
            SelAction("bank", tr("Account")) { acctPick = true }
            SelAction("trash", tr("Delete")) {
                val locked = ids.count { id -> d.txs.any { it.id == id && Bulk.locked(it) } }
                if (locked == ids.size) { vm.showToast(tr("These can't be changed here")); return@SelAction }
                val title = if (locked > 0) trN(ids.size - locked, "Delete %1\$s entries?", ids.size - locked) + " " + tr("%1\$s from %2\$s can't be changed here", locked, partnerName(vm)) else trN(ids.size, "Delete %1\$s entries?", ids.size)
                vm.ask(title, tr("Balances change back as if they were never added. You can bring them back for 30 days."), tr("Delete")) {
                    val n = Bulk.delete(vm.data, ids).second
                    vm.delete(trN(n, "%1\$s entries deleted", n)) { Bulk.delete(it, ids).first }
                    ui.selTx = emptySet()
                }
            }
        }
    }
    if (catPick) CategoryPicker(Cats.spent(d), "", off = Cats.spentOff(d), onPick = { id ->
        catPick = false
        val n = Bulk.setCategory(vm.data, ids, id).second
        val skipped = ids.size - n
        vm.update(trN(n, "Category changed on %1\$s entries", n) + if (skipped > 0) " · " + tr("%1\$s left as they were", skipped) else "") { Bulk.setCategory(it, ids, id).first }
        ui.selTx = emptySet()
    }, onClose = { catPick = false })
    if (acctPick) BottomPanel(tr("Move to account"), onClose = { acctPick = false }) {
        val l = vm.ledger
        val list = d.accounts.filter { !it.archived && it.kind != AccountKind.DEPOT }
        var rateFor by remember { mutableStateOf<String?>(null) }
        list.forEach { a ->
            NavRow(a.name) {
                val code = l.curOf(a)
                if (code != null && !l.hasRate(code)) { rateFor = code; return@NavRow }
                acctPick = false
                val n = Bulk.setAccount(vm.data, ids, a.id).second
                val skipped = ids.size - n
                vm.update(trN(n, "%1\$s entries moved to %2\$s", n, a.name) + if (skipped > 0) " · " + tr("%1\$s left as they were", skipped) else "") { Bulk.setAccount(it, ids, a.id).first }
                ui.selTx = emptySet()
            }
        }
        EvenText(tr("Moves, set-asides, goals and trades stay where they are."), color = p.muted, fontSize = 12.sp)
        rateFor?.let { code -> RateDialog(vm, code) { rateFor = null } }
    }
}

@Composable
private fun SelAction(icon: String, label: String, onClick: () -> Unit) {
    val p = P
    Column(Modifier.clip(RoundedCornerShape(12.dp)).tap(onClick).padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LineIcon(icon, p.text, 20.dp)
        Text(label, color = p.muted, fontSize = 11.sp, maxLines = 1)
    }
}

// ---------------------------------------------------------------- export (pick 3A)

private fun names(d: app.simplewallet.core.WalletData) = Export.Names({ tr(it) }, { it.name }, d.settings.language == Lang.DE, ::sysTitle)

/** Backup & about › Export entries: which months, Excel / CSV / PDF report, hidden entries or not. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun ExportSheet(vm: WalletViewModel, fmt: Fmt, onClose: () -> Unit) {
    val p = P
    val ctx = LocalContext.current
    val d = vm.data
    val now = YearMonth.from(vm.today)
    // 0 this month, 1 last month, 2 this year, 3 everything, 4 a picked month
    var range by remember { mutableStateOf(2) }
    var picked by remember { mutableStateOf(now) }
    var monthList by remember { mutableStateOf(false) }
    var format by remember { mutableStateOf(0) }
    var hidden by remember { mutableStateOf(false) }
    val (from, to) = when (range) {
        0 -> now to now
        1 -> now.minusMonths(1) to now.minusMonths(1)
        2 -> YearMonth.of(now.year, 1) to YearMonth.of(now.year, 12)
        4 -> picked to picked
        else -> null to null
    }
    val rows = remember(d, range, picked, hidden) { Export.rows(d, from, to, hidden, names(d)) }
    val ext = listOf("xlsx", "csv", "pdf")[format]
    val mime = listOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "application/pdf")[format]
    val label = when (range) { 3 -> tr("all"); 2 -> now.year.toString(); else -> (from ?: now).toString() }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        if (uri != null) {
            val ok = runCatching {
                val bytes = when (format) {
                    0 -> Export.xlsx(rows, d.settings.currency, names(d))
                    1 -> Export.csv(rows, d.settings.currency, names(d))
                    else -> PdfReport.make(rows, Export.totals(rows, names(d)), periodText(from, to), fmt)
                }
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("no stream")
            }.isSuccess
            vm.showToast(if (ok) trN(rows.size, "Exported %1\$s entries", rows.size) else tr("Couldn't save the file"))
            if (ok) onClose()
        }
    }
    BottomPanel(tr("Export entries"), onClose = onClose) {
        EvenText(tr("A file you can open in Excel or print"), color = p.muted, fontSize = 13.sp)
        EvenText(tr("Which months"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(monthName(now), range == 0) { range = 0 }
            Pill(monthName(now.minusMonths(1)), range == 1) { range = 1 }
            Pill(now.year.toString(), range == 2) { range = 2 }
            Pill(tr("Everything"), range == 3) { range = 3 }
            Pill(if (range == 4) monthName(picked) else tr("Pick…"), range == 4) { monthList = true }
        }
        // Export keeps calendar months even with a payday month start, and says so (audit 4 pick 12B).
        if (vm.ledger.period.custom) EvenText(tr("Calendar months (1st to last day), not your budget months"), color = p.muted, fontSize = 12.sp)
        EvenText(tr("Format"), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Segmented(listOf(0 to "Excel", 1 to "CSV", 2 to tr("PDF report")), format, { format = it }, onSheet = true)
        EvenText(
            when (format) {
                2 -> tr("%1\$s entries · totals per month and category first, then every entry.", rows.size)
                1 -> tr("%1\$s entries · one row each: date, what for, category, account, amount, currency.", rows.size)
                else -> tr("%1\$s entries · one row each: date, what for, category, account, amount, currency. A second sheet has totals per month and category.", rows.size)
            },
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(12.dp)
        )
        Row { Pill(tr("Include hidden entries"), hidden) { hidden = !hidden } }
        SaveButton(trN(rows.size, "Export %1\$s entries", rows.size), rows.isNotEmpty()) {
            vm.lock.openingOwnScreen()
            saver.launch("simplewallet-$label.$ext")
        }
    }
    if (monthList) BottomPanel(tr("Pick a month"), onClose = { monthList = false }) {
        val months = d.txs.map { YearMonth.from(it.date) }.distinct().sortedDescending()
        if (months.isEmpty()) EvenText(tr("No entries here yet."), color = p.muted, fontSize = 14.sp)
        months.forEach { m -> NavRow(monthName(m) + " " + m.year) { picked = m; range = 4; monthList = false } }
    }
}

private fun periodText(from: YearMonth?, to: YearMonth?): String = when {
    from == null || to == null -> tr("All entries")
    from == to -> monthName(from) + " " + from.year
    from.year == to.year && from.monthValue == 1 && to.monthValue == 12 -> from.year.toString()
    else -> monthName(from) + " " + from.year + " – " + monthName(to) + " " + to.year
}

/** A plain A4 report: totals, money out by category, then every entry. Drawn offline with Android's PdfDocument. */
object PdfReport {
    private const val W = 595
    private const val H = 842
    private const val M = 40f

    fun make(rows: List<Export.Row>, totals: List<Export.Total>, period: String, fmt: Fmt): ByteArray {
        val doc = PdfDocument()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = 0xFF111111.toInt() }
        val muted = Paint(text).apply { color = 0xFF666666.toInt() }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
        val big = Paint(bold).apply { textSize = 18f }
        val right = Paint(text).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT }
        val line = Paint().apply { color = 0xFFDDDDDD.toInt(); strokeWidth = 0.7f }
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M
            page!!.canvas.drawText("SimpleWallet · $period", M, H - 20f, muted)
            page!!.canvas.drawText("$pageNo", W - M, H - 20f, Paint(muted).apply { textAlign = Paint.Align.RIGHT })
        }
        fun need(h: Float) { if (page == null || y + h > H - 40f) newPage() }
        fun cut(s: String, p: Paint, w: Float): String { if (p.measureText(s) <= w) return s; var t = s; while (t.isNotEmpty() && p.measureText("$t…") > w) t = t.dropLast(1); return "$t…" }
        fun money(c: Long) = (if (c < 0) "−" else "") + Money.format(Math.abs(c))

        newPage()
        val c = page!!.canvas
        c.drawText(tr("Money report"), M, y + 18f, big); y += 28f
        c.drawText(period + " · " + tr("%1\$s entries", rows.size) + " · " + tr("made %1\$s", shortDate(LocalDate.now(), true)), M, y + 10f, muted); y += 26f
        val outSum = totals.sumOf { it.out }; val inSum = totals.sumOf { it.inn }
        c.drawText(tr("Money out"), M, y + 10f, text); c.drawText(money(-outSum), W - M, y + 10f, rightBold); y += 16f
        c.drawText(tr("Money in"), M, y + 10f, text); c.drawText(money(inSum), W - M, y + 10f, rightBold); y += 16f
        c.drawLine(M, y + 4f, W - M, y + 4f, line); y += 10f
        c.drawText(tr("Left over"), M, y + 10f, bold); c.drawText(money(inSum - outSum), W - M, y + 10f, rightBold); y += 28f

        // Money out per category over the whole period.
        val byCat = totals.groupBy { it.category }.map { (k, v) -> k to v.sumOf { it.out } }.filter { it.second > 0 }.sortedByDescending { it.second }
        if (byCat.isNotEmpty()) {
            need(30f); page!!.canvas.drawText(tr("Money out by category"), M, y + 12f, Paint(bold).apply { textSize = 13f }); y += 22f
            for ((cat, sum) in byCat) {
                need(16f)
                val cv = page!!.canvas
                cv.drawText(cut(cat, text, 200f), M, y + 10f, text)
                val share = if (outSum > 0) sum.toFloat() / outSum else 0f
                cv.drawRect(M + 210f, y + 3f, M + 210f + 200f * share, y + 11f, Paint().apply { color = 0xFF3447D4.toInt() })
                cv.drawText(money(sum), W - M, y + 10f, right)
                y += 15f
            }
            y += 14f
        }
        // Per month when the report covers more than one.
        val months = totals.groupBy { it.month }
        if (months.size > 1) {
            need(30f); page!!.canvas.drawText(tr("Per month"), M, y + 12f, Paint(bold).apply { textSize = 13f }); y += 22f
            for ((m, ts) in months) {
                need(16f)
                val cv = page!!.canvas
                cv.drawText(monthName(m) + " " + m.year, M, y + 10f, text)
                cv.drawText("+" + Money.format(ts.sumOf { it.inn }), W - M - 110f, y + 10f, right)
                cv.drawText(money(-ts.sumOf { it.out }), W - M, y + 10f, right)
                y += 15f
            }
            y += 14f
        }
        // Every entry.
        need(40f); page!!.canvas.drawText(tr("Entries"), M, y + 12f, Paint(bold).apply { textSize = 13f }); y += 22f
        for (r in rows) {
            need(15f)
            val cv = page!!.canvas
            cv.drawText(shortDate(r.date, true), M, y + 10f, muted)
            cv.drawText(cut(r.title, text, 170f), M + 70f, y + 10f, text)
            cv.drawText(cut(r.category.ifBlank { r.type }, muted, 110f), M + 250f, y + 10f, muted)
            cv.drawText(cut(r.account, muted, 80f), M + 365f, y + 10f, muted)
            cv.drawText(money(r.cents), W - M, y + 10f, right)
            y += 14f
        }
        page?.let { doc.finishPage(it) }
        val out = java.io.ByteArrayOutputStream()
        doc.writeTo(out); doc.close()
        return out.toByteArray()
    }
}

// ---------------------------------------------------------------- bank CSV import (pick 4A)

/** Reads a picked file as text: UTF-8, or Windows-1252 when it isn't (older Sparkasse and Volksbank files). */
fun readCsv(ctx: Context, uri: Uri): String? = runCatching {
    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    if (bytes.size > 5_000_000) return null
    val utf = String(bytes, Charsets.UTF_8)
    if ('�' in utf) String(bytes, charset("windows-1252")) else utf
}.getOrNull()

/** Import from your bank: preview of what's new, what's skipped, which account, then Add N entries. */
@Composable
fun ImportSheet(vm: WalletViewModel, fmt: Fmt, text: String, onClose: () -> Unit) {
    val p = P
    val d = vm.data
    val l = vm.ledger
    val ctx = LocalContext.current
    val first = remember(text) { BankCsv.parse(text) }
    // A file with unknown columns: the user says which is what, remembered for this bank's next file (15 Dec pick 9A).
    val saved = remember(first) { first.key?.let { CsvColumns.load(ctx, it) } }
    var cols by remember(first) { mutableStateOf(saved ?: first.guess) }
    var useCols by remember(first) { mutableStateOf(saved != null) }
    val parsed = remember(text, useCols, cols) { cols?.takeIf { useCols }?.let { BankCsv.parse(text, it) } ?: first }
    val accounts = d.accounts.filter { !it.archived && it.kind != AccountKind.DEPOT }
    var acct by remember { mutableStateOf(accounts.firstOrNull { it.id == d.settings.defaultAccountId }?.id ?: accounts.firstOrNull()?.id) }
    BottomPanel(tr("Import from your bank"), onClose = onClose) {
        val c = cols
        if (!useCols && first.lines.isEmpty() && c != null && acct != null) {
            ColumnPicker(first.headers, c, { cols = it }) {
                useCols = true
                first.key?.let { k -> CsvColumns.save(ctx, k, c) }
            }
            return@BottomPanel
        }
        if (parsed.error != null || acct == null) {
            if (useCols) EvenText(tr("No payments found with these columns."), color = p.warn, fontSize = 14.sp)
            if (useCols) SoftButton(tr("Change columns"), Modifier.fillMaxWidth()) { useCols = false }
            if (!useCols) EvenText(tr("This file doesn't look like a bank export. Download the account statement as CSV in your banking app or website and pick that file."), color = p.muted, fontSize = 14.sp, lineHeight = 19.sp)
            SoftButton(tr("Close"), Modifier.fillMaxWidth()) { onClose() }
            return@BottomPanel
        }
        // Lines corrected by hand (25 Dec pick 63 A); the names are remembered too, for the other lines and next time.
        var edits by remember(parsed, acct) { mutableStateOf<Map<Int, app.simplewallet.core.BankRule>>(emptyMap()) }
        var editing by remember(parsed, acct) { mutableStateOf<Int?>(null) }
        val items = remember(d, acct, edits) { BankCsv.plan(d, parsed.lines, acct!!).mapIndexed { i, x -> edits[i]?.let { r -> app.simplewallet.core.BankRules.edit(d, x, r, acct!!) } ?: x } }
        // Every line with a tick (audit 4 pick 10A): new ones ticked, the ones already in the app not.
        var ticked by remember(parsed, acct, d.settings.rates) { mutableStateOf(items.indices.filter { items[it].skip == BankCsv.Skip.NONE }.toSet()) }
        val add = ticked.size
        val own = l.curOf(l.account(acct!!))
        val noRate = items.filter { it.skip == BankCsv.Skip.NO_RATE }.mapNotNull { it.line.cur ?: own }.distinct()
        val dup = items.count { it.skip == BankCsv.Skip.DUPLICATE || it.skip == BankCsv.Skip.MOVE || it.skip == BankCsv.Skip.SPLIT }
        val rec = items.count { it.skip == BankCsv.Skip.RECURRING }
        AccountPills(tr("Into"), accounts.map { it.id to it.name }, acct) { acct = it }
        EvenText(
            (parsed.bank?.let { tr("%1\$s format", it) + " · " } ?: "") + trN(items.size, "%1\$s entries found", items.size),
            color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
        )
        EvenText(
            listOfNotNull(
                tr("%1\$s new", items.count { it.skip == BankCsv.Skip.NONE }),
                if (dup > 0) tr("%1\$s already in the app", dup) else null,
                if (rec > 0) tr("%1\$s already booked as recurring", rec) else null,
                if (parsed.unread > 0) (if (parsed.unread == 1) tr("1 line not read") else tr("%1\$s lines not read", parsed.unread)) else null,
                if (parsed.cancelled > 0) tr("%1\$s cancelled by the bank", parsed.cancelled) else null
            ).joinToString(" · ") + " · " + tr("categories guessed from the names"),
            color = p.muted, fontSize = 13.sp, lineHeight = 18.sp
        )
        var askRate by remember { mutableStateOf<String?>(null) }
        noRate.forEach { code -> NoRateNote(vm, code) { askRate = code } }
        askRate?.let { code -> RateDialog(vm, code) { askRate = null } }
        Card(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 14.dp)) {
                items.indices.sortedByDescending { items[it].line.date }.forEachIndexed { i, idx ->
                    val it = items[idx]
                    if (i > 0) Divider()
                    val on = idx in ticked
                    val skip = !on
                    Row(Modifier.fillMaxWidth().tap { if (it.skip == BankCsv.Skip.NO_RATE) askRate = it.line.cur ?: own else if (it.skip == BankCsv.Skip.NONE) editing = idx else ticked = if (on) ticked - idx else ticked + idx }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.tap { if (it.skip != BankCsv.Skip.NO_RATE) ticked = if (on) ticked - idx else ticked + idx }.padding(vertical = 6.dp)) { TickBox(on) }
                        Column(Modifier.weight(1f)) {
                            Text(it.title, color = if (skip) p.muted else p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(shortDate(it.line.date) + " · " + when (it.skip) {
                                BankCsv.Skip.DUPLICATE -> tr("Looks like one you typed · skipped")
                                BankCsv.Skip.RECURRING -> tr("Already booked as recurring · skipped")
                                BankCsv.Skip.MOVE -> tr("Already booked as a move · skipped")
                                BankCsv.Skip.SPLIT -> matchText(it.match!!, it.line.cents > 0, fmt, it.line.cur ?: own)
                                BankCsv.Skip.NO_RATE -> tr("Needs a rate for %1\$s first", it.line.cur ?: own)
                                else -> it.match?.let { m -> matchText(m, it.line.cents > 0, fmt, it.line.cur ?: own) } ?: l.category(it.categoryId)?.name ?: if (it.line.cents > 0) tr("Other money in") else tr("Other")
                            } + if (it.skip == BankCsv.Skip.NONE) " ▾" else "", color = if (it.match != null && it.skip != BankCsv.Skip.SPLIT) p.acc else p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text((if (it.line.cents < 0) "−" else "+") + (it.line.cur ?: own).let { c -> if (c == null || c == d.settings.currency) fmt.small(Math.abs(it.line.cents)) else fmt.inCur(Math.abs(it.line.cents), c) }, style = num(14.sp, FontWeight.SemiBold, if (skip) p.muted else if (it.line.cents < 0) p.moneyOut else p.moneyIn))
                    }
                }
            }
        }
        // Older than anything here: today's balance most likely had them in it already (25 Dec pick 62 A).
        var keep by remember(acct) { mutableStateOf(true) }
        val old = remember(d, items, ticked) { app.simplewallet.core.OldEntries.older(d, items, acct!!, ticked) }
        if (old.isNotEmpty()) {
            val now = remember(d, items, ticked, keep) { l.nativeBalance(acct!!) }
            val (stay, become) = remember(d, items, ticked) {
                fun after(k: Boolean) = app.simplewallet.core.Ledger(app.simplewallet.core.OldEntries.add(d, items, acct!!, ticked, k, vm.today).first, vm.today).nativeBalance(acct!!)
                after(true) to after(false)
            }
            fun m(c: Long) = (if (c < 0) "−" else "") + fmt.inCur(Math.abs(c), own)
            Card {
                EvenText(tr("%1\$s has %2\$s now", l.account(acct!!)?.name ?: "", m(now)), color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Gap(8.dp)
                Segmented(listOf(true to (if (stay == now) tr("Stays %1\$s", m(stay)) else tr("Becomes %1\$s", m(stay))), false to tr("Becomes %1\$s", m(become))), keep, { keep = it }, fontSize = 12.sp, fitLabels = true)
                Gap(8.dp)
                EvenText((if (old.size == ticked.size) tr("These entries are older than your first one here.") else tr("%1\$s of these entries are older than your first one here.", old.size)) + " " +
                    (if (keep) tr("They were already in that balance.") else tr("They are counted on top of that balance.")), color = p.muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        editing?.let { idx -> items.getOrNull(idx)?.let { x ->
            BankLineSheet(vm, BankCsv.title(x.line), (if (x.line.cents < 0) "−" else "+") + fmt.inCur(Math.abs(x.line.cents), (x.line.cur ?: own)?.takeIf { it != d.settings.currency }) + " · " + shortDate(x.line.date), x.line.cents < 0,
                app.simplewallet.core.BankRule(x.title, x.categoryId, x.match?.takeIf { it.how == app.simplewallet.core.BankMatch.How.MOVE }?.id), acct, { editing = null }) { r ->
                edits = edits + (idx to r); ticked = ticked + idx; editing = null
                vm.remember { app.simplewallet.core.BankRules.set(it, BankCsv.title(x.line), r) }
            }
        } }
        SaveButton(if (add == 1) tr("Add 1 entry") else tr("Add %1\$s entries", add), add > 0) {
            val a = acct ?: return@SaveButton
            val pick = ticked
            vm.update(trN(add, "Added %1\$s entries from your bank", add)) { app.simplewallet.core.OldEntries.add(it, items, a, pick, keep, vm.today).first }
            onClose()
        }
    }
}


/** Which column of a bank file is what, per bank layout, kept on the phone (15 Dec pick 9A). */
object CsvColumns {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("csvcols", Context.MODE_PRIVATE)
    private fun id(key: String) = "k" + key.hashCode()
    fun load(ctx: Context, key: String): BankCsv.Columns? = prefs(ctx).getString(id(key), null)?.split(',')?.mapNotNull { it.toIntOrNull() }
        ?.takeIf { it.size == 4 }?.let { BankCsv.Columns(it[0], it[1], it[2], it[3]) }
    fun save(ctx: Context, key: String, c: BankCsv.Columns) {
        prefs(ctx).edit().putString(id(key), listOf(c.header, c.date, c.amount, c.name).joinToString(",")).apply()
    }
}

/** "Which column is what?": Date, Amount and Name, each a pick from the file's columns, guessed first. */
@Composable
private fun ColumnPicker(headers: List<String>, c: BankCsv.Columns, onChange: (BankCsv.Columns) -> Unit, onDone: () -> Unit) {
    val p = P
    var picking by remember { mutableStateOf<String?>(null) }
    EvenText(tr("Which column is what?"), color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    EvenText(tr("This bank's file is new to the app. Check the guess; it's remembered for the next file from this bank."), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
    fun label(i: Int) = if (i < 0) tr("None") else headers.getOrNull(i)?.ifBlank { tr("Column %1\$s", i + 1) } ?: tr("Column %1\$s", i + 1)
    listOf("date" to tr("Date"), "amount" to tr("Amount"), "name" to tr("Name")).forEach { (k, t) ->
        val now = when (k) { "date" -> c.date; "amount" -> c.amount; else -> c.name }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            EvenText(t, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Pill(label(now) + " ▾", true) { picking = k }
        }
    }
    BigButton(tr("Show payments"), c.date >= 0 && c.amount >= 0) { onDone() }
    val k = picking ?: return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { picking = null },
        title = { Text(when (k) { "date" -> tr("Date"); "amount" -> tr("Amount"); else -> tr("Name") }) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                (if (k == "name") listOf(-1) else emptyList<Int>()).plus(headers.indices).forEach { i ->
                    Text(label(i), color = p.text, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().tap {
                        onChange(when (k) { "date" -> c.copy(date = i); "amount" -> c.copy(amount = i); else -> c.copy(name = i) }); picking = null
                    }.padding(vertical = 10.dp))
                }
            }
        },
        confirmButton = { TextButtonSmall(tr("Cancel"), P.muted) { picking = null } },
        containerColor = P.surface
    )
}
