package app.simplewallet.core

import org.junit.Test
import java.io.File
import java.time.LocalDate

/** A12 audit: minimal deterministic reproductions of what the simulation found. */
class A12ReproTest {
    private val day = LocalDate.of(2026, 12, 10)
    private val sb = StringBuilder()
    private fun log(s: String) { sb.appendLine(s); println(s) }

    @Test fun repros() {
        // R1: delete (or edit) an old cash entry whose change was spent since -> counts clamp at 0, silently off.
        var d = WalletData(accounts = listOf(Account("cash", "Bar", AccountKind.CASH, SavingsMode.NONE, openingCents = 5_000)), categories = Defaults.categories)
        d = Cash.setCounts(d, "cash", mapOf(5000 to 1), emptyMap(), day)
        val first = Cash.guess(d.accounts[0], 1_200, -1)!!
        val (d1, t1) = Ops.addTx(d, Tx(0, TxKind.OUT, 1_200, "Markt", "cash", day, categoryId = "groc", bills = first)); d = d1
        log("R1 paid 12,00 with ${first.paid}, change ${first.change}: counts ${d.accounts[0].cashSpend} = ${Cash.counted(d.accounts[0])}, balance ${Ledger(d, day).nativeBalance("cash")}")
        val second = Cash.guess(d.accounts[0], 2_000, -1)!!
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 2_000, "Tanken", "cash", day.plusDays(1), categoryId = "fuel", bills = second)).first
        log("   then paid 20,00 with ${second.paid}: counts ${d.accounts[0].cashSpend} = ${Cash.counted(d.accounts[0])}, balance ${Ledger(d, day.plusDays(1)).nativeBalance("cash")}")
        val del = Ops.deleteTx(d, t1.id)
        log("   delete the 12,00 entry ('Deleted · its bills are back in your count'): counts ${del.accounts[0].cashSpend} = ${Cash.counted(del.accounts[0])}, balance ${Ledger(del, day.plusDays(1)).nativeBalance("cash")}  -> counted - balance = ${Cash.counted(del.accounts[0]) - Ledger(del, day.plusDays(1)).nativeBalance("cash")}, Health/Home not told")
        val ed = Ops.updateTx(d, d.txs.first { it.id == t1.id }.let { it.copy(amountCents = 1_500, bills = Cash.guess(d.accounts[0], 1_500, -1)) })
        log("   or edit it to 15,00 instead: counts ${ed.accounts[0].cashSpend} = ${Cash.counted(ed.accounts[0])}, balance ${Ledger(ed, day.plusDays(1)).nativeBalance("cash")}")

        // R2: bank CSV import: a money-in line the app can't sort gets no category -> counts as income -> fills payday goals.
        var w = WalletData(accounts = listOf(Account("giro", "Giro", openingCents = 100_000)), categories = Defaults.categories, nextId = 10)
        w = Goals.add(w, "Urlaub", 100_000, null, null, 1); val g = w.goals.last().id
        w = Goals.setPayday(w, g, 25_000, null, "giro")
        val csv = "Buchungstag;Beguenstigter/Zahlungspflichtiger;Verwendungszweck;Betrag\n02.12.2026;Max Mustermann;Danke;30,00\n03.12.2026;Unbekannt GmbH;Gutschrift 4711;13,37\n04.12.2026;PayPal Europe;Rueckzahlung Bestellung 123;19,99"
        val plan = BankCsv.plan(w, BankCsv.parse(csv).lines, "giro")
        val (w2, n) = BankCsv.apply(w, plan, "giro")
        val (w3, msgs) = Goals.automatic(w2, day)
        log("\nR2 CSV import of 3 money-in lines: ${w2.txs.filter { it.kind == TxKind.IN }.map { "'${it.title}' cat=${it.categoryId} income=${Goals.isIncome(w2, it)}" }}")
        log("   Goals.automatic (runs after every change): $msgs, goal now holds ${Goals.held(Ledger(w3, day), w3.goals.first { it.id == g })}; month income counted ${Ledger(w3, day).monthStats(java.time.YearMonth.from(day)).incomeCents}")

        // R3: Count my cash finds more cash -> 'Cash received' booked as Income (MoneyIn.SALARY) -> fills payday goals.
        var c = WalletData(accounts = listOf(Account("cash", "Bar", AccountKind.CASH, SavingsMode.NONE, openingCents = 1_000)), categories = Defaults.categories, nextId = 10)
        c = Goals.add(c, "Urlaub", 100_000, null, null, 1); val g2 = c.goals.last().id
        c = Goals.setPayday(c, g2, 2_000, null, null)
        c = Cash.saveCount(c, "cash", mapOf(2000 to 2), emptyMap(), true, day)
        val (c2, m2) = Goals.automatic(c, day)
        log("\nR3 Count my cash: found 30,00 more -> ${c.txs.map { "${it.kind} '${it.title}' cat=${it.categoryId}" }}; Goals.automatic: $m2")
        File("/home/claude/repo/project-audit/evidence/A12/repro_cash_csv.txt").writeText(sb.toString())
    }
}
