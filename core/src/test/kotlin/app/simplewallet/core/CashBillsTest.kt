package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 12 Dec picks: every cash entry carries its bills and coins, so the count never drifts. */
class CashBillsTest {
    private val day = LocalDate.of(2026, 12, 12)

    /** Bargeld 150 €: To spend 1 × 50, 2 × 20, 1 × 5, 2 × 2, 1 × 1; Set aside 1 × 50. */
    private fun setUp(): Pair<WalletData, String> {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)), LimitMode.SPEND, 100_000)
        d = Ops.addAccount(d, "Bargeld", AccountKind.CASH, SavingsMode.PART)
        val cash = d.accounts.last().id
        d = Cash.setCounts(d, cash, mapOf(5000 to 1, 2000 to 2, 500 to 1, 200 to 2, 100 to 1), mapOf(5000 to 1), day)
        return d to cash
    }
    private fun WalletData.cash(id: String) = accounts.first { it.id == id }

    @Test fun receivedBillsGoInAndComeBackOnDelete() {
        val (d0, cash) = setUp()
        val (d1, tx) = Ops.addTx(d0, Tx(0, TxKind.IN, 5000, "From Oma", cash, day, bills = CashBills(paid = mapOf(5000 to 1))))
        assertEquals(2, d1.cash(cash).cashSpend[5000])
        assertEquals(Cash.counted(d1.cash(cash)), Ledger(d1, day).nativeBalance(cash))
        val d2 = Ops.deleteTx(d1, tx.id)
        assertEquals(d0.cash(cash).cashSpend, d2.cash(cash).cashSpend)
    }

    @Test fun spendingGuessCoversWithLittleExtraAndGivesChange() {
        val (d0, cash) = setUp()
        val g = Cash.guess(d0.cash(cash), 2340, -1)
        assertNotNull(g)
        assertEquals(2340L, Cash.total(g!!.paid) - Cash.total(g.change))
        // 24 € is the smallest sum the wallet can hand over (20 + 2 + 2), so 60 ct come back.
        assertEquals(2400L, Cash.total(g.paid))
        val (d1, _) = Ops.addTx(d0, Tx(0, TxKind.OUT, 2340, "Lidl", cash, day, categoryId = "other", bills = g))
        assertEquals(Cash.counted(d1.cash(cash)), Ledger(d1, day).nativeBalance(cash))
    }

    @Test fun editingAnEntryMovesItsBills() {
        val (d0, cash) = setUp()
        val (d1, tx) = Ops.addTx(d0, Tx(0, TxKind.OUT, 2000, "Shoes", cash, day, categoryId = "other", bills = CashBills(paid = mapOf(2000 to 1))))
        assertEquals(1, d1.cash(cash).cashSpend[2000])
        val d2 = Ops.updateTx(d1, tx.copy(amountCents = 5000, bills = CashBills(paid = mapOf(5000 to 1))))
        assertEquals(2, d2.cash(cash).cashSpend[2000])
        assertEquals(null, d2.cash(cash).cashSpend[5000])
    }

    @Test fun recurringCashPaymentIsGuessedForHome() {
        val (d0, cash) = setUp()
        val r = Recurring("r1", "Haircut", 2500, 1, RepeatUnit.MONTH, day, cash, 0)
        val d1 = Ops.processRecurring(d0.copy(recurring = listOf(r)), day)
        val t = d1.txs.last { it.sourceId == "r1" }
        assertEquals(BillsMark.GUESS, t.bills?.mark)
        assertEquals(listOf(t.id), Cash.unsure(d1, cash).map { it.id })
        assertEquals(Cash.counted(d1.cash(cash)), Ledger(d1, day).nativeBalance(cash))
        // "Looks right" keeps the bills and clears the question.
        val d2 = Ops.setBills(d1, t.id, t.bills!!.copy(mark = BillsMark.OK))
        assertTrue(Cash.unsure(d2, cash).isEmpty())
        assertEquals(d1.cash(cash).cashSpend, d2.cash(cash).cashSpend)
    }

    @Test fun skippedEntryShowsAsWithoutBills() {
        val (d0, cash) = setUp()
        val (d1, tx) = Ops.addTx(d0, Tx(0, TxKind.OUT, 900, "Kiosk", cash, day, categoryId = "other", bills = CashBills(mark = BillsMark.NONE)))
        assertEquals(listOf(tx.id), Cash.unsure(d1).map { it.id })
        assertEquals(d0.cash(cash).cashSpend, d1.cash(cash).cashSpend)
    }

    @Test fun releasingWithABigBillBringsTheDifferenceBack() {
        val (d0, cash) = setUp()
        // 50 € in Set aside, release 30 € by taking the 50 € out: a 20 € goes back.
        val d1 = Cash.followPicked(d0, cash, 3000, Cash.Pocket.SAVED, Cash.Pocket.SPEND, mapOf(5000 to 1))
        assertEquals(mapOf(2000 to 1), d1.cash(cash).cashSaved)
        assertEquals(2, d1.cash(cash).cashSpend[5000])
        assertEquals(1, d1.cash(cash).cashSpend[2000])
    }

    @Test fun billsSurviveJson() {
        val (d0, cash) = setUp()
        val (d1, tx) = Ops.addTx(d0, Tx(0, TxKind.OUT, 2340, "Lidl", cash, day, categoryId = "other", bills = CashBills(mapOf(2000 to 1, 500 to 1), mapOf(100 to 1, 50 to 1, 10 to 1), BillsMark.GUESS)))
        val back = WalletJson.read(WalletJson.write(d1), day)
        assertEquals(tx.bills, back.txs.first { it.id == tx.id }.bills)
        assertEquals(false, WalletJson.read(WalletJson.write(d1.copy(settings = d1.settings.copy(cashBillsCard = false))), day).settings.cashBillsCard)
    }

    @Test fun receivedSavingsPartKeptInCashMovesItsBills() {
        val (d0, cash) = setUp()
        val d1 = Ops.receive(d0, Tx(0, TxKind.IN, 5000, "Oma", cash, day, bills = CashBills(paid = mapOf(5000 to 1))), 5000, cash)
        assertEquals(2, d1.cash(cash).cashSaved[5000])
        val inId = d1.txs.last { it.kind == TxKind.IN }.id
        val d2 = Ops.deleteTx(d1, inId)
        assertEquals(d0.cash(cash).cashSaved, d2.cash(cash).cashSaved)
        assertEquals(d0.cash(cash).cashSpend, d2.cash(cash).cashSpend)
    }
}
