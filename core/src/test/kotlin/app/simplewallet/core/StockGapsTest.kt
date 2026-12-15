package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/** Dividends, splits, allowance, plan fee, ATM fee and the count nudge (15 Dec picks 1A 2A 3A 4A 5A 6B 7A 8A 9A). */
class StockGapsTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun data(): WalletData {
        val d = WalletData.fresh(day)
        val tr = Account("tr", "Trade Republic", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 0,
            stocks = listOf(Stock("al", "Allianz", 10.0, 33_340, costCents = 284_080)))
        val giro = Account("g", "Girokonto", AccountKind.BANK, SavingsMode.PART, openingCents = 500_000)
        val cash = Account("c", "Cash", AccountKind.CASH, SavingsMode.NONE, openingCents = 8_500)
        return d.copy(accounts = listOf(giro, tr, cash), settings = d.settings.copy(currency = "EUR", country = "DE"))
    }

    private fun al(d: WalletData) = d.accounts.first { it.id == "tr" }.stocks.first()

    @Test fun dividendTaxCountsAsSpendingAndIsKept() {
        val d = Stocks.dividend(data(), "tr", "al", 11_338, "tr", day, "Allianz", taxCents = 4_062)
        val t = d.txs.last()
        assertEquals(4_062L, t.trade!!.taxCents)
        val l = Ledger(d, day)
        assertEquals(11_338L, l.cashBalance("tr"))
        val m = l.monthStats(YearMonth.from(day))
        assertEquals(4_062L, m.byCategory.first { it.category.id == "taxpaid" }.spentCents)
        // Survives saving.
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(4_062L, back.txs.last().trade!!.taxCents)
        val y = Stocks.year(d, d.accounts.first { it.id == "tr" }, 2026)
        assertEquals(15_400L, y.dividendsGrossCents)
    }

    @Test fun reinvestBuysPartSharesWithTheDividend() {
        val d = Stocks.dividend(data(), "tr", "al", 11_338, "tr", day, "Allianz", reinvest = true)
        val s = al(d)
        assertEquals(10.0 + 0.340072, s.shares, 1e-6)
        // The price stays as it was (nothing typed), the cost grows by what the shares cost.
        assertEquals(33_340L, s.priceCents)
        assertEquals(284_080L + Math.round(0.340072 * 33_340), s.costCents)
        assertTrue(Ledger(d, day).cashBalance("tr") in 0L..1L)
    }

    @Test fun splitKeepsValueAndCostAndUndoes() {
        var d = Stocks.split(data(), "tr", "al", 4.0, day)
        assertEquals(40.0, al(d).shares, 1e-9)
        assertEquals(8_335L, al(d).priceCents)
        assertEquals(284_080L, al(d).costCents)
        val t = d.txs.last()
        assertEquals(4.0, t.trade!!.split, 1e-9)
        assertEquals(0L, t.amountCents)
        assertEquals(4.0, WalletJson.read(WalletJson.write(d), day).txs.last().trade!!.split, 1e-9)
        // Value before the split day stays what it was.
        assertEquals(333_400L, Ledger(d, day).stocksValueOn(d.accounts.first { it.id == "tr" }, day.minusDays(1)))
        d = Ops.deleteTx(d, t.id)
        assertEquals(10.0, al(d).shares, 1e-9)
        assertEquals(33_340L, al(d).priceCents)
    }

    @Test fun gainAndAllowance() {
        var d = Stocks.dividend(data(), "tr", "al", 15_400, "tr", day, "Allianz")
        // Sell 4 for 1.400 € net, 10 € tax: cost of 4 = 1.136,32 €, gain = 1.410 − 1.136,32.
        d = Stocks.sell(d, "tr", "al", 4.0, 140_000, 0, 1_000, day, "2026-12-10T10:00")
        val a = d.accounts.first { it.id == "tr" }
        val y = Stocks.year(d, a, 2026)
        assertEquals(141_000L - 113_632, y.gainCents)
        val al = Stocks.allowanceUsed(d, a, 2026)
        assertEquals(100_000L, al.limitCents)
        assertEquals(15_400L + 27_368, al.usedCents)
        // Own amount, and 0 hides it.
        val d2 = Ops.updateAccount(d, a.copy(allowanceCents = 0))
        assertEquals(0L, Stocks.allowance(d2, d2.accounts.first { it.id == "tr" }))
        assertEquals(0L, WalletJson.read(WalletJson.write(d2), day).accounts.first { it.id == "tr" }.allowanceCents)
    }

    @Test fun expectedDividendFromLastYear() {
        val may = LocalDate.of(2026, 5, 8)
        val sec = may.atStartOfDay().toEpochSecond(ZoneOffset.UTC)
        val q = Quote("ALV.DE", 333.40, "EUR", sec + 200 * 86_400L, listOf(QuoteDiv(sec - 365 * 86_400L, 11.40), QuoteDiv(sec, 15.40)))
        val d0 = data()
        val s = Stocks.withDivs(d0, al(d0), q, "EUR")
        assertEquals(1_540L, s.divPerShare)
        assertEquals(12, s.divEvery)
        assertEquals(may, s.divLast)
        val d = d0.copy(accounts = d0.accounts.map { a -> if (a.id == "tr") a.copy(stocks = listOf(s)) else a })
        val a = d.accounts.first { it.id == "tr" }
        // Last May's payment isn't in the app, but it's long past: the next one is next May.
        val e = Stocks.expected(d, a, s, day)!!
        assertEquals(LocalDate.of(2027, 5, 8), e.date)
        assertEquals(15_400L, e.grossCents)
        // The allowance (1.000 €) covers it, so no tax is guessed.
        assertEquals(0L, e.taxCents)
        // In April it shows in Coming up.
        val apr = LocalDate.of(2027, 4, 20)
        val up = Ledger(d, apr).upcoming(apr.plusMonths(2))
        assertNotNull(up.firstOrNull { it.kind == UpcomingKind.DIVIDEND && it.id == "al" })
        // Saving keeps it.
        val back = WalletJson.read(WalletJson.write(d), day).accounts.first { it.id == "tr" }.stocks.first()
        assertEquals(may, back.divLast)
        assertEquals(1_540L, back.divPerShare)
    }

    @Test fun expectedTaxAboveTheAllowance() {
        val d0 = data()
        val s = al(d0).copy(divPerShare = 1_540, divLast = LocalDate.of(2026, 11, 30), divEvery = 12)
        val d = d0.copy(accounts = d0.accounts.map { a -> if (a.id == "tr") a.copy(stocks = listOf(s), allowanceCents = 5_400) else a })
        val e = Stocks.expected(d, d.accounts.first { it.id == "tr" }, s, day)!!
        // Not added yet and recent: this is the one still to come.
        assertEquals(LocalDate.of(2026, 11, 30), e.date)
        // 54 € free, 100 € taxed at 26,375 %.
        assertEquals(2_638L, e.taxCents)
    }

    @Test fun parseChartReadsDividends() {
        val json = """{"chart":{"result":[{"meta":{"currency":"EUR","symbol":"ALV.DE","regularMarketPrice":333.4,"regularMarketTime":1765000000},
            "events":{"dividends":{"1746662400":{"amount":15.4,"date":1746662400},"1715126400":{"amount":13.8,"date":1715126400}}}}]}}"""
        val q = StockQuotes.parseChart(json)!!
        assertEquals(2, q.divs.size)
        assertEquals(15.4, q.divs.last().amount, 1e-9)
    }

    @Test fun planFeeComesOffFirst() {
        val d0 = data()
        val r = Recurring("p", "Sparplan", 10_000, 1, RepeatUnit.MONTH, day, "g", 0xFF000000, stockId = "al", depotId = "tr", planFeeCents = 150)
        val d = Stocks.bookPlan(d0.copy(recurring = listOf(r)), r, day)
        val t = d.txs.last()
        assertEquals(150L, t.trade!!.feeCents)
        assertEquals(Math.floor(9_850.0 / 33_340 * 1e6) / 1e6, t.trade.shares, 1e-9)
        assertEquals(150L, Ledger(d, day).monthStats(YearMonth.from(day)).byCategory.first { it.category.id == "fees" }.spentCents)
        assertEquals(150L, WalletJson.read(WalletJson.write(d), day).recurring.first().planFeeCents)
    }

    @Test fun atmFeeIsSpendingFromTheBank() {
        var d = Ops.addTx(data(), Tx(0, TxKind.MOVE, 10_000, "", "g", day, toAccountId = "c")).first
        d = Cash.atmFee(d, "g", 200, day, "ATM fee")
        val l = Ledger(d, day)
        assertEquals(500_000L - 10_200, l.cashBalance("g"))
        assertEquals(18_500L, l.cashBalance("c"))
        assertEquals(200L, l.monthStats(YearMonth.from(day)).byCategory.first { it.category.id == "fees" }.spentCents)
    }

    @Test fun countNudgeAfterTwoWeeksAndLater() {
        val d0 = data()
        val counted = d0.copy(accounts = d0.accounts.map { if (it.id == "c") it.copy(cashCountedOn = day.minusDays(10)) else it })
        assertNull(Cash.nudge(counted, Ledger(counted, day), day))
        val old = counted.copy(accounts = counted.accounts.map { if (it.id == "c") it.copy(cashCountedOn = day.minusDays(16)) else it })
        assertEquals("c", Cash.nudge(old, Ledger(old, day), day)?.id)
        val later = Cash.snooze(old, "c", day)
        assertNull(Cash.nudge(later, Ledger(later, day), day.plusDays(6)))
        assertEquals("c", Cash.nudge(later, Ledger(later, day), day.plusDays(7))?.id)
        assertEquals(day.plusDays(7), WalletJson.read(WalletJson.write(later), day).accounts.first { it.id == "c" }.cashNudgeAfter)
    }
}
