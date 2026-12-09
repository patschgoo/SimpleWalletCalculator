package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Stock search and live prices: parsing Yahoo answers, German listings first, converting and overwriting prices. */
class StockQuotesTest {
    private val day = LocalDate.of(2026, 12, 10)

    @Test fun searchPutsGermanListingsFirstAndDropsNonStocks() {
        val json = """{"quotes":[
            {"symbol":"MSFT","shortname":"Microsoft Corporation","exchDisp":"NASDAQ","quoteType":"EQUITY"},
            {"symbol":"MSFT250117C00400000","shortname":"MSFT option","exchDisp":"OPR","quoteType":"OPTION"},
            {"symbol":"MSF.F","longname":"Microsoft Corporation","exchDisp":"Frankfurt","quoteType":"EQUITY"},
            {"symbol":"MSF.DE","longname":"Microsoft Corporation","exchDisp":"XETRA","quoteType":"EQUITY"},
            {"symbol":"MSFT","shortname":"dup","exchDisp":"NASDAQ","quoteType":"EQUITY"}]}"""
        val hits = StockQuotes.parseSearch(json)
        assertEquals(listOf("MSF.DE", "MSF.F", "MSFT"), hits.map { it.symbol })
        assertEquals("XETRA", hits[0].exchange)
        assertEquals("Microsoft Corporation", hits[0].name)
    }

    @Test fun chartReadsPriceAndTurnsPenceIntoPounds() {
        val q = StockQuotes.parseChart("""{"chart":{"result":[{"meta":{"symbol":"MSF.DE","currency":"EUR","regularMarketPrice":412.3,"regularMarketTime":1765400000}}]}}""")!!
        assertEquals(412.3, q.price, 1e-9); assertEquals("EUR", q.currency)
        val p = StockQuotes.parseChart("""{"chart":{"result":[{"meta":{"symbol":"VOD.L","currency":"GBp","regularMarketPrice":72.5}}]}}""")!!
        assertEquals("GBP", p.currency); assertEquals(0.725, p.price, 1e-9)
        assertNull(StockQuotes.parseChart("""{"chart":{"result":null,"error":{"code":"Not Found"}}}"""))
    }

    private fun depot(): WalletData {
        var d = WalletData.fresh(day)
        val a = Account("tr", "TradeRepublic", AccountKind.DEPOT, SavingsMode.NONE, stocks = listOf(
            Stock("s1", "Microsoft", 3.0, 41_000, symbol = "MSFT"),
            Stock("s2", "Allianz", 2.0, 25_750, symbol = "ALV.DE"),
            Stock("s3", "Own", 1.0, 1_000)))
        d = d.copy(accounts = listOf(a), settings = d.settings.copy(currency = "EUR", rates = mapOf("USD" to 1.10)))
        return d
    }

    @Test fun applyOverwritesTypedPricesAndConvertsDollars() {
        val d = StockQuotes.apply(depot(), mapOf(
            "MSFT" to Quote("MSFT", 478.10, "USD", 0),
            "ALV.DE" to Quote("ALV.DE", 262.85, "EUR", 0)), "2026-12-10T08:00")
        val s = d.accounts[0].stocks
        assertEquals(43_464L, s[0].priceCents) // 478,10 $ / 1,10
        assertEquals(26_285L, s[1].priceCents)
        assertEquals(1_000L, s[2].priceCents)
        assertEquals("2026-12-10T08:00", s[1].priceAt)
        assertNull(s[2].priceAt)
        assertEquals("2026-12-10T08:00", StockQuotes.lastUpdate(d.accounts[0]))
    }

    @Test fun withoutRateThePriceStaysAndTheRateIsAskedFor() {
        val d = depot()
        val q = Quote("X", 10.0, "CHF", 0)
        assertEquals(listOf("CHF"), StockQuotes.missingRates(d, listOf(q)))
        val after = StockQuotes.apply(d.copy(accounts = listOf(d.accounts[0].copy(stocks = listOf(Stock("s9", "X", 1.0, 500, symbol = "X"))))), mapOf("X" to q), "t")
        assertEquals(500L, after.accounts[0].stocks[0].priceCents)
    }

    @Test fun aPriceTypedAfterTheMorningUpdateStaysUntilANewerOne() {
        val d0 = depot()
        val typed = d0.copy(accounts = listOf(d0.accounts[0].copy(stocks = d0.accounts[0].stocks.map { if (it.id == "s2") it.copy(priceCents = 30_000, priceAt = "2026-12-10T09:30", priceTyped = true) else it })))
        val q = mapOf("ALV.DE" to Quote("ALV.DE", 262.85, "EUR", 0))
        assertEquals(30_000L, StockQuotes.apply(typed, q, "2026-12-10T08:00", onlyNewer = true).accounts[0].stocks[1].priceCents)
        val next = StockQuotes.apply(typed, q, "2026-12-11T08:00", onlyNewer = true).accounts[0].stocks[1]
        assertEquals(26_285L, next.priceCents); assertEquals(false, next.priceTyped)
        // Pulling by hand always overwrites.
        assertEquals(26_285L, StockQuotes.apply(typed, q, "2026-12-10T08:00").accounts[0].stocks[1].priceCents)
    }

    @Test fun stockLinkSurvivesSaveAndLoad() {
        val d = StockQuotes.apply(depot(), mapOf("ALV.DE" to Quote("ALV.DE", 262.85, "EUR", 0)), "2026-12-10T08:00")
        val back = WalletJson.read(WalletJson.write(d), day)
        val s = back.accounts[0].stocks
        assertEquals("ALV.DE", s[1].symbol); assertEquals("2026-12-10T08:00", s[1].priceAt); assertNull(s[2].symbol)
    }
}

/** + asks about an exchange rate that has grown old (Settings › Currency). */
class OldRateTest {
    private val today = LocalDate.of(2026, 12, 10)
    private fun d(typedAt: String?, months: Int = 1, live: Boolean = false) = WalletData.fresh(today).let {
        it.copy(settings = it.settings.copy(currency = "EUR", rates = mapOf("JPY" to 162.0), ratesTyped = typedAt?.let { t -> mapOf("JPY" to t) } ?: emptyMap(),
            ratesFetched = "2026-09-10T10:00", liveRates = live, rateOldMonths = months))
    }

    @Test fun typedThreeMonthsAgoIsOld() {
        assertEquals(LocalDate.of(2026, 9, 10), Ops.oldRateSince(d("2026-09-10T12:00"), "JPY", today))
        assertNull(Ops.oldRateSince(d("2026-09-10T12:00", months = 0), "JPY", today))
        assertNull(Ops.oldRateSince(d("2026-11-20T12:00"), "JPY", today))
        assertEquals(LocalDate.of(2026, 9, 10), Ops.oldRateSince(d("2026-09-10T12:00", months = 3), "JPY", today))
        assertNull(Ops.oldRateSince(d("2026-09-11T12:00", months = 3), "JPY", today))
    }

    @Test fun fetchedRatesOnlyCountWhileLiveDataIsOff() {
        assertEquals(LocalDate.of(2026, 9, 10), Ops.oldRateSince(d(null), "JPY", today))
        assertNull(Ops.oldRateSince(d(null, live = true), "JPY", today))
        assertNull(Ops.oldRateSince(d(null), "USD", today))
    }

    @Test fun keepingTheRateMakesItFreshAgain() {
        val kept = Ops.setRate(d("2026-09-10T12:00"), "JPY", 162.0, "2026-12-10T00:45")
        assertNull(Ops.oldRateSince(kept, "JPY", today))
        assertEquals(3, WalletJson.read(WalletJson.write(d("x", months = 3)), today).settings.rateOldMonths)
    }
}
