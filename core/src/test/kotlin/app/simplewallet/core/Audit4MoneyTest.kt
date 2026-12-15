package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Audit round 4 picks 9-13, 15-17 (money in, imports, month start, budget). */
class Audit4MoneyTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun base(s: Settings = Settings(setupDone = true)) = WalletData.fresh(today).copy(settings = s)

    @Test fun unknownImportedMoneyInIsNotIncome() { // pick 9A
        val d = base()
        val items = BankCsv.plan(d, listOf(BankCsv.Line(today, 3500, "XY Treuhand", "Ruecklastschrift 4711")), "k1")
        val (d1, n) = BankCsv.apply(d, items, "k1")
        assertEquals(1, n)
        val t = d1.txs.single()
        assertEquals(MoneyIn.OTHER_IN, t.categoryId)
        assertFalse(Goals.isIncome(d1, t))
        assertEquals(0L, Ledger(d1, today).monthStats(YearMonth.from(today)).incomeCents)
        // Bank notifications the same.
        val p = BankNotif.Pending("x", "DKB", 3500, "XY Treuhand", today)
        val d2 = BankNotif.add(d, p, "k1")
        assertFalse(Goals.isIncome(d2, d2.txs.single()))
    }

    @Test fun importSkipsAMoveIntoTheAccountAndTakesTicks() { // pick 10A
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 50000, "Umbuchung", "k2", today, toAccountId = "k1")).first
        val items = BankCsv.plan(d, listOf(BankCsv.Line(today, 50000, "Umbuchung", ""), BankCsv.Line(today, -1000, "Lidl", ""), BankCsv.Line(today, -2000, "Rewe", "")), "k1")
        assertEquals(BankCsv.Skip.MOVE, items.first { it.line.cents == 50000L }.skip)
        val rewe = items.indexOfFirst { it.title == "Rewe" }
        val (d1, n) = BankCsv.apply(d, items, "k1", setOf(rewe))
        assertEquals(1, n)
        assertTrue(d1.txs.any { it.title == "Rewe" } && d1.txs.none { it.title == "Lidl" })
    }

    @Test fun petrolStationsAreNotTanNotes() { // SEC-008
        assertNotNull(BankNotif.parse("com.google.android.apps.walletnfcrel", "Aral Tankstelle", "23,40 € mit Visa ••1234", today))
        assertNotNull(BankNotif.parse("com.paypal.android.p2pmobile", "Geld erhalten", "Tanja hat dir 20,00 € gesendet", today))
        assertNull(BankNotif.parse("com.paypal.android.p2pmobile", "Deine TAN", "TAN 123456 für 20,00 €", today))
    }

    @Test fun wrapUpAndAlertsFollowThePaydayMonth() { // pick 12B, ARC-001
        val d = base(Settings(setupDone = true, monthStart = 25)).copy(lastSeenMonth = "2026-12")
        val dec27 = LocalDate.of(2026, 12, 27)
        val w = Ops.pendingWrapUp(d, dec27)
        assertEquals(YearMonth.of(2026, 12), w!!.month)
        assertNull(Ops.pendingWrapUp(d, LocalDate.of(2026, 12, 20)))
        assertEquals("2027-01", Ops.dismissWrapUp(d, dec27).lastSeenMonth)
        val l = Ledger(d, dec27)
        val sent = setOf(BudgetAlerts.key(l.curMonth, null, 80))
        assertEquals(sent, BudgetAlerts.prune(sent, dec27, l.curMonth))
    }

    @Test fun thisMonthBackupKeepsThePaydayMonth() { // DATA-010
        var d = base(Settings(setupDone = true, monthStart = 25))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 1000, "Bread", "k1", LocalDate.of(2026, 11, 27), "groc")).first
        val m = YearMonth.of(2026, 12)
        val before = Ledger(d, today).monthStats(m).spentCents
        val back = Backup.withoutHistory(d, today, keepMonth = true)
        assertEquals(before, Ledger(back, today).monthStats(m).spentCents)
    }

    @Test fun refundRowsAddUpToSpent() { // pick 15A
        var d = base()
        val jacket = Ops.addTx(d, Tx(0, TxKind.OUT, 8000, "Jacket", "k1", LocalDate.of(2026, 11, 20), "clothes")).let { d = it.first; it.second }
        d = Ops.addTx(d, Tx(0, TxKind.IN, 8000, "Jacket back", "k1", LocalDate.of(2026, 12, 3), "clothes", refundOf = jacket.id)).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 10000, "Lidl", "k1", today, "groc")).first
        val st = Ledger(d, today).monthStats(YearMonth.from(today))
        assertEquals(2000L, st.spentCents)
        assertEquals(st.spentCents, st.byCategory.sumOf { it.spentCents })
        assertEquals(-8000L, st.byCategory.first { it.category.id == "clothes" }.spentCents)
    }

    @Test fun payingBackOnPlusIsNotSpending() { // pick 17A, LOGIC-111
        var d = Ops.borrow(base(), "Anna", "Pay back Anna", 50000, "k1", today)
        val b = Ops.borrowedFor(d, "Anna")!!
        d = Ops.payBack(d, b.planned.id, 20000, "k1", today, Tx(0, TxKind.OUT, 20000, "Anna", "k1", today, "family"))
        assertEquals(0L, Ledger(d, today).monthStats(YearMonth.from(today)).spentCents)
        assertEquals(30000L, d.planned.single().amountCents)
        assertFalse(d.planned.single().done)
        // Deleting that part payment owes it again; deleting the borrowing takes "Pay back" with it.
        d = Ops.deleteTx(d, d.txs.first { it.kind == TxKind.BILL }.id)
        assertEquals(50000L, d.planned.single().amountCents)
        d = Ops.deleteTx(d, d.txs.first { it.kind == TxKind.REPAY }.id)
        assertTrue(d.planned.isEmpty())
    }
}
