package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MoneyReviewTest {
    private val today = LocalDate.of(2026, 12, 1)

    private fun wallet(): WalletData {
        var d = WalletData.fresh(LocalDate.of(2026, 1, 1))
        val acct = d.accounts.first().id
        d = Ops.setBalance(d, acct, 100_000, LocalDate.of(2025, 12, 31))
        val cat = d.categories.first { !it.isIncome }.id
        // August to October: 100 € a month in the category; November: 150 € and one big buy.
        for (m in 8..10) d = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "shop", acct, LocalDate.of(2026, m, 5), categoryId = cat)).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 15_000, "shop", acct, LocalDate.of(2026, 11, 5), categoryId = cat)).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 32_000, "Winter tyres", acct, LocalDate.of(2026, 11, 15), categoryId = cat)).first
        return d
    }

    @Test fun monthHasTopCategoryChangeAndBiggestBuy() {
        val r = Review.month(Ledger(wallet(), today), YearMonth.of(2026, 11))
        assertEquals(47_000L, r.outCents)
        assertEquals(-47_000L, r.keptCents)
        assertEquals(47_000L, r.top.first().cents)
        assertEquals(370, r.top.first().changePct)
        assertEquals("Winter tyres", r.biggest?.title)
    }

    @Test fun yearCountsMonthsSoFarAndNetWorth() {
        val y = Review.year(Ledger(wallet(), today), 2026)
        assertEquals(77_000L, y.outCents)
        assertEquals(100_000L, y.worthStart)
        assertEquals(23_000L, y.worthEnd)
        assertEquals(-77_000L, y.grewCents)
        assertEquals(11, y.dearestMonth)
        assertEquals(null, y.outByMonth[0]?.takeIf { it > 0 })
        assertNotNull(y.outByMonth[11])
        assertTrue(y.top.isNotEmpty())
    }
}
