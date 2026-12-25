package app.simplewallet.core

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exporting entries to a file Excel opens (14 Dec pick 3A): an .xlsx with an Entries sheet and a Totals sheet,
 * or a CSV. Works offline; the app saves the bytes where you pick. The PDF report is drawn by the app.
 */
object Export {
    /** Words the file uses, in the app's language. */
    class Names(val tr: (String) -> String, val category: (Category) -> String, val german: Boolean, /** Titles the app made up ("Balance corrected"), in the app's language. */ val title: (String) -> String = { it })

    data class Row(val date: LocalDate, val title: String, val category: String, val account: String, val cents: Cents, val type: String, val note: String, val tags: String, val categoryId: String?, val kind: TxKind,
        /** Your part of a shared payment (25 Dec pick 36A): what the totals count. */ val mine: Cents = cents,
        /** What was paid in another currency, signed like [cents], to compare with the card statement (25 Dec pick 117 A). */ val original: Pair<Cents, String>? = null)

    /** Entries from [from] to [to] (whole months; null = everything), oldest first. Set-asides are left out (no money moves). */
    fun rows(d: WalletData, from: YearMonth?, to: YearMonth?, includeHidden: Boolean, n: Names): List<Row> {
        val l = Ledger(d)
        return d.txs.asSequence()
            // Set-asides and goal money don't move money (audit LOGIC-115: goal put-ins aren't money out).
            .filter { it.kind != TxKind.SAVE && it.kind != TxKind.GOAL }
            .filter { includeHidden || "t:${it.id}" !in d.hidden }
            .filter { from == null || !it.date.isBefore(from.atDay(1)) }
            .filter { to == null || !it.date.isAfter(to.atEndOfMonth()) }
            .sortedWith(compareBy({ it.date }, { it.id }))
            .map { t ->
                val cat = l.category(t.categoryId ?: if (t.kind == TxKind.OUT) "other" else null)
                val acct = l.account(t.accountId)?.name ?: ""
                val sign = when (t.kind) {
                    TxKind.IN, TxKind.REPAY -> 1
                    TxKind.ADJ -> 1
                    TxKind.MOVE -> 0
                    TxKind.GOAL -> if (t.amountCents < 0) 1 else -1
                    else -> -1
                }
                // A trade's amount is already signed (a buy is money out of the depot, a sale money in).
                val cents = when (t.kind) { TxKind.ADJ, TxKind.TRADE -> t.amountCents; TxKind.GOAL -> -t.amountCents; else -> sign * t.amountCents }
                Row(
                    t.date, n.title(t.title), cat?.let { n.category(it) } ?: "",
                    if (t.kind == TxKind.MOVE) acct + " → " + (l.account(t.toAccountId)?.name ?: "") else acct,
                    if (t.kind == TxKind.MOVE) t.amountCents else cents,
                    n.tr(typeName(t.kind)), t.memo, t.tags.joinToString(", "), cat?.id, t.kind, if (t.kind == TxKind.BILL || t.kind == TxKind.OUT) -t.myCents else cents,
                    t.fx?.let { (if (cents < 0) -Math.abs(it.cents) else Math.abs(it.cents)) to it.code }
                )
            }.toList()
    }

    fun typeName(k: TxKind): String = when (k) {
        TxKind.OUT -> "Spending"
        TxKind.IN -> "Money in"
        TxKind.MOVE -> "Move"
        TxKind.LEND -> "Lent"
        TxKind.REPAY -> "Paid back"
        TxKind.ADJ -> "Correction"
        TxKind.BILL -> "Recurring or planned"
        TxKind.GOAL -> "Goal"
        TxKind.TRADE -> "Trade"
        else -> k.name
    }

    private fun headers(n: Names) = listOf("Date", "What for", "Category", "Account", "Amount", "Currency", "Original amount", "Your part", "Type", "Note", "Tags").map(n.tr)

    private fun dateText(d: LocalDate, n: Names) = d.format(DateTimeFormatter.ofPattern(if (n.german) "dd.MM.yyyy" else "yyyy-MM-dd"))
    private fun amountText(c: Cents, n: Names): String {
        val s = (if (c < 0) "-" else "") + (Math.abs(c) / 100).toString() + (if (n.german) "," else ".") + (Math.abs(c) % 100).toString().padStart(2, '0')
        return s
    }

    private fun original(r: Row, n: Names) = r.original?.let { (c, code) -> amountText(c, n) + " " + code } ?: ""

    /** CSV with a BOM so Excel reads ä/ö/ü; German uses ";" and a decimal comma like German Excel expects. */
    fun csv(rows: List<Row>, currency: String, n: Names): ByteArray {
        val sep = if (n.german) ';' else ','
        fun cell(s: String) = if (s.any { it == sep || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val sb = StringBuilder("﻿")
        sb.append(headers(n).joinToString(sep.toString()) { cell(it) }).append("\r\n")
        for (r in rows) sb.append(listOf(dateText(r.date, n), safe(r.title), safe(r.category), safe(r.account), amountText(r.cents, n), currency, original(r, n), if (r.kind == TxKind.MOVE) "" else amountText(r.mine, n), safe(r.type), safe(r.note), safe(r.tags)).joinToString(sep.toString()) { cell(it) }).append("\r\n")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /** A cell starting with = + - @ would run as a formula in Excel: a leading ' keeps it text. */
    private fun safe(s: String) = if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s

    /** Per month and category: money out (spending, recurring and planned) and money in. */
    data class Total(val month: YearMonth, val category: String, val out: Cents, val inn: Cents)

    fun totals(rows: List<Row>, n: Names): List<Total> =
        rows.filter { it.kind == TxKind.OUT || it.kind == TxKind.BILL || it.kind == TxKind.IN }
            .groupBy { YearMonth.from(it.date) to it.category.ifBlank { n.tr(if (it.kind == TxKind.BILL) "Recurring" else "Other") } }
            .map { (k, rs) -> Total(k.first, k.second, rs.filter { it.mine < 0 }.sumOf { -it.mine }, rs.filter { it.mine > 0 }.sumOf { it.mine }) }
            .sortedWith(compareBy<Total>({ it.month }, { -it.out }, { it.category }))

    // ---------- .xlsx ----------

    fun xlsx(rows: List<Row>, currency: String, n: Names): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            fun put(name: String, body: String) { z.putNextEntry(ZipEntry(name)); z.write(body.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="${x(sheetName(n.tr("Entries")))}" sheetId="1" r:id="rId1"/><sheet name="${x(sheetName(n.tr("Totals")))}" sheetId="2" r:id="rId2"/></sheets></workbook>""")
            put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            // 0 plain, 1 date, 2 amount with 2 decimals, 3 bold header
            put("xl/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="4"><xf/><xf numFmtId="14" applyNumberFormat="1"/><xf numFmtId="4" applyNumberFormat="1"/><xf fontId="1" applyFont="1"/></cellXfs></styleSheet>""")
            val entries = StringBuilder()
            entries.append(rowXml(1, headers(n).map { Cell.Text(it, 3) }))
            rows.forEachIndexed { i, r ->
                entries.append(rowXml(i + 2, listOf(Cell.Date(r.date), Cell.Text(r.title), Cell.Text(r.category), Cell.Text(r.account), Cell.Num(r.cents), Cell.Text(currency), Cell.Text(original(r, n)), if (r.kind == TxKind.MOVE) Cell.Text("") else Cell.Num(r.mine), Cell.Text(r.type), Cell.Text(r.note), Cell.Text(r.tags))))
            }
            put("xl/worksheets/sheet1.xml", sheet(entries.toString(), listOf(12, 28, 18, 16, 12, 9, 15, 12, 18, 24, 18)))
            val tot = StringBuilder()
            tot.append(rowXml(1, listOf("Month", "Category", "Money out", "Money in").map { Cell.Text(n.tr(it), 3) }))
            totals(rows, n).forEachIndexed { i, t ->
                tot.append(rowXml(i + 2, listOf(Cell.Text(t.month.toString()), Cell.Text(t.category), Cell.Num(t.out), Cell.Num(t.inn))))
            }
            put("xl/worksheets/sheet2.xml", sheet(tot.toString(), listOf(10, 22, 14, 14)))
        }
        return bos.toByteArray()
    }

    private sealed class Cell {
        class Text(val s: String, val style: Int = 0) : Cell()
        class Num(val cents: Cents) : Cell()
        class Date(val d: LocalDate) : Cell()
    }

    private fun col(i: Int): String { var n = i; var s = ""; do { s = ('A' + n % 26) + s; n = n / 26 - 1 } while (n >= 0); return s }

    private fun rowXml(r: Int, cells: List<Cell>): String {
        val sb = StringBuilder("<row r=\"$r\">")
        cells.forEachIndexed { i, c ->
            val ref = col(i) + r
            when (c) {
                is Cell.Text -> if (c.s.isNotEmpty()) sb.append("<c r=\"$ref\" t=\"inlineStr\"${if (c.style != 0) " s=\"${c.style}\"" else ""}><is><t xml:space=\"preserve\">${x(c.s)}</t></is></c>")
                is Cell.Num -> sb.append("<c r=\"$ref\" s=\"2\"><v>${c.cents / 100}.${(Math.abs(c.cents) % 100).toString().padStart(2, '0')}</v></c>".replace("<v>0.", if (c.cents < 0) "<v>-0." else "<v>0."))
                is Cell.Date -> sb.append("<c r=\"$ref\" s=\"1\"><v>${c.d.toEpochDay() + 25569}</v></c>")
            }
        }
        return sb.append("</row>").toString()
    }

    private fun sheet(rows: String, widths: List<Int>): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>""" +
            widths.mapIndexed { i, w -> "<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>" }.joinToString("") +
            "</cols><sheetData>$rows</sheetData></worksheet>"

    /** XML-safe text: escapes and drops control characters XML can't hold. */
    private fun x(s: String) = s.filter { it == '\t' || it == '\n' || it >= ' ' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun sheetName(s: String) = s.replace(Regex("[\\\\/?*\\[\\]:]"), "").take(31).ifBlank { "Sheet" }
}
