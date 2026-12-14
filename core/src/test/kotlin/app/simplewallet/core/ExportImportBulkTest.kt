package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.zip.ZipInputStream

class ExportImportBulkTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun base() = WalletData.fresh(today).copy(settings = Settings(setupDone = true))
    private val names = Export.Names({ it }, { it.name }, german = true)

    @Test fun amountsAndDates() {
        assertEquals(-123456L, BankCsv.amount("-1.234,56"))
        assertEquals(123456L, BankCsv.amount("1234.56"))
        assertEquals(-1230L, BankCsv.amount("12,30-"))
        assertEquals(-1230L, BankCsv.amount("−12,30 €"))
        assertEquals(123400L, BankCsv.amount("1.234"))
        assertEquals(LocalDate.of(2026, 12, 3), BankCsv.date("03.12.26"))
        assertEquals(LocalDate.of(2026, 12, 3), BankCsv.date("2026-12-03"))
    }

    @Test fun sparkasseFileWithDuplicatesAndRecurring() {
        val csv = "﻿\"Auftragskonto\";\"Buchungstag\";\"Valutadatum\";\"Buchungstext\";\"Verwendungszweck\";\"Beguenstigter/Zahlungspflichtiger\";\"Kontonummer/IBAN\";\"BIC (SWIFT-Code)\";\"Betrag\";\"Waehrung\";\"Info\"\n" +
            "\"DE1\";\"10.12.26\";\"10.12.26\";\"KARTENZAHLUNG\";\"LIDL SAGT DANKE\";\"LIDL DIENSTLEISTUNG GMBH\";\"\";\"\";\"-23,40\";\"EUR\";\"Umsatz gebucht\"\n" +
            "\"DE1\";\"11.12.26\";\"11.12.26\";\"LASTSCHRIFT\";\"Netflix\";\"Netflix International\";\"\";\"\";\"-12,99\";\"EUR\";\"Umsatz gebucht\"\n" +
            "\"DE1\";\"12.12.26\";\"12.12.26\";\"KARTENZAHLUNG\";\"Pizza; Tom\";\"Da Mario\";\"\";\"\";\"-38,50\";\"EUR\";\"Umsatz gebucht\"\n" +
            "\"DE1\";\"13.12.26\";\"13.12.26\";\"GUTSCHRIFT\";\"Lohn Dezember\";\"Firma\";\"\";\"\";\"1.800,00\";\"EUR\";\"Umsatz gebucht\"\n"
        val r = BankCsv.parse(csv)
        assertEquals("Sparkasse", r.bank)
        assertEquals(4, r.lines.size)
        assertEquals("Pizza; Tom", r.lines[2].purpose)
        var d = base().copy(recurring = listOf(Recurring("r9", "Netflix", 1299, 1, RepeatUnit.MONTH, LocalDate.of(2027, 1, 11), "k1", 0)))
        d = Ops.addTx(d, Tx(0, TxKind.BILL, 1299, "Netflix", "k1", LocalDate.of(2026, 12, 11), sourceId = "r9")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 3850, "Pizza", "k1", LocalDate.of(2026, 12, 13), "groc")).first
        val items = BankCsv.plan(d, r.lines, "k1")
        assertEquals(listOf(BankCsv.Skip.NONE, BankCsv.Skip.RECURRING, BankCsv.Skip.DUPLICATE, BankCsv.Skip.NONE), items.map { it.skip })
        assertEquals("LIDL DIENSTLEISTUNG", items[0].title)
        val before = Ledger(d, today).balance("k1")
        val (d2, n) = BankCsv.apply(d, items, "k1")
        assertEquals(2, n)
        assertEquals(before - 2340 + 180000, Ledger(d2, today).balance("k1"))
    }

    @Test fun exportCsvAndXlsx() {
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 3850, "=Pizza", "k1", LocalDate.of(2026, 12, 3), "groc", memo = "with Tom")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 180000, "Lohn", "k1", LocalDate.of(2026, 11, 28))).first
        val rows = Export.rows(d, YearMonth.of(2026, 12), YearMonth.of(2026, 12), false, names)
        assertEquals(1, rows.size)
        assertEquals(-3850L, rows[0].cents)
        val csv = String(Export.csv(rows, "EUR", names), Charsets.UTF_8)
        assertTrue(csv, csv.contains("03.12.2026;'=Pizza;"))
        assertTrue(csv.contains(";-38,50;EUR;"))
        val all = Export.rows(d, null, null, false, names)
        val zip = ZipInputStream(Export.xlsx(all, "EUR", names).inputStream())
        val files = generateSequence { zip.nextEntry }.map { it.name to zip.readBytes().toString(Charsets.UTF_8) }.toMap()
        assertTrue(files.keys.containsAll(listOf("xl/workbook.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/styles.xml")))
        assertTrue(files["xl/worksheets/sheet1.xml"]!!.contains("<v>-38.50</v>"))
        assertTrue(files["xl/worksheets/sheet1.xml"]!!.contains("<v>1800.00</v>"))
    }

    @Test fun bulkCategoryAccountDelete() {
        var d = base()
        val ids = (1..3).map { i -> Ops.addTx(d, Tx(0, TxKind.OUT, 1000L * i, "x$i", "k1", today, "groc")).also { d = it.first }.second.id }.toSet()
        val cat = d.categories.first { !it.isIncome && it.id != "groc" }.id
        val (d1, n1) = Bulk.setCategory(d, ids, cat)
        assertEquals(3, n1)
        assertTrue(d1.txs.filter { it.id in ids }.all { it.categoryId == cat })
        val other = d.accounts.first { it.id != "k1" && it.kind == AccountKind.BANK && it.currency == null }.id
        val (d2, n2) = Bulk.setAccount(d1, ids, other)
        assertEquals(3, n2)
        assertEquals(6000L to 0L, Bulk.sums(d2, ids))
        val (d3, n3) = Bulk.delete(d2, ids)
        assertEquals(3, n3)
        assertTrue(d3.txs.none { it.id in ids })
    }
}

class WeekViewTest {
    @Test fun weekTotalsAndCompare() {
        val today = java.time.LocalDate.of(2026, 12, 17)
        var d = WalletData.fresh(today)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 2000, "a", "k1", java.time.LocalDate.of(2026, 12, 14), "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5000, "b", "k1", java.time.LocalDate.of(2026, 12, 8), "groc")).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 9000, "c", "k1", java.time.LocalDate.of(2026, 12, 12), "groc")).first
        val cal = MoneyCalendar(Ledger(d, today))
        val start = cal.weekStart(today)
        assertEquals(java.time.LocalDate.of(2026, 12, 14), start)
        assertEquals(2000L, cal.week(start).values.sumOf { it.spent })
        // Mon–Thu this week (20 €) vs Mon–Thu last week (50 €); Saturday's 90 € doesn't count yet.
        assertEquals(-3000L, cal.vsLastWeek(start))
        assertEquals(null, cal.vsLastWeek(start.plusDays(7)))
    }
}
