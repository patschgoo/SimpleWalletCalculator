package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate

/** 19 Dec picks: swap bills (4A) and the "Bills lately" list (6A). */
class CashViewTest {
    private val day = LocalDate.of(2026, 12, 19)

    private fun setUp(): Pair<WalletData, String> {
        var d = Ops.finishSetup(WalletData.fresh(day), listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)), LimitMode.SPEND, 100_000)
        d = Ops.addAccount(d, "Bargeld", AccountKind.CASH, SavingsMode.PART)
        val cash = d.accounts.last().id
        d = Cash.setCounts(d, cash, mapOf(5000 to 1, 2000 to 1, 200 to 1), mapOf(5000 to 2), day)
        return d to cash
    }
    private fun WalletData.cash(id: String) = accounts.first { it.id == id }

    @Test fun swapGuessBreaksIntoSmaller() {
        val (d, cash) = setUp()
        assertEquals(mapOf(2000 to 2, 1000 to 1), Cash.swapGuess(d.cash(cash), mapOf(5000 to 1)))
    }

    @Test fun swapKeepsBalanceAndMovesPieces() {
        val (d0, cash) = setUp()
        val d1 = Cash.swap(d0, cash, false, mapOf(5000 to 1), mapOf(2000 to 2, 1000 to 1))
        assertEquals(mapOf(2000 to 3, 1000 to 1, 200 to 1), d1.cash(cash).cashSpend)
        assertEquals(d0.cash(cash).cashSaved, d1.cash(cash).cashSaved)
        assertEquals(Ledger(d0, day).nativeBalance(cash), Ledger(d1, day).nativeBalance(cash))
        assertEquals(d0.txs.size, d1.txs.size)
    }

    @Test fun swapRefusesWrongSumsOrMissingPieces() {
        val (d0, cash) = setUp()
        assertSame(d0, Cash.swap(d0, cash, false, mapOf(5000 to 1), mapOf(2000 to 2)))
        assertSame(d0, Cash.swap(d0, cash, false, mapOf(1000 to 1), mapOf(500 to 2)))
        val d1 = Cash.swap(d0, cash, true, mapOf(5000 to 1), mapOf(2000 to 2, 1000 to 1))
        assertEquals(mapOf(5000 to 1, 2000 to 2, 1000 to 1), d1.cash(cash).cashSaved)
    }

    @Test fun recentMovesShowPiecesInAndOut() {
        val (d0, cash) = setUp()
        val (d1, _) = Ops.addTx(d0, Tx(0, TxKind.OUT, 1760, "Lidl", cash, day, categoryId = "other", bills = CashBills(paid = mapOf(2000 to 1), change = mapOf(200 to 1, 20 to 2))))
        val (d2, _) = Ops.addTx(d1, Tx(0, TxKind.IN, 5000, "Oma", cash, day, bills = CashBills(paid = mapOf(5000 to 1))))
        val r = Cash.recentMoves(d2, cash)
        assertEquals(listOf("Oma", "Lidl"), r.map { it.tx.title })
        assertEquals(mapOf(5000 to 1), r[0].change)
        assertEquals(mapOf(2000 to -1, 200 to 1, 20 to 2), r[1].change)
    }
}
