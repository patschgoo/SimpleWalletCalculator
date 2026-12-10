package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Free vs. set aside (mockups 03 A, 05 A): goal money stays in its account; Set aside never takes more than is free. */
class SetAsideTest {
    private val day = LocalDate.of(2026, 12, 8)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000)
        ),
        LimitMode.SPEND, 100_000
    )

    @Test fun oldGoalMoneyComesBackIntoItsAccountAsSetAside() {
        // Data as older versions wrote it: GOAL entries took the money out of Giro (300.000 - 50.000 - 30.000 + 10.000).
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Ops.putAside(d, giro, 100_000, day)
        d = Goals.add(d, "Laptop", 100_000, null, null, 0)
        d = Goals.add(d, "Every month", 50_000, null, null, 0, monthly = true)
        val laptop = d.goals[0].id
        val monthly = d.goals[1].id
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, 50_000, "Laptop", giro, day, sourceId = laptop)).first
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, 30_000, "Every month", giro, day, sourceId = monthly)).first
        d = Ops.addTx(d, Tx(0, TxKind.GOAL, -10_000, "Laptop", giro, day, sourceId = laptop)).first
        // Old model: total = accounts minus goal money, free = old balance minus saved part.
        val oldGoal = 70_000L
        val oldTotal = 300_000L + 820_000L - oldGoal
        val oldFree = 300_000L - oldGoal - 100_000L
        // Also an old contradiction: Tagesgeld "All savings" but counted for spending.
        d = d.copy(accounts = d.accounts.map { if (it.id == tg) it.copy(locked = false) else it })
        val read = WalletJson.read(WalletJson.write(d), day)
        val l = Ledger(read, day)
        assertEquals(oldTotal + oldGoal, l.total)
        assertEquals(300_000L, l.balance(giro))
        assertEquals(oldGoal, l.goalIn(giro))
        assertEquals(100_000L, l.savedPart(giro))
        assertEquals(170_000L, l.savingsOf(giro))
        // Spendable money is what it was: free money only.
        assertEquals(oldFree, l.free(giro))
        assertEquals(40_000L, Goals.held(l, read.goals[0]))
        assertEquals(30_000L, Goals.held(l, read.goals[1]))
        // The lock decided spending, so it wins: Tagesgeld is now Everyday (all of it free).
        val t = read.accounts.first { it.id == tg }
        assertEquals(SavingsMode.PART, t.savings)
        assertEquals(false, t.locked)
        // Running the migration again changes nothing.
        assertEquals(read, Saving.migrate(read))
    }

    @Test fun lockedPartAccountBecomesSavings() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = d.copy(accounts = d.accounts.map { if (it.id == giro) it.copy(locked = true) else it })
        val a = Saving.migrate(d).accounts.first { it.id == giro }
        assertEquals(SavingsMode.WHOLE, a.savings)
        assertEquals(true, a.locked)
        val back = Saving.setSavings(Saving.migrate(d), giro, false).accounts.first { it.id == giro }
        assertEquals(SavingsMode.PART, back.savings)
        assertEquals(false, back.locked)
    }

    @Test fun setAsideIsCappedToFreeMoney() {
        // Mockup 05: Giro has 3.000, 2.500 of it set aside; 4.000 typed → only the free 500 go in.
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Ops.putAside(d, giro, 250_000, day)
        d = Goals.add(d, "New laptop", 500_000, null, null, 0)
        val g = d.goals[0].id
        val l0 = Ledger(d, day)
        assertEquals(50_000L, Goals.canGive(l0, giro))
        assertEquals(820_000L, Goals.canGive(l0, tg))
        assertEquals(50_000L, Goals.maxPutIn(d, g, giro, day))
        assertEquals(50_000L, Goals.capPutIn(d, g, 400_000, giro, day))
        assertEquals(30_000L, Goals.capPutIn(d, g, 30_000, giro, day))
        assertEquals(0L, Goals.capPutIn(d, g, 400_000, null, day))
        d = Goals.putIn(d, g, 400_000, giro, day)
        val l = Ledger(d, day)
        assertEquals(50_000L, Goals.held(l, d.goals[0]))
        assertEquals(300_000L, l.balance(giro))
        assertEquals(250_000L, l.savedPart(giro))
        assertEquals(0L, l.free(giro))
        assertEquals(0L, Goals.canGive(l, giro))
        // Nothing more can go in from Giro; a savings account gives from what isn't in a goal yet.
        assertEquals(d, Goals.putIn(d, g, 1_000, giro, day))
        d = Goals.putIn(d, g, 500_000, tg, day)
        val l2 = Ledger(d, day)
        assertEquals(500_000L, Goals.held(l2, d.goals[0]))
        assertEquals(820_000L, l2.balance(tg))
        assertEquals(370_000L, Goals.canGive(l2, tg))
        assertEquals(300_000L + 820_000L, l2.total)
    }

    @Test fun paydayFillingNeverOverdraws() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 290_000, "Rent", giro, day, categoryId = "other")).first
        d = Goals.add(d, "Phone", 90_000, null, null, 0)
        d = Goals.setPayday(d, d.goals[0].id, 50_000, null, giro)
        d = Ops.addTx(d, Tx(0, TxKind.IN, 20_000, "Pay", giro, day, categoryId = MoneyIn.SALARY)).first
        val (d2, _) = Goals.automatic(d, day)
        val l = Ledger(d2, day)
        // Giro had 30.000 free: only that goes in, Giro never goes below what it has.
        assertEquals(30_000L, Goals.held(l, d2.goals[0]))
        assertEquals(0L, l.free(giro))
        assertEquals(30_000L, l.balance(giro))
    }

    @Test fun correctBalanceCountsGoalMoneyOnce() {
        // Mockup 13: bank shows 953,80; the app has 1.000 in Giro, 300 of it in a goal.
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.setBalance(d, giro, 100_000, day)
        d = Goals.add(d, "New laptop", 100_000, null, null, 0)
        d = Goals.putIn(d, d.goals[0].id, 30_000, giro, day)
        assertEquals(0L, Ops.balanceGap(d, giro, 100_000))
        assertEquals(d, Ops.setBalance(d, giro, 100_000, day))
        assertEquals(-4_620L, Ops.balanceGap(d, giro, 95_380))
        d = Ops.correctBalance(d, giro, 95_380, day, asEntry = true)
        val l = Ledger(d, day)
        assertEquals(95_380L, l.balance(giro))
        assertEquals(30_000L, Goals.held(l, d.goals[0]))
        assertEquals(65_380L, l.free(giro))
        assertEquals(4_620L, l.monthStats(java.time.YearMonth.from(day)).spentCents)
    }

    @Test fun releaseOfASavingsAccountGoalIsCapped() {
        var d = setUp()
        val giro = d.accounts[0].id
        val tg = d.accounts[1].id
        d = Goals.add(d, "Tagesgeld 10.000", 1_000_000, null, tg, 0)
        val g = d.goals[0]
        assertEquals(820_000L, Goals.maxTakeOut(Ledger(d, day), g))
        d = Goals.takeOut(d, g.id, 900_000, giro, day)
        val l = Ledger(d, day)
        assertEquals(0L, l.balance(tg))
        assertEquals(1_120_000L, l.balance(giro))
    }

    @Test fun backupWithoutHistoryKeepsGoalMoney() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.putAside(d, giro, 20_000, LocalDate.of(2026, 11, 2))
        d = Goals.add(d, "Phone", 90_000, null, null, 0)
        d = Goals.add(d, "Every month", 50_000, null, null, 0, monthly = true)
        d = Goals.putIn(d, d.goals[0].id, 60_000, giro, LocalDate.of(2026, 11, 20))
        d = Goals.takeOut(d, d.goals[0].id, 10_000, null, LocalDate.of(2026, 11, 21))
        d = Goals.putIn(d, d.goals[1].id, 10_000, giro, LocalDate.of(2026, 12, 2))
        val before = Ledger(d, day)
        for (keepMonth in listOf(true, false)) {
            val r = WalletJson.read(WalletJson.write(Backup.withoutHistory(d, day, keepMonth = keepMonth)), day)
            val l = Ledger(r, day)
            assertEquals(before.total, l.total)
            assertEquals(before.free(giro), l.free(giro))
            assertEquals(before.savedPart(giro), l.savedPart(giro))
            assertEquals(50_000L, Goals.held(l, r.goals[0]))
            assertEquals(10_000L, Goals.held(l, r.goals[1]))
        }
    }
}
