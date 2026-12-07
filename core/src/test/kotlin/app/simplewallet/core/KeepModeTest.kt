package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class KeepModeTest {
    private val day = LocalDate.of(2026, 12, 7)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 1_000_000),
            Ops.SetupAccount("  ", AccountKind.CASH, SavingsMode.PART, 5_000)
        ),
        LimitMode.KEEP, 200_000
    )

    @Test fun setupReplacesAccounts() {
        assertFalse(WalletData.fresh(day).settings.setupDone)
        val d = setUp()
        assertTrue(d.settings.setupDone)
        assertEquals(listOf("Giro", "Tagesgeld"), d.accounts.map { it.name })
        assertEquals(d.accounts[0].id, d.settings.defaultAccountId)
        assertEquals(1_300_000L, Ledger(d, day).total)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertEquals(LimitMode.KEEP, back.settings.limitMode)
        assertEquals(200_000L, back.settings.keepCents)
        assertTrue(back.settings.setupDone)
    }

    @Test fun keepModeLimitIsWhatIsAboveTheFloor() {
        var d = setUp()
        val giro = d.accounts[0].id
        val m = YearMonth.from(day)
        assertEquals(100_000L, Ledger(d, day).monthStats(m).limitCents)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 30_000, "Lidl", giro, day)).first
        val st = Ledger(d, day).monthStats(m)
        assertEquals(30_000L, st.spentCents)
        assertEquals(70_000L, st.leftCents)
        // A recurring payment later this month is held back.
        d = Ops.addRecurring(d, Recurring("", "Insurance", 20_000, 1, RepeatUnit.MONTH, day.plusDays(10), giro, 0))
        assertEquals(50_000L, Ledger(d, day).monthStats(m).leftCents)
        // Spending past the floor is over budget.
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 60_000, "TV", giro, day)).first
        assertTrue(Ledger(d, day).monthStats(m).over)
    }

    @Test fun pastMonthUsesItsEndBalance() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Aldi", giro, day.minusMonths(1))).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 50_000, "Lohn", giro, day)).first
        val nov = Ledger(d, day).monthStats(YearMonth.from(day.minusMonths(1)))
        assertEquals(10_000L + 90_000L, nov.limitCents)
    }

    @Test fun creditCardComesOffItsAccount() {
        var d = Ops.finishSetup(
            WalletData.fresh(day),
            listOf(
                Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 200_000),
                Ops.SetupAccount("Konto 2", AccountKind.BANK, SavingsMode.WHOLE, 200_000),
                Ops.SetupAccount("Card", AccountKind.CARD, SavingsMode.PART, -50_000)
            ),
            LimitMode.KEEP, 0
        )
        val (k1, k2, card) = d.accounts.map { it.id }
        assertEquals(k1, d.accounts[2].payFromId)
        assertEquals(SavingsMode.NONE, d.accounts[2].savings)
        assertTrue(d.accounts[1].locked)
        var l = Ledger(d, day)
        assertEquals(150_000L, l.shown(k1))
        assertEquals(350_000L, l.total)
        assertEquals(150_000L, l.spendable)
        d = Ops.payCard(d, card, 30_000, day)
        l = Ledger(d, day)
        assertEquals(170_000L, l.balance(k1))
        assertEquals(-20_000L, l.balance(card))
        assertEquals(150_000L, l.shown(k1))
        assertEquals(350_000L, l.total)
        assertEquals(0L, l.monthStats(YearMonth.from(day)).spentCents)
        // Spending with the card is spending and lowers what you can spend.
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 10_000, "Amazon", card, day)).first
        assertEquals(10_000L, Ledger(d, day).monthStats(YearMonth.from(day)).spentCents)
        assertEquals(140_000L, Ledger(d, day).spendable)
        assertEquals(k2, d.accounts[1].id)
    }

    @Test fun cardPaysItselfOnItsDay() {
        var d = Ops.finishSetup(
            WalletData.fresh(day),
            listOf(Ops.SetupAccount("Konto 1", AccountKind.BANK, SavingsMode.PART, 200_000), Ops.SetupAccount("Card", AccountKind.CARD, SavingsMode.NONE, -50_000)),
            LimitMode.SPEND, 80_000
        )
        val card = d.accounts[1].id
        d = Ops.setPayDay(d, card, 1, day) // the 1st has passed: starts next month
        assertEquals(d, Ops.processCards(d, day))
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Late", card, LocalDate.of(2027, 1, 2))).first
        val jan = LocalDate.of(2027, 1, 3)
        d = Ops.processCards(d, jan)
        assertEquals(-5_000L, Ledger(d, jan).balance(card)) // paid what was owed on the 1st
        assertEquals(150_000L, Ledger(d, jan).balance(d.accounts[0].id))
        assertEquals(d, Ops.processCards(d, jan.plusDays(5)))
    }

    @Test fun incomeSplitAndTravelMode() {
        var d = setUp()
        val (giro, tg) = d.accounts.map { it.id }
        d = Ops.receive(d, Tx(0, TxKind.IN, 180_000, "Lohn", giro, day), 50_000, tg)
        var l = Ledger(d, day)
        assertEquals(430_000L, l.balance(giro))
        assertEquals(1_050_000L, l.balance(tg))
        assertEquals(430_000L - 200_000, l.monthStats(YearMonth.from(day)).limitCents)
        assertEquals(50_000L, d.settings.lastSaveCents)
        // Into the saved part of the same account.
        d = Ops.receive(d, Tx(0, TxKind.IN, 10_000, "Bonus", giro, day), 4_000, giro)
        assertEquals(4_000L, Ledger(d, day).savedPart(giro))
        assertEquals(436_000L, Ledger(d, day).spendable)
        // Travel: savings become spendable and the floor is ignored.
        d = Ops.setTravel(d, true).first
        l = Ledger(d, day)
        assertEquals(440_000L + 1_050_000L, l.monthStats(YearMonth.from(day)).leftCents)
        d = Ops.addTx(d, Tx(0, TxKind.MOVE, 100_000, "Trip", tg, day, toAccountId = giro)).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 500_000, "Trip", giro, day)).first
        val (off, used) = Ops.setTravel(d, false)
        assertFalse(off.settings.travelMode)
        assertEquals(100_000L, used)
        val back = WalletJson.read(WalletJson.write(d), day)
        assertTrue(back.settings.travelMode)
        assertEquals(d.accounts, back.accounts)
    }

    @Test fun recurringPaycheckWithSavings() {
        var d = setUp()
        val (giro, tg) = d.accounts.map { it.id }
        d = Ops.addRecurring(d, Recurring("", "Lohn", 180_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 15), giro, 0, income = true, saveCents = 30_000, saveTo = tg))
        d = Ops.addOwed(d, "Steuer", 20_000, giro, "", day, expected = null)
        val jan = LocalDate.of(2027, 1, 20)
        d = Ops.processRecurring(d, jan)
        val l = Ledger(d, jan)
        assertEquals(300_000L + 2 * 150_000L, l.balance(giro))
        assertEquals(1_000_000L + 2 * 30_000L, l.balance(tg))
        assertEquals(180_000L, l.monthStats(YearMonth.of(2027, 1)).incomeCents)
        assertEquals(0L, l.recurringPerMonth)
        assertEquals(180_000L, l.incomePerMonth)
        assertEquals(360_000L, l.paidSoFar(d.recurring[0]))
        val back = WalletJson.read(WalletJson.write(d), jan)
        assertEquals(d.recurring, back.recurring)
        assertEquals(d.owed, back.owed)
        assertEquals(0L, back.settings.lastSaveCents)
    }

    @Test fun futureEntriesWaitForTheirDay() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 39_500, "Autoversicherung", giro, LocalDate.of(2027, 1, 2))).first
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 5_000, "Kino", giro, LocalDate.of(2026, 12, 20))).first
        val l = Ledger(d, day)
        assertEquals(300_000L, l.balance(giro))
        assertEquals(0L, l.monthStats(YearMonth.from(day)).spentCents)
        assertEquals(2, l.scheduled.size)
        // Later this month is held back from what you can spend; next month is not.
        assertEquals(100_000L - 5_000, l.monthStats(YearMonth.from(day)).leftCents)
        val jan = Ledger(d, LocalDate.of(2027, 1, 2))
        assertEquals(300_000L - 39_500 - 5_000, jan.balance(giro))
        assertEquals(39_500L, jan.monthStats(YearMonth.of(2027, 1)).spentCents)
    }
}
