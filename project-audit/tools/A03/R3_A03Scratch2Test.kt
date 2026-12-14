package app.simplewallet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** A03 round 3, batch 2: saving model edges and re-checks of round-2 findings. Failing = reproduced. */
class R3_A03Scratch2Test {
    private val day = LocalDate.of(2026, 12, 10)
    private val dec = YearMonth.of(2026, 12)

    private fun setUp(): WalletData = Ops.finishSetup(
        WalletData.fresh(day),
        listOf(
            Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 300_000),
            Ops.SetupAccount("Tagesgeld", AccountKind.BANK, SavingsMode.WHOLE, 820_000)
        ),
        LimitMode.SPEND, 100_000
    )

    // B1: the same euros count in two goals (savings-account goal + buy goal in that account).
    @Test fun goalsNeverShowMoreThanIsSetAside() {
        var d = setUp()
        val tg = d.accounts[1].id
        d = Goals.add(d, "Emergency fund", 1_000_000, null, tg, 0)
        d = Goals.add(d, "Car", 300_000, null, null, 0)
        d = Goals.putIn(d, d.goals[1].id, 300_000, tg, day)
        val l = Ledger(d, day)
        val shown = d.goals.sumOf { Goals.shown(l, it) }
        assertTrue("goals show $shown but only ${l.savingsOf(tg)} is set aside in Tagesgeld", shown <= l.savingsOf(tg))
    }

    // B2: the app's protectGoals drops Goals.automatic's result when there is no message, so whether paySince
    // moves on depends on unrelated goals. Simulated exactly as WalletViewModel.protectGoals (lines 517-519).
    private fun appUpdate(d: WalletData): WalletData { val (out, msgs) = Goals.automatic(d, day); return if (msgs.isEmpty()) d else out }

    @Test fun paydayRetryDoesNotDependOnOtherGoals() {
        fun scenario(withOtherGoal: Boolean): Long {
            var d = setUp()
            val giro = d.accounts[0].id
            val tg = d.accounts[1].id
            d = Ops.addTx(d, Tx(0, TxKind.OUT, 300_000, "Rent", giro, day, categoryId = "other")).first // Giro: 0 free
            d = Goals.add(d, "Phone", 90_000, null, null, 0)
            d = Goals.setPayday(d, d.goals[0].id, 20_000, null, giro)
            if (withOtherGoal) { d = Goals.add(d, "Car", 90_000, null, null, 0); d = Goals.setPayday(d, d.goals[1].id, 10_000, null, tg) }
            d = appUpdate(Ops.addTx(d, Tx(0, TxKind.IN, 10_000, "Pay", tg, day, categoryId = MoneyIn.SALARY)).first)
            // Later the same day free money arrives in Giro (another update).
            d = appUpdate(Ops.addTx(d, Tx(0, TxKind.IN, 50_000, "Gift", giro, day, categoryId = "family")).first)
            return Goals.held(Ledger(d, day), d.goals[0])
        }
        assertEquals("Phone payday result differs only because another goal exists", scenario(false), scenario(true))
    }

    // B3: Keep records the full slice as kept even when part of it was already spent.
    @Test fun keepNeverCountsMoreThanReallyStaysSetAside() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Goals.add(d, "Every month", 50_000, null, null, 0, monthly = true)
        d = Goals.putIn(d, d.goals[0].id, 50_000, giro, day)
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 280_000, "Car repair", giro, day, categoryId = "car")).first // eats into the goal
        d = Goals.keep(d, d.goals[0].id, day)
        val l = Ledger(d, day)
        assertTrue("kept ${d.goals[0].keptCents}, set aside ${l.savedPart(giro)}", d.goals[0].keptCents <= l.savingsOf(giro))
    }

    // B6: salary due 30 Nov with "Ask me first", confirmed 2 Dec: payday money lands in November and is
    // month-ended at once; December's Every month goal shows nothing.
    @Test fun lateConfirmedPaydayCountsForTheMonthItWasSetAside() {
        val today = LocalDate.of(2026, 12, 2)
        var d = Ops.finishSetup(WalletData.fresh(today), listOf(Ops.SetupAccount("Giro", AccountKind.BANK, SavingsMode.PART, 100_000)), LimitMode.SPEND, 100_000)
        val giro = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "Salary", 250_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 11, 30), giro, 0, income = true, categoryId = MoneyIn.SALARY, ask = true))
        d = Goals.add(d, "Every month", 30_000, null, null, 0, monthly = true)
        d = Goals.setPayday(d, d.goals[0].id, 30_000, null, null)
        d = AskFirst.confirm(d, d.recurring[0].id, today)
        d = Goals.automatic(d, today).first
        d = Goals.automatic(d, today).first // any later update
        val l = Ledger(d, today)
        val g = d.goals[0]
        assertTrue("December progress ${Goals.progress(l, g)} (kept ${g.keptCents} for ${g.keptMonth})", Goals.progress(l, g) == 30_000L)
    }

    // Re-check LOG-5: deleting a booked shared payment leaves the friends' owed entries.
    @Test fun deletingSharedBillRemovesShares() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "Netflix", 1_800, 1, RepeatUnit.MONTH, day, giro, 0, shares = listOf(Share("Lena", 600))))
        d = Ops.processRecurring(d, day)
        val bill = d.txs.first { it.kind == TxKind.BILL }
        d = Ops.deleteTx(d, bill.id)
        assertEquals("open owed after deleting the bill", 0, d.owed.count { !it.done })
    }

    // Re-check LOG-7: deleting a paid planned payment turns its BILL into a recurring payment in Budget.
    @Test fun deletedPaidPlannedIsNotRecurring() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addPlanned(d, "Dentist", 12_000, giro, day)
        d = Ops.payPlanned(d, d.planned[0].id, day)
        d = Ops.deletePlanned(d, d.planned[0].id)
        assertEquals(0L, Ledger(d, day).monthStats(dec).recurringCents)
    }

    // Re-check LOG-11: deleting Family & friends turns money from family into a refund in Other.
    @Test fun deletingFamilyKeepsReceivedMoneyAsMoneyIn() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addTx(d, Tx(0, TxKind.OUT, 20_000, "Lidl", giro, day, categoryId = "other")).first
        d = Ops.addTx(d, Tx(0, TxKind.IN, 10_000, "Oma", giro, day, categoryId = "family")).first
        d = Ops.deleteCategory(d, "family")
        val st = Ledger(d, day).monthStats(dec)
        assertEquals(20_000L, st.spentCents)
    }

    // Re-check LOG-6: paused recurring missing from Budget in the month the pause ends.
    @Test fun pausedRecurringShowsInMonthPauseEnds() {
        var d = setUp()
        val giro = d.accounts[0].id
        d = Ops.addRecurring(d, Recurring("", "Gym", 3_000, 1, RepeatUnit.MONTH, LocalDate.of(2026, 12, 20), giro, 0))
        d = Ops.pauseRecurring(d, d.recurring[0].id, 1, day) // next: 20 Jan
        val jan = Ledger(d, day).recurringOut(YearMonth.of(2027, 1))
        assertEquals(1, jan.size)
    }
}
