package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Correct balance on a credit card asks what you owe; the app makes it minus (INV2-01). */
class CardOwedTest {
    private val day = LocalDate.of(2026, 12, 11)

    private fun setUp(): WalletData {
        var d = Ops.finishSetup(
            WalletData.fresh(day),
            listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000)),
            LimitMode.SPEND, 100_000
        )
        d = Ops.addAccount(d, "Visa", AccountKind.CARD, SavingsMode.NONE)
        val visa = d.accounts.last().id
        return Ops.setBalance(d, visa, -25_000, day)
    }

    @Test fun onlyCardsAskWhatIsOwed() {
        val d = setUp()
        assertFalse(Ops.asksOwed(d, d.accounts[0].id))
        assertTrue(Ops.asksOwed(d, d.accounts.last().id))
        assertEquals(-28_000L, Ops.owedToBalance(28_000))
        assertEquals(-28_000L, Ops.owedToBalance(-28_000))
        assertEquals(0L, Ops.owedToBalance(0))
    }

    @Test fun owing30MoreIsSpendingNotMoneyIn() {
        var d = setUp()
        val visa = d.accounts.last().id
        val spentBefore = Ledger(d, day).monthStats(YearMonth.from(day)).spentCents
        val target = Ops.owedToBalance(28_000)
        assertEquals(-3_000L, Ops.balanceGap(d, visa, target))
        d = Ops.correctBalance(d, visa, target, day, asEntry = true)
        val l = Ledger(d, day)
        assertEquals(-28_000L, l.balance(visa))
        val t = d.txs.last()
        assertEquals(TxKind.OUT, t.kind)
        assertEquals(3_000L, t.amountCents)
        assertEquals("other", t.categoryId)
        assertEquals(spentBefore + 3_000L, l.monthStats(YearMonth.from(day)).spentCents)
        assertTrue(d.txs.none { it.kind == TxKind.IN })
    }

    @Test fun typingTheSameOwedChangesNothing() {
        // Before: typing 250 on a card owing 250 booked +500 € money in.
        val d = setUp()
        val visa = d.accounts.last().id
        assertEquals(0L, Ops.balanceGap(d, visa, Ops.owedToBalance(25_000)))
        assertEquals(d, Ops.correctBalance(d, visa, Ops.owedToBalance(25_000), day, asEntry = true))
    }

    @Test fun owingLessJustCorrectedBooksNoMoneyIn() {
        var d = setUp()
        val visa = d.accounts.last().id
        d = Ops.correctBalance(d, visa, Ops.owedToBalance(20_000), day, asEntry = false)
        assertEquals(-20_000L, Ledger(d, day).balance(visa))
        assertTrue(d.txs.none { it.kind == TxKind.IN })
    }
}
