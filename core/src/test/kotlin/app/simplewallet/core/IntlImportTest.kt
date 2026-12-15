package app.simplewallet.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Bank notifications, bank files, shop words and stock search outside Germany (15 Dec picks 8A-11A). */
class IntlImportTest {
    private val day = LocalDate.of(2026, 12, 15)

    @After fun reset() { Region.phone = Locale.GERMANY; Region.apply(Settings()) }

    @Test fun notificationsInAnyCurrency() {
        val uk = BankNotif.parse("co.uk.getmondo", "Tesco", "You spent £23.40 at Tesco", day, main = "GBP")!!
        assertEquals(-2340L, uk.cents); assertNull(uk.cur); assertEquals("Monzo", uk.app)
        val us = BankNotif.parse("com.chase.sig.android", "Chase", "A $1,240.50 deposit was credited to your account", day, main = "USD")!!
        assertEquals(124050L, us.cents)
        // German apps keep working (note on pick 8A).
        assertEquals(-1299L, BankNotif.parse("de.dkb.portalapp", "Zahlung", "12,99 € bei Rewe", day, main = "EUR")!!.cents)
        // A pound payment for a euro user is marked as pounds and converted with the saved rate.
        val trip = BankNotif.parse("com.revolut.revolut", "Pret", "Paid £10.00 at Pret", day, main = "EUR")!!
        assertEquals("GBP", trip.cur)
        val d0 = WalletData.fresh(day)
        val d = d0.copy(settings = d0.settings.copy(currency = "EUR", rates = mapOf("GBP" to 0.8)))
        val tx = BankNotif.toTx(d, trip, "acc1")
        assertEquals(1250L, tx.amountCents); assertEquals("GBP", tx.fx?.code); assertEquals(1000L, tx.fx?.cents)
        // An app the user added.
        assertNotNull(BankNotif.parse("com.example.mybank", "My Bank", "Card payment 8,50 € at Café", day, appName = "My Bank", main = "EUR"))
        assertNull(BankNotif.parse("com.example.mybank", "My Bank", "Card payment 8,50 €", day, main = "EUR"))
        // Saved and read back with its currency.
        assertEquals("GBP", BankNotif.read(BankNotif.write(listOf(trip))).single().cur)
    }

    @Test fun unknownCsvGetsAColumnGuess() {
        val csv = "Posting Date,Description,Amount,Type,Balance\n12/01/2026,KROGER #123,-54.20,DEBIT,1000.00\n12/03/2026,PAYROLL ACME,1500.00,CREDIT,2500.00\n12/14/2026,SHELL OIL,-40.00,DEBIT,2460.00\n"
        // Known header words now ("posting date", "amount", "description"): read straight away, month first.
        val r = BankCsv.parse(csv)
        assertEquals(3, r.lines.size)
        assertEquals(LocalDate.of(2026, 12, 14), r.lines[2].date)
        assertEquals(-5420L, r.lines[0].cents)
        // Headers the app doesn't know: a guess for the user, then reading with the picked columns.
        val odd = "Dia;Texto;Valor\n01-12-2026;Mercadona;-23,40\n02-12-2026;Nomina;1500,00\n"
        val g = BankCsv.parse(odd)
        assertTrue(g.lines.isEmpty())
        val c = g.guess!!
        assertEquals(0, c.date); assertEquals(2, c.amount); assertEquals(1, c.name)
        assertEquals(listOf("Dia", "Texto", "Valor"), g.headers)
        val read = BankCsv.parse(odd, c)
        assertEquals(2, read.lines.size); assertEquals("Mercadona", read.lines[0].name); assertEquals(-2340L, read.lines[0].cents)
    }

    @Test fun monthFirstOnlyWhenTheFileSaysSo() {
        assertTrue(BankCsv.monthFirst(listOf("12/31/2026")))
        assertEquals(false, BankCsv.monthFirst(listOf("31/12/2026")))
        Region.phone = Locale.US
        assertTrue(BankCsv.monthFirst(listOf("01/02/2026")))
        Region.phone = Locale.UK
        assertEquals(false, BankCsv.monthFirst(listOf("01/02/2026")))
    }

    @Test fun shopsOutsideGermany() {
        val ids = Cats.guessIds(WalletData.fresh(day), received = false)
        assertEquals("groc", Recognition.guess("Kroger", emptyMap(), ids)?.categoryId)
        assertEquals("groc", Recognition.guess("Mercadona", emptyMap(), ids)?.categoryId)
        assertEquals("groc", Recognition.guess("Carrefour Market", emptyMap(), ids)?.categoryId)
        assertEquals("fuel", Recognition.guess("Repsol", emptyMap(), ids)?.categoryId)
        assertEquals("groc", Recognition.guess("Lidl", emptyMap(), ids)?.categoryId)
    }

    @Test fun ownCountrysExchangesFirst() {
        val hits = listOf(StockHit("APC.DE", "Apple", "XETRA", "EQUITY", ""), StockHit("AAPL", "Apple", "NMS", "EQUITY", ""), StockHit("APC.F", "Apple", "FRA", "EQUITY", ""))
        fun order(c: String) = hits.withIndex().sortedWith(compareBy({ StockQuotes.rank(it.value, c) }, { it.index })).map { it.value.symbol }
        assertEquals("AAPL", order("US").first())
        assertEquals("APC.DE", order("DE").first())
        assertEquals("APC.DE", order("").first())
    }
}
