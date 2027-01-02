package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 2 Jan: with "Keep at least", what was left last month stays left to spend when the new month starts. */
class CarryOverTest {
    private val dec = LocalDate.of(2026, 12, 31)
    private val jan = LocalDate.of(2027, 1, 2)
    private fun day(n: Int) = LocalDate.of(2027, 1, n)
    private fun left(d: WalletData, on: LocalDate) = Ledger(d, on).barStats.leftCents
    private fun k(d: WalletData) = d.accounts[0].id

    /** 16.058 € free, 16.000 € kept, bills of 46 € and a planned 30 € in January, pay of 2.377 € on the 22nd. */
    private fun wallet(keep: Cents = 1_600_000, have: Cents = 1_605_800, pay: Cents = 237_700, save: Cents = 0): WalletData {
        var d = Ops.finishSetup(WalletData.fresh(dec), listOf(Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, have)), LimitMode.KEEP, keep).copy(lastSeenMonth = "2026-12")
        d = Ops.addRecurring(d, Recurring("", "Server", 600, 1, RepeatUnit.MONTH, day(13), k(d), 0))
        d = Ops.addRecurring(d, Recurring("", "Phone", 4_000, 1, RepeatUnit.MONTH, day(15), k(d), 0))
        d = Ops.addPlanned(d, "Gift", 3_000, k(d), day(10))
        if (pay > 0) d = Ops.addRecurring(d, Recurring("", "Pay", pay, 1, RepeatUnit.MONTH, day(22), k(d), 0, income = true, saveCents = save, saveTo = k(d)))
        return d
    }

    @Test fun whatWasLeftStaysLeft() {
        val d = wallet()
        assertEquals(5_800L, left(d, dec)); assertEquals(5_800L, left(d, jan))
        // The month-end card offers it, and "Keep to spend" leaves it as it is.
        val w = Ops.pendingWrapUp(d, jan)!!
        assertEquals(5_800L, w.leftover); assertEquals(5_800L, MonthRest.room(d, w, MonthRest.SAVE, jan))
        assertEquals(5_800L, left(Ops.dismissWrapUp(d, jan), jan))
    }

    @Test fun payingTheBillsChangesNothingUntilPayday() {
        var d = wallet()
        d = Ops.payPlanned(d, d.planned[0].id, day(10))
        assertEquals(5_800L, left(d, day(10)))
        d = Ops.processRecurring(d, day(16))
        assertEquals(2, d.txs.count { it.kind == TxKind.BILL && it.sourceId!!.startsWith("r") })
        assertEquals(5_800L, left(d, day(16)))
        // Everyday spending comes off it.
        assertEquals(3_800L, left(Ops.addTx(d, Tx(0, TxKind.OUT, 2_000, "Shop", k(d), day(16), categoryId = "groc")).first, day(16)))
        // Payday: all of it counts, less the month's bills.
        assertEquals(5_800L + 237_700 - 7_600, left(Ops.processRecurring(d, day(22)), day(22)))
    }

    @Test fun onlyWhatThePayReallyCovers() {
        // No pay expected: the bills come off as before.
        assertEquals(5_800L - 7_600, left(wallet(pay = 0), jan))
        // A small pay covers only its own amount; the part that goes to savings doesn't count.
        assertEquals(5_800L - 7_600 + 5_000, left(wallet(pay = 5_000), jan))
        assertEquals(5_800L - 7_600 + 1_000, left(wallet(pay = 5_000, save = 4_000), jan))
        // Nothing kept: the bills before payday must still be payable.
        assertEquals(5_800L - 7_600, left(wallet(keep = 0, have = 5_800), jan))
        // An entry you dated later is spending, no bill.
        val d = wallet()
        assertEquals(4_800L, left(Ops.addTx(d, Tx(0, TxKind.OUT, 1_000, "Ticket", k(d), day(9), categoryId = "groc")).first, jan))
    }

    @Test fun theRowsAddUp() {
        val l = Ledger(wallet(), jan)
        val lines = Sums.of(l, Sums.Of.LEFT)
        assertEquals(5_800L, lines.sumOf { it.cents }); assertTrue(lines.none { it.what == Sums.What.ROUND })
        assertEquals(7_600L, lines.single { it.what == Sums.What.PAY }.cents)
        assertEquals(237_700L - 7_600, Sums.notYet(l, Sums.Of.LEFT).single().cents)
        assertEquals(237_700L, Sums.notYet(l, Sums.Of.FREE_BILLS).single().cents)
    }
}
