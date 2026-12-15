package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Crypto account (15 Dec picks 1C 2B 3A 4A 5A 6A 7A 8A 9A 10A 11A 12A 13A 14A). */
class CryptoTest {
    private val day = LocalDate.of(2026, 12, 10)

    private fun data(): WalletData {
        val d = WalletData.fresh(day)
        val bp = Account("bp", "Bitpanda", AccountKind.DEPOT, SavingsMode.NONE, openingCents = 100_000, crypto = true, stocks = listOf(
            Stock("btc", "Bitcoin", 0.0, 8_425_000, "BTC-EUR", coin = true, ticker = "BTC"),
            Stock("eth", "Ethereum", 0.0, 295_000, "cg:ethereum", coin = true, ticker = "ETH")))
        val hw = Account("hw", "Hardware wallet", AccountKind.DEPOT, SavingsMode.NONE, crypto = true, coinsOnly = true)
        val giro = Account("g", "Girokonto", AccountKind.BANK, SavingsMode.PART, openingCents = 500_000)
        return d.copy(accounts = listOf(giro, bp, hw), settings = d.settings.copy(currency = "EUR"))
    }

    private fun coin(d: WalletData, acct: String, id: String) = d.accounts.first { it.id == acct }.stocks.first { it.id == id }

    @Test fun cryptoAccountSurvivesSavingAndIsLocked() {
        val d = data()
        val back = WalletJson.read(WalletJson.write(d.copy(settings = d.settings.copy(cryptoMode = CryptoMode.TAP))), day)
        val bp = back.accounts.first { it.id == "bp" }
        assertTrue(bp.crypto); assertFalse(bp.coinsOnly)
        assertTrue(back.accounts.first { it.id == "hw" }.coinsOnly)
        assertTrue(bp.locked)
        assertEquals("coin", bp.icon)
        assertTrue(bp.stocks.first().coin)
        assertEquals("BTC", bp.stocks.first().ticker)
        assertEquals(CryptoMode.TAP, back.settings.cryptoMode)
    }

    @Test fun modeFollowsLiveDataUntilSet() {
        val d = data()
        assertEquals(CryptoMode.TAP, Crypto.mode(d))
        assertEquals(CryptoMode.AUTO, Crypto.mode(d.copy(settings = d.settings.copy(liveRates = true))))
        assertEquals(CryptoMode.OFF, Crypto.mode(d.copy(settings = d.settings.copy(liveRates = true, cryptoMode = CryptoMode.OFF))))
        // Typed: coins never go online; stocks keep following Live data.
        val off = d.copy(settings = d.settings.copy(liveRates = true, cryptoMode = CryptoMode.OFF))
        assertTrue(StockQuotes.autoSymbols(off).isEmpty())
        assertTrue(StockQuotes.coinSymbols(off).isEmpty())
        val auto = d.copy(settings = d.settings.copy(cryptoMode = CryptoMode.AUTO))
        assertEquals(listOf("BTC-EUR", "cg:ethereum"), StockQuotes.autoSymbols(auto))
    }

    @Test fun buyWithFeeInCoins() {
        val d = Crypto.buyFeeInCoins(data(), "bp", "btc", 0.01, 8_425_000, 0.00002, day, "2026-12-10T09:00")
        val s = coin(d, "bp", "btc")
        assertEquals(0.00998, s.shares, 1e-12)
        assertEquals(84_250L, s.costCents)
        val l = Ledger(d, day)
        assertEquals(100_000L - 84_250L, l.cashBalance("bp"))
        val t = d.txs.last()
        assertEquals(0.00002, t.trade!!.feeCoins, 1e-12)
        assertEquals(168L, t.trade!!.feeCents)
        // The fee's worth is spending (Fees & bank).
        assertEquals(168L, l.monthStats(YearMonth.from(day)).byCategory.first { it.category.id == "fees" }.spentCents)
    }

    @Test fun sendToOwnWalletKeepsCostAndFeeIsSpending() {
        var d = Stocks.buy(data(), "bp", "btc", 0.01, 8_000_000, 0, day.minusDays(5), "x")
        d = Crypto.send(d, "bp", "btc", 0.004, 0.00003, "hw", day, "Bitcoin")
        assertEquals(0.00597, coin(d, "bp", "btc").shares, 1e-12)
        val hw = d.accounts.first { it.id == "hw" }.stocks.single()
        assertTrue(hw.coin); assertEquals("BTC", hw.ticker)
        assertEquals(0.004, hw.shares, 1e-12)
        // 0.00403 of 0.01 BTC left (cost 80.000 € × 0.01 = 800 €): 322,40 €, 320 € of it went with the 0.004 that arrived.
        assertEquals(32_000L, hw.costCents)
        assertEquals(80_000L - 32_240L, coin(d, "bp", "btc").costCents)
        val l = Ledger(d, day)
        assertEquals(240L, l.monthStats(YearMonth.from(day)).byCategory.first { it.category.id == "fees" }.spentCents)
        // Deleting one entry undoes both.
        val out = d.txs.first { it.trade?.move == "send" }
        val back = Ops.deleteTx(d, out.id)
        assertEquals(0.01, coin(back, "bp", "btc").shares, 1e-12)
        assertEquals(0.0, back.accounts.first { it.id == "hw" }.stocks.single().shares, 1e-12)
        assertTrue(back.txs.none { it.trade?.move == "send" || it.trade?.move == "recv" })
        assertEquals(80_000L, coin(back, "bp", "btc").costCents)
    }

    @Test fun sendToSomeoneElseIsSpending() {
        var d = Stocks.buy(data(), "bp", "btc", 0.01, 8_425_000, 0, day, "x")
        d = Crypto.send(d, "bp", "btc", 0.001, 0.0, null, day, "Coffee for Anna")
        val l = Ledger(d, day)
        assertEquals(8_425L, l.monthStats(YearMonth.from(day)).byCategory.first { it.category.id == "gifts" }.spentCents)
        assertEquals(0.009, coin(d, "bp", "btc").shares, 1e-12)
    }

    @Test fun swapKeepsValueAndUndoes() {
        var d = Stocks.buy(data(), "bp", "btc", 0.01, 8_425_000, 0, day, "x")
        d = Crypto.swap(d, "bp", "btc", 0.01, "eth", 0.2856, 0.0005, day)
        assertEquals(0.0, coin(d, "bp", "btc").shares, 1e-12)
        assertEquals(0.2851, coin(d, "bp", "eth").shares, 1e-12)
        assertEquals(84_250L, coin(d, "bp", "eth").costCents)
        // Not spending except the fee.
        val m = Ledger(d, day).monthStats(YearMonth.from(day))
        assertTrue(m.byCategory.none { it.category.id == "gifts" && it.spentCents != 0L })
        val back = Ops.deleteTx(d, d.txs.last().id)
        assertEquals(0.01, coin(back, "bp", "btc").shares, 1e-12)
        assertEquals(0.0, coin(back, "bp", "eth").shares, 1e-12)
    }

    @Test fun rewardIsMoneyInAndAddsCoins() {
        val d = Crypto.reward(data(), "bp", "eth", 0.0021, 295_000, day, "Staking")
        assertEquals(0.0021, coin(d, "bp", "eth").shares, 1e-12)
        val l = Ledger(d, day)
        // Cash stays; the coins' worth counts as money in.
        assertEquals(100_000L, l.cashBalance("bp"))
        assertEquals(620L, Crypto.rewardsIn(d, 2026))
        val inTx = d.txs.first { it.kind == TxKind.IN }
        assertEquals(620L, inTx.amountCents)
        assertEquals(0.0021, Crypto.rewardCoins(d, inTx), 1e-12)
        val back = Ops.deleteTx(d, inTx.id)
        assertEquals(0.0, coin(back, "bp", "eth").shares, 1e-12)
        assertTrue(back.txs.isEmpty())
    }

    @Test fun oneYearRuleFirstInFirstOut() {
        var d = Stocks.buy(data(), "bp", "btc", 0.03, 6_420_000, 0, LocalDate.of(2025, 3, 14), "x")
        d = Stocks.buy(d, "bp", "btc", 0.01, 8_190_000, 0, LocalDate.of(2026, 12, 3), "x")
        // Moving to your own wallet isn't selling.
        d = Crypto.send(d, "bp", "btc", 0.02, 0.0, "hw", LocalDate.of(2026, 12, 5), "Bitcoin")
        val tax = Crypto.coinTax(d, "btc")
        assertEquals(0.03, tax.freeNow(day), 1e-12)
        assertEquals(LocalDate.of(2027, 12, 4), tax.coming(day).single().freeFrom)
        assertEquals(0L, Crypto.taxableGains(d, 2026))
        // Selling 0,035: the 0,03 from 2025 are tax-free, 0,005 of the December buy are taxable.
        d = Stocks.sell(d, "bp", "btc", 0.02, Math.round(0.02 * 8_500_000), 0, 0, day, "x")
        val hwCoin = d.accounts.first { it.id == "hw" }.stocks.single()
        d = Ops.upsertStock(d, "hw", hwCoin.copy(priceCents = 8_425_000))
        d = Crypto.send(d, "hw", hwCoin.id, 0.015, 0.0, null, day, "Gift")
        // The gift is worth 84.250 € a coin today.
        val g = Crypto.taxableGains(d, 2026)
        assertEquals(Math.round(0.005 * (8_425_000 - 8_190_000).toDouble()), g)
        assertTrue(Crypto.germanRules(d.settings.copy(country = "DE")))
        assertFalse(Crypto.germanRules(d.settings.copy(country = "FR")))
    }

    @Test fun alertsGoOffOnceAndChangeIsWeighted() {
        var d = data()
        d = Ops.upsertStock(d, "bp", coin(d, "bp", "btc").copy(shares = 0.01, alertAbove = 9_000_000, change24 = -2.0))
        d = Ops.upsertStock(d, "bp", coin(d, "bp", "eth").copy(shares = 1.0, change24 = 1.0))
        assertTrue(Crypto.alerts(d).isEmpty())
        d = Ops.upsertStock(d, "bp", coin(d, "bp", "btc").copy(priceCents = 9_041_200))
        val fired = Crypto.alerts(d)
        assertEquals(1, fired.size); assertTrue(fired[0].up)
        d = Crypto.clearAlerts(d, fired)
        assertTrue(Crypto.alerts(d).isEmpty())
        val a = d.accounts.first { it.id == "bp" }
        val ch = Crypto.change24(a)!!
        assertEquals((904.12 * -2.0 + 2_950.0 * 1.0) / (904.12 + 2_950.0), ch, 1e-6)
    }

    @Test fun planBuysCoinsToEightDecimals() {
        val d0 = data()
        val r = Recurring("r1", "Bitcoin plan", 2_500, 1, RepeatUnit.WEEK, day, "g", 0xFF000000, stockId = "btc", depotId = "bp")
        val d = Stocks.bookPlan(d0.copy(recurring = listOf(r)), r, day)
        assertEquals(Math.floor(2_500.0 / 8_425_000 * 1e8) / 1e8, coin(d, "bp", "btc").shares, 1e-12)
    }

    @Test fun parsesCoinGeckoAndYahooCoins() {
        val hits = StockQuotes.parseGeckoSearch("""{"coins":[{"id":"bitcoin-cash","name":"Bitcoin Cash","symbol":"BCH","market_cap_rank":18},{"id":"bitcoin","name":"Bitcoin","symbol":"BTC","market_cap_rank":1}]}""")
        assertEquals("cg:bitcoin", hits[0].symbol); assertEquals("BTC", hits[0].ticker); assertTrue(hits[0].coin)
        val q = StockQuotes.parseGeckoPrices("""{"bitcoin":{"eur":84250.5,"eur_24h_change":-1.8,"last_updated_at":1765790000}}""", "EUR")
        assertEquals(84250.5, q["cg:bitcoin"]!!.price, 1e-9)
        assertEquals(-1.8, q["cg:bitcoin"]!!.change24!!, 1e-9)
        val y = StockQuotes.parseSearch("""{"quotes":[{"symbol":"BTC-USD","shortname":"Bitcoin USD","quoteType":"CRYPTOCURRENCY","exchange":"CCC"}]}""")
        assertEquals("Bitcoin", y.single().name); assertEquals("BTC", y.single().ticker)
        assertEquals("BTC-EUR", StockQuotes.coinIn("BTC-USD", "EUR"))
        assertNull(StockQuotes.coinIn("BTC-EUR", "EUR"))
        assertTrue(StockQuotes.chartPath("BTC-EUR").contains("interval=1d"))
        val chart = StockQuotes.parseChart("""{"chart":{"result":[{"meta":{"symbol":"BTC-EUR","currency":"EUR","regularMarketPrice":82000,"regularMarketTime":1},"indicators":{"quote":[{"close":[80000,null,80000,82000]}]}}]}}""")
        assertNotNull(chart); assertEquals(2.5, chart!!.change24!!, 1e-9)
    }
}
