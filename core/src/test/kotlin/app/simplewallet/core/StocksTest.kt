package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Buys, sales, dividends and savings plans linked to stocks (picks 13 Dec: 4C, 6A, 7B, 8B, 9A, 10B). */
class StocksTest {
    private val day = LocalDate.of(2026, 12, 10)
    private val now = "2026-12-10T17:24"

    private fun data(): WalletData {
        val d = WalletData.fresh(day)
        val tr = Account("tr", "Trade Republic", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 102_000,
            stocks = listOf(Stock("ap", "Apple", 12.5, 18_640, costCents = 185_000)))
        val giro = Account("g", "Girokonto", AccountKind.BANK, SavingsMode.PART, openingCents = 500_000)
        return d.copy(accounts = listOf(giro, tr), settings = d.settings.copy(currency = "EUR"))
    }

    private fun apple(d: WalletData) = d.accounts.first { it.id == "tr" }.stocks.first()

    @Test fun sellAddsCashTakesSharesAndIsNotMoneyIn() {
        var d = Stocks.sell(data(), "tr", "ap", 5.0, 93_100, 100, 0, day, now)
        val l = Ledger(d, day)
        assertEquals(102_000L + 93_100, l.cashBalance("tr"))
        assertEquals(7.5, apple(d).shares, 1e-9)
        // Average cost: 5 of 12,5 shares take 40 % of 1.850 € with them.
        assertEquals(111_000L, apple(d).costCents)
        val m = l.monthStats(YearMonth.from(day))
        assertEquals(0L, m.moneyInCents)
        // The fee is spending in Fees & bank.
        assertEquals(100L, m.spentCents)
        assertEquals(100L, m.byCategory.first { it.category.id == "fees" }.spentCents)
        assertEquals(93_100L, Stocks.soldIn(l, YearMonth.from(day)))
        // Deleting the sale puts shares, cost and cash back.
        d = Ops.deleteTx(d, d.txs.last().id)
        assertEquals(12.5, apple(d).shares, 1e-9)
        assertEquals(185_000L, apple(d).costCents)
        assertEquals(102_000L, Ledger(d, day).cashBalance("tr"))
    }

    @Test fun buyTakesDepotCashWithTopUpAndSetsPrice() {
        var d = Stocks.buy(data(), "tr", "ap", 10.0, 18_640, 100, day, now, topUpFrom = "g", topUpCents = 84_500)
        val l = Ledger(d, day)
        assertEquals(102_000L + 84_500 - 186_500, l.cashBalance("tr"))
        assertEquals(500_000L - 84_500, l.balance("g"))
        assertEquals(22.5, apple(d).shares, 1e-9)
        assertEquals(185_000L + 186_500, apple(d).costCents)
        assertEquals(now, apple(d).priceAt)
        assertEquals(0L, l.monthStats(YearMonth.from(day)).moneyInCents)
        d = Ops.deleteTx(d, d.txs.first { it.kind == TxKind.TRADE }.id)
        assertEquals(12.5, apple(d).shares, 1e-9)
        assertEquals(185_000L, apple(d).costCents)
    }

    @Test fun dividendIsOtherMoneyInAndNamesItsStock() {
        val d = Stocks.dividend(data(), "tr", "ap", 287, "tr", day, "Apple")
        val t = d.txs.single()
        assertEquals("ap", t.trade?.stockId)
        assertEquals(Stocks.DIVIDEND_CAT, t.categoryId)
        val m = Ledger(d, day).monthStats(YearMonth.from(day))
        assertEquals(0L, m.incomeCents)
        assertEquals(287L, m.otherInCents)
        assertEquals(287L, Stocks.dividendsIn(d, "ap", 2026))
        assertEquals(287L, Stocks.year(d, d.accounts.first { it.id == "tr" }, 2026).dividendsCents)
        assertEquals(1, Stocks.history(d, "ap").size)
    }

    @Test fun gainNeedsAKnownCost() {
        assertEquals(233_000L - 185_000, Stocks.gain(apple(data())))
        assertNull(Stocks.gain(apple(data()).copy(costCents = 0)))
    }

    @Test fun savingsPlanMovesMoneyAndBuysFractionalShares() {
        val r = Recurring("r1", "Sparplan", 5_000, 1, RepeatUnit.MONTH, day, "g", 0xFF000000, stockId = "ap", depotId = "tr")
        val d = Ops.bookRecurring(data().copy(recurring = listOf(r)), r, day, day)
        val l = Ledger(d, day)
        assertEquals(500_000L - 5_000, l.balance("g"))
        assertTrue(apple(d).shares > 12.5 + 0.268 && apple(d).shares < 12.5 + 0.269)
        assertEquals(TxKind.MOVE, d.txs[0].kind)
        assertEquals(TxKind.TRADE, d.txs[1].kind)
        // Nothing of it is spending or money in.
        assertEquals(0L, l.monthStats(YearMonth.from(day)).spentCents)
    }

    @Test fun tradeSurvivesSaveAndLoad() {
        val d = Stocks.sell(data(), "tr", "ap", 5.0, 93_100, 100, 50, day, now)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(d.txs.last().trade, back.txs.last().trade)
        assertEquals(apple(d).costCents, apple(back).costCents)
        val r = Recurring("r1", "Sparplan", 5_000, 1, RepeatUnit.MONTH, day, "g", 0xFF000000, stockId = "ap", depotId = "tr")
        val back2 = WalletJson.read(WalletJson.write(d.copy(recurring = listOf(r))), day)
        assertEquals("ap", back2.recurring[0].stockId); assertEquals("tr", back2.recurring[0].depotId)
    }
}
