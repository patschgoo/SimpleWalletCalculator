package app.simplewallet.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyTest {
    @After fun back() { Money.currency = Currency.EUR }

    @Test fun symbolAfterForEveryCurrency() { // audit 4 pick 28A
        Money.currency = Currency.of("USD")
        assertEquals("12\u00A0$", Money.format(1200))
        assertEquals("−1.234,50\u00A0$", Money.format(-123_450))
        assertEquals("≈\u00A033.300\u00A0$", Money.format(3_328_456, Rounding.HUNDRED))
        Money.currency = Currency.of("CHF")
        assertEquals("12,50\u00A0CHF", Money.format(1250))
    }

    @Test fun yenHasNoCents() {
        Money.currency = Currency.of("JPY")
        assertEquals("1.235\u00A0¥", Money.format(123_456))
    }

    @Test fun unknownCodeFallsBackToEuro() {
        assertEquals("EUR", Currency.of("XXX").code)
    }

    @Test fun germanStyleForEveryCurrency() { // audit 4 pick 28A
        Money.currency = Currency.of("USD")
        assertEquals("1.234,50\u00A0$", Money.format(123_450))
        assertEquals(123_450L, Money.parse("1.234,50"))
        assertEquals(1_250L, Money.parse("12,5"))
        assertEquals("1.240,50", Money.localNum("1.240,50"))
        Money.currency = Currency.of("CHF")
        assertEquals("1.234,50\u00A0CHF", Money.format(123_450))
        Money.currency = Currency.EUR
        assertEquals("0,40\u00A0€", Money.format(40, Rounding.EURO)) // small amounts never 0
        assertEquals("−0,40\u00A0€", Money.format(-40, Rounding.TEN))
        assertEquals("12\u00A0€", Money.format(1234, Rounding.EURO))
    }

    @Test fun eachCurrencyHasUniquePieces() {
        Currency.ALL.forEach { c ->
            val all = c.bills + c.coins
            assertEquals(c.code, all.size, all.toSet().size)
        }
    }

    @Test fun foreignAmountsConvertWithRate() {
        assertEquals(1_852L, Money.convert(2_000, 1.08)) // $20 at 1 € = 1,08 $ -> 18,52 €
        assertEquals(null, Money.convert(2_000, 0.0))
        assertEquals(1.08, Money.parseRate("1,08")!!, 1e-9)
        assertEquals("20\u00A0$", Money.format(2_000, c = Currency.of("USD")))
    }

    @Test fun ratesAndCurrencyChoicesAreSaved() {
        val d = WalletData.fresh(java.time.LocalDate.of(2026, 12, 8))
        val s = d.settings.copy(multiCurrency = true, currencies = setOf("USD", "JPY"), liveRates = true, rates = mapOf("USD" to 1.08), ratesDate = "2026-12-08", lastForeign = "USD")
        val back = WalletJson.read(WalletJson.write(d.copy(settings = s)), java.time.LocalDate.of(2026, 12, 8)).settings
        assertEquals(s.currencies, back.currencies)
        assertEquals(s.rates, back.rates)
        assertEquals(true, back.multiCurrency && back.liveRates)
        assertEquals("USD", back.lastForeign)
    }
}
