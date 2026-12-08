package app.simplewallet.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyTest {
    @After fun back() { Money.currency = Currency.EUR }

    @Test fun symbolBeforeOrAfter() {
        Money.currency = Currency.of("USD")
        assertEquals("$12", Money.format(1200))
        assertEquals("−$1.234,50", Money.format(-123_450))
        assertEquals("≈ $33.300", Money.format(3_328_456, Rounding.HUNDRED))
        Money.currency = Currency.of("CHF")
        assertEquals("12,50 CHF", Money.format(1250))
    }

    @Test fun yenHasNoCents() {
        Money.currency = Currency.of("JPY")
        assertEquals("¥1.235", Money.format(123_456))
    }

    @Test fun unknownCodeFallsBackToEuro() {
        assertEquals("EUR", Currency.of("XXX").code)
    }
}
