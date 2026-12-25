package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MoneyTest {
    @Test fun formatsGerman() {
        assertEquals("12.277\u00A0€", Money.format(1_227_700))
        assertEquals("12,49\u00A0€", Money.format(1249))
        assertEquals("−8\u00A0€", Money.format(-800))
        assertEquals("0\u00A0€", Money.format(0))
        assertEquals("1.000.000,05\u00A0€", Money.format(100_000_005))
    }

    @Test fun rounding() {
        assertEquals("12\u00A0€", Money.format(1249, Rounding.EURO))
        assertEquals("≈\u00A033.300\u00A0€", Money.format(3_328_456, Rounding.HUNDRED))
        assertEquals("≈\u00A033.280\u00A0€", Money.format(3_328_456, Rounding.TEN))
        assertEquals("38\u00A0€", Money.format(3_800, Rounding.HUNDRED))
        assertEquals("900\u00A0€", Money.format(90_000, Rounding.HUNDRED))
        assertEquals("1.200\u00A0€", Money.format(120_000, Rounding.HUNDRED))
        assertEquals("≈\u00A0−1.200\u00A0€", Money.format(-123_000, Rounding.HUNDRED))
    }

    @Test fun parsesAndPresses() {
        assertEquals(1250L, Money.parse("12,5"))
        assertEquals(1205L, Money.parse("12,05"))
        assertEquals(1200L, Money.parse("12"))
        assertNull(Money.parse(""))
        assertNull(Money.parse("1,234"))
        var s = ""
        "12,345".forEach { s = Money.press(s, it) }
        assertEquals("12,34", s)
        assertEquals("0,", Money.press("", ','))
        assertEquals("12,50", Money.toInput(1250))
        assertEquals("12,05", Money.toInput(1205))
    }
}

class RecognitionTest {
    private val ids = Defaults.categories.filter { it.onSpent && !it.isIncome }.map { it.id }.toSet()
    private fun g(t: String) = Recognition.guess(t, emptyMap(), ids)?.categoryId

    @Test fun germanAndEnglish() {
        assertEquals("fuel", g("tanken"))
        assertEquals("fuel", g("Getankt bei Aral"))
        assertEquals("groc", g("Lidl"))
        assertEquals("groc", g("ALDI Süd"))
        assertEquals("shop", g("Amazon"))
        assertEquals("shop", g("PayPal"))
        assertEquals("eat", g("Döner mit Max"))
        assertEquals("eat", g("Bäcker"))
        assertEquals("clothes", g("H&M Jacke"))
        assertEquals("subs", g("Apple Music"))
        assertEquals("eat", g("Starbucks coffee"))
        assertNull(g("random thing"))
    }

    @Test fun learnsCorrections() {
        var d = WalletData.fresh(LocalDate.of(2026, 12, 7))
        d = Ops.learn(d, "Penny", "other")
        assertEquals("other", Recognition.guess("Penny", d.learned, ids)?.categoryId)
        assertTrue(Recognition.guess("Penny", d.learned, ids)!!.learned)
        // Choosing the built-in answer again forgets the correction.
        d = Ops.learn(d, "Penny", "groc")
        assertTrue(d.learned.isEmpty())
    }
}

class LedgerTest {
    private val day = LocalDate.of(2026, 12, 7)

    private fun base(): WalletData {
        val d = WalletData.fresh(day)
        return d.copy(accounts = d.accounts.map {
            when (it.id) {
                "k1" -> it.copy(openingCents = 1_124_000, openingSavedCents = 1_000_000)
                "k2" -> it.copy(openingCents = 991_000)
                "cash" -> it.copy(openingCents = 3_800)
                "tr" -> it.copy(openingCents = 144_200, stocks = listOf(Stock("msft", "Microsoft", 3.0, 24_536)))
                else -> it
            }
        })
    }

    @Test fun balancesAndSavings() {
        val l = Ledger(base())
        assertEquals(144_200L + 73_608L, l.balance("tr"))
        assertEquals(1_000_000L + 991_000L, l.savingsTotal)
        assertEquals(124_000L, l.free("k1"))
        assertEquals(1_124_000L + 991_000 + 3_800 + 217_808, l.total)
    }

    @Test fun spendingMovesAndBudget() {
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 4_700, "Amazon", "k1", day, "shop")).first
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 20_000, "", "k1", day, toAccountId = "k2")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 180_000, "Lohn", "k1", day, "income")).first
        val l = Ledger(d)
        val s = l.monthStats(YearMonth.of(2026, 12))
        assertEquals(4_700L, s.spentCents)
        assertEquals(20_000L, s.savedCents)
        assertEquals(180_000L, s.incomeCents)
        assertEquals(1_124_000L - 4_700 - 20_000 + 180_000, l.balance("k1"))
        assertEquals(1_011_000L, l.balance("k2"))
    }

    @Test fun lendingIsNotSpending() {
        var d = Ops.lend(base(), "Hans", 59_000, "k1", day)
        val l = Ledger(d)
        assertEquals(0L, l.monthStats(YearMonth.of(2026, 12)).spentCents)
        assertEquals(1_124_000L - 59_000, l.balance("k1"))
        assertEquals(1, d.owed.size)
        assertTrue(d.owed[0].lent)
        d = Ops.settleOwed(d, d.owed[0].id, day.plusDays(3))
        assertEquals(1_124_000L, Ledger(d, day.plusDays(3)).balance("k1"))
        assertEquals(0L, Ledger(d, day.plusDays(3)).monthStats(YearMonth.of(2026, 12)).incomeCents)
        d = Ops.unsettleOwed(d, d.owed[0].id)
        assertEquals(1_124_000L - 59_000, Ledger(d).balance("k1"))
        // Deleting the lend entry removes the owed entry too.
        val lendId = d.txs.first { it.kind == TxKind.LEND }.id
        d = Ops.deleteTx(d, lendId)
        assertTrue(d.owed.isEmpty())
        assertEquals(1_124_000L, Ledger(d).balance("k1"))
    }

    @Test fun recurringBooksOnItsDates() {
        var d = base()
        d = Ops.addRecurring(d, Recurring("", "Sim.de", 1_299, 1, RepeatUnit.MONTH, LocalDate.of(2026, 1, 31), "k1", 0xFF7FCBC2))
        d = Ops.processRecurring(d, LocalDate.of(2026, 4, 30))
        val bills = d.txs.filter { it.kind == TxKind.BILL }
        assertEquals(listOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30)), bills.map { it.date })
        assertEquals(LocalDate.of(2026, 5, 31), d.recurring[0].nextDate)
        // Running again books nothing twice.
        assertEquals(d, Ops.processRecurring(d, LocalDate.of(2026, 4, 30)))
        // Bills are not spending.
        assertEquals(0L, Ledger(d).monthStats(YearMonth.of(2026, 3)).spentCents)
        assertEquals(1_299L * 4, Ledger(d).paidSoFar(d.recurring[0]))
    }

    @Test fun putAsideAndCorrection() {
        var d = Ops.putAside(base(), "k1", 50_000, day)
        assertEquals(1_050_000L, Ledger(d).savedPart("k1"))
        assertEquals(1_124_000L, Ledger(d).balance("k1"))
        d = Ops.setBalance(d, "cash", 2_000, day)
        assertEquals(2_000L, Ledger(d).balance("cash"))
        // For a depot the typed amount is the cash; the stocks keep their value.
        d = Ops.setBalance(d, "tr", 300_000, day)
        assertEquals(300_000L, Ledger(d).cashBalance("tr"))
        assertEquals(373_608L, Ledger(d).balance("tr"))
    }

    @Test fun wrapUpAfterMonthChange() {
        var d = base()
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 40_000, "Rewe", "k1", day, "groc")).first
        assertNull(Ops.pendingWrapUp(d, day))
        val w = Ops.pendingWrapUp(d, LocalDate.of(2027, 1, 2))
        assertNotNull(w)
        assertEquals(60_000L, w!!.leftover)
        d = Ops.dismissWrapUp(d, LocalDate.of(2027, 1, 2))
        assertNull(Ops.pendingWrapUp(d, LocalDate.of(2027, 1, 2)))
    }

    @Test fun jsonRoundTrip() {
        var d = base()
        d = Ops.lend(d, "Hans", 59_000, "k1", day)
        d = Ops.addPlanned(d, "Something for Papa", 28_000, "k1", null)
        d = Ops.addRecurring(d, Recurring("", "Strato", 600, 1, RepeatUnit.MONTH, day, "k1", 0xFFFFFFFF, "note"))
        d = Ops.toggleHidden(d, "o:" + d.owed[0].id)
        d = Ops.learn(d, "Penny", "other")
        d = d.copy(settings = d.settings.copy(roundBig = Rounding.HUNDRED, homeShows = HomeShows.TOTAL))
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(d, back)
    }

    @Test fun deleteCategoryMovesEntries() {
        var d = Ops.addTx(base(), Tx(0, TxKind.OUT, 1_000, "Steam", "k1", day, "games")).first
        d = Ops.deleteCategory(d, "games")
        assertEquals("other", d.txs[0].categoryId)
        assertFalse(d.categories.any { it.id == "games" })
    }
}
