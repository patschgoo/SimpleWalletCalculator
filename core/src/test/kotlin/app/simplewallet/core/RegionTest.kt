package app.simplewallet.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** Working outside Germany (15 Dec picks 1A-7B): country, tax helpers, number style, currency, week and clock. */
class RegionTest {
    private val day = LocalDate.of(2026, 12, 15) // a Tuesday

    @After fun reset() {
        Region.phone = Locale.GERMANY; Region.phone24 = true
        Region.apply(Settings())
        Region.phone = Locale.getDefault()
    }

    @Test fun countryFollowsPhoneUntilChosen() {
        Region.phone = Locale.FRANCE
        assertEquals("FR", Region.country(Settings()))
        assertFalse(Region.germanRules(Settings(currency = "EUR")))
        assertTrue(Region.germanRules(Settings(country = "DE")))
        Region.phone = Locale.GERMANY
        assertTrue(Region.germanRules(Settings()))
        assertFalse(Region.germanRules(Settings(country = "AT")))
    }

    @Test fun allowanceOnlyInGermany() {
        val d0 = WalletData.fresh(day)
        val depot = Account(id = "tr", name = "Depot", kind = AccountKind.DEPOT)
        val de = d0.copy(accounts = listOf(depot), settings = d0.settings.copy(currency = "EUR", country = "DE"))
        assertEquals(100_000L, Stocks.allowance(de, depot))
        val fr = de.copy(settings = de.settings.copy(country = "FR"))
        assertEquals(0L, Stocks.allowance(fr, depot))
        // Their own amount works anywhere.
        assertEquals(30_500L, Stocks.allowance(fr, depot.copy(allowanceCents = 30_500)))
    }

    @Test fun numberStyles() {
        Region.apply(Settings(currency = "USD", numStyle = "en"))
        assertEquals("$1,240.50", Money.format(124050))
        assertEquals(124050L, Money.parse("1,240.50"))
        Region.apply(Settings(currency = "USD", numStyle = "de"))
        assertEquals("1.240,50 $", Money.format(124050))
        Region.apply(Settings(currency = "EUR", numStyle = "space"))
        assertEquals("1 240,50 €", Money.format(124050))
        assertEquals(124050L, Money.parse("1 240,50"))
        Region.apply(Settings(currency = "EUR", numStyle = "en"))
        assertEquals("1,240.50 €", Money.format(124050))
    }

    @Test fun styleAndCurrencyFromPhone() {
        assertEquals("en", Region.styleOf(Locale.US))
        assertEquals("de", Region.styleOf(Locale.GERMANY))
        assertEquals("space", Region.styleOf(Locale.FRANCE))
        assertEquals("USD", Region.phoneCurrency(Locale.US))
        assertEquals("GBP", Region.phoneCurrency(Locale.UK))
        assertEquals("EUR", Region.phoneCurrency(Locale.GERMANY))
        assertEquals("EUR", Region.phoneCurrency(Locale.ENGLISH)) // no region: euro
        Region.phone = Locale.US
        assertEquals("en", Region.numStyle(Settings()))
    }

    @Test fun weekStartAndClock() {
        Region.phone = Locale.US; Region.phone24 = false
        Region.apply(Settings())
        assertEquals(DayOfWeek.SUNDAY, Region.firstDay)
        assertEquals(LocalDate.of(2026, 12, 13), Region.weekOf(day))
        assertEquals("3:40 PM", Region.time(LocalTime.of(15, 40)))
        assertEquals("12:05 AM", Region.time(LocalTime.of(0, 5)))
        Region.apply(Settings(weekStart = "mon", clock24 = true))
        assertEquals(LocalDate.of(2026, 12, 14), Region.weekOf(day))
        assertEquals("09:05", Region.time(LocalTime.of(9, 5)))
        assertEquals(LocalDate.of(2026, 12, 14), MoneyCalendar(Ledger(WalletData.fresh(day))).weekStart(day))
    }

    @Test fun settingsSurviveSaving() {
        val d0 = WalletData.fresh(day)
        val d = d0.copy(settings = d0.settings.copy(country = "FR", numStyle = "space", weekStart = "sun", clock24 = false))
        val back = WalletJson.read(WalletJson.write(d), day).settings
        assertEquals("FR", back.country); assertEquals("space", back.numStyle); assertEquals("sun", back.weekStart); assertEquals(false, back.clock24)
        val plain = WalletJson.read(WalletJson.write(d0), day).settings
        assertEquals(null, plain.country); assertEquals(null, plain.numStyle); assertEquals(null, plain.weekStart); assertEquals(null, plain.clock24)
    }
}
