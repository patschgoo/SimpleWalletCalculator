package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 13 Dec picks: the app says when it guessed bills, learns how you paid, and a setting says how much it asks. */
class GuessBillsTest {
    private val day = LocalDate.of(2026, 12, 13)

    private fun setUp(): Pair<WalletData, String> {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)), LimitMode.SPEND, 100_000)
        d = Ops.addAccount(d, "Bargeld", AccountKind.CASH, SavingsMode.PART)
        val cash = d.accounts.last().id
        d = Cash.setCounts(d, cash, mapOf(5000 to 1, 2000 to 2, 1000 to 1, 500 to 2, 200 to 2, 100 to 1), mapOf(5000 to 1), day)
        return d to cash
    }
    private fun WalletData.cash(id: String) = accounts.first { it.id == id }

    @Test fun haircutIsPaidLikeLastTime() {
        val (d0, cash) = setUp()
        // Last time paid with 10 + 2 × 5 + 2 × 2 + 1: those coins are gone now, so last time can't be repeated.
        val (d1, _) = Ops.addTx(d0, Tx(0, TxKind.OUT, 2500, "Haircut", cash, day.minusDays(30), categoryId = "other", bills = CashBills(paid = mapOf(1000 to 1, 500 to 2, 200 to 2, 100 to 1))))
        val r = Recurring("r1", "haircut ", 2500, 1, RepeatUnit.MONTH, day, cash, 0)
        val d2 = Ops.processRecurring(d1.copy(recurring = listOf(r)), day)
        val t = d2.txs.last { it.sourceId == "r1" }
        // Only 1 × 10 € was left, so last time's bills no longer fit: the plain guess is used instead.
        assertEquals(BillsMark.GUESS, t.bills?.mark)
        assertEquals(2500L, Cash.total(t.bills!!.paid) - Cash.total(t.bills!!.change))
        // With the bills there, the same ones are picked again.
        val (d3, _) = Ops.addTx(d0, Tx(0, TxKind.OUT, 2500, "Haircut", cash, day.minusDays(30), categoryId = "other", bills = CashBills(paid = mapOf(2000 to 1, 500 to 1))))
        val back = Cash.setCounts(d3, cash, mapOf(5000 to 1, 2000 to 2, 1000 to 1, 500 to 2, 200 to 2, 100 to 1), mapOf(5000 to 1), day)
        val same = Cash.lastSame(back, back.cash(cash), "Haircut", 2500, -1)
        assertEquals(mapOf(2000 to 1, 500 to 1), same?.bills?.paid)
        val d4 = Ops.processRecurring(back.copy(recurring = listOf(r)), day)
        assertEquals(mapOf(2000 to 1, 500 to 1), d4.txs.last { it.sourceId == "r1" }.bills?.paid)
        // Another amount or name: no "same as last time".
        assertNull(Cash.lastSame(back, back.cash(cash), "Haircut", 3000, -1))
        assertNull(Cash.lastSame(back, back.cash(cash), "Kiosk", 2500, -1))
    }

    @Test fun trustTheGuessMarksItChecked() {
        val (d0, cash) = setUp()
        val d = d0.copy(settings = d0.settings.copy(guessMode = GuessMode.TRUST))
        val r = Recurring("r1", "Rent share", 4000, 1, RepeatUnit.MONTH, day, cash, 0)
        val d1 = Ops.processRecurring(d.copy(recurring = listOf(r)), day)
        assertEquals(BillsMark.OK, d1.txs.last { it.sourceId == "r1" }.bills?.mark)
        assertTrue(Cash.unsure(d1).isEmpty())
        assertTrue(Cash.newGuesses(d, d1).isEmpty())
    }

    @Test fun newGuessesAreFoundForThePopUp() {
        val (d0, cash) = setUp()
        val r = Recurring("r1", "Rent share", 4000, 1, RepeatUnit.MONTH, day, cash, 0)
        val d1 = Ops.processRecurring(d0.copy(recurring = listOf(r)), day)
        val t = d1.txs.last { it.sourceId == "r1" }
        assertEquals(listOf(t.id), Cash.newGuesses(d0, d1).map { it.id })
        // Once checked it is not asked again.
        val d2 = Ops.setBills(d1, t.id, t.bills!!.copy(mark = BillsMark.OK))
        assertTrue(Cash.newGuesses(d1, d2).isEmpty())
    }

    @Test fun pocketMovesAreSeen() {
        val (d0, cash) = setUp()
        val d1 = Cash.follow(d0, cash, 2000, Cash.Pocket.SPEND, Cash.Pocket.SAVED)
        val s = Cash.shifts(d0, d1).single()
        assertEquals(cash, s.accountId)
        assertEquals(2000L, -Cash.total(s.spend.filterValues { it < 0 }.mapValues { -it.value }) * -1)
        assertEquals(2000L, Cash.total(s.saved.filterValues { it > 0 }))
        assertTrue(Cash.shifts(d1, d1).isEmpty())
    }

    @Test fun guessModeIsSaved() {
        val (d0, _) = setUp()
        val d = d0.copy(settings = d0.settings.copy(guessMode = GuessMode.HOME))
        assertEquals(GuessMode.HOME, WalletJson.read(WalletJson.write(d), day).settings.guessMode)
        assertEquals(GuessMode.ASK, WalletJson.read(WalletJson.write(d0), day).settings.guessMode)
    }
}
